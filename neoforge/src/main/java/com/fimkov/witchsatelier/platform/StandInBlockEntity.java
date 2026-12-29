package com.fimkov.witchsatelier.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Stands in for another block, which its model has to know. Each loader has its own of this name. */
public abstract class StandInBlockEntity extends BlockEntity {
    /** The block it stands in for, handed to its model, which draws that block's faces from behind. */
    public static final ModelProperty<BlockState> ORIGINAL = new ModelProperty<>();

    protected StandInBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public abstract BlockState original();

    /** On the client: what it stands in for is another block now. */
    protected void originalChanged() { requestModelDataUpdate(); }

    @Override
    public ModelData getModelData() { return ModelData.of(ORIGINAL, original()); }
}
