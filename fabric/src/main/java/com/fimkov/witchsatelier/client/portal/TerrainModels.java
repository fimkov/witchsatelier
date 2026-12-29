package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Draws blocks as terrain off the render thread. On Fabric a block has one layer, and its model asks the level for what it needs. */
final class TerrainModels {
    private static final TerrainModels ANY = new TerrainModels();

    private TerrainModels() {}

    static TerrainModels near(@Nullable ClientLevel level, int sx, int sy, int sz) { return ANY; }

    void draw(BlockAndTintGetter level, BlockState state, BlockPos pos, PoseStack pose, RandomSource random, Function<RenderType, VertexConsumer> layers) {
        VertexConsumer out = layers.apply(ItemBlockRenderTypes.getChunkRenderType(state));
        pose.pushPose();
        try {
            Minecraft.getInstance().getBlockRenderer().renderBatched(state, pos, level, pose, out, true, random);
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.debug("far side mesh of {} failed", state, t);
        }
        pose.popPose();
    }
}
