package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which parts of a pinned guide have ink over them, by the very test the copy is judged by ({@link Tracing#covers}).
 * The guide's points are kept in a grid, so ink only meets the points near it; everything is worked out again only when
 * the ink there changes, and the stroke under the pen adds just its new length each frame.
 */
final class TraceProgress {
    /** One stroke of the guide: its points and how warm each is, 0 pale to 1 warm. */
    static final class Line {
        final double[] uv;
        final float[] warm;
        final int first;

        Line(double[] uv, int first) {
            this.uv = uv;
            this.warm = new float[uv.length / 2];
            this.first = first;
        }

        int size() { return warm.length; }
    }

    private final SurfacePlane plane;
    private final double reach;
    private final Pt centre;
    private final double radius;
    final List<Line> lines = new ArrayList<>();
    private final List<Pt> points = new ArrayList<>();
    private final Map<Long, List<Integer>> grid = new HashMap<>();
    /** Under ink that is down, and under the stroke being drawn. */
    private final boolean[] inked, live;

    private int seenRevision = -1, seenSent = -1, liveCount;
    private long lastFrame;
    private boolean fresh = true;

    TraceProgress(SurfacePlane plane, List<List<Pt>> guide) {
        this.plane = plane;
        var rings = RingFinder.find(guide, GlyphService.INK_WIDTH);
        if (rings.isEmpty()) {
            Pt at = guide.get(0).get(0);
            double far = 0;
            for (List<Pt> s : guide) for (Pt p : s) far = Math.max(far, p.dist(at));
            this.centre = at;
            this.radius = far;
        } else {
            this.centre = rings.get(0).center();
            this.radius = rings.get(0).radius();
        }
        this.reach = Tracing.reach(radius);
        for (List<Pt> s : guide) {
            List<Pt> along = Tracing.along(s);
            if (along.isEmpty()) continue;
            if (along.get(along.size() - 1).dist(s.get(s.size() - 1)) > 1e-4) along.add(s.get(s.size() - 1));
            double[] uv = new double[along.size() * 2];
            int first = points.size();
            for (int i = 0; i < along.size(); i++) {
                Pt p = along.get(i);
                uv[i * 2] = p.x();
                uv[i * 2 + 1] = p.y();
                grid.computeIfAbsent(cell(slot(p.x()), slot(p.y())), k -> new ArrayList<>()).add(points.size());
                points.add(p);
            }
            lines.add(new Line(uv, first));
        }
        inked = new boolean[points.size()];
        live = new boolean[points.size()];
    }

    private int slot(double x) {
        return (int) Math.floor(x / reach);
    }

    private static long cell(int x, int y) {
        return (long) x << 32 ^ (y & 0xFFFFFFFFL);
    }

    private void lay(double u0, double v0, double u1, double v1, boolean[] over) {
        Pt a = new Pt(u0, v0), b = new Pt(u1, v1);
        for (int x = slot(Math.min(u0, u1) - reach); x <= slot(Math.max(u0, u1) + reach); x++)
            for (int y = slot(Math.min(v0, v1) - reach); y <= slot(Math.max(v0, v1) + reach); y++) {
                List<Integer> here = grid.get(cell(x, y));
                if (here == null) continue;
                for (int i : here) if (!over[i] && Tracing.covers(a, b, points.get(i), reach)) over[i] = true;
            }
    }

    private void lay(double[] uv, int n) {
        if (n == 1) lay(uv[0], uv[1], uv[0], uv[1], inked);
        for (int i = 1; i < n; i++) lay(uv[i * 2 - 2], uv[i * 2 - 1], uv[i * 2], uv[i * 2 + 1], inked);
    }

    /** Whether a kept stroke counts for the copy, and may be known to the viewer (another's invisible ink may not). */
    private boolean counts(ClientGlyphs.Entry en) {
        InkStroke s = en.stroke();
        var me = Minecraft.getInstance().player;
        if (!en.plane().equals(plane) || s.state() == StrokeState.SPENT || s.size() == 0) return false;
        if (s.ink().invisible && (me == null || !s.author().equals(me.getUUID()) || !InkPenItem.showsHiddenInk(me))) return false;
        return s.centroid().dist(centre) <= radius * 1.1;
    }

    /** Brings the coverage and the warmth up to this frame. */
    void update() {
        int revision = ClientGlyphs.INSTANCE.revision(), sent = 1;
        for (var s : ClientDrawing.sent()) sent = sent * 31 + System.identityHashCode(s);
        if (revision != seenRevision || sent != seenSent) {
            seenRevision = revision;
            seenSent = sent;
            Arrays.fill(inked, false);
            for (ClientGlyphs.Entry en : ClientGlyphs.INSTANCE.all()) if (counts(en)) lay(en.abs(), en.stroke().size());
            for (var s : ClientDrawing.sent()) if (s.plane().equals(plane)) lay(s.uv(), s.n());
        }
        int n = plane.equals(ClientDrawing.plane()) && !ClientDrawing.imagining() && !ClientDrawing.erasingNow() ? ClientDrawing.pointCount() : 0;
        if (n < liveCount || n == 0) {
            if (liveCount > 0) Arrays.fill(live, false);
            liveCount = 0;
        }
        for (int i = Math.max(1, liveCount); i < n; i++)
            lay(ClientDrawing.u(i - 1), ClientDrawing.v(i - 1), ClientDrawing.u(i), ClientDrawing.v(i), live);
        liveCount = n;

        long now = Util.getMillis();
        float k = fresh ? 1 : 1 - (float) Math.exp(-(now - lastFrame) / 170.0);
        lastFrame = now;
        fresh = false;
        for (Line l : lines) for (int i = 0; i < l.warm.length; i++) {
            float to = inked[l.first + i] || live[l.first + i] ? 1 : 0;
            l.warm[i] += (to - l.warm[i]) * k;
        }
    }

    /** The share of the guide under ink, for the film's log. */
    double covered() {
        int c = 0;
        for (int i = 0; i < inked.length; i++) if (inked[i] || live[i]) c++;
        return inked.length == 0 ? 0 : (double) c / inked.length;
    }
}
