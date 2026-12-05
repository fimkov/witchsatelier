package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A Glyph Plate is switched off the way a witch stops any glyph: its ring is opened. The plate's gate, a short arc at
 * the bottom of the ring, is drawn slid out from the ring and raised off the plate while it is off, leaving a gap; on,
 * the ring is whole and flush again.
 */
final class PlateGate {
    private PlateGate() {}

    /** Half the gate's arc, and how far it slides out (share of the ring's radius). */
    static final double HALF_ARC = Math.toRadians(17), SLIDE = 0.16;
    /** The gate sits at the bottom of the ring (page coordinates, y up). */
    static final double AT = -Math.PI / 2;

    /** A piece of a stroke to draw, and whether it is part of the slid-out gate. */
    record Piece(float[] pts, PageStroke stroke, boolean gate) {}

    private record Ring(double x, double y, double r) {}
    private static final Map<Page, Ring> RINGS = new WeakHashMap<>();
    private static final Ring NONE = new Ring(0, 0, -1);

    private static Ring ring(Page page) {
        return RINGS.computeIfAbsent(page, pg -> {
            try {
                GlyphReading r = GlyphAnalyzer.analyze(PageService.pointsOf(pg), PageService.PAGE_INK, pg.version());
                RingFinder.Ring ring = r.ring();
                return ring == null ? NONE : new Ring(ring.center().x(), ring.center().y(), ring.radius());
            } catch (RuntimeException e) {
                return NONE;
            }
        });
    }

    /** The page's strokes as drawn: whole when {@code open} is false, else with the gate cut out and slid out. */
    static List<Piece> pieces(Page page, boolean open) {
        List<Piece> out = new ArrayList<>();
        Ring ring = open ? ring(page) : NONE;
        for (PageStroke st : page.strokes()) {
            if (ring.r() <= 0) {
                out.add(new Piece(st.pts(), st, false));
                continue;
            }
            float[] p = st.pts();
            int n = p.length / 2;
            List<Float> cur = new ArrayList<>();
            boolean curGate = false;
            for (int i = 0; i < n; i++) {
                double dx = p[i * 2] - ring.x(), dy = p[i * 2 + 1] - ring.y();
                double d = Math.hypot(dx, dy);
                double da = Math.atan2(dy, dx) - AT;
                da = Math.atan2(Math.sin(da), Math.cos(da));
                boolean gate = Math.abs(da) <= HALF_ARC && Math.abs(d - ring.r()) <= Math.max(0.12 * ring.r(), PageService.PAGE_INK * 3);
                if (i > 0 && gate != curGate) {
                    flush(out, cur, st, curGate, ring);
                    cur = new ArrayList<>();
                }
                curGate = gate;
                cur.add(p[i * 2]);
                cur.add(p[i * 2 + 1]);
            }
            flush(out, cur, st, curGate, ring);
        }
        return out;
    }

    private static void flush(List<Piece> out, List<Float> cur, PageStroke st, boolean gate, Ring ring) {
        if (cur.size() < 4) return;
        float[] f = new float[cur.size()];
        for (int i = 0; i < f.length; i++) f[i] = cur.get(i);
        if (gate) {
            // slid straight out from the ring's middle
            float ox = (float) (Math.cos(AT) * ring.r() * SLIDE), oy = (float) (Math.sin(AT) * ring.r() * SLIDE);
            for (int i = 0; i + 1 < f.length; i += 2) { f[i] += ox; f[i + 1] += oy; }
        }
        out.add(new Piece(f, st, gate));
    }
}
