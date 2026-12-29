package com.fimkov.witchsatelier.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The end of a roof beam where it comes out of a wall of the labyrinth's city; {@code facing} is away from that wall. */
public class LabyrinthBeamBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<LabyrinthBeamBlock> CODEC = simpleCodec(LabyrinthBeamBlock::new);

    public LabyrinthBeamBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext who) {
        return switch (s.getValue(FACING)) {
            case SOUTH -> Shapes.box(5 / 16.0, 5 / 16.0, 0, 11 / 16.0, 11 / 16.0, 9 / 16.0);
            case EAST -> Shapes.box(0, 5 / 16.0, 5 / 16.0, 9 / 16.0, 11 / 16.0, 11 / 16.0);
            case WEST -> Shapes.box(7 / 16.0, 5 / 16.0, 5 / 16.0, 1, 11 / 16.0, 11 / 16.0);
            default -> Shapes.box(5 / 16.0, 5 / 16.0, 7 / 16.0, 11 / 16.0, 11 / 16.0, 1);
        };
    }
}
