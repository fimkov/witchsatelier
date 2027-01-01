package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.spell.SpellHits;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The horse of earth: slow, twice as hard to fell, moved by nothing, and where it lands the ground throws back whoever stands near. */
public class EarthHorseEntity extends ElementHorse {
    /** How far its landing reaches, in blocks, and the least fall that makes one. */
    public static final double SHOVE = 3.5;
    private static final float HEAVY = 1.1f;

    public EarthHorseEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level, HorseKind.EARTH);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (distance > HEAVY && level() instanceof ServerLevel sl && !dissolving()) land(sl, distance);
        return super.causeFallDamage(distance, multiplier, source);
    }

    private void land(ServerLevel level, float fell) {
        LivingEntity master = master();
        double force = Math.min(1.2, 0.6 + fell * 0.08);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SHOVE, 1, SHOVE), e -> e != this && e.isAlive() && !hasPassenger(e))) {
            if (SpellHits.spared(e, master)) continue;
            Vec3 off = new Vec3(e.getX() - getX(), 0, e.getZ() - getZ());
            double d = off.length();
            if (d > SHOVE + 0.5) continue;
            Vec3 push = SpellHits.shove(e, (d < 1e-3 ? new Vec3(1, 0, 0) : off.scale(1 / d)).scale(force * (1 - 0.5 * d / SHOVE)).add(0, 0.3, 0));
            if (push.lengthSqr() < 1e-4) continue;
            e.setDeltaMovement(e.getDeltaMovement().add(push));
            e.hurtMarked = true;
        }
        sound(SoundEvents.MACE_SMASH_GROUND, 0.5f, 0.7f);
        BlockState ground = ground();
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX() + Math.cos(a) * 1.3, getY() + 0.1, getZ() + Math.sin(a) * 1.3, 3, 0.25, 0.05, 0.25, 0.1);
        }
    }

    /** What it stands on, or soil in the air. */
    private BlockState ground() {
        BlockState on = getBlockStateOn();
        return on.isAir() || !on.getFluidState().isEmpty() ? Blocks.COARSE_DIRT.defaultBlockState() : on;
    }

    @Override
    protected void letDown(Entity rider) {
        rider.resetFallDistance();
    }

    @Override
    protected void serverTick(ServerLevel level) {
    }

    @Override
    protected void clientTick(boolean whole) {
        var r = getRandom();
        if (!whole) {
            // it heaves itself out of the ground, and drops to clods
            for (int i = 0; i < 5; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.4 + r.nextDouble() * 0.6;
                level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, (i == 0 ? Blocks.MOSS_BLOCK : i == 1 ? Blocks.STONE : Blocks.COARSE_DIRT).defaultBlockState()),
                        getX() + Math.cos(a) * d, getY() + (dissolving() ? r.nextDouble() * 1.4 : 0.1), getZ() + Math.sin(a) * d, Math.cos(a) * 0.06, 0.12, Math.sin(a) * 0.06);
            }
            return;
        }
        if (pace < 0.05 || !onGround()) return;
        var dust = new BlockParticleOption(ParticleTypes.BLOCK, ground());
        for (int i = 0; i < 4; i++) {
            if (r.nextDouble() > pace * 2.2) continue;
            Vec3 h = hoof(i);
            level().addParticle(dust, h.x, h.y + 0.05, h.z, r.nextGaussian() * 0.06, 0.08, r.nextGaussian() * 0.06);
        }
    }
}
