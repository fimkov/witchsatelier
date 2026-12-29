package com.fimkov.witchsatelier.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.util.Mth;

/**
 * A wash of haze: a large soft translucent cloud in the colour it is given (a Sandstorm's dust), like a watercolour wash
 * under the pen strokes. Shown the same in every effect style; it swells slowly, drifts and fades in and out.
 */
public class HazeParticle extends TextureSheetParticle {
    /** The washes themselves, for what else is made of them. */
    static SpriteSet sprites;

    private final float baseAlpha, baseSize, spin;

    HazeParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, ColorParticleOption o, SpriteSet sprites) {
        super(level, x, y, z, vx, vy, vz);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        rCol = o.getRed();
        gCol = o.getGreen();
        bCol = o.getBlue();
        baseAlpha = o.getAlpha() <= 0 ? 0.35f : o.getAlpha();
        alpha = 0;
        hasPhysics = false;
        gravity = 0;
        friction = 0.96f;
        lifetime = 40 + random.nextInt(30);
        baseSize = 1.4f + random.nextFloat() * 1.4f;
        quadSize = baseSize;
        roll = random.nextFloat() * Mth.TWO_PI;
        oRoll = roll;
        spin = (random.nextFloat() - 0.5f) * 0.03f;
        pickSprite(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float t = (float) age / lifetime;
        oRoll = roll;
        roll += spin;
        quadSize = baseSize * (0.8f + t * 0.6f);
        alpha = baseAlpha * Math.min(1, t / 0.2f) * Math.min(1, (1 - t) / 0.35f);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return WitchRenderTypes.HAZE_PARTICLES;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<ColorParticleOption> {
        public Provider {
            HazeParticle.sprites = sprites;
        }

        @Override
        public Particle createParticle(ColorParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new HazeParticle(level, x, y, z, vx, vy, vz, o, sprites);
        }
    }
}
