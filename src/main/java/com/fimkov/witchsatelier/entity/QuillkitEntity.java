package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * The Quillkit: a small round forest animal with ears like folded paper fans and a tail that ends in a feather. It is the
 * mod's own creature, not one from the manga. It loves ink: it trots up to a pen at work, watches the tip, dips its tail
 * in open inkwells and leaves faint prints that fade.
 * <p>
 * It never fights, carries nothing, finds nothing and touches no glyph. The server picks what it does (an {@link Act});
 * the client alone turns that into motion ({@code QuillkitMotion}).
 */
public class QuillkitEntity extends TamableAnimal {
    /** What it is doing. Acts with a length end by themselves; the others last until something else begins. */
    public enum Act {
        NONE(0), SLEEP(0), WATCH(0), WAKE(64), SNIFF(44), DIP(60), HOP(22), PET(50), SHAKE(40), PUFF(40), PREEN(80);

        /** Length in ticks, 0 for one that lasts. */
        public final int ticks;

        Act(int ticks) {
            this.ticks = ticks;
        }

        static final Act[] ALL = values();
    }

    /** The natural coats, with how common each is. */
    public enum Coat {
        RUSSET("russet", 45), ASH("ash", 28), CREAM("cream", 20), SOOT("soot", 7);

        public final String id;
        final int weight;

        Coat(String id, int weight) {
            this.id = id;
            this.weight = weight;
        }

        static final Coat[] ALL = values();

        public static Coat of(int i) {
            return ALL[Mth.clamp(i, 0, ALL.length - 1)];
        }

        static Coat random(RandomSource r) {
            int n = r.nextInt(100);
            for (Coat c : ALL) if ((n -= c.weight) < 0) return c;
            return RUSSET;
        }
    }

