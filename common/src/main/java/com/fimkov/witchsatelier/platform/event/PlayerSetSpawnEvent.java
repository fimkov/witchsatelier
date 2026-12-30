package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class PlayerSetSpawnEvent extends CancellableEvent {
    private final Player entity;
    private final ResourceKey<Level> spawnLevel;
    private final BlockPos newSpawn;
    private final boolean forced;

    public PlayerSetSpawnEvent(Player entity, ResourceKey<Level> spawnLevel, BlockPos newSpawn, boolean forced) {
        this.entity = entity;
        this.spawnLevel = spawnLevel;
        this.newSpawn = newSpawn;
        this.forced = forced;
    }

    public Player getEntity() { return entity; }

    public ResourceKey<Level> getSpawnLevel() { return spawnLevel; }

    public BlockPos getNewSpawn() { return newSpawn; }

    public boolean isForced() { return forced; }
}
