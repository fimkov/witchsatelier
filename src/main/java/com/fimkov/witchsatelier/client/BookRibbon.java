package com.fimkov.witchsatelier.client;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * A grimoire's ribbon bookmark: a soft ribbon fixed at the head of the spine, hanging on springs (a chain of points pulled
 * down, kept at their spacing, lying on the pages where it touches them and falling over their edges), slowed so it sways
 * and never shivers. Shut, it lies in the book across the right page with its tail out at the foot. Opening, the free
 * hand takes it out of the page and lets it hang from the foot of the gutter; a leaf going over swings it. Before the book
 * shuts the hand lays it back across the page, and the book closes on it. In the book's frame and measure (see
 * {@link OpenBookMesh}), unscaled.
 */
final class BookRibbon {
    static final int N = 9;
    /** Ticks after opening: the hand reaches the ribbon by PICK, carries its tail out until DROP. */
    static final int PICK = 15, DROP = 27;
    /** Ticks after being put away: the hand reaches the ribbon by REACH, lays it back by LAY; the book shuts at SHUT. */
    static final int REACH = 7, LAY = 17, SHUT = 19;
    /** Which point the hand holds: the last one still on the page, near its foot. */
    static final int HELD = 5;
    /** The width of the ribbon. */
    static final float WIDTH = 0.016f;

    private final float[] x = new float[N], y = new float[N], z = new float[N];
    private final float[] ox = new float[N], oy = new float[N], oz = new float[N];
    private final float[] px = new float[N], py = new float[N], pz = new float[N];
    private boolean init;
    /** Lying in the page (as when shut), or out and hanging free. */
    boolean marked = true;
    /** Being laid back before the book shuts. */
    boolean laying;
    private final Vector3f grabbed = new Vector3f();
    private float lastLift, lastHold;
    private int lastTurnKick = -1;
    /** The opening it was taken out at, and the putting away it is laid back for. */
    private int outFor = Integer.MIN_VALUE, layFor = Integer.MIN_VALUE;

    static boolean has(OpenBookMesh.Spec b) {
        return b != null && b.grimoire();
    }

    private static float seg(OpenBookMesh.Spec b) {
        return (b.h() + 0.1f) / (N - 1);
    }

    /** Where point {@code i} lies in the page: across the right page near the gutter, turned with the right half. */
    private static Vector3f markedAt(OpenBookMesh.Spec b, int i, float rightDeg) {
        float h = b.h() / 2, s = seg(b);
        float zz = -h + 0.004f + i * s;
        float xx = b.w() * 0.22f, yy = 0.0022f;
        if (zz > h) { yy -= (zz - h) * 0.9f; zz = h + (zz - h) * 0.3f; }
        float a = rightDeg * Mth.DEG_TO_RAD;
        return new Vector3f(xx * Mth.cos(a) - yy * Mth.sin(a), xx * Mth.sin(a) + yy * Mth.cos(a), zz);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vector3f bez(Vector3f a, Vector3f b, Vector3f c, float u) {
        float k = 1 - u;
        return new Vector3f(a).mul(k * k).add(new Vector3f(b).mul(2 * k * u)).add(new Vector3f(c).mul(u * u));
    }

    /** The carry out of the page: from where the ribbon lies near the foot, up and over, to hang from the gutter's foot. */
    private static Vector3f carryOut(OpenBookMesh.Spec b, float u) {
        float h = b.h() / 2, w = b.w();
        Vector3f from = markedAt(b, HELD, OpenBookMesh.VEE);
        return bez(from, new Vector3f(w * 0.12f, 0.08f, h * 0.9f), new Vector3f(0.004f, 0.02f, h + 0.035f), ease(u));
    }

    /** The carry back: from where the hand took it, over the page, to its place in the page. */
    private Vector3f carryBack(OpenBookMesh.Spec b, float u) {
        float h = b.h() / 2, w = b.w();
        return bez(grabbed, new Vector3f(w * 0.25f, 0.07f, h * 0.55f), markedAt(b, HELD, OpenBookMesh.VEE), ease(u));
    }

    void tick(BookAnim.Anim a, OpenBookMesh.Spec b) {
        float h = b.h() / 2, s = seg(b);
        float rightDeg = OpenBookMesh.VEE + OpenBookMesh.fold(a.open.x);
        if (!init) {
            for (int i = 0; i < N; i++) {
                Vector3f m = markedAt(b, i, rightDeg);
                x[i] = ox[i] = px[i] = m.x; y[i] = oy[i] = py[i] = m.y; z[i] = oz[i] = pz[i] = m.z;
            }
            init = true;
        }
        System.arraycopy(x, 0, px, 0, N);
        System.arraycopy(y, 0, py, 0, N);
        System.arraycopy(z, 0, pz, 0, N);

        int since = a.age - a.onAt, off = a.age - a.offAt;
        // what holds it this tick: the page, the hand, or nothing but the spine
        float layK = 0;
        Vector3f hand = null;
        if (a.on && marked && since >= PICK && since < DROP) { marked = false; outFor = a.onAt; }
        if (a.on && outFor == a.onAt && since >= PICK && since < DROP) hand = carryOut(b, (since - PICK) / (float) (DROP - PICK));
        if (!a.on && laying) {
            if (off == REACH) grabbed.set(x[HELD], y[HELD], z[HELD]);
            if (off >= REACH && off < LAY) {
                hand = carryBack(b, (off - REACH) / (float) (LAY - REACH));
                layK = ease((off - REACH) / (float) (LAY - REACH));
            }
            if (off >= LAY) { marked = true; laying = false; }
        }

        // the book's own jolts: its dip and its clap, its coming up into view
        float jy = (a.lift.x - lastLift) * 0.012f + (a.hold.x - lastHold) * 0.02f;
        lastLift = a.lift.x;
        lastHold = a.hold.x;
        // a leaf going over brushes it aside
        int sinceTurn = a.age - a.turnAt;
        float kick = sinceTurn == 8 && lastTurnKick != a.turnAt ? a.turnDir : 0;
        if (kick != 0) lastTurnKick = a.turnAt;

        // down, as the book is held: tipped towards her face, so down runs along the page towards her too
        float tilt = 48 * Mth.DEG_TO_RAD, g = 3.2f;
        float gy = -Mth.cos(tilt) * g, gz = Mth.sin(tilt) * g;
        int sub = 4;
        float dt = 0.05f / sub;
        for (int i = 1; i < N; i++) {
            oy[i] += jy * i / N;
            ox[i] += kick * 0.006f * i / N;
        }
        for (int k = 0; k < sub; k++) {
            for (int i = 1; i < N; i++) {
                float vx = (x[i] - ox[i]) * 0.97f, vy = (y[i] - oy[i]) * 0.97f, vz = (z[i] - oz[i]) * 0.97f;
                ox[i] = x[i]; oy[i] = y[i]; oz[i] = z[i];
                x[i] += vx;
                y[i] += vy + gy * dt * dt;
                z[i] += vz + gz * dt * dt;
            }
            x[0] = 0.002f; y[0] = 0.002f; z[0] = -h + 0.004f;
            for (int it = 0; it < 5; it++) {
                for (int i = 0; i + 1 < N; i++) {
                    float dx = x[i + 1] - x[i], dy = y[i + 1] - y[i], dz = z[i + 1] - z[i];
                    float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d < 1e-6f) continue;
                    float diff = (d - s) / d;
                    float wa = i == 0 ? 0 : 0.5f, wb = i == 0 ? 1 : 0.5f;
                    x[i] += dx * diff * wa; y[i] += dy * diff * wa; z[i] += dz * diff * wa;
                    x[i + 1] -= dx * diff * wb; y[i + 1] -= dy * diff * wb; z[i + 1] -= dz * diff * wb;
                }
                for (int i = 1; i < N; i++) {
                    float pin = 0;
                    Vector3f to = null;
                    if (marked || layK > 0) {
                        Vector3f m = markedAt(b, i, rightDeg);
                        if (m.z <= h || marked) { to = m; pin = marked ? (m.z <= h ? 1 : 0) : layK * (i <= HELD ? 1 : 0.3f); }
                    }
                    if (hand != null && i == HELD) { to = hand; pin = 1; }
                    if (to != null && pin > 0) {
                        x[i] = Mth.lerp(pin, x[i], to.x); y[i] = Mth.lerp(pin, y[i], to.y); z[i] = Mth.lerp(pin, z[i], to.z);
                    }
                }
                // lying on the open pages where it touches them; past their edges it falls free
                if (a.open.x > 0.6f) for (int i = 1; i < N; i++) {
                    if (Math.abs(x[i]) < b.w() && z[i] > -h && z[i] < h) {
                        float top = Math.abs(x[i]) * Mth.sin(OpenBookMesh.VEE * Mth.DEG_TO_RAD) + 0.0015f;
                        if (y[i] < top && y[i] > -b.t() - b.c() - 0.01f) y[i] = top;
                    }
                }
            }
        }
    }

