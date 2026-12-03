package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Fire bolts (the small fireballs a fire bolts glyph throws, marked by {@link Drawn#boltItem}) in the Drawn style:
 * a cel bolt drawn along its flight on 2s, a trail of flame tongues and smoke puffs, and a burst where it lands.
 * Other small fireballs (blazes, dispensers) and the Classic style keep the vanilla look.
 */
public final class DrawnBolts {
    private DrawnBolts() {}

    public static boolean drawnBolt(Entity e) {
        return e instanceof SmallFireball fb && e.level().isClientSide && DrawnFx.drawn() && Drawn.isBolt(fb.getItem());
    }

    /** Spawns the Drawn trail for a marked bolt; true if it did (the vanilla smoke is then left out). */
    public static boolean trail(AbstractHurtingProjectile p) {
        if (!drawnBolt(p)) return false;
        Vec3 v = p.getDeltaMovement();
        double h = p.getBbHeight() * 0.5;
        var level = p.level();
        level.addParticle(Drawn.only(ModParticles.CEL_FLAME, -1, 0.9f), p.getX() - v.x * 0.4, p.getY() + h - v.y * 0.4, p.getZ() - v.z * 0.4,
                v.x * 0.05, v.y * 0.05 + 0.01, v.z * 0.05);
        if (p.tickCount % 2 == 0)
            level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.SMOKE, 0.8f), p.getX() - v.x, p.getY() + h - v.y, p.getZ() - v.z, 0, 0.01, 0);
        return true;
    }

    /** Where a marked bolt leaves the world (it hit something), a burst, flame tongues and smoke. */
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (!drawnBolt(e.getEntity())) return;
        Entity b = e.getEntity();
        var level = b.level();
        double x = b.getX(), y = b.getY() + b.getBbHeight() * 0.5, z = b.getZ();
        level.addParticle(Drawn.only(ModParticles.CEL_BURST, -1, 1.3f), x, y, z, 0, 0, 0);
        var r = level.random;
        for (int i = 0; i < 5; i++)
            level.addParticle(Drawn.only(ModParticles.CEL_FLAME, -1, 1.1f), x, y, z, r.nextGaussian() * 0.06, 0.04 + r.nextFloat() * 0.05, r.nextGaussian() * 0.06);
        for (int i = 0; i < 3; i++)
            level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.SMOKE, 1.4f), x, y + 0.2, z, r.nextGaussian() * 0.03, 0.03, r.nextGaussian() * 0.03);
    }

    /** The vanilla renderer for small fireballs, except a Drawn client's marked bolts, drawn as a cel strip. */
    public static final class Renderer extends ThrownItemRenderer<SmallFireball> {
        public Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, 0.75f, true);
        }

        @Override
        public void render(SmallFireball e, float yaw, float partialTicks, PoseStack ps, MultiBufferSource buffers, int light) {
            SpriteSet sprites = DrawnFx.sprites(CelKind.BOLT);
            if (sprites == null || !drawnBolt(e)) {
                super.render(e, yaw, partialTicks, ps, buffers, light);
                return;
            }
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 1e-6) v = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo);
            if (v.lengthSqr() < 1e-6) v = new Vec3(1, 0, 0);
            v = v.normalize();
            // centred on the hitbox, the head a little ahead of the entity
            Vec3 at = new Vec3(Mth.lerp(partialTicks, e.xo, e.getX()), Mth.lerp(partialTicks, e.yo, e.getY()) + e.getBbHeight() * 0.5,
                    Mth.lerp(partialTicks, e.zo, e.getZ()));
            Vec3 cam = entityRenderDispatcher.camera.getPosition();
            Vector3f toCam = cam.subtract(at).toVector3f();
            int frame = (e.tickCount / CelKind.BOLT.hold) % CelKind.BOLT.frames;
            TextureAtlasSprite s = sprites.get(frame, CelKind.BOLT.frames - 1);
            float half = CelKind.BOLT.size;
            Vector3f dir = v.toVector3f();
            Vector3f side = new Vector3f(dir).cross(toCam);
            if (side.lengthSquared() < 1e-8) side.set(0, 1, 0).cross(dir);
            if (side.lengthSquared() < 1e-8) side.set(1, 0, 0);
            side.normalize(half);
            Vector3f len = new Vector3f(dir).mul(half * CelKind.BOLT.along);
            Vector3f off = new Vector3f(0, e.getBbHeight() * 0.5f, 0).sub(new Vector3f(dir).mul(half * 0.6f));
            ps.pushPose();
            Matrix4f m = ps.last().pose();
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_PARTICLES));
            vert(vc, ps, m, off, -1, -1, len, side, s.getU0(), s.getV1());
            vert(vc, ps, m, off, -1, 1, len, side, s.getU0(), s.getV0());
            vert(vc, ps, m, off, 1, 1, len, side, s.getU1(), s.getV0());
            vert(vc, ps, m, off, 1, -1, len, side, s.getU1(), s.getV1());
            ps.popPose();
        }

        private static void vert(VertexConsumer vc, PoseStack ps, Matrix4f m, Vector3f off, int a, int b, Vector3f len, Vector3f side, float u, float v) {
            vc.addVertex(m, off.x + len.x * a + side.x * b, off.y + len.y * a + side.y * b, off.z + len.z * a + side.z * b)
                    .setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
                    .setNormal(ps.last(), 0, 1, 0);
        }
    }
}
