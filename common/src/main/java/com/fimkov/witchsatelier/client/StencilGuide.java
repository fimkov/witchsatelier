package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.StencilItem;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The stencil in the world: held with a pen in the other hand, it lies on the face looked at. */
public final class StencilGuide {
    private StencilGuide() {}

    private static final double SMALLEST = 0.1, LARGEST = 3;
    /** A sigil stands in the middle and is drawn larger than the signs round it; each keeps its size. */
    private static double sigilSize = 0.55, signSize = 0.35;
    /** Turned by hand, on top of the way it turns to its ring. */
    private static double turned;

    static final StencilPlate PLATE = new StencilPlate();
    private static SurfacePlane plane;
    private static boolean shiftWas;
    private static long last;

    static void reset() {
        PLATE.take(null);
        plane = null;
        ringsOn = null;
    }

    /** The stencil held beside a pen, when there is no glyph on the pen to be stamped. */
    static StencilItem held(LocalPlayer p) {
        if (p == null || BlockStamp.active() != null || ClientDrawing.heldPen(p).isEmpty()) return null;
        return StencilItem.held(p).getItem() instanceof StencilItem s ? s : null;
    }

    static ResourceLocation texture(StencilItem s) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/stencil/" + s.shape() + ".png");
    }

    static void onScroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        double d = e.getScrollDeltaY();
        if (mc.screen != null || p == null || d == 0 || p.isShiftKeyDown() || p.isUsingItem() || !PLATE.shown || held(p) == null) return;
        if (Screen.hasControlDown()) turned = Mth.wrapDegrees(Math.toDegrees(turned) + (d > 0 ? 15 : -15)) * Mth.DEG_TO_RAD;
        else if (PLATE.item.sigil != null) sigilSize = sized(sigilSize, d, SMALLEST, LARGEST);
        else signSize = sized(signSize, d, SMALLEST, LARGEST);
        if (PLATE.pinned) {
            aim(p, PLATE.at);
            PLATE.press(PLATE.at);
        }
        e.setCanceled(true);
    }

    static double sized(double size, double d, double least, double most) {
        return Mth.clamp(size * (d > 0 ? 1.1 : 1 / 1.1), least, most);
    }

    /** Its size and the way it lies at {@code at}: a sign faces the ring it stands on, and all else lies as its holder looks. */
    private static void aim(LocalPlayer p, Pt at) {
        PLATE.size = PLATE.item.sigil != null ? sigilSize : signSize;
        Vec3 look = p.getLookAngle();
        var toPlot = com.fimkov.witchsatelier.compat.Ships.toPlot(p.level(), plane.blockAt(at.x(), at.y()), 1f, true);
        if (toPlot != null) look = toPlot.apply(look);
        double way = TraceGuide.upAngle(plane, look);
        if (PLATE.item.sign != null) way = outward(at, rings(at), way);
        PLATE.turn = way + turned;
    }

    /** The way out from the middle of the ring that a sign at {@code at} belongs to; {@code otherwise} if there is none. */
    static double outward(Pt at, List<RingFinder.Ring> rings, double otherwise) {
        double best = 1;
        for (RingFinder.Ring r : rings) {
            double f = at.dist(r.center()) / r.radius();
            // (a sign in the very middle has no side to turn to)
            if (f < 0.25 || f > 1.5 || Math.abs(f - 0.75) >= best) continue;
            best = Math.abs(f - 0.75);
            otherwise = Math.atan2(at.y() - r.center().y(), at.x() - r.center().x());
        }
        return otherwise;
    }

    private static SurfacePlane ringsOn;
    private static int ringsSeen;
    private static Pt ringsAt;
    private static List<RingFinder.Ring> rings = List.of();

    /** The rings drawn on this plane near by; looked for again only when ink came or went, or the look has wandered off. */
    private static List<RingFinder.Ring> rings(Pt at) {
        int seen = ClientGlyphs.INSTANCE.revision();
        if (plane.equals(ringsOn) && seen == ringsSeen && at.dist(ringsAt) < 4) return rings;
        ringsOn = plane;
        ringsSeen = seen;
        ringsAt = at;
        LocalPlayer me = Minecraft.getInstance().player;
        UUID id = me.getUUID();
        boolean hidden = InkPenItem.showsHiddenInk(me);
        List<List<Pt>> lines = new ArrayList<>();
        for (ClientGlyphs.Entry en : ClientGlyphs.INSTANCE.all()) {
            InkStroke s = en.stroke();
            if (!en.plane().equals(plane) || s.state() == StrokeState.SPENT || s.size() < 6 || s.ink().invisible && (!hidden || !s.author().equals(id))) continue;
            double[] uv = en.abs();
            if (new Pt(uv[0], uv[1]).dist(at) > 24) continue;
            List<Pt> l = new ArrayList<>(s.size());
            for (int i = 0; i < s.size(); i++) l.add(new Pt(uv[i * 2], uv[i * 2 + 1]));
            lines.add(l);
        }
        return rings = lines.isEmpty() ? List.of() : RingFinder.find(lines, GlyphService.INK_WIDTH);
    }

    /** The pen comes down: the stencil is pressed on, if it was not yet, and the line goes along its slots. */
    static void penDown(SurfacePlane on, Pt at) {
        PLATE.guided = false;
        if (PLATE.item == null || held(Minecraft.getInstance().player) == null) return;
        PLATE.again();
        if (!PLATE.shown) return;
        if (!PLATE.pinned) {
            plane = on;
            press(at);
        }
        // beside a stencil that lies there the pen draws freely
        PLATE.guided = on.equals(plane) && at != null && PLATE.covers(at);
    }

    private static void press(Pt at) {
        LocalPlayer p = Minecraft.getInstance().player;
        aim(p, at);
        PLATE.press(at);
        sound(at, true);
    }

    static void sound(Pt at, boolean down) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 w = plane.toWorld(at, 0);
        if (mc.level != null) mc.level.playLocalSound(w.x, w.y, w.z, down ? SoundEvents.COPPER_PLACE : SoundEvents.COPPER_HIT, SoundSource.PLAYERS, 0.35f, down ? 1.5f : 1.8f, false);
    }

    static void penUp() {
        PLATE.guided = false;
    }

    /** After each stretch of ink: a stencil with every slot full comes off. */
    static void inked() {
        if (PLATE.trace == null || !PLATE.trace.done()) return;
        sound(PLATE.at, false);
        PLATE.finished();
    }

    private static void update(float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : (now - last) / 1e9f;
        last = now;
        StencilItem item = held(p);
        boolean shift = p != null && p.isShiftKeyDown(), pressed = shift && !shiftWas;
        shiftWas = shift;
        if (item == null) {
            PLATE.take(null);
            PLATE.shown = false;
            return;
        }
        PLATE.take(item);
        boolean drawing = ClientDrawing.plane() != null;
        if (pressed && !drawing && mc.screen == null) PLATE.again();
        if (PLATE.pinned && plane.toWorld(PLATE.at, 0).distanceToSqr(p.position()) > 32 * 32) PLATE.release();
        if (!PLATE.pinned && !drawing && PLATE.off < 0) {
            boolean there = mc.screen == null && mc.hitResult instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK;
            if (there) {
                BlockHitResult bh = (BlockHitResult) mc.hitResult;
                SurfacePlane on = SurfacePlane.of(bh.getBlockPos(), bh.getDirection());
                if (!on.equals(plane)) {
                    PLATE.take(null);
                    PLATE.take(item);
                    plane = on;
                }
                PLATE.at = on.toUV(bh.getLocation());
                aim(p, PLATE.at);
            }
            PLATE.shown = there;
        } else if (!PLATE.pinned) PLATE.shown = false;
        if (pressed && !drawing && mc.screen == null) {
            if (PLATE.pinned) {
                PLATE.release();
                sound(PLATE.at, false);
            } else if (PLATE.shown) press(PLATE.at);
        }
        PLATE.move(dt);
    }

    static void render(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 cam, float partial) {
        update(partial);
        if (PLATE.item == null || PLATE.there <= 0 || plane == null) return;
        double half = PLATE.wide * StencilPlate.EDGE * (0.7 + 0.3 * PLATE.there), thick = half * 0.05;
        double over = 0.006 + PLATE.lift * (0.05 + half * 0.16);
        BlockPos front = BlockPos.containing(plane.toWorld(PLATE.x, PLATE.y, 0.05));
        int light = LevelRenderer.getLightColor(Minecraft.getInstance().level, front);
        ResourceLocation tex = texture(PLATE.item);
        // its shadow, further off the higher it floats (a shader pack would paint it solid, and casts none for it)
        if (!PackDraws.on()) {
            RenderType type = RenderType.entityTranslucent(tex);
            VertexConsumer vc = buffers.getBuffer(type);
            double aside = 0.02 + 0.3 * over, grown = half * (1 + 0.1 * PLATE.lift);
            face(vc, pose, cam, grown, aside, -aside, 0.0045, light, (int) (100 * PLATE.there / (1 + 0.5f * PLATE.lift)) << 24);
            buffers.endBatch(type);
        }
        RenderType type = RenderType.entityCutoutNoCull(tex);
        VertexConsumer vc = buffers.getBuffer(type);
        face(vc, pose, cam, half, 0, 0, over + thick, light, 0xFFFFFFFF);
        // the rim of the copper, round its cut corners
        double c = half * (1 - 2 * 4 / 56.0), h = half;
        double[][] rim = {{-c, -h}, {c, -h}, {h, -c}, {h, c}, {c, h}, {-c, h}, {-h, c}, {-h, -c}};
        Vec3 n = plane.normal();
        for (int i = 0; i < 8; i++) {
            double[] a = rim[i], b = rim[(i + 1) % 8];
            corner(vc, pose, cam, a[0], a[1], over, light, 0xFFFFFFFF, 0.5f, 0.3f / 56, n);
            corner(vc, pose, cam, b[0], b[1], over, light, 0xFFFFFFFF, 0.5f, 0.3f / 56, n);
            corner(vc, pose, cam, b[0], b[1], over + thick, light, 0xFFFFFFFF, 0.5f, 0.3f / 56, n);
            corner(vc, pose, cam, a[0], a[1], over + thick, light, 0xFFFFFFFF, 0.5f, 0.3f / 56, n);
        }
        buffers.endBatch(type);
    }

    private static void face(VertexConsumer vc, Matrix4f pose, Vec3 cam, double half, double du, double dv, double over, int light, int argb) {
        double x = PLATE.x, y = PLATE.y;
        PLATE.x += du;
        PLATE.y += dv;
        Vec3 n = plane.normal();
        corner(vc, pose, cam, -half, -half, over, light, argb, 0, 1, n);
        corner(vc, pose, cam, half, -half, over, light, argb, 1, 1, n);
        corner(vc, pose, cam, half, half, over, light, argb, 1, 0, n);
        corner(vc, pose, cam, -half, half, over, light, argb, 0, 0, n);
        PLATE.x = x;
        PLATE.y = y;
    }

    private static void corner(VertexConsumer vc, Matrix4f pose, Vec3 cam, double a, double b, double over, int light, int argb, float tu, float tv, Vec3 n) {
        double rot = PLATE.angle - Math.PI / 2, c = Math.cos(rot), s = Math.sin(rot);
        Vec3 w = GlyphRenderer.seen(plane, PLATE.x + a * c - b * s, PLATE.y + a * s + b * c, over);
        vc.addVertex(pose, (float) (w.x - cam.x), (float) (w.y - cam.y), (float) (w.z - cam.z)).setColor(argb).setUv(tu, tv).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal((float) n.x, (float) n.y, (float) n.z);
    }

    private static final HintBar BAR = new HintBar();

    static {
        BAR.bottom = 30;
    }

    static void renderBar(RenderGuiEvent.Post e) {
        GuiGraphics g = e.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        bar(BAR, g, g.guiWidth(), g.guiHeight(), mc.screen == null && ClientDrawing.plane() == null ? held(mc.player) : null, PLATE, false);
    }

    /** The strip that says how a stencil is worked, in the world or on a page. */
    static void bar(HintBar bar, GuiGraphics g, int w, int h, StencilItem s, StencilPlate plate, boolean page) {
        bar.render(g, Minecraft.getInstance().font, w, h, s != null, s == null ? Component.empty() : s.getDescription(), List.of(
                new HintBar.Hint(HintBar.key("shift"), Component.translatable(plate.pinned ? "hint.witchsatelier.stencil.lift" : "hint.witchsatelier.stencil.press")),
                new HintBar.Hint(HintBar.key(page ? "lmb" : "rmb"), Component.translatable("hint.witchsatelier.stencil.draw")),
                new HintBar.Hint(HintBar.key("scroll"), Component.translatable("hint.witchsatelier.stamp.size")),
                new HintBar.Hint(HintBar.key("ctrl_scroll"), Component.translatable("hint.witchsatelier.stamp.rotate"))), (gg, at) -> {
            if (s != null) gg.renderItem(s.getDefaultInstance(), at[0] - 8, at[1] - 8);
        });
    }

    // for the films
    public static String debugInk() { return PLATE.trace == null ? "off" : PLATE.trace.debugMap(); }

    public static void debugSizes(double sigil, double sign) {
        sigilSize = sigil;
        signSize = sign;
        turned = 0;
    }

    /** Where in the world the slots of the pressed-on stencil run, one list a slot; empty when none is pressed on. */
    public static List<List<Vec3>> debugSlots() {
        List<List<Vec3>> out = new ArrayList<>();
        if (!PLATE.pinned) return out;
        for (List<Pt> s : PLATE.item.slots()) {
            List<Vec3> l = new ArrayList<>();
            for (Pt q : s) l.add(plane.toWorld(q.rotate(PLATE.turn - Math.PI / 2).scale(PLATE.size).plus(PLATE.at), 0));
            out.add(l);
        }
        return out;
    }
}
