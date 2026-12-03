package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.DrawingSheetBlock;
import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws the ink on a Drawing Sheet, over a faint wash of the glyph's colour while it reads. */
public class DrawingSheetRenderer implements BlockEntityRenderer<DrawingSheetBlockEntity> {
    public DrawingSheetRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(DrawingSheetBlockEntity be, float pt, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        if (be.page().isEmpty()) return;
        BlockState state = be.getBlockState();
        if (!state.is(ModBlocks.DRAWING_SHEET.get())) return;
        GlyphPlateBlock.Frame f = DrawingSheetBlock.frame(state);
        Vec3 c = new Vec3(0.5, DrawingSheetBlock.PAPER_TOP, 0.5);
        float s = (float) DrawingSheetBlock.DRAW_SCALE;
        float w = (float) (PageService.PAGE_INK * s);
        int glow = be.glow();

        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        if (glow != 0) {
            for (PageStroke st : be.page().strokes()) {
                if (!st.ink().invisible) GlyphPlateRenderer.line(vc, m, f, c, st.pts(), s, w * 2.6f, 0.003, GlyphPlateRenderer.withAlpha(glow, 70));
            }
        }
        for (PageStroke st : be.page().strokes()) {
            if (st.ink().invisible) continue;
            GlyphPlateRenderer.line(vc, m, f, c, st.pts(), s, w, 0.005, st.ink().color | 0xFF000000);
        }
    }
}
