package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.platform.event.ModelEvent;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * The terrain model of a block of wall a window opened: the faces of the block it stands in for, all but those facing
 * out of the window, which {@link GapRenderer} draws round the disc.
 */
public final class GapModel extends ForwardingBakedModel {
    private GapModel(BakedModel base) { wrapped = base; }

    /** Puts this model in place of the stand-in block's own, which draws nothing. */
    public static void wrap(ModelEvent.ModifyBakingResult e) {
        for (BlockState st : ModBlocks.WINDOWWAY_GAP.get().getStateDefinition().getPossibleStates()) {
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(st), (k, m) -> new GapModel(m));
        }
    }

    @Override
    public boolean isVanillaAdapter() { return false; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
        if (!(level.getBlockEntityRenderData(pos) instanceof BlockState was) || !state.hasProperty(WindowwayGapBlock.FACING)) return;
        Direction front = state.getValue(WindowwayGapBlock.FACING);
        var renderer = RendererAccess.INSTANCE.getRenderer();
        // left to itself a face would be drawn in the layer of the stand-in, not of the wall
        BlendMode layer = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(was));
        context.pushTransform(q -> {
            if (q.lightFace() == front) return false;
            if (renderer != null && q.material().blendMode() == BlendMode.DEFAULT) q.material(renderer.materialFinder().copyFrom(q.material()).blendMode(layer).find());
            return true;
        });
        Minecraft.getInstance().getBlockRenderer().getBlockModel(was).emitBlockQuads(level, was, pos, random, context);
        context.popTransform();
    }
}
