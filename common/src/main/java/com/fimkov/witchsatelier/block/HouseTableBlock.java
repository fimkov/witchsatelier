package com.fimkov.witchsatelier.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A table to eat and work at: made like the {@link AtelierTableBlock}, but as high as a block, so that things stand on it. */
public class HouseTableBlock extends AtelierTableBlock {
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 14, 0, 16, 16, 16), Block.box(1, 0, 1, 15, 14, 15));

    public HouseTableBlock(Properties props) { super(props); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
}
