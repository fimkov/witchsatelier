package com.fimkov.witchsatelier.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Stands in for another block, which its model has to know. Each loader has its own of this name. */
public abstract class StandInBlockEntity extends BlockEntity {
    protected StandInBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public abstract BlockState original();

    /** On the client: what it stands in for is another block now. The section asks again when it is built. */
    protected void originalChanged() {}

    /** Handed to the model, which draws that block's faces from behind. */
    @Override
    public Object getRenderData() { return original(); }
}
