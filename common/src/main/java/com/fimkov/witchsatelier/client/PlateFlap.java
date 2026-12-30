package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A Glyph Plate is switched off the way a witch stops any glyph: the drawing is broken. The plate's sheet is cut across
 * its middle, and the upper half is hinged along its far edge; switched off, that half lifts on a spring and stands
 * open, so the glyph is parted in two. Switched on, it drops back flat with a small bounce and the glyph is whole.
 *
 * <p>The ink drawn on the upper half rides on it: the strokes are cut where the halves meet and the upper pieces are
 * turned with the paper.
 */
final class PlateFlap {
    private PlateFlap() {}

    /** How far the lifted half stands open when the plate is off. */
    static final double REST = Math.toRadians(76);
    /** The sheet's half height (blocks): the hinge lies along its far edge. */
    static final double HINGE_V = 6 / 16.0;
    /** The sheet's underside, below the drawn face, where the hinge turns. */
    static final double HINGE_N = -0.25 / 16;

    /** A piece of a stroke: on the upper half or not, and whether its ends are cut (drawn without a round cap). */
    record Piece(float[] pts, PageStroke stroke, boolean lifted, boolean cutStart, boolean cutEnd) {}

    /** The page's strokes, cut in two where the halves meet when {@code split}, else whole. */
    static List<Piece> pieces(Page page, boolean split) {
        List<Piece> out = new ArrayList<>();
        for (PageStroke st : page.strokes()) {
            float[] p = st.pts();
            int n = p.length / 2;
            if (!split || n < 2) {
                out.add(new Piece(p, st, false, false, false));
                continue;
            }
            List<Float> cur = new ArrayList<>();
            boolean up = p[1] > 0, cutStart = false;
            cur.add(p[0]);
            cur.add(p[1]);
            for (int i = 1; i < n; i++) {
                float x0 = p[(i - 1) * 2], y0 = p[(i - 1) * 2 + 1], x1 = p[i * 2], y1 = p[i * 2 + 1];
                boolean nowUp = y1 > 0;
                if (nowUp != up) {
                    float t = y0 == y1 ? 0 : y0 / (y0 - y1);
                    float xc = x0 + (x1 - x0) * t;
                    cur.add(xc);
                    cur.add(0f);
                    flush(out, cur, st, up, cutStart, true);
                    cur = new ArrayList<>();
                    cur.add(xc);
                    cur.add(0f);
                    cutStart = true;
                    up = nowUp;
                }
                cur.add(x1);
                cur.add(y1);
            }
            flush(out, cur, st, up, cutStart, false);
        }
        return out;
    }

    private static void flush(List<Piece> out, List<Float> cur, PageStroke st, boolean up, boolean cutStart, boolean cutEnd) {
        if (cur.size() < 4) return;
        float[] f = new float[cur.size()];
        for (int i = 0; i < f.length; i++) f[i] = cur.get(i);
        out.add(new Piece(f, st, up, cutStart, cutEnd));
    }

    /**
     * Draws a piece as quads, as {@link GlyphPlateRenderer#line} does, the upper half's pieces turned up by
     * {@code angle} about the hinge. Cut ends are not drawn past the cut, so neither half's ink reaches over the gap.
     */
    static void line(GlyphPlateRenderer.Sink out, GlyphPlateBlock.Frame f, Vec3 c, Piece pc, float s, float w, double lift, double angle) {
        float[] pts = pc.pts();
        int n = pts.length / 2;
        float hw = w / 2;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        boolean turn = pc.lifted() && angle != 0;
        for (int i = 1; i < n; i++) {
            double x0 = pts[(i - 1) * 2] * s, y0 = pts[(i - 1) * 2 + 1] * s, x1 = pts[i * 2] * s, y1 = pts[i * 2 + 1] * s;
            double dx = x1 - x0, dy = y1 - y0, len = Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-5) continue;
            dx /= len;
            dy /= len;
            if (!(i == 1 && pc.cutStart())) { x0 -= dx * hw; y0 -= dy * hw; }
            if (!(i == n - 1 && pc.cutEnd())) { x1 += dx * hw; y1 += dy * hw; }
            double nx = -dy * hw, ny = dx * hw;
            corner(out, f, c, x0 - nx, y0 - ny, lift, turn, cos, sin);
            corner(out, f, c, x0 + nx, y0 + ny, lift, turn, cos, sin);
            corner(out, f, c, x1 + nx, y1 + ny, lift, turn, cos, sin);
            corner(out, f, c, x1 - nx, y1 - ny, lift, turn, cos, sin);
        }
    }

    private static void corner(GlyphPlateRenderer.Sink out, GlyphPlateBlock.Frame f, Vec3 c, double u, double v, double lift,
                               boolean turn, double cos, double sin) {
        double nn = lift;
        if (turn) {
            double a = v - HINGE_V, b = lift - HINGE_N;
            v = HINGE_V + a * cos + b * sin;
            nn = HINGE_N - a * sin + b * cos;
        }
        Vec3 p = c.add(f.planeVector(u, v)).add(f.normal().scale(nn));
        out.vertex(p.x, p.y, p.z);
    }

    /** One plate's swinging half: its angle and speed, and when it was last moved on. */
    private static final class Swing {
        double angle, vel, last = Double.NaN;
        boolean resting = true;
    }

    private static final Map<GlyphPlateBlockEntity, Swing> SWINGS = new WeakHashMap<>();

    /**
     * Moves the plate's half on to {@code time} (ticks) and gives its angle. A plate seen for the first time is at
     * rest where its switch puts it; after that the half springs there, overshoots a little and settles, and when it
     * shuts it bounces once on the board.
     */
    static double angle(GlyphPlateBlockEntity be, double time) {
        double target = be.on() ? 0 : REST;
        Swing s = SWINGS.computeIfAbsent(be, k -> new Swing());
        if (Double.isNaN(s.last)) {
            s.angle = target;
            s.last = time;
            return target;
        }
        double dt = Math.max(0, Math.min(4, time - s.last));
        s.last = time;
        if (s.resting && s.angle == target) return target;
        s.resting = false;
        boolean opening = target > 0;
        // a lift is quick and springy; a fall is heavier and lands
        double k = opening ? 0.42 : 0.30, d = opening ? 0.55 : 0.30;
        for (double left = dt; left > 1e-6; left -= 0.25) {
            double h = Math.min(0.25, left);
            s.vel += (k * (target - s.angle) - d * s.vel) * h;
            s.angle += s.vel * h;
            if (!opening && s.angle < 0) {
                s.angle = 0;
                s.vel = Math.abs(s.vel) < 0.03 ? 0 : -s.vel * 0.32;
            }
        }
        if (Math.abs(s.angle - target) < 0.003 && Math.abs(s.vel) < 0.003) {
            s.angle = target;
            s.vel = 0;
            s.resting = true;
        }
        return s.angle;
    }

    /** Whether the plate's half lies still where its switch puts it (so its ink can be drawn from the kept meshes). */
    static boolean resting(GlyphPlateBlockEntity be) {
        Swing s = SWINGS.get(be);
        return s == null || s.resting;
    }

    static void clear() {
        SWINGS.clear();
    }
}
