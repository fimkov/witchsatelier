package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.util.TimedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.List;

/**
 * A horse of one element, called out of a glyph with the Horse sign: saddled, tame, gone with its glyph. It takes
 * {@link #COMING} ticks to come out of the ring and {@link #GOING} to fall apart, whether its glyph is broken or its
 * life is over; both start from a synced moment, so whoever comes by in between sees the right part of it.
 */
public abstract class ElementHorse extends AbstractHorse {
    public static final int COMING = 30, GOING = 34;
    /** The game time (its low bits) at which it was called and at which it began to go; 0 for never. */
    private static final EntityDataAccessor<Integer> CALLED = SynchedEntityData.defineId(ElementHorse.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEAVES = SynchedEntityData.defineId(ElementHorse.class, EntityDataSerializers.INT);
    /** Light kept in the cell it is in is timed, so a horse that is suddenly gone leaves none behind for long. */
    private static final int LIGHT_TICKS = 40;

    public final HorseKind kind;
    private int coming = -1, going = -1;
    private BlockPos lit;
    private int shining;
    /** How far it went in the last tick, across the ground. */
    protected double pace;
    private Vec3 before;

    /** A place it passed, for what it leaves behind it: where, which way it went, when. */
    public record Mark(Vec3 at, float yaw, int tick) {}

    /** Client: the marks it has left, the oldest first, and for how many ticks each is seen. */
    public final ArrayDeque<Mark> marks = new ArrayDeque<>();

    protected ElementHorse(EntityType<? extends AbstractHorse> type, Level level, HorseKind kind) {
        super(type, level);
        this.kind = kind;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CALLED, 0);
        builder.define(LEAVES, 0);
    }

    /** Calls it for {@code owner}: tame, saddled, coming out of the ring. */
    public void conjure(Player owner) {
        setTamed(true);
        if (owner != null) setOwnerUUID(owner.getUUID());
        equipSaddle(new ItemStack(Items.SADDLE), null);
        entityData.set(CALLED, now());
        sound(kind.comes.get(), 0.9f, kind.comesPitch);
        sound(SoundEvents.HORSE_AMBIENT, 0.8f, kind == HorseKind.EARTH ? 0.7f : 1.3f);
    }

    /** Lets it fall apart in its own way; whoever rides it is set down first. */
    public void dissolve() {
        if (level().isClientSide || dissolving()) return;
        for (Entity rider : List.copyOf(getPassengers())) letDown(rider);
        ejectPassengers();
        entityData.set(LEAVES, now());
        sound(kind.goes.get(), 0.9f, kind.goesPitch);
    }

    public boolean dissolving() {
        return entityData.get(LEAVES) != 0;
    }

    /** Server: a rider about to lose the horse under them. */
    protected void letDown(Entity rider) {
    }

    private int now() {
        int t = (int) level().getGameTime();
        return t == 0 ? 1 : t;
    }

    protected void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
    }

    /** How much of it has come out of the ring, 0 to 1. */
    public float came(float pt) {
        return coming < 0 ? entityData.get(CALLED) == 0 ? 1 : 0 : Mth.clamp((coming + pt) / COMING, 0, 1);
    }

    /** How far it has fallen apart, 0 to 1. */
    public float gone(float pt) {
        return going < 0 ? 0 : Mth.clamp((going + pt) / GOING, 0, 1);
    }

    private boolean whole() {
        return came(0) >= 1 && !dissolving();
    }

    @Override
    public void tick() {
        // each side counts on from the synced moment itself: the client's own clock is set right now and then, and jumps
        if (entityData.get(CALLED) != 0) coming = coming < 0 ? Math.max(0, now() - entityData.get(CALLED)) : Math.min(COMING, coming + 1);
        if (dissolving()) going = going < 0 ? Math.max(0, now() - entityData.get(LEAVES)) : going + 1;
        super.tick();
        Vec3 at = position();
        pace = before == null ? 0 : Math.hypot(at.x - before.x, at.z - before.z);
        before = at;
        if (level() instanceof ServerLevel sl) {
            if (going >= GOING) {
                discard();
                return;
            }
            if (kind.light > 0) shine(sl);
            if (!dissolving()) serverTick(sl);
        } else {
            while (!marks.isEmpty() && tickCount - marks.peekFirst().tick() > markTicks()) marks.pollFirst();
            if (!isInvisible()) clientTick(whole());
        }
    }

    protected abstract void serverTick(ServerLevel level);

    /** Each tick on the client, {@code whole} when it is neither coming nor going. */
    protected abstract void clientTick(boolean whole);

    /** For how many ticks a mark it leaves is seen. */
    public int markTicks() {
        return 0;
    }

    /** Carries its light along: brightening as it comes, sinking as it goes, in steps. */
    private void shine(ServerLevel level) {
        BlockPos at = blockPosition().above();
        int bright = Mth.ceil(kind.light * Math.min(came(0), 1 - gone(0)) / 3) * 3;
        if (at.equals(lit) && bright == shining && (tickCount % 10 != 0 || TimedBlocks.extend(level, at, LIGHT_TICKS))) return;
        darken(level);
        if (bright <= 0 || !level.getBlockState(at).isAir()) return;
        TimedBlocks.set(level, at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, bright), LIGHT_TICKS);
        lit = at;
        shining = bright;
    }

    private void darken(ServerLevel level) {
        if (lit != null) TimedBlocks.clear(level, lit);
        lit = null;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel sl) darken(sl);
        super.remove(reason);
    }

    /** Whoever answers for what it does: its rider, else the witch who called it. */
    protected LivingEntity master() {
        LivingEntity rider = getControllingPassenger();
        return rider != null ? rider : getOwnerUUID() == null ? null : level().getPlayerByUUID(getOwnerUUID());
    }

    /** Where hoof {@code i} is over the ground: the forelegs 0 and 1, the hind legs 2 and 3. */
    protected Vec3 hoof(int i) {
        return spot(i < 2 ? 0.82 : -0.55, 0, i % 2 == 0 ? 0.21 : -0.21);
    }

    /** A place on the horse: so far ahead of its middle, up from the ground and to its left. */
    protected Vec3 spot(double ahead, double up, double left) {
        double yaw = Math.toRadians(yBodyRot), fx = -Math.sin(yaw), fz = Math.cos(yaw);
        return new Vec3(getX() + fx * ahead + fz * left, getY() + up, getZ() + fz * ahead - fx * left);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState block) {
        super.playStepSound(pos, block);
        if (kind.step != null) playSound(kind.step.get(), kind.stepVolume, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || !whole();
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travel) {
        return whole() ? super.getRiddenInput(player, travel) : Vec3.ZERO;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return dissolving() ? InteractionResult.PASS : super.mobInteract(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (dissolving() || source.is(DamageTypes.DROWN)) return false;
        return super.hurt(source, amount);
    }

    /** The end of its life is the same falling apart: no body lies down, and nothing is left. */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        dissolve();
    }

    @Override
    protected void tickDeath() {
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return marks.isEmpty() ? super.getBoundingBoxForCulling() : super.getBoundingBoxForCulling().minmax(new AABB(marks.peekFirst().at(), marks.peekLast().at()).inflate(1.5));
    }

    @Override
    public boolean canMate(Animal other) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected void dropEquipment() {
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean hit) {
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }
}
