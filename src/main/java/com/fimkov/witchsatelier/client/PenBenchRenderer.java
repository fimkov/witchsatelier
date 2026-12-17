package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.PenBenchBlock;
import com.fimkov.witchsatelier.block.PenBenchBlockEntity;
import com.fimkov.witchsatelier.item.PenLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;

/**
 * The pen-maker's table's living parts: the blank in its vise, as thin as it has been whittled (by whoever works it,
 * seen by everyone), and the shavings curled on the boards.
 */
public final class PenBenchRenderer implements BlockEntityRenderer<PenBenchBlockEntity> {
    /** The table's top, and where the blank lies in the model (facing north), in pixels. */
    static final float TOP = 15, AXIS_Y = 16.25f, AXIS_Z = 6.5f, NIB_X = 13.6f;

    public PenBenchRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PenBenchBlockEntity be, float partial, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(PenBenchBlock.FACING).toYRot() + 180));
        ps.translate(-0.5, 0, -0.5);
        VertexConsumer vc = PenGeometry.buffer(buffers);
        String wood = be.hasBlank() ? be.wood() : "spruce";
        if (be.hasBlank()) {
            PenLook look = be.look();
            ps.pushPose();
            // the blank lies across the vise, its nib end out to the right: the pen's y axis along -x
            ps.translate(NIB_X / 16f, AXIS_Y / 16f, AXIS_Z / 16f);
            ps.mulPose(Axis.ZP.rotationDegrees(90));
            // the blank in the vise is the pen's own size and shape, its parts fitted as they are chosen
            ps.translate(-8 / 16f, -PenGeometry.BODY_FROM / 16f, -8 / 16f);
            PenGeometry.body(look, ps, vc, light, overlay, false);
            PenGeometry.nib(be.nib(), ps, vc, light, overlay, 0);
            PenGeometry.band(look, be.band(), be.bandAt(), ps, vc, light, overlay);
            PenGeometry.end(look, be.end(), ps, vc, light, overlay);
            ps.popPose();
        }
        // the shavings: little curls round the vise, a few lying on others
        TextureAtlasSprite s = PenGeometry.sprite(PenGeometry.woodTexture(wood));
        // shavings are the wood's paler inside
        int c0 = PenGeometry.mix(PenGeometry.woodColour(wood), 0xFFFFF4E4), c1 = PenGeometry.darker(c0, 0.95f), c2 = PenGeometry.darker(c0, 0.9f);
        RandomSource rnd = RandomSource.create(be.getBlockPos().asLong());
        for (int i = 0; i < be.shavings(); i++) {
            float x = 4.5f + rnd.nextFloat() * 10, z = 1.5f + rnd.nextFloat() * 8.5f;
            float y = TOP + (i > 16 ? 0.12f * rnd.nextInt(3) : 0);
            ps.pushPose();
            ps.translate(x / 16f, y / 16f, z / 16f);
            ps.mulPose(Axis.YP.rotationDegrees(rnd.nextFloat() * 360));
            // a curl lying on its side: a flat strip and its end rolled up over it
            PenGeometry.box(ps, vc, s, -0.5f, 0, -0.2f, 0.4f, 0.08f, 0.2f, c0, light, overlay);
            ps.translate(0.4f / 16f, 0, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(70));
            PenGeometry.box(ps, vc, s, 0, -0.08f, -0.2f, 0.4f, 0, 0.2f, c1, light, overlay);
            ps.translate(0.4f / 16f, 0, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(80));
            PenGeometry.box(ps, vc, s, 0, -0.08f, -0.2f, 0.35f, 0, 0.2f, c2, light, overlay);
            ps.popPose();
        }
        ps.popPose();
    }
}
