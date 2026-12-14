package com.fimkov.witchsatelier.client;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * A grimoire's ribbon bookmark: a flat cloth strip with a forked tail, fixed at the head of the spine. Shut, it lies in
 * the book across the right page with its tail out at the foot. Once the book is open the free hand takes it by the
 * tail, lifts it over the head of the book and lets it fall down the back, flat against the left board's back, where no
 * leaf can touch it. Before the book shuts the hand fetches it back over the head and lays it on the page, and the book closes on it.
 * No physics: its course is set by the time alone. In the book's frame and measure (see {@link OpenBookMesh}), unscaled.
 */
final class BookMark {
    private BookMark() {}

    /** After opening: the hand has the tail by TAKE, has carried it over the head by DROP; it falls behind by FALLEN. */
    static final int TAKE = 14, DROP = 26, FALLEN = 31;
    /** After being put away: the hand has it again by FETCH, has laid it on the page by LAY; the book shuts at SHUT. */
    static final int FETCH = 6, LAY = 16, SHUT = 18;
    /** Points along the strip. */
    private static final int N = 14;

    static boolean has(OpenBookMesh.Spec b) {
        return b != null && b.grimoire();
    }

    static float width(OpenBookMesh.Spec b) {
        return b.w() * 0.13f;
    }

    private static float length(OpenBookMesh.Spec b) {
        return b.h() + 0.05f;
    }

    /** How much of the strip runs past where the hand holds it. */
    private static final float TAIL = 0.035f;

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vector3f anchor(OpenBookMesh.Spec b) {
        return new Vector3f(0, 0.002f, -b.h() / 2);
    }

    /** Lying in the page: from the head of the spine across the right page, out over its foot. */
    private static Vector3f inPage(OpenBookMesh.Spec b, float s, float rightDeg) {
        float h = b.h() / 2;
        float x = b.w() * 0.22f * Math.min(1, s / 0.04f), y = 0.0025f, z = -h + s;
        if (z > h) {
            float d = z - h;
            y -= d * 0.85f;
            z = h + d * 0.5f;
        }
        float a = rightDeg * Mth.DEG_TO_RAD;
        return new Vector3f(x * Mth.cos(a) - y * Mth.sin(a), x * Mth.sin(a) + y * Mth.cos(a), z);
    }

    /**
     * Tucked behind: over the head of the left half in a small loop, then flat down the back of its board, a little out
     * from the spine; turned with that half.
     */
    private static Vector3f behind(OpenBookMesh.Spec b, float s, float leftDeg) {
        float h = b.h() / 2, back = b.t() + b.c() + 0.004f;
        float rb = (back + 0.002f) / 2, cy = 0.002f - rb;
        float arc = Mth.PI * rb;
        float x = -b.w() * 0.3f * Math.min(1, s / arc), y, z;
        if (s <= arc) {
            float th = s / rb;
            y = cy + rb * Mth.cos(th);
            z = -h - 0.01f - rb * Mth.sin(th);
        } else {
            y = cy - rb;
            z = -h - 0.01f + (s - arc);
        }
        float a = leftDeg * Mth.DEG_TO_RAD;
        return new Vector3f(x * Mth.cos(a) - y * Mth.sin(a), x * Mth.sin(a) + y * Mth.cos(a), z);
    }

    /** Where the hand holds the tail while the strip lies in the page. */
    private static Vector3f grip(OpenBookMesh.Spec b) {
        return inPage(b, length(b) - TAIL - 0.02f, OpenBookMesh.VEE);
    }

    /** Over the head of the book, where the hand lets it fall behind and takes it again. */
    private static Vector3f overHead(OpenBookMesh.Spec b) {
        return new Vector3f(0, 0.05f, -b.h() / 2 - 0.035f);
    }

    /** The hand's way between the page and over the head, {@code u} 0 at the page. */
    private static Vector3f carry(OpenBookMesh.Spec b, float u) {
        Vector3f a = grip(b), c = overHead(b), k = new Vector3f(b.w() * 0.18f, 0.1f, -b.h() * 0.12f);
        u = ease(u);
        float m = 1 - u;
        return new Vector3f(a).mul(m * m).add(new Vector3f(k).mul(2 * m * u)).add(new Vector3f(c).mul(u * u));
    }

    /** Held by the hand: an easy arc from the spine up to the hand, the tail falling a little past it. */
    private static Vector3f held(OpenBookMesh.Spec b, float s, Vector3f hand) {
        float L = length(b), sg = L - TAIL;
        Vector3f a = anchor(b);
        if (s <= sg) {
            float u = s / sg, m = 1 - u;
            Vector3f k = new Vector3f(a).add(hand).mul(0.5f).add(0, 0.04f, 0);
            return new Vector3f(a).mul(m * m).add(k.mul(2 * m * u)).add(new Vector3f(hand).mul(u * u));
        }
        return new Vector3f(0, -0.48f, 0.88f).mul(s - sg).add(hand);
    }

