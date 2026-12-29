package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.fx.FallCity.Group;
import com.fimkov.witchsatelier.client.fx.FallCity.Kind;
import com.fimkov.witchsatelier.client.fx.FallCity.Piece;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * How each piece of the city goes. Every place is a function of the time alone, so it is the same at any frame rate. The ground
 * gives a heave as the wave passes under it. What stands on it first sways back a little, hangs, and goes over like a stick stood on
 * its end: hardly at first, then faster and faster, the taller the slower; its upper parts come after the lower ones, tear off and
 * go their own way. The vault jolts, hangs and breaks out in slabs, and some of everything does not fall but rises into the light.
 */
final class FallMotion {
    private FallMotion() {}

    /** A slender thing going over: which way, about which edge, when, how slowly. */
    static final class Lean {
        float dx, dz, px, pz, py, start, slow, most, torn;
    }

    static final class State {
        /** When the wave comes under it, when it gives way for good, and what then becomes of it: 0 it falls, 1 it rises. */
        float comes, breaks;
        boolean rises;
        float ax, ay, az, spin, lift, dx, dz, high;
        Lean lean;
        Group group;
        Piece under;
    }

    static final float WAVE = LabyrinthEnd.WAVE * 20, FALL = LabyrinthEnd.FALL / 20f;
    private static final float G = 8.5f;

    static float comes(float away) {
        return FALL + away / WAVE;
    }

