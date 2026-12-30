package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.event.LivingExperienceDropEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

public class KnightMoralisEntity extends PathfinderMob {
    /** Ticks before a knight's first binding, and the wait between bindings (plus up to BIND_SPREAD more). */
    static final int BIND_FIRST = 20, BIND_EVERY = 80, BIND_SPREAD = 40;

    private int bindCooldown = BIND_FIRST;

    /**
     * Which uniform this knight wears, 0 to 2: Easthies' dress, a squad knight's, the captain's. Picked at spawn
     * ({@link #pickLook}), synched to clients and saved; -1 only before it is picked.
     */
    private static final EntityDataAccessor<Byte> LOOK = SynchedEntityData.defineId(KnightMoralisEntity.class, EntityDataSerializers.BYTE);
    public static final int LOOK_EASTHIES = 0, LOOK_SQUAD = 1, LOOK_CAPTAIN = 2;

    /** A uniform by weight: half the order wears a squad knight's, three in eight Easthies' dress, one in eight a captain's. */
    public static int pickLook(net.minecraft.util.RandomSource r) {
        int n = r.nextInt(8);
        return n < 4 ? LOOK_SQUAD : n < 7 ? LOOK_EASTHIES : LOOK_CAPTAIN;
    }

    /** This knight's uniform, 0 to 2; a knight not picked yet (a client's stand-in) wears one fixed by its UUID. */
    public int look() {
        int v = entityData.get(LOOK);
        return v >= 0 ? v : pickLook(net.minecraft.util.RandomSource.create(getUUID().getLeastSignificantBits()));
    }

