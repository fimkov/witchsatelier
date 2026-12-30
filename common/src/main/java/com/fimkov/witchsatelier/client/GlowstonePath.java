package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Glowstone Path the Stranger shows the visitor (and anyone watching), as in the first episode: the stones under the visitor's feet light
 * up warm gold, each step throwing up streaks of sparks. Only drawn, on the visitor's own client; no block changes.
 * It belongs to the scene: when the scene is over the light dies down and is gone, as it was gone before Coco got home.
 */
public final class GlowstonePath {
    private static final ResourceLocation STONES = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/fx/glowstone_path.png");
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(STONES);
    /** The same stones again as added light, and a soft pool of light round each step: the glow is brighter than day. */
    private static final RenderType BURN = com.fimkov.witchsatelier.client.fx.WitchRenderTypes.lightTex(STONES);
    private static final RenderType BLOOM = com.fimkov.witchsatelier.client.fx.WitchRenderTypes.lightTex(
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/fx/glow_soft.png"));
    /** How far round a step the stones catch the light, and how long the light takes to die down once let go. */
    private static final double REACH = 1.7;
    private static final float FADE = 50;

    /** One lit step: where the foot came down, the stone tops round it, and when. */
    private record Step(Vec3 foot, List<AABB> tops, float at) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static Entity walker;
    private static Vec3 lastFoot;
    private static float fadeAt = -1;
    private static boolean on;
    private static final RandomSource RANDOM = RandomSource.create();

    private GlowstonePath() {}

    private static float now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + partial;
    }

    /** The stones light up under this one's feet from now on, with a first burst where they stand. */
    public static void begin(Entity who) {
        STEPS.clear();
        walker = who;
        on = true;
        fadeAt = -1;
        lastFoot = null;
        step(who.position(), true);
        // the first light comes with the biggest spray
        if (!STEPS.isEmpty()) burst(STEPS.get(0).foot, 40);
    }

    /** Whom the stones are lit for now, or null. */
    public static Entity walker() {
        return on ? walker : null;
    }

    /** The scene is over: no new steps light, and what is lit dies down. */
    public static void release() {
        if (!on) return;
        on = false;
        fadeAt = now(0);
    }

    // ---- lantern pools: a Lantern glyph lights the stones round it as the Stranger's path does ----

    /** A lantern's pool of lit stones: where its light falls, the stone tops in reach, and when it was last kept. */
    private static final class Pool {
        /** Where it was asked for (world). */
        Vec3 asked;
        /** On a ship's deck: one of the ship's blocks. The centre and the tops are then where the ship's blocks are kept. */
        BlockPos ship;
        Vec3 center;
        double reach;
        List<AABB> tops = List.of();
        float born, kept, found = -1000;
    }

    private static final java.util.Map<Long, Pool> POOLS = new java.util.HashMap<>();
    /** How long a pool takes to come up, and to die down once its lantern is gone. */
    private static final float POOL_RISE = 14, POOL_FADE = 20;

