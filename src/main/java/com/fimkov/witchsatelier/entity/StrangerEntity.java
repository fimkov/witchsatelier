package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.UseItemGoal;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Stranger: Iguin as Coco met them at the festival. They sit cross-legged in a quiet spot by the houses, the cloak
 * spread round them, an open trunk of books at their side and a little bowl in front. When someone who has not had the
 * book yet comes near (or speaks to them) the scene from the first episode plays: they call out and offer a magic book,
 * speak of what magic is, and light the stones under the visitor's feet (the Glowstone Path); then they take a book
 * from the trunk and hold it out in both hands with the capped pen on it, and hand both over, free. The visitor's view
 * and steps are directed on their own client ({@code StrangerShow}). They get up only when hurt or when it is time to
 * leave. Someone who has had the book trades with them as with any wandering trader.
 */
public class StrangerEntity extends WanderingTrader {
    public static final String GIFT_TAG = "witchsatelier_stranger_gift";
    /**
     * Entity events: the book is handed over, the Stranger is leaving, a showing begins (or begins at the fetching of
     * the book, the magic already seen), the book held out is put back.
     */
    public static final byte GIFT_EVENT = 90, VANISH_EVENT = 91, SHOW_EVENT = 92, FETCH_EVENT = 93, RETURN_EVENT = 94;
    public static final int VANISH_TICKS = 40;
    /**
     * The showing, in ticks from its start: the call ends; the talk of what magic is begins; the carriage drawn in light flies up out of the hand; the
     * clear spring wells up out of the cobbles; the stones light up; the magic is over; the book is out of the trunk
     * and held out; and it is handed over.
     */
    public static final int CALL_END = 30, WONDER_AT = 70, CARRIAGE_AT = 106, SPRING_AT = 252, PATH_AT = 296,
            MAGIC_END = 356, FETCH_END = 382, GIVE_AT = 416;
    /** The handing over, and the putting back of a book when the showing is cut short. */
    public static final int GIVE_TICKS = 24, RETURN_TICKS = 22;
    /** Sitting down, getting up calmly, getting up startled. */
    public static final int SIT_TICKS = 40, STAND_TICKS = 36, STARTLE_TICKS = 14;
    /** How long before the magic is shown to the same visitor again (the showing starts when they click him). */
    public static final int AGAIN = 600;
    public static final byte STANDING = 0, SEATED = 1, STARTLED = 2;

    private static final EntityDataAccessor<Byte> SEAT = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HAS_STALL = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Vector3f> STALL = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Byte> RUN = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> OVER = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> STALL_YAW = SynchedEntityData.defineId(StrangerEntity.class, EntityDataSerializers.FLOAT);

    /** Both sides: the tick the seat last changed on (the client's own count). */
    private int seatAt = -10000;
    /** Client side: the ticks the showing, the giving, the putting back and the leaving began on. */
    private int showAt = -10000, giftAt = -10000, returnAt = -10000, vanishAt = -10000;
    private boolean showOn;

    /** Server side: the visitor, the start of the scene, and whether they have reached for the book already. */
    private UUID showFor;
    private int showStart;
    private boolean asked;
    private int lastHurt = -10000;
    private final Map<UUID, Long> shownAt = new HashMap<>();

