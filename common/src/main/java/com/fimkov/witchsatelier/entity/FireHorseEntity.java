package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.spell.SpellHits;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * The horse of fire: it walks on lava, its rider does not burn, and a foe it runs into catches fire, though never a
 * block. Water puts it out in {@link #DROWNED_IN} ticks, rain in {@link #RAINED_OUT_IN}; dry again, it recovers.
 */
public class FireHorseEntity extends ElementHorse {
    public static final int DROWNED_IN = 40, RAINED_OUT_IN = 600;
    /** How much of its fire is out, 0 to {@link #RAINED_OUT_IN}; the client's flames sink with it. */
    private static final EntityDataAccessor<Integer> WET = SynchedEntityData.defineId(FireHorseEntity.class, EntityDataSerializers.INT);
    /** A rider keeps this much of the horse's own ease with fire after the ride, enough to get off hot ground. */
    private static final int UNBURNT = 100;
    /** Lava holds its hooves half a block up, and is higher than that: it stands this much over them. */
    private static final float OVER_LAVA = 0.4f;

    private float lift, liftBefore, damp;
    private double strode;
    private int foot;

    public FireHorseEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level, HorseKind.FIRE);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WET, 0);
    }

    @Override
    public void tick() {
        super.tick();
        liftBefore = lift;
        lift += ((isInLava() ? OVER_LAVA : 0) - lift) * 0.3f;
        if (isInLava()) {
            if (CollisionContext.of(this).isAbove(LiquidBlock.STABLE_SHAPE, blockPosition(), true)
                    && !level().getFluidState(blockPosition().above()).is(FluidTags.LAVA)) setOnGround(true);
            else setDeltaMovement(getDeltaMovement().scale(0.5).add(0, 0.05, 0));
        }
    }

    /** How far over its hooves' place it is drawn and sat on, out of the lava it walks on. */
    public float lift(float pt) {
        return Mth.lerp(pt, liftBefore, lift);
    }

    /** How high its flames stand, 1 dry and 0 put out. */
    public float flames() {
        return 1 - damp;
    }

    @Override
    public boolean canStandOnFluid(FluidState fluid) {
        return fluid.is(FluidTags.LAVA);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity rider, EntityDimensions size, float scale) {
        return super.getPassengerAttachmentPoint(rider, size, scale).add(0, lift, 0);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        for (Entity rider : getPassengers()) spare(rider);
        int wet = entityData.get(WET);
        int more = isInWater() ? RAINED_OUT_IN / DROWNED_IN : level.isRainingAt(blockPosition().above()) ? 1 : -3;
        int now = Mth.clamp(wet + more, 0, RAINED_OUT_IN);
        if (now != wet) entityData.set(WET, now);
        if (more > 0 && tickCount % (more > 1 ? 4 : 50) == 0) {
            sound(SoundEvents.FIRE_EXTINGUISH, more > 1 ? 0.5f : 0.15f, 1.2f);
            level.sendParticles(Drawn.cloud(1.2f), getX(), getY() + 1, getZ(), more > 1 ? 4 : 1, 0.4, 0.4, 0.4, 0.02);
        }
        if (now >= RAINED_OUT_IN) {
            dissolve();
            return;
        }
        if (pace > 0.18) {
            LivingEntity master = master();
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.35), this::isFoe))
                if (!foe.isOnFire()) SpellHits.ignite(foe, master, 4);
        }
    }

    private boolean isFoe(LivingEntity e) {
        if (e == this || !e.isAlive() || hasPassenger(e)) return false;
        return e instanceof Enemy || e instanceof Mob m && m.getTarget() != null && (m.getTarget() == this || hasPassenger(m.getTarget()));
    }

    private static void spare(Entity rider) {
        rider.clearFire();
        if (rider instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, UNBURNT, 0, true, false, false));
    }

    @Override
    protected void letDown(Entity rider) {
        spare(rider);
    }

    @Override
    public int markTicks() {
        return 70;
    }

    @Override
    protected void clientTick(boolean whole) {
        damp += (entityData.get(WET) / (float) RAINED_OUT_IN - damp) * 0.1f;
        var r = getRandom();
        if (!whole) {
            // it flares up out of the ring, and goes out as a fire does: a last lick, smoke, and sparks flying up
            boolean goes = dissolving();
            double a = r.nextDouble() * Math.PI * 2;
            level().addParticle(Drawn.flame(goes ? 0.7f : 1.3f), getX() + Math.cos(a) * 0.6, getY() + (goes ? r.nextDouble() * 1.4 : 0.05), getZ() + Math.sin(a) * 0.6, 0, 0.03, 0);
            if (goes && tickCount % 3 == 0) level().addParticle(Drawn.smoke(1.2f), getX() + r.nextGaussian() * 0.4, getY() + 0.8, getZ() + r.nextGaussian() * 0.4, 0, 0.03, 0);
            spark(0.8);
            return;
        }
        if (r.nextInt(pace > 0.1 ? 2 : 6) == 0) spark(1);
        if (pace > 0.2 && r.nextInt(3) == 0) {
            Vec3 tail = spot(-1.5, 1.1, r.nextGaussian() * 0.15);
            level().addParticle(Drawn.flame(0.6f * flames()), tail.x, tail.y, tail.z, 0, 0.02, 0);
        }
        if (!onGround() || isInLava() || isInWater()) return;
        strode += pace;
        // one print after another, the forelegs' and the hind legs' in turn
        while (strode > 0.55) {
            strode -= 0.55;
            foot = (foot + 1) % 4;
            marks.addLast(new Mark(hoof(new int[]{0, 3, 1, 2}[foot]), yBodyRot, tickCount));
        }
    }

    private void spark(double spread) {
        var r = getRandom();
        level().addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_FLAME, getX() + r.nextGaussian() * 0.35 * spread, getY() + 0.9 + r.nextDouble() * 0.8,
                getZ() + r.nextGaussian() * 0.35 * spread, 0, 0.02 + r.nextDouble() * 0.03, 0);
    }
}