    public void setLook(int look) {
        entityData.set(LOOK, (byte) Mth.clamp(look, 0, 2));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, (byte) -1);
    }

    private UUID quarry;
    private long huntId;

    private int leaving;

    private int stuck;
    private double lastGap = Double.MAX_VALUE;

    public KnightMoralisEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        xpReward = MAX_XP;
    }

    /** The stats a knight has against a quarry of middling gear (see {@link #fitTo(double)}). */
    public static final double BASE_HEALTH = 120, BASE_ARMOR = 16, BASE_TOUGHNESS = 8, BASE_DAMAGE = 11, KNOCKBACK_RESISTANCE = 0.5;

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ARMOR, BASE_ARMOR).add(Attributes.ARMOR_TOUGHNESS, BASE_TOUGHNESS)
                .add(Attributes.ATTACK_DAMAGE, BASE_DAMAGE).add(Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_RESISTANCE);
    }

    /*
     * Matching the quarry's gear, so the order is a wall for a witch in netherite and still beatable for one in leather.
     *
     * When the knights are sent, the hunted player's gear is read as a score g from 0 to 1:
     *
     *   g = 0.45 * min(armor / 20, 1) + 0.20 * min(toughness / 12, 1) + 0.35 * clamp((attackDamage - 1) / 9, 0, 1)
     *
     * armor, toughness and attackDamage are the player's own attribute values, so worn armour and the weapon in the main
     * hand count (and so does Strength). Nothing at all is 0; full iron with an iron sword is about 0.53; full diamond
     * with a diamond sword about 0.82; full netherite with a netherite sword about 0.92; a hard-hitting modded weapon
     * on top of netherite reaches 1.
     *
     * Every stat then runs along two straight pieces:
     *
     *   g = 0           the FLOOR_* value (a beginner can still win),
     *   g = GEAR_PIVOT  the BASE_* value from attributes(),
     *   g = 1           BASE_* + BONUS_*.
     *
     * The difference from the base is one permanent ADD_VALUE modifier per attribute under GEAR_FIT, so sending the
     * knights again replaces it instead of stacking.
     *
     * Knights carry no sword (1.8.2): they fight with spells only, and the same score, with the Taboo edge the hunt
     * adds to it, is the knight's might (see {@link #might()}), which picks its spells and their power.
     */
    public static final ResourceLocation GEAR_FIT = ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "knight_gear_fit");
    public static final double GEAR_PIVOT = 0.5;
    static final double ARMOR_FULL = 20, TOUGHNESS_FULL = 12, DAMAGE_FIST = 1, DAMAGE_FULL = 10;
    static final double WEIGHT_ARMOR = 0.45, WEIGHT_TOUGHNESS = 0.20, WEIGHT_DAMAGE = 0.35;
    public static final double FLOOR_HEALTH = 70, FLOOR_ARMOR = 8, FLOOR_TOUGHNESS = 2, FLOOR_DAMAGE = 6;
    public static final double BONUS_HEALTH = 80, BONUS_ARMOR = 4, BONUS_TOUGHNESS = 0, BONUS_DAMAGE = 5;

    /** The gear score of a player with these attribute values, from 0 (nothing) to 1 (full netherite and a strong weapon). */
    public static double gearScore(double armor, double toughness, double attackDamage) {
        double g = WEIGHT_ARMOR * Mth.clamp(armor / ARMOR_FULL, 0, 1)
                + WEIGHT_TOUGHNESS * Mth.clamp(toughness / TOUGHNESS_FULL, 0, 1)
                + WEIGHT_DAMAGE * Mth.clamp((attackDamage - DAMAGE_FIST) / (DAMAGE_FULL - DAMAGE_FIST), 0, 1);
        return Mth.clamp(g, 0, 1);
    }

    public static double gearScore(Player p) {
        return gearScore(p.getAttributeValue(Attributes.ARMOR), p.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                p.getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    /** One stat at gear score g: FLOOR at 0, BASE at GEAR_PIVOT, BASE + BONUS at 1, straight in between. */
    public static double statFor(double g, double floor, double base, double bonus) {
        g = Mth.clamp(g, 0, 1);
        return g < GEAR_PIVOT ? Mth.lerp(g / GEAR_PIVOT, floor, base) : base + bonus * (g - GEAR_PIVOT) / (1 - GEAR_PIVOT);
    }

    /** Fits this knight to the gear of the player it is sent after. */
    public void fitTo(Player p) {
        fitTo(gearScore(p));
    }

    /** Fits this knight to a gear score from 0 to 1, and heals it to its new full health. */
    public void fitTo(double g) {
        might = Mth.clamp(g, 0, 1);
        fit(Attributes.MAX_HEALTH, statFor(g, FLOOR_HEALTH, BASE_HEALTH, BONUS_HEALTH) - BASE_HEALTH);
        fit(Attributes.ARMOR, statFor(g, FLOOR_ARMOR, BASE_ARMOR, BONUS_ARMOR) - BASE_ARMOR);
        fit(Attributes.ARMOR_TOUGHNESS, statFor(g, FLOOR_TOUGHNESS, BASE_TOUGHNESS, BONUS_TOUGHNESS) - BASE_TOUGHNESS);
        fit(Attributes.ATTACK_DAMAGE, statFor(g, FLOOR_DAMAGE, BASE_DAMAGE, BONUS_DAMAGE) - BASE_DAMAGE);
        setHealth(getMaxHealth());
    }

    private void fit(Holder<Attribute> attribute, double delta) {
        AttributeInstance a = getAttribute(attribute);
        if (a == null) return;
        a.addOrReplacePermanentModifier(new AttributeModifier(GEAR_FIT, delta, AttributeModifier.Operation.ADD_VALUE));
    }

    /**
     * The experience a knight leaves: worth the fight, but no farm, since knights come only for forbidden magic and the
     * rite of forgetting waits for whoever casts it.
     */
    public static final int MIN_XP = 15, MAX_XP = 25;

    @Override
    protected int getBaseExperienceReward() {
        // not Mob's, which adds 1 to 3 for each item the knight holds
        return MIN_XP + random.nextInt(MAX_XP - MIN_XP + 1);
    }

    /** Last word on a knight's experience, after enchantments and other mods have had theirs. */
    public static void capExperience(LivingExperienceDropEvent e) {
        if (e.getEntity() instanceof KnightMoralisEntity && e.getDroppedExperience() > MAX_XP) e.setDroppedExperience(MAX_XP);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TalonsGoal(this));
        goalSelector.addGoal(1, new BindGoal(this));
        goalSelector.addGoal(2, new SpellGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return leaving == 0 && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, BrimhatEntity.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> leaving == 0 && p instanceof Player pl && (Taboo.of(pl) >= Taboo.huntThreshold() || BrimhatEntity.wearsBrimhatHat(pl))));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, SpawnGroupData data) {
        // no sword: the palm quire their spells are carried in (the manga's memory erasure is one too)
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        setDropChance(EquipmentSlot.MAINHAND, 0f);

        setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        setDropChance(EquipmentSlot.OFFHAND, 0f);
        setLook(pickLook(level.getRandom()));
        return super.finalizeSpawn(level, difficulty, type, data);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!recentlyHit) return;
        if (random.nextFloat() < 0.22f) spawnAtLocation(new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        // a knight carries forbidden pages it has taken from witches: now and then one falls from its coat
        if (random.nextFloat() < 0.05f) spawnAtLocation(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.forbiddenPageItem(random));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return quarry == null && distance > 128 * 128;
    }

    public void hunt(Player p, long hunt) {
        quarry = p.getUUID();
        huntId = hunt;
        setTarget(p);
        setPersistenceRequired();
    }

    public long huntId() {
        return leaving > 0 ? 0 : huntId;
    }

    public boolean isHunting(Player p) {
        return quarry != null && quarry.equals(p.getUUID());
    }

    /** How long a knight that is done walks off before it vanishes. */
    public static final int LEAVE_TICKS = 80;

    public void leave() {
        leave(LEAVE_TICKS);
    }

    /** Stops fighting and vanishes (with its arrival light) within {@code ticks}; a knight already going may go sooner. */
    public void leave(int ticks) {
        ticks = Math.max(1, ticks);
        if (leaving > 0) {
            leaving = Math.min(leaving, ticks);
            return;
        }
        leaving = ticks;
        quarry = null;
        setTarget(null);
        setLastHurtByMob(null);
        setAggressive(false);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (quarry != null) {
            tag.putUUID("Quarry", quarry);
            tag.putLong("Hunt", huntId);
        }
        if (leaving > 0) tag.putInt("Leaving", leaving);
        tag.putDouble("Might", might);
        tag.putByte("Look", (byte) look());
        if (!broken.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (var b : broken) {
                CompoundTag t = new CompoundTag();
                t.put("Pos", net.minecraft.nbt.NbtUtils.writeBlockPos(b.pos()));
                t.put("State", net.minecraft.nbt.NbtUtils.writeBlockState(b.state()));
                list.add(t);
            }
            tag.put("Broken", list);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        quarry = tag.hasUUID("Quarry") ? tag.getUUID("Quarry") : null;
        huntId = tag.getLong("Hunt");
        leaving = tag.getInt("Leaving");
        setLook(tag.contains("Look") ? tag.getByte("Look") : pickLook(random));
        might = tag.contains("Might") ? Mth.clamp(tag.getDouble("Might"), 0, 1) : GEAR_PIVOT;
        broken.clear();
        var list = tag.getList("Broken", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            var pos = net.minecraft.nbt.NbtUtils.readBlockPos(t, "Pos");
            if (pos.isEmpty()) continue;
            broken.add(new Broken(pos.get(), net.minecraft.nbt.NbtUtils.readBlockState(level().holderLookup(net.minecraft.core.registries.Registries.BLOCK), t.getCompound("State"))));
        }
        blackPennant(false);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel sl)) return;
        if (talonsCooldown > 0) talonsCooldown--;
        if (castCooldown > 0) castCooldown--;
        if (flying > 0) fly(sl);
        if (leaving > 0) {
            setTarget(null);
            if (--leaving <= 0) vanish(sl);
            else if (leaving % 20 == 0 && getNavigation().isDone()) {
                Vec3 away = DefaultRandomPos.getPos(this, 12, 4);
                if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 0.8);
            }
            return;
        }
        if (quarry == null || tickCount % 10 != 0) return;
        Player p = sl.getPlayerByUUID(quarry);

        if (p == null || !p.isAlive() || Taboo.huntOf(p) != huntId) {
            leave();
            return;
        }
        double gap = distanceTo(p);
        if (gap > 96) {
            vanish(sl);
            return;
        }
        if (!p.isCreative() && !p.isSpectator() && getTarget() != p) setTarget(p);

        if (gap > 4 && gap > lastGap - 0.5) stuck += 10;
        else stuck = 0;
        lastGap = gap;
        if (stuck >= 100) {
            stuck = 0;
            lastGap = Double.MAX_VALUE;
            // can't walk there: step close by, else take off on the shoes, else break a way in
            if (!stepTo(sl, p) && !takeOff(sl, p)) breakThrough(sl, p);
        }
        // a quarry high on a pillar or out over a drop: the shoes carry the knight there
        if (flying == 0 && p.getY() - getY() > 4 && gap < 24 && getNavigation().isDone()) takeOff(sl, p);
    }

    // ---- the shoes: canon knights fly on sylph shoes ----

    /** Ticks of flight left; while flying the knight goes straight for its quarry through the air. */
    private int flying;

    private boolean takeOff(ServerLevel sl, Player p) {
        if (flying > 0) return true;
        // nowhere to land near the quarry (a burrow): flying will not help
        if (!roomNear(sl, p)) return false;
        flying = 100;
        setNoGravity(true);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.BREEZE_JUMP, SoundSource.HOSTILE, 0.8f, 1.2f);
        sl.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(1f), getX(), getY(), getZ(), 8, 0.3, 0.05, 0.3, 0.02);
        return true;
    }

    private void fly(ServerLevel sl) {
        Player p = quarry == null ? null : sl.getPlayerByUUID(quarry);
        Vec3 to = p == null ? null : p.position().add(0, 1.2, 0);
        if (--flying <= 0 || to == null || (onGround() && flying < 90) || position().distanceTo(to) < 2.5) {
            flying = 0;
            setNoGravity(false);
            return;
        }
        Vec3 v = to.subtract(position()).normalize().scale(0.38);
        setDeltaMovement(getDeltaMovement().scale(0.5).add(v.scale(0.5)));
        hurtMarked = true;
        resetFallDistance();
        getLookControl().setLookAt(p);
        if (tickCount % 4 == 0) sl.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(0.6f), getX(), getY(), getZ(), 1, 0.15, 0.02, 0.15, 0.01);
    }

    /** Whether there is anywhere a knight could stand within a few blocks of the quarry. */
    private boolean roomNear(ServerLevel sl, Player p) {
        BlockPos c = p.blockPosition();
        for (int dx = -3; dx <= 3; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -3; dz <= 3; dz++)
            if (standable(sl, c.offset(dx, dy, dz))) return true;
        return false;
    }

    // ---- Wall Breaker: a quarry gone to ground is dug out, and the stone is put back after ----

    private record Broken(BlockPos pos, BlockState state) {}
    private final java.util.List<Broken> broken = new java.util.ArrayList<>();
    /** Blocks a knight breaks to reach a burrow at most; every one is put back when the knight is gone. */
    static final int MAX_BROKEN = 24;
    static final float MAX_HARDNESS = 3.5f;

    /** Breaks a way in towards {@code p} now, as a stuck knight does (the stone is put back when the knight is gone). */
    public void digTowards(Player p) {
        if (level() instanceof ServerLevel sl) breakThrough(sl, p);
    }

    public int brokenCount() {
        return broken.size();
    }

    private void breakThrough(ServerLevel sl, Player p) {
        Vec3 from = getEyePosition(), to = p.getEyePosition();
        Vec3 step = to.subtract(from);
        double len = step.length();
        if (len < 1e-3) return;
        step = step.scale(0.25 / len);
        Vec3 at = from;
        int done = 0;
        for (double d = 0; d < len && broken.size() < MAX_BROKEN; d += 0.25) {
            at = at.add(step);
            BlockPos pos = BlockPos.containing(at);
            // a corridor two blocks high, so the knight can walk it
            for (BlockPos b : new BlockPos[]{pos, pos.below()}) {
                if (p.getBoundingBox().inflate(0.1).intersects(new net.minecraft.world.phys.AABB(b))) continue;
                BlockState st = sl.getBlockState(b);
                if (st.isAir() || st.getCollisionShape(sl, b).isEmpty()) continue;
                float hard = st.getDestroySpeed(sl, b);
                if (hard < 0 || hard > MAX_HARDNESS || st.hasBlockEntity() || !sl.getFluidState(b).isEmpty()) return;
                if (!com.fimkov.witchsatelier.spell.Earthworks.mayChange(sl, b, getUUID(), true)) return;
                broken.add(new Broken(b.immutable(), st));
                sl.levelEvent(2001, b, net.minecraft.world.level.block.Block.getId(st));
                sl.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                done++;
            }
        }
        if (done > 0) {
            swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            sl.playSound(null, getX(), getY(), getZ(), SoundEvents.GRAVEL_BREAK, SoundSource.HOSTILE, 1.5f, 0.6f);
            getNavigation().moveTo(p, 1.1);
        }
    }

    /**
     * Puts back every block this knight broke, where nothing has taken its place since. A block in a chunk that is not
     * loaded, or with a creature standing in it, is handed to {@link com.fimkov.witchsatelier.util.TimedBlocks} to put
     * back later: the knight is going and cannot come back for it.
     */
    private void restoreBroken(ServerLevel sl) {
        for (int i = broken.size() - 1; i >= 0; i--) {
            Broken b = broken.get(i);
            if (!sl.isLoaded(b.pos())) {
                com.fimkov.witchsatelier.util.TimedBlocks.restoreLater(sl, b.pos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), b.state());
                continue;
            }
            BlockState now = sl.getBlockState(b.pos());
            if (!now.canBeReplaced()) continue;
            if (!sl.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(b.pos()), e -> e instanceof LivingEntity && e != this).isEmpty()) {
                com.fimkov.witchsatelier.util.TimedBlocks.restoreLater(sl, b.pos(), now, b.state());
                continue;
            }
            sl.setBlock(b.pos(), b.state(), 3);
            sl.levelEvent(2001, b.pos(), net.minecraft.world.level.block.Block.getId(b.state()));
        }
        broken.clear();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        // its binding light goes out with it: a witch held by a fallen knight is not left for the next to take
        if (level() instanceof ServerLevel sl) {
            for (var spell : com.fimkov.witchsatelier.glyph.GlyphService.activeSpells(sl))
                if (!spell.stopped() && getUUID().equals(spell.caster)) com.fimkov.witchsatelier.glyph.GlyphService.stop(sl, spell);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        // unloaded with its chunk, the knight keeps its list and puts the stone back when it is done later
        if (level() instanceof ServerLevel sl && reason != RemovalReason.UNLOADED_TO_CHUNK && reason != RemovalReason.UNLOADED_WITH_PLAYER) restoreBroken(sl);
        super.remove(reason);
    }

    private void vanish(ServerLevel sl) {
        sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.05);
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 0.8f, 1.2f);
        discard();
    }

    public static void arrive(ServerLevel sl, Vec3 at) {
        sl.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 30, 0.3, 0.8, 0.3, 0.05);
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 0.8f, 0.8f);
    }

    private boolean stepTo(ServerLevel sl, Player p) {
        for (int i = 0; i < 16; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = 2 + random.nextDouble() * 2;
            BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY() + random.nextInt(3) - 1, p.getZ() + Math.sin(a) * d);
            if (!standable(sl, at)) continue;
            arrive(sl, position());
            moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, getYRot(), getXRot());
            getNavigation().stop();
            arrive(sl, position());
            return true;
        }
        return false;
    }

    static boolean standable(ServerLevel sl, BlockPos at) {
        return sl.getBlockState(at.below()).isFaceSturdy(sl, at.below(), Direction.UP)
                && sl.getBlockState(at).getCollisionShape(sl, at).isEmpty() && sl.getBlockState(at.above()).getCollisionShape(sl, at.above()).isEmpty()
                && sl.getFluidState(at).isEmpty();
    }

    public static final byte BIND_EVENT = 60;

    public int bindPose;

    /** Sent when a knight starts drawing an attack glyph in the air: its casting hand comes up for {@link #CAST_POSE} ticks. */
    public static final byte CAST_EVENT = 61;

    public int castPose;

    @Override
    public void handleEntityEvent(byte id) {
        if (id == BIND_EVENT) bindPose = 24;
        else if (id == CAST_EVENT) castPose = CAST_POSE;
        else super.handleEntityEvent(id);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && entityData.get(LOOK) < 0) setLook(pickLook(random));
        // side by side, not one in the other: those hats and staves need room
        if (!level().isClientSide && onGround()) for (KnightMoralisEntity k : level().getEntitiesOfClass(KnightMoralisEntity.class, getBoundingBox().inflate(1))) {
            Vec3 off = position().subtract(k.position()).multiply(1, 0, 1);
            double d = off.length();
            if (k == this || !k.isAlive() || d > 1.5) continue;
            Vec3 to = d > 0.05 ? off.scale(1 / d) : new Vec3(getId() > k.getId() ? 1 : -1, 0, 0);
            setDeltaMovement(getDeltaMovement().add(to.scale(0.05 * (1.5 - d))));
        }
        if (level().isClientSide && bindPose > 0) bindPose--;
        if (level().isClientSide && castPose > 0) castPose--;
    }

    static class BindGoal extends Goal {
        private final KnightMoralisEntity knight;

        BindGoal(KnightMoralisEntity knight) {
            this.knight = knight;
            setFlags(EnumSet.noneOf(Flag.class));
        }

        @Override
        public boolean canUse() {
            return knight.getTarget() != null && --knight.bindCooldown <= 0 && knight.distanceTo(knight.getTarget()) < 24
                    && knight.getSensing().hasLineOfSight(knight.getTarget());
        }

        @Override
        public void start() {
            LivingEntity t = knight.getTarget();
            if (t == null || !(knight.level() instanceof ServerLevel sl)) return;
            BlockPos below = t.blockPosition().below();
            Vec3 o = new Vec3(t.getX(), below.getY() + 1.02, t.getZ());
            SpellProgram p = new SpellProgram(Sigil.LIGHT, null, Form.MANIFEST, false, o, new Vec3(0, 1, 0), new Vec3(0, 1, 0),
                    1.4, 3, 60, false, true, false, 0, 0, 0, false, 0).withMods(SpellProgram.BIND);
            GlyphService.startSpell(sl, SurfacePlane.of(below, Direction.UP), p, knight.getUUID(), false);
            sl.playSound(null, t.getX(), t.getY(), t.getZ(), ModSounds.KNIGHT_BIND.get(), SoundSource.HOSTILE, 1f, 1f);
            knight.bindCooldown = BIND_EVERY + knight.random.nextInt(BIND_SPREAD);
            sl.broadcastEntityEvent(knight, BIND_EVENT);
            Net.toNear(sl, knight.position(), 96, new Payloads.PennantFx(knight.getId(), t.getId(),
                    (float) t.getX(), (float) t.getY(), (float) t.getZ(), 60));
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    /*
     * Spells, not swords (1.8.2). A knight fights only with attack glyphs from Notes on Self-Defence, drawn in the air
     * from its palm quire, besides the binding light (BindGoal) and Sinsinger's Talons (TalonsGoal). Every hurt is
     * still the knight's, so Forgetting keeps the quarry at half a heart, bound or not: knights never kill.
     *
     * The knight's might m (0 to 1) is the score it was fitted to: the quarry's gear plus the Taboo edge of the hunt.
     *
     *   Water Bolts      always        2 + round(2m) bolts that soak
     *   Hurling Gale     always        one gust, cast when the quarry comes closer than NEAR to throw them back
     *   Stone Spear      m >= 0.35     one heavy spear
     *   Crystal Needles  m >= 0.65     2 + round(2m) needles that go through up to three creatures
     *
     * The spells' power is 10m, and a knight draws one every castEvery(m) ticks: 70 at m = 0, 40 at m = 1.
     */
    public static final double STONE_MIGHT = 0.35, CRYSTAL_MIGHT = 0.65;
    public static final int CAST_POSE = 22;

    public enum KnightSpell { WATER_BOLTS, HURLING_GALE, STONE_SPEAR, CRYSTAL_NEEDLES }

    private double might = GEAR_PIVOT;
    private int castCooldown = 30;

    /** The score this knight was fitted to, 0 to 1: its spells and their power. */
    public double might() {
        return might;
    }

    /** The spells a knight of this might casts at range (Hurling Gale aside, which it keeps for a quarry too close). */
    public static java.util.List<KnightSpell> repertoire(double might) {
        java.util.List<KnightSpell> l = new java.util.ArrayList<>(java.util.List.of(KnightSpell.WATER_BOLTS));
        if (might >= STONE_MIGHT) l.add(KnightSpell.STONE_SPEAR);
        if (might >= CRYSTAL_MIGHT) l.add(KnightSpell.CRYSTAL_NEEDLES);
        return l;
    }

    public static int volley(double might) {
        return 2 + (int) Math.round(2 * Mth.clamp(might, 0, 1));
    }

    public static int castEvery(double might) {
        return (int) Math.round(Mth.lerp(Mth.clamp(might, 0, 1), 70, 40));
    }

    public static double spellPower(double might) {
        return 10 * Mth.clamp(might, 0, 1);
    }

    /** The program of one of a knight's spells, cast from the hand toward {@code look}. */
    public static SpellProgram program(KnightSpell spell, double might, Vec3 origin, Vec3 look) {
        double power = spellPower(might);
        int n = volley(might);
        return switch (spell) {
            case WATER_BOLTS -> new SpellProgram(Sigil.WATER, null, Form.BOLTS, false, origin, look, look,
                    0.5, power, n * 4, false, false, false, 0, n, 0, false, 0);
            case HURLING_GALE -> new SpellProgram(Sigil.WIND, null, Form.BOLTS, false, origin, look, look,
                    0.5, power, 4, true, false, false, 0, 1, 0, false, 0);
            case STONE_SPEAR -> new SpellProgram(Sigil.EARTH, null, Form.BOLTS, false, origin, look, look,
                    0.5, power, 4, true, false, false, 0, 1, 0, false, 0);
            case CRYSTAL_NEEDLES -> new SpellProgram(Sigil.CRYSTAL, null, Form.BOLTS, false, origin, look, look,
                    0.5, power, n * 4, false, false, false, 0, n, 0, false, 0);
        };
    }

    /** Casts the spell from this knight's hand at its target; the spell follows the hand and aims at the target. */
    public void cast(ServerLevel sl, KnightSpell spell) {
        LivingEntity t = getTarget();
        Vec3 look = t != null ? t.getBoundingBox().getCenter().subtract(getEyePosition()).normalize() : getLookAngle();
        Vec3 origin = getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
        GlyphService.startSpell(sl, null, program(spell, might, origin, look), getUUID(), true);
        lastSpell = spell;
        casts++;
    }

    private KnightSpell lastSpell;
    private int casts;

    /** The spell this knight cast last, and how many it has cast (for tests). */
    public KnightSpell lastSpell() {
        return lastSpell;
    }

    public int casts() {
        return casts;
    }

    /** Whether this knight would fight in melee (it never does since 1.8.2: for tests). */
    public boolean fightsInMelee() {
        return goalSelector.getAvailableGoals().stream()
                .anyMatch(w -> w.getGoal() instanceof net.minecraft.world.entity.ai.goal.MeleeAttackGoal);
    }

    /**
     * The fight at range: the knight keeps between NEAR and FAR of its target, draws a glyph in the air for WIND_UP
     * ticks (its hand up, ink tracing the ring) and casts it. A quarry worn down and bound is closed in on instead, for
     * the Talons.
     */
    static class SpellGoal extends Goal {
        static final int WIND_UP = 14;
        static final double NEAR = 4.5, FAR = 11, RANGE = 22;

        private final KnightMoralisEntity knight;
        private int windUp;
        private KnightSpell drawing;
        private int repath;

        SpellGoal(KnightMoralisEntity knight) {
            this.knight = knight;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = knight.getTarget();
            return t != null && t.isAlive() && knight.leaving == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            repath = 0;
            knight.setAggressive(true);
        }

        @Override
        public void stop() {
            windUp = 0;
            drawing = null;
            knight.setAggressive(false);
            knight.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity t = knight.getTarget();
            if (t == null || !(knight.level() instanceof ServerLevel sl)) return;
            knight.getLookControl().setLookAt(t, 30, 30);
            double gap = knight.distanceTo(t);
            boolean see = knight.getSensing().hasLineOfSight(t);
            boolean take = t instanceof Player p && knight.mayTakeAlive(p);

            if (--repath <= 0) {
                repath = 10;
                if (take || !see || gap > FAR) {
                    knight.getNavigation().moveTo(t, take ? 1.15 : 1.0);
                } else if (gap < NEAR - 1.5) {
                    Vec3 away = DefaultRandomPos.getPosAway(knight, 8, 4, t.position());
                    if (away != null) knight.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
                } else {
                    knight.getNavigation().stop();
                }
            }

            if (windUp > 0) {
                Vec3 look = t.getBoundingBox().getCenter().subtract(knight.getEyePosition()).normalize();
                Vec3 side = look.cross(new Vec3(0, 1, 0));
                side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
                Vec3 up = side.cross(look).normalize();
                Vec3 hand = knight.getEyePosition().add(look.scale(0.8)).subtract(0, 0.2, 0);
                double a = Math.PI * 2 * (WIND_UP - windUp) / WIND_UP;
                for (int k = 0; k < 2; k++) {
                    double b = a + k * Math.PI / WIND_UP;
                    Vec3 ink = hand.add(side.scale(Math.cos(b) * 0.4)).add(up.scale(Math.sin(b) * 0.4));
                    sl.sendParticles(ParticleTypes.SQUID_INK, ink.x, ink.y, ink.z, 1, 0, 0, 0, 0);
                }
                if (--windUp > 0) return;
                if (see && !take && gap < RANGE) knight.cast(sl, drawing);
                drawing = null;
                knight.castCooldown = castEvery(knight.might) + knight.random.nextInt(15);
                return;
            }
            if (knight.castCooldown > 0 || take || !see || gap > RANGE) return;
            java.util.List<KnightSpell> spells = repertoire(knight.might);
            drawing = gap < NEAR ? KnightSpell.HURLING_GALE : spells.get(knight.random.nextInt(spells.size()));
            windUp = WIND_UP;
            sl.broadcastEntityEvent(knight, CAST_EVENT);
            knight.playSound(ModSounds.CLOTH_RUSTLE.get(), 0.8f, 1.2f);
            knight.playSound(SoundEvents.BOOK_PAGE_TURN, 1f, 0.8f);
        }
    }

    private int talonsCooldown;

    /** The black of the pennant when it carries Sinsinger's Talons. */
    public static final int TALONS_BLACK = 0x1D1D21;

    /** Whether this knight may take the player alive: its own quarry, held by the binding light, and worn down. */
    public boolean mayTakeAlive(Player p) {
        if (leaving > 0 || quarry == null || !isHunting(p) || Taboo.huntOf(p) != huntId || p.isCreative() || p.isSpectator() || !p.isAlive()) return false;
        MobEffectInstance held = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        return held != null && held.getAmplifier() >= 4 && p.getHealth() <= p.getMaxHealth() * 0.5f;
    }

    private void blackPennant(boolean black) {
        ItemStack pennant = getOffhandItem();
        if (!pennant.is(ModItems.CAPTURE_PENNANT.get())) return;
        if (black) pennant.set(DataComponents.DYED_COLOR, new DyedItemColor(TALONS_BLACK, false));
        else pennant.remove(DataComponents.DYED_COLOR);
    }

    /**
     * Sinsinger's Talons: the seal on the black pennant takes hold of the head and erases. The witch is not killed but
     * put through the rite of forgetting ({@link Forgetting#rite}): the hunt and the whole debt are over, every
     * forbidden glyph they carry is rubbed out, and a fog lies over their memory of forbidden magic for a while.
     */
    public static void takeAlive(ServerLevel sl, KnightMoralisEntity knight, ServerPlayer p) {
        Net.toNear(sl, knight.position(), 96, new Payloads.PennantFx(knight.getId(), p.getId(),
                (float) p.getX(), (float) p.getEyeY(), (float) p.getZ(), 40));
        double eye = p.getEyeY();
        sl.sendParticles(ParticleTypes.SQUID_INK, p.getX(), eye, p.getZ(), 30, 0.3, 0.3, 0.3, 0.05);
        // the knights take her up into the air and the knight holds the seal of memory erasure before her face
        RiteSession.begin(p, knight);
    }

    static class TalonsGoal extends Goal {
        static final int WIND_UP = 20, COOLDOWN = 100;
        static final double REACH = 4.5, LUNGE = 5.5;

        private final KnightMoralisEntity knight;
        private ServerPlayer quarry;
        private int windUp;

        TalonsGoal(KnightMoralisEntity knight) {
            this.knight = knight;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return knight.talonsCooldown <= 0 && knight.getTarget() instanceof ServerPlayer p && knight.mayTakeAlive(p)
                    && knight.distanceTo(p) < REACH && knight.getSensing().hasLineOfSight(p);
        }

        @Override
        public void start() {
            quarry = (ServerPlayer) knight.getTarget();
            windUp = WIND_UP;
            knight.blackPennant(true);
            knight.getNavigation().stop();
            knight.level().broadcastEntityEvent(knight, BIND_EVENT);
            knight.playSound(ModSounds.KNIGHT_BIND.get(), 1f, 0.5f);
            knight.playSound(SoundEvents.SCULK_CLICKING, 1f, 0.6f);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (quarry == null || !(knight.level() instanceof ServerLevel sl)) return;
            knight.getLookControl().setLookAt(quarry, 30, 30);
            if (windUp % 4 == 0) {
                Vec3 hand = knight.position().add(knight.getLookAngle().scale(0.4)).add(0, knight.getBbHeight() + 0.3, 0);
                sl.sendParticles(ParticleTypes.SQUID_INK, hand.x, hand.y, hand.z, 3, 0.1, 0.25, 0.1, 0.01);
            }
            if (--windUp > 0) return;
            if (knight.isAlive() && knight.mayTakeAlive(quarry) && knight.distanceTo(quarry) <= LUNGE && knight.getSensing().hasLineOfSight(quarry)) {
                takeAlive(sl, knight, quarry);
            } else {
                knight.talonsCooldown = COOLDOWN;
            }
        }

        @Override
        public boolean canContinueToUse() {
            return windUp > 0 && quarry != null && quarry.isAlive() && knight.isAlive() && knight.leaving == 0;
        }

        @Override
        public void stop() {
            knight.blackPennant(false);
            quarry = null;
            windUp = 0;
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        super.playStepSound(pos, state);
        if (random.nextInt(2) == 0) playSound(ModSounds.CLOTH_RUSTLE.get(), 0.35f, 0.85f + random.nextFloat() * 0.3f);
    }
}
