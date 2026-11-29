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

/** Draws a plate's glyph on its face: ink while dark, glowing in its element's colour while its spell shines. */
public class GlyphPlateRenderer implements BlockEntityRenderer<GlyphPlateBlockEntity> {
    private static final int SPENT = 0xFF5A5A60;

    public GlyphPlateRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(GlyphPlateBlockEntity be, float pt, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (be.page().isEmpty() || be.getLevel() == null) return;
        BlockState state = be.getBlockState();
        if (!state.is(com.fimkov.witchsatelier.registry.ModBlocks.GLYPH_PLATE.get())) return;
        GlyphPlateBlock.Frame f = GlyphPlateBlock.frame(state);
        Vec3 c = GlyphPlateBlock.faceCenter(be.getBlockPos(), state).subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        boolean lit = state.getValue(GlyphPlateBlock.LIT) && be.color() != 0;
        double time = be.getLevel().getGameTime() + pt;
        double breath = 0.5 + 0.5 * Math.sin(time * 0.07 + be.getBlockPos().asLong());
        float s = (float) GlyphPlateBlock.DRAW_SCALE;
        float w = (float) (PageService.PAGE_INK * s);

        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        for (PageStroke st : be.page().strokes()) {
            if (st.ink().invisible && !lit) continue;
            if (lit) {
                line(vc, m, f, c, st.pts(), s, w * 2.8f, 0.004, withAlpha(be.color(), (int) (40 + 40 * breath)));
                line(vc, m, f, c, st.pts(), s, w, 0.006, 0xFF000000 | mix(st.ink().color, be.color(), 0.55 + 0.25 * breath));
            } else {
                line(vc, m, f, c, st.pts(), s, w, 0.004, be.spent() ? SPENT : st.ink().color | 0xFF000000);
            }
        }
    }

    private static void line(VertexConsumer vc, Matrix4f m, GlyphPlateBlock.Frame f, Vec3 c, float[] pts, float s, float w,
                             double lift, int argb) {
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
            vertex(vc, m, base.add(f.planeVector(x0 - nx, y0 - ny)), argb);
            vertex(vc, m, base.add(f.planeVector(x0 + nx, y0 + ny)), argb);
            vertex(vc, m, base.add(f.planeVector(x1 + nx, y1 + ny)), argb);
            vertex(vc, m, base.add(f.planeVector(x1 - nx, y1 - ny)), argb);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, int argb) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(argb);
    }

    private static int withAlpha(int rgb, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    private static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
