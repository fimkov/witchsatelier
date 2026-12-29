package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.world.phys.AABB;

/**
 * The soft light under a {@link StrokeParticle}'s glowing lines (glyph rings, sparkles, flames): a second particle in
 * the additive {@link WitchRenderTypes#HALO_PARTICLES} sheet that draws the same strokes' glow and goes when they do.
 */
final class HaloParticle extends Particle {
    private final StrokeParticle lines;

    HaloParticle(ClientLevel level, StrokeParticle lines, int lifetime) {
        super(level, lines.x(), lines.y(), lines.z());
        this.lines = lines;
        this.lifetime = lifetime + 2;
        this.hasPhysics = false;
        this.gravity = 0;
    }

    @Override
    public void tick() {
        if (!lines.isAlive() || ++age >= lifetime) remove();
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        lines.renderGlow(buffer, camera, partialTicks);
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        return lines.getRenderBoundingBox(partialTicks);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return WitchRenderTypes.HALO_PARTICLES;
    }
}
