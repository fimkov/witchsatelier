package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Levitation drawn as a caret and a separate dash, the way a Pyreball on a Glyph Plate was drawn when it read as a
 * Fire beam and set a forest alight. Each sign must still read as Levitation, never as Column (a beam) or as a loose
 * Direction (also a beam).
 */
class ArrowSignTest {
    private static List<Pt> line(double x0, double y0, double x1, double y1) {
        List<Pt> s = new ArrayList<>();
        int n = Math.max(2, (int) Math.ceil(Math.hypot(x1 - x0, y1 - y0) / 0.008));
        for (int i = 0; i <= n; i++) s.add(new Pt(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n));
        return s;
    }

    private static List<Pt> poly(double... xy) {
        List<Pt> s = new ArrayList<>();
        for (int i = 0; i + 3 < xy.length; i += 2) {
            List<Pt> seg = line(xy[i], xy[i + 1], xy[i + 2], xy[i + 3]);
            if (!s.isEmpty()) seg.remove(0);
            s.addAll(seg);
        }
        return s;
    }

    private static List<Pt> ring(double r) {
        List<Pt> s = new ArrayList<>();
        int n = (int) Math.ceil(Math.PI * 2 * r / 0.01);
        for (int i = 0; i <= n + 3; i++) {
            double a = Math.PI * 2 * i / n + 0.3;
            s.add(new Pt(Math.cos(a) * r, Math.sin(a) * r));
        }
        return s;
    }

    private static List<List<Pt>> place(List<List<Pt>> t, Pt at, double size, double rot, Random rnd, double jit) {
        List<List<Pt>> out = new ArrayList<>();
        for (var s : t) {
            List<Pt> q = new ArrayList<>();
            double dx = rnd.nextGaussian() * jit, dy = rnd.nextGaussian() * jit;
            for (Pt p : s) {
                Pt r = p.rotate(rot).scale(size / 2).plus(at);
                q.add(new Pt(r.x() + dx + rnd.nextGaussian() * jit * 0.3, r.y() + dy + rnd.nextGaussian() * jit * 0.3));
            }
            out.add(q);
        }
        return out;
    }

    /** Fire with four signs drawn from {@code sign} at the grimoire's places, on a ring of radius {@code radius}. */
    private static List<List<Pt>> fireWith(List<List<Pt>> sign, double radius, long seed) {
        Random rnd = new Random(seed);
        double k = radius / GlyphLibrary.OUTER_RADIUS;
        List<List<Pt>> out = new ArrayList<>();
        out.add(ring(radius));
        out.addAll(place(Templates.SIGILS.get(0).strokes(), new Pt(0, 0), 0.55 * k, 0, rnd, 0.004));
        for (int i = 0; i < 4; i++) {
            double pos = Math.toRadians(45 + i * 90);
            out.addAll(place(sign, new Pt(Math.cos(pos) * radius * 0.62, Math.sin(pos) * radius * 0.62), 0.28 * k, pos - Math.PI / 2, rnd, 0.004));
        }
        return out;
    }

    private static final List<List<Pt>> ARM_INTO_STEM = List.of(poly(-0.4, 0.6, 0, 1, 0, -1), line(-0.4, -1, 0.4, -1));
    private static final List<List<Pt>> OTHER_ARM_INTO_STEM = List.of(poly(0.4, 0.6, 0, 1, 0, -1), line(0.4, -1, -0.4, -1));
    private static final List<List<Pt>> CARET_AND_DASH = List.of(poly(-0.4, 0.6, 0, 1, 0.4, 0.6), line(-0.4, -1, 0.4, -1));
    private static final List<List<Pt>> COLUMN = List.of(line(0, -1, 0, 1), line(-0.5, 1, 0.5, 1));

    private static void readsAsPyreball(List<List<Pt>> sign, String what, double... radii) {
        List<String> wrong = new ArrayList<>();
        for (double radius : radii) {
            for (long seed = 0; seed < 6; seed++) {
                GlyphReading r = GlyphAnalyzer.analyze(fireWith(sign, radius, seed), PageService.PAGE_INK);
                if (!r.closed() || r.sigil() != Sigil.FIRE || r.count(SignType.LEVITATION) != 4 || r.signs().size() != 4)
                    wrong.add("r=" + radius + " seed=" + seed + ": " + r.describe());
            }
        }
        assertTrue(wrong.isEmpty(), what + " misread:\n" + String.join("\n", wrong));
    }

    @Test
    void anArrowheadWithOneArmIsStillLevitation() {
        readsAsPyreball(ARM_INTO_STEM, "one arm into the stem", 0.85, 0.6, 0.45);
        readsAsPyreball(OTHER_ARM_INTO_STEM, "the other arm into the stem", 0.85, 0.6, 0.45);
    }

    /** On a ring much smaller than the grimoire's, a stemless sign's dash crowds into the sigil and is lost to it. */
    @Test
    void aCaretOverADashIsLevitation() {
        readsAsPyreball(CARET_AND_DASH, "caret over a dash", 0.85, 0.6);
    }

    @Test
    void columnsStillReadAsColumns() {
        for (double radius : new double[]{0.85, 0.6}) {
            for (long seed = 0; seed < 6; seed++) {
                GlyphReading r = GlyphAnalyzer.analyze(fireWith(COLUMN, radius, seed), PageService.PAGE_INK);
                assertEquals(4, r.count(SignType.COLUMN), r.describe());
            }
        }
    }

    @Test
    void lonelyCaretsStayDirections() {
        List<List<Pt>> caret = List.of(poly(-0.4, 0.6, 0, 1, 0.4, 0.6));
        GlyphReading r = GlyphAnalyzer.analyze(fireWith(caret, 0.85, 1), PageService.PAGE_INK);
        assertEquals(4, r.count(SignType.DIRECTION), r.describe());
        assertEquals(0, r.count(SignType.LEVITATION), r.describe());
    }
}
