package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A small board with a glyph drawn on it, fixed to any face of a block. While it stays there it keeps its spell
 * going; see {@link GlyphPlateBlockEntity}.
 */
public class GlyphPlateBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock, SimpleWaterloggedBlock {
    public static final MapCodec<GlyphPlateBlock> CODEC = simpleCodec(GlyphPlateBlock::new);
    /** Whether the plate's spell is shining right now (not switched off, not waiting on a Tread). */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** The light the plate gives off, set from a Lantern-like spell. */
    public static final IntegerProperty LIGHT = BlockStateProperties.LEVEL;
    /** A plate under water holds the water instead of being washed off its block. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    /** Page coordinates (about -1.08..1.08) to blocks on the plate's face: the plate is 12 pixels wide. */
    public static final double DRAW_SCALE = 0.34;
    /** How far the plate's face stands off the block it is fixed to. */
    public static final double THICKNESS = 1 / 16.0;

    private static final VoxelShape FLOOR = box(2, 0, 2, 14, 1, 14);
    private static final VoxelShape CEILING = box(2, 15, 2, 14, 16, 14);
    private static final VoxelShape NORTH = box(2, 2, 15, 14, 14, 16);
    private static final VoxelShape SOUTH = box(2, 2, 0, 14, 14, 1);
    private static final VoxelShape WEST = box(15, 2, 2, 16, 14, 14);
    private static final VoxelShape EAST = box(0, 2, 2, 1, 14, 14);

    public GlyphPlateBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.WALL)
                .setValue(LIT, false).setValue(LIGHT, 0).setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, FACE, LIT, LIGHT, WATERLOGGED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState st = super.getStateForPlacement(ctx);
        if (st == null) return null;
        return st.setValue(WATERLOGGED, ctx.getLevel().getFluidState(ctx.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> FLOOR;
            case CEILING -> CEILING;
            case WALL -> switch (state.getValue(FACING)) {
                case SOUTH -> SOUTH;
                case WEST -> WEST;
                case EAST -> EAST;
                default -> NORTH;
            };
        };
    }

    /** The way the plate's face looks, out of the block it is fixed to. */
    public static Direction outward(BlockState state) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> Direction.UP;
            case CEILING -> Direction.DOWN;
            case WALL -> state.getValue(FACING);
        };
    }

    /**
     * Which way the top of the drawing points once placed: up on a wall; on a floor away from the player who placed
     * it, and on a ceiling towards them, so it reads the way it was drawn to whoever looks at it from there.
     */
    public static Direction drawingUp(BlockState state) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> state.getValue(FACING);
            case CEILING -> state.getValue(FACING).getOpposite();
            case WALL -> Direction.UP;
        };
    }

    public record Frame(Vec3 normal, Vec3 right, Vec3 up) implements GlyphFrame {
        @Override
        public Vec3 planeVector(double du, double dv) {
            return right.scale(du).add(up.scale(dv));
        }
    }

    public static Frame frame(BlockState state) {
        Vec3 n = Vec3.atLowerCornerOf(outward(state).getNormal());
        Vec3 up = Vec3.atLowerCornerOf(drawingUp(state).getNormal());
        return new Frame(n, up.cross(n), up);
    }

    /** The middle of the plate's drawn face in the world. */
    public static Vec3 faceCenter(BlockPos pos, BlockState state) {
        Vec3 n = Vec3.atLowerCornerOf(outward(state).getNormal());
        return Vec3.atCenterOf(pos).subtract(n.scale(0.5 - THICKNESS));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof GlyphPlateBlockEntity be)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            boolean on = be.toggle();
            level.playSound(null, pos, on ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.WOODEN_BUTTON_CLICK_OFF,
                    SoundSource.BLOCKS, 0.7f, on ? 1.4f : 0.8f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer != null && level.getBlockEntity(pos) instanceof GlyphPlateBlockEntity be) {
            be.setOwner(placer.getUUID());
            if (placer instanceof net.minecraft.world.entity.player.Player) be.placedByPlayer();
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GlyphPlateBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlocks.GLYPH_PLATE_BE.get()) return null;
        return (l, p, s, be) -> ((GlyphPlateBlockEntity) be).serverTick(s);
    }
}
