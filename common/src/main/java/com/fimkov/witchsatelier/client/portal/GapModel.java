package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The terrain model of a block of wall a window opened: the faces of the block it stands in for, all but those facing
 * out of the window. From behind, the wall is meshed and lit with the terrain round it, as it was, and a shader pack
 * draws it like any other block. The faces toward the window are drawn by {@link GapRenderer}, and only to an eye in
 * front, round the disc; from in front they would lie over the far side.
 */
public final class GapModel extends BakedModelWrapper<BakedModel> {
    private GapModel(BakedModel base) {
        super(base);
    }

    /** Puts this model in place of the stand-in block's own, which draws nothing. */
    public static void wrap(ModelEvent.ModifyBakingResult e) {
        for (BlockState st : ModBlocks.WINDOWWAY_GAP.get().getStateDefinition().getPossibleStates()) {
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(st), (k, m) -> new GapModel(m));
        }
    }

    /** Grass, leaves and the like opened by a window keep their biome's colour from behind. */
    public static void colours(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> {
            if (level == null || pos == null || !(level.getBlockEntity(pos) instanceof WindowwayGapBlockEntity be)) return -1;
            return e.getBlockColors().getColor(be.original(), level, pos, tint);
        }, ModBlocks.WINDOWWAY_GAP.get());
    }

    private static @Nullable BlockState original(ModelData data) {
        return data == null ? null : data.get(WindowwayGapBlockEntity.ORIGINAL);
    }

    private static BakedModel modelOf(BlockState original) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(original);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        BlockState was = original(data);
        if (was == null || state == null || !state.hasProperty(WindowwayGapBlock.FACING)) return List.of();
        Direction front = state.getValue(WindowwayGapBlock.FACING);
        if (side == front) return List.of();
        List<BakedQuad> quads = modelOf(was).getQuads(was, side, rand, ModelData.EMPTY, type);
        if (side != null || quads.isEmpty()) return quads;
        List<BakedQuad> back = new ArrayList<>(quads.size());
        for (BakedQuad q : quads) if (q.getDirection() != front) back.add(q);
        return back;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        BlockState was = original(data);
        return was == null ? ChunkRenderTypeSet.none() : modelOf(was).getRenderTypes(was, rand, ModelData.EMPTY);
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType type) {
        BlockState was = original(data);
        return was == null ? super.useAmbientOcclusion(state, data, type) : modelOf(was).useAmbientOcclusion(was, ModelData.EMPTY, type);
    }

    /** Dust and cracks show the wall it stands in for. */
    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState was = original(data);
        return was == null ? super.getParticleIcon(data) : modelOf(was).getParticleIcon(ModelData.EMPTY);
    }
}
