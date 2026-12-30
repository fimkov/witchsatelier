package com.fimkov.witchsatelier.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** The low table of an atelier, where pupils sit side by side: set next to one another they make one long board on four legs. */
public class AtelierTableBlock extends Block {
    public static final MapCodec<AtelierTableBlock> CODEC = simpleCodec(AtelierTableBlock::new);
    private static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 13, 16);

    public AtelierTableBlock(Properties props) {
        super(props);
        BlockState s = stateDefinition.any();
        for (Direction d : Direction.Plane.HORIZONTAL) s = s.setValue(SIDES.get(d), false);
        registerDefaultState(s);
    }

    @Override
    protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        for (Direction d : Direction.Plane.HORIZONTAL) b.add(SIDES.get(d));
    }

    /** As it stands among its neighbours. */
    public BlockState joined(BlockGetter l, BlockPos p) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.Plane.HORIZONTAL) s = s.setValue(SIDES.get(d), l.getBlockState(p.relative(d)).is(this));
        return s;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) { return joined(ctx.getLevel(), ctx.getClickedPos()); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState by, LevelAccessor l, BlockPos p, BlockPos q) {
        return d.getAxis().isHorizontal() ? s.setValue(SIDES.get(d), by.is(this)) : s;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState s) { return true; }
}
