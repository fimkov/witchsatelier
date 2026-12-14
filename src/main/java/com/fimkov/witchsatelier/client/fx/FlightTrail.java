package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The heel seal's push, as the anime draws the sylph shoes: each time the heel seal throws its witch forward (the
 * takeoff, setting off from slow, a sharp turn), dashed rings of green light burst round her feet and a sheaf of many
 * short, thin neon dashes streams from her heels along the way she is thrown. No dash joins the next and none is
 * ruled straight: each wavers a little. They stay where they were drawn, sweep aside and curl as the wind they ride
 * spreads, and thin out into dots as they fade. While she only cruises, hovers or lands nothing is drawn: the light
 * is the push's alone.
 */
public final class FlightTrail {
    private FlightTrail() {}

    /** Ticks one push keeps drawing, ticks a dash lasts, lanes in a sheaf. */
    private static final int PUSH = 9, LIFE = 22, STRANDS = 26;
    /** Near-white core, neon green body round it, green bloom. */
    private static final int CORE = 0xEEFFE0, BODY = 0x52FF48, BLOOM = 0x4CFF14;
    private static final int PASSES = 3;

    /** A point the heels passed while a push drew: where, when, and the way she went. */
    private record Point(Vec3 at, float born, Vec3 dir) {}

    private static final class Wake {
        final List<List<Point>> sheaves = new ArrayList<>();
        final List<Integer> seeds = new ArrayList<>();
        final List<Boolean> heavy = new ArrayList<>();
        int heavyUntil = -100;
        List<Point> drawing;
        int pushAt = -100, ringsAt = -100;
        Vec3 ringsAtPos = Vec3.ZERO, ringsDir = new Vec3(0, 0, 1);
        Vec3 lastVel = Vec3.ZERO;
        int seed;
    }

    private static final Map<Player, Wake> WAKES = new WeakHashMap<>();
    private static int clock;

    /** The heel seal threw her (the heels clicked for a takeoff): rings burst and the dashes start. */
    public static void burst(Player p) {
        push(WAKES.computeIfAbsent(p, k -> new Wake()), p);
    }

    /** The heel seal's full push on the sprint key: a bigger burst, and a thick sheaf while it throws her. */
    public static void dash(Player p) {
        Wake w = WAKES.computeIfAbsent(p, k -> new Wake());
        w.pushAt = -100;
        w.heavyUntil = clock + 14;
        w.drawing = null;
        push(w, p);
    }

    private static void push(Wake w, Player p) {
        if (clock - w.pushAt < 4) return;
        w.pushAt = clock;
        w.ringsAt = clock;
        w.ringsAtPos = p.position().add(0, 0.15, 0);
        Vec3 v = p.getDeltaMovement();
        w.ringsDir = v.lengthSqr() > 1e-4 ? v.normalize() : new Vec3(0, 1, 0);
        sheaf(w);
        com.fimkov.witchsatelier.client.SoleSeals.flashHeels(p);
    }

