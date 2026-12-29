package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/** Draws blocks as terrain off the render thread, with what NeoForge's models know of the block entities round a section. */
final class TerrainModels {
    /** The model data of the block entities round the section, copied out on the render thread; null for a snapshot. */
    private final @Nullable Long2ObjectFunction<ModelData> data;

    private TerrainModels(@Nullable Long2ObjectFunction<ModelData> data) {
        this.data = data;
    }

    /** For the section at that place of {@code level}, or with null for one of a snapshot. Called on the render thread. */
    static TerrainModels near(@Nullable ClientLevel level, int sx, int sy, int sz) {
        var manager = level == null ? null : level.getModelDataManager();
        return new TerrainModels(manager == null ? null : manager.snapshotSectionRegion(sx - 1, sy - 1, sz - 1, sx + 1, sy + 1, sz + 1));
    }

    ModelData at(BlockAndTintGetter real, BlockPos pos) {
        if (data == null) return real.getModelData(pos);
        ModelData d = data.get(pos.asLong());
        return d == null ? ModelData.EMPTY : d;
    }

    /** Draws the block in each of its layers. */
    void draw(BlockAndTintGetter level, BlockState state, BlockPos pos, PoseStack pose, RandomSource random, Function<RenderType, VertexConsumer> layers) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        var model = blocks.getBlockModel(state);
        ModelData given = data == null ? null : data.get(pos.asLong());
        ModelData its = model.getModelData(level, pos, state, given == null ? ModelData.EMPTY : given);
        random.setSeed(state.getSeed(pos));
        for (RenderType type : model.getRenderTypes(state, random, its)) {
            VertexConsumer out = layers.apply(type);
            pose.pushPose();
            try {
                blocks.renderBatched(state, pos, level, pose, out, true, random, its, type);
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.debug("far side mesh of {} failed", state, t);
            }
            pose.popPose();
        }
    }
}
