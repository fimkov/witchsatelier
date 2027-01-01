package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.event.LivingFallEvent;
import com.fimkov.witchsatelier.platform.event.VanillaGameEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * The dragon of the endless labyrinth (episodes 5 and 6): blue scaled, pale bellied, a cream frill between its horns. The
 * labyrinth is its ground and it minds who walks there. The server picks what it does (an {@link Act}), how it feels (a
 * {@link Mood}) and what it looks at; the client alone turns those into motion.
 */
public class LabyrinthDragonEntity extends PathfinderMob implements Enemy, CloudBed.Guest {
    /** What it is doing. Acts with a length end by themselves; the others last until something else begins. */
    public enum Act {
        NONE(0, 0),
        /** Nose low, breath drawn in, head swung from side to side. */
        SNIFF(64, 0),
        /** Head lowered to {@link #gaze()} and held there, one eye to a window or a gap. */
        PEER(0, 0),
        ROAR(70, 22),
        /** Neck drawn back, then shot out at {@link #gaze()}, jaws shut on the hit. */
        SNAP(34, 16),
        /** A forefoot raised and brought down and across; which one is {@link #left()}. */
        CLAW(38, 18),
        /** The hips turn and the tail comes round low, from the side {@link #left()} tells. */
        TAIL(46, 22),
        /** Reared up, both forefeet brought down on what is before it. */
        SMASH(48, 26),
        /** Gathered low before a leap. */
        CROUCH(18, 0),
        /** In the air with wings half shut, and gliding with them spread. */
        LEAP(0, 0), GLIDE(0, 0),
        LAND(26, 2),
        STAGGER(44, 0),
        /** Drowsy: blinks, sways, folds its legs, lays the head down; then asleep. */
        SETTLE(110, 0), SLEEP(0, 0), WAKE(80, 0),
        DIE(130, 0),
        /** At the top of a leap: neck and claws drawn back, then thrown at whoever flies there. */
        SNATCH(32, 12),
        /** Low on its legs with wings raised, then two heavy beats: about to fly. */
        RISE(36, 0),
        /** Borne by its wings; and shooting down at someone with these half shut. */
        FLY(0, 0), DIVE(0, 0),
        /** Head down and a shoulder turned to a wall; and through it, for as long as that takes. {@link #left()}: which shoulder. */
        BRACE(20, 0), BARGE(0, 0);

        /** Length in ticks, 0 for one that lasts; and the tick its blow falls. */
        public final int ticks, hit;

        Act(int ticks, int hit) {
            this.ticks = ticks;
            this.hit = hit;
        }

        static final Act[] ALL = values();
    }

    /** CALM walks its rounds; WARY has heard or smelled something; HUNTING has seen someone; HURT is badly wounded. */
    public enum Mood {
        CALM, WARY, HUNTING, HURT;

