package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.AABB;

/** Where a particle is drawn. The game itself draws them all. */
public interface ParticleExtra {
    default AABB getRenderBoundingBox(float partialTicks) { return ((Particle) this).getBoundingBox().inflate(1); }
}
