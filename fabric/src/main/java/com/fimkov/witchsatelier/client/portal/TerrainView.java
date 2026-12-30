package com.fimkov.witchsatelier.client.portal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.jetbrains.annotations.Nullable;

/** A place seen with some of it changed: what Fabric adds to such views goes on to the place itself. */
abstract class TerrainView implements BlockAndTintGetter {
    protected final BlockAndTintGetter real;

    TerrainView(BlockAndTintGetter real, TerrainModels models) {
        this.real = real;
    }

    @Override
    public @Nullable Object getBlockEntityRenderData(BlockPos pos) { return real.getBlockEntityRenderData(pos); }
}
