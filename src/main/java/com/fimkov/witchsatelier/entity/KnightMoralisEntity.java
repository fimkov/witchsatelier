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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

import java.util.EnumSet;
import java.util.UUID;

public class KnightMoralisEntity extends PathfinderMob {
    /** Ticks before a knight's first binding, and the wait between bindings (plus up to BIND_SPREAD more). */
    static final int BIND_FIRST = 20, BIND_EVERY = 80, BIND_SPREAD = 40;

    private int bindCooldown = BIND_FIRST;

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
     * knights again replaces it instead of stacking. The iron sword in the knight's hand adds its own +5 on top of
     * ATTACK_DAMAGE, as it always did.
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
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true));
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
                p -> leaving == 0 && p instanceof Player pl && (Taboo.of(pl) >= Taboo.HUNTED || BrimhatEntity.wearsMask(pl))));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, SpawnGroupData data) {
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        setDropChance(EquipmentSlot.MAINHAND, 0.02f);

        setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        setDropChance(EquipmentSlot.OFFHAND, 0f);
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
        sl.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(ParticleTypes.CLOUD, 1f), getX(), getY(), getZ(), 8, 0.3, 0.05, 0.3, 0.02);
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
        if (tickCount % 4 == 0) sl.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(ParticleTypes.CLOUD, 0.6f), getX(), getY(), getZ(), 1, 0.15, 0.02, 0.15, 0.01);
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

    /** Puts back every block this knight broke, where nothing has taken its place since. */
    private void restoreBroken(ServerLevel sl) {
        for (int i = broken.size() - 1; i >= 0; i--) {
            Broken b = broken.get(i);
            if (!sl.isLoaded(b.pos()) || !sl.getBlockState(b.pos()).canBeReplaced()) continue;
            if (!sl.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(b.pos()), e -> e instanceof LivingEntity && e != this).isEmpty()) continue;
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

    static void arrive(ServerLevel sl, Vec3 at) {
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

    @Override
    public void handleEntityEvent(byte id) {
        if (id == BIND_EVENT) bindPose = 24;
        else super.handleEntityEvent(id);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && bindPose > 0) bindPose--;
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
        // as in the manga: the knight holds the small black seal of memory erasure up to the witch's face
        Net.toNear(sl, p.position(), 96, new Payloads.MemorySeal(knight.getId(), p.getId()));
        Forgetting.rite(p, knight);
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