        static final Mood[] ALL = values();
    }

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> GAZE = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.VECTOR3);
    /** Seen from anywhere in its world, however far: so it is in the labyrinth. */
    private static final EntityDataAccessor<Boolean> FAR_SEEN = SynchedEntityData.defineId(LabyrinthDragonEntity.class, EntityDataSerializers.BOOLEAN);
    /** The world it belongs to. */
    public static final ResourceKey<Level> LABYRINTH = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "labyrinth"));
    /** No gaze: it looks where the head is turned. */
    private static final Vector3f NOWHERE = new Vector3f(0, -4096, 0);

    private static final DragonBody.Part[] PARTS = DragonBody.Part.ALL;
    /** How far from its guard point it minds anything, unless set otherwise. */
    public static final int GROUND = 96;

    private final DragonPart[] parts = new DragonPart[PARTS.length];
    /** The yaw each link of the tail trails at. */
    private final float[] tail = new float[DragonBody.TAIL_LINKS];
    private boolean placed;
    /** How it thinks; made on the client too, but only the server asks it anything. */
    final DragonMind mind;
    final DragonWay way;
    final DragonVoice voice = new DragonVoice(this);
    private BlockPos guard;
    private int range = GROUND;
    private List<Vec3> rounds = List.of();
    private boolean aiming;
    private long staggered = -10000, stoneUntil, stoneAgain;
    private int stoned;
    private int actLeft;
    /** Client only: how it stands from frame to frame, and the client tick its act began. */
    public Object motion;
    public int actSince;
    /** Client: the ticks it last flinched and trod, and how hard; and what takes its drawn body on, set by its renderer. */
    public int flinched, trod;
    public float trodden;
    public static java.util.function.Consumer<LabyrinthDragonEntity> mover = e -> {};
    /** Led by a scene and not by its own mind. */
    public boolean puppet;

    public LabyrinthDragonEntity(EntityType<? extends LabyrinthDragonEntity> type, Level level) {
        super(type, level);
        noCulling = true;
        mind = new DragonMind(this);
        way = mind.way;
        for (int i = 0; i < parts.length; i++) parts[i] = new DragonPart(this, PARTS[i]);
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        xpReward = 150;
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 300).add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ARMOR, 8).add(Attributes.ATTACK_DAMAGE, 14).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 72).add(Attributes.STEP_HEIGHT, DragonBody.STEP).add(Attributes.SAFE_FALL_DISTANCE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, 0);
        b.define(MOOD, (byte) 0);
        b.define(GAZE, NOWHERE);
        b.define(FAR_SEEN, false);
    }

    // ------------------------------------------------------------------------------------------------ what it does

    public Act act() {
        return Act.ALL[(entityData.get(ACT) & 31) % Act.ALL.length];
    }

    /** Whether the act is done with the left foot, or from the left. */
    public boolean left() {
        return (entityData.get(ACT) & 32) != 0;
    }

    public void act(Act a) {
        act(a, false);
    }

    /** Begins an act; the same one again starts it over, unless it is one that lasts. */
    public void act(Act a, boolean left) {
        if (a == act() && a.ticks == 0) return;
        actLeft = a.ticks;
        entityData.set(ACT, a.ordinal() | (left ? 32 : 0) | ((entityData.get(ACT) >> 6) + 1 & 0xFFFF) << 6);
    }

    /** Ticks into an act that runs its length, on the server. */
    public int actTick() {
        return act().ticks - actLeft;
    }

    public boolean busy() {
        return act().ticks > 0;
    }

    public Mood mood() {
        return Mood.ALL[Mth.clamp(entityData.get(MOOD), 0, Mood.ALL.length - 1)];
    }

    public void mood(Mood m) {
        entityData.set(MOOD, (byte) m.ordinal());
    }

    /** The place in the world it looks at, or null. */
    public Vec3 gaze() {
        Vector3f g = entityData.get(GAZE);
        return g.y() <= -4000 ? null : new Vec3(g);
    }

    public void gaze(Vec3 at) {
        entityData.set(GAZE, at == null ? NOWHERE : at.toVector3f());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key)) actSince = tickCount;
    }

    /** Whether it lies down to sleep or sleeps. */
    public boolean asleep() {
        return act() == Act.SETTLE || act() == Act.SLEEP;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (actLeft > 0 && --actLeft == 0) act(act() == Act.SETTLE ? Act.SLEEP : Act.NONE);
        if (stiff()) way.hold(null);
        else if (!puppet) mind.tick();
    }

    // ------------------------------------------------------------------------------------------------ its ground

    /** The place it guards and comes back to: where it first stood, unless it was given another. */
    public Vec3 guard() {
        if (guard == null) guard = blockPosition();
        return Vec3.atBottomCenterOf(guard);
    }

    /** Gives it a place to guard, and how far from there it minds anything at all. */
    public void guard(BlockPos at, int range) {
        guard = at.immutable();
        this.range = range;
    }

    /** The same in a city whose streets it is to walk: the places it passes on its rounds, none far from the next. */
    public void guard(BlockPos at, int range, List<BlockPos> rounds) {
        guard(at, range);
        this.rounds = rounds.stream().map(Vec3::atBottomCenterOf).toList();
    }

    /** Of its city: what no blow of it brings down, that nobody is cut off from the way on; and the spell's tower, which falls only to a blow meant for someone. */
    private List<AABB> spared = List.of();
    private AABB tower;

    public void spare(List<AABB> places, AABB tower) {
        spared = List.copyOf(places);
        this.tower = tower;
    }

    /** Whether it has been told what to spare; it does not remember that itself. */
    public boolean told() {
        return tower != null;
    }

    boolean spares(BlockPos pos, boolean lured) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        if (!lured && tower != null && tower.contains(x, y, z)) return true;
        for (AABB a : spared) if (a.contains(x, y, z)) return true;
        return false;
    }

    /** Where it passes on its rounds; empty when it only keeps about its guard point. */
    List<Vec3> rounds() {
        return rounds;
    }

    boolean within(Vec3 at) {
        Vec3 g = guard();
        return Math.abs(at.x - g.x) <= range && Math.abs(at.z - g.z) <= range;
    }

    /** The nearest place to that one within its ground. */
    Vec3 inside(Vec3 at) {
        if (within(at)) return at;
        Vec3 g = guard();
        double most = Math.max(0, range - 0.5);
        return new Vec3(Mth.clamp(at.x, g.x - most, g.x + most), at.y, Mth.clamp(at.z, g.z - most, g.z + most));
    }

    /** Whom it is after, for whatever asks a mob's target. */
    void aimAt(LivingEntity e) {
        if (getTarget() == e) return;
        aiming = true;
        setTarget(e);
        aiming = false;
    }

    /** A spell that takes a mob's target away dazzles it for a moment. */
    @Override
    public void setTarget(LivingEntity e) {
        boolean had = getTarget() != null;
        super.setTarget(e);
        if (e == null && had && !aiming && !level().isClientSide) mind.senses.dazzle();
    }

    // ------------------------------------------------------------------------------------------------ its body

    @Override
    public void tick() {
        super.tick();
        if (!placed) for (int i = 0; i < tail.length; i++) tail[i] = yBodyRot;
        DragonBody.follow(tail, yBodyRot);
        Vec3 g = gaze();
        Vec3[] at = DragonBody.place(yBodyRot, g == null ? null : g.subtract(position()), act(), sinceAct(), left(), tail);
        for (int i = 0; i < parts.length; i++) parts[i].put(position().add(at[i]), !placed);
        placed = true;
        if (level().isClientSide) {
            mover.accept(this);
            return;
        }
        voice.tick();
        if (isAlive()) shoulder();
    }

    private float sinceAct() {
        return level().isClientSide || !busy() || isDeadOrDying() ? isDeadOrDying() ? deathTime : tickCount - actSince : actTick();
    }

    float spread() {
        return DragonBody.spread(act(), sinceAct());
    }

    public DragonPart part(DragonBody.Part p) {
        return parts[p.ordinal()];
    }

    /** The loader looks for these two by name. */
    public boolean isMultipartEntity() {
        return true;
    }

    public DragonPart[] getParts() {
        return parts;
    }

    /** The parts are numbered on from the whole, the same on both sides. */
    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) if (parts[i] != null) parts[i].setId(id + i + 1);
    }

    @Override
    public void travel(Vec3 input) {
        if (puppet) super.travel(input);
        else if (isEffectiveAi()) mind.way.travel();
        calculateEntityAnimation(false);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        // the whole body turns as one; the neck is the client's
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
                yHeadRot = getYRot();
            }
        };
    }

    /** Small creatures in its way are shoved to the side of it, as far as there is room. */
    private void shoulder() {
        if (tickCount % 2 != 0 || getDeltaMovement().horizontalDistanceSqr() < 0.0025) return;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().deflate(0.3, 0, 0.3), e -> e != this && !(e instanceof Player) && e.isPushable() && e.getBbWidth() < 2)) {
            Vec3 own = DragonBody.own(e.position().subtract(position()), getYRot());
            Vec3 aside = DragonBody.turned(new Vec3(own.x < 0 ? -0.35 : 0.35, 0.08, 0.1), getYRot());
            e.push(aside.x, aside.y, aside.z);
        }
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** Too heavy for wind and spells to lift. */
    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.LEVITATION) && super.canBeAffected(effect);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH) || super.isInvulnerableTo(source);
    }

    // ------------------------------------------------------------------------------------------------ hurt and killed

    boolean hurt(DragonPart part, DamageSource source, float amount) {
        boolean open = part.kind == DragonBody.Part.HEAD && mind.blows.open();
        if (!hurt(source, amount * part.kind.hurt)) return false;
        if (level() instanceof ServerLevel level) scales(level, part, source);
        // struck on the head while it is thrown out: it reels, but not again and again
        if (open && amount >= 4 && isAlive() && level().getGameTime() - staggered > 260) {
            staggered = level().getGameTime();
            act(Act.STAGGER, random.nextBoolean());
        }
        return true;
    }

    /** Scales fly from where it was struck. */
    private void scales(ServerLevel level, DragonPart part, DamageSource source) {
        var box = part.getBoundingBox();
        Vec3 from = source.getDirectEntity() == null ? source.getSourcePosition() : source.getDirectEntity() instanceof LivingEntity one ? one.getEyePosition() : source.getDirectEntity().position();
        Vec3 at = from == null ? box.getCenter() : box.contains(from) ? from : box.clip(from, box.getCenter()).orElse(box.getCenter());
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_TERRACOTTA.defaultBlockState()), at.x, at.y, at.z, 14, 0.18, 0.18, 0.18, 0.12);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.LIGHT_BLUE_TERRACOTTA.defaultBlockState()), at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0.12);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && isAlive()) mind.hurt(source, amount);
        return hit;
    }

    /**
     * Stone creeps over it as over anyone, but it is too large to be held: it stands stiff until the crust bursts, for a
     * shorter time each time soon after. Returns whether it stands still now.
     */
    public boolean stiffen() {
        long now = level().getGameTime();
        if (now < stoneAgain) return false;
        stoned = now - stoneAgain > 2400 ? 1 : stoned + 1;
        stoneUntil = now + 160 / stoned;
        stoneAgain = stoneUntil + 200;
        act(Act.STAGGER, random.nextBoolean());
        return true;
    }

    /** Takes all it was after from its mind. */
    public void forget() {
        mind.forget();
    }

    /**
     * Struck senseless for so long: it falls where it is and lies as if asleep. Neither noise nor anybody in the air wakes
     * it before its time, and blows only once the first {@link DragonMind#DEEP} ticks are over.
     */
    public void knockOut(int ticks) {
        if (!puppet && isAlive()) mind.knockOut(ticks);
    }

    boolean stiff() {
        return level().getGameTime() < stoneUntil;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!dead || level().isClientSide) return;
        gaze(null);
        act(Act.DIE);
    }

    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime < Act.DIE.ticks || level().isClientSide || isRemoved()) return;
        level().broadcastEntityEvent(this, (byte) 60);
        remove(RemovalReason.KILLED);
    }

    @Override
    public void cloudGone(CloudBed bed) {
        mind.wake(null);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Whatever sounds in the world is told to every dragon about; each makes of it what it can hear. */
    public static void onGameEvent(VanillaGameEvent e) {
        DragonSenses.onGameEvent(e);
    }

    /** Whether someone may be flying: a first rough look, for the dragon to be there to judge. */
    public static boolean offGround(Player p) {
        Entity body = p.getRootVehicle();
        return !p.isSpectator() && !p.getAbilities().invulnerable && !body.onGround() && Flight.open(body, 3);
    }

    /** Someone falls: whom a dragon has struck out of the air comes down hard, but is not killed by that alone. */
    public static void onFall(LivingFallEvent e) {
        DragonBlows.onFall(e);
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level().isClientSide) return;
        DragonSenses.LISTENING.add(this);
        if (level().dimension() == LABYRINTH) farSeen(true);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        // in singleplayer the client's copy leaves whenever nobody is near: that must not deafen the real one
        if (!level().isClientSide) DragonSenses.LISTENING.remove(this);
    }

    // ------------------------------------------------------------------------------------------------ seen from afar

    public boolean farSeen() {
        return entityData.get(FAR_SEEN);
    }

    public void farSeen(boolean on) {
        entityData.set(FAR_SEEN, on);
    }

    /** Only those in the same labyrinth see it: the next one lies in the same world, far beyond the rock. */
    @Override
    public boolean broadcastToPlayer(net.minecraft.server.level.ServerPlayer player) {
        return super.broadcastToPlayer(player) && (level().dimension() != LABYRINTH
                || com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell.at(getX(), getZ()).equals(com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell.at(player.getX(), player.getZ())));
    }

    /** On a client that has not the ground under it loaded it moves all the same. */
    @Override
    public boolean isAlwaysTicking() {
        return level() != null && level().isClientSide || super.isAlwaysTicking();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return farSeen() || distance < 192 * 192;
    }

    // ------------------------------------------------------------------------------------------------ kept, and heard

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Mood", mood().name());
        tag.putLong("Guard", BlockPos.containing(guard()).asLong());
        tag.putInt("Range", range);
        tag.putLongArray("Rounds", rounds.stream().mapToLong(r -> BlockPos.containing(r).asLong()).toArray());
        tag.putBoolean("Asleep", asleep());
        mind.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Mood m : Mood.ALL) if (m.name().equals(tag.getString("Mood"))) mood(m);
        if (tag.contains("Guard")) guard = BlockPos.of(tag.getLong("Guard"));
        if (tag.contains("Range")) range = tag.getInt("Range");
        rounds = java.util.Arrays.stream(tag.getLongArray("Rounds")).mapToObj(r -> Vec3.atBottomCenterOf(BlockPos.of(r))).toList();
        if (tag.getBoolean("Asleep")) act(Act.SLEEP);
        mind.load(tag);
    }

    void sound(Reg<SoundEvent, SoundEvent> what, float volume, float pitch) {
        level().playSound(null, getX(), getY() + 3, getZ(), what.get(), getSoundSource(), volume, pitch * (0.94f + random.nextFloat() * 0.12f));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return asleep() || mood() == Mood.CALM ? null : ModSounds.DRAGON_GROWL.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 260;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.DRAGON_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DRAGON_DEATH.get();
    }

    /** Its own voice is made of several sounds; everything else sounds as it is. */
    @Override
    public void makeSound(SoundEvent sound) {
        if (level().isClientSide) return;
        if (sound == ModSounds.DRAGON_GROWL.get()) voice.say(DragonVoice.Call.GROWL, 0.9f);
        else if (sound == ModSounds.DRAGON_HURT.get()) voice.say(DragonVoice.Call.HURT, 1);
        else if (sound == ModSounds.DRAGON_DEATH.get()) voice.say(DragonVoice.Call.DEATH, 1);
        else super.makeSound(sound);
    }

    @Override
    protected float getSoundVolume() {
        return 2.2f;
    }

    @Override
    protected float nextStep() {
        return moveDist + 1.6f;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // each client sounds its steps itself, as the feet it draws come down
    }
}
