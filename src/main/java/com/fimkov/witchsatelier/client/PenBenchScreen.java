package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.PenBenchBlockEntity;
import com.fimkov.witchsatelier.block.PenMaking;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The pen-maker's table, worked: a full-screen bench with the pen being made lying large and lit in the middle, in
 * real 3D. It turns under the hand on springs (drag it, it spins on and settles), the wheel brings it closer. The
 * knife whittles the face under it down, curling shavings off, or the build-up tool lays wood back on; either works
 * round the whole body as on a lathe or on one face only, so a grip can be flattened. Parts are dragged from the
 * tray onto the pen and click on with a spring (a band slides to wherever it is dropped), dragged off again to take
 * them away. Finishing turns the pen once slowly in the warm light and puts it in hand.
 * <p>
 * What is made is kept on the table (see PenBenchBlockEntity), so others see the blank and its parts change.
 */
public final class PenBenchScreen extends Screen {
    static final int INK = 0xFF3B2A1E, BRASS = 0xFFB88A3A, BRASS_LIGHT = 0xFFE6C06A, BRASS_DARK = 0xFF6E4E1C, PAPER = 0xFFEFE5CB,
            LABEL = 0xFFE8D6B0, FELT = 0xFF2E2018, FELT_EDGE = 0xFF4A3424;
    static final int SLOT = 20, GAP = 2, PITCH = SLOT + GAP, DYE = 8;
    /** The pixel frame: an outline, a wooden rim lit on top and shadowed below, a dark felt inside. */
    static final int OUTLINE = 0xFF140C07, RIM = 0xFF6E4A2A, RIM_LIGHT = 0xFF94683C, RIM_DARK = 0xFF4A3019, FELT_IN = 0xFF2A1D13,
            FELT_SHADOW = 0xFF1C120B, SLOT_DARK = 0xFF120B06, SLOT_LIGHT = 0xFF5C4129, SLOT_IN = 0xFF22170F;
    static final net.minecraft.resources.ResourceLocation PLANKS =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "textures/gui/pen_bench/planks.png");
    static final int CREAM = 0xFFEDE3CC, MUTED = 0xFF9A8466, GOLD = 0xFFD9B46A, GOLD_DIM = 0xFF7A6240;
    /** The pen's middle along its length (nib point to the top of a plume), set on the view's centre. */
    static final float MID = 7.6f;
    static final String[] GROUPS = {"nib", "band", "end"};
    static final float SHAPE_RATE = 0.9f;

    private final BlockPos pos;
    private final HintBar bar = new HintBar();
    private final RandomSource rnd = RandomSource.create();

    // the pen as it is being made here
    private String wood = "";
    private final float[] prof = new float[PenLook.VALUES];
    private String nib = "", band = "none", end = "plain", dye = "";
    private float bandAt = PenLook.BAND_AT;
    // a natural branch: its twigs still on and its bark as the table has it; and which body the next blank is
    private boolean branch, wantBranch;
    private int twigs;
    private byte[] bark = new byte[0];
    private long twigsUntil;
    private boolean dirty;
    private long lastSent, partsUntil;

    // the tool: 0 whittle, 1 build up; round as on a lathe, or one face
    private int tool;
    private boolean round = true;

    // the view: turned on springs with inertia, zoomed and moved
    private final Quaternionf turn = new Quaternionf().rotateX(0.38f).rotateZ((float) Math.toRadians(-84));
    private float spinX, spinY;
    private float zoom = 1, zoomTo = 1, panX, panY, zoomAtX, zoomAtY;
    private float opened, openedV, blankIn = 1, blankInV;

    // the hand
    private float mx, my, lastMx = Float.NaN, lastMy;
    private int debugX = -1, debugY;
    private boolean lmb, rmb, mmb;
    private int lmbMode; // 0 none, 1 shaping, 2 turning, 3 dragging a part
    private float pressX, pressY;
    private long lastShaveSound;

    // what is under the hand
    private int hoverDye = -1, hoverBody = -1, hoverTwig = -1;
    private int hoverSeg = -1, hoverSide = -1, hoverPart = -1, hoverTray = -1, hoverWood = -1;
    private String hoverTrayId;
    private int selected = -1;

    // a part being dragged: its slot (0 nib, 1 band, 2 end), id, and whether it came off the pen
    private int dragSlot = -1;
    private String dragId;
    private boolean dragFromPen, snapValid;
    private float snapAt;
    private final float[] pop = {-1, -1, -1};

    private final List<Shaving> shavings = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private float finishing = -1;
    private PenLook finished;
    private long lastFrame;

    // layout
    private int cx0, cy0;
    private float k;
    private Matrix4f view = new Matrix4f(), inverse = new Matrix4f();

    public PenBenchScreen(BlockPos pos) {
        super(Component.translatable("block.witchsatelier.pen_bench"));
        this.pos = pos;
        syncFromTable(true);
    }

    private PenBenchBlockEntity table() {
        return Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockEntity(pos) instanceof PenBenchBlockEntity be ? be : null;
    }

    private void syncFromTable(boolean force) {
        PenBenchBlockEntity be = table();
        if (be == null || finishing >= 0) return;
        boolean newWood = !be.wood().equals(wood) || be.branch() != branch;
        // the table's shape is taken back whenever the hand is not at work on it (another maker, or a fresh blank)
        boolean idle = !dirty && lmbMode != 1 && Util.getMillis() - lastSent > 400;
        if (newWood || force || idle) {
            if (!be.wood().isEmpty() && !be.wood().equals(wood)) {
                // a fresh blank springs into the light
                blankIn = 0.4f;
                blankInV = 0;
            }
            wood = be.wood();
            branch = be.branch();
            if (!wood.isEmpty()) wantBranch = branch;
            bark = be.bark();
            byte[] p = be.profile();
            for (int i = 0; i < prof.length; i++) prof[i] = Byte.toUnsignedInt(p[i]) / 255f;
        }
        if (Util.getMillis() > twigsUntil) twigs = be.twigs();
        if (Util.getMillis() > partsUntil && dragSlot < 0) {
            nib = be.nib();
            band = be.band();
            end = be.end();
            bandAt = be.bandAt();
            dye = be.dye();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        PenBenchBlockEntity be = table();
        if (finishing < 0 && (be == null || minecraft.player == null || minecraft.player.distanceToSqr(pos.getCenter()) > 64)) {
            onClose();
            return;
        }
        syncFromTable(false);
        if (dirty && (lmbMode != 1 || Util.getMillis() - lastSent > 150)) send();
    }

    private void send() {
        if (!dirty || wood.isEmpty()) return;
        PacketDistributor.sendToServer(new Payloads.PenWhittle(pos, bytes()));
        dirty = false;
        lastSent = Util.getMillis();
    }

    private byte[] bytes() {
        byte[] b = new byte[PenLook.VALUES];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Math.round(Mth.clamp(prof[i], PenLook.MIN_RADIUS / 255f, 1) * 255);
        return b;
    }

    @Override
    public void removed() {
        send();
        super.removed();
    }

    private PenLook look() {
        PenLook l = new PenLook(wood.isEmpty() ? "oak" : wood, bytes(), nib.isEmpty() ? "iron" : nib, band, end, bandAt, dye);
        if (!branch) return l;
        // the bark goes where the knife has been, as the table will have it
        byte[] cap = PenLook.branchBlank(l.wood()), b = bark.length == PenLook.BARK_BYTES ? bark.clone() : PenLook.allBark(), now = bytes();
        for (int i = 0; i < PenLook.VALUES; i++)
            if (Byte.toUnsignedInt(now[i]) < Byte.toUnsignedInt(cap[i]) - PenBenchBlockEntity.BARK_GIVE) b[i >> 3] &= (byte) ~(1 << (i & 7));
        return l.asBranch(twigs, b);
    }

    // ---- layout and the view's transform

    private void layout() {
        int left = 14 + 3 * PITCH + 10, right = 118;
        cx0 = (left + width - right) / 2;
        cy0 = Math.round(height * 0.45f);
        // the pen from its point to the top of its end fills the bench between the columns
        k = Math.max(4, Math.min((width - left - right) * 0.92f / 18f, height * 1.05f / 18f)) * zoom * (0.75f + 0.25f * opened);
        float cx = cx0 + panX, cy = cy0 + panY;
        // the pen's middle (from nib point to the top of a feather) sits on the view's centre
        view = new Matrix4f().translate(cx, cy, 220).scale(k, -k, k).rotate(turn).translate(-8, -MID, -8);
        inverse = new Matrix4f(view).invert();
    }

    /** A point of the pen (pixels) on the screen. */
    private float[] screenOf(float x, float y, float z) {
        Vector4f v = view.transform(new Vector4f(x, y, z, 1));
        return new float[]{v.x, v.y, v.z};
    }

    /** The ray under a screen point, in the pen's pixels: from in front of everything, straight in. */
    private float[][] rayAt(float sx, float sy) {
        Vector4f o = inverse.transform(new Vector4f(sx, sy, 4000, 1));
        Vector4f d = inverse.transform(new Vector4f(0, 0, -1, 0));
        return new float[][]{{o.x, o.y, o.z}, {d.x, d.y, d.z}};
    }

    /** Where a ray meets a box: the distance in and the face it comes in by (0 +x, 1 -x, 2 +z, 3 -z, 4 an end), or null. */
    private static float[] hitBox(float[][] ray, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] o = ray[0], d = ray[1], lo = {x0, y0, z0}, hi = {x1, y1, z1};
        float tin = -Float.MAX_VALUE, tout = Float.MAX_VALUE;
        int axis = -1;
        for (int a = 0; a < 3; a++) {
            if (Math.abs(d[a]) < 1e-7f) {
                if (o[a] < lo[a] || o[a] > hi[a]) return null;
                continue;
            }
            float t0 = (lo[a] - o[a]) / d[a], t1 = (hi[a] - o[a]) / d[a];
            if (t0 > t1) {
                float t = t0;
                t0 = t1;
                t1 = t;
            }
            if (t0 > tin) {
                tin = t0;
                axis = a;
            }
            tout = Math.min(tout, t1);
            if (tin > tout) return null;
        }
        int face = axis == 0 ? (d[0] < 0 ? 0 : 1) : axis == 2 ? (d[2] < 0 ? 2 : 3) : 4;
        return new float[]{tin, face};
    }

    /** The body piece under a ray: {seg, face, distance} or null. */
    private float[] hitBody(float[][] ray) {
        if (wood.isEmpty()) return null;
        PenLook look = look();
        float[] best = null;
        for (int i = 0; i < PenGeometry.SEGMENTS; i++) {
            float tm = (i + 0.5f) / PenGeometry.SEGMENTS;
            float[] h = hitBox(ray, 8 - PenGeometry.halfSide(look, 1, tm), PenGeometry.segFrom(i), 8 - PenGeometry.halfSide(look, 3, tm),
                    8 + PenGeometry.halfSide(look, 0, tm), PenGeometry.segFrom(i + 1), 8 + PenGeometry.halfSide(look, 2, tm));
            if (h != null && (best == null || h[0] < best[2])) best = new float[]{i, h[1], h[0]};
        }
        return best;
    }

    /** The twig under a ray, on a branch, or -1; a little generous, a twig being thin. */
    private int hitTwig(float[][] ray) {
        if (!branch || wood.isEmpty()) return -1;
        PenLook look = look();
        int best = -1;
        float near = Float.MAX_VALUE;
        for (int k = 0; k < PenLook.twigsOf(wood).size(); k++) {
            if (!look.twigOn(k)) continue;
            float[] b = PenGeometry.twigBounds(look, k);
            float pad = 0.15f;
            float[] h = hitBox(ray, b[0] - pad, b[1] - pad, b[2] - pad, b[3] + pad, b[4] + pad, b[5] + pad);
            if (h != null && h[0] < near) {
                near = h[0];
                best = k;
            }
        }
        return best;
    }

    /** The fitted part under a ray (0 nib, 1 band, 2 end), or -1. */
    private int hitPart(float[][] ray) {
        if (wood.isEmpty()) return -1;
        float w = PenGeometry.halfWidth(look(), 1) + 0.6f;
        if (!nib.isEmpty() && hitBox(ray, 7.4f, -1.3f, 7.6f, 8.6f, PenGeometry.BODY_FROM + 0.2f, 8.4f) != null) return 0;
        if (!band.equals("none")) {
            float y = PenGeometry.bandY(bandAt), bw = PenGeometry.FULL + 0.3f;
            if (hitBox(ray, 8 - bw, y - 0.2f, 8 - bw, 8 + bw, y + 1.9f, 8 + bw) != null) return 1;
        }
        if (!end.equals("plain")) {
            float lo = PenGeometry.BODY_TO + (end.equals("feather") ? -5.8f : end.equals("tassel") ? -3.4f : 0), hi = PenGeometry.BODY_TO + (end.equals("gem") ? 2.4f : 1.0f);
            float wide = end.equals("feather") ? 3.2f : w + 0.4f;
            if (hitBox(ray, 8 - wide, lo, 8 - wide, 8 + wide, hi, 8 + wide) != null) return 2;
        }
        return -1;
    }

    // ---- the frame

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (debugX >= 0) {
            mouseX = debugX;
            mouseY = debugY;
        }
        mx = mouseX;
        my = mouseY;
        layout();
        step();
        layout();
        backdrop(g);
        renderPen(g);
        renderShavings(g);
        woods(g);
        tray(g);
        tools(g);
        finishButton(g);
        renderFlights(g);
        renderDragged(g);
        hints(g);
        if (debugX >= 0) {
            // the film's hand, as the system's pointer would be
            g.pose().pushPose();
            g.pose().translate(0, 0, 600);
            for (int i = 0; i < 9; i++) {
                g.fill(debugX - 1, debugY + i - 1, debugX + Math.max(1, (i + 1) / 2 + 1) + 1, debugY + i + 1, 0xFF000000);
            }
            for (int i = 0; i < 8; i++) g.fill(debugX, debugY + i, debugX + Math.max(1, (i + 1) / 2), debugY + i + 1, 0xFFFFFFFF);
            g.pose().popPose();
        }
    }

    private void backdrop(GuiGraphics g) {
        // the workbench's dark boards, texel for texel at the GUI's scale
        for (int y = 0; y < height; y += 32) for (int x = 0; x < width; x += 32) g.blit(PLANKS, x, y, 0, 0, 32, 32, 32, 32);
        // the boards darken while the table opens, then settle; a steady pool of lamplight is the boards themselves
        float a = Mth.clamp(1 - opened, 0, 1);
        if (a > 0) g.fill(0, 0, width, height, (int) (0xFF * a) << 24);
        // the side panels: woods on the left, parts on the right
        panel(g, 6, 24, 14 + 3 * PITCH - GAP + 8, finishRect()[1] + finishRect()[3] + 6);
        int[] last = dyeSpot(PenLook.DYES.size() - 1);
        panel(g, trayX() - 6, 24, width - 6, last[1] + DYE + 6);
        // the table's name, as a vanilla container's
        g.drawString(font, title, 8, 9, GOLD, true);
    }

    /** A pixel frame: a dark outline with its corners cut, a wooden rim lit on top and left, a felt inside. */
    static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, OUTLINE);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, OUTLINE);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, OUTLINE);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, OUTLINE);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, RIM);
        g.fill(x0 + 1, y0 + 1, x1 - 2, y0 + 2, RIM_LIGHT);
        g.fill(x0 + 1, y0 + 1, x0 + 2, y1 - 2, RIM_LIGHT);
        g.fill(x0 + 2, y1 - 2, x1 - 1, y1 - 1, RIM_DARK);
        g.fill(x1 - 2, y0 + 2, x1 - 1, y1 - 1, RIM_DARK);
        g.fill(x0 + 3, y0 + 3, x1 - 3, y1 - 3, FELT_IN);
        g.fill(x0 + 3, y0 + 3, x1 - 3, y0 + 4, FELT_SHADOW);
        g.fill(x0 + 3, y0 + 3, x0 + 4, y1 - 3, FELT_SHADOW);
    }

    /** An inset slot, as an inventory's: dark on top and left, light below and right. */
    static void slot(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, SLOT_IN);
        g.fill(x, y, x + w - 1, y + 1, SLOT_DARK);
        g.fill(x, y, x + 1, y + h - 1, SLOT_DARK);
        g.fill(x + 1, y + h - 1, x + w, y + h, SLOT_LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h, SLOT_LIGHT);
    }

    /** A one-pixel frame round a box, for what is chosen or under the hand. */
    static void frame(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + 1, argb);
        g.fill(x, y + h - 1, x + w, y + h, argb);
        g.fill(x, y + 1, x + 1, y + h - 1, argb);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    /** A pixel button: outline, a lit top row and a shadowed bottom, {@code fill} between. */
    static void button(GuiGraphics g, int x, int y, int w, int h, int fill, boolean pressed) {
        g.fill(x + 1, y, x + w - 1, y + h, OUTLINE);
        g.fill(x, y + 1, x + w, y + h - 1, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, pressed ? PenGeometry.shade(fill, 0.75f) : PenGeometry.shade(fill, 1.3f));
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, pressed ? PenGeometry.shade(fill, 1.15f) : PenGeometry.shade(fill, 0.7f));
    }

    private void renderPen(GuiGraphics g) {
        if (wood.isEmpty() && finishing < 0) return;
        PenLook look = finishing >= 0 ? finished : look();
        PoseStack ps = g.pose();
        ps.pushPose();
        float in = Math.max(0.01f, blankIn);
        float lift = finishing > 2.8f ? (finishing - 2.8f) / 0.5f : 0;
        if (lift > 0) {
            // into the hand: down and away
            ps.translate(0, lift * lift * height * 0.6f, 0);
            in *= Math.max(0.05f, 1 - lift);
        }
        ps.translate(cx0 + panX, cy0 + panY, 220);
        ps.scale(k * 16 * in, -k * 16 * in, k * 16 * in);
        ps.mulPose(turn);
        ps.translate(-0.5f, -MID / 16, -0.5f);
        Lighting.setupForEntityInInventory();
        var buffers = g.bufferSource();
        VertexConsumer vc = PenGeometry.buffer(buffers);
        int light = 0xF000F0, ov = OverlayTexture.NO_OVERLAY;
        int hi = tool == 0 ? 0xFFFFC49A : 0xFFC8F0B8;
        boolean shapingView = finishing < 0 && dragSlot < 0 && hoverPart < 0;
        PenGeometry.body(look, ps, vc, light, ov, shapingView ? hoverSeg : -1, round ? -1 : hoverSide, hi);
        if (hoverTwig >= 0 && finishing < 0 && look.twigOn(hoverTwig)) PenGeometry.twig(look, hoverTwig, ps, vc, light, ov, 1.35f);
        // the parts, each settling on its spring after it clicks on; a picked one glows
        part(ps, vc, look, 0, nib.isEmpty() && finishing < 0 ? null : look.nib(), light, ov);
        part(ps, vc, look, 1, look.band(), light, ov);
        part(ps, vc, look, 2, look.end(), light, ov);
        // where a dragged part would go
        if (dragSlot >= 0 && snapValid) {
            PenLook at = dragSlot == 1 ? new PenLook(look.wood(), look.profile(), look.nib(), dragId, look.end(), snapAt) : look;
            ps.pushPose();
            ps.translate(0.5f, 0, 0.5f);
            ps.scale(1.04f, 1, 1.04f);
            ps.translate(-0.5f, 0, -0.5f);
            drawPart(ps, vc, at, dragSlot, dragId, light, ov);
            ps.popPose();
        }
        g.flush();
        Lighting.setupFor3DItems();
        ps.popPose();
    }

    private void part(PoseStack ps, VertexConsumer vc, PenLook look, int slot, String id, int light, int ov) {
        if (id == null || (dragSlot == slot && dragFromPen)) return;
        ps.pushPose();
        float t = pop[slot];
        if (t >= 0) {
            // it slides on and settles with a small bounce
            float off = (float) (Math.exp(-9 * t) * Math.cos(16 * t)) * 1.6f;
            float anchor = slot == 0 ? PenGeometry.BODY_FROM : slot == 1 ? PenGeometry.bandY(look.bandAt()) : PenGeometry.BODY_TO;
            float dir = slot == 0 ? -1 : 1;
            ps.translate(0, dir * off / 16, 0);
            float sc = 1 + 0.25f * (float) (Math.exp(-8 * t) * Math.sin(18 * t));
            ps.translate(0.5f, anchor / 16, 0.5f);
            ps.scale(sc, sc, sc);
            ps.translate(-0.5f, -anchor / 16, -0.5f);
        }
        if (selected == slot) {
            ps.translate(0.5f, 0, 0.5f);
            ps.scale(1.12f, 1, 1.12f);
            ps.translate(-0.5f, 0, -0.5f);
        }
        drawPart(ps, vc, look, slot, id, light, ov);
        ps.popPose();
    }

    private static void drawPart(PoseStack ps, VertexConsumer vc, PenLook look, int slot, String id, int light, int ov) {
        switch (slot) {
            case 0 -> PenGeometry.nib(id, ps, vc, light, ov, 0xFF2A1858);
            case 1 -> PenGeometry.band(look, id, look.bandAt(), ps, vc, light, ov);
            default -> PenGeometry.end(look, id, ps, vc, light, ov);
        }
    }

    // ---- the side columns: woods on the left, the parts tray on the right

    private int[] woodSlot(int i) {
        return new int[]{14 + (i % 3) * PITCH, 40 + (i / 3) * PITCH};
    }

    private int trayX() {
        return width - 14 - 4 * PITCH + GAP;
    }

    private int[] traySlot(int group, int i) {
        return new int[]{trayX() + i * PITCH, 42 + group * 40};
    }

    private int[] dyeSpot(int i) {
        return new int[]{trayX() + 2 + (i % 8) * (DYE + 3), 42 + 3 * 40 + 4 + (i / 8) * (DYE + 3)};
    }

    /** The two body choices under the woods: a turned blank or a natural branch. */
    private int[] bodyRect(int i) {
        int[] last = woodSlot(PenLook.WOODS.size() - 1);
        return new int[]{14, last[1] + SLOT + 6 + i * 16, 3 * PITCH - GAP, 14};
    }

    private static List<PenLook.Part> group(int g) {
        return switch (g) {
            case 0 -> PenLook.NIBS;
            case 1 -> PenLook.BANDS.subList(1, PenLook.BANDS.size());
            default -> PenLook.ENDS;
        };
    }

    private static boolean over(float x, float y, int[] c) {
        return x >= c[0] && x < c[0] + SLOT && y >= c[1] && y < c[1] + SLOT;
    }

    private boolean have(PenLook.Part p) {
        var player = Minecraft.getInstance().player;
        Item item = p == null ? null : p.item();
        return item == null || player == null || player.getAbilities().instabuild || player.getInventory().countItem(item) > 0;
    }

    private static int alpha(int argb, float a) {
        return (int) ((argb >>> 24) * a) << 24 | argb & 0xFFFFFF;
    }

    private void label(GuiGraphics g, String key, int x, int y) {
        g.drawString(font, Component.translatable(key), x, y, MUTED, false);
    }

    private void woods(GuiGraphics g) {
        label(g, "screen.witchsatelier.pen_bench.wood", 14, 29);
        String named = null;
        for (int i = 0; i < PenLook.WOODS.size(); i++) {
            PenLook.Part p = PenLook.WOODS.get(i);
            int[] c = woodSlot(i);
            boolean chosen = p.id().equals(wood), hover = hoverWood == i, owned = have(p);
            slot(g, c[0], c[1], SLOT, SLOT);
            woodTile(g, p.id(), c[0] + 2, c[1] + 2, SLOT - 4, wantBranch);
            if (!owned) g.fill(c[0] + 1, c[1] + 1, c[0] + SLOT - 1, c[1] + SLOT - 1, 0xB0140E09);
            if (chosen) frame(g, c[0] - 1, c[1] - 1, SLOT + 2, SLOT + 2, GOLD);
            else if (hover) frame(g, c[0] - 1, c[1] - 1, SLOT + 2, SLOT + 2, CREAM);
            if (chosen || hover) named = p.key();
        }
        // turned or a natural branch
        String[] keys = {"turned", "branch"};
        for (int i = 0; i < 2; i++) {
            int[] r = bodyRect(i);
            boolean on = wantBranch == (i == 1), hover = hoverBody == i;
            button(g, r[0], r[1], r[2], r[3], on ? 0xFF7A5430 : hover ? 0xFF4E3826 : 0xFF3A2A1C, on);
            Component t = Component.translatable("screen.witchsatelier.pen_bench.body." + keys[i]);
            g.drawString(font, t, r[0] + r[2] / 2 - font.width(t) / 2, r[1] + 3 + (on ? 1 : 0), on ? CREAM : MUTED, on);
        }
        if (named != null) {
            int[] r = bodyRect(1);
            g.drawString(font, Component.translatable(named), 14, r[1] + r[3] + 6, CREAM, true);
        }
    }

    /** A wood as a square of pixel art: its planks, or its bark for a branch. */
    static void woodTile(GuiGraphics g, String wood, int x, int y, int s, boolean bark) {
        int base = bark ? PenGeometry.barkColour(wood) : PenGeometry.woodColour(wood);
        for (int j = 0; j < s; j++) for (int i = 0; i < s; i++) {
            int col = base;
            if (bark) {
                if (wood.equals("birch")) {
                    if (PenGeometry.hash(j / 2, 1, 9) % 4 == 0 && (i + j) % 4 != 0) col = 0xFF3A3834;
                } else if (PenGeometry.hash(i, 2, 3) % 3 == 0) col = PenGeometry.shade(base, 0.78f);
            } else {
                // planks: a seam every few rows, streaks of grain along them
                if (j % 5 == 4) col = PenGeometry.shade(base, 0.7f);
                else if (PenGeometry.hash(i / 3, j / 5, 5) % 3 == 0 && PenGeometry.hash(i, j / 5, 7) % 4 != 0) col = PenGeometry.shade(base, 0.88f);
            }
            if (i == 0 || j == 0) col = PenGeometry.shade(col, 1.12f);
            else if (i == s - 1 || j == s - 1) col = PenGeometry.shade(col, 0.82f);
            g.fill(x + i, y + j, x + i + 1, y + j + 1, col);
        }
    }

    private void tray(GuiGraphics g) {
        long now = Util.getMillis();
        PenLook look = look();
        for (int gi = 0; gi < 3; gi++) {
            List<PenLook.Part> parts = group(gi);
            int[] head = traySlot(gi, 0);
            label(g, "screen.witchsatelier.pen_bench." + GROUPS[gi], head[0], head[1] - 11);
            for (int i = 0; i < parts.size(); i++) {
                PenLook.Part p = parts.get(i);
                int[] c = traySlot(gi, i);
                boolean fitted = p.id().equals(gi == 0 ? nib : gi == 1 ? band : end);
                boolean hover = hoverTray == gi && p.id().equals(hoverTrayId);
                slot(g, c[0], c[1], SLOT, SLOT);
                if (hover) g.fill(c[0] + 1, c[1] + 1, c[0] + SLOT - 1, c[1] + SLOT - 1, 0x30FFFFFF);
                if (fitted) frame(g, c[0] - 1, c[1] - 1, SLOT + 2, SLOT + 2, GOLD);
            }
        }
        g.flush();
        Lighting.setupForEntityInInventory();
        for (int gi = 0; gi < 3; gi++) {
            List<PenLook.Part> parts = group(gi);
            for (int i = 0; i < parts.size(); i++) {
                PenLook.Part p = parts.get(i);
                if (dragSlot == gi && p.id().equals(dragId) && !dragFromPen) continue;
                int[] c = traySlot(gi, i);
                mini(g, gi, p.id(), look, c[0] + SLOT / 2f, c[1] + SLOT / 2f, (now % 100000) / 1000f * 0.8f + i * 0.7f, 1);
            }
        }
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        for (int gi = 0; gi < 3; gi++) {
            List<PenLook.Part> parts = group(gi);
            for (int i = 0; i < parts.size(); i++) {
                int[] c = traySlot(gi, i);
                if (!have(parts.get(i))) g.fill(c[0] + 1, c[1] + 1, c[0] + SLOT - 1, c[1] + SLOT - 1, 0xB0140E09);
            }
        }
        g.pose().popPose();
        // the dyes, for a cord, a plume or leather: square pixel tiles
        int[] d0 = dyeSpot(0);
        label(g, "screen.witchsatelier.pen_bench.dye", trayX(), d0[1] - 11);
        for (int i = 0; i < PenLook.DYES.size(); i++) {
            PenLook.Part p = PenLook.DYES.get(i);
            int[] c = dyeSpot(i);
            boolean chosen = p.id().equals(dye), hover = hoverDye == i;
            int col = 0xFF000000 | p.colour();
            g.fill(c[0], c[1], c[0] + DYE, c[1] + DYE, OUTLINE);
            g.fill(c[0] + 1, c[1] + 1, c[0] + DYE - 1, c[1] + DYE - 1, col);
            g.fill(c[0] + 1, c[1] + 1, c[0] + DYE - 1, c[1] + 2, PenGeometry.shade(col, 1.25f));
            g.fill(c[0] + 1, c[1] + DYE - 2, c[0] + DYE - 1, c[1] + DYE - 1, PenGeometry.shade(col, 0.7f));
            if (!have(p)) g.fill(c[0], c[1], c[0] + DYE, c[1] + DYE, 0xB0140E09);
            if (chosen) frame(g, c[0] - 1, c[1] - 1, DYE + 2, DYE + 2, GOLD);
            else if (hover) frame(g, c[0] - 1, c[1] - 1, DYE + 2, DYE + 2, CREAM);
        }
    }

    /** A part as a small 3D model turning slowly, centred at a screen point. */
    private void mini(GuiGraphics g, int slot, String id, PenLook look, float x, float y, float spin, float size) {
        PoseStack ps = g.pose();
        ps.pushPose();
        float anchor, scale;
        switch (slot) {
            case 0 -> {
                anchor = 0.8f;
                scale = 4.6f;
            }
            case 1 -> {
                anchor = PenGeometry.bandY(0) + 0.5f;
                scale = 8f;
            }
            default -> {
                anchor = PenGeometry.BODY_TO + switch (id) {
                    case "feather" -> -2.6f;
                    case "tassel" -> -1.2f;
                    case "gem" -> 1.1f;
                    default -> 0.3f;
                };
                scale = switch (id) {
                    case "feather" -> 2.7f;
                    case "tassel" -> 4.2f;
                    case "gem" -> 5.5f;
                    default -> 13f;
                };
            }
        }
        scale *= size;
        ps.translate(x, y, 150);
        ps.scale(scale * 16, -scale * 16, scale * 16);
        ps.mulPose(Axis.XP.rotation(0.35f));
        if (slot == 1) ps.mulPose(Axis.YP.rotation(spin));
        else {
            // laid at a slant and turned about its own length, so it never goes edge-on; a plume only rocks
            ps.mulPose(Axis.ZP.rotationDegrees(slot == 0 ? -55 : -30));
            ps.mulPose(Axis.YP.rotation(id.equals("feather") ? 0.5f * (float) Math.sin(spin) - 0.2f : spin));
        }
        ps.translate(-0.5f, -anchor / 16, -0.5f);
        VertexConsumer vc = PenGeometry.buffer(g.bufferSource());
        // the tray shows each part on a turned blank's end, so a plain end shows its knob even beside a branch
        PenLook shown = slot == 1 ? new PenLook(look.wood(), PenLook.blank(), "iron", id, "plain", 0, look.dye())
                : look.branch() ? new PenLook(look.wood(), PenLook.blank(), look.nib(), look.band(), look.end(), look.bandAt(), look.dye()) : look;
        drawPart(ps, vc, shown, slot, id, 0xF000F0, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    private void renderDragged(GuiGraphics g) {
        if (dragSlot < 0 || snapValid) return;
        Lighting.setupForEntityInInventory();
        mini(g, dragSlot, dragId, look(), mx, my, Util.getMillis() / 1000f * 2, 1.4f);
        g.flush();
        Lighting.setupFor3DItems();
    }

    private void renderFlights(GuiGraphics g) {
        if (flights.isEmpty()) return;
        Lighting.setupForEntityInInventory();
        for (Flight f : flights) {
            float e = ease(f.t / 0.35f);
            mini(g, f.slot, f.id, look(), Mth.lerp(e, f.x0, f.x1), Mth.lerp(e, f.y0, f.y1) - (float) Math.sin(e * Math.PI) * 14,
                    f.t * 6, Mth.lerp(e, 1.4f, 1));
        }
        g.flush();
        Lighting.setupFor3DItems();
    }

    // ---- the tools and the finishing button

    private static final String[] TOOL_KEYS = {"whittle", "build", "round", "face"};

    /** The tool control at the top: Whittle and Build up, then Round and One face, as words. */
    private int[] toolChip(int i) {
        int[] w = new int[4];
        for (int j = 0; j < 4; j++) w[j] = font.width(Component.translatable("screen.witchsatelier.pen_bench.tool." + TOOL_KEYS[j])) + 18;
        int gap = 10, total = w[0] + w[1] + w[2] + w[3] + 3 * 2 + gap;
        int x = Math.max(8 + font.width(title) + 16, cx0 - total / 2);
        for (int j = 0; j < i; j++) x += w[j] + (j == 1 ? gap : 2);
        return new int[]{x, 5, w[i], 16};
    }

    private void tools(GuiGraphics g) {
        for (int i = 0; i < 4; i++) {
            int[] c = toolChip(i);
            boolean on = i < 2 ? tool == i : round == (i == 2);
            boolean hover = mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3];
            button(g, c[0], c[1], c[2], c[3], on ? 0xFF7A5430 : hover ? 0xFF4E3826 : 0xFF3A2A1C, on);
            int col = on ? CREAM : hover ? 0xFFC9B898 : MUTED, dy = on ? 1 : 0;
            icon(g, i, c[0] + 7, c[1] + 7 + dy, col);
            g.drawString(font, Component.translatable("screen.witchsatelier.pen_bench.tool." + TOOL_KEYS[i]), c[0] + 14, c[1] + 4 + dy, col, on);
        }
    }

    /** Small drawn tool marks: 0 a knife, 1 a mound of wood, 2 a ring (round), 3 a flat face. */
    static void icon(GuiGraphics g, int which, int x, int y, int c) {
        switch (which) {
            case 0 -> {
                g.fill(x - 4, y, x + 1, y + 1, c);
                g.fill(x + 1, y - 1, x + 4, y + 2, c);
            }
            case 1 -> {
                g.fill(x - 4, y + 1, x + 4, y + 2, c);
                g.fill(x - 2, y - 1, x + 2, y + 1, c);
                g.fill(x - 1, y - 2, x + 1, y - 1, c);
            }
            case 2 -> {
                g.fill(x - 2, y - 3, x + 2, y - 2, c);
                g.fill(x - 2, y + 2, x + 2, y + 3, c);
                g.fill(x - 3, y - 2, x - 2, y + 2, c);
                g.fill(x + 2, y - 2, x + 3, y + 2, c);
            }
            default -> {
                g.fill(x - 3, y - 3, x - 2, y + 3, c);
                g.fill(x - 2, y - 3, x + 3, y - 2, c);
                g.fill(x - 2, y + 2, x + 3, y + 3, c);
            }
        }
    }

    private int[] finishRect() {
        // at the foot of the left panel, under the body choice and the wood's name
        int[] r = bodyRect(1);
        return new int[]{14, r[1] + r[3] + 18, 3 * PITCH - GAP, 18};
    }

    private boolean canFinish() {
        return !wood.isEmpty() && !nib.isEmpty() && finishing < 0;
    }

    private void finishButton(GuiGraphics g) {
        int[] b = finishRect();
        boolean ok = canFinish(), hover = ok && mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
        button(g, b[0], b[1], b[2], b[3], ok ? (hover ? 0xFF4F8240 : 0xFF3F6B34) : 0xFF3A2A1C, false);
        Component t = Component.translatable("screen.witchsatelier.pen_bench.finish");
        g.drawString(font, t, b[0] + b[2] / 2 - font.width(t) / 2, b[1] + 5, ok ? CREAM : MUTED, ok);
    }

    private void hints(GuiGraphics g) {
        List<HintBar.Hint> h = new ArrayList<>();
        Component title;
        int iconKind;
        if (finishing >= 0) {
            bar.render(g, font, width, height, false, Component.empty(), List.of(), null);
            return;
        }
        if (wood.isEmpty()) {
            title = Component.translatable("screen.witchsatelier.pen_bench.empty");
            h.add(new HintBar.Hint(HintBar.key("lmb"), Component.translatable("hint.witchsatelier.pen.choose_wood")));
            iconKind = -1;
        } else if (dragSlot >= 0) {
            title = Component.translatable(PenLook.find(dragSlot == 0 ? PenLook.NIBS : dragSlot == 1 ? PenLook.BANDS : PenLook.ENDS, dragId).key());
            h.add(new HintBar.Hint(HintBar.key("release"), Component.translatable(snapValid ? "hint.witchsatelier.pen.fit"
                    : dragFromPen ? "hint.witchsatelier.pen.take_off" : "hint.witchsatelier.pen.put_back")));
            iconKind = -1;
        } else if (hoverTwig >= 0) {
            title = Component.translatable("screen.witchsatelier.pen_bench.twig");
            h.add(new HintBar.Hint(HintBar.key("lmb"), Component.translatable("hint.witchsatelier.pen.snap")));
            iconKind = 1;
        } else if (selected >= 0) {
            title = Component.translatable("hint.witchsatelier.pen.selected." + GROUPS[selected]);
            h.add(new HintBar.Hint(HintBar.key("drag"), Component.translatable(selected == 1 ? "hint.witchsatelier.pen.slide" : "hint.witchsatelier.pen.drag_off")));
            h.add(new HintBar.Hint(HintBar.key("del"), Component.translatable("hint.witchsatelier.pen.take_off")));
            iconKind = -1;
        } else {
            title = Component.translatable("screen.witchsatelier.pen_bench.tool." + (tool == 0 ? "whittle" : "build"))
                    .append(" · ").append(Component.translatable("screen.witchsatelier.pen_bench.tool." + (round ? "round" : "face")));
            h.add(new HintBar.Hint(HintBar.key("lmb"), Component.translatable(tool == 0 ? "hint.witchsatelier.pen.whittle" : "hint.witchsatelier.pen.build")));
            h.add(new HintBar.Hint(HintBar.key("rmb"), Component.translatable("hint.witchsatelier.pen.turn")));
            h.add(new HintBar.Hint(HintBar.key("scroll"), Component.translatable("hint.witchsatelier.pen.zoom")));
            h.add(new HintBar.Hint(HintBar.key("tab"), Component.translatable("hint.witchsatelier.pen.tool")));
            h.add(new HintBar.Hint("R", Component.translatable("hint.witchsatelier.pen.round")));
            iconKind = tool;
        }
        int ik = iconKind;
        bar.render(g, font, width, height, opened > 0.5f, title, h, (gg, at) -> {
            if (ik >= 0) icon(gg, ik, at[0], at[1], INK);
            else gg.renderItem(new ItemStack(ModItems.INK_PEN.get()), at[0] - 8, at[1] - 8);
        });
    }

    // ---- motion

    private void step() {
        long now = Util.getMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float dx = Float.isNaN(lastMx) ? 0 : mx - lastMx, dy = Float.isNaN(lastMx) ? 0 : my - lastMy;
        lastMx = mx;
        lastMy = my;
        for (float left = dt; left > 0; left -= 0.008f) {
            float h = Math.min(0.008f, left);
            openedV += (140 * (1 - opened) - 2 * (float) Math.sqrt(140) * 0.6f * openedV) * h;
            opened += openedV * h;
            blankInV += (160 * (1 - blankIn) - 2 * (float) Math.sqrt(160) * 0.45f * blankInV) * h;
            blankIn += blankInV * h;
        }
        // zooming springs to its mark, about the point under the wheel
        float before = zoom;
        zoom += (zoomTo - zoom) * Math.min(1, dt * 12);
        if (before != zoom) {
            float r = zoom / before;
            panX = (zoomAtX - cx0) - ((zoomAtX - cx0) - panX) * r;
            panY = (zoomAtY - cy0) - ((zoomAtY - cy0) - panY) * r;
        }
        if (mmb) {
            panX += dx;
            panY += dy;
        }
        // turning: dragged it follows the hand, let go it spins on and slowly settles
        boolean turning = rmb || lmbMode == 2;
        if (turning && dt > 0) {
            spinY = spinY * 0.5f + (dx * 0.011f / dt) * 0.5f;
            spinX = spinX * 0.5f + (dy * 0.011f / dt) * 0.5f;
        } else {
            float damp = (float) Math.exp(-3.2f * dt);
            spinX *= damp;
            spinY *= damp;
        }
        if (finishing < 0 && (Math.abs(spinX) > 1e-4f || Math.abs(spinY) > 1e-4f)) {
            Quaternionf r = new Quaternionf().rotateY(spinY * dt).rotateX(spinX * dt);
            r.mul(turn, turn);
            turn.normalize();
        }
        for (int i = 0; i < 3; i++) if (pop[i] >= 0) pop[i] = pop[i] + dt > 1.2f ? -1 : pop[i] + dt;
        flights.removeIf(f -> (f.t += dt) > 0.35f);
        shavings.removeIf(s -> s.step(dt));
        if (finishing >= 0) finishStep(dt);
        else {
            layout();
            hover();
            if (lmbMode == 1) shape(dt);
            if (dragSlot >= 0) snap();
            if (lmbMode == 0 && lmb && dragSlot < 0 && Math.hypot(mx - pressX, my - pressY) > 3 && selected >= 0 && hoverPart == selected) startDragFromPen();
        }
    }

    private void hover() {
        hoverSeg = hoverSide = hoverPart = hoverTray = hoverWood = hoverDye = hoverBody = hoverTwig = -1;
        hoverTrayId = null;
        for (int i = 0; i < PenLook.DYES.size(); i++) {
            int[] c = dyeSpot(i);
            if (mx >= c[0] - 1 && mx < c[0] + DYE + 1 && my >= c[1] - 1 && my < c[1] + DYE + 1) hoverDye = i;
        }
        if (hoverDye >= 0) return;
        for (int i = 0; i < 2; i++) {
            int[] r = bodyRect(i);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) hoverBody = i;
        }
        if (hoverBody >= 0) return;
        for (int i = 0; i < PenLook.WOODS.size(); i++) if (over(mx, my, woodSlot(i))) hoverWood = i;
        for (int gi = 0; gi < 3; gi++) {
            List<PenLook.Part> parts = group(gi);
            for (int i = 0; i < parts.size(); i++) if (over(mx, my, traySlot(gi, i))) {
                hoverTray = gi;
                hoverTrayId = parts.get(i).id();
            }
        }
        if (hoverWood >= 0 || hoverTray >= 0) return;
        float[][] ray = rayAt(mx, my);
        hoverPart = hitPart(ray);
        if (hoverPart >= 0) return;
        hoverTwig = hitTwig(ray);
        if (hoverTwig >= 0) return;
        float[] b = hitBody(ray);
        if (b != null) {
            hoverSeg = (int) b[0];
            hoverSide = (int) b[1] < 4 ? (int) b[1] : -1;
        }
    }

    /** The tool at work on the piece under it: wood comes off (or goes back on) round the body or on that face. */
    private void shape(float dt) {
        if (hoverSeg < 0 || (!round && hoverSide < 0)) return;
        float f = (hoverSeg + 0.5f) / PenGeometry.SEGMENTS * (PenLook.SAMPLES - 1);
        float sign = tool == 0 ? -1 : 1, changed = 0;
        byte[] cap = branch ? PenLook.branchBlank(wood) : null;
        for (int j = 0; j < PenLook.SAMPLES; j++) {
            float w = Math.max(0, 1 - Math.abs(j - f) / 1.6f);
            if (w <= 0) continue;
            for (int side = 0; side < PenLook.SIDES; side++) {
                if (!round && side != hoverSide) continue;
                int at = side * PenLook.SAMPLES + j;
                float was = prof[at];
                float most = cap == null ? 1 : Byte.toUnsignedInt(cap[at]) / 255f;
                prof[at] = Mth.clamp(was + sign * SHAPE_RATE * dt * w, PenLook.MIN_RADIUS / 255f, Math.max(PenLook.MIN_RADIUS / 255f, most));
                changed += Math.abs(prof[at] - was);
            }
        }
        if (changed <= 1e-5f) return;
        dirty = true;
        // where the tool is, in the view: shavings curl off there, or wood gathers in
        float[][] ray = rayAt(mx, my);
        float[] hb = hitBody(ray);
        if (hb == null) return;
        float t = hb[2];
        float px = ray[0][0] + ray[1][0] * t, py = ray[0][1] + ray[1][1] * t, pz = ray[0][2] + ray[1][2] * t;
        int face = (int) hb[1];
        float nx = face == 0 ? 1 : face == 1 ? -1 : 0, nz = face == 2 ? 1 : face == 3 ? -1 : 0;
        Vector3f at = new Vector3f(px - 8, py - MID, pz - 8).rotate(turn);
        Vector3f n = new Vector3f(nx, 0, nz).rotate(turn);
        int colour = PenGeometry.woodColour(wood);
        if (rnd.nextFloat() > 0.45f) return;
        int count = 1;
        for (int i = 0; i < count; i++) {
            if (tool == 0) {
                Vector3f v = new Vector3f(n).mul(10 + rnd.nextFloat() * 12).add(rnd.nextFloat() * 8 - 4, 10 + rnd.nextFloat() * 10, rnd.nextFloat() * 8 - 4);
                shavings.add(new Shaving(at, v, colour, false));
            } else {
                Vector3f from = new Vector3f(n).mul(3).add(rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1, rnd.nextFloat() * 2 - 1).add(at);
                shavings.add(new Shaving(from, new Vector3f(at).sub(from).mul(4), colour, true));
            }
        }
        long now = Util.getMillis();
        if (now - lastShaveSound > 140) {
            lastShaveSound = now;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(tool == 0 ? SoundEvents.AXE_STRIP : SoundEvents.SAND_PLACE,
                    1.5f + rnd.nextFloat() * 0.3f, 0.14f));
        }
    }

    private void renderShavings(GuiGraphics g) {
        if (shavings.isEmpty()) return;
        PoseStack ps = g.pose();
        Lighting.setupForEntityInInventory();
        VertexConsumer vc = PenGeometry.buffer(g.bufferSource());
        TextureAtlasSprite s = PenGeometry.sprite(PenGeometry.woodTexture(wood.isEmpty() ? "oak" : wood));
        // a shaving is the wood's paler inside
        int curlColour = PenGeometry.mix(PenGeometry.woodColour(wood), 0xFFFFF4E4);
        for (Shaving sh : shavings) {
            ps.pushPose();
            ps.translate(cx0 + panX, cy0 + panY, 220);
            ps.scale(k * 16, -k * 16, k * 16);
            ps.translate(sh.p.x / 16, sh.p.y / 16, sh.p.z / 16);
            ps.mulPose(Axis.YP.rotation(sh.rot));
            ps.mulPose(Axis.XP.rotation(sh.rot * 0.7f));
            float size = sh.size();
            ps.scale(size, size, size);
            // a strip of wood rolling up on itself as it leaves the blade
            float curl = Math.min(1, sh.curl);
            for (int i = 0; i < 5; i++) {
                // whittled wood curls pale; a snapped twig's bark and leaf keep their own colours
                PenGeometry.box(ps, vc, s, -0.35f, -0.04f, -0.18f, 0.35f, 0.04f, 0.18f, sh.colour == PenGeometry.woodColour(wood) ? curlColour : sh.colour,
                        0xF000F0, OverlayTexture.NO_OVERLAY);
                ps.translate(0.3f / 16, 0, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(25 + 45 * curl));
            }
            ps.popPose();
        }
        g.flush();
        Lighting.setupFor3DItems();
    }

    // ---- parts dragged on and off

    private void snap() {
        snapValid = false;
        if (wood.isEmpty()) return;
        float reach = 26 + k * 2;
        switch (dragSlot) {
            case 0 -> {
                float[] tip = screenOf(8, 0.5f, 8);
                snapValid = Math.hypot(mx - tip[0], my - tip[1]) < reach;
            }
            case 2 -> {
                float[] top = screenOf(8, PenGeometry.BODY_TO, 8);
                snapValid = Math.hypot(mx - top[0], my - top[1]) < reach;
            }
            default -> {
                float[] b = hitBody(rayAt(mx, my));
                if (b != null) {
                    snapValid = true;
                    snapAt = Mth.clamp((b[0] + 0.5f) / PenGeometry.SEGMENTS - 0.04f, 0, 0.85f);
                }
            }
        }
    }

    private void startDragFromPen() {
        dragSlot = selected;
        dragId = selected == 0 ? nib : selected == 1 ? band : end;
        dragFromPen = true;
        lmbMode = 3;
    }

    private void drop() {
        int slot = dragSlot;
        String id = dragId;
        if (snapValid) {
            switch (slot) {
                case 0 -> nib = id;
                case 1 -> {
                    band = id;
                    bandAt = snapAt;
                }
                default -> end = id;
            }
            pop[slot] = 0;
            partsUntil = Util.getMillis() + 600;
            PacketDistributor.sendToServer(new Payloads.PenPart(pos, slot, id, slot == 1 ? snapAt : 0));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHAIN_PLACE, 1.7f, 0.5f));
            selected = slot;
        } else {
            if (dragFromPen) {
                switch (slot) {
                    case 0 -> nib = "";
                    case 1 -> band = "none";
                    default -> end = "plain";
                }
                partsUntil = Util.getMillis() + 600;
                PacketDistributor.sendToServer(new Payloads.PenPart(pos, slot, "", 0));
                selected = -1;
            }
            flyHome(slot, id, mx, my);
        }
        dragSlot = -1;
        dragId = null;
        snapValid = false;
    }

    private void flyHome(int slot, String id, float x, float y) {
        List<PenLook.Part> parts = group(slot);
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).id().equals(id)) {
            int[] c = traySlot(slot, i);
            flights.add(new Flight(slot, id, x, y, c[0] + SLOT / 2f, c[1] + SLOT / 2f));
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.4f, 0.4f));
    }

    private void takeOff(int slot) {
        String id = slot == 0 ? nib : slot == 1 ? band : end;
        float[] at = slot == 0 ? screenOf(8, 0.5f, 8) : slot == 1 ? screenOf(8, PenGeometry.bandY(bandAt), 8) : screenOf(8, PenGeometry.BODY_TO, 8);
        switch (slot) {
            case 0 -> nib = "";
            case 1 -> band = "none";
            default -> end = "plain";
        }
        partsUntil = Util.getMillis() + 600;
        PacketDistributor.sendToServer(new Payloads.PenPart(pos, slot, "", 0));
        flyHome(slot, id, at[0], at[1]);
        selected = -1;
    }

    // ---- finishing

    private void finish() {
        if (!canFinish()) return;
        send();
        finished = look();
        finishing = 0;
        selected = -1;
        spinX = spinY = 0;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.6f));
    }

    private final Quaternionf heroFrom = new Quaternionf();

    private void finishStep(float dt) {
        float was = finishing;
        finishing += dt;
        if (was == 0) heroFrom.set(turn);
        // first it comes round to lie across the light, then it turns once, slowly, about the upright
        Quaternionf hero = new Quaternionf().rotateX(0.3f).rotateZ((float) Math.toRadians(-62));
        if (finishing < 0.7f) {
            heroFrom.slerp(hero, ease(finishing / 0.7f), turn);
            panX *= 0.9f;
            panY *= 0.9f;
            zoomTo = 1.1f;
            zoomAtX = cx0;
            zoomAtY = cy0;
        } else if (finishing < 2.8f) {
            // once round about its own length, rocking gently towards the light as it goes
            float e = ease((finishing - 0.7f) / 2.1f);
            new Quaternionf().rotateX(0.25f * (float) Math.sin(e * Math.PI)).mul(hero).rotateY(e * (float) Math.PI * 2, turn);
        }
        if (was < 2.8f && finishing >= 2.8f) PacketDistributor.sendToServer(new Payloads.PenAssemble(pos));
        if (finishing >= 3.3f) onClose();
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ---- input

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = (float) x;
        my = (float) y;
        if (finishing >= 0) return true;
        layout();
        hover();
        if (button == 1) {
            rmb = true;
            return true;
        }
        if (button == 2) {
            mmb = true;
            return true;
        }
        if (button != 0) return super.mouseClicked(x, y, button);
        lmb = true;
        pressX = mx;
        pressY = my;
        for (int i = 0; i < 4; i++) {
            int[] c = toolChip(i);
            if (mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3]) {
                if (i < 2) tool = i;
                else round = i == 2;
                click();
                return true;
            }
        }
        if (hoverDye >= 0) {
            PenLook.Part p = PenLook.DYES.get(hoverDye);
            if (have(p) && !wood.isEmpty()) {
                // a second click on the same dye takes it off again
                dye = p.id().equals(dye) ? "" : p.id();
                partsUntil = Util.getMillis() + 600;
                PacketDistributor.sendToServer(new Payloads.PenPart(pos, 3, dye, 0));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.DYE_USE, 1.2f, 0.5f));
            }
            return true;
        }
        if (hoverBody >= 0) {
            boolean want = hoverBody == 1;
            if (want != wantBranch) {
                wantBranch = want;
                click();
                // the blank in the vise is swapped for the other body of the same wood
                if (!wood.isEmpty()) blankOf(wood);
            }
            return true;
        }
        if (hoverTwig >= 0) {
            snapTwig(hoverTwig);
            return true;
        }
        int[] f = finishRect();
        if (mx >= f[0] && mx < f[0] + f[2] && my >= f[1] && my < f[1] + f[3]) {
            finish();
            return true;
        }
        if (hoverWood >= 0) {
            PenLook.Part p = PenLook.WOODS.get(hoverWood);
            if (have(p) && (!p.id().equals(wood) || branch != wantBranch)) {
                blankOf(p.id());
                click();
            }
            return true;
        }
        if (hoverTray >= 0) {
            PenLook.Part p = PenLook.find(hoverTray == 0 ? PenLook.NIBS : hoverTray == 1 ? PenLook.BANDS : PenLook.ENDS, hoverTrayId);
            if (have(p) && !wood.isEmpty()) {
                dragSlot = hoverTray;
                dragId = hoverTrayId;
                dragFromPen = false;
                lmbMode = 3;
                selected = -1;
            }
            return true;
        }
        if (hoverPart >= 0) {
            selected = hoverPart;
            return true;
        }
        selected = -1;
        lmbMode = hoverSeg >= 0 ? 1 : 2;
        return true;
    }

    /** Asks for a fresh blank of that wood, turned or a branch as chosen. */
    private void blankOf(String id) {
        PacketDistributor.sendToServer(new Payloads.PenBlank(pos, (wantBranch ? PenMaking.BRANCH : "") + id));
    }

    /** Snaps a twig off the branch: a crisp crack, bits of bark and leaf, and it is gone. */
    private void snapTwig(int k) {
        PenLook look = look();
        float[] b = PenGeometry.twigBounds(look, k);
        twigs &= ~(1 << k);
        twigsUntil = Util.getMillis() + 800;
        PacketDistributor.sendToServer(new Payloads.PenPart(pos, 4, "", k));
        var sm = Minecraft.getInstance().getSoundManager();
        sm.play(SimpleSoundInstance.forUI(SoundEvents.BAMBOO_BREAK, 1.6f + rnd.nextFloat() * 0.2f, 0.6f));
        sm.play(SimpleSoundInstance.forUI(SoundEvents.AZALEA_LEAVES_BREAK, 1.4f, 0.35f));
        if (b == null) return;
        Vector3f at = new Vector3f((b[0] + b[3]) / 2 - 8, (b[1] + b[4]) / 2 - MID, (b[2] + b[5]) / 2 - 8).rotate(turn);
        PenLook.Twig t = PenLook.twigsOf(wood).get(k);
        int leaf = t.tip().equals("blossom") ? 0xFFF2A9C8 : t.tip().isEmpty() ? PenGeometry.barkColour(wood) : PenGeometry.leafColour(wood);
        for (int i = 0; i < 6; i++) {
            Vector3f v = new Vector3f(rnd.nextFloat() * 24 - 12, 8 + rnd.nextFloat() * 14, rnd.nextFloat() * 24 - 12);
            shavings.add(new Shaving(new Vector3f(at), v, i % 2 == 0 ? leaf : PenGeometry.barkColour(wood), false));
        }
    }

    private void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.5f));
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        mx = (float) x;
        my = (float) y;
        if (button == 1) rmb = false;
        if (button == 2) mmb = false;
        if (button == 0) {
            lmb = false;
            if (dragSlot >= 0) {
                snap();
                drop();
            }
            if (lmbMode == 1) send();
            lmbMode = 0;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (finishing >= 0 || sy == 0) return true;
        zoomTo = Mth.clamp(zoomTo * (float) Math.pow(1.15, sy), 0.7f, 4f);
        zoomAtX = (float) x;
        zoomAtY = (float) y;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (finishing >= 0) return true;
        if (key == GLFW.GLFW_KEY_TAB) {
            tool = 1 - tool;
            click();
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) {
            round = !round;
            click();
            return true;
        }
        if ((key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) && selected >= 0) {
            takeOff(selected);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER) {
            finish();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ---- for the visual check's films

    public void debugMouse(float x, float y) {
        debugX = Math.round(x);
        debugY = Math.round(y);
    }

    /** A point on a face of the body (0 +x, 1 -x, 2 +z, 3 -z) at {@code t} along it, on the screen. */
    public float[] debugBody(float t, int side) {
        layout();
        PenLook look = look();
        float y = PenGeometry.BODY_FROM + (PenGeometry.BODY_TO - PenGeometry.BODY_FROM) * t;
        float r = PenGeometry.halfSide(look, side, t);
        float x = side == 0 ? 8 + r : side == 1 ? 8 - r : 8, z = side == 2 ? 8 + r : side == 3 ? 8 - r : 8;
        float[] s = screenOf(x, y, z);
        return new float[]{s[0], s[1]};
    }

    public float[] debugTray(int group, String id) {
        List<PenLook.Part> parts = group(group);
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).id().equals(id)) {
            int[] c = traySlot(group, i);
            return new float[]{c[0] + SLOT / 2f, c[1] + SLOT / 2f};
        }
        return new float[]{0, 0};
    }

    public float[] debugWood(String id) {
        for (int i = 0; i < PenLook.WOODS.size(); i++) if (PenLook.WOODS.get(i).id().equals(id)) {
            int[] c = woodSlot(i);
            return new float[]{c[0] + SLOT / 2f, c[1] + SLOT / 2f};
        }
        return new float[]{0, 0};
    }

    public float[] debugFinish() {
        int[] f = finishRect();
        return new float[]{f[0] + f[2] / 2f, f[1] + f[3] / 2f};
    }

    public float[] debugPartOnPen(int slot) {
        layout();
        float[] s = slot == 0 ? screenOf(8, 0.4f, 8) : slot == 1 ? screenOf(8, PenGeometry.bandY(bandAt) + 0.5f, 8)
                : screenOf(8, PenGeometry.BODY_TO + (end.equals("feather") ? -2.5f : 0.6f), 8);
        return new float[]{s[0], s[1]};
    }

    /** The middle of a body choice: 0 turned, 1 a branch. */
    public float[] debugBodyChoice(int i) {
        int[] r = bodyRect(i);
        return new float[]{r[0] + r[2] / 2f, r[1] + r[3] / 2f};
    }

    /** Where twig {@code k} is on the screen (its middle), or null when it is off. */
    public float[] debugTwig(int k) {
        layout();
        PenLook look = look();
        if (!look.twigOn(k)) return null;
        float[] b = PenGeometry.twigBounds(look, k);
        float[] sc = screenOf((b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2);
        return new float[]{sc[0], sc[1]};
    }

    public float[] debugCentre() {
        return new float[]{cx0, cy0};
    }

    public void debugTool(int tool, boolean round) {
        this.tool = tool;
        this.round = round;
    }

    /** Puts the view's turn straight to a quaternion's (for the start of a film). */
    public void debugTurn(Quaternionf q) {
        turn.set(q);
        spinX = spinY = 0;
    }

    // ---- small moving things

    private static final class Flight {
        final int slot;
        final String id;
        final float x0, y0, x1, y1;
        float t;

        Flight(int slot, String id, float x0, float y0, float x1, float y1) {
            this.slot = slot;
            this.id = id;
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
        }
    }

    /** A shaving in the view's space (pen pixels, y up): curling as it springs off, then falling out of the light. */
    private static final class Shaving {
        final Vector3f p, v;
        final int colour;
        final boolean gathering;
        float rot, spin, curl, curlV, age;

        Shaving(Vector3f p, Vector3f v, int colour, boolean gathering) {
            this.p = new Vector3f(p);
            this.v = v;
            this.colour = colour;
            this.gathering = gathering;
            this.rot = (float) (Math.random() * 6.28);
            this.spin = (float) (Math.random() * 8 - 4);
        }

        float size() {
            if (gathering) return Math.max(0.05f, 1 - age / 0.25f) * 0.8f;
            return age > 0.75f ? Math.max(0.05f, 1 - (age - 0.75f) / 0.35f) : 1;
        }

        /** Moves it on; true once it is gone. */
        boolean step(float dt) {
            age += dt;
            if (gathering) {
                p.add(new Vector3f(v).mul(dt));
                return age > 0.25f;
            }
            for (float left = dt; left > 0; left -= 0.008f) {
                float h = Math.min(0.008f, left);
                curlV += (90 * (1 - curl) - 7 * curlV) * h;
                curl += curlV * h;
                v.y -= 60 * h;
                v.mul(1 - 1.2f * h);
                p.add(v.x * h, v.y * h, v.z * h);
                rot += spin * h;
            }
            return age > 1.1f;
        }
    }
}
