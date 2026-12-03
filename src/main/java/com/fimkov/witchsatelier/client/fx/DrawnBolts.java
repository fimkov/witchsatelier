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
 * an inked flame spear drawn along its flight (hatched, with two curling side tongues and a pale inner one, boiling
 * on 2s, a soft warm light under it), a trail of flame tongues, sparks and smoke curls, and a burst of pen lines
 * where it lands ({@link DrawnFx#boltImpact}). Other small fireballs (blazes,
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
        level.addParticle(Drawn.only(ModParticles.CEL_FLAME, -1, 0.75f), p.getX() - v.x * 0.5, p.getY() + h - v.y * 0.5, p.getZ() - v.z * 0.5,
                v.x * 0.04, v.y * 0.04 + 0.01, v.z * 0.04);
        if (p.tickCount % 2 == 0)
            level.addParticle(Drawn.only(ModParticles.CEL_STAR, TRAIL, 0.5f), p.getX() - v.x * 0.9 + level.random.nextGaussian() * 0.12,
                    p.getY() + h - v.y * 0.9 + level.random.nextGaussian() * 0.12, p.getZ() - v.z * 0.9 + level.random.nextGaussian() * 0.12, 0, 0.01, 0);
        if (p.tickCount % 4 == 0)
            level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.SMOKE, 0.7f), p.getX() - v.x * 1.2, p.getY() + h - v.y * 1.2, p.getZ() - v.z * 1.2, 0, 0.01, 0);
        return true;
    }

    /** Where a marked bolt leaves the world (it hit something): a burst of pen lines, flame tongues, smoke curls and sparks. */
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (!drawnBolt(e.getEntity())) return;
        Entity b = e.getEntity();
        DrawnFx.boltImpact(b.getX(), b.getY() + b.getBbHeight() * 0.5, b.getZ());
    }

    /** The vanilla renderer for small fireballs, except a Drawn client's marked bolts, drawn as ink strokes. */
    public static final class Renderer extends ThrownItemRenderer<SmallFireball> {
        public Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, 0.75f, true);
        }

        // an inked flame spear, two curling side tongues, a pale inner tongue: length, half width, side offset,
        // jitter (fractions of the length), curl at the tail (across, fraction of the length)
        private static final float[][] STROKES = {{1.6f, 0.16f, 0f, 0.04f, 0f}, {1.0f, 0.075f, 0.14f, 0.08f, 0.22f},
                {0.85f, 0.065f, -0.13f, 0.09f, -0.2f}, {0.8f, 0.07f, 0f, 0.03f, 0f}};
        private static final int BOLT_GLOW = 0x40FF8A2A;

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
            Matrix4f m = ps.last().pose();
            // the soft light first: asking an immediate buffer source for a second buffer ends the first
            VertexConsumer vc = buffers.getBuffer(WitchRenderTypes.GLOW);
            float[] P = InkStroke.P, W = InkStroke.W;
            // later strokes a hair nearer the camera, so overlapping ribbons do not fight over depth
            float cl = (float) Math.sqrt(cx * cx + (cy - hy) * (cy - hy) + cz * cz);
            float tx = cl > 1e-3f ? cx / cl : 0, ty = cl > 1e-3f ? (cy - hy) / cl : 0, tz = cl > 1e-3f ? cz / cl : 0;
            for (int pass = -1, s = 0; s < STROKES.length; s++) {
                if (pass < 0 && s > 0) {
                    pass = 0;
                    s = 0;
                    vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_PARTICLES));
                }
                float lift = s * 0.012f;
                float[] k = STROKES[s];
                float len = k[0] * (0.85f + 0.3f * (InkMath.noise(seed, 50 + s, step) * 0.5f + 0.5f));
                int seg = 5;
                for (int i = 0; i <= seg; i++) {
                    float t = (float) i / seg;
                    // from the tail behind the bolt to the head a little ahead of it
                    float along = -len * (1 - t) + 0.25f;
                    float j = i == seg ? 0 : k[3] * len;
                    float j1 = InkMath.noise(seed, s * 8 + i, step) * j, j2 = InkMath.noise(seed, s * 8 + i + 40, step) * j;
                    // the side tongues sweep off and curl at their tails
                    float side = k[2] * (1 - t) + k[4] * len * (1 - t) * (1 - t) * (1 - t);
                    P[i * 3] = dx * along + ax * (side + j1) + bx * j2 + tx * lift;
                    P[i * 3 + 1] = hy + dy * along + ay * (side + j1) + by * j2 + ty * lift;
                    P[i * 3 + 2] = dz * along + az * (side + j1) + bz * j2 + tz * lift;
                    W[i] = k[1] * InkMath.taper(InkMath.HEAD, t);
                }
                boolean inner = s == STROKES.length - 1;
                int inkC = inner ? StrokeParticle.FIRE_INNER_INK : StrokeParticle.FIRE_INK;
                int coreC = inner ? StrokeParticle.FIRE_INNER_FILL : StrokeParticle.FIRE_FILL;
                if (pass < 0) {
                    InkStroke.emitGlow(vc, m, seg + 1, cx, cy, cz, 0.18f, BOLT_GLOW, u, w, 0xF000F0);
                    continue;
                }
                InkStroke.emit(vc, m, seg + 1, cx, cy, cz, k[1] * (inner ? 0.25f : 0.2f), inkC, coreC, u, w, 0xF000F0);
                if (s == 0) InkStroke.hatch(vc, m, seg + 1, cx, cy, cz, 0.12f, 0.5f, 3, 0.012f, 0.5f, inkC, u, w, 0xF000F0);
            }
        }
    }
}