    public StrangerEntity(EntityType<? extends WanderingTrader> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SEAT, SEATED);
        b.define(TARGET, -1);
        b.define(HAS_STALL, false);
        b.define(STALL, new Vector3f());
        b.define(STALL_YAW, 0f);
        b.define(RUN, (byte) 0);
        b.define(OVER, (byte) 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SEAT.equals(key) && level().isClientSide && tickCount > 1) seatAt = tickCount;
        if (RUN.equals(key)) runAt = tickCount;
    }

    // ------------------------------------------------------------------------------------------------- the run

    /** Server side: what he is about while he leads somebody into his labyrinth, or null on all his other visits. */
    private StrangerRun run;
    /** Found in a saved world, left from a run that was broken off. */
    private boolean leftOver;
    private int runAt = -10000;

    /** What he does on his run, for all to see: nothing of the kind, stands and looks, runs, waits, is gone in a wisp of mist. */
    public StrangerRun.Phase runPhase() {
        return StrangerRun.Phase.ALL[Mth.clamp(entityData.get(RUN), 0, StrangerRun.Phase.ALL.length - 1)];
    }

    public void runPhase(StrangerRun.Phase phase) {
        if (runPhase() == phase) return;
        entityData.set(RUN, (byte) phase.ordinal());
        runAt = tickCount;
    }

    /** Ticks since the phase last changed (with the frame's fraction). */
    public float runTime(float partialTick) {
        return tickCount - runAt + partialTick;
    }

    /** Whether there is only mist where he was: a moment after it has closed about him, or at once for whoever flies right into it. */
    public boolean gone(float partialTick) {
        return runPhase() == StrangerRun.Phase.SLIP && (runTime(partialTick) > StrangerRun.HIDDEN || level().getNearestPlayer(this, 3.8) != null);
    }

    /** Which shoulder he looks back over while he runs: 1 the right one, -1 the left, 0 neither. */
    public byte over() {
        return entityData.get(OVER);
    }

    void over(int side) {
        entityData.set(OVER, (byte) side);
    }

    public boolean running() {
        return run != null;
    }

    public StrangerRun run() {
        return run;
    }

    /** From now on he is only there for this, and never sits down again. */
    void begin(StrangerRun run) {
        this.run = run;
        tillDawn = false;
        setDespawnDelay(0);
        goalSelector.removeAllGoals(g -> true);
        targetSelector.removeAllGoals(g -> true);
        clearRestriction();
        getNavigation().stop();
        getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.05);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(80);
    }

    /** Light of foot: no crop is trodden down, no plate pressed and no wire tripped by him while he runs. */
    @Override
    public boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        return !running() && super.canTrample(state, pos, fallDistance);
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return running() || super.isIgnoringBlockTriggers();
    }

    @Override
    public boolean canBeLeashed() {
        return !running() && super.canBeLeashed();
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        return !running() && super.startRiding(vehicle, force);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (run != null) run.over();
        super.remove(reason);
    }

    // ------------------------------------------------------------------------------------------------- the stall

    public byte seat() {
        return entityData.get(SEAT);
    }

    private void setSeat(byte s) {
        if (seat() == s) return;
        entityData.set(SEAT, s);
        seatAt = tickCount;
    }

    /** Ticks since the seat last changed (with the frame's fraction). */
    public float seatTime(float partialTick) {
        return tickCount - seatAt + partialTick;
    }

    /** How long the change to the present seat takes. */
    public int seatTicks() {
        return switch (seat()) {
            case SEATED -> SIT_TICKS;
            case STARTLED -> STARTLE_TICKS;
            default -> STAND_TICKS;
        };
    }

    /** Seated, or still sitting down or getting up: the Stranger does not walk. */
    public boolean atStall() {
        return seat() == SEATED || seatTime(0) < seatTicks();
    }

    public boolean hasStall() {
        return entityData.get(HAS_STALL);
    }

    public Vec3 stall() {
        Vector3f v = entityData.get(STALL);
        return new Vec3(v.x, v.y, v.z);
    }

    public float stallYaw() {
        return entityData.get(STALL_YAW);
    }

    /** Sets the stall here, facing that way, and sits the Stranger down at it at once (as spawned). */
    public void sitAt(Vec3 pos, float yaw) {
        entityData.set(HAS_STALL, true);
        entityData.set(STALL, new Vector3f((float) pos.x, (float) pos.y, (float) pos.z));
        entityData.set(STALL_YAW, yaw);
        moveTo(pos.x, pos.y, pos.z, yaw, 0);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        entityData.set(SEAT, SEATED);
        seatAt = -10000;
        setWanderTarget(BlockPos.containing(pos));
        restrictTo(BlockPos.containing(pos), 8);
    }

    /** Come for the evening: he stays while it is dark and leaves at dawn. */
    private boolean tillDawn;
    /** The night he came for (see {@link StrangerSpawner#night}). */
    private long tillNight;

    public void stayTillDawn() {
        tillDawn = true;
        if (level() instanceof ServerLevel here) tillNight = StrangerSpawner.night(here);
        setDespawnDelay(NIGHT);
    }

    public boolean staysTillDawn() {
        return tillDawn;
    }

    private static final int NIGHT = 24000;

    /**
     * Whether he is left over from an earlier night (his chunk was not loaded at dawn) in a village that has tonight's
     * visitor already: then he goes. With no other about, he is tonight's.
     */
    private boolean relieved(ServerLevel here) {
        long night = StrangerSpawner.night(here);
        if (night == tillNight) return false;
        if (!here.getEntitiesOfClass(StrangerEntity.class, getBoundingBox().inflate(160),
                s -> s != this && s.isAlive() && s.tillDawn && s.tillNight == night).isEmpty()) return true;
        tillNight = night;
        return false;
    }

    /** Monsters pay him no heed: he sits out the whole night in a dark lane. */
    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    /** No draught of invisibility at nightfall, as the wandering trader's: he is there to be found. */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> g instanceof UseItemGoal<?>);
    }

    @Override
    public boolean isImmobile() {
        int d = getDespawnDelay();
        return super.isImmobile() || isAlive() && (atStall() || leftOver || d > 0 && d <= VANISH_TICKS + STAND_TICKS);
    }

    @Override
    public boolean isPushable() {
        return !atStall() && super.isPushable();
    }

    @Override
    public void tick() {
        super.tick();
        if (atStall() && hasStall() && isAlive()) {
            // seated at the stall the body keeps facing out from it; only the head turns
            float yaw = stallYaw();
            setYRot(yaw);
            yBodyRot = yaw;
            yBodyRotO = yaw;
            if (seat() == SEATED && seatTime(0) > 2 && !level().isClientSide) {
                Vec3 at = stall();
                if (distanceToSqr(at) > 0.01) setPos(at.x, at.y, at.z);
            }
            yHeadRot = yaw + Mth.clamp(Mth.wrapDegrees(yHeadRot - yaw), -75, 75);
        }
    }

    // ------------------------------------------------------------------------------------------------- the showing

    /** The entity the showing is for, or null. Client and server. */
    public Entity showTarget() {
        int id = entityData.get(TARGET);
        return id < 0 ? null : level().getEntity(id);
    }

    /** Ticks into the showing (with the frame's fraction), or -1 when none is going on. Client side. */
    public float showTime(float partialTick) {
        return showOn ? tickCount - showAt + partialTick : -1;
    }

    /** Ticks into the handing over of the book, or -1. Client side. */
    public float giftTime(float partialTick) {
        float t = tickCount - giftAt + partialTick;
        return t >= 0 && t < GIVE_TICKS ? t : -1;
    }

    /** Ticks into the putting back of a book not taken, or -1. Client side. */
    public float returnTime(float partialTick) {
        float t = tickCount - returnAt + partialTick;
        return t >= 0 && t < RETURN_TICKS ? t : -1;
    }

    /** For the films: the showing is for this entity. */
    public void setShowTarget(Entity e) {
        entityData.set(TARGET, e == null ? -1 : e.getId());
    }

    /** For the films: sits down or gets up as the server would, or (instant) is found that way. */
    public void debugSeat(byte s, boolean instant) {
        setSeat(s);
        if (instant) seatAt = -10000;
    }

    private boolean showing() {
        return showFor != null;
    }

    private boolean shownRecently(Player p) {
        Long at = shownAt.get(p.getUUID());
        return at != null && level().getGameTime() - at < AGAIN;
    }

    private void startShow(Player p, boolean skipMagic) {
        showFor = p.getUUID();
        showStart = tickCount - (skipMagic ? MAGIC_END : 0);
        asked = false;
        entityData.set(TARGET, p.getId());
        level().broadcastEntityEvent(this, skipMagic ? FETCH_EVENT : SHOW_EVENT);
        playSound(ModSounds.CLOTH_RUSTLE.get(), 0.5f, 0.8f);
    }

    private void endShow(Player p, boolean putBack) {
        if (p != null) shownAt.put(p.getUUID(), level().getGameTime());
        if (putBack) level().broadcastEntityEvent(this, RETURN_EVENT);
        showFor = null;
        asked = false;
        entityData.set(TARGET, -1);
    }

    private static boolean given(Player visitor) {
        return visitor.getPersistentData().getBoolean(GIFT_TAG);
    }

    private boolean canShowTo(Player visitor) {
        return visitor.isAlive() && !visitor.isSpectator() && !given(visitor) && visitor.distanceToSqr(this) <= 12 * 12;
    }

    /** The book and the pen, free: the book bought in canon is a gift here, the pen ("the wand") a gift in both. */
    private void handOver(Player player) {
        player.getPersistentData().putBoolean(GIFT_TAG, true);
        give(player, GlyphLibrary.volumeBook(GlyphLibrary.PRIMER, random));
        give(player, InkPenItem.withInkAttached());
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 0.8f, 0.7f);
        level().broadcastEntityEvent(this, GIFT_EVENT);
        MagicTrigger.fire(player, "stranger_gift");
        endShow(player, false);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (running() || runPhase() != StrangerRun.Phase.NONE) return InteractionResult.PASS;
        if (level().isClientSide || player.getPersistentData().getBoolean(GIFT_TAG)) return super.mobInteract(player, hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (seat() != SEATED || getDespawnDelay() > 0 && getDespawnDelay() <= VANISH_TICKS + STAND_TICKS) return InteractionResult.CONSUME;
        if (!showing()) {
            // the magic is shown once in a while; come back soon after and the book is simply fetched
            startShow(player, shownRecently(player));
        } else if (player.getUUID().equals(showFor)) {
            // reaching for the book does not cut the magic short: it is handed over once it is held out
            asked = true;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (running() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // whoever strikes at him strikes his cloak
            if (source.getEntity() != null) run.struck();
            return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide) {
            lastHurt = tickCount;
            if (showing()) endShow(level().getPlayerByUUID(showFor), true);
            if (seat() == SEATED) setSeat(STARTLED);
        }
        return hit;
    }

    @Override
    public void handleEntityEvent(byte id) {
        switch (id) {
            case GIFT_EVENT -> { if (showOn) giftAt = tickCount; showOn = false; }
            case VANISH_EVENT -> { vanishAt = tickCount; showOn = false; }
            case SHOW_EVENT -> { showAt = tickCount; showOn = true; }
            case FETCH_EVENT -> { showAt = tickCount - MAGIC_END; showOn = true; }
            case RETURN_EVENT -> { if (showOn) returnAt = tickCount; showOn = false; }
            default -> super.handleEntityEvent(id);
        }
    }

    /** Ticks into the leaving, or -1. It runs a little past VANISH_TICKS so one kept by a trade comes back. Client side. */
    public float vanishTime(float partialTick) {
        float t = tickCount - vanishAt + partialTick;
        return t >= 0 && t < VANISH_TICKS + 14 ? t : -1;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            clientEffects();
            return;
        }
        if (leftOver) {
            discard();
            return;
        }
        if (run != null) {
            if (getDespawnDelay() == VANISH_TICKS) level().broadcastEntityEvent(this, VANISH_EVENT);
            else if (getDespawnDelay() <= 0) run.tick();
            return;
        }
        int leaveAt = VANISH_TICKS + STAND_TICKS;
        if (tillDawn && level() instanceof ServerLevel here) {
            if (StrangerSpawner.dusk(here) && !relieved(here)) {
                if (getDespawnDelay() > 0 && getDespawnDelay() < NIGHT / 2) setDespawnDelay(NIGHT);
            } else {
                tillDawn = false;
                if (getDespawnDelay() > leaveAt + 3) setDespawnDelay(leaveAt + 3);
            }
        }
        // a showing holds the Stranger here until it is over
        if (showing() && getDespawnDelay() > 0 && getDespawnDelay() <= leaveAt + 2) setDespawnDelay(leaveAt + 3);
        if (getDespawnDelay() == leaveAt && seat() == SEATED) setSeat(STANDING);
        // the moment before its time is up the Stranger turns in its cloak and is gone; the server takes it away
        // VANISH_TICKS later, unless a trade holds it
        if (getDespawnDelay() == VANISH_TICKS && !isTrading()) level().broadcastEntityEvent(this, VANISH_EVENT);
        boolean leaving = getDespawnDelay() > 0 && getDespawnDelay() <= leaveAt + 40;

        if (!hasStall() && onGround()) sitAt(position(), getYRot());

        if (showing()) {
            Player p = level().getPlayerByUUID(showFor);
            int t = tickCount - showStart;
            if (p == null || !canShowTo(p) || seat() != SEATED) {
                endShow(p, true);
            } else {
                look(p);
                if (t == PATH_AT) level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.NEUTRAL, 0.8f, 1.2f);
                if (t == CARRIAGE_AT + 10) level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.AMETHYST_CLUSTER_STEP,
                        SoundSource.NEUTRAL, 0.7f, 1.4f);
                if (t == SPRING_AT + 6) level().playSound(null, getX(), getY(), getZ(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                        SoundSource.NEUTRAL, 0.6f, 1.1f);
                if (t == MAGIC_END + 4) playSound(ModSounds.CLOTH_RUSTLE.get(), 0.5f, 1f);
                if (t >= GIVE_AT || asked && t >= FETCH_END + 6) handOver(p);
            }
        } else if (seat() == SEATED) {
            Player near = level().getNearestPlayer(this, 8);
            if (near != null && !near.isSpectator()) look(near);
            else setXRot(Mth.approach(getXRot(), 0, 2));
        }
        if (seat() != SEATED && !leaving && hasStall() && tickCount - lastHurt > 300 && !atStall()) {
            // calm again: back to the stall and down onto the cloak
            Vec3 at = stall();
            if (distanceToSqr(at) < 0.3 * 0.3 && onGround()) {
                // turned round to face out from the stall first, then down
                getNavigation().stop();
                setPos(at.x, at.y, at.z);
                float d = Mth.wrapDegrees(stallYaw() - getYRot());
                if (Math.abs(d) > 4) {
                    float yaw = getYRot() + Mth.clamp(d, -10, 10);
                    setYRot(yaw);
                    setYBodyRot(yaw);
                    setYHeadRot(yaw);
                } else {
                    setSeat(SEATED);
                }
            } else if (tickCount % 20 == 0) {
                getNavigation().moveTo(at.x, at.y, at.z, 0.5);
            }
        }
    }

    /** Turns the head toward that one, within what a seated body allows, easing round rather than snapping. */
    private void look(Entity p) {
        double dx = p.getX() - getX(), dz = p.getZ() - getZ(), dy = p.getEyeY() - getEyeY();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        float yaw = getYRot() + Mth.clamp(Mth.wrapDegrees(want - getYRot()), -75, 75);
        yHeadRot = Mth.approachDegrees(yHeadRot, yaw, 9);
        float pitch = (float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        setXRot(Mth.approach(getXRot(), Mth.clamp(pitch, -35, 30), 4));
    }

    /** Client: the departing Stranger's last sparks. */
    private void clientEffects() {
        float v = vanishTime(0);
        if (v > 8 && v < VANISH_TICKS && random.nextFloat() < 0.8f) {
            double a = random.nextDouble() * Math.PI * 2, r = 0.3 + 0.4 * (v / VANISH_TICKS);
            level().addParticle(ParticleTypes.ENCHANT, getX() + Math.cos(a) * r, getY() + 0.3 + random.nextDouble() * 1.6,
                    getZ() + Math.sin(a) * r, -Math.cos(a) * 0.4, 0.2, -Math.sin(a) * 0.4);
        }
    }

    // ------------------------------------------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (running()) tag.putBoolean("Running", true);
        tag.putByte("Seat", seat() == STARTLED ? STANDING : seat());
        if (tillDawn) {
            tag.putBoolean("TillDawn", true);
            tag.putLong("TillNight", tillNight);
        }
        if (hasStall()) {
            Vec3 s = stall();
            tag.putDouble("StallX", s.x);
            tag.putDouble("StallY", s.y);
            tag.putDouble("StallZ", s.z);
            tag.putFloat("StallYaw", stallYaw());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        leftOver = tag.getBoolean("Running");
        tillDawn = tag.getBoolean("TillDawn");
        tillNight = tag.getLong("TillNight");
        if (tag.contains("Seat")) entityData.set(SEAT, tag.getByte("Seat"));
        if (tag.contains("StallX")) {
            entityData.set(HAS_STALL, true);
            entityData.set(STALL, new Vector3f((float) tag.getDouble("StallX"), (float) tag.getDouble("StallY"), (float) tag.getDouble("StallZ")));
            entityData.set(STALL_YAW, tag.getFloat("StallYaw"));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    private static void give(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    @Override
    protected void updateTrades() {
        MerchantOffers offers = getOffers();
        ItemStack book = GlyphLibrary.randomVolume(random);
        ItemStack page = GlyphLibrary.preparedPageItem(random);
        ItemStack page2 = GlyphLibrary.preparedPageItem(random);
        for (MerchantOffer o : List.of(
                new MerchantOffer(new ItemCost(Items.EMERALD, 12), book, 1, 10, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 8), GlyphLibrary.contraptionsBook(), 1, 8, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 16), GlyphLibrary.volumeBook(GlyphLibrary.RING_NOTES, random), 1, 12, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), page, 3, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), page2, 3, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 4), new ItemStack(ModItems.INK_PEN.get()), 2, 4, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(ModItems.CONJURING_INK.get()), 6, 2, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 5), new ItemStack(ModItems.WATERPROOF_INK.get()), 3, 3, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 6), new ItemStack(ModItems.PALM_QUIRE.get()), 1, 5, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 8), new ItemStack(ModItems.SILVERWOOD_SAPLING.get()), 2, 5, 0.05f),
                new MerchantOffer(new ItemCost(Items.EMERALD, 2), new ItemStack(ModItems.BLACKENED_TWIG.get(), 4), 4, 2, 0.05f))) {
            offers.add(o);
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        super.playStepSound(pos, state);
        if (running()) {
            // round a corner he is followed by ear
            playSound(state.getSoundType(level(), pos, this).getStepSound(), 0.6f, 1.05f);
            playSound(ModSounds.CLOTH_RUSTLE.get(), 0.9f, 0.9f + random.nextFloat() * 0.2f);
        } else if (random.nextInt(2) == 0) playSound(ModSounds.CLOTH_RUSTLE.get(), 0.35f, 0.85f + random.nextFloat() * 0.3f);
    }
}