    /**
     * Keeps the pool of the lantern {@code id} lit this tick: the stones round where its light falls, on the ground under
     * the glyph (straight down from a plate on a wall or a ceiling), out to {@code reach}.
     */
    public static void keepPool(long id, Vec3 origin, Vec3 normal, double reach) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = now(0);
        Pool p = POOLS.computeIfAbsent(id, k -> { Pool n = new Pool(); n.born = t; return n; });
        p.kept = t;
        if (t - p.found < 40 && p.asked != null && p.asked.distanceToSqr(origin) < 0.01) return;
        p.found = t;
        p.asked = origin;
        p.ship = null;
        p.reach = reach;
        // the ground the light falls on: under a floor glyph its own block, under any other straight down
        Vec3 from = origin.add(normal.scale(0.3));
        var hit = mc.level.clip(new ClipContext(from, from.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) {
            p.center = origin;
            p.tops = List.of();
            return;
        }
        BlockPos under = hit.getBlockPos();
        // a ship's deck is lit where its blocks are kept, and drawn where the ship is (see inWorld)
        var onto = com.fimkov.witchsatelier.compat.Ships.toPlot(mc.level, under, 1, false);
        Vec3 at = hit.getLocation();
        if (onto != null) {
            p.ship = under.immutable();
            // (whether the ray's end comes back in the world or among the ship's blocks)
            if (at.distanceToSqr(Vec3.atCenterOf(under)) > 9) at = onto.apply(at);
        } else {
            at = new Vec3(origin.x, at.y, origin.z);
        }
        double y = at.y;
        p.center = at;
        int r = (int) Math.ceil(reach);
        List<AABB> tops = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(under.offset(-r, -1, -r), under.offset(r, 1, r))) {
            if (Math.hypot(q.getX() + 0.5 - at.x, q.getZ() + 0.5 - at.z) > reach + 0.8) continue;
            if (!mc.level.hasChunkAt(q) || !mc.level.getBlockState(q.above()).getCollisionShape(mc.level, q.above()).isEmpty()) continue;
            for (AABB shape : mc.level.getBlockState(q).getCollisionShape(mc.level, q).toAabbs()) {
                AABB box = shape.move(q.getX(), q.getY(), q.getZ());
                if (Math.abs(box.maxY - y) < 0.52) tops.add(box);
            }
        }
        p.tops = tops;
    }

    /** From where a pool's points are kept to where they are seen: the ship's pose now, or as they are; null once the ship is gone. */
    private static java.util.function.UnaryOperator<Vec3> inWorld(Minecraft mc, Pool p, float partial) {
        return p.ship == null ? java.util.function.UnaryOperator.identity() : com.fimkov.witchsatelier.compat.Ships.toWorld(mc.level, p.ship, partial);
    }

    /** How strongly a pool glows now: up over its first ticks, down once its lantern stops keeping it. */
    private static float poolLevel(Pool p, float t) {
        float up = StrangerRenderer.smooth((t - p.born) / POOL_RISE);
        float gone = Math.max(0, t - p.kept - 2);
        return up * (1 - StrangerRenderer.smooth(gone / POOL_FADE));
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        tickPools(mc);
        if (mc.level == null || walker == null || walker.level() != mc.level || walker.isRemoved()) {
            STEPS.clear();
            walker = null;
            on = false;
            return;
        }
        float t = now(0);
        if (!on && fadeAt >= 0 && t - fadeAt > FADE) {
            STEPS.clear();
            walker = null;
            return;
        }
        if (on && walker.onGround()) {
            Vec3 foot = walker.position();
            if (lastFoot == null || foot.distanceToSqr(lastFoot) > 0.42 * 0.42) step(foot, lastFoot != null);
        }
        // the lit stones keep giving off a spark now and then, fewer as they die down
        float level = level(t);
        if (!STEPS.isEmpty() && RANDOM.nextFloat() < 0.75f * level) {
            Step s = STEPS.get(RANDOM.nextInt(STEPS.size()));
            double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 1.1;
            spark(s.foot.x + Math.cos(a) * r, s.foot.y + 0.02, s.foot.z + Math.sin(a) * r, 0.08 + RANDOM.nextDouble() * 0.14, 0, 0);
        }
        // and a steady few streaks rising off the stones by the feet
        for (int i = 0; i < 3; i++) {
            if (STEPS.isEmpty() || RANDOM.nextFloat() > level) break;
            Step s = STEPS.get(STEPS.size() - 1 - RANDOM.nextInt(Math.min(3, STEPS.size())));
            double a = RANDOM.nextDouble() * Math.PI * 2, r = 0.15 + RANDOM.nextDouble() * 0.9;
            LightStreaks.add(new Vec3(s.foot.x + Math.cos(a) * r, s.foot.y + 0.03, s.foot.z + Math.sin(a) * r),
                    new Vec3(Math.cos(a) * 0.02, 0.14 + RANDOM.nextDouble() * 0.2, Math.sin(a) * 0.02),
                    RANDOM.nextBoolean() ? 0xFFD36B : 0xFFE9A8, 8 + RANDOM.nextInt(8), 0.025f, 0.011f);
        }
    }

    private static void tickPools(Minecraft mc) {
        if (POOLS.isEmpty()) return;
        if (mc.level == null) { POOLS.clear(); return; }
        float t = now(0);
        POOLS.values().removeIf(p -> t - p.kept > POOL_FADE + 4);
        for (Pool p : POOLS.values()) {
            float lv = poolLevel(p, t);
            if (p.center == null || p.tops.isEmpty() || lv <= 0.05f) continue;
            var seen = inWorld(mc, p, 1);
            if (seen == null) continue;
            // now and then a spark off the lit stones, and a streak of light rising off them
            if (RANDOM.nextFloat() < 0.35f * lv) {
                double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble()) * p.reach * 0.85;
                Vec3 at = seen.apply(p.center.add(Math.cos(a) * r, 0.02, Math.sin(a) * r));
                spark(at.x, at.y, at.z, 0.06 + RANDOM.nextDouble() * 0.1, 0, 0);
            }
            if (RANDOM.nextFloat() < 0.25f * lv) {
                double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble()) * p.reach * 0.8;
                LightStreaks.add(seen.apply(p.center.add(Math.cos(a) * r, 0.03, Math.sin(a) * r)),
                        new Vec3(0, 0.1 + RANDOM.nextDouble() * 0.14, 0), RANDOM.nextBoolean() ? 0xFFD36B : 0xFFE9A8,
                        8 + RANDOM.nextInt(8), 0.022f, 0.01f);
            }
        }
    }

    /** How strongly all the path glows: full while the scene runs, then down to nothing. */
    private static float level(float t) {
        if (on || fadeAt < 0) return 1;
        return 1 - StrangerRenderer.smooth((t - fadeAt) / FADE);
    }

    private static void step(Vec3 foot, boolean sound) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var hit = mc.level.clip(new ClipContext(foot.add(0, 0.2, 0), foot.add(0, -0.6, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, walker));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return;
        lastFoot = foot;
        double y = hit.getLocation().y;
        BlockPos under = hit.getBlockPos();
        List<AABB> tops = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(under.offset(-2, -1, -2), under.offset(2, 1, 2))) {
            if (!mc.level.hasChunkAt(p) || !mc.level.getBlockState(p.above()).getCollisionShape(mc.level, p.above()).isEmpty()) continue;
            for (AABB shape : mc.level.getBlockState(p).getCollisionShape(mc.level, p).toAabbs()) {
                AABB box = shape.move(p.getX(), p.getY(), p.getZ());
                if (Math.abs(box.maxY - y) < 0.52) tops.add(box);
            }
        }
        if (tops.isEmpty()) return;
        Vec3 at = new Vec3(foot.x, y, foot.z);
        STEPS.add(new Step(at, tops, now(0)));
        if (STEPS.size() > 10) STEPS.remove(0);
        // the streaks sprayed up and out from where the foot came down, as in the anime's frame of it
        burst(at, 34);
        for (int i = 0; i < 8; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 0.4, out = 0.015 + RANDOM.nextDouble() * 0.05;
            spark(at.x + Math.cos(a) * r, y + 0.02, at.z + Math.sin(a) * r, 0.2 + RANDOM.nextDouble() * 0.24, Math.cos(a) * out, Math.sin(a) * out);
        }
        if (sound) mc.level.playLocalSound(at.x, y, at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL,
                0.55f, 1.0f + 0.12f * (STEPS.size() % 4), false);
    }

    /** Streaks thrown up in a fan round the foot: fast and long near the middle, lower and wider out at the rim. */
    private static void burst(Vec3 at, int n) {
        for (int i = 0; i < n; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = 0.08 + RANDOM.nextDouble() * 0.5;
            double up = 0.22 + RANDOM.nextDouble() * 0.36 * (1 - r), out = 0.03 + RANDOM.nextDouble() * 0.1;
            int c = RANDOM.nextFloat() < 0.7f ? 0xFFD36B : 0xFFB04A;
            LightStreaks.add(new Vec3(at.x + Math.cos(a) * r * 0.5, at.y + 0.03, at.z + Math.sin(a) * r * 0.5),
                    new Vec3(Math.cos(a) * out, up, Math.sin(a) * out), c, 9 + RANDOM.nextInt(9), 0.03f, 0.012f + RANDOM.nextFloat() * 0.01f);
        }
    }

    private static void spark(double x, double y, double z, double up, double vx, double vz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        int c = RANDOM.nextFloat() < 0.8f ? (RANDOM.nextBoolean() ? 0xFFFFD36B : 0xFFFFF1B8) : 0xFFFFB04A;
        mc.level.addParticle(ModParticles.spark(c), x, y, z, vx, up, vz);
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        renderPools(event, mc);
        if (STEPS.isEmpty()) return;
        float t = now(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        float level = level(t);
        if (level <= 0.003f) return;
        Vec3 eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(GLOW);
        PoseStack.Pose pose = event.getPoseStack().last();
        // each stone takes the brightest of the steps near it; a step flares as the foot lands and settles to a glow
        java.util.Map<AABB, float[]> lit = new java.util.HashMap<>();
        for (Step s : STEPS) {
            float age = Math.max(0, t - s.at);
            float flare = 0.78f + 0.42f * (float) Math.exp(-age / 7) * StrangerRenderer.smooth(age / 2);
            float spread = StrangerRenderer.smooth(age / 6);
            for (AABB top : s.tops) {
                float[] corners = lit.computeIfAbsent(top, k -> new float[4]);
                double[][] cs = {{top.minX, top.minZ}, {top.minX, top.maxZ}, {top.maxX, top.maxZ}, {top.maxX, top.minZ}};
                for (int i = 0; i < 4; i++) {
                    double d = Math.hypot(cs[i][0] - s.foot.x, cs[i][1] - s.foot.z);
                    // it spreads out from the foot over a few ticks
                    float a = (float) Mth.clamp(1 - d / (REACH * (0.35 + 0.65 * spread)), 0, 1);
                    corners[i] = Math.max(corners[i], a * a * (3 - 2 * a) * flare);
                }
            }
        }
        for (var e : lit.entrySet()) {
            AABB f = e.getKey();
            float[] c = e.getValue();
            double y = f.maxY + 0.004;
            vertex(vc, pose, new Vec3(f.minX, y, f.minZ).subtract(eye), 0, 0, c[0] * level);
            vertex(vc, pose, new Vec3(f.minX, y, f.maxZ).subtract(eye), 0, 1, c[1] * level);
            vertex(vc, pose, new Vec3(f.maxX, y, f.maxZ).subtract(eye), 1, 1, c[2] * level);
            vertex(vc, pose, new Vec3(f.maxX, y, f.minZ).subtract(eye), 1, 0, c[3] * level);
        }
        buffers.endBatch(GLOW);
        // added light on top: the same stones burning brighter, and a soft pool of light round each step
        VertexConsumer burn = buffers.getBuffer(BURN);
        for (var e : lit.entrySet()) {
            AABB f = e.getKey();
            float[] c = e.getValue();
            double y = f.maxY + 0.006;
            light(burn, pose, new Vec3(f.minX, y, f.minZ).subtract(eye), 0, 0, c[0] * level * 0.9f);
            light(burn, pose, new Vec3(f.minX, y, f.maxZ).subtract(eye), 0, 1, c[1] * level * 0.9f);
            light(burn, pose, new Vec3(f.maxX, y, f.maxZ).subtract(eye), 1, 1, c[2] * level * 0.9f);
            light(burn, pose, new Vec3(f.maxX, y, f.minZ).subtract(eye), 1, 0, c[3] * level * 0.9f);
        }
        buffers.endBatch(BURN);
        VertexConsumer bloom = buffers.getBuffer(BLOOM);
        for (Step s : STEPS) {
            float age = Math.max(0, t - s.at);
            float a = level * StrangerRenderer.smooth(age / 4) * (0.5f + 0.5f * (float) Math.exp(-age / 9));
            double r = 2.1 * (0.5 + 0.5 * StrangerRenderer.spring(age / 10));
            double y = s.foot.y + 0.012;
            light(bloom, pose, new Vec3(s.foot.x - r, y, s.foot.z - r).subtract(eye), 0, 0, a);
            light(bloom, pose, new Vec3(s.foot.x - r, y, s.foot.z + r).subtract(eye), 0, 1, a);
            light(bloom, pose, new Vec3(s.foot.x + r, y, s.foot.z + r).subtract(eye), 1, 1, a);
            light(bloom, pose, new Vec3(s.foot.x + r, y, s.foot.z - r).subtract(eye), 1, 0, a);
        }
        buffers.endBatch(BLOOM);
    }

    private static void renderPools(RenderLevelStageEvent event, Minecraft mc) {
        if (POOLS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false), t = now(partial);
        Vec3 eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = event.getPoseStack().last();
        java.util.Map<AABB, float[]> lit = new java.util.HashMap<>();
        // where each lit top is seen: a ship's are kept far from where it is
        java.util.Map<AABB, java.util.function.UnaryOperator<Vec3>> where = new java.util.HashMap<>();
        java.util.List<Pool> blooms = new java.util.ArrayList<>();
        for (Pool p : POOLS.values()) {
            float lv = poolLevel(p, t);
            if (p.center == null || p.tops.isEmpty() || lv <= 0.003f) continue;
            var seen = inWorld(mc, p, partial);
            if (seen == null || seen.apply(p.center).distanceToSqr(eye) > 96 * 96) continue;
            // a slow breath, so the stones look lit from within and not painted
            float breath = breath(p, t);
            for (AABB top : p.tops) {
                float[] corners = lit.computeIfAbsent(top, k -> new float[4]);
                where.put(top, seen);
                double[][] cs = {{top.minX, top.minZ}, {top.minX, top.maxZ}, {top.maxX, top.maxZ}, {top.maxX, top.minZ}};
                for (int i = 0; i < 4; i++) {
                    double d = Math.hypot(cs[i][0] - p.center.x, cs[i][1] - p.center.z);
                    float a = (float) Mth.clamp(1 - d / p.reach, 0, 1);
                    corners[i] = Math.max(corners[i], a * a * (3 - 2 * a) * 0.85f * breath * lv);
                }
            }
            blooms.add(p);
        }
        if (lit.isEmpty()) return;
        VertexConsumer vc = buffers.getBuffer(GLOW);
        for (var e : lit.entrySet()) {
            AABB f = e.getKey();
            float[] c = e.getValue();
            var seen = where.get(f);
            double y = f.maxY + 0.004;
            vertex(vc, pose, seen.apply(new Vec3(f.minX, y, f.minZ)).subtract(eye), 0, 0, c[0]);
            vertex(vc, pose, seen.apply(new Vec3(f.minX, y, f.maxZ)).subtract(eye), 0, 1, c[1]);
            vertex(vc, pose, seen.apply(new Vec3(f.maxX, y, f.maxZ)).subtract(eye), 1, 1, c[2]);
            vertex(vc, pose, seen.apply(new Vec3(f.maxX, y, f.minZ)).subtract(eye), 1, 0, c[3]);
        }
        buffers.endBatch(GLOW);
        VertexConsumer burn = buffers.getBuffer(BURN);
        for (var e : lit.entrySet()) {
            AABB f = e.getKey();
            float[] c = e.getValue();
            var seen = where.get(f);
            double y = f.maxY + 0.006;
            light(burn, pose, seen.apply(new Vec3(f.minX, y, f.minZ)).subtract(eye), 0, 0, c[0] * 0.7f);
            light(burn, pose, seen.apply(new Vec3(f.minX, y, f.maxZ)).subtract(eye), 0, 1, c[1] * 0.7f);
            light(burn, pose, seen.apply(new Vec3(f.maxX, y, f.maxZ)).subtract(eye), 1, 1, c[2] * 0.7f);
            light(burn, pose, seen.apply(new Vec3(f.maxX, y, f.minZ)).subtract(eye), 1, 0, c[3] * 0.7f);
        }
        buffers.endBatch(BURN);
        VertexConsumer bloom = buffers.getBuffer(BLOOM);
        for (Pool p : blooms) {
            var seen = inWorld(mc, p, partial);
            Vec3 c = p.center.add(0, 0.012, 0);
            double r = p.reach * 1.2;
            float a = 0.55f * poolLevel(p, t) * breath(p, t);
            light(bloom, pose, seen.apply(c.add(-r, 0, -r)).subtract(eye), 0, 0, a);
            light(bloom, pose, seen.apply(c.add(-r, 0, r)).subtract(eye), 0, 1, a);
            light(bloom, pose, seen.apply(c.add(r, 0, r)).subtract(eye), 1, 1, a);
            light(bloom, pose, seen.apply(c.add(r, 0, -r)).subtract(eye), 1, 0, a);
        }
        buffers.endBatch(BLOOM);
    }

    private static float breath(Pool p, float t) {
        return 0.88f + 0.12f * (float) Math.sin(t * 0.08 + p.born);
    }

    private static void light(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, float alpha) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setUv(u, v)
                .setColor(255, 255, 255, Math.round(Mth.clamp(alpha, 0, 1) * 255));
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, float alpha) {
        int a = Math.round(Mth.clamp(alpha, 0, 1) * 255);
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor((a << 24) | 0xFFFFFF).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
