package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The heel seal's wake: while it drives a witch through the air, each foot draws a ribbon of green light behind it,
 * a few thin bright strands that spread a little as they fade, with sparks scattered along them, the look of the
 * sylph shoes' push in the anime. When the heels click, a burst of green light flares from the soles.
 */
public final class FlightTrail {
    private FlightTrail() {}

    /** Ticks a point of the wake lasts, and the most points one foot keeps. */
    private static final int LIFE = 16, MAX = 40;
    /** The wake: green halo, bright core, sparks. */
    private static final int HALO = 0x1EFF2E, CORE = 0x8CFF6E, SPARK = 0x7CFF5A;

    private record Point(Vec3 at, int born) {}

    private static final class Wake {
        final ArrayDeque<Point>[] feet = new ArrayDeque[] {new ArrayDeque<Point>(), new ArrayDeque<Point>()};
        int burstAt = -100;
    }

    private static final Map<Player, Wake> WAKES = new WeakHashMap<>();
    private static int clock;

    /** The heels clicked for a takeoff: green light bursts from the soles. */
    public static void burst(Player p) {
        WAKES.computeIfAbsent(p, k -> new Wake()).burstAt = clock;
    }

    private static Vec3 foot(Player p, int side, float pt) {
        double yaw = Math.toRadians(p.yBodyRotO + (p.yBodyRot - p.yBodyRotO) * pt);
        double rx = Math.cos(yaw) * 0.12 * side, rz = Math.sin(yaw) * 0.12 * side;
        Vec3 at = p.getPosition(pt);
        return new Vec3(at.x + rx, at.y + 0.08, at.z + rz);
    }

    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        for (Player p : mc.level.players()) {
            boolean driving = SpellFxClient.soaring(p) && !SpellFxClient.soarHover(p)
                    && Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) + Math.abs(p.getY() - p.yo) * 0.5 > 0.12;
            Wake w = WAKES.get(p);
            if (driving && w == null) WAKES.put(p, w = new Wake());
            if (w == null) continue;
            for (int side = 0; side < 2; side++) {
                ArrayDeque<Point> q = w.feet[side];
                while (!q.isEmpty() && clock - q.peekFirst().born() > LIFE) q.pollFirst();
                if (driving) {
                    q.addLast(new Point(foot(p, side == 0 ? -1 : 1, 1), clock));
                    while (q.size() > MAX) q.pollFirst();
                }
            }
        }
        WAKES.entrySet().removeIf(en -> en.getValue().feet[0].isEmpty() && en.getValue().feet[1].isEmpty() && clock - en.getValue().burstAt > 20);
    }

    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || WAKES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera cam = e.getCamera();
        Vec3 eye = cam.getPosition();
        Matrix4f m = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WitchRenderTypes.GLOW);
        float now = clock + pt;
        for (Map.Entry<Player, Wake> en : WAKES.entrySet()) {
            Player p = en.getKey();
            Wake w = en.getValue();
            for (int side = 0; side < 2; side++) {
                ArrayDeque<Point> q = w.feet[side];
                if (q.size() < 2) continue;
                Point[] pts = q.toArray(new Point[0]);
                // the newest point follows the foot between ticks, so the wake never lags behind the shoe
                boolean live = SpellFxClient.soaring(p) && now - pts[pts.length - 1].born() < 2;
                Vec3 head = live ? foot(p, side == 0 ? -1 : 1, pt) : pts[pts.length - 1].at();
                wake(vc, m, eye, pts, head, now, side);
            }
            float b = (now - w.burstAt) / 9f;
            if (b >= 0 && b < 1) burst(vc, m, eye, p.getPosition(pt).add(0, 0.05, 0), b);
        }
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    /** Three strands for one foot, each a ribbon facing the eye, spreading apart and fading toward the tail. */
    private static void wake(VertexConsumer vc, Matrix4f m, Vec3 eye, Point[] pts, Vec3 head, float now, int side) {
        int n = pts.length;
        for (int strand = 0; strand < 3; strand++) {
            double lane = (strand - 1) * 0.055;
            for (int i = 1; i < n; i++) {
                Vec3 a = i == 1 ? pts[0].at() : pts[i - 1].at();
                Vec3 b = i == n - 1 ? head : pts[i].at();
                float ageA = (now - pts[i - 1].born()) / LIFE, ageB = (now - pts[i].born()) / LIFE;
                if (ageA >= 1) continue;
                Vec3 dir = b.subtract(a);
                if (dir.lengthSqr() < 1e-6) continue;
                Vec3 across = dir.cross(a.subtract(eye)).normalize();
                // older light spreads out: the strands part as the wake drifts
                // and sway a little, a slow curl along the wake rather than a ruled line
                double curlA = Math.sin(pts[i - 1].born() * 0.35 + strand * 2.1) * 0.06 * ageA, curlB = Math.sin(pts[i].born() * 0.35 + strand * 2.1) * 0.06 * ageB;
                Vec3 offA = across.scale(lane * (1 + ageA * 3.5) + curlA), offB = across.scale(lane * (1 + ageB * 3.5) + curlB);
                float fa = fade(ageA), fb = fade(ageB);
                ribbon(vc, m, eye, a.add(offA), b.add(offB), across, 0.16f * (1 - ageA * 0.4f), 0.16f * (1 - ageB * 0.4f), HALO, 0.32f * fa, 0.32f * fb);
                ribbon(vc, m, eye, a.add(offA), b.add(offB), across, 0.05f, 0.05f, HALO, 0.55f * fa, 0.55f * fb);
                ribbon(vc, m, eye, a.add(offA), b.add(offB), across, 0.022f, 0.022f, CORE, 0.95f * fa, 0.95f * fb);
                // sparks: a few points along the wake, set by where they are so they keep still as it drifts
                int seed = (pts[i].born() * 7 + strand * 13 + side * 29) & 31;
                if (seed < 3 && ageB < 0.85f) {
                    Vec3 s = b.add(offB.scale(2.2)).add(0, (seed - 1) * 0.04 + ageB * 0.15, 0);
                    spark(vc, m, eye, s, across, 0.035f * (1 - ageB), SPARK, 0.9f * fb);
                }
            }
        }
    }

    private static float fade(float age) {
        float t = Math.max(0, 1 - age);
        return t * t * (3 - 2 * t);
    }

    /** Green light flaring out of the soles: a ring spreading round the feet and fading as it goes. */
    private static void burst(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 c, float t) {
        float grow = 1 - (1 - t) * (1 - t);
        double r = 0.3 + 1.6 * grow;
        float a = (1 - t) * (t < 0.1f ? t / 0.1f : 1);
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
            Vec3 out0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            quadFlat(vc, m, eye, p0, p1, out0, 0.14 * (1 - t) + 0.03, HALO, 0.5f * a);
            quadFlat(vc, m, eye, p0, p1, out0, 0.035, CORE, 0.95f * a);
        }
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 a, Vec3 b, Vec3 across, float wa, float wb,
                               int rgb, float alphaA, float alphaB) {
        Vec3 da = across.scale(wa / 2), db = across.scale(wb / 2);
        vertex(vc, m, eye, a.subtract(da), rgb, alphaA);
        vertex(vc, m, eye, a.add(da), rgb, alphaA);
        vertex(vc, m, eye, b.add(db), rgb, alphaB);
        vertex(vc, m, eye, b.subtract(db), rgb, alphaB);
    }

    private static void spark(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 c, Vec3 across, float size, int rgb, float alpha) {
        Vec3 up = across.cross(c.subtract(eye)).normalize().scale(size);
        Vec3 side = across.scale(size);
        vertex(vc, m, eye, c.subtract(side), rgb, alpha);
        vertex(vc, m, eye, c.add(up), rgb, alpha);
        vertex(vc, m, eye, c.add(side), rgb, alpha);
        vertex(vc, m, eye, c.subtract(up), rgb, alpha);
    }

    private static void quadFlat(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 p0, Vec3 p1, Vec3 out, double w, int rgb, float alpha) {
        Vec3 o = out.scale(w / 2);
        vertex(vc, m, eye, p0.subtract(o), rgb, alpha);
        vertex(vc, m, eye, p0.add(o), rgb, alpha);
        vertex(vc, m, eye, p1.add(o), rgb, alpha);
        vertex(vc, m, eye, p1.subtract(o), rgb, alpha);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 p, int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        vc.addVertex(m, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a);
    }
}
