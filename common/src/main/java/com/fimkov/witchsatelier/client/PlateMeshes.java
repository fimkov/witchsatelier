package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The glyphs on Glyph Plates, kept on the graphics card per plate and rebuilt only when the plate's page, place or
 * state changes. The block entity renderer only notes each plate it is asked to draw, with the matrices it would have
 * been drawn with; the noted plates are drawn when that pass's block entities are done.
 *
 * <p>Whatever buffer the renderer is handed (in the pack, Iris wraps it to tag block entities, with or without a shader
 * pack: {@code net.irisshaders.iris.layer.BufferSourceWrapper}), the glyph is drawn the same way. Where it cannot be
 * drawn from the card (a shader pack, Iris's shadow map, a ship, a turned pose), its kept lines are copied into that
 * buffer instead of being worked out again.
 */
final class PlateMeshes {
    private PlateMeshes() {}

    private static final Map<GlyphPlateBlockEntity, Kept> KEPT = new IdentityHashMap<>();
    private static final List<Noted> NOTED = new ArrayList<>();
    private static int notedCount;
    private static long frame;
    /** Set when noted plates were never drawn (no stage event came after them): plates are copied into the frame's buffer from then on. */
    static boolean broken;

    /** One plate's meshes: unlit ink, lit glow, and lit core lines per ink colour. */
    private static final class Kept {
        Page page;
        BlockState state;
        Boolean onShip;
        InkMesh unlit;
        boolean unlitSpent, unlitOpen;
        InkMesh glow;
        int[] coreInk;
        InkMesh[] core;
        long lastUsed;

        void close() {
            if (unlit != null) unlit.close();
            if (glow != null) glow.close();
            if (core != null) for (InkMesh m : core) if (m != null) m.close();
            unlit = glow = null;
            core = null;
            coreInk = null;
        }
    }

    /** A plate to draw at the end of this pass's block entities. */
    private static final class Noted {
        Kept kept;
        GlyphPlateBlockEntity be;
        final Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
        float dx, dy, dz;
        boolean lit;
        int glowArgb, coreMix;
        double coreT;
    }

    /**
     * Notes the plate for this pass if it can be drawn from the card; false when the caller must write it into the
     * frame's buffer (the pose is not a plain move, a shader pack or its shadow map draws, the plate rides a ship, or
     * drawing from the card has given up).
     */
    static boolean note(GlyphPlateBlockEntity be, Matrix4f pose, boolean lit, int glowArgb, int coreMix, double coreT) {
        if (broken || !InkCache.enabled || !inLevel || !plainMove(pose) || InkCache.shadowPass() || InkMesh.packDraws()) return false;
        Kept k = kept(be);
        // a plate riding a Create contraption is a block entity of the contraption's own render level, at its place on
        // the contraption: never on a ship there
        if (k.onShip == null) k.onShip = be.getLevel() == net.minecraft.client.Minecraft.getInstance().level
                && com.fimkov.witchsatelier.compat.Ships.onShip(be.getLevel(), be.getBlockPos());
        if (k.onShip) return false;
        k.lastUsed = frame;
        if (notedCount == NOTED.size()) NOTED.add(new Noted());
        Noted n = NOTED.get(notedCount++);
        n.kept = k;
        n.modelView.set(RenderSystem.getModelViewMatrix());
        n.projection.set(RenderSystem.getProjectionMatrix());
        n.dx = pose.m30();
        n.dy = pose.m31();
        n.dz = pose.m32();
        n.lit = lit;
        n.glowArgb = glowArgb;
        n.coreMix = coreMix;
        n.coreT = coreT;
        n.be = be;
        return true;
    }

    /** The plate's kept meshes, let go when its page or block state changed. */
    private static Kept kept(GlyphPlateBlockEntity be) {
        Kept k = KEPT.get(be);
        if (k == null) KEPT.put(be, k = new Kept());
        BlockState state = be.getBlockState();
        if (k.page != be.page() || k.state != state) {
            k.close();
            k.page = be.page();
            k.state = state;
            k.onShip = null;
        }
        k.lastUsed = frame;
        return k;
    }

    /**
     * Copies the plate's kept lines into {@code vc} through {@code pose}, as the per-frame renderer wrote them (where
     * they are not drawn from the graphics card: under a shader pack, in its shadow map, on a ship).
     */
    static void emit(GlyphPlateBlockEntity be, VertexConsumer vc, Matrix4f pose, boolean lit, int glowArgb, int coreMix, double coreT) {
        Kept k = kept(be);
        if (!lit) {
            InkMesh m = unlit(k, be);
            if (m != null) m.emit(vc, pose, 0, 0, 0, 0xFFFFFFFF);
            return;
        }
        InkMesh g = glow(k, be);
        if (g != null) g.emit(vc, pose, 0, 0, 0, glowArgb);
        core(k, be);
        for (int c = 0; c < k.core.length; c++) {
            if (k.core[c] != null) k.core[c].emit(vc, pose, 0, 0, 0, 0xFF000000 | GlyphPlateRenderer.mix(k.coreInk[c], coreMix, coreT));
        }
    }

    private static boolean plainMove(Matrix4f m) {
        return m.m00() == 1 && m.m11() == 1 && m.m22() == 1 && m.m33() == 1
                && m.m01() == 0 && m.m02() == 0 && m.m03() == 0
                && m.m10() == 0 && m.m12() == 0 && m.m13() == 0
                && m.m20() == 0 && m.m21() == 0 && m.m23() == 0;
    }

    /** Between the level's first stage event and its last: block entities drawn elsewhere (a GUI scene) are not noted. */
    private static boolean inLevel;

    static void onRenderLevel(RenderLevelStageEvent e) {
        if (com.fimkov.witchsatelier.client.fx.LabyrinthFall.hides()) return;
        var st = e.getStage();
        if (st == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || st == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || st == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            drawNoted();
        }
        inLevel = st != RenderLevelStageEvent.Stage.AFTER_LEVEL;
    }

    /**
     * Once a frame: noted plates nobody drew mean the stage events are not reached here; and old meshes are let go
     * (a plate on a Create contraption is never marked removed: its meshes go once it has not been drawn for a while).
     */
    static void endFrame() {
        inLevel = false;
        if (notedCount > 0) {
            if (!broken) WitchsAtelier.LOGGER.warn("Glyph Plates noted but never drawn; writing them into the frame's buffer from now on");
            broken = true;
            clearNoted();
        }
        frame++;
        if ((frame & 255) == 0) {
            Iterator<Map.Entry<GlyphPlateBlockEntity, Kept>> it = KEPT.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (frame - en.getValue().lastUsed > 600 || en.getKey().isRemoved()) {
                    en.getValue().close();
                    it.remove();
                }
            }
        }
    }

    /** Lets every kept mesh go, with the plates (and so the level) they hold: on leaving a world or changing level. */
    static void clear() {
        clearNoted();
        PlateFlap.clear();
        for (Kept k : KEPT.values()) k.close();
        KEPT.clear();
    }

    private static void clearNoted() {
        for (int i = 0; i < notedCount; i++) {
            NOTED.get(i).kept = null;
            NOTED.get(i).be = null;
        }
        notedCount = 0;
    }

    private static void drawNoted() {
        if (notedCount == 0) return;
        try {
            InkMesh.begin();
            try {
                // the glow of every lit plate first, then the lines over it, as the sorted per-frame quads came out
                for (int i = 0; i < notedCount; i++) {
                    Noted n = NOTED.get(i);
                    GlyphPlateBlockEntity be = n.be;
                    if (be == null) continue;
                    if (!n.lit) {
                        InkMesh m = unlit(n.kept, be);
                        if (m != null) m.draw(n.modelView, n.projection, n.dx, n.dy, n.dz, 0xFFFFFFFF);
                    } else {
                        InkMesh g = glow(n.kept, be);
                        if (g != null) g.draw(n.modelView, n.projection, n.dx, n.dy, n.dz, n.glowArgb);
                    }
                }
                for (int i = 0; i < notedCount; i++) {
                    Noted n = NOTED.get(i);
                    GlyphPlateBlockEntity be = n.be;
                    if (be == null || !n.lit) continue;
                    core(n.kept, be);
                    Kept k = n.kept;
                    for (int c = 0; c < k.core.length; c++) {
                        if (k.core[c] == null) continue;
                        int argb = 0xFF000000 | GlyphPlateRenderer.mix(k.coreInk[c], n.coreMix, n.coreT);
                        k.core[c].draw(n.modelView, n.projection, n.dx, n.dy, n.dz, argb);
                    }
                }
            } finally {
                InkMesh.end();
            }
        } finally {
            clearNoted();
        }
    }

    private static InkMesh unlit(Kept k, GlyphPlateBlockEntity be) {
        boolean spent = be.spent(), open = !be.on();
        if (k.unlit != null && k.unlitSpent == spent && k.unlitOpen == open) return k.unlit;
        if (k.unlit != null) k.unlit.close();
        k.unlitSpent = spent;
        k.unlitOpen = open;
        Geo g = new Geo(be);
        InkMesh.Builder b = InkMesh.builder(0, 0, 0);
        // switched off, the sheet's upper half stands open on its hinge and its ink with it
        for (PlateFlap.Piece pc : PlateFlap.pieces(be.page(), open)) {
            if (pc.stroke().ink().invisible) continue;
            int argb = spent ? GlyphPlateRenderer.SPENT : pc.stroke().ink().color | 0xFF000000;
            PlateFlap.line((x, y, z) -> b.vertex(x, y, z, argb), g.f, g.c, pc, g.s, g.w, 0.004, open ? PlateFlap.REST : 0);
        }
        return k.unlit = b.finish();
    }

    private static InkMesh glow(Kept k, GlyphPlateBlockEntity be) {
        if (k.glow != null) return k.glow;
        Geo g = new Geo(be);
        InkMesh.Builder b = InkMesh.builder(0, 0, 0);
        for (PageStroke st : be.page().strokes()) g.line(b, st.pts(), g.w * 2.8f, 0.004, 0xFFFFFFFF);
        return k.glow = b.finish();
    }

    private static void core(Kept k, GlyphPlateBlockEntity be) {
        if (k.core != null) return;
        List<Integer> inks = new ArrayList<>();
        for (PageStroke st : be.page().strokes()) if (!inks.contains(st.ink().color)) inks.add(st.ink().color);
        k.coreInk = new int[inks.size()];
        k.core = new InkMesh[inks.size()];
        Geo g = new Geo(be);
        for (int c = 0; c < inks.size(); c++) {
            k.coreInk[c] = inks.get(c);
            InkMesh.Builder b = InkMesh.builder(0, 0, 0);
            for (PageStroke st : be.page().strokes())
                if (st.ink().color == k.coreInk[c]) g.line(b, st.pts(), g.w, 0.006, 0xFFFFFFFF);
            k.core[c] = b.finish();
        }
    }

    /** The plate's face in block-local space, as the per-frame renderer works it out. */
    private static final class Geo {
        final GlyphPlateBlock.Frame f;
        final Vec3 c;
        final float s, w;

        Geo(GlyphPlateBlockEntity be) {
            BlockState state = be.getBlockState();
            f = GlyphPlateBlock.frame(state);
            c = GlyphPlateBlock.faceCenter(be.getBlockPos(), state).subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
            s = (float) GlyphPlateBlock.DRAW_SCALE;
            w = (float) (com.fimkov.witchsatelier.glyph.page.PageService.PAGE_INK * s);
        }

        void line(InkMesh.Builder b, float[] pts, float width, double lift, int argb) {
            GlyphPlateRenderer.line((x, y, z) -> b.vertex(x, y, z, argb), f, c, pts, s, width, lift);
        }
    }
}
