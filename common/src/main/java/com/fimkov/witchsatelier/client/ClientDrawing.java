package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.StrokeWidth;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.recognize.ImaginedRing;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeStream;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.item.RagItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ClientDrawing {
    private static final double MIN_STEP = 0.012;
    /** The shortest pen move that adds a point, as a share of the line's width; page screens resample by the same rule. */
    public static final double STEP_PER_WIDTH = MIN_STEP / GlyphService.INK_WIDTH;
    private static final int MAX_POINTS = InkStroke.MAX_POINTS - 8;

    private static SurfacePlane plane;
    private static boolean erasing;
    private static double[] buf = new double[256];
    private static int count;
    private static int strokeWidth = BrushSize.width();
    private static int eraseCooldown;
    private static Pt hover;

    private static float lastYaw, lastPitch;
    private static long lastNanos;
    static float swayX, swayY;
    static float scratch;
    private static double lastCursorU, lastCursorV;

    private static double budget;
    private static long lastScratch;
    private static boolean dryWarned;

    private ClientDrawing() {}

    public static SurfacePlane plane() { return plane; }

    public static boolean imaginedRing;

    private static boolean imagining;
    private static RingFinder.Circle imagined;
    private static int imaginedAt;

    private static final double IMAGINE_MIN = 0.45, IMAGINE_MAX = 12;

    public static boolean imagining() { return imagining; }

    public static void debugImagine(SurfacePlane on, double[] uv) {
        plane = on;
        strokeWidth = BrushSize.width();
        erasing = false;
        buf = Arrays.copyOf(uv, Math.max(uv.length, 256));
        count = uv.length / 2;
        imagining = true;
        imagined = null;
        debugHold = true;
    }

    private static boolean debugHold;

    private static BlockPos planeBlock = BlockPos.ZERO;

    private static boolean laid;

    public static RingFinder.Circle imaginedCircle() {
        if (!imagining) return null;
        if (imagined == null || count - imaginedAt >= 6) {
            List<Pt> pts = new ArrayList<>(count);
            for (int i = 0; i < count; i++) pts.add(new Pt(u(i), v(i)));
            var c = RingFinder.fit(pts);
            if (c != null) imagined = c;
            imaginedAt = count;
        }
        return imagined;
    }
    public static int pointCount() { return count; }
    static int strokeWidth() { return strokeWidth; }
    public static double u(int i) { return buf[i * 2]; }
    public static double v(int i) { return buf[i * 2 + 1]; }
    public static Pt hover() { return hover; }
    public static boolean active() { return plane != null; }
    public static boolean erasingNow() { return erasing; }

    public static double eraseRadius() {
        LocalPlayer p = Minecraft.getInstance().player;
        boolean rag = p != null && (p.getMainHandItem().getItem() instanceof RagItem || p.getOffhandItem().getItem() instanceof RagItem);
        return rag ? ragRadius : GlyphService.PEN_ERASE_RADIUS;
    }

    private static double ragRadius = GlyphService.RAG_RADIUS;

    static void onScroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        double delta = e.getScrollDeltaY();
        if (p == null || mc.screen != null || delta == 0) return;
        if (p.isUsingItem() && InkPenItem.drawingPen(p.getUseItem())) {
            BrushSize.scroll(delta);
            if (count == 0) strokeWidth = BrushSize.width();
            e.setCanceled(true);
        } else if (p.isShiftKeyDown() && (p.getMainHandItem().getItem() instanceof RagItem || p.getOffhandItem().getItem() instanceof RagItem)) {
            ragRadius = Mth.clamp(ragRadius * (delta > 0 ? 1.15 : 1 / 1.15), GlyphService.RAG_MIN, GlyphService.RAG_MAX);
            e.setCanceled(true);
        }
    }

    static Pt ragHover(SurfacePlane[] planeOut) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || plane != null) return null;
        if (!(p.getMainHandItem().getItem() instanceof RagItem || p.getOffhandItem().getItem() instanceof RagItem)) return null;
        if (!(inkTarget(mc) instanceof BlockHitResult bh) || bh.getType() != HitResult.Type.BLOCK) return null;
        SurfacePlane pl = SurfacePlane.of(bh.getBlockPos(), bh.getDirection());
        planeOut[0] = pl;
        return pl.toUV(bh.getLocation());
    }

    /**
     * The face a pen or rag works on. An open window turns the wall it is drawn on into gaps, which the look passes
     * through from the front, so the ring and the signs lying on those blocks outside the opening could not be reached:
     * the rag found the block behind the wall instead. There the wall's face is taken, where the look meets it.
     */
    static HitResult inkTarget(Minecraft mc) {
        HitResult hit = mc.hitResult;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return hit;
        Vec3 eye = p.getEyePosition(1f), look = p.getViewVector(1f);
        double reach = p.blockInteractionRange();
        double best = hit != null && hit.getType() != HitResult.Type.MISS ? hit.getLocation().distanceTo(eye) : reach;
        HitResult out = hit;
        // a rag rubs the window's own wall, opening and all: its ring lies right at the edge of the opening, and a look
        // a hair inside it went on through to the far side, so the rag rubbed there and the window was hard to wipe out
        boolean rag = p.getMainHandItem().getItem() instanceof RagItem || p.getOffhandItem().getItem() instanceof RagItem;
        for (com.fimkov.witchsatelier.windowway.PortalFrame f : com.fimkov.witchsatelier.client.portal.WindowwayClient.frames(mc.level)) {
            Vec3 n = f.n();
            double facing = look.dot(n);
            if (facing >= -1e-4 || f.side(eye) <= 0) continue;
            Vec3 wall = f.center().add(n.scale(0.05));
            double t = wall.subtract(eye).dot(n) / facing;
            if (t <= 0 || t > best) continue;
            Vec3 at = eye.add(look.scale(t));
            double r = f.inPlane(at);
            if ((!rag && r <= f.discRadius()) || r > f.radius() + 2) continue;
            BlockPos pos = BlockPos.containing(at.subtract(n.scale(0.25)));
            if (!(mc.level.getBlockState(pos).getBlock() instanceof com.fimkov.witchsatelier.windowway.WindowwayGapBlock)) continue;
            best = t;
            out = new BlockHitResult(at, net.minecraft.core.Direction.getNearest(n.x, n.y, n.z), pos, false);
        }
        return out;
    }

    static ItemStack heldPen(LocalPlayer p) {
        if (p == null) return ItemStack.EMPTY;
        if (p.getMainHandItem().getItem() instanceof InkPenItem) return InkPenItem.inkAttached(p.getMainHandItem()) ? ItemStack.EMPTY : p.getMainHandItem();
        if (p.getOffhandItem().getItem() instanceof InkPenItem) return InkPenItem.inkAttached(p.getOffhandItem()) ? ItemStack.EMPTY : p.getOffhandItem();
        return ItemStack.EMPTY;
    }

    /** The pen that draws on a page held in a hand: carried anywhere, the off hand's first (see {@link InkPenItem#pagePenSlot}). */
    static ItemStack pagePen(LocalPlayer p) {
        return p == null ? ItemStack.EMPTY : InkPenItem.pagePen(p);
    }

    static InkType currentInk() {
        return inkOf(heldPen(Minecraft.getInstance().player));
    }

    /** The ink that pen lays down, by the local player's inkwells. */
    static InkType inkOf(ItemStack pen) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (pen.isEmpty() || p == null) return InkType.CONJURING;
        InkPenItem tool = (InkPenItem) pen.getItem();
        return tool.selfInked() ? InkType.CHALK : tool.lineInk(InkPenItem.inkFor(p, pen));
    }

    private static boolean usingTool(LocalPlayer p) {
        return p != null && p.isUsingItem() && (InkPenItem.drawingPen(p.getUseItem()) || p.getUseItem().getItem() instanceof RagItem);
    }

    static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (!e.isUseItem() || mc.screen != null || e.getHand() != InteractionHand.MAIN_HAND) return;
        if (pagePen(mc.player).isEmpty()) return;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) return;
        if (ItemCanvas.findPage(mc.player) != null) {
            e.setCanceled(true);
            e.setSwingHand(false);
            ItemCanvas.open(mc.player);
        }
    }

    static void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.getConnection() == null) {
            plane = null;
            count = 0;
            imagining = false;
            laid = false;
            imagined = null;
            hover = null;
            STREAM.restart();
            return;
        }
        boolean using = mc.screen == null && usingTool(p);
        if (debugHold) return;
        if (!using) {
            underwaterTold = false;
            if (plane != null) finish();
            return;
        }
        if (plane == null) {
            if (com.fimkov.witchsatelier.glyph.Underwater.eyesIn(p) && !(p.getUseItem().getItem() instanceof RagItem)) {
                // no ink takes with the eyes under water: say so once a use, draw nothing
                if (!underwaterTold) com.fimkov.witchsatelier.glyph.Underwater.refuses(p);
                underwaterTold = true;
                return;
            }
            if (inkTarget(mc) instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
                plane = SurfacePlane.of(bh.getBlockPos(), bh.getDirection());
                planeBlock = bh.getBlockPos().immutable();
                erasing = p.getUseItem().getItem() instanceof RagItem; // only a rag rubs out; a pen draws
                count = 0;
                strokeWidth = BrushSize.width();
                imagining = false;
                laid = false;
                imagined = null;
                eraseCooldown = 0;
                budget = inkAvailable(p);
                dryWarned = false;
                if (!erasing) StencilGuide.penDown(plane, plane.toUV(bh.getLocation()));
            }
        } else if (erasing && --eraseCooldown <= 0) {
            Pt at = cursor(1f);
            if (at != null) {
                Net.toServer(new Payloads.EraseAt(plane, at.x(), at.y(), (float) eraseRadius()));
                eraseCooldown = 2;
            }
        }
        if (plane != null && !erasing) stream();
    }

    private static boolean underwaterTold;

    private static final StrokeStream STREAM = new StrokeStream();

    /** Sends what is new of the stroke, which the server shows to the players nearby while it is drawn. */
    private static void stream() {
        if (imagining || laid) {
            endLive();
            return;
        }
        StrokeStream.Batch b = STREAM.tick(count);
        if (b == null) return;
        int au = 0, av = 0;
        float[] rel = new float[(b.to() - b.from()) * 2];
        if (!b.empty()) {
            au = (int) Math.floor(u(b.from()));
            av = (int) Math.floor(v(b.from()));
            for (int i = b.from(); i < b.to(); i++) {
                rel[(i - b.from()) * 2] = (float) (u(i) - au);
                rel[(i - b.from()) * 2 + 1] = (float) (v(i) - av);
            }
        }
        sendIfHeard(new Payloads.StrokeLive(plane, au, av, rel, b.fresh(), strokeWidth));
    }

    /** Takes back the preview of a stroke that will not be sent whole (it turned into an imagined ring, or was dropped). */
    private static void endLive() {
        if (!STREAM.open()) return;
        STREAM.restart();
        sendIfHeard(new Payloads.StrokeLiveEnd());
    }

    /** Sends to a server that knows the payload; one without live strokes simply shows the finished line as before. */
    private static void sendIfHeard(CustomPacketPayload payload) {
        var conn = Minecraft.getInstance().getConnection();
        if (conn != null && conn.hasChannel(payload)) Net.toServer(payload);
    }

    static void sample(float partialTick) {
        LocalPlayer p = Minecraft.getInstance().player;
        long nowNs = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (nowNs - lastNanos) / 1e9f);
        lastNanos = nowNs;
        if (p != null && dt > 0) {
            float yaw = p.getViewYRot(partialTick), pitch = p.getViewXRot(partialTick);
            float dy = Mth.wrapDegrees(yaw - lastYaw) / dt, dp = (pitch - lastPitch) / dt;
            lastYaw = yaw;
            lastPitch = pitch;
            float k = 1 - (float) Math.exp(-dt * 7);
            swayX += (Mth.clamp(dy / 240f, -1, 1) - swayX) * k;
            swayY += (Mth.clamp(dp / 240f, -1, 1) - swayY) * k;
        }
        if (plane == null) {
            hover = null;
            return;
        }
        Pt at = cursor(partialTick);
        hover = at;
        if (at != null && dt > 0) {
            double speed = Math.hypot(at.x() - lastCursorU, at.y() - lastCursorV) / dt;
            lastCursorU = at.x();
            lastCursorV = at.y();
            float target = erasing ? 0 : (float) Math.min(1, speed / 2.5);
            scratch += (target - scratch) * (1 - (float) Math.exp(-dt * 10));
        }
        if (erasing || laid) return;
        if (StencilGuide.PLATE.guided) {
            along(at);
            return;
        }
        if (at == null) {
            if (count > 0 && !imagining) flush();
            return;
        }
        lay(at, true);
    }

    private static final com.fimkov.witchsatelier.glyph.SlotTrace.Ink SLOT = new com.fimkov.witchsatelier.glyph.SlotTrace.Ink() {
        @Override
        public void point(Pt p) {
            // (a slot over the edge of the blocks marks nothing there)
            if (GlyphService.isDrawable(Minecraft.getInstance().level, plane, p.x(), p.y())) lay(p, false);
            else if (count > 0) flush();
        }

        @Override
        public void lift() {
            if (count > 0) flush();
        }
    };

    /** The line of a pen led along a stencil's slots: the hand is at {@code at}, the ink goes where the slot is. */
    private static void along(Pt at) {
        StencilPlate plate = StencilGuide.PLATE;
        if (plate.trace == null || at == null) {
            if (plate.trace != null) plate.trace.up(SLOT);
            if (count > 0) flush();
            return;
        }
        plate.trace.move(at, SLOT);
        if (plate.trace.done()) {
            if (count > 0) flush();
            StencilGuide.inked();
        }
    }

    /** Adds a point of ink to the line; {@code free} drawn by hand, which may turn into an imagined ring. */
    private static void lay(Pt at, boolean free) {
        double seg = 0;
        if (count > 0) {
            double du = at.x() - u(count - 1), dv = at.y() - v(count - 1);
            double minStep = MIN_STEP * StrokeWidth.scale(strokeWidth);
            if (du * du + dv * dv < minStep * minStep) return;
            seg = Math.sqrt(du * du + dv * dv);
        }

        if (seg * GlyphService.INK_PER_BLOCK > budget) {
            if (!dryWarned) {
                Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("message.witchsatelier.pen_dry"), false);
                dryWarned = true;
            }
            return;
        }
        if (!imagining) budget -= seg * GlyphService.INK_PER_BLOCK;

        long now = Util.getMillis();
        if (now - lastScratch > 120 && plane != null) {
            lastScratch = now;
            var w = plane.toWorld(at, 0);
            var mc = Minecraft.getInstance();
            if (mc.level != null) mc.level.playLocalSound(w.x, w.y, w.z, ModSounds.QUILL_SCRATCH.get(),
                    SoundSource.PLAYERS, erasing ? 0.15f : 0.35f, 0.85f + (float) Math.random() * 0.3f, false);
        }
        if (count * 2 + 2 > buf.length) {
            double[] n = new double[buf.length * 2];
            System.arraycopy(buf, 0, n, 0, buf.length);
            buf = n;
        }
        buf[count * 2] = at.x();
        buf[count * 2 + 1] = at.y();
        count++;
        if (free && !imagining && imaginedRing && count % 4 == 0
                && ImaginedRing.noticed(buf, count, IMAGINE_MIN, IMAGINE_MAX)) {
            imagining = true;
            budget = inkAvailable(Minecraft.getInstance().player);
        }
        if (imagining && count % 3 == 0 && ImaginedRing.circledTwice(buf, count)) {
            layImaginedRing();
            laid = true;
            imagining = false;
            imagined = null;
            return;
        }
        if (count % 4 == 0 && !imagining) inkSpatter(at);
        if (imagining && count >= MAX_POINTS * 3) return;
        if (count >= MAX_POINTS && !imagining) {
            double lu = u(count - 1), lv = v(count - 1);
            flush();
            buf[0] = lu;
            buf[1] = lv;
            count = 1;
        }
    }

    private static void inkSpatter(Pt at) {
        Minecraft mc = Minecraft.getInstance();
        InkType ink = currentInk();
        if (mc.level == null || ink.invisible) return;
        Vec3 w = plane.toWorld(at, 0.04);
        int c = ink.color;
        Vector3f rgb = new Vector3f(((c >> 16) & 0xFF) / 255f * 1.6f + 0.05f, ((c >> 8) & 0xFF) / 255f * 1.6f + 0.05f, (c & 0xFF) / 255f * 1.6f + 0.05f);
        mc.level.addParticle(new DustParticleOptions(rgb, 0.35f), w.x, w.y, w.z, 0, 0, 0);
    }

    static double inkAvailable(LocalPlayer p) {
        return inkAvailable(p, heldPen(p));
    }

    /** The ink units that pen can still lay down, by what is on its nib and in the player's inkwells. */
    static double inkAvailable(LocalPlayer p, ItemStack pen) {
        if (p.getAbilities().instabuild) return Double.MAX_VALUE;
        if (pen.isEmpty()) return 0;
        if (((InkPenItem) pen.getItem()).selfInked()) return Math.max(0, (pen.getMaxDamage() - pen.getDamageValue()) * 4 - 2);
        InkType ink = InkPenItem.inkFor(p, pen);
        var nib = InkPenItem.loaded(pen);
        double units = nib != null && nib.type() == ink ? nib.amount() : 0;
        ItemStack wellStack = InkPenItem.findInkwell(p, pen, ink);
        var well = wellStack.isEmpty() ? null : InkwellItem.contents(wellStack);
        if (well != null && well.type() == ink) units += well.amount();
        return Math.max(0, units - 2);
    }

    private static Pt cursor(float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || plane == null) return null;
        Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt);

        var toPlot = Ships.toPlot(mc.level, planeBlock, pt, false);
        if (toPlot != null) {
            eye = toPlot.apply(eye);
            look = Ships.toPlot(mc.level, planeBlock, pt, true).apply(look);
        }
        Vec3 hit = plane.intersect(eye, look);
        if (hit == null || hit.distanceTo(eye) > GlyphService.REACH - 0.5) return null;
        Pt uv = plane.toUV(hit);
        if (!GlyphService.isDrawable(mc.level, plane, uv.x(), uv.y())) return null;
        return uv;
    }

    private static void finish() {
        StencilPlate plate = StencilGuide.PLATE;
        boolean led = !erasing && plate.guided && plate.trace != null;
        if (led) plate.trace.up(SLOT);
        if (!erasing && count > 0 && !laid) flush();
        if (led) StencilGuide.inked();
        endLive();
        imagining = false;
        imagined = null;
        plane = null;
        hover = null;
        count = 0;
        StencilGuide.penUp();
    }

    private static void layImaginedRing() {
        double[] ring = ImaginedRing.trueRing(buf, count, IMAGINE_MIN, IMAGINE_MAX, 0.35, 0.08);
        if (ring == null) {
            count = 0;
            return;
        }
        int n = ring.length / 2;
        var mc = Minecraft.getInstance();
        if (mc.level != null && plane != null) {
            var w = plane.toWorld(new Pt(ring[0], ring[1]), 0);
            mc.level.playLocalSound(w.x, w.y, w.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f, 1.6f, false);
        }

        int start = 0;
        while (start < n - 1) {
            int end = Math.min(n - 1, start + MAX_POINTS - 1);
            count = 0;
            for (int i = start; i <= end; i++) {
                if (count * 2 + 2 > buf.length) {
                    double[] nb = new double[buf.length * 2];
                    System.arraycopy(buf, 0, nb, 0, buf.length);
                    buf = nb;
                }
                buf[count * 2] = ring[i * 2];
                buf[count * 2 + 1] = ring[i * 2 + 1];
                count++;
            }
            flush();
            start = end;
        }
    }

    /**
     * A finished stroke shown as drawn until the server has answered for every piece it went out in
     * ({@code waiting}, the pieces' {@link Payloads.StrokeAck} keys): its ink arrives just before the answer, so
     * the line never blinks out between the pen lifting and the ink coming back. A server that does not answer
     * leaves it to {@link #arrived} and a short timeout, as before.
     */
    public record Sent(SurfacePlane plane, double[] uv, int n, int color, int width, long until, Set<Integer> waiting) {}
    private static final List<Sent> SENT = new ArrayList<>();
    /** How long a sent stroke may wait for its answer before it is dropped: a lost answer must not leave a ghost line. */
    private static final long ANSWER_WAIT_MS = 8000, NO_ANSWER_MS = 1000;

    public static List<Sent> sent() {
        long now = Util.getMillis();
        SENT.removeIf(s -> s.until() < now);
        return SENT;
    }

    static void arrived(SurfacePlane on, InkStroke s) {
        if (SENT.isEmpty() || s.size() == 0) return;
        SENT.removeIf(x -> x.waiting() == null && x.plane().equals(on)
                && Math.abs(x.uv()[0] - s.u(0)) < 0.01 && Math.abs(x.uv()[1] - s.v(0)) < 0.01);
    }

    /** The server answered for one piece of a stroke: drawn (its ink came just before) or refused. Either way it now shows the truth. */
    static void acked(int key, byte result) {
        if (SENT.isEmpty()) return;
        SENT.removeIf(x -> x.waiting() != null && x.waiting().remove(key) && x.waiting().isEmpty());
    }

    private static boolean answers() {
        var conn = Minecraft.getInstance().getConnection();
        return conn != null && conn.hasChannel(Payloads.StrokeAck.TYPE);
    }

    private static void flush() {
        boolean answered = answers();
        Set<Integer> waiting = answered ? new HashSet<>() : null;
        if (count > 0 && plane != null && !erasing) {
            SENT.add(new Sent(plane, Arrays.copyOf(buf, count * 2), count, currentInk().color, strokeWidth,
                    Util.getMillis() + (answered ? ANSWER_WAIT_MS : NO_ANSWER_MS), waiting));
        }
        if (count > 0 && plane != null && Minecraft.getInstance().getConnection() != null) {
            for (int start = 0; start < count; start += MAX_POINTS - 1) {
                int end = Math.min(count, start + MAX_POINTS);
                int au = (int) Math.floor(buf[start * 2]), av = (int) Math.floor(buf[start * 2 + 1]);
                float[] rel = new float[(end - start) * 2];
                for (int i = start; i < end; i++) {
                    rel[(i - start) * 2] = (float) (buf[i * 2] - au);
                    rel[(i - start) * 2 + 1] = (float) (buf[i * 2 + 1] - av);
                }
                if (waiting != null) waiting.add(Payloads.StrokeAck.keyOf(au, av, rel));
                Net.toServer(new Payloads.DrawStroke(plane, au, av, rel, strokeWidth));
                if (end >= count) break;
            }
        }
        count = 0;
        STREAM.restart(); // the server ends the preview once it has the whole stroke
    }
}
