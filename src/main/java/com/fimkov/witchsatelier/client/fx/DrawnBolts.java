package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.joml.Matrix4f;

/**
 * Fire bolts (the small fireballs a fire bolts glyph throws, marked by {@link Drawn#boltItem}) in the Drawn style:
 * a jagged ink bolt drawn along its flight (a spear of flame with two crackling side tongues, boiling on 2s), a trail
 * of flame tongues, sparks and streaks, and a burst of lines where it lands. Other small fireballs (blazes,
 * dispensers) and the Classic style keep the vanilla look.
 */
public final class DrawnBolts {
    private DrawnBolts() {}

    /** Fire orange: tints the bolt's trailing streaks. */
    private static final int TRAIL = 0xFFFF8A2A;

    public static boolean drawnBolt(Entity e) {
        return e instanceof SmallFireball fb && e.level().isClientSide && DrawnFx.drawn() && Drawn.isBolt(fb.getItem());
    }

    /** Spawns the Drawn trail for a marked bolt; true if it did (the vanilla smoke is then left out). */
    public static boolean trail(AbstractHurtingProjectile p) {
        if (!drawnBolt(p)) return false;
        Vec3 v = p.getDeltaMovement();
        double h = p.getBbHeight() * 0.5;
        var level = p.level();
        level.addParticle(Drawn.only(ModParticles.CEL_FLAME, -1, 0.8f), p.getX() - v.x * 0.4, p.getY() + h - v.y * 0.4, p.getZ() - v.z * 0.4,
                v.x * 0.05, v.y * 0.05 + 0.01, v.z * 0.05);
        level.addParticle(Drawn.only(ModParticles.CEL_STREAK, TRAIL, 0.9f), p.getX() - v.x * 0.8, p.getY() + h - v.y * 0.8, p.getZ() - v.z * 0.8,
                v.x * 0.08, v.y * 0.08, v.z * 0.08);
        if (p.tickCount % 3 == 0)
            level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.SMOKE, 0.7f), p.getX() - v.x, p.getY() + h - v.y, p.getZ() - v.z, 0, 0.01, 0);
        return true;
    }

    /** Where a marked bolt leaves the world (it hit something), a burst of lines, flame tongues and a curl of smoke. */
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (!drawnBolt(e.getEntity())) return;
        Entity b = e.getEntity();
        var level = b.level();
        double x = b.getX(), y = b.getY() + b.getBbHeight() * 0.5, z = b.getZ();
        level.addParticle(Drawn.only(ModParticles.CEL_BURST, -1, 1.3f), x, y, z, 0, 0, 0);
        var r = level.random;
        for (int i = 0; i < 4; i++)
            level.addParticle(Drawn.only(ModParticles.CEL_FLAME, -1, 1.1f), x, y, z, r.nextGaussian() * 0.06, 0.04 + r.nextFloat() * 0.05, r.nextGaussian() * 0.06);
        for (int i = 0; i < 2; i++)
            level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.SMOKE, 1.4f), x, y + 0.2, z, r.nextGaussian() * 0.03, 0.03, r.nextGaussian() * 0.03);
    }

    /** The vanilla renderer for small fireballs, except a Drawn client's marked bolts, drawn as ink strokes. */
    public static final class Renderer extends ThrownItemRenderer<SmallFireball> {
        public Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, 0.75f, true);
        }

        // spear, two side tongues: length, half width, side offset, jitter (fractions of the length)
        private static final float[][] STROKES = {{1.5f, 0.13f, 0f, 0.05f}, {0.9f, 0.07f, 0.12f, 0.12f}, {0.75f, 0.06f, -0.11f, 0.14f}};

        @Override
        public void render(SmallFireball e, float yaw, float partialTicks, PoseStack ps, MultiBufferSource buffers, int light) {
            TextureAtlasSprite ink = DrawnFx.inkSprite();
            if (ink == null || !drawnBolt(e)) {
                super.render(e, yaw, partialTicks, ps, buffers, light);
                return;
            }
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 1e-6) v = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo);
            if (v.lengthSqr() < 1e-6) v = new Vec3(1, 0, 0);
            v = v.normalize();
            float dx = (float) v.x, dy = (float) v.y, dz = (float) v.z;
            // across the flight: horizontal where it can be, for the side tongues and jitter
            float ax = -dz, ay = 0, az = dx;
            float al = (float) Math.sqrt(ax * ax + az * az);
            if (al < 1e-3f) { ax = 1; az = 0; al = 1; }
            ax /= al; az /= al;
            float bx = dy * az - dz * ay, by = dz * ax - dx * az, bz = dx * ay - dy * ax;
            Vec3 cam = entityRenderDispatcher.camera.getPosition();
            float cx = (float) (cam.x - Mth.lerp(partialTicks, e.xo, e.getX()));
            float cy = (float) (cam.y - Mth.lerp(partialTicks, e.yo, e.getY()));
            float cz = (float) (cam.z - Mth.lerp(partialTicks, e.zo, e.getZ()));
            float hy = e.getBbHeight() * 0.5f;
            int step = e.tickCount >> 1;
            int seed = e.getId();
            float u = (ink.getU0() + ink.getU1()) * 0.5f, w = (ink.getV0() + ink.getV1()) * 0.5f;
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_PARTICLES));
            Matrix4f m = ps.last().pose();
            float[] P = InkStroke.P, W = InkStroke.W;
            for (int s = 0; s < STROKES.length; s++) {
                float[] k = STROKES[s];
                float len = k[0] * (0.85f + 0.3f * (InkMath.noise(seed, 50 + s, step) * 0.5f + 0.5f));
                int seg = 5;
                for (int i = 0; i <= seg; i++) {
                    float t = (float) i / seg;
                    // from the tail behind the bolt to the head a little ahead of it
                    float along = -len * (1 - t) + 0.25f;
                    float j = i == seg ? 0 : k[3] * len;
                    float j1 = InkMath.noise(seed, s * 8 + i, step) * j, j2 = InkMath.noise(seed, s * 8 + i + 40, step) * j;
                    float side = k[2] * (1 - t);
                    P[i * 3] = dx * along + ax * (side + j1) + bx * j2;
                    P[i * 3 + 1] = hy + dy * along + ay * (side + j1) + by * j2;
                    P[i * 3 + 2] = dz * along + az * (side + j1) + bz * j2;
                    W[i] = k[1] * InkMath.taper(InkMath.HEAD, t);
                }
                int inkC = s == 0 ? StrokeParticle.FIRE_INK : StrokeParticle.FIRE_INNER_INK;
                int coreC = s == 0 ? StrokeParticle.FIRE_INNER_CORE : StrokeParticle.FIRE_CORE;
                InkStroke.emit(vc, m, seg + 1, cx, cy, cz, k[1] * 0.3f, inkC, coreC, u, w, 0xF000F0);
            }
        }
    }
}
