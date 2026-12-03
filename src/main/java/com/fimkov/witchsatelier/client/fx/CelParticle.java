package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * One drawing of the Drawn effect style: a flat cel sprite with binary alpha, stepped through its flipbook on 2s or
 * 3s from its tick age (see {@link CelKind#frame}). It moves smoothly (the eye tracks it); its rotation steps with
 * the drawings. Fullbright, as the glow motes are, so night and caves do not muddy the flat colours.
 */
public class CelParticle extends TextureSheetParticle {
    private final CelKind kind;
    private final SpriteSet sprites;
    private final float rollStep;
    private float dirX, dirY, dirZ;
    private int shown = -1;

    public CelParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                       CelKind kind, SpriteSet sprites, int argb, float scale) {
        super(level, x, y, z);
        this.kind = kind;
        this.sprites = sprites;
        this.hasPhysics = false;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        float j = 0.85f + random.nextFloat() * 0.3f;
        this.quadSize = kind.size * scale * j;
        if (kind.tinted) {
            rCol = ((argb >> 16) & 255) / 255f;
            gCol = ((argb >> 8) & 255) / 255f;
            bCol = (argb & 255) / 255f;
        } else {
            rCol = gCol = bCol = 1;
        }
        alpha = 1;
        float spin = 0;
        switch (kind) {
            case FLAME -> { lifetime = hold(10 + random.nextInt(10)); friction = 0.94f; }
            case BURST, SPLASH -> { xd *= 0.15; yd *= 0.15; zd *= 0.15; friction = 0.8f; lifetime = kind.frames * kind.hold; }
            case PUFF -> { lifetime = hold(18 + random.nextInt(15)); friction = 0.92f; roll = (random.nextInt(4)) * Mth.HALF_PI; }
            case DROP -> { lifetime = hold(24 + random.nextInt(16)); gravity = 0.9f; friction = 0.98f; hasPhysics = true; }
            case SICKLE -> {
                lifetime = hold(12 + random.nextInt(6));
                friction = 0.9f;
                roll = random.nextFloat() * Mth.TWO_PI;
                spin = (random.nextBoolean() ? 1 : -1) * Mth.PI / 5;
            }
            case STREAK -> { lifetime = hold(10 + random.nextInt(6)); friction = 0.93f; }
            case STAR -> { lifetime = hold(14 + random.nextInt(16)); friction = 0.91f; }
            case BOLT -> { lifetime = 8; friction = 1f; }
        }
        oRoll = roll;
        rollStep = spin;
        if (kind.along > 0) {
            double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (l > 1e-4) {
                dirX = (float) (vx / l);
                dirY = (float) (vy / l);
                dirZ = (float) (vz / l);
            } else {
                float a = random.nextFloat() * Mth.TWO_PI;
                dirX = Mth.cos(a);
                dirZ = Mth.sin(a);
            }
        }
        pick();
    }

    private int hold(int ticks) {
        int min = (kind.intro + kind.outro + 1) * kind.hold;
        return Math.max(min, ticks / kind.hold * kind.hold);
    }

    private void pick() {
        int f = kind.frame(age, lifetime);
        if (f == shown) return;
        if (shown >= 0) roll += rollStep;
        shown = f;
        setSprite(sprites.get(f, kind.frames - 1));
    }

    @Override
    public void tick() {
        oRoll = roll;
        super.tick();
        if (removed) return;
        switch (kind) {
            case FLAME -> yd += 0.0025;
            case PUFF -> yd += 0.0025;
            case DROP -> {
                if (onGround) {
                    level.addParticle(Drawn.only(ModParticles.CEL_SPLASH, -1, 0.5f), x, y + 0.05, z, 0, 0, 0);
                    remove();
                    return;
                }
            }
            default -> {}
        }
        if (kind.along > 0) {
            double l = Math.sqrt(xd * xd + yd * yd + zd * zd);
            if (l > 0.02) {
                dirX = (float) (xd / l);
                dirY = (float) (yd / l);
                dirZ = (float) (zd / l);
            }
        }
        pick();
        oRoll = roll;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        if (kind.along <= 0) {
            super.render(buffer, camera, partialTicks);
            return;
        }
        var cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTicks, xo, x) - cam.x);
        float py = (float) (Mth.lerp(partialTicks, yo, y) - cam.y);
        float pz = (float) (Mth.lerp(partialTicks, zo, z) - cam.z);
        strip(buffer, px, py, pz, dirX, dirY, dirZ, quadSize, kind.along, getU0(), getU1(), getV0(), getV1(),
                rCol, gCol, bCol, alpha, getLightColor(partialTicks));
    }

    /**
     * A sprite laid along {@code dir} (its +u end ahead), {@code along} times longer than wide, turned about that line
     * to face the camera at the origin.
     */
    static void strip(VertexConsumer buffer, float px, float py, float pz, float dx, float dy, float dz, float half, int along,
                      float u0, float u1, float v0, float v1, float r, float g, float b, float a, int light) {
        Vector3f dir = new Vector3f(dx, dy, dz);
        Vector3f toCam = new Vector3f(-px, -py, -pz);
        Vector3f side = new Vector3f(dir).cross(toCam);
        if (side.lengthSquared() < 1e-8) side.set(0, 1, 0).cross(dir);
        if (side.lengthSquared() < 1e-8) side.set(1, 0, 0);
        side.normalize(half);
        dir.mul(half * along);
        buffer.addVertex(px - dir.x - side.x, py - dir.y - side.y, pz - dir.z - side.z).setUv(u0, v1).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(px - dir.x + side.x, py - dir.y + side.y, pz - dir.z + side.z).setUv(u0, v0).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(px + dir.x + side.x, py + dir.y + side.y, pz + dir.z + side.z).setUv(u1, v0).setColor(r, g, b, a).setLight(light);
        buffer.addVertex(px + dir.x - side.x, py + dir.y - side.y, pz + dir.z - side.z).setUv(u1, v1).setColor(r, g, b, a).setLight(light);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return WitchRenderTypes.CEL_PARTICLES;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }
}
