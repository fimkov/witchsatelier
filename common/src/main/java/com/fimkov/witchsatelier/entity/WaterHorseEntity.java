package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.spell.ElementLook;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The horse of water, canon's own: it puts out the fires it walks through, swims with its rider, and fire hurts it most. */
public class WaterHorseEntity extends ElementHorse {
    public WaterHorseEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level, HorseKind.WATER);
    }

    @Override
    protected void serverTick(ServerLevel sl) {
        if (tickCount % 6 == 0) sl.sendParticles(Drawn.drop(), getX(), getY() + 0.7, getZ(), 1, 0.45, 0.2, 0.6, 0);
        clearFire();
        var feet = blockPosition();
        if (sl.getBlockState(feet).is(BlockTags.FIRE)) sl.removeBlock(feet, false);
        if (isInLava() || sl.getBlockState(feet).is(Blocks.MAGMA_BLOCK)) {
            sl.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 6, 0.4, 0.3, 0.4, 0.02);
            if (tickCount % 10 == 0) hurt(damageSources().onFire(), 2f);
        }
    }

    @Override
    protected void clientTick(boolean whole) {
        if (whole) {
            hoofSplashes();
            return;
        }
        // rising out of the ring and falling back into the ground: water thrown up all round its foot
        var r = getRandom();
        for (int i = 0; i < 4; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 0.3 + r.nextDouble() * 0.7;
            level().addParticle(ParticleTypes.SPLASH, getX() + Math.cos(a) * d, getY() + 0.1 + r.nextDouble() * 0.5, getZ() + Math.sin(a) * d,
                    Math.cos(a) * 0.1, 0.2, Math.sin(a) * 0.1);
        }
        if (tickCount % 3 == 0) level().addParticle(Drawn.splash(), getX() + r.nextGaussian() * 0.5, getY() + 0.1, getZ() + r.nextGaussian() * 0.5, 0, 0, 0);
    }

    /** Splashes thrown up round the hooves that touch ground or water, more of them the faster it runs, and at a gallop drops flung off the tail. */
    private void hoofSplashes() {
        boolean wet = isInWater() || level().getFluidState(blockPosition()).is(FluidTags.WATER);
        if (pace < 0.03 || !(onGround() || wet)) return;
        Vec3 ahead = spot(1, 0, 0).subtract(position());
        var r = getRandom();
        double chance = Math.min(0.9, pace * (wet ? 3.2 : 2.0));
        for (int i = 0; i < 4; i++) {
            if (r.nextDouble() > chance) continue;
            Vec3 h = hoof(i);
            // in water the mod's inked splash; on dry ground plain water drops (the inked one reads as a pen mark there)
            level().addParticle(wet ? Drawn.splash() : ParticleTypes.SPLASH, h.x, h.y + 0.05, h.z,
                    (r.nextDouble() - 0.5) * 0.06 - ahead.x * pace * 0.2, 0.06 + pace * 0.12, (r.nextDouble() - 0.5) * 0.06 - ahead.z * pace * 0.2);
        }
        if (pace > 0.18 && r.nextInt(3) == 0) {
            Vec3 tail = spot(-1.25, 0.9 + r.nextDouble() * 0.3, 0);
            level().addParticle(ElementLook.droplet(), tail.x + (r.nextDouble() - 0.5) * 0.3, tail.y, tail.z + (r.nextDouble() - 0.5) * 0.3,
                    -ahead.x * pace * 0.4, 0.04, -ahead.z * pace * 0.4);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.FALL)) return false;
        return super.hurt(source, source.is(DamageTypeTags.IS_FIRE) ? amount * 2 : amount);
    }
}
