package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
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
    private static final int BRAKE_LIFE = 10;

    /** A point the heels passed while a push drew: where, when, and the way she went. */
    private record Point(Vec3 at, float born, Vec3 dir, float ground) {}

    private record BrakeJet(Vec3 at, Vec3 dir, double speed, double strength, float ground, int born, int seed) {
        List<Point> path(float now) {
            double elapsed = Math.max(0, now - born);
            double grow = 1 - Math.exp(-elapsed * 0.65);
            // The jet starts with the player's old world speed, then the air slows the exhaust.
            double carried = speed * (1 - Math.pow(0.84, elapsed)) / 0.16;
            double head = carried + 0.55 + grow * (1.7 + 2.2 * strength);
            double tail = Math.max(0, carried - 2.5 * grow);
            float when = now - (float) elapsed * LIFE / BRAKE_LIFE;
            List<Point> points = new ArrayList<>(13);
            for (int i = 0; i <= 12; i++) {
                double distance = tail + (head - tail) * i / 12;
                points.add(new Point(at.add(dir.scale(distance)), when, dir, ground));
            }
            return points;
        }
    }

    /** The top of the ground within a few blocks under {@code at}, or NaN over a drop. */
    private static float groundUnder(Vec3 at) {
        var level = Minecraft.getInstance().level;
        if (level == null) return Float.NaN;
        var hit = level.clip(new net.minecraft.world.level.ClipContext(at.add(0, 0.3, 0), at.add(0, -3.5, 0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? Float.NaN : (float) hit.getLocation().y;
    }

    private static float lerpGround(float a, float b, double t) {
        if (Float.isNaN(a)) return b;
        if (Float.isNaN(b)) return a;
        return (float) (a + (b - a) * t);
    }

    private static final class Wake {
        final List<List<Point>> sheaves = new ArrayList<>();
        final List<Integer> seeds = new ArrayList<>();
        final List<Boolean> heavy = new ArrayList<>();
        final List<BrakeJet> brakeJets = new ArrayList<>();
        int heavyUntil = -100;
        List<Point> drawing;
        int pushAt = -100, ringsAt = -100;
        Vec3 ringsAtPos = Vec3.ZERO, ringsDir = new Vec3(0, 0, 1);
        Vec3 lastVel = Vec3.ZERO;
        Vec3 soleOffset = Vec3.ZERO;
        int soleTick = -100;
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

    /** Foot position from the actual leg pose, stored relative to the player for the next client tick. */
    public static void captureSoles(Player p, Vec3 cameraRelative, float partialTick) {
        Wake w = WAKES.computeIfAbsent(p, k -> new Wake());
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        w.soleOffset = cameraRelative.add(eye).subtract(p.getPosition(partialTick));
        w.soleTick = p.tickCount;
    }

    /** The same green wind as a push, ejected along the old velocity so the recoil slows the player. */
    public static void brake(Player p, Vec3 velocity, double impulse, boolean first) {
        Wake w = WAKES.computeIfAbsent(p, k -> new Wake());
        Vec3 dir = velocity.normalize();
        Vec3 offset = p.tickCount - w.soleTick <= 4 ? w.soleOffset : new Vec3(0, 0.12, 0);
        Vec3 at = p.position().add(offset).add(dir.scale(0.10));
        double strength = Math.min(1, impulse / 0.35);
        w.brakeJets.add(new BrakeJet(at, dir, velocity.length(), strength, groundUnder(at), clock, ++w.seed));
        if (first) {
            w.heavyUntil = clock;
            w.drawing = null;
            w.ringsAt = clock;
            w.ringsAtPos = at;
            w.ringsDir = dir.scale(-1);
            com.fimkov.witchsatelier.client.SoleSeals.flashHeels(p);
        }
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
                    w.drawing.add(new Point(from.lerp(to, 0.5), clock - 0.5f, vel.normalize(), groundUnder(from.lerp(to, 0.5))));
                    w.drawing.add(new Point(to, clock, vel.normalize(), groundUnder(to)));
                } else w.drawing = null;
            }
            w.brakeJets.removeIf(jet -> clock - jet.born() >= BRAKE_LIFE);
            final Wake fw = w;
            for (int i = w.sheaves.size() - 1; i >= 0; i--) {
                List<Point> s = w.sheaves.get(i);
                boolean gone = s.isEmpty() ? fw.drawing != s : clock - s.get(s.size() - 1).born() > LIFE;
                if (gone) { w.sheaves.remove(i); w.seeds.remove(i); w.heavy.remove(i); }
            }
        }
        WAKES.entrySet().removeIf(en -> en.getValue().sheaves.isEmpty() && en.getValue().brakeJets.isEmpty()
                && clock - en.getValue().ringsAt > 20 && !SpellFxClient.soaring(en.getKey()));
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
            var type = pass == 0 ? WitchRenderTypes.GLOW_LIT : WitchRenderTypes.VEIL_LIT;
            VertexConsumer vc = buffers.getBuffer(type);
            for (Map.Entry<Player, Wake> en : WAKES.entrySet()) {
                Wake w = en.getValue();
                for (int i = 0; i < w.sheaves.size(); i++) {
                    List<Point> s = w.sheaves.get(i);
                    if (s.size() >= 2) sheaf(vc, m, eye, s, now, w.seeds.get(i) * 31 + en.getKey().getId(), pass, w.heavy.get(i));
                }
                for (BrakeJet jet : w.brakeJets)
                    sheaf(vc, m, eye, jet.path(now), now, jet.seed() * 31 + en.getKey().getId(), pass, true);
                float r = (now - w.ringsAt) / 10f;
                if (r >= 0 && r < 1) rings(vc, m, eye, w.ringsAtPos, w.ringsDir, r, pass);
            }
            buffers.endBatch(type);
        }
    }

    /**
     * A sheaf of long thin arcs of light along one push's path, as the anime draws the push: a dozen lanes round the
     * path, each broken here and there, curling one way and parting as they fade. The glow round each fades softly
     * to nothing at its edges, so it reads as light rather than as a flat band.
     */
    private static void sheaf(VertexConsumer vc, Matrix4f m, Vec3 eye, List<Point> raw, float now, int seed, int pass, boolean heavy) {
        List<Point> pts = smooth(raw);
        int n = pts.size();
        int strands = heavy ? 12 : 5;
        for (int k = 0; k < strands; k++) {
            double ang = hash(seed, k, 1) * Math.PI * 2, rad = (0.08 + hash(seed, k, 2) * 0.35) * (heavy ? 1.2 : 0.7);
            float h3 = hash(seed, k, 3);
            float width = (0.012f + h3 * h3 * 0.02f) * (heavy ? 1.3f : 0.8f);
            float from = hash(seed, k, 4) * 0.3f, to = 1 - hash(seed, k, 5) * 0.25f;
            Vec3 pl = null, pc = null, pr = null;
            float pa = 0;
            int dash = -1;
            for (int i = 0; i < n; i++) {
                Point p = pts.get(i);
                float u = i / (float) (n - 1);
                float age = Math.max(0, (now - p.born()) / LIFE);
                // long arcs with a short break now and then, more breaks as they fade
                double len = 10 + hash(seed, k, 6) * 10, run = (i + k * 7) / len;
                int slot = (int) Math.floor(run);
                double inRun = run - slot;
                boolean on = u >= from && u <= to && age < 1 && inRun > 0.12 + age * 0.3 && hash(seed, k * 97 + slot, 7) > 0.15;
                if (!on) { pl = null; continue; }
                if (slot != dash) { pl = null; dash = slot; }
                Vec3 dir = p.dir();
                Vec3 side = dir.cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
                side = side.normalize();
                Vec3 up = side.cross(dir).normalize();
                double sweep = age * age * 0.9, curl = ang + age * 1.5;
                double rr = rad * (1 + age * 1.4);
                Vec3 c = p.at().add(side.scale(Math.cos(curl) * rr + sweep * 0.5)).add(up.scale(Math.sin(curl) * rr + sweep * 0.25));
                // over ground close below, the lines meet it and run out over it as a wave: flattened onto the top,
                // spreading away from her path as they fade, never sunk into the blocks
                if (!Float.isNaN(p.ground())) {
                    double top = p.ground() + 0.05;
                    double close = Math.max(0, Math.min(1, 1 - (p.at().y - top) / 1.3));
                    double out = Math.cos(curl) >= 0 ? 1 : -1;
                    double spread = close * (age * 1.8 + 0.15);
                    c = c.add(side.scale(out * spread));
                    double y = c.y + (top - c.y) * close * Math.min(1, age * 1.6);
                    if (y < top) {
                        // what would have gone under is pushed out along the top instead
                        c = c.add(side.scale(out * (top - y) * 1.4));
                        y = top;
                    }
                    c = new Vec3(c.x, y, c.z);
                }
                double d = c.distanceTo(eye);
                float near = (float) Math.max(0, Math.min(1, (d - 1.2) / 2.5));
                // each arc tapers to a point at both ends of its run
                float taper = (float) Math.sin(Math.PI * Math.min(1, Math.max(0, (inRun - 0.12 - age * 0.3) / (0.88 - age * 0.3))));
                float a = (1 - age) * Math.min(1, (u - from) * 10 + 0.2f) * (heavy ? 1 : 0.5f) * near * near;
                Vec3 next = i + 1 < n ? pts.get(i + 1).at() : p.at().add(dir);
                Vec3 across = next.subtract(p.at()).cross(c.subtract(eye));
                across = across.lengthSqr() < 1e-8 ? up : across.normalize();
                float w = width * (pass == 0 ? 9 : pass == 1 ? 3 : 1) * (1 - age * 0.3f) * Math.max(0.15f, taper);
                Vec3 hw = across.scale(w / 2);
                Vec3 l = c.subtract(hw), r = c.add(hw);
                int rgb = pass == 0 ? BLOOM : pass == 1 ? BODY : CORE;
                float alpha = (pass == 0 ? 0.35f : pass == 1 ? 0.7f : 1f) * a;
                if (pl != null) {
                    if (pass == 2) {
                        quad(vc, m, eye, pl, pr, r, l, rgb, pa, pa, alpha, alpha);
                    } else {
                        // soft: full at the middle of the line, nothing at its edges
                        quad(vc, m, eye, pl, pc, c, l, rgb, 0, pa, alpha, 0);
                        quad(vc, m, eye, pc, pr, r, c, rgb, pa, 0, 0, alpha);
                    }
                }
                pl = l;
                pc = c;
                pr = r;
                pa = alpha;
            }
        }
    }

    /** The path drawn through its points as a smooth curve, three steps to each stretch. */
    private static List<Point> smooth(List<Point> pts) {
        int n = pts.size();
        if (n < 3) return pts;
        List<Point> out = new ArrayList<>((n - 1) * 3 + 1);
        for (int i = 0; i < n - 1; i++) {
            Point p0 = pts.get(Math.max(0, i - 1)), p1 = pts.get(i), p2 = pts.get(i + 1), p3 = pts.get(Math.min(n - 1, i + 2));
            for (int s = 0; s < 3; s++) {
                double t = s / 3.0;
                Vec3 at = catmull(p0.at(), p1.at(), p2.at(), p3.at(), t);
                Vec3 dir = p1.dir().lerp(p2.dir(), t);
                out.add(new Point(at, p1.born() + (p2.born() - p1.born()) * (float) t, dir.lengthSqr() < 1e-6 ? p1.dir() : dir.normalize(), lerpGround(p1.ground(), p2.ground(), t)));
            }
        }
        out.add(pts.get(n - 1));
        return out;
    }

    private static Vec3 catmull(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t, t3 = t2 * t;
        return p1.scale(2).add(p2.subtract(p0).scale(t)).add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(t2))
                .add(p1.scale(3).subtract(p0).subtract(p2.scale(3)).add(p3).scale(t3)).scale(0.5);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb,
                             float aa, float ab, float ac, float ad) {
        vertex(vc, m, eye, a, rgb, aa);
        vertex(vc, m, eye, b, rgb, ab);
        vertex(vc, m, eye, c, rgb, ac);
        vertex(vc, m, eye, d, rgb, ad);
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
                if (pass == 2) quad(vc, m, eye, p0.subtract(o), p0.add(o), p1.add(o), p1.subtract(o), rgb, a, a, a, a);
                else {
                    quad(vc, m, eye, p0.subtract(o), p0, p1, p1.subtract(o), rgb, 0, a, a, 0);
                    quad(vc, m, eye, p0, p0.add(o), p1.add(o), p1, rgb, a, 0, 0, a);
                }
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
