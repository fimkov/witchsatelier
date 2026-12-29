package com.fimkov.witchsatelier.client.portal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.world.AuxiliaryLightManager;

/** A place seen with some of it changed: what NeoForge adds to such views goes on to the place itself. */
abstract class TerrainView implements BlockAndTintGetter {
    protected final BlockAndTintGetter real;
    private final TerrainModels models;

    TerrainView(BlockAndTintGetter real, TerrainModels models) {
        this.real = real;
        this.models = models;
    }

    @Override
    public ModelData getModelData(BlockPos pos) { return models.at(real, pos); }

    @Override
    public AuxiliaryLightManager getAuxLightManager(ChunkPos pos) { return real.getAuxLightManager(pos); }

    @Override
    public float getShade(float normalX, float normalY, float normalZ, boolean shade) { return real.getShade(normalX, normalY, normalZ, shade); }
}
