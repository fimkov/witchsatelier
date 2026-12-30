package com.fimkov.witchsatelier.client.fx;


/**
 * The pure arithmetic of the Drawn style's ink strokes (no game classes, so it is unit tested): how much of a stroke
 * shows at a moment of its life, how wide it is along its length, and the stepped noise that makes it boil.
 * <p>
 * A stroke is born at its tail as a point, its head shoots out to full length (ease-out), holds, then the tail races
 * after the head (ease-in) until nothing is left: it snaps away instead of fading.
 */
public final class InkMath {
    private InkMath() {}

    /** Widest in the middle, pointed at both ends: speed lines, slashes, arcs. */
    public static final int SPEAR = 0;
    /** Pointed tail, widest near the head: radial burst lines, a drop's streak. */
    public static final int HEAD = 1;
    /** Wide base, long sharp tip: flame tongues. */
    public static final int BASE = 2;

    private static final int SAMPLES = 16;
    private static final float[][] TAPER = new float[3][SAMPLES + 1];

    static {
        double[][] ab = {{0.6, 0.6}, {1.1, 0.3}, {0.0, 1.2}};
        for (int m = 0; m < 3; m++) {
            double a = ab[m][0], b = ab[m][1];
            double peak = Math.pow(a / (a + b), a) * Math.pow(b / (a + b), b);
            for (int i = 0; i <= SAMPLES; i++) {
                double u = (double) i / SAMPLES;
                TAPER[m][i] = (float) (Math.pow(u, a) * Math.pow(1 - u, b) / peak);
            }
        }
    }

    /** Width at {@code u} (0 tail, 1 head) of a stroke with taper {@code mode}, 1 at its widest, 0 at the points. */
    public static float taper(int mode, float u) {
        float[] t = TAPER[mode];
        if (u <= 0) return t[0];
        if (u >= 1) return t[SAMPLES];
        float f = u * SAMPLES;
        int i = (int) f;
        float k = f - i;
        return t[i] + (t[i + 1] - t[i]) * k;
    }

    /**
     * How far along its length the head has got at life fraction {@code p}: reaches the end at {@code grow}, eased
     * out (fast first).
     */
    public static float head(float p, float grow) {
        if (p <= 0) return 0;
        float x = Math.min(1, p / Math.max(1e-3f, grow));
        return 1 - (1 - x) * (1 - x);
    }

    /** How far along its length the tail has got: 0 until {@code snap}, then eased in (slow first) to 1 at the end. */
    public static float tail(float p, float snap) {
        if (p <= snap) return 0;
        float x = Math.min(1, (p - snap) / Math.max(1e-3f, 1 - snap));
        return x * x;
    }

    /** A hash of three ints to -1..1: the same inputs give the same value, so noise picked by a stepped tick holds still. */
    public static float noise(int seed, int a, int b) {
        int h = seed * 0x9E3779B1 + a * 0x85EBCA6B + b * 0xC2B2AE35;
        h ^= h >>> 16;
        h *= 0x7FEB352D;
        h ^= h >>> 15;
        h *= 0x846CA68B;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x7FFFFF - 1;
    }

    /** Samples along a curling stroke's centre line ({@link #curve}): this many steps, so one more point. */
    public static final int CURVE_STEPS = 16;

    /**
     * The centre line of a stroke of unit length that leans off its direction by {@code lean} radians at its tail and
     * turns {@code curl} radians more by its head, the turn growing along it (a pen stroke that sweeps, then curls up
     * at its end: a wind swirl, a wave's lip, a smoke curl). Writes {@link #CURVE_STEPS} + 1 points, x along the
     * stroke's direction and y across it toward its bend side, into {@code out} from {@code off}; points are a unit of
     * arc length apart in total, so a stroke curls in on itself rather than growing.
     */
    public static void curve(float lean, float curl, float[] out, int off) {
        float x = 0, y = 0;
        out[off] = 0;
        out[off + 1] = 0;
        float ds = 1f / CURVE_STEPS;
        for (int i = 0; i < CURVE_STEPS; i++) {
            float s = (i + 0.5f) * ds;
            float a = lean + curl * s * s;
            x += (float) Math.cos(a) * ds;
            y += (float) Math.sin(a) * ds;
            out[off + (i + 1) * 2] = x;
            out[off + (i + 1) * 2 + 1] = y;
        }
    }

    /** Interpolates a {@link #curve} table at {@code a} (0..1): x into {@code into[0]}, y into {@code into[1]}. */
    public static void curveAt(float[] table, int off, float a, float[] into) {
        float f = Math.max(0, Math.min(1, a)) * CURVE_STEPS;
        int i = Math.min(CURVE_STEPS - 1, (int) f);
        float k = f - i;
        int o = off + i * 2;
        into[0] = table[o] + (table[o + 2] - table[o]) * k;
        into[1] = table[o + 1] + (table[o + 3] - table[o + 1]) * k;
    }

    /** {@code argb} with its alpha set to {@code alpha} (0..255). */
    public static int alpha(int argb, int alpha) {
        return (argb & 0xFFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    /** {@code argb} moved toward white by {@code t}. */
    public static int lighten(int argb, float t) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        r += (int) ((255 - r) * t);
        g += (int) ((255 - g) * t);
        b += (int) ((255 - b) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** {@code argb} moved toward black by {@code t}. */
    public static int darken(int argb, float t) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        r -= (int) (r * t);
        g -= (int) (g * t);
        b -= (int) (b * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
