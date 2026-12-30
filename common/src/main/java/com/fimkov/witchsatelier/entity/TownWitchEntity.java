package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

import java.util.EnumSet;

/**
 * One of the people of Kalhn, the witches' town: Nolnoa of the Starry Sword, his grandson Tartah, or someone in the
 * street. They stroll about their place, stop to talk with one another and greet a player who comes up to them.
 */
public class TownWitchEntity extends PathfinderMob {
    public static final int NOLNOA = 0, TARTAH = 1, LOOKS = 10;
    /** What they are doing with their hands: nothing, a wave, a thing of their own (his glasses, their hat), talk. */
    public static final int IDLE = 0, WAVE = 1, OWN = 2, TALK = 3;
    /** As the models have them, by look. */
    private static final float[] SCALE = {0.98f, 0.78f, 1, 0.92f, 1.04f, 1, 1.07f, 0.74f, 0.8f, 0.98f};
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(TownWitchEntity.class, EntityDataSerializers.INT);

    /** Whom they are talking with: two at a time, so that no crowd gathers. */
    private TownWitchEntity partner;
    private int actLeft, greetAgain, talkAgain;

    public TownWitchEntity(EntityType<? extends TownWitchEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        talkAgain = 40 + random.nextInt(200);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, 2);
        b.define(ACT, IDLE);
    }

    public int look() { return Mth.clamp(entityData.get(LOOK), 0, LOOKS - 1); }

    public void setLook(int look) {
        entityData.set(LOOK, Mth.clamp(look, 0, LOOKS - 1));
        getAttribute(Attributes.SCALE).setBaseValue(SCALE[look()]);
    }

    public boolean child() { return SCALE[look()] < 0.85f; }

    public int act() { return entityData.get(ACT); }

    public void act(int act, int ticks) {
        entityData.set(ACT, act);
        actLeft = ticks;
    }

    @Override
    protected Component getTypeName() {
        return switch (look()) {
            case NOLNOA -> Component.translatable("entity.witchsatelier.town_witch.nolnoa");
            case TARTAH -> Component.translatable("entity.witchsatelier.town_witch.tartah");
            default -> super.getTypeName();
        };
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new TalkGoal());
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75, 0.01f));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type, SpawnGroupData data) {
        SpawnGroupData d = super.finalizeSpawn(level, difficulty, type, data);
        setLook(2 + level.getRandom().nextInt(LOOKS - 2));
        restrictTo(blockPosition(), 16);
        return d;
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (actLeft > 0 && --actLeft == 0) act(IDLE, 0);
        if (greetAgain > 0) greetAgain--;
        if (talkAgain > 0) talkAgain--;
        if (act() != IDLE) return;
        if (greetAgain == 0 && tickCount % 10 == 0) {
            Player p = level().getNearestPlayer(this, 5);
            if (p != null && !p.isSpectator() && hasLineOfSight(p)) {
                getLookControl().setLookAt(p, 30, 30);
                act(WAVE, 34);
                greetAgain = 1200 + random.nextInt(1200);
            }
        } else if (random.nextInt(500) == 0 && getNavigation().isDone()) act(OWN, 46);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Look", look());
        if (hasRestriction()) {
            tag.putLong("Home", getRestrictCenter().asLong());
            tag.putFloat("Roam", getRestrictRadius());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Look")) setLook(tag.getInt("Look"));
        if (tag.contains("Home")) restrictTo(BlockPos.of(tag.getLong("Home")), (int) tag.getFloat("Roam"));
    }

    /** Stops by another of them and talks a while, each in turn. */
    private final class TalkGoal extends Goal {
        private TownWitchEntity other;
        private int left;

        TalkGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if (partner != null) {
                other = partner;
                return other.isAlive() && other.partner == TownWitchEntity.this;
            }
            if (talkAgain > 0 || tickCount % 20 != getId() % 20) return false;
            other = null;
            for (TownWitchEntity e : level().getEntitiesOfClass(TownWitchEntity.class, getBoundingBox().inflate(6, 2, 6)))
                if (e != TownWitchEntity.this && (e.partner == null || e.partner == TownWitchEntity.this) && hasLineOfSight(e) && (other == null || distanceToSqr(e) < distanceToSqr(other))) other = e;
            return other != null;
        }

        @Override
        public void start() {
            left = 200 + random.nextInt(200);
            // the other one stops and answers
            partner = other;
            other.partner = TownWitchEntity.this;
        }

        @Override
        public boolean canContinueToUse() { return left > 0 && other.isAlive() && partner == other && other.partner == TownWitchEntity.this && distanceToSqr(other) < 64; }

        @Override
        public void tick() {
            left--;
            getLookControl().setLookAt(other, 30, 30);
            if (distanceToSqr(other) > 4) {
                if (left % 10 == 0) getNavigation().moveTo(other, 0.7);
            } else {
                getNavigation().stop();
                if (act() == IDLE && other.act() != TALK && random.nextInt(25) == 0) act(TALK, 40 + random.nextInt(50));
            }
        }

        @Override
        public void stop() {
            if (other.partner == TownWitchEntity.this) other.partner = null;
            other = partner = null;
            talkAgain = 600 + random.nextInt(1200);
        }
    }
}
