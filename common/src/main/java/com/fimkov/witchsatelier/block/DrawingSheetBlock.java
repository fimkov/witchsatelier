package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.glyph.page.SheetService;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.TriState;
import com.fimkov.witchsatelier.platform.event.BlockEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.Platform;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A Drawing Sheet: a page on a thin board, laid on top of a block (a desk, a table, a counter) and drawn on where it
 * lies with a pen carried anywhere. It never casts; it is for practising a glyph and copying it out once it reads
 * right. Used with an empty hand or a pen it opens to draw on; used with a blank page, torn page, Glyph Plate or Witch
 * Grimoire it gives a copy; sneak-used with an empty hand it is picked up, drawing and all.
 */
public class DrawingSheetBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<DrawingSheetBlock> CODEC = simpleCodec(DrawingSheetBlock::new);

    /** Page coordinates to blocks on the sheet: the paper is 12 pixels wide, as on a plate. */
    public static final double DRAW_SCALE = GlyphPlateBlock.DRAW_SCALE;
    /** The height of the paper's face above the block the sheet lies on. */
    public static final double PAPER_TOP = 1 / 16.0;

    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 1, 15);

    /** Opens the page screen on the sheet at a place; set by the client. */
    public static Consumer<BlockPos> clientOpener = p -> {};

    public DrawingSheetBlock(Properties props) {
        super(props);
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
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    /** The top of the drawing points away from whoever laid the sheet down, so it reads the right way up to them. */
    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState st = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
        return st.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? st : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return canSupportRigidBlock(level, below) || canSupportCenter(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (dir == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /** The frame the drawing lies in: facing up, its top towards {@code FACING}. */
    public static GlyphPlateBlock.Frame frame(BlockState state) {
        Vec3 n = new Vec3(0, 1, 0);
        Vec3 up = Vec3.atLowerCornerOf(state.getValue(FACING).getNormal());
        return new GlyphPlateBlock.Frame(n, up.cross(n), up);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (SheetService.copyTarget(stack)) {
            if (player instanceof ServerPlayer sp) SheetService.copyOut(sp, pos, hand);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (InkPenItem.inkAttached(stack)) {
            if (!level.isClientSide) InkPenItem.refuse(player);
            return ItemInteractionResult.FAIL;
        }
        if (stack.getItem() instanceof InkPenItem || stack.getItem() instanceof com.fimkov.witchsatelier.item.StencilItem) {
            if (level.isClientSide) clientOpener.accept(pos);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            if (player instanceof ServerPlayer sp) pickUp(sp, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) clientOpener.accept(pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Takes the sheet up into the player's hand, drawing and all. */
    public static void pickUp(ServerPlayer player, BlockPos pos) {
        Level level = player.level();
        if (!(level.getBlockEntity(pos) instanceof DrawingSheetBlockEntity be) || !player.mayBuild()) return;
        // picking it up takes the block away: claim mods answer as for any block broken
        if (!Platform.INSTANCE.mayBreak(player.serverLevel(), pos, level.getBlockState(pos), player)) return;
        ItemStack item = new ItemStack(ModItems.DRAWING_SHEET.get());
        item.applyComponents(be.collectComponents());
        level.removeBlock(pos, false);
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 1.1f);
        if (player.getMainHandItem().isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND, item);
        else if (!player.getInventory().add(item)) player.drop(item, false);
    }

    /**
     * Sneak-using a sheet with an empty main hand picks it up even while the other hand holds something (the pen,
     * most often), which would otherwise keep the block from being used at all.
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !e.getEntity().getMainHandItem().isEmpty()) return;
        if (!e.getEntity().isSecondaryUseActive() || !(e.getLevel().getBlockState(e.getPos()).getBlock() instanceof DrawingSheetBlock)) return;
        e.setUseBlock(TriState.TRUE);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DrawingSheetBlockEntity(pos, state);
    }
}