    /** Before the book shuts, whether the hand first lays the ribbon back in the page (and the shutting waits for it). */
    boolean startLaying(int offAt) {
        if (marked) return false;
        laying = true;
        layFor = offAt;
        return true;
    }

    /** Whether the shutting that began at {@code offAt} waits for the ribbon to be laid back. */
    boolean layingFor(int offAt) {
        return layFor == offAt;
    }

    /** The points at this moment, scaled, as x, y, z in turn. */
    float[] points(float pt, float scale) {
        float[] out = new float[N * 3];
        for (int i = 0; i < N; i++) {
            out[i * 3] = Mth.lerp(pt, px[i], x[i]) * scale;
            out[i * 3 + 1] = Mth.lerp(pt, py[i], y[i]) * scale;
            out[i * 3 + 2] = Mth.lerp(pt, pz[i], z[i]) * scale;
        }
        return out;
    }

    /**
     * Where the free hand goes for the ribbon now, and how much it is taken up with it (the weight in w), or null when the
     * ribbon is not its business. Unscaled.
     */
    Vector3f hand(BookAnim.Anim a, OpenBookMesh.Spec b, float pt, float[] w) {
        float t = a.age + pt;
        float since = t - a.onAt, off = t - a.offAt;
        if (a.on && since < DROP + 7 && since > PICK - 7 && (marked ? since < PICK : outFor == a.onAt)) {
            if (since < PICK) {
                w[0] = ease((since - (PICK - 7)) / 7f);
                return markedAt(b, HELD, OpenBookMesh.VEE);
            }
            if (since < DROP) {
                w[0] = 1;
                return carryOut(b, (since - PICK) / (DROP - PICK));
            }
            w[0] = 1 - ease((since - DROP) / 7f);
            return carryOut(b, 1);
        }
        if (!a.on && layFor == a.offAt && off < LAY + 5) {
            if (off < REACH) {
                w[0] = ease(off / REACH);
                return new Vector3f(Mth.lerp(pt, px[HELD], x[HELD]), Mth.lerp(pt, py[HELD], y[HELD]), Mth.lerp(pt, pz[HELD], z[HELD]));
            }
            if (off < LAY) {
                w[0] = 1;
                return carryBack(b, (off - REACH) / (LAY - REACH));
            }
            w[0] = 1 - ease((off - LAY) / 5f);
            return markedAt(b, HELD, OpenBookMesh.VEE);
        }
        return null;
    }
}
