package com.fimkov.witchsatelier.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The rock over the labyrinth. It looks whole, yet the pale light the city lies in comes through it as daylight does through air:
 * so streets and roofs are light, and rooms, passages and cellars are dark, with no lamp anywhere.
 */
public class LabyrinthVaultBlock extends Block {
    public LabyrinthVaultBlock(Properties p) {
        super(p);
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 0;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