    private static float up(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    static void prepare(FallCity city, List<Piece> all) {
        for (Piece p : all) if (p.kind == Kind.TOWER || p.kind == Kind.HOUSE || p.kind == Kind.ROOF) lean(city, city.groups.get(p.group));
        Lean[] posts = new Lean[city.posts.size()];
        for (int i = 0; i < posts.length; i++) {
            LabyrinthPlan.Post p = city.posts.get(i);
            Lean l = posts[i] = new Lean();
            double n = Math.hypot(p.leanX(), p.leanZ());
            float away = (float) Math.hypot(p.x() - city.face.x(), p.z() - city.face.z());
            l.dx = (float) (p.leanX() / Math.max(n, 1e-4));
            l.dz = (float) (p.leanZ() / Math.max(n, 1e-4));
            boolean seals = city.seals(p);
            if (seals) {
                // back from the side the spell was on, as if it had held it upright
                int side = city.face.side();
                l.dx = side == 0 ? -1 : side == 1 ? 1 : 0;
                l.dz = side == 2 ? -1 : side == 3 ? 1 : 0;
            }
            l.px = p.x() + l.dx * p.thick();
            l.pz = p.z() + l.dz * p.thick();
            l.py = p.from() + 3;
            // the greatest of them go last, and slowest
            l.start = comes(away) + 1.6f + 2.2f * ((i * 0.618f) % 1) + p.thick() * 0.12f;
            l.slow = 1.05f + p.thick() * 0.03f;
            if (seals) {
                // but the spell's is the first of all
                l.start = FALL - 0.5f;
                l.slow = 1.02f;
            }
            l.most = 1.5f;
            l.torn = 0.42f;
        }
        for (Piece p : all) {
            State s = p.state = new State();
            float away = p.away;
            s.comes = comes(away);
            float out = Math.max(away, 1);
            s.dx = (p.x - city.face.x()) / out;
            s.dz = (p.z - city.face.z()) / out;
            float ang = (p.a - 0.5f) * 1.6f, c = Mth.cos(ang), n = Mth.sin(ang);
            Vector3f axis = new Vector3f(s.dz * c - s.dx * n, (p.b - 0.5f) * 0.5f, -s.dx * c - s.dz * n).normalize();
            s.ax = axis.x;
            s.ay = axis.y;
            s.az = axis.z;
            s.spin = 0.10f + 0.22f * p.c;
            switch (p.kind) {
                case GROUND -> {
                    s.breaks = s.comes + 2.7f + 3.4f * p.a;
                    s.rises = p.d < 0.2f;
                }
                case LOOSE -> {
                    s.breaks = s.comes + 0.35f + 1.9f * p.a;
                    s.rises = p.d < 0.45f;
                    s.spin *= 1.6f;
                }
                case VAULT -> {
                    s.breaks = s.comes + 0.9f + 2.3f * p.a;
                    // over their heads it goes up and aside; what comes down does so further out
                    s.rises = p.d < 0.36f;
                    s.spin *= 0.8f;
                }
                case RIM -> {
                    s.lean = new Lean();
                    s.lean.dx = s.dx;
                    s.lean.dz = s.dz;
                    s.lean.px = p.x + s.dx * 3;
                    s.lean.pz = p.z + s.dz * 3;
                    s.lean.py = p.y0;
                    s.lean.start = s.comes + 1.4f + 1.6f * p.a + (2 - p.part) * 0.8f;
                    s.lean.slow = 0.95f;
                    s.lean.most = 1.2f;
                    s.lean.torn = 0.5f;
                    s.breaks = 1e9f;
                }
                case POST -> {
                    s.lean = posts[p.group];
                    s.breaks = 1e9f;
                }
                default -> {
                    s.group = city.groups.get(p.group);
                    s.lean = s.group.lean;
                    s.breaks = 1e9f;
                }
            }
            s.high = p.y + 60 + 95 * p.b;
        }
    }

    private static void lean(FallCity city, Group g) {
        if (g.lean != null) return;
        Lean l = g.lean = new Lean();
        float mx = (g.x0 + g.x1 + 1) / 2f, mz = (g.z0 + g.z1 + 1) / 2f, dx = mx - city.face.x(), dz = mz - city.face.z(), away = (float) Math.hypot(dx, dz);
        long h = (g.x0 * 73856093L ^ g.z0 * 19349663L ^ g.floor * 83492791L) & 0xFFFFFF;
        float a = (h % 1000) / 1000f, b = (h / 1000 % 1000) / 1000f, high = g.top - g.floor;
        float turn = (a - 0.5f) * 1.9f, c = Mth.cos(turn), s = Mth.sin(turn), n = Math.max(away, 1);
        l.dx = (dx * c - dz * s) / n;
        l.dz = (dx * s + dz * c) / n;
        l.start = comes(away) + 0.25f + (g.tower ? 0.5f : 0) + 1.3f * b;
        l.slow = 0.24f + 0.105f * Mth.sqrt(Math.max(4, high));
        l.px = mx + l.dx * (g.x1 - g.x0 + 1) * 0.46f;
        l.pz = mz + l.dz * (g.z1 - g.z0 + 1) * 0.46f;
        l.py = g.floor;
        l.most = 1.75f;
        l.torn = g.tower ? 0.5f : 0.65f;
    }

    /** How far over it is, in radians, so long after it began: back a little, a halt, then over. */
    private static float over(Lean l, float t) {
        float u = t - l.start;
        if (u <= -0.6f) return 0;
        float back = -0.035f * up(u, -0.6f, 0.35f) * (1 - up(u, 0.35f, 1.1f));
        if (u <= 0.2f) return back;
        float k = (u - 0.2f) / l.slow, a = k > 6 ? 99 : 0.03f * ((float) Math.cosh(k) - 1);
        // no faster than something that size can fall
        float hit = (float) (Math.log(2 * 0.75 / 0.03) * l.slow), late = u - 0.2f - hit;
        if (late > 0) a = 0.72f + 0.75f / l.slow * late;
        return back + Math.min(a, l.most + 0.12f * Math.max(0, late));
    }

    /** When it is over that far. */
    static float when(Lean l, float angle) {
        float a = Math.min(angle, 0.7f);
        double k = a / 0.03 + 1;
        return l.start + 0.2f + (float) Math.log(k + Math.sqrt(k * k - 1)) * l.slow;
    }

    /** The heave of the ground under it: down a little before it comes, thrown up, and settling. */
    static float heave(float t, float comes, float size) {
        float u = t - comes;
        float dip = -0.30f * up(u, -0.55f, -0.02f) * (1 - up(u, 0, 0.18f));
        if (u <= 0) return dip * size;
        return size * (dip + 1.45f * (float) Math.exp(-2.1f * u) * Mth.sin(4.4f * u));
    }

    /**
     * Where it is now, as a movement of the city's own frame. False when it is long gone.
     *
     * @param t seconds since the spell went
     * @param held how long the ground under her feet must stay
     */
    static boolean place(Piece p, float t, float eyeX, float eyeZ, float held, Matrix4f out) {
        State s = p.state;
        out.identity();
        if (t < s.comes - 0.7f && (s.lean == null || t < s.lean.start - 0.7f)) return true;
        float h = heave(t, s.comes, p.kind == Kind.RIM || p.kind == Kind.VAULT ? 0.25f : 1);
        switch (p.kind) {
            case GROUND, LOOSE, VAULT -> {
                float breaks = s.breaks;
                float near = (float) Math.hypot(p.x - eyeX, p.z - eyeZ);
                if (p.kind != Kind.VAULT && near < 26) breaks = Math.max(breaks, held + near * 0.02f);
                float u = t - breaks, tilt = 0.05f * h / 1.45f;
                float y = h;
                if (p.kind == Kind.VAULT) {
                    // a jolt first, and it hangs by its edge
                    float j = t - s.comes - 0.15f - 0.5f * p.b;
                    if (j > 0) {
                        float give = 1 - (float) Math.exp(-5 * j) * Mth.cos(9 * j);
                        y -= 0.85f * give;
                        tilt += (0.045f + 0.05f * p.c) * give;
                    }
                }
                float x = 0, z = 0;
                if (u > 0) {
                    float soft = up(u, 0, 1.4f);
                    if (s.rises || p.kind == Kind.VAULT && near < 34) {
                        float far = Math.max(12, s.high - p.y), v = 1.5f + 5.5f * p.d;
                        // drawn up slowly, and floating in the end
                        y += far * (1 - (float) Math.exp(-v * u * u / (far * (0.9f + 0.32f * u))));
                        float drift = (p.kind == Kind.VAULT ? 17 : 6) * (1 - (float) Math.exp(-u * 0.22f)) * soft;
                        if (p.kind == Kind.VAULT && near < 34) {
                            x += (p.x - eyeX) / Math.max(near, 1) * drift;
                            z += (p.z - eyeZ) / Math.max(near, 1) * drift;
                        } else {
                            x += s.dx * drift;
                            z += s.dz * drift;
                        }
                        tilt += s.spin * (0.9f * u * soft);
                        // and in the end it all goes down into the clouds
                        float sinks = t - 18.5f - 9 * p.c;
                        if (sinks > 0) {
                            float down = sinks < 6 ? 0.42f * sinks * sinks : 15.12f + 5.04f * (sinks - 6);
                            y -= down;
                            if (p.y + y < 20) return false;
                        }
                    } else {
                        float fall = u < 0.35f ? 0.4f * u * u : 0.049f + 0.5f * (G * (u - 0.35f) + 0.56f) * (u - 0.35f);
                        y -= fall;
                        tilt += s.spin * 1.5f * u * soft;
                        x += s.dx * 1.2f * u * soft;
                        z += s.dz * 1.2f * u * soft;
                        if (fall > 210) return false;
                    }
                }
                out.translate(x, y, z).translate(p.x, p.y, p.z).rotate(tilt, s.ax, s.ay, s.az).translate(-p.x, -p.y, -p.z);
            }
            case ROOF, HOUSE, TOWER, POST, RIM -> {
                Lean l = s.lean;
                out.translate(0, h, 0);
                // the ground goes from under it
                float gone = when(l, 0.62f) + (p.kind == Kind.POST ? 0.5f : 0), sunk = t - gone;
                if (sunk > 0) {
                    float fall = 0.5f * G * sunk * sunk * Math.min(1, 0.35f + 0.4f * sunk);
                    if (fall > 230) return false;
                    out.translate(0, -fall, 0);
                }
                float ax = l.dz, az = -l.dx;
                // each part goes a little after the one below it
                float lag = p.kind == Kind.TOWER ? 0.13f : p.kind == Kind.POST ? 0.10f : 0;
                float last = 0;
                int n = lag > 0 ? p.part : 0;
                for (int i = 0; i <= n; i++) {
                    float a = over(l, t - lag * i);
                    float y = i == 0 ? l.py : p.kind == Kind.TOWER ? s.group.cuts[Math.min(i, s.group.cuts.length - 1)] : l.py - 3 + i * 17;
                    // the far edge holds, the near one gapes
                    out.translate(l.px, y, l.pz).rotate(a - last, ax, 0, az).translate(-l.px, -y, -l.pz);
                    last = a;
                }
                if (p.kind == Kind.ROOF || p.kind == Kind.HOUSE) {
                    float into = Math.min(4.2f, (s.group.top - s.group.floor) * 0.42f), at = l.start - 0.35f + 0.3f * p.a;
                    if (p.kind == Kind.ROOF) {
                        // the roof goes in first, and lands on what is under it
                        float u = t - at;
                        if (u > 0) {
                            float y = 7f * u * u, lands = Mth.sqrt(into / 7f);
                            if (u > lands) { float w = u - lands; y = into - 0.5f * (float) Math.exp(-5 * w) * Mth.sin(9 * w); }
                            out.translate(0, -y, 0).translate(p.x, p.y, p.z).rotate(0.16f * Math.min(1, y / into), s.ax, 0, s.az).translate(-p.x, -p.y, -p.z);
                        }
                    } else {
                        // and the walls are pushed apart
                        float u = t - at - 0.45f;
                        if (u > 0) {
                            float k = 1 - (float) Math.exp(-1.7f * u), mx = (s.group.x0 + s.group.x1 + 1) / 2f, mz = (s.group.z0 + s.group.z1 + 1) / 2f, ox = p.x - mx, oz = p.z - mz, o = Math.max(0.5f, (float) Math.hypot(ox, oz));
                            out.translate(ox / o * 0.9f * k, 0, oz / o * 0.9f * k).translate(p.x, p.y0, p.z).rotate(0.2f * k * (0.4f + p.a), oz / o, 0, -ox / o).translate(-p.x, -p.y0, -p.z);
                        }
                    }
                }
                float torn = when(l, l.torn) + lag * n - 0.12f * n, u = t - torn;
                if (u > 0) {
                    float soft = up(u, 0, 1.2f);
                    out.translate(p.x, p.y, p.z).rotate(s.spin * 2.2f * u * soft, s.ax, s.ay, s.az).translate(-p.x, -p.y, -p.z);
                    if (p.kind == Kind.TOWER || p.kind == Kind.POST) out.translate(0, 1.4f * n * soft * Math.min(u, 3), 0);
                }
            }
        }
        return true;
    }
}
