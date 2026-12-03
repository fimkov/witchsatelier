package com.fimkov.witchsatelier.glyph.surface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Rubbing ink out with a round brush, alike on the ground and on a page: the ink under the circle goes, the ink
 * outside it stays, and a stroke the circle passes across falls into the pieces either side.
 * <p>
 * On the ground the rag takes the points of a stroke that lie under it ({@link #under}), as ground strokes are drawn
 * with closely spaced points that carry their wear. A page stroke is cut exactly where it meets the circle's edge
 * ({@link #cut}), so a stroke drawn with few points, a copied glyph or a laid ring, loses only what the brush
 * covered.
 */
public final class InkRub {
    /** The longest gap between two dabs along a rub, in brush radii: the brush's edge then bulges by under 1%. */
    private static final double DAB_STEP = 0.25;
    /** The most dabs one rub may make, so a rub flung across a page cannot make a cut too long to work out. */
    public static final int MAX_DABS = 1024;
    /** A piece shorter than this is a speck at the circle's edge, not ink. */
    private static final double SPECK = 1e-4;

    private InkRub() {}

    /** Whether a point at (u, v) lies under a brush of radius r at (cu, cv): the rag's own test. */
    public static boolean under(double u, double v, double cu, double cv, double r) {
        double du = u - cu, dv = v - cv;
        return du * du + dv * dv < r * r;
    }

    /**
     * Where the brush touches down along a rub: the rub's points, with more in between wherever two lie further apart
     * than a quarter of the radius, so a quick sweep leaves no ink standing between dabs.
     */
    public static float[] dabs(float[] path, double r) {
        int n = path.length / 2;
        if (n == 0 || r <= 0) return new float[0];
        double step = r * DAB_STEP;
        float[] out = new float[Math.min(MAX_DABS, 64) * 2];
        int k = 0;
        for (int i = 0; i < n && k < MAX_DABS; i++) {
            float x = path[i * 2], y = path[i * 2 + 1];
            if (i > 0) {
                float px = path[i * 2 - 2], py = path[i * 2 - 1];
                double len = Math.hypot(x - px, y - py);
                int steps = (int) Math.ceil(len / step);
                for (int s = 1; s < steps && k < MAX_DABS; s++) {
                    double t = s / (double) steps;
                    if (k * 2 + 2 > out.length) out = Arrays.copyOf(out, out.length * 2);
                    out[k * 2] = (float) (px + (x - px) * t);
                    out[k * 2 + 1] = (float) (py + (y - py) * t);
                    k++;
                }
                if (k >= MAX_DABS) break;
            }
            if (k * 2 + 2 > out.length) out = Arrays.copyOf(out, out.length * 2);
            out[k * 2] = x;
            out[k * 2 + 1] = y;
            k++;
        }
        return Arrays.copyOf(out, k * 2);
    }

    /**
     * What is left of a stroke (x, y pairs) once a brush of radius r has touched down on each of the dabs: the runs of
     * the stroke outside every circle, each cut where it meets a circle's edge. Null when the brush touched none of
     * it, so the stroke stays as it is; empty when it is all gone.
     */
    public static List<float[]> cut(float[] pts, float[] dabs, double r) {
        int n = pts.length / 2, d = dabs.length / 2;
        if (n == 0 || d == 0 || r <= 0) return null;
        // nothing to do when the stroke's box does not come within reach of the rub's box
        float sx0 = Float.MAX_VALUE, sy0 = Float.MAX_VALUE, sx1 = -Float.MAX_VALUE, sy1 = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            sx0 = Math.min(sx0, pts[i * 2]); sx1 = Math.max(sx1, pts[i * 2]);
            sy0 = Math.min(sy0, pts[i * 2 + 1]); sy1 = Math.max(sy1, pts[i * 2 + 1]);
        }
        float dx0 = Float.MAX_VALUE, dy0 = Float.MAX_VALUE, dx1 = -Float.MAX_VALUE, dy1 = -Float.MAX_VALUE;
        for (int j = 0; j < d; j++) {
            dx0 = Math.min(dx0, dabs[j * 2]); dx1 = Math.max(dx1, dabs[j * 2]);
            dy0 = Math.min(dy0, dabs[j * 2 + 1]); dy1 = Math.max(dy1, dabs[j * 2 + 1]);
        }
        if (sx1 < dx0 - r || sx0 > dx1 + r || sy1 < dy0 - r || sy0 > dy1 + r) return null;

        if (n == 1) {
            for (int j = 0; j < d; j++) if (under(pts[0], pts[1], dabs[j * 2], dabs[j * 2 + 1], r)) return List.of();
            return null;
        }

        List<float[]> pieces = new ArrayList<>();
        Piece piece = null;
        boolean touched = false;
        for (int i = 0; i + 1 < n; i++) {
            double ax = pts[i * 2], ay = pts[i * 2 + 1], bx = pts[i * 2 + 2], by = pts[i * 2 + 3];
            double[] spans = inside(ax, ay, bx, by, dabs, r);
            int m = spans.length / 2;
            if (m > 0) touched = true;
            double t = 0;
            for (int s = 0; s < m; s++) {
                double a = spans[s * 2], b = spans[s * 2 + 1];
                if (a > t) {
                    if (piece == null) piece = new Piece(lerp(ax, bx, t), lerp(ay, by, t));
                    piece.add(lerp(ax, bx, a), lerp(ay, by, a));
                    piece.endInto(pieces);
                    piece = null;
                } else if (piece != null) {
                    piece.endInto(pieces);
                    piece = null;
                }
                t = Math.max(t, b);
            }
            if (t < 1) {
                if (piece == null) piece = new Piece(lerp(ax, bx, t), lerp(ay, by, t));
                piece.add(bx, by);
            } else if (piece != null) {
                piece.endInto(pieces);
                piece = null;
            }
        }
        if (!touched) return null;
        if (piece != null) piece.endInto(pieces);
        return pieces;
    }

    private static final double[] NONE = new double[0];

    /**
     * The parts of the segment from a to b, as fractions of it, that lie under any of the dabs: pairs of start and end,
     * merged and in order.
     */
    private static double[] inside(double ax, double ay, double bx, double by, float[] dabs, double r) {
        double[] spans = NONE;
        double ex = bx - ax, ey = by - ay;
        double qa = ex * ex + ey * ey;
        double lx0 = Math.min(ax, bx) - r, lx1 = Math.max(ax, bx) + r, ly0 = Math.min(ay, by) - r, ly1 = Math.max(ay, by) + r;
        int m = 0;
        for (int j = 0; j < dabs.length / 2; j++) {
            double cx = dabs[j * 2], cy = dabs[j * 2 + 1];
            if (cx < lx0 || cx > lx1 || cy < ly0 || cy > ly1) continue;
            double fx = ax - cx, fy = ay - cy;
            double qc = fx * fx + fy * fy - r * r;
            double t0, t1;
            if (qa < 1e-18) {
                if (qc >= 0) continue;
                t0 = 0;
                t1 = 1;
            } else {
                double qb = 2 * (ex * fx + ey * fy);
                double disc = qb * qb - 4 * qa * qc;
                if (disc <= 0) continue;
                double root = Math.sqrt(disc);
                t0 = Math.max(0, (-qb - root) / (2 * qa));
                t1 = Math.min(1, (-qb + root) / (2 * qa));
                if (t1 - t0 <= 1e-9) continue;
            }
            if (m * 2 + 2 > spans.length) spans = Arrays.copyOf(spans, Math.max(8, spans.length * 2));
            spans[m * 2] = t0;
            spans[m * 2 + 1] = t1;
            m++;
        }
        if (m == 0) return NONE;
        if (m == 1) return Arrays.copyOf(spans, 2);
        // merge: sort by start, then join overlapping spans
        Integer[] order = new Integer[m];
        for (int s = 0; s < m; s++) order[s] = s;
        final double[] sp = spans;
        Arrays.sort(order, (p, q) -> Double.compare(sp[p * 2], sp[q * 2]));
        double[] merged = new double[m * 2];
        int k = 0;
        for (int s : order) {
            double a = sp[s * 2], b = sp[s * 2 + 1];
            if (k > 0 && a <= merged[k * 2 - 1]) merged[k * 2 - 1] = Math.max(merged[k * 2 - 1], b);
            else {
                merged[k * 2] = a;
                merged[k * 2 + 1] = b;
                k++;
            }
        }
        return Arrays.copyOf(merged, k * 2);
    }

    private static double lerp(double a, double b, double t) {
        return t <= 0 ? a : t >= 1 ? b : a + (b - a) * t;
    }

    /** A piece of a stroke under way. */
    private static final class Piece {
        private float[] xy = new float[16];
        private int k;
        private double len;

        Piece(double x, double y) {
            add(x, y);
        }

        void add(double x, double y) {
            if (k > 0) len += Math.hypot(x - xy[k * 2 - 2], y - xy[k * 2 - 1]);
            if (k * 2 + 2 > xy.length) xy = Arrays.copyOf(xy, xy.length * 2);
            xy[k * 2] = (float) x;
            xy[k * 2 + 1] = (float) y;
            k++;
        }

        void endInto(List<float[]> out) {
            if (k >= 2 && len > SPECK) out.add(Arrays.copyOf(xy, k * 2));
        }
    }
}
