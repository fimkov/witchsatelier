package com.fimkov.witchsatelier.client.portal;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.fimkov.witchsatelier.windowway.GapSide;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The face a block of wall opened by a window showed toward it, drawn to an eye in front: round the disc, where the
 * opening's square blocks reach past its circle, the wall still shows. Every other face is terrain ({@link GapModel}),
 * so from behind nothing is drawn here.
 */
public final class GapRenderer implements BlockEntityRenderer<WindowwayGapBlockEntity> {
    private final RandomSource random = RandomSource.create();

    public GapRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(WindowwayGapBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState st = be.original();
        BlockState gap = be.getBlockState();
        if (st == null || st.getRenderShape() != RenderShape.MODEL || !gap.hasProperty(WindowwayGapBlock.FACING)) return;
        var camera = Minecraft.getInstance().getBlockEntityRenderDispatcher().camera;
        Direction front = gap.getValue(WindowwayGapBlock.FACING);
        // an eye level with the wall or behind it (just through a window, still in its hole) sees no face toward the window
        if (camera == null || !GapSide.inFront(front, be.getBlockPos(), camera.getPosition())) return;
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(st);
        long seed = st.getSeed(be.getBlockPos());
        int lit = faceLight(be, light);
        random.setSeed(seed);
        for (RenderType type : model.getRenderTypes(st, random, ModelData.EMPTY)) {
            VertexConsumer out = buffers.getBuffer(RenderTypeHelper.getEntityRenderType(type, false));
            random.setSeed(seed);
            for (BakedQuad q : model.getQuads(st, front, random, ModelData.EMPTY, type)) put(be, st, pose, out, q, lit, overlay);
            random.setSeed(seed);
            for (BakedQuad q : model.getQuads(st, null, random, ModelData.EMPTY, type)) {
                if (q.getDirection() == front) put(be, st, pose, out, q, lit, overlay);
            }
        }
    }

    private static void put(WindowwayGapBlockEntity be, BlockState st, PoseStack pose, VertexConsumer out, BakedQuad q, int light, int overlay) {
        float r = 1, g = 1, b = 1;
        if (q.isTinted()) {
            int c = Minecraft.getInstance().getBlockColors().getColor(st, be.getLevel(), be.getBlockPos(), q.getTintIndex());
            r = (c >> 16 & 255) / 255f;
            g = (c >> 8 & 255) / 255f;
            b = (c & 255) / 255f;
        }
        out.putBulkData(pose.last(), q, r, g, b, 1f, light, overlay);
    }

    /**
     * The light the stand-in shows: the brightest of the open spaces round it on the side the eye is on, as the face
     * the wall showed before was lit by the open air in front of it. Its own place is inside the wall, and drew it
     * darker than the bricks beside it; and a lit room behind the wall must not light its front.
     */
    private static int faceLight(WindowwayGapBlockEntity be, int light) {
        var level = be.getLevel();
        if (level == null) return light;
        var camera = Minecraft.getInstance().getBlockEntityRenderDispatcher().camera;
        Vec3 eye = camera == null ? null : camera.getPosition().subtract(Vec3.atCenterOf(be.getBlockPos()));
        int block = LightTexture.block(light), sky = LightTexture.sky(light);
        for (Direction d : Direction.values()) {
            BlockPos p = be.getBlockPos().relative(d);
            if (eye != null && eye.x * d.getStepX() + eye.y * d.getStepY() + eye.z * d.getStepZ() <= 0.5) continue;
            if (level.getBlockState(p).isSolidRender(level, p)) continue;
            int l = LevelRenderer.getLightColor(level, p);
            block = Math.max(block, LightTexture.block(l));
            sky = Math.max(sky, LightTexture.sky(l));
        }
        return LightTexture.pack(block, sky);
    }
}
