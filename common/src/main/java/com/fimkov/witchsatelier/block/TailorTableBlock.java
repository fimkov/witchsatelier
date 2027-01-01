package com.fimkov.witchsatelier.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** The tailor's table, as the hatters of Kalhn have it: cloth, shears, thread and pins. Used, it opens the sewing screen; what is sewn is {@link Tailoring}'s. */
public class TailorTableBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TailorTableBlock> CODEC = simpleCodec(TailorTableBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(box(0, 12, 0, 16, 15, 16), box(1, 0, 1, 3, 12, 3), box(13, 0, 1, 15, 12, 3), box(1, 0, 13, 3, 12, 15), box(13, 0, 13, 15, 12, 15), box(2, 3, 2, 14, 4, 14));

    /** Opens the sewing screen for a table; set by the client. */
    public static Consumer<BlockPos> clientOpener = p -> {};

    public TailorTableBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) { return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) clientOpener.accept(pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
