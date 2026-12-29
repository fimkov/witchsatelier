package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.item.RagItem;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/**
 * One block's worth of Tetia's Cloud. The blocks only hold bodies up: they are invisible, a little lower than the cloud
 * is drawn, so whatever stands on it sinks in. The one that is the {@link #HEART} keeps the whole cloud's shape and is
 * what the client draws it from (see {@link CloudBlockEntity}). They are laid and taken away by {@link CloudBed} alone.
 */
public class CloudBlock extends Block implements EntityBlock {
    /** How high the cloud holds in this block, in sixteenths. */
    public static final IntegerProperty TOP = IntegerProperty.create("top", 1, 16);
    /** The cloud hangs over something low in the block beneath (a plate, a carpet, grass): its top is measured down there. */
    public static final BooleanProperty HANGING = BlockStateProperties.HANGING;
    public static final BooleanProperty HEART = BooleanProperty.create("heart");
    /** The way the head of whoever sleeps here points. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OCCUPIED = BlockStateProperties.OCCUPIED;

    /** A soft, low wool. */
    public static final SoundType SOUND = new SoundType(0.6f, 0.75f, SoundEvents.WOOL_BREAK, SoundEvents.WOOL_STEP,
            SoundEvents.WOOL_PLACE, SoundEvents.WOOL_HIT, SoundEvents.WOOL_FALL);

    /** Set by the client: a hand has patted the cloud here. */
    public static Consumer<Vec3> patted = at -> {};

    private static final VoxelShape[] SHAPES = new VoxelShape[17], HANGING_SHAPES = new VoxelShape[17];
    /** Lamps and pots stand on a cloud; ink beneath it is not covered by it. */
    private static final VoxelShape HOLDS = Block.box(0, 15, 0, 16, 16, 16);

    static {
        for (int h = 1; h <= 16; h++) {
            SHAPES[h] = Block.box(0, 0, 0, 16, h, 16);
            HANGING_SHAPES[h] = Block.box(0, -16, 0, 16, h - 16, 16);
        }
    }

    public CloudBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(TOP, 9).setValue(HANGING, false).setValue(HEART, false)
                .setValue(FACING, Direction.NORTH).setValue(OCCUPIED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(TOP, HANGING, HEART, FACING, OCCUPIED);
    }

    private static VoxelShape shape(BlockState s) {
        return (s.getValue(HANGING) ? HANGING_SHAPES : SHAPES)[s.getValue(TOP)];
    }

    /** A rag reaches through the cloud to the ink under it, which the client brushes aside there. */
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (ctx instanceof EntityCollisionContext e && e.getEntity() instanceof LivingEntity who
                && (reaches(who.getMainHandItem()) || reaches(who.getOffhandItem()))) return Shapes.empty();
        return shape(s);
    }

    private static boolean reaches(ItemStack st) {
        return st.getItem() instanceof RagItem;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shape(s);
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState s, BlockGetter level, BlockPos pos) {
        return HOLDS;
    }

    @Override
    protected VoxelShape getVisualShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected boolean isPathfindable(BlockState s, PathComputationType type) {
        return false;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState s) {
        return ItemStack.EMPTY;
    }

    // ---- falling and bouncing ------------------------------------------------------------------------------------------

    @Override
    public void fallOn(Level level, BlockState s, BlockPos pos, Entity e, float distance) {
        e.causeFallDamage(distance, 0f, level.damageSources().fall());
        if (distance < 1.5f || !(level instanceof ServerLevel sl)) return;
        float hard = Math.min(1, distance / 12);
        sl.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.WOOL_FALL, SoundSource.BLOCKS, 0.5f + 0.5f * hard, 0.7f - 0.15f * hard);
    }

    /** Whoever this block holds up has landed on it, also where it hangs over a plant and its top lies in the block beneath. */
    @Override
    public boolean collisionExtendsVertically(BlockState s, BlockGetter level, BlockPos pos, Entity e) {
        return true;
    }

    /** The slowest fall the cloud gives back, and how much of a fall it gives back. */
    public static final double BOUNCE_FROM = 0.3, BOUNCE = 0.46, BOUNCE_MOST = 0.62;

    @Override
    public void updateEntityAfterFallOn(BlockGetter level, Entity e) {
        Vec3 v = e.getDeltaMovement();
        if (e.isSuppressingBounce() || v.y > -BOUNCE_FROM) {
            super.updateEntityAfterFallOn(level, e);
            return;
        }
        double up = Math.min(BOUNCE_MOST, -v.y * BOUNCE) * (e instanceof LivingEntity ? 1 : 0.6);
        e.setDeltaMovement(v.x, up, v.z);
    }

    @Override
    public boolean addLandingEffects(BlockState s, ServerLevel level, BlockPos pos, BlockState s2, LivingEntity e, int count) {
        return true; // the client puffs where a body lands, by how hard it lands
    }

    @Override
    public boolean addRunningEffects(BlockState s, Level level, BlockPos pos, Entity e) {
        return true;
    }

    @Override
    protected void attack(BlockState s, Level level, BlockPos pos, Player player) {
        if (level.isClientSide) {
            Vec3 eye = player.getEyePosition();
            var hit = shape(s).clip(eye, eye.add(player.getLookAngle().scale(6)), pos);
            patted.accept(hit != null ? hit.getLocation() : Vec3.atCenterOf(pos));
        } else {
            level.playSound(null, pos, SoundEvents.WOOL_HIT, SoundSource.BLOCKS, 0.5f, 0.6f);
        }
    }

    // ---- sleeping ------------------------------------------------------------------------------------------------------

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // furnishing a bedroom: a block in the hand is set down, not slept on
        if (player.getMainHandItem().getItem() instanceof BlockItem || player.getOffhandItem().getItem() instanceof BlockItem)
            return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.CONSUME;
        CloudBed bed = CloudBed.at((ServerLevel) level, pos);
        if (bed != null) bed.lieDown(player, hit.getLocation());
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean isBed(BlockState s, BlockGetter level, BlockPos pos, LivingEntity sleeper) {
        return true;
    }

    @Override
    public void setBedOccupied(BlockState s, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {
        if (level instanceof ServerLevel sl) CloudBed.put(sl, pos, s.setValue(OCCUPIED, occupied));
    }

    // ---- the heart -----------------------------------------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return s.getValue(HEART) ? new CloudBlockEntity(pos, s) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return !level.isClientSide || !s.getValue(HEART) ? null : (l, p, st, be) -> {
            if (be instanceof CloudBlockEntity c) c.clientTick();
        };
    }

    /** The colour of the cloud's own dust. */
    public static final int CREAM = 0xFFFFF0CC;

    public static net.minecraft.core.particles.ParticleOptions puff(float scale) {
        return Drawn.only(com.fimkov.witchsatelier.registry.ModParticles.CEL_PUFF, CREAM, scale);
    }
}
