package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;

public final class BlockDropsEvent extends CancellableEvent {
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState state;
    private final List<ItemEntity> drops;
    private int droppedExperience;

    public BlockDropsEvent(ServerLevel level, BlockPos pos, BlockState state, List<ItemEntity> drops, int droppedExperience) {
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.drops = drops;
        this.droppedExperience = droppedExperience;
    }

    public ServerLevel getLevel() { return level; }

    public BlockPos getPos() { return pos; }

    public BlockState getState() { return state; }

    public List<ItemEntity> getDrops() { return drops; }

    public int getDroppedExperience() { return droppedExperience; }

    public void setDroppedExperience(int droppedExperience) { this.droppedExperience = droppedExperience; }
}