    /** What wins one over. */
    public static final TagKey<Item> TREATS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "quillkit_treats"));
    /** Ticks a full dip of ink stays on the tail. */
    public static final int INK_TICKS = 2400;
    /** Steps the ink fades in, so the colour is not sent every tick. */
    private static final int INK_STEPS = 12;

    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(QuillkitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> INK = SynchedEntityData.defineId(QuillkitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> COAT = SynchedEntityData.defineId(QuillkitEntity.class, EntityDataSerializers.BYTE);

    private int actLeft, inkLeft, shakeIn = -1, startleRest, preenIn;
    private Vec3 safeSpot;

    /** Client only: the {@code QuillkitMotion} of this one, and the client tick its act began. */
    public Object motion;
    public int actSince;
    /** Client only: where it last left a print, and how many it has left. */
    public Vec3 lastPrint = Vec3.ZERO;
    public int prints;
    /** Client only: called each client tick for one with ink on its tail. */
    public static java.util.function.Consumer<QuillkitEntity> clientPrints = q -> {};

    public QuillkitEntity(EntityType<? extends QuillkitEntity> type, Level level) {
        super(type, level);
        preenIn = 300 + random.nextInt(600);
        setPathfindingMalus(PathType.WATER, 8);
        setPathfindingMalus(PathType.WATER_BORDER, 6);
        setPathfindingMalus(PathType.POWDER_SNOW, -1);
        setPathfindingMalus(PathType.DANGER_POWDER_SNOW, -1);
        setPathfindingMalus(PathType.DANGER_FIRE, -1);
        setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
        setPathfindingMalus(PathType.LAVA, -1);
        setPathfindingMalus(PathType.DANGER_OTHER, 16);
        setPathfindingMalus(PathType.DAMAGE_OTHER, -1);
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 8).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 16).add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.SAFE_FALL_DISTANCE, 6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new QuillkitGoals.Busy(this));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new QuillkitGoals.Bolt(this));
        goalSelector.addGoal(4, new QuillkitGoals.DozeByOwner(this));
        goalSelector.addGoal(5, new QuillkitGoals.SeekInk(this));
        goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.15, 7, 2.5f));
        goalSelector.addGoal(7, new BreedGoal(this, 0.9));
        goalSelector.addGoal(8, new QuillkitGoals.Nap(this));
        goalSelector.addGoal(9, new WaterAvoidingRandomStrollGoal(this, 0.8, 0.0015f));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 7, 0.03f));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACT, 0);
        b.define(INK, 0);
        b.define(COAT, (byte) 0);
    }

    // ------------------------------------------------------------------------------------------------ what it does

    public Act act() {
        return Act.ALL[(entityData.get(ACT) & 15) % Act.ALL.length];
    }

    /** Begins an act; the same one again starts it over. */
    public void act(Act a) {
        if (a == act() && a.ticks == 0) return;
        actLeft = a.ticks;
        entityData.set(ACT, a.ordinal() | ((entityData.get(ACT) >> 4) + 1 & 0xFFFF) << 4);
    }

    /** Whether it is in the middle of an act that runs its length. */
    public boolean busy() {
        return act().ticks > 0;
    }

    public boolean dozing() {
        return act() == Act.SLEEP;
    }

    /** Wakes it with a stretch and a yawn; true when it was asleep. */
    public boolean rouse() {
        if (!dozing()) return false;
        act(Act.WAKE);
        sound(ModSounds.QUILLKIT_YAWN.get(), 0.5f);
        return true;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key)) actSince = tickCount;
    }

    public Coat coat() {
        return Coat.of(entityData.get(COAT));
    }

    public void coat(Coat c) {
        entityData.set(COAT, (byte) c.ordinal());
    }

    /** The ink on its tail as ARGB, the alpha how much is left; 0 for none. */
    public int ink() {
        return entityData.get(INK);
    }

    /** Sets the look of the ink alone: for the one drawn on a shoulder. */
    public void showInk(int argb) {
        entityData.set(INK, argb);
    }

    /** Gets a tail full of ink of that colour. The ink comes from nowhere: no bottle or well is the emptier for it. */
    public void dip(int rgb) {
        inkLeft = INK_TICKS;
        entityData.set(INK, 0xFF000000 | rgb & 0xFFFFFF);
    }

    private void fadeInk() {
        if (inkLeft <= 0) return;
        inkLeft = isInWaterOrRain() ? Math.max(0, inkLeft - 40) : inkLeft - 1;
        int step = Mth.ceil(inkLeft * INK_STEPS / (float) INK_TICKS);
        int want = step == 0 ? 0 : step * 255 / INK_STEPS << 24 | ink() & 0xFFFFFF;
        if (want != ink()) entityData.set(INK, want);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            if (ink() != 0) clientPrints.accept(this);
            return;
        }
        if (busy() && --actLeft <= 0) {
            Act done = act();
            act(Act.NONE);
            if (done == Act.DIP) act(Act.HOP);
        }
        fadeInk();
        boolean wet = isInWater();
        if (wet) shakeIn = 14;
        else if (shakeIn > 0 && onGround() && --shakeIn == 0) shakeOff();
        if (wet && dozing()) act(Act.NONE);
        if (isOrderedToSit() && tickCount % 20 == 0) dozeWhereItSits();
        if (startleRest > 0) startleRest--;
        else if ((tickCount + getId()) % 8 == 0) mindSprinters();
        if (onGround() && tickCount % 40 == 0 && !isInLava()) safeSpot = position();
        if (act() == Act.NONE && !isPathFinding() && --preenIn <= 0) {
            preenIn = 500 + random.nextInt(900);
            act(Act.PREEN);
        }
    }

    /** Told to stay, it still falls asleep when its witch does, where it sits. */
    private void dozeWhereItSits() {
        LivingEntity owner = getOwner();
        boolean asleep = owner != null && owner.isSleeping() && distanceToSqr(owner) < 144;
        if (asleep && act() == Act.NONE) act(Act.SLEEP);
        else if (!asleep) rouse();
    }

    private void shakeOff() {
        if (busy()) { shakeIn = 6; return; }
        act(Act.SHAKE);
        sound(ModSounds.QUILLKIT_SHAKE.get(), 0.4f);
        ((ServerLevel) level()).sendParticles(com.fimkov.witchsatelier.fx.Drawn.drop(), getX(), getY() + 0.3, getZ(), 7, 0.2, 0.12, 0.2, 0.04);
    }

    /** A stranger running right at it makes it puff up; its own witch never does. */
    private void mindSprinters() {
        Player p = level().getNearestPlayer(this, 3.2);
        if (p == null || !p.isSprinting() || p.isSpectator() || isOwnedBy(p) || isTame()) return;
        startle(p.position());
    }

    /** Puffs up at something frightening, and bolts from it once the fright lets go. */
    public void startle(Vec3 from) {
        startleRest = 200;
        fright = from;
        act(Act.PUFF);
        sound(ModSounds.QUILLKIT_STARTLE.get(), 0.6f);
    }

    /** What frightened it last, until it has run from it. */
    Vec3 fright;
    /** Busy about some ink, whose sniffing and dipping are part of the errand and must not end it. */
    boolean seeking;

    void sound(SoundEvent s, float volume) {
        playSound(s, volume, getVoicePitch());
    }

    // -------------------------------------------------------------------------------------------- hands and treats

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(TREATS);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean mine = isTame() && isOwnedBy(player);
        if (isFood(held)) {
            if (level().isClientSide) return InteractionResult.CONSUME;
            treat(player, hand, held);
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (mine && held.getItem() instanceof InkPenItem) {
            if (player instanceof ServerPlayer sp && !isBaby()) QuillkitPerch.climb(sp, this);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.isEmpty()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.CONSUME;
        if (mine && player.isShiftKeyDown()) {
            rouse();
            setOrderedToSit(!isOrderedToSit());
            navigation.stop();
            return InteractionResult.SUCCESS;
        }
        pet(player);
        return InteractionResult.SUCCESS;
    }

    /** A stroke of the hand: it leans in with its eyes shut, or, still wild, thinks about it and shies back. */
    public void pet(Player player) {
        getLookControl().setLookAt(player, 30, 30);
        if (!isTame()) {
            if (act() == Act.PUFF) return;
            act(Act.SNIFF);
            sound(ModSounds.QUILLKIT_SNIFF.get(), 0.5f);
            return;
        }
        navigation.stop();
        act(Act.PET);
        sound(ModSounds.QUILLKIT_PURR.get(), 0.5f);
        level().broadcastEntityEvent(this, (byte) 18);
    }

    private void treat(Player player, InteractionHand hand, ItemStack held) {
        rouse();
        int rgb = inkOf(held);
        if (isTame() && isOwnedBy(player) && !player.isShiftKeyDown() && (isBaby() || canFallInLove() && getAge() == 0 && !isInLove() && ink() != 0)) {
            // already inky and offered more: it is in the mood for company, or a kit grows a little
            if (isBaby()) ageUp(getSpeedUpSecondsWhenFeeding(-getAge()), true);
            else setInLove(player);
        } else if (!isTame()) {
            // a true bottle of a witch's ink always wins it over, a squid's ink one time in three
            if (held.getItem() instanceof InkBottleItem || random.nextInt(3) == 0) {
                tame(player);
                navigation.stop();
                level().broadcastEntityEvent(this, (byte) 7);
            } else level().broadcastEntityEvent(this, (byte) 6);
        }
        spend(player, hand, held);
        heal(4);
        dip(rgb);
        act(Act.DIP);
        sound(ModSounds.QUILLKIT_DIP.get(), 0.5f);
    }

    private static void spend(Player player, InteractionHand hand, ItemStack held) {
        if (held.getItem() instanceof InkBottleItem)
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.GLASS_BOTTLE)));
        else held.consume(1, player);
    }

    /** The colour an ink item leaves on the tail. */
    public static int inkOf(ItemStack stack) {
        if (stack.getItem() instanceof InkBottleItem b) return tailColor(b.ink);
        return stack.is(Items.GLOW_INK_SAC) ? 0x2FB4A6 : 0x2A2338;
    }

    /** An ink as it shows on fur and in prints: a little lighter than on a page, where near-black would swallow it. */
    public static int tailColor(InkType t) {
        return switch (t) {
            case CONJURING -> 0x3A2A78;
            case WATERPROOF -> 0x12707C;
            case INVISIBLE -> 0xB9B0E6;
            case LASTING -> 0x8A5216;
            case BLOOD -> 0x8A1220;
            case CHALK -> 0xD8C8E0;
            case SEARED -> 0x3A2418;
        };
    }

    // ----------------------------------------------------------------------------------------- staying out of harm

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.FREEZE) || source.is(DamageTypes.STALAGMITE);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (isInvulnerableTo(source)) return false;
        Entity by = source.getEntity();
        if (isTame() && by instanceof LivingEntity le && isOwnedBy(le)) {
            // its own witch's hand or spell: no harm done, only a fright
            if (startleRest <= 0) startle(by.position());
            return false;
        }
        setOrderedToSit(false);
        if (isTame() && amount >= getHealth()) {
            bolt();
            return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && isAlive()) startle(by == null ? position() : by.position());
        return hit;
    }

    /** What would have killed a tame one sends it home instead: to its witch's side, or the last safe ground it stood on. */
    private void bolt() {
        setHealth(Math.max(getHealth(), 2));
        clearFire();
        invulnerableTime = 40;
        fallDistance = 0;
        if (getOwner() != null) tryToTeleportToOwner();
        if (safeSpot != null && (isInLava() || getY() < level().getMinBuildHeight() || getOwner() == null))
            teleportTo(safeSpot.x, safeSpot.y, safeSpot.z);
        setDeltaMovement(Vec3.ZERO);
        startle(position());
    }

    @Override
    protected void onBelowWorld() {
        if (isTame() && (safeSpot != null || getOwner() != null)) bolt();
        else super.onBelowWorld();
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    // ------------------------------------------------------------------------------------------ kits and spawning

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        QuillkitEntity kit = ModEntities.QUILLKIT.get().create(level);
        if (kit == null) return null;
        kit.coat(random.nextBoolean() || !(other instanceof QuillkitEntity q) ? coat() : q.coat());
        if (isTame()) {
            kit.setOwnerUUID(getOwnerUUID());
            kit.setTame(true, true);
        }
        return kit;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data) {
        coat(Coat.random(random));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Lit grass, as other animals ask, thinned by the server's own setting. */
    public static boolean canSpawn(EntityType<QuillkitEntity> type, LevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (MobSpawnType.isSpawner(reason)) return true;
        BlockState floor = level.getBlockState(pos.below());
        return random.nextDouble() < ServerConfig.get(ServerConfig.QUILLKIT_CHANCE)
                && (floor.is(BlockTags.ANIMALS_SPAWNABLE_ON) || floor.is(BlockTags.DIRT)) && isBrightEnoughToSpawn(level, pos);
    }

    // ------------------------------------------------------------------------------------------------ voice, saving

    @Override
    protected SoundEvent getAmbientSound() {
        return dozing() ? ModSounds.QUILLKIT_SLEEP.get() : ModSounds.QUILLKIT_SQUEAK.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.QUILLKIT_STARTLE.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.QUILLKIT_STARTLE.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.35f;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(state.getSoundType(level(), pos, this).getStepSound(), 0.05f, 1.7f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Coat", coat().id);
        tag.putInt("InkColor", ink() & 0xFFFFFF);
        tag.putInt("InkLeft", inkLeft);
        tag.putBoolean("Dozing", dozing());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Coat c : Coat.ALL) if (c.id.equals(tag.getString("Coat"))) coat(c);
        inkLeft = Mth.clamp(tag.getInt("InkLeft"), 0, INK_TICKS);
        entityData.set(INK, inkLeft == 0 ? 0 : Math.max(1, Mth.ceil(inkLeft * INK_STEPS / (float) INK_TICKS)) * 255 / INK_STEPS << 24
                | tag.getInt("InkColor") & 0xFFFFFF);
        if (tag.getBoolean("Dozing")) act(Act.SLEEP);
    }

    @Override
    public Vec3 getLeashOffset() {
        return new Vec3(0, 0.5 * getEyeHeight(), getBbWidth() * 0.3);
    }
}
