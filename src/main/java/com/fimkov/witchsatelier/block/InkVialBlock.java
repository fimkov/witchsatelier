package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.item.InkBottleItem;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The round glass vial off the top of the Stranger's pen, a tiny inkwell: a bare ball of ink with neither lid nor foot.
 * A pen dips into it and bottles refill it as they do the {@link InkwellBlock inkwell}, but it holds a single bottle.
 */
public class InkVialBlock extends InkwellBlock {
    public static final int CAPACITY = InkBottleItem.UNITS;
    public static final MapCodec<InkVialBlock> VIAL_CODEC = simpleCodec(InkVialBlock::new);
    private static final VoxelShape SHAPE = Block.box(5.6, 0, 5.6, 10.4, 4.8, 10.4);

    public InkVialBlock(Properties props) {
        super(props);
    }

    @Override
    public int capacity() {
        return CAPACITY;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return VIAL_CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }
}
