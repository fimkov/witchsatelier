package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Says where the mod's creatures may turn up. */
@FunctionalInterface
public interface RegisterSpawnPlacementsEvent {
    <T extends Mob> void register(EntityType<T> type, SpawnPlacementType where, Heightmap.Types on, SpawnPlacements.SpawnPredicate<T> when);
}
