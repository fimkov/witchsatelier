package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Stranger's illusions as he speaks of what magic is, after the first episode, where he shows young Coco "a flying
 * horse, a glowing path". Built as Minecraft is: a blocky winged horse (a vanilla horse's boxes, feathered plates for
 * wings) pulling a box carriage on pixel wheels, all in see-through golden light with bright edges, shedding motes;
 * let go from his raised hand, it loops over the alley, sweeps close past the visitor and climbs away into the sky.
 * Then a clear spring wells up out of the cobbles in vanilla water, a pool of quarter-block cells with rings going
 * out and a jet of water that rises, stands and sinks back. Only drawn, on every client near, so anyone watching sees
 * them too; nothing in the world changes. The lit stones are {@link GlowstonePath}.
 */
public final class StrangerMagic {
    private static ResourceLocation fx(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/fx/" + name + ".png");
    }

    private static final RenderType FILL = WitchRenderTypes.lightTex(fx("illusion_fill")),
            FEATHER = WitchRenderTypes.lightTex(fx("illusion_feather")), WHEEL = WitchRenderTypes.lightTex(fx("illusion_wheel"));
    private static final RenderType WATER = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);
    /** How long the carriage flies, and how long the spring runs, in showing ticks. */
    public static final int FLIGHT = 140, SPRING = 50;
    /** Ticks it takes to gather out of motes over his hand, and to dissolve again at the end of its flight. */
    public static final int FORM = 24, DISSOLVE = 30;
    /** Model pixels to blocks: half a vanilla horse and cart, the whole team some two blocks long, a small vision. */
    private static final double PX = 0.5 / 16;
    private static final RandomSource RANDOM = RandomSource.create();
    /** Someone else's visitor the stones are lit for on this client (an onlooker sees the path too). */
    private static Entity watched;

    private StrangerMagic() {}

    // ------------------------------------------------------------------------------------------------ where

    /** The Stranger's frame: where it sits, toward its visitor (or ahead), to its right, and the visitor's feet. */
    private static Vec3[] frame(StrangerEntity e, float partial) {
        Vec3 at = e.getPosition(partial);
        Vec3 f;
        Entity target = e.showTarget();
        Vec3 v = null;
        if (target != null) {
            v = target.getPosition(partial);
            f = v.subtract(at).multiply(1, 0, 1);
            f = f.lengthSqr() > 0.04 ? f.normalize() : Vec3.directionFromRotation(0, e.yBodyRot);
        } else {
            f = Vec3.directionFromRotation(0, e.yBodyRot);
        }
        if (v == null || v.distanceTo(at) > 6) v = at.add(f.scale(3.4));
        Vec3 r = new Vec3(-f.z, 0, f.x);
        return new Vec3[]{at, f, r, v, new Vec3(headroom(e), 0, 0)};
    }

    /** Clear air over his seat, in blocks (up to 8): under a roof, as in a village passage, the flight keeps low. */
    private static double headroom(StrangerEntity e) {
        BlockPos base = BlockPos.containing(e.hasStall() ? e.stall() : e.position());
        for (int k = 0; k < 8; k++) {
            if (!e.level().getBlockState(base.above(k)).getCollisionShape(e.level(), base.above(k)).isEmpty()) return k;
        }
        return 8;
    }

    private static float flight(float t) {
        return (t - StrangerEntity.CARRIAGE_AT) / FLIGHT;
    }

    /**
     * The carriage's state s ticks into its beat: how far along the path (u, eased in and out so it sets off and
     * settles slowly), how grown (out of nothing over his hand, a soft swing past full size), how bright, and how
     * far it has risen while it dissolves.
     */
    private record Phase(float u, float grow, float alpha, float rise, float gather, float melt) {}

    private static Phase phase(float s) {
        float travel = Mth.clamp((s - FORM) / (FLIGHT - FORM - DISSOLVE), 0, 1);
        float u = 0.5f - 0.5f * Mth.cos(travel * Mth.PI);
        float gather = Mth.clamp(s / FORM, 0, 1);
        float melt = Mth.clamp((s - (FLIGHT - DISSOLVE)) / DISSOLVE, 0, 1);
        float grow = Math.max(0.05f, StrangerRenderer.spring((s - 6) / 30)) * (1 + 0.15f * melt);
        float alpha = StrangerRenderer.smooth((s - 4) / 16) * (1 - StrangerRenderer.smooth(melt));
        return new Phase(u, grow, alpha, 0.7f * StrangerRenderer.smooth(melt), gather, melt);
    }

    /** Where the carriage of light is at showing time t, or null when it is not there. */
    public static Vec3 carriageAt(StrangerEntity e, float t, float partial) {
        float s = t - StrangerEntity.CARRIAGE_AT;
        if (s < 0 || s > FLIGHT) return null;
        Phase ph = phase(s);
        return path(frame(e, partial), ph.u).add(0, ph.rise, 0);
    }

    /**
     * The flight, a lazy loop round him through keyframes: from over his raised hand up to his left, over and behind
     * his hat, out to his right, a slow pass along the visitor's side some two and a half blocks off (never at the
     * lens), and round to hang above the space between them, where it dissolves.
     */
    private static Vec3 path(Vec3[] fr, float u) {
        Vec3 at = fr[0], f = fr[1], r = fr[2], v = fr[3];
        float k = StrangerRenderer.STATURE;
        // under a roof the loop is squashed to fit below it
        double room = fr[4].x, low = Mth.clamp((room - 0.6) / 3.6, 0.4, 1);
        Vec3[] keys = {
                at.add(f.scale(0.45)).add(r.scale(0.25)).add(0, 1.55 * k, 0),
                at.add(f.scale(0.2)).add(r.scale(-1.3)).add(0, 2.0 * low, 0),
                at.add(f.scale(-0.6)).add(r.scale(-0.2)).add(0, 2.6 * low, 0),
                at.add(f.scale(0.6)).add(r.scale(1.4)).add(0, 2.3 * low, 0),
                at.add(f.scale(1.6)).add(r.scale(1.6)).add(0, 1.9 * low, 0),
                at.add(f.scale(0.9)).add(r.scale(0.1)).add(0, 2.5 * low, 0)};
        float[] knots = {0, 0.18f, 0.38f, 0.58f, 0.78f, 1};
        int i = 0;
        while (i < knots.length - 2 && u > knots[i + 1]) i++;
        float s = (u - knots[i]) / (knots[i + 1] - knots[i]);
        Vec3 p0 = keys[Math.max(0, i - 1)], p1 = keys[i], p2 = keys[i + 1], p3 = keys[Math.min(keys.length - 1, i + 2)];
        return catmull(p0, p1, p2, p3, Mth.clamp(s, 0, 1));
    }

    private static Vec3 catmull(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double s) {
        double s2 = s * s, s3 = s2 * s;
        return p1.scale(2).add(p2.subtract(p0).scale(s)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(s2))
                .add(p1.scale(3).subtract(p0).subtract(p2.scale(3)).add(p3).scale(s3)).scale(0.5);
    }

    /** Where the spring wells up: on the cobbles between the Stranger and the visitor. */
    public static Vec3 springAt(StrangerEntity e, float partial) {
        Vec3[] fr = frame(e, partial);
        // a little to his left, so the jet does not stand in front of him
        return fr[0].add(fr[1].scale(1.35)).add(fr[2].scale(-0.7));
    }

    // ------------------------------------------------------------------------------------------------ tick

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isPaused()) { tickFountains(mc); tickPillars(mc); }
        if (mc.level == null || mc.player == null) {
            watched = null;
            return;
        }
        boolean stillLit = false;
        for (StrangerEntity e : mc.level.getEntitiesOfClass(StrangerEntity.class, mc.player.getBoundingBox().inflate(40))) {
            float t = e.showTime(0);
            if (t < 0) continue;
            // motes gather in over his hand as it forms, drift down behind it as it flies, and fall away from it as it
            // dissolves
            Vec3 c = carriageAt(e, t, 0);
            if (c != null) {
                Phase ph = phase(t - StrangerEntity.CARRIAGE_AT);
                boolean forming = ph.gather < 1, melting = ph.melt > 0;
                int n = forming ? 4 : melting ? 3 : 1;
                for (int i = 0; i < n; i++) {
                    double dx = RANDOM.nextGaussian(), dy = RANDOM.nextGaussian(), dz = RANDOM.nextGaussian();
                    int rgb = RANDOM.nextBoolean() ? 0xFFE7A0 : 0xFFF6D8;
                    if (forming) {
                        Vec3 off = new Vec3(dx, dy * 0.6, dz).normalize().scale(0.6 + RANDOM.nextDouble() * 0.5);
                        LightStreaks.add(c.add(off), off.scale(-0.07), rgb, 12 + RANDOM.nextInt(5), 0, 0.03f);
                    } else {
                        double spread = melting ? 0.55 : 0.3;
                        LightStreaks.add(c.add(dx * spread, dy * spread * 0.5, dz * spread),
                                new Vec3(dx * 0.006, -0.012 - RANDOM.nextDouble() * 0.02, dz * 0.006), rgb, 26 + RANDOM.nextInt(16), 0.0015f, 0.03f);
                    }
                }
            }
            // the spring's jet throws drops that patter back round the pool
            float s = t - StrangerEntity.SPRING_AT;
            float jet = jet(s);
            if (jet > 0.25f) {
                Vec3 p = springAt(e, 0);
                double top = p.y + 1.1 * jet;
                for (int i = 0; i < 3; i++) {
                    double a = RANDOM.nextDouble() * Math.PI * 2, out = 0.05 + RANDOM.nextDouble() * 0.07;
                    mc.level.addParticle(ParticleTypes.SPLASH, p.x, top, p.z, Math.cos(a) * out, 0.12 + RANDOM.nextDouble() * 0.1, Math.sin(a) * out);
                }
                if (RANDOM.nextFloat() < 0.5f) mc.level.addParticle(ParticleTypes.BUBBLE_POP, p.x + RANDOM.nextGaussian() * 0.3, p.y + 0.06,
                        p.z + RANDOM.nextGaussian() * 0.3, 0, 0.02, 0);
            }
            // someone else's visitor: this client sees the stones light under their feet too
            Entity target = e.showTarget();
            if (target instanceof Player p && p != mc.player && t >= StrangerEntity.PATH_AT && t < StrangerEntity.GIVE_AT) {
                stillLit = true;
                if (watched != p && GlowstonePath.walker() == null) {
                    watched = p;
                    GlowstonePath.begin(p);
                }
            }
        }
        if (watched != null && !stillLit) {
            if (GlowstonePath.walker() == watched) GlowstonePath.release();
            watched = null;
        }
    }

    /** The jet's height, 0 to 1 with a swing past, held, then sinking: s is ticks since the spring began. */
    private static float jet(float s) {
        if (s < 0 || s > SPRING) return 0;
        return StrangerRenderer.spring((s - 8) / 16) * (1 - StrangerRenderer.smooth((s - 36) / 14));
    }

    // ------------------------------------------------------------------------------------------------ fountains

    /** A Spilling Water glyph's spring, as the Stranger's: where it wells up, how high its jet stands, and its ticks. */
    private static final class Fountain {
        Vec3 at;
        double height, halfWidth = CELL / 2, spread = 1.9;
        float born, kept;
    }

    private static final java.util.Map<Long, Fountain> FOUNTAINS = new java.util.HashMap<>();
    private static final float FOUNTAIN_FADE = 14;

    /** Keeps the spring of the water spell {@code id} running this tick, welling up at {@code at}. */
    public static void keepFountain(long id, Vec3 at, double height) {
        keepFountain(id, at, height, CELL / 2, 1.9);
    }

    /** As {@link #keepFountain(long, Vec3, double)}, with a jet {@code halfWidth} half-wide whose rings run out to {@code spread}. */
    public static void keepFountain(long id, Vec3 at, double height, double halfWidth, double spread) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = mc.level.getGameTime();
        Fountain f = FOUNTAINS.computeIfAbsent(id, k -> { Fountain n = new Fountain(); n.born = t; return n; });
        f.at = at;
        f.height = height;
        f.halfWidth = halfWidth;
        f.spread = spread;
        f.kept = t;
    }

    /** How high a spring stands now, 0 to 1: up with a swing past, then down once its spell stops keeping it. */
    private static float fountainLevel(Fountain f, float t) {
        float up = StrangerRenderer.spring((t - f.born - 2) / 16);
        float gone = Math.max(0, t - f.kept - 2);
        return Math.max(0, up * (1 - StrangerRenderer.smooth(gone / FOUNTAIN_FADE)));
    }

    private static void tickFountains(Minecraft mc) {
        if (FOUNTAINS.isEmpty()) return;
        if (mc.level == null) { FOUNTAINS.clear(); return; }
        float t = mc.level.getGameTime();
        FOUNTAINS.values().removeIf(f -> t - f.kept > FOUNTAIN_FADE + 4);
        for (Fountain f : FOUNTAINS.values()) {
            float jet = fountainLevel(f, t);
            if (jet < 0.25f) continue;
            double top = f.at.y + f.height * jet;
            int splashes = (int) Math.ceil(3 * Math.max(1, f.halfWidth / (CELL / 2) * 0.5));
            for (int i = 0; i < splashes; i++) {
                double a = RANDOM.nextDouble() * Math.PI * 2, out = 0.05 + RANDOM.nextDouble() * 0.07, off = RANDOM.nextDouble() * f.halfWidth;
                mc.level.addParticle(ParticleTypes.SPLASH, f.at.x + Math.cos(a) * off, top, f.at.z + Math.sin(a) * off,
                        Math.cos(a) * out, 0.12 + RANDOM.nextDouble() * 0.1, Math.sin(a) * out);
            }
            if (RANDOM.nextFloat() < 0.4f) mc.level.addParticle(ParticleTypes.BUBBLE_POP, f.at.x + RANDOM.nextGaussian() * 0.3, f.at.y + 0.06,
                    f.at.z + RANDOM.nextGaussian() * 0.3, 0, 0.02, 0);
        }
    }

    /** A running spring: rings of bright cells going out over and over, the jet standing with its head of water bobbing. */
    private static void fountain(PoseStack.Pose pose, Vec3 eye, Fountain f, float t) {
        float jet = fountainLevel(f, t);
        if (jet <= 0.01f) return;
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite still = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        TextureAtlasSprite flow = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_flow"));
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WATER);
        Vec3 p = f.at;
        double gx = Math.floor(p.x / CELL) * CELL, gz = Math.floor(p.z / CELL) * CELL;
        double y = p.y + 0.03;
        int reach = (int) Math.ceil(f.spread / CELL) + 2;
        float s = t - f.born;
        for (int i = -reach; i <= reach; i++) for (int j = -reach; j <= reach; j++) {
            double cx = gx + i * CELL, cz = gz + j * CELL;
            double d = Math.hypot(cx + CELL / 2 - p.x, cz + CELL / 2 - p.z);
            float a = 0;
            for (int k = 0; k < 3; k++) {
                float ra = ((s + 10 * k) % 30) / 30f;
                double rr = f.halfWidth + 0.2 + (f.spread - f.halfWidth - 0.2) * (1 - (1 - ra) * (1 - ra));
                if (Math.abs(d - rr) < CELL * 0.6) a = Math.max(a, (1 - ra) * 0.6f * jet);
            }
            if (a <= 0.01f) continue;
            float u0 = ((i & 3) * 4) / 16f, v0 = ((j & 3) * 4) / 16f;
            flat(vc, pose, new Vec3(cx, y + 0.006, cz).subtract(eye), CELL, still, u0, v0, 0x4F8FE8, a);
        }
        double h = f.height * jet, w = f.halfWidth;
        Vec3 base = new Vec3(p.x, y, p.z).subtract(eye);
        // a thin jet keeps the Stranger's look; a wide one lays its water on a block at a time, or it stretches
        if (w > 0.5) tiledColumn(vc, pose, base, w, h, flow, still, 0x3F76E4, 0.85f);
        else column(vc, pose, base, w, h, flow, still, 0x3F76E4, 0.85f);
        double bob = 0.04 * Math.sin(s * 0.5), head = w > 0.5 ? w + 0.12 : w * 1.75;
        if (w > 0.5) tiledColumn(vc, pose, base.add(0, h - 0.12 + bob, 0), head, 0.18, flow, still, 0x6FA8F0, 0.8f * jet);
        else column(vc, pose, base.add(0, h - 0.12 + bob, 0), head, 0.18, flow, still, 0x6FA8F0, 0.8f * jet);
        buffers.endBatch(WATER);
    }

    // ------------------------------------------------------------------------------------------------ rising water

    /**
     * A Rising Platform of Water drawn as standing water, as wide and as tall as the column that carries its riders, its
     * crest kept level with the server's from tick to tick so nobody sinks through it or floats above it.
     */
    private static final class Pillar {
        Vec3 at;
        double halfWidth, from, to;
        float changed, kept, born;
        /** For a spout from the hand: who rides it, and the height of the ground under them. */
        java.util.UUID rider;
        double ground;
    }

    private static final java.util.Map<Long, Pillar> PILLARS = new java.util.HashMap<>();
    private static final float PILLAR_FADE = 10;

    /** Keeps the water column of spell {@code id} standing this tick on {@code at}, {@code height} tall. */
    public static void keepPillar(long id, Vec3 at, double radius, double height, java.util.UUID rider) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float t = mc.level.getGameTime();
        Pillar f = PILLARS.computeIfAbsent(id, k -> { Pillar n = new Pillar(); n.born = t; n.from = 0; n.to = 0; return n; });
        if (f.to != height) {
            f.from = pillarHeight(f, t);
            f.to = height;
            f.changed = t;
        }
        f.at = at;
        f.halfWidth = Math.max(0.35, radius * 0.85);
        f.kept = t;
        f.rider = rider;
        if (rider != null) {
            Player p = mc.level.getPlayerByUUID(rider);
            if (p != null) f.ground = p.getY() - height;
        }
    }

    /** The column's height at {@code t}: moved from its last height to the newest over one tick, as its riders are. */
    private static double pillarHeight(Pillar f, float t) {
        float k = Mth.clamp(t - f.changed, 0, 1);
        return f.from + (f.to - f.from) * k;
    }

    private static float pillarAlpha(Pillar f, float t) {
        float in = Mth.clamp((t - f.born) / 4, 0, 1);
        float gone = Math.max(0, t - f.kept - 2);
        return in * (1 - StrangerRenderer.smooth(Math.min(1, gone / PILLAR_FADE)));
    }

    private static void tickPillars(Minecraft mc) {
        if (PILLARS.isEmpty()) return;
        if (mc.level == null) { PILLARS.clear(); return; }
        float t = mc.level.getGameTime();
        PILLARS.values().removeIf(f -> t - f.kept > PILLAR_FADE + 4);
        for (Pillar f : PILLARS.values()) {
            if (t - f.kept > 2) continue;
            Vec3 base = pillarBase(mc, f, 1);
            double h = pillarHeight(f, t), w = f.halfWidth;
            if (h < 0.2) continue;
            int n = (int) Math.ceil(2 + w * 3);
            for (int i = 0; i < n; i++) {
                // water spills off the rim of the crest and runs down the sides
                double edge = RANDOM.nextDouble() * 2 - 1, out = 0.05 + RANDOM.nextDouble() * 0.06;
                int side = RANDOM.nextInt(4);
                double x = side < 2 ? (side == 0 ? -w : w) : edge * w, z = side < 2 ? edge * w : (side == 2 ? -w : w);
                double dx = side < 2 ? Math.signum(x) * out : 0, dz = side < 2 ? 0 : Math.signum(z) * out;
                mc.level.addParticle(ParticleTypes.SPLASH, base.x + x, base.y + h, base.z + z, dx, 0.1 + RANDOM.nextDouble() * 0.08, dz);
            }
            if (RANDOM.nextFloat() < 0.5f) mc.level.addParticle(ParticleTypes.BUBBLE_POP, base.x + (RANDOM.nextDouble() * 2 - 1) * (w + 0.4),
                    base.y + 0.06, base.z + (RANDOM.nextDouble() * 2 - 1) * (w + 0.4), 0, 0.02, 0);
        }
    }

    /** Where the column stands: on its glyph, or for a spout from the hand, on the ground right under its rider. */
    private static Vec3 pillarBase(Minecraft mc, Pillar f, float partial) {
        if (f.rider == null || mc.level == null) return f.at;
        Player p = mc.level.getPlayerByUUID(f.rider);
        if (p == null) return f.at;
        Vec3 feet = p.getPosition(partial);
        return new Vec3(feet.x, f.ground, feet.z);
    }

    private static void pillar(PoseStack.Pose pose, Vec3 eye, Pillar f, float t, float partial) {
        float a = pillarAlpha(f, t);
        if (a <= 0.01f) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 base = pillarBase(mc, f, partial);
        double h;
        if (f.rider != null) {
            Player p = mc.level.getPlayerByUUID(f.rider);
            h = p == null ? pillarHeight(f, t) : p.getPosition(partial).y - f.ground;
        } else h = pillarHeight(f, t);
        // a column whose glyph has stopped sinks back into it
        float gone = Math.max(0, t - f.kept - 2);
        h *= 1 - StrangerRenderer.smooth(Math.min(1, gone / PILLAR_FADE));
        if (h < 0.05) return;
        TextureAtlasSprite still = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        TextureAtlasSprite flow = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_flow"));
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WATER);
        Vec3 b = base.subtract(eye).add(0, 0.02, 0);
        double w = f.halfWidth;
        tiledColumn(vc, pose, b, w, h, flow, still, 0x3F76E4, 0.78f * a);
        // the crest: a lip of brighter water a little wider than the column, bobbing
        double bob = 0.03 * Math.sin((t - f.born) * 0.5);
        tiledColumn(vc, pose, b.add(0, Math.max(0, h - 0.14) + bob, 0), w + 0.1, Math.min(h, 0.14), flow, still, 0x6FA8F0, 0.8f * a);
        buffers.endBatch(WATER);
    }

    /** A box of water {@code w} half-wide and {@code h} tall on {@code base}, its texture laid on one block at a time. */
    private static void tiledColumn(VertexConsumer vc, PoseStack.Pose pose, Vec3 base, double w, double h, TextureAtlasSprite side,
                                    TextureAtlasSprite top, int rgb, float a) {
        double[][] c = {{-w, -w}, {w, -w}, {w, w}, {-w, w}};
        double span = 2 * w;
        for (int k = 0; k < 4; k++) {
            double[] p0 = c[k], p1 = c[(k + 1) & 3];
            for (double s0 = 0; s0 < span - 1e-4; s0 += 1) {
                double s1 = Math.min(span, s0 + 1);
                double x0 = p0[0] + (p1[0] - p0[0]) * s0 / span, z0 = p0[1] + (p1[1] - p0[1]) * s0 / span;
                double x1 = p0[0] + (p1[0] - p0[0]) * s1 / span, z1 = p0[1] + (p1[1] - p0[1]) * s1 / span;
                float u1 = (float) (s1 - s0);
                // the flowing face runs down from the crest, whole blocks first, the part block at the foot
                for (double y1 = h; y1 > 1e-4; y1 -= 1) {
                    double y0 = Math.max(0, y1 - 1);
                    float v1 = (float) (y1 - y0);
                    water(vc, pose, base.add(x0, y0, z0), side, 0, v1, rgb, a, 0);
                    water(vc, pose, base.add(x0, y1, z0), side, 0, 0, rgb, a, 0);
                    water(vc, pose, base.add(x1, y1, z1), side, u1, 0, rgb, a, 0);
                    water(vc, pose, base.add(x1, y0, z1), side, u1, v1, rgb, a, 0);
                }
            }
        }
        Vec3 t = base.add(0, h, 0);
        for (double i = 0; i < span - 1e-4; i += 1) for (double j = 0; j < span - 1e-4; j += 1) {
            double i1 = Math.min(span, i + 1), j1 = Math.min(span, j + 1);
            float ui = (float) (i1 - i), uj = (float) (j1 - j);
            water(vc, pose, t.add(-w + i, 0, -w + j), top, 0, 0, rgb, a, 1);
            water(vc, pose, t.add(-w + i, 0, -w + j1), top, 0, uj, rgb, a, 1);
            water(vc, pose, t.add(-w + i1, 0, -w + j1), top, ui, uj, rgb, a, 1);
            water(vc, pose, t.add(-w + i1, 0, -w + j), top, ui, 0, rgb, a, 1);
        }
    }

    // ------------------------------------------------------------------------------------------------ render

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        PoseStack.Pose pose = event.getPoseStack().last();
        float now = mc.level.getGameTime() + partial;
        for (Fountain f : FOUNTAINS.values()) if (f.at.distanceToSqr(eye) < 96 * 96) fountain(pose, eye, f, now);
        for (Pillar f : PILLARS.values()) if (f.at.distanceToSqr(eye) < 128 * 128) pillar(pose, eye, f, now, partial);
        for (StrangerEntity e : mc.level.getEntitiesOfClass(StrangerEntity.class, new AABB(eye, eye).inflate(48))) {
            float t = e.showTime(partial);
            if (t < 0) continue;
            float c = t - StrangerEntity.CARRIAGE_AT;
            if (c >= 0 && c <= FLIGHT) carriage(pose, eye, e, t, phase(c), partial);
            float s = t - StrangerEntity.SPRING_AT;
            if (s >= 0 && s <= SPRING) spring(pose, eye, springAt(e, partial), s);
        }
    }

    // ------------------------------------------------------------------------------------------------ the carriage

    private static final int SOLID = 0, WING = 1, RIM = 2;

    /** One box of the model, in model pixels: x ahead, y up, z to the right; turned about its pivot. */
    private record Part(float x0, float y0, float z0, float x1, float y1, float z1, float px, float py, float pz,
                        float pitch, float roll, int kind) {}

    /** The horse (a vanilla horse's boxes, flying: forelegs reaching, hind legs trailing) and the carriage behind. */
    private static List<Part> model(float t) {
        List<Part> out = new ArrayList<>();
        float gallop = (float) Math.sin(t * 0.13);
        float beat = 0.5f + 0.5f * (float) Math.sin(t * 0.15);
        float h = 18;
        out.add(new Part(-11, -5, -5, 11, 5, 5, h, 0, 0, 0, 0, SOLID));                                   // body
        out.add(new Part(-3, 0, -3, 3, 12, 3, h + 8, 2, 0, -0.6f, 0, SOLID));                              // neck
        out.add(new Part(0, -3, -3, 8, 3, 3, h + 13, 13, 0, 0.12f, 0, SOLID));                             // head
        out.add(new Part(8, -2.5f, -2, 13, 2, 2, h + 13, 13, 0, 0.12f, 0, SOLID));                         // muzzle
        out.add(new Part(0, 3, -3, 2, 6, -1.5f, h + 13, 13, 0, 0.12f, 0, SOLID));                          // ears
        out.add(new Part(0, 3, 1.5f, 2, 6, 3, h + 13, 13, 0, 0.12f, 0, SOLID));
        for (int side = -1; side <= 1; side += 2) {
            float z = side * 3;
            out.add(new Part(-2, -11, z - 2, 2, 0, z + 2, h + 8, -4, 0, 0.95f + 0.25f * gallop, 0, SOLID));   // forelegs
            out.add(new Part(-2, -11, z - 2, 2, 0, z + 2, h - 8, -4, 0, -0.85f - 0.25f * gallop, 0, SOLID));  // hind legs
            // the wings: feathered plates from the shoulders, beating slowly
            float roll = side * (0.15f + 0.75f * beat);
            out.add(new Part(-8, 0, side < 0 ? -22 : 0, 8, 0.6f, side < 0 ? 0 : 22, h + 3, 5, side * 4, 0, roll, WING));
        }
        out.add(new Part(-2, 0, -2, 2, 13, 2, h - 11, 3, 0, 1.15f + 0.12f * gallop, 0, SOLID));            // tail
        // the carriage: a box body under a wider roof, a wheel each side, and the shafts up to the horse
        float c = -17;
        out.add(new Part(-8, -3, -7, 8, 11, 7, c, 0, 0, 0, 0, SOLID));
        out.add(new Part(-9.5f, 11, -8, 9.5f, 13, 8, c, 0, 0, 0, 0, SOLID));
        out.add(new Part(-6, -6, 7, 6, 6, 8, c, -4, 0, (float) (t * 0.25), 0, RIM));
        out.add(new Part(-6, -6, -8, 6, 6, -7, c, -4, 0, (float) (t * 0.25), 0, RIM));
        out.add(new Part(0, -0.5f, 5.5f, 22, 0.5f, 6.5f, c + 8, 1, 0, 0, 0, SOLID));
        out.add(new Part(0, -0.5f, -6.5f, 22, 0.5f, -5.5f, c + 8, 1, 0, 0, 0, SOLID));
        return out;
    }

    /** A point of a part in model pixels, after its turn about its pivot. */
    private static double[] place(Part p, float x, float y, float z) {
        double cp = Math.cos(p.pitch), sp = Math.sin(p.pitch);
        // pitch about the side axis (z): +pitch swings a point below the pivot forward
        double x1 = x * cp - y * sp, y1 = x * sp + y * cp, y2 = y1, z2 = z;
        if (p.kind == WING) {
            // a wing's beat about the long axis (x): the farther along the wing, the higher its tip goes
            double r = Math.abs(p.roll);
            y2 = y1 * Math.cos(r) + Math.abs(z) * Math.sin(r);
            z2 = z * Math.cos(r) - Math.signum(z) * y1 * Math.sin(r);
        }
        return new double[]{p.px + x1, p.py + y2, p.pz + z2};
    }

    private static void carriage(PoseStack.Pose pose, Vec3 eye, StrangerEntity e, float t, Phase ph, float partial) {
        Vec3[] fr = frame(e, partial);
        float u = ph.u;
        Vec3 at = path(fr, u).add(0, ph.rise, 0);
        // heading: along the path, even while it waits at either end (so it faces where it will go, or went)
        float uh = Mth.clamp(u, 0.02f, 0.98f);
        Vec3 ahead = path(fr, uh + 0.02f);
        Vec3 behind = path(fr, uh - 0.02f);
        Vec3 d = ahead.subtract(behind);
        if (d.lengthSqr() < 1e-8) d = fr[1];
        d = d.normalize();
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? fr[2] : side.normalize();
        Vec3 up = side.cross(d).normalize();
        // banked into its turns, as a bird leans
        Vec3 turn = ahead.subtract(at).normalize().subtract(at.subtract(behind).normalize());
        double bank = Mth.clamp(turn.dot(side) * 6, -0.3, 0.3);
        Vec3 up2 = up.scale(Math.cos(bank)).add(side.scale(Math.sin(bank)));
        Vec3 side2 = d.cross(up2).normalize().scale(-1);
        // grown out of nothing over his hand with a soft swing past full size; fading into motes at the end
        float grow = ph.grow, alpha = ph.alpha;
        double s = PX * grow;
        Vec3 o = at.subtract(eye).add(0, 0.06 * Math.sin(t * 0.14), 0);
        Vec3 ax = d.scale(s), ay = up2.scale(s), az = side2.scale(s);

        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        List<Part> parts = model(t);
        for (int pass = 0; pass < 3; pass++) {
            RenderType type = pass == SOLID ? FILL : pass == WING ? FEATHER : WHEEL;
            VertexConsumer vc = buffers.getBuffer(type);
            for (Part p : parts) {
                if (pass == SOLID || p.kind == pass) box(vc, pose, p, o, ax, ay, az, alpha * 0.32f, pass);
            }
            buffers.endBatch(type);
        }
        // the bright edges of every box
        VertexConsumer lines = buffers.getBuffer(WitchRenderTypes.GLOW);
        for (Part p : parts) if (p.kind != WING) edges(lines, pose, p, o, ax, ay, az, alpha * 0.6f, s * 0.55);
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    private static Vec3 world(double[] m, Vec3 o, Vec3 ax, Vec3 ay, Vec3 az) {
        return o.add(ax.scale(m[0])).add(ay.scale(m[1])).add(az.scale(m[2]));
    }

    /**
     * The faces of one box. In the fill pass every face of a solid box, and the thin faces of wings and wheels, take
     * the golden fill at one texel a pixel; in the wing and wheel passes their broad faces take the feather and the
     * wheel pictures.
     */
    private static void box(VertexConsumer vc, PoseStack.Pose pose, Part p, Vec3 o, Vec3 ax, Vec3 ay, Vec3 az, float a, int pass) {
        float[] xs = {p.x0, p.x1}, ys = {p.y0, p.y1}, zs = {p.z0, p.z1};
        // the six faces as (fixed axis, its side): 0 x, 1 y, 2 z
        for (int axis = 0; axis < 3; axis++) for (int sgn = 0; sgn < 2; sgn++) {
            boolean broad = p.kind == WING && axis == 1 || p.kind == RIM && axis == 2;
            if (pass == SOLID && broad) continue;
            if (pass != SOLID && !broad) continue;
            float[][] c = new float[4][];
            float[][] uv = new float[4][];
            for (int k = 0; k < 4; k++) {
                int i = k == 1 || k == 2 ? 1 : 0, j = k >= 2 ? 1 : 0;
                float x, y, z, cu, cv;
                if (axis == 0) { x = xs[sgn]; y = ys[i]; z = zs[j]; cu = z - p.z0; cv = y - p.y0; }
                else if (axis == 1) { y = ys[sgn]; x = xs[i]; z = zs[j]; cu = x - p.x0; cv = z - p.z0; }
                else { z = zs[sgn]; x = xs[i]; y = ys[j]; cu = x - p.x0; cv = p.y1 - y; }
                c[k] = new float[]{x, y, z};
                if (pass == WING) uv[k] = new float[]{cu / 16f, Math.abs(z) / 24f};
                else if (pass == RIM) uv[k] = new float[]{(cu + 2) / 16f, (cv + 2) / 16f};
                else uv[k] = new float[]{cu / 16f, cv / 16f};
            }
            for (int k = 0; k < 4; k++) {
                Vec3 w = world(place(p, c[k][0], c[k][1], c[k][2]), o, ax, ay, az);
                vc.addVertex(pose, (float) w.x, (float) w.y, (float) w.z).setUv(uv[k][0], uv[k][1])
                        .setColor(255, 255, 255, Math.round(Mth.clamp(a, 0, 1) * 255));
            }
        }
    }

    /** The twelve edges of a box as thin bright lines turned to the eye. */
    private static void edges(VertexConsumer vc, PoseStack.Pose pose, Part p, Vec3 o, Vec3 ax, Vec3 ay, Vec3 az, float a, double width) {
        float[] xs = {p.x0, p.x1}, ys = {p.y0, p.y1}, zs = {p.z0, p.z1};
        Vec3[] corner = new Vec3[8];
        for (int n = 0; n < 8; n++) corner[n] = world(place(p, xs[n & 1], ys[n >> 1 & 1], zs[n >> 2 & 1]), o, ax, ay, az);
        int al = Math.round(Mth.clamp(a, 0, 1) * 235);
        for (int n = 0; n < 8; n++) for (int bit = 1; bit <= 4; bit <<= 1) {
            if ((n & bit) != 0) continue;
            Vec3 s = corner[n], e = corner[n | bit];
            Vec3 w = e.subtract(s).cross(s.add(e).scale(0.5)).normalize().scale(width / 2);
            if (Double.isNaN(w.x)) continue;
            line(vc, pose, s.add(w), al);
            line(vc, pose, s.subtract(w), al);
            line(vc, pose, e.subtract(w), al);
            line(vc, pose, e.add(w), al);
        }
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, int a) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 240, 185, a);
    }

    // ------------------------------------------------------------------------------------------------ the spring

    private static final double CELL = 0.25;

    /**
     * The spring in vanilla water: a pool of quarter-block cells that wells out round the spot, rings of brighter
     * cells going out across the cobbles, and a column of water a quarter block thick that rises, swings past its
     * height, stands and sinks, under a wider head of water.
     */
    private static void spring(PoseStack.Pose pose, Vec3 eye, Vec3 p, float s) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite still = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        TextureAtlasSprite flow = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_flow"));
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WATER);
        float out = 1 - StrangerRenderer.smooth((s - 40) / 10);
        double pool = 0.85 * StrangerRenderer.spring((s - 2) / 14) * out;
        // snap the pool to a grid of cells round the spot, as blocks are
        double gx = Math.floor(p.x / CELL) * CELL, gz = Math.floor(p.z / CELL) * CELL;
        double y = p.y + 0.02;
        int reach = 7;
        for (int i = -reach; i <= reach; i++) for (int j = -reach; j <= reach; j++) {
            double cx = gx + i * CELL, cz = gz + j * CELL;
            double d = Math.hypot(cx + CELL / 2 - p.x, cz + CELL / 2 - p.z);
            int rgb = 0x6FB4FF;
            float a = 0;
            if (d < pool) a = 0.8f;
            // rings: bright cells on a band that moves out, one after another
            for (int k = 0; k < 3; k++) {
                float ra = (s - 6 - 9 * k) / 20;
                if (ra < 0 || ra > 1) continue;
                double rr = 0.3 + 1.4 * (1 - (1 - ra) * (1 - ra));
                if (Math.abs(d - rr) < CELL * 0.6) {
                    a = Math.max(a, (1 - ra) * 0.7f * out);
                    rgb = 0x9FD8FF;
                }
            }
            if (a <= 0.01f) continue;
            // each cell shows its own quarter of the water texture, so the pool reads at one texel a pixel
            float u0 = ((i & 3) * 4) / 16f, v0 = ((j & 3) * 4) / 16f;
            Vec3 c = new Vec3(cx, y + (rgb == 0x9FD8FF ? 0.006 : 0), cz).subtract(eye);
            flat(vc, pose, c, CELL, still, u0, v0, rgb, a);
        }
        float jet = jet(s);
        if (jet > 0.01f) {
            double h = 1.1 * jet, w = CELL / 2;
            Vec3 base = new Vec3(p.x, y, p.z).subtract(eye);
            column(vc, pose, base, w, h, flow, still, 0x8CC8FF, 0.85f);
            // the head of water at the top, wider, bobbing a little
            double bob = 0.04 * Math.sin(s * 0.5);
            column(vc, pose, base.add(0, h - 0.12 + bob, 0), w * 1.75, 0.18, flow, still, 0xBFE4FF, 0.8f * jet);
        }
        buffers.endBatch(WATER);
    }

    private static void flat(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, double size, TextureAtlasSprite sp,
                             float u0, float v0, int rgb, float a) {
        float u1 = u0 + 0.25f, v1 = v0 + 0.25f;
        water(vc, pose, c, sp, u0, v0, rgb, a, 1);
        water(vc, pose, c.add(0, 0, size), sp, u0, v1, rgb, a, 1);
        water(vc, pose, c.add(size, 0, size), sp, u1, v1, rgb, a, 1);
        water(vc, pose, c.add(size, 0, 0), sp, u1, v0, rgb, a, 1);
    }

    /** A box of water w half-wide and h tall standing on base: flowing water down its sides, still water on top. */
    private static void column(VertexConsumer vc, PoseStack.Pose pose, Vec3 base, double w, double h, TextureAtlasSprite side,
                               TextureAtlasSprite top, int rgb, float a) {
        float uw = (float) Math.min(1, w * 2), vh = (float) Math.min(1, h);
        double[][] c = {{-w, -w}, {w, -w}, {w, w}, {-w, w}};
        for (int k = 0; k < 4; k++) {
            double[] p0 = c[k], p1 = c[(k + 1) & 3];
            water(vc, pose, base.add(p0[0], 0, p0[1]), side, 0, vh, rgb, a, 0);
            water(vc, pose, base.add(p0[0], h, p0[1]), side, 0, 0, rgb, a, 0);
            water(vc, pose, base.add(p1[0], h, p1[1]), side, uw, 0, rgb, a, 0);
            water(vc, pose, base.add(p1[0], 0, p1[1]), side, uw, vh, rgb, a, 0);
        }
        Vec3 t = base.add(0, h, 0);
        water(vc, pose, t.add(-w, 0, -w), top, 0, 0, rgb, a, 1);
        water(vc, pose, t.add(-w, 0, w), top, 0, uw, rgb, a, 1);
        water(vc, pose, t.add(w, 0, w), top, uw, uw, rgb, a, 1);
        water(vc, pose, t.add(w, 0, -w), top, uw, 0, rgb, a, 1);
    }

    private static void water(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, TextureAtlasSprite sp, float u, float v,
                              int rgb, float a, int ny) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(Mth.clamp(a, 0, 1) * 255))
                .setUv(sp.getU(u), sp.getV(v)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0, ny, 1 - ny);
    }
}