    /** A new sheaf of streaks, carrying on from the end of the last so the stream has no seam. */
    private static void sheaf(Wake w) {
        List<Point> next = new ArrayList<>();
        if (w.drawing != null && !w.drawing.isEmpty()) next.add(w.drawing.get(w.drawing.size() - 1));
        w.drawing = next;
        w.sheaves.add(next);
        w.seeds.add(++w.seed);
        w.heavy.add(clock < w.heavyUntil);
    }

    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        for (Player p : mc.level.players()) {
            boolean driving = SpellFxClient.soaring(p) && !SpellFxClient.soarHover(p);
            Wake w = WAKES.get(p);
            Vec3 vel = p.position().subtract(p.xo, p.yo, p.zo);
            if (driving) {
                if (w == null) WAKES.put(p, w = new Wake());
                // a witch watched from afar shot on by her heels: her push, seen by the jump in her speed (the local
                // witch's own push calls dash)
                double gain = vel.length() - w.lastVel.length();
                if (gain > 0.45 && p != Minecraft.getInstance().player && clock >= w.heavyUntil) dash(p);
            }
            if (w == null) continue;
            w.lastVel = vel;
            // streaks only while a push throws her: cruising, hovering, rising, sinking or landing draw nothing
            boolean pushed = clock < w.heavyUntil;
            if (w.drawing != null) {
                if (pushed && vel.lengthSqr() > 1e-4) {
                    // two points a tick, so each dash can be short
                    Vec3 from = new Vec3(p.xo, p.yo + 0.12, p.zo), to = p.position().add(0, 0.12, 0);
                    w.drawing.add(new Point(from.lerp(to, 0.5), clock - 0.5f, vel.normalize()));
                    w.drawing.add(new Point(to, clock, vel.normalize()));
                } else w.drawing = null;
            }
            final Wake fw = w;
            for (int i = w.sheaves.size() - 1; i >= 0; i--) {
                List<Point> s = w.sheaves.get(i);
                boolean gone = s.isEmpty() ? fw.drawing != s : clock - s.get(s.size() - 1).born() > LIFE;
                if (gone) { w.sheaves.remove(i); w.seeds.remove(i); w.heavy.remove(i); }
            }
        }
        WAKES.entrySet().removeIf(en -> en.getValue().sheaves.isEmpty() && clock - en.getValue().ringsAt > 20
                && !SpellFxClient.soaring(en.getKey()));
    }

    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || WAKES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        Matrix4f m = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float now = clock + pt;
        // the bloom first, added to what is behind it; then the cores over it, solid enough to read on a bright sky
        for (int pass = 0; pass < PASSES; pass++) {
            var type = pass == 0 ? WitchRenderTypes.GLOW : WitchRenderTypes.VEIL;
            VertexConsumer vc = buffers.getBuffer(type);
            for (Map.Entry<Player, Wake> en : WAKES.entrySet()) {
                Wake w = en.getValue();
                for (int i = 0; i < w.sheaves.size(); i++) {
                    List<Point> s = w.sheaves.get(i);
                    if (s.size() >= 2) sheaf(vc, m, eye, s, now, w.seeds.get(i) * 31 + en.getKey().getId(), pass, w.heavy.get(i));
                }
                float r = (now - w.ringsAt) / 10f;
                if (r >= 0 && r < 1) rings(vc, m, eye, w.ringsAtPos, w.ringsDir, r, pass);
            }
            buffers.endBatch(type);
        }
    }

    /**
     * A sheaf of short separate dashes along one push's path. Each lane runs round the path at its own distance,
     * and is cut into dashes of its own lengths; each dash bows and wavers a little rather than being ruled.
     */
    private static void sheaf(VertexConsumer vc, Matrix4f m, Vec3 eye, List<Point> pts, float now, int seed, int pass, boolean heavy) {
        int n = pts.size();
        // while she cruises the heel seal only whispers: a few faint dashes; the full push throws a thick sheaf
        int strands = heavy ? STRANDS + 14 : 7;
        for (int k = 0; k < strands; k++) {
            double ang = hash(seed, k, 1) * Math.PI * 2, rad = (0.05 + hash(seed, k, 2) * 0.4) * (heavy ? 1.4 : 0.7);
            float h3 = hash(seed, k, 3);
            float width = (0.008f + h3 * h3 * 0.022f) * (heavy ? 1.6f : 0.8f);
            // a lane takes only part of the push, so the sheaf has ragged ends
            float from = hash(seed, k, 4) * 0.4f, to = 1 - hash(seed, k, 5) * 0.35f;
            Vec3 pl = null, pr = null;
            float pa = 0;
            int dash = -1;
            for (int i = 0; i < n; i++) {
                Point p = pts.get(i);
                float u = i / (float) (n - 1);
                float age = Math.max(0, (now - p.born()) / LIFE);
                // dashes two to four points long with a gap after each, set by the lane, so they keep still
                double len = 2.0 + hash(seed, k, 6) * 2.5, run = (i + k * 3) / len;
                int slot = (int) Math.floor(run);
                float keep = hash(seed, k * 97 + slot, 7);
                boolean on = u >= from && u <= to && age < 1 && keep > 0.38f + age * 0.35f;
                if (!on) { pl = null; continue; }
                if (slot != dash) { pl = null; dash = slot; }
                Vec3 dir = p.dir();
                Vec3 side = dir.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
                side = side.normalize();
                Vec3 up = side.cross(dir).normalize();
                // the lane round the path, swept aside and curling one way as the wind it rides spreads,
                // and wavering a little point to point
                double sweep = age * age * 1.2, curl = ang + age * 1.8;
                double rr = rad * (1 + age * 1.6) + (hash(seed, k * 131 + i, 8) - 0.5) * 0.06;
                Vec3 c = p.at().add(side.scale(Math.cos(curl) * rr + sweep * 0.6)).add(up.scale(Math.sin(curl) * rr + sweep * 0.3));
                // streaks passing by the eye fade out, rather than swelling over the whole view
                double d = c.distanceTo(eye);
                float near = (float) Math.max(0, Math.min(1, (d - 1.2) / 2.5));
                float a = (1 - age) * Math.min(1, (u - from) * 10 + 0.2f) * (heavy ? 1 : 0.55f) * near * near;
                Vec3 next = i + 1 < n ? pts.get(i + 1).at() : p.at().add(dir);
                Vec3 across = next.subtract(p.at()).cross(c.subtract(eye));
                across = across.lengthSqr() < 1e-8 ? up : across.normalize();
                // a dash is thickest in its middle and comes to a point at both ends
                float mid = (float) Math.max(0.05, Math.sin(Math.PI * (run - slot)));
                float w = width * (pass == 0 ? 7 : pass == 1 ? 2.4f : 1) * (1 - age * 0.4f) * mid;
                Vec3 hw = across.scale(w / 2);
                Vec3 l = c.subtract(hw), r = c.add(hw);
                int rgb = pass == 0 ? BLOOM : pass == 1 ? BODY : CORE;
                float alpha = pass == 0 ? a * 0.3f : pass == 1 ? a * 0.85f : a;
                if (pl != null) {
                    vertex(vc, m, eye, pl, rgb, pa);
                    vertex(vc, m, eye, pr, rgb, pa);
                    vertex(vc, m, eye, r, rgb, alpha);
                    vertex(vc, m, eye, l, rgb, alpha);
                }
                pl = l;
                pr = r;
                pa = alpha;
            }
        }
    }

    /** Dashed rings of light bursting round her feet, square to the way she is thrown, spreading as they fade. */
    private static void rings(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 c, Vec3 dir, float t, int pass) {
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        float grow = 1 - (1 - t) * (1 - t) * (1 - t);
        float fade = (1 - t) * Math.min(1, t * 10);
        for (int ring = 0; ring < 3; ring++) {
            double r = (0.35 + ring * 0.28) * (0.6 + grow * 1.2);
            Vec3 at = c.subtract(dir.scale(ring * 0.25 * grow));
            int seg = 48;
            for (int i = 0; i < seg; i++) {
                // dashes: a long arc, then a gap, turning a little each ring
                if (((i + ring * 5) % 12) >= 8 + ring) continue;
                double a0 = i * Math.PI * 2 / seg + ring * 0.6 + t * (ring % 2 == 0 ? 0.8 : -0.8), a1 = a0 + Math.PI * 2 / seg;
                Vec3 p0 = at.add(side.scale(Math.cos(a0) * r)).add(up.scale(Math.sin(a0) * r));
                Vec3 p1 = at.add(side.scale(Math.cos(a1) * r)).add(up.scale(Math.sin(a1) * r));
                Vec3 across = p1.subtract(p0).cross(p0.subtract(eye)).normalize();
                double w = (pass == 0 ? 0.22 : pass == 1 ? 0.06 : 0.022) * (1 - ring * 0.2);
                Vec3 o = across.scale(w / 2);
                int rgb = pass == 0 ? BLOOM : pass == 1 ? BODY : CORE;
                float a = (pass == 0 ? 0.45f : pass == 1 ? 0.85f : 1f) * fade * (1 - ring * 0.2f);
                vertex(vc, m, eye, p0.subtract(o), rgb, a);
                vertex(vc, m, eye, p0.add(o), rgb, a);
                vertex(vc, m, eye, p1.add(o), rgb, a);
                vertex(vc, m, eye, p1.subtract(o), rgb, a);
            }
        }
    }

    private static float hash(int seed, int k, int salt) {
        int h = seed * 0x9E3779B1 + k * 0x85EBCA77 + salt * 0xC2B2AE3D;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535f;
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 p, int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        vc.addVertex(m, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a);
    }
}
