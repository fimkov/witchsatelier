package com.fimkov.witchsatelier.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A slate on the wall of an atelier, on which the teacher shows a glyph: any number of them side by side share one frame. */
public class SlateBoardBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<SlateBoardBlock> CODEC = simpleCodec(SlateBoardBlock::new);
    /** Whether the slate goes on that way, left and right as one looks at it. */
    public static final BooleanProperty LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right"), UP = BlockStateProperties.UP, DOWN = BlockStateProperties.DOWN;

    public SlateBoardBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEFT, false).setValue(RIGHT, false).setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LEFT, RIGHT, UP, DOWN); }

    /** One that looks this way, as it hangs among its neighbours. */
    public BlockState joined(BlockGetter l, BlockPos p, Direction face) {
        BlockState s = defaultBlockState().setValue(FACING, face);
        return s.setValue(LEFT, on(l.getBlockState(p.relative(face.getClockWise())), face)).setValue(RIGHT, on(l.getBlockState(p.relative(face.getCounterClockWise())), face))
                .setValue(UP, on(l.getBlockState(p.above()), face)).setValue(DOWN, on(l.getBlockState(p.below()), face));
    }

    private boolean on(BlockState s, Direction face) { return s.is(this) && s.getValue(FACING) == face; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) { return joined(ctx.getLevel(), ctx.getClickedPos(), ctx.getHorizontalDirection().getOpposite()); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState by, LevelAccessor l, BlockPos p, BlockPos q) { return joined(l, p, s.getValue(FACING)); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) {
            case SOUTH -> box(0, 0, 0, 16, 16, 1);
            case EAST -> box(0, 0, 0, 1, 16, 16);
            case WEST -> box(15, 0, 0, 16, 16, 16);
            default -> box(0, 0, 15, 16, 16, 16);
        };
    }
}
