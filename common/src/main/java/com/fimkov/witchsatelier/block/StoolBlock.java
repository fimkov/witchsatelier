package com.fimkov.witchsatelier.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A stool with a cushion, as high as a pupil needs it at the {@link AtelierTableBlock}. */
public class StoolBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(box(2, 6, 2, 14, 9, 14), box(3, 0, 3, 13, 6, 13));

    public StoolBlock(Properties props) { super(props); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
}
