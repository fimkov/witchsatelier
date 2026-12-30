package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws a plate's glyph on its face (ink while dark, glowing in its element's colour while its spell shines) and the
 * upper half of its sheet, which lifts while the plate is switched off.
 */
public class GlyphPlateRenderer implements BlockEntityRenderer<GlyphPlateBlockEntity> {
    static final int SPENT = 0xFF5A5A60;

    public GlyphPlateRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(GlyphPlateBlockEntity be, float pt, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) return;
        BlockState state = be.getBlockState();
        if (!state.is(com.fimkov.witchsatelier.registry.ModBlocks.GLYPH_PLATE.get())) return;
        double time = be.getLevel().getGameTime() + pt;
        // the sheet's upper half, lifted while the plate is off (see PlateFlap)
        double angle = PlateFlap.angle(be, time);
        GlyphPlateModels.renderFlap(state, angle, ps, buffers, light, overlay);
        if (be.page().isEmpty()) return;
        GlyphPlateBlock.Frame f = GlyphPlateBlock.frame(state);
        Vec3 c = GlyphPlateBlock.faceCenter(be.getBlockPos(), state).subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        // a cooling combat glyph keeps a faint glow: dimmed, not dark
        boolean cooling = be.cooling() && be.color() != 0;
        boolean lit = (state.getValue(GlyphPlateBlock.LIT) && be.color() != 0) || cooling;
        double breath = 0.5 + 0.5 * Math.sin(time * 0.07 + be.getBlockPos().asLong());
        float s = (float) GlyphPlateBlock.DRAW_SCALE;
        float w = (float) (PageService.PAGE_INK * s);

        Matrix4f m = ps.last().pose();
        int glowArgb = withAlpha(be.color(), cooling ? (int) (6 + 10 * breath) : (int) (40 + 40 * breath));
        double coreT = cooling ? 0.12 + 0.08 * breath : 0.55 + 0.25 * breath;
        // at rest, the glyph's lines are worked out once and kept: drawn from the graphics card after the pass's block
        // entities, or (where that cannot be) copied into this buffer; while the half swings they are drawn afresh
        boolean resting = PlateFlap.resting(be);
        if (resting && PlateMeshes.note(be, m, lit, glowArgb, be.color(), coreT)) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        if (resting && InkCache.enabled) {
            PlateMeshes.emit(be, vc, m, lit, glowArgb, be.color(), coreT);
            return;
        }
        for (PlateFlap.Piece pc : PlateFlap.pieces(be.page(), angle != 0)) {
            PageStroke st = pc.stroke();
            if (st.ink().invisible && !lit) continue;
            if (lit) {
                PlateFlap.line(sink(vc, m, glowArgb), f, c, pc, s, w * 2.8f, 0.004, angle);
                PlateFlap.line(sink(vc, m, 0xFF000000 | mix(st.ink().color, be.color(), coreT)), f, c, pc, s, w, 0.006, angle);
            } else {
                PlateFlap.line(sink(vc, m, be.spent() ? SPENT : st.ink().color | 0xFF000000), f, c, pc, s, w, 0.004, angle);
            }
        }
    }

    /** Where {@link #line} puts its corners (in block-local space). */
    interface Sink {
        void vertex(double x, double y, double z);
    }

    private static Sink sink(VertexConsumer vc, Matrix4f m, int argb) {
        return (x, y, z) -> vc.addVertex(m, (float) x, (float) y, (float) z).setColor(argb);
    }

    static void line(VertexConsumer vc, Matrix4f m, GlyphPlateBlock.Frame f, Vec3 c, float[] pts, float s, float w,
                     double lift, int argb) {
        line(sink(vc, m, argb), f, c, pts, s, w, lift);
    }

    static void line(Sink out, GlyphPlateBlock.Frame f, Vec3 c, float[] pts, float s, float w, double lift) {
        int n = pts.length / 2;
        float hw = w / 2;
        Vec3 base = c.add(f.normal().scale(lift));
        for (int i = 1; i < n; i++) {
            double x0 = pts[(i - 1) * 2] * s, y0 = pts[(i - 1) * 2 + 1] * s, x1 = pts[i * 2] * s, y1 = pts[i * 2 + 1] * s;
            double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-5) continue;
            dx /= len;
            dy /= len;
            x0 -= dx * hw; y0 -= dy * hw; x1 += dx * hw; y1 += dy * hw;
            double nx = -dy * hw, ny = dx * hw;
            corner(out, base, f, x0 - nx, y0 - ny);
            corner(out, base, f, x0 + nx, y0 + ny);
            corner(out, base, f, x1 + nx, y1 + ny);
            corner(out, base, f, x1 - nx, y1 - ny);
        }
    }

    private static void corner(Sink out, Vec3 base, GlyphPlateBlock.Frame f, double u, double v) {
        Vec3 p = base.add(f.planeVector(u, v));
        out.vertex(p.x, p.y, p.z);
    }

    static int withAlpha(int rgb, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
