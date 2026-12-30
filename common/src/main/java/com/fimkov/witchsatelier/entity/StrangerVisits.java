package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The villages the Stranger has already come to tonight, kept with the world: one sent away does not come back till the next evening. */
public final class StrangerVisits extends SavedData {
    private static final String NAME = "witchsatelier_stranger_visits";

    private long night = -1;
    private final List<BlockPos> places = new ArrayList<>();

    public static StrangerVisits of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(StrangerVisits::new, StrangerVisits::load, null), NAME);
    }

    public static StrangerVisits load(CompoundTag tag, HolderLookup.Provider registries) {
        StrangerVisits v = new StrangerVisits();
        v.night = tag.getLong("night");
        for (long l : tag.getLongArray("places")) v.places.add(BlockPos.of(l));
        return v;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("night", night);
        tag.putLongArray("places", places.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    /** Whether he has come that night to a place within {@code reach} blocks (level) of this one. */
    public boolean came(long night, BlockPos at, int reach) {
        if (night != this.night) return false;
        for (BlockPos p : places) {
            double dx = p.getX() - at.getX(), dz = p.getZ() - at.getZ();
            if (dx * dx + dz * dz <= (double) reach * reach) return true;
        }
        return false;
    }

    public void mark(long night, BlockPos at) {
        if (night != this.night) {
            this.night = night;
            places.clear();
        }
        places.add(at.immutable());
        setDirty();
    }
}