    /** Where the strip is now: which shapes, how far from one to the next, and where the hand is. */
    private record Pose(int from, int to, float k, Vector3f hand) {}

    private static final int PAGE = 0, HELD = 1, BEHIND = 2;

    private static Pose pose(BookAnim.Anim a, OpenBookMesh.Spec b, float t) {
        float since = t - a.onAt, off = t - a.offAt;
        if (a.on && a.markOut) {
            if (since < DROP) {
                Vector3f hand = carry(b, (since - TAKE) / (DROP - TAKE));
                return new Pose(PAGE, HELD, ease((since - TAKE) / 3), hand);
            }
            return new Pose(HELD, BEHIND, ease((since - DROP) / (FALLEN - DROP)), overHead(b));
        }
        if (!a.on && a.markLay == a.offAt) {
            if (off < FETCH) return new Pose(BEHIND, BEHIND, 0, overHead(b));
            if (off < LAY) {
                Vector3f hand = carry(b, 1 - (off - FETCH) / (LAY - FETCH));
                return new Pose(BEHIND, HELD, ease((off - FETCH) / 3), hand);
            }
            return new Pose(HELD, PAGE, ease((off - LAY) / 4), grip(b));
        }
        return new Pose(PAGE, PAGE, 0, grip(b));
    }

    private static Vector3f shape(int which, OpenBookMesh.Spec b, float s, float rightDeg, float leftDeg, Vector3f hand) {
        return which == PAGE ? inPage(b, s, rightDeg) : which == BEHIND ? behind(b, s, leftDeg) : held(b, s, hand);
    }

    /**
     * The strip at this moment, scaled by {@code scale}: its points' centres (x, y, z in turn), then for each point the
     * way across it (x, y, z in turn).
     */
    static float[][] strip(BookAnim.Anim a, OpenBookMesh.Spec b, float pt, float open, float scale) {
        Pose p = pose(a, b, a.age + pt);
        float rightDeg = OpenBookMesh.rightDeg(open), L = length(b);
        float leftDeg = -OpenBookMesh.vee(open);
        float ra = rightDeg * Mth.DEG_TO_RAD, la = leftDeg * Mth.DEG_TO_RAD;
        Vector3f acrossPage = new Vector3f(Mth.cos(ra), Mth.sin(ra), 0), acrossFlat = new Vector3f(1, 0, 0);
        Vector3f acrossBack = new Vector3f(Mth.cos(la), Mth.sin(la), 0);
        float[] at = new float[N * 3], across = new float[N * 3];
        for (int i = 0; i < N; i++) {
            float s = L * i / (N - 1);
            Vector3f q = shape(p.from, b, s, rightDeg, leftDeg, p.hand).lerp(shape(p.to, b, s, rightDeg, leftDeg, p.hand), p.k);
            Vector3f x0 = p.from == PAGE ? acrossPage : p.from == BEHIND ? acrossBack : acrossFlat;
            Vector3f x1 = p.to == PAGE ? acrossPage : p.to == BEHIND ? acrossBack : acrossFlat;
            Vector3f x = new Vector3f(x0).lerp(x1, p.k).normalize();
            at[i * 3] = q.x * scale; at[i * 3 + 1] = q.y * scale; at[i * 3 + 2] = q.z * scale;
            across[i * 3] = x.x; across[i * 3 + 1] = x.y; across[i * 3 + 2] = x.z;
        }
        return new float[][]{at, across};
    }

    /** Where the free hand goes for the bookmark now and how much it is taken up with it (in {@code w}), or null. */
    static Vector3f hand(BookAnim.Anim a, OpenBookMesh.Spec b, float pt, float[] w) {
        float t = a.age + pt, since = t - a.onAt, off = t - a.offAt;
        if (a.on && since > TAKE - 7 && since < DROP + 6) {
            if (since < TAKE) {
                w[0] = ease((since - (TAKE - 7)) / 7);
                return grip(b);
            }
            if (since < DROP) {
                w[0] = 1;
                return carry(b, (since - TAKE) / (DROP - TAKE));
            }
            w[0] = 1 - ease((since - DROP) / 6);
            return overHead(b);
        }
        if (!a.on && a.markLay == a.offAt && off < LAY + 5) {
            if (off < FETCH) {
                w[0] = ease(off / FETCH);
                return overHead(b);
            }
            if (off < LAY) {
                w[0] = 1;
                return carry(b, 1 - (off - FETCH) / (LAY - FETCH));
            }
            w[0] = 1 - ease((off - LAY) / 5);
            return grip(b);
        }
        return null;
    }
}
