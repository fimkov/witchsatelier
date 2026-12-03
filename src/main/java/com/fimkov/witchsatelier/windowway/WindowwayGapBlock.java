package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A block of wall a Windowway opened, standing in for the block it was ({@link WindowwayGapBlockEntity#original()}).
 * From in front it is the hole the window looks through: nothing to stand on, pick or strike. From behind it is the
 * wall it was: as solid, breakable like that block and drawn with the terrain. {@link #FACING} is the way the window
 * looks out.
 */
public class WindowwayGapBlock extends BaseEntityBlock {
    public static final MapCodec<WindowwayGapBlock> CODEC = simpleCodec(WindowwayGapBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public WindowwayGapBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** The stand-in for a block of wall opened by a window looking out along {@code n}. */
    public static BlockState facing(Vec3 n) {
        return ModBlocks.WINDOWWAY_GAP.get().defaultBlockState().setValue(FACING, Direction.getNearest(n.x, n.y, n.z));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WindowwayGapBlockEntity(pos, state);
    }

    /** Drawn with the terrain from behind; its face toward the window is drawn by its block entity renderer, from in front only. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    private static boolean behind(BlockState state, BlockPos pos, @Nullable Entity e) {
        return e != null && GapSide.behind(state.getValue(FACING), pos, e.getBoundingBox().getCenter());
    }

    private static @Nullable Entity entityOf(CollisionContext ctx) {
        return ctx instanceof EntityCollisionContext ec ? ec.getEntity() : null;
    }

    private static BlockState original(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof WindowwayGapBlockEntity be ? be.original() : null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (!behind(state, pos, entityOf(ctx))) return Shapes.empty();
        BlockState was = original(level, pos);
        return was == null ? Shapes.block() : was.getShape(level, pos, ctx);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (!behind(state, pos, entityOf(ctx))) return Shapes.empty();
        BlockState was = original(level, pos);
        return was == null ? Shapes.block() : was.getCollisionShape(level, pos, ctx);
    }

    /** Another opened block beside it hides the face between them, as wall hides wall. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighbour, Direction side) {
        return neighbour.is(this) || super.skipRendering(state, neighbour, side);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState was = original(level, pos);
        if (was == null || !behind(state, pos, player)) return 0;
        return was.getDestroyProgress(player, level, pos);
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
        BlockState was = state.is(this) ? original(level, pos) : state;
        return was != null && was.canHarvestBlock(level, pos, player);
    }

    /** Broken from behind it breaks as the block it stands in for: that block's sound, dust and drops. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockState was = original(level, pos);
        if (was == null) return super.playerWillDestroy(level, pos, state, player);
        return was.getBlock().playerWillDestroy(level, pos, was, player);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity be, ItemStack tool) {
        if (state.is(this)) {
            if (be instanceof WindowwayGapBlockEntity gap) gap.original().getBlock().playerDestroy(level, player, pos, gap.original(), null, tool);
            return;
        }
        state.getBlock().playerDestroy(level, player, pos, state, null, tool);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlocks.WINDOWWAY_GAP_BE.get(), WindowwayGapBlockEntity::serverTick);
    }
}
