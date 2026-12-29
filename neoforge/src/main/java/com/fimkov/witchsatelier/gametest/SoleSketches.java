package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.Templates;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Wind Underfoot laid on a pair of soles, as the boots' drawing screen stores it: once with care and once in a hurry.
 * Shared by the boots GameTests and the unit tests that check both still read as flight, so it keeps to plain
 * coordinates (unit tests run without the game's classes): each stroke is x, y pairs in sole-page units.
 */
public final class SoleSketches {
    private SoleSketches() {}

    /** The soles' share of the page a ring is drawn at, as the boots' guide draws it. */
    public static final float SCALE = 0.82f;

    /**
     * Sylph shoes as they are drawn now, two seals: the flight seal under the forefoot (if {@code toe}) and a ring round
     * the sigil of wind on the heels (if {@code heel}), at the sizes the plain soles' guides draw them.
     */
    public static List<float[]> twoSeals(boolean toe, boolean heel) {
        PageKind.Soles soles = PageKind.Soles.PLAIN;
        List<float[]> out = new ArrayList<>();
        if (toe) {
            GlyphSketch g = new GlyphSketch(new Pt(0, soles.toeCentre()), soles.toeRadius()).ring(0, 360).sigil(Sigil.WIND, 0.55)
                    .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.28, 45);
            out.addAll(split(g.strokes));
        }
        if (heel) {
            // traced from the guide the drawing screen shows on the heels
            double k = soles.heelRadius() / com.fimkov.witchsatelier.glyph.page.GlyphLibrary.OUTER_RADIUS;
            List<double[]> g = new ArrayList<>();
            for (var st : com.fimkov.witchsatelier.glyph.page.GlyphLibrary.fresh(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.SYLPH_HEEL).strokes()) {
                double[] d = new double[st.pts().length];
                for (int i = 0; i + 1 < d.length; i += 2) { d[i] = st.pts()[i] * k; d[i + 1] = st.pts()[i + 1] * k + soles.heelCentre(); }
                g.add(d);
            }
            out.addAll(split(g));
        }
        return out;
    }

    private static List<float[]> split(List<double[]> strokes) {
        List<float[]> out = new ArrayList<>();
        for (double[] d : strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            out.addAll(PageKind.splitForSoles(f, 1));
        }
        return out;
    }

    /** A round ring and four Levitation signs evenly set, cleanly drawn. */
    public static List<float[]> neat() {
        GlyphSketch g = new GlyphSketch(new Pt(0, 0), 0.85).ring(0, 360).sigil(Sigil.WIND, 0.55)
                .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.28, 45);
        return onSoles(g.strokes);
    }

    /**
     * The same glyph drawn in a hurry: a squashed, wobbling ring and the four signs crowded towards one side.
     * It still reads as flight, but nothing about it is neat.
     */
    public static List<float[]> sloppy() {
        // drawn before the canon shapes (template version 1): shoes like these are on players' feet already
        return Templates.readingAs(1, SoleSketches::sloppyNow);
    }

    private static List<float[]> sloppyNow() {
        List<double[]> strokes = new ArrayList<>();
        strokes.add(eggRing(0.85, 0.09, 0.03));
        GlyphSketch mid = new GlyphSketch(new Pt(0, 0), 0.85).sigil(Sigil.WIND, 0.55);
        strokes.addAll(mid.strokes);
        double[] at = {20, 60, 130, 205};
        double[] size = {0.28, 0.25, 0.29, 0.25};
        Random shake = new Random(7);
        for (int k = 0; k < at.length; k++) strokes.addAll(sign(SignType.LEVITATION, at[k], 0.85 * (0.6 + 0.03 * k), size[k], shake));
        return onSoles(strokes);
    }

    /** Glyph strokes in whole-page coordinates, cut and spread over the two soles. */
    public static List<float[]> onSoles(List<double[]> strokes) {
        List<float[]> halves = new ArrayList<>();
        for (double[] d : strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            halves.addAll(PageKind.splitForSoles(f, SCALE));
        }
        return halves;
    }

    /** How much a hurried hand shakes, in page units. */
    static final double SHAKE = 0.005;

    private static double[] eggRing(double radius, double squash, double wobble) {
        int n = 180;
        double[] f = new double[(n + 1) * 2];
        for (int i = 0; i <= n; i++) {
            double a = Math.toRadians(-10 + 372.0 * i / n);
            double r = radius * (1 + squash * Math.cos(2 * a) + wobble * Math.sin(3 * a + 0.7));
            f[i * 2] = Math.cos(a) * r;
            f[i * 2 + 1] = Math.sin(a) * r + 0.04;
        }
        return f;
    }

    private static List<double[]> sign(SignType type, double deg, double dist, double size, Random shake) {
        var t = Templates.signs().stream().filter(x -> x.sign() == type && !x.reversed()).findFirst().orElseThrow();
        double pos = Math.toRadians(deg), rot = pos - Math.PI / 2;
        Pt at = new Pt(Math.cos(pos) * dist, Math.sin(pos) * dist);
        List<double[]> out = new ArrayList<>();
        for (List<Pt> s : t.strokes()) {
            double[] f = new double[s.size() * 2];
            for (int i = 0; i < s.size(); i++) {
                Pt q = s.get(i);
                Pt p = new Pt(q.x(), q.y()).rotate(rot).scale(size / 2).plus(at);
                p = new Pt(p.x() + shake.nextGaussian() * SHAKE, p.y() + shake.nextGaussian() * SHAKE);
                f[i * 2] = p.x();
                f[i * 2 + 1] = p.y();
            }
            out.add(f);
        }
        return out;
    }
}
