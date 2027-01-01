package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The horse of wind: the quickest and the frailest. It leaps far and its fall is held near {@link #SINK}, but it cannot rise in the air. */
public class WindHorseEntity extends ElementHorse {
    /** Blocks a tick: past this its fall is held, and it settles a little above it. */
    public static final double SINK = 0.25;

    public WindHorseEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level, HorseKind.WIND);
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(input);
        Vec3 v = getDeltaMovement();
        // eased toward its sinking speed, not caught at it
        if (isControlledByLocalInstance() && !onGround() && v.y < -SINK) setDeltaMovement(v.x, (v.y - SINK) / 2, v.z);
    }

    /** In a leap it still has the ground's run in it. */
    @Override
    protected float getFlyingSpeed() {
        return getControllingPassenger() instanceof Player ? getSpeed() * 0.15f : super.getFlyingSpeed();
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void letDown(Entity rider) {
        rider.resetFallDistance();
        if (rider instanceof LivingEntity le && !onGround()) le.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, true, false, false));
    }

    @Override
    protected void serverTick(ServerLevel level) {
    }

    @Override
    protected void clientTick(boolean whole) {
        var r = getRandom();
        Vec3 ahead = spot(1, 0, 0).subtract(position());
        if (!whole) {
            // it winds itself up out of a whirl, and comes undone into gusts that fly off the way it was going
            double a = tickCount * 0.9, d = 0.9;
            if (dissolving()) level().addParticle(Drawn.streak(1.1f), getX() + r.nextGaussian() * 0.4, getY() + 0.4 + r.nextDouble() * 1.3, getZ() + r.nextGaussian() * 0.4,
                    ahead.x * 0.25 + r.nextGaussian() * 0.05, 0.06, ahead.z * 0.25 + r.nextGaussian() * 0.05);
            else level().addParticle(Drawn.streak(0.9f), getX() + Math.cos(a) * d, getY() + 0.1 + came(0) * 1.4, getZ() + Math.sin(a) * d, -Math.sin(a) * 0.2, 0.05, Math.cos(a) * 0.2);
            return;
        }
        if (pace > 0.15 && r.nextDouble() < pace) {
            Vec3 at = spot(-1.2 - r.nextDouble() * 0.6, 0.3 + r.nextDouble() * 1.2, r.nextGaussian() * 0.35);
            level().addParticle(Drawn.streak(0.9f), at.x, at.y, at.z, ahead.x * pace * 0.35, 0, ahead.z * pace * 0.35);
        }
        if (!onGround() && getY() < yo && tickCount % 3 == 0) {
            // air gathers under it as it comes down
            Vec3 h = hoof(r.nextInt(4));
            level().addParticle(Drawn.sickle(0.6f), h.x, h.y, h.z, 0, 0.02, 0);
        }
    }
}
