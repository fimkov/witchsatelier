package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.*;

@org.junit.jupiter.api.Tag("corpus")
class AwakeningGlyphsTest {
    static final List<GlyphLibrary.Recipe> GLYPHS = new ArrayList<>();
    static {
        String[][] rows = {
                {"WATER", "REPETITION", "4"}, {"LIGHT", "FLOAT", "4"}, {"-WINDOW", "PULL", "4"}, {"WATER", "COLUMN", "4"},
                {"WIND", "FLOAT", "4"}, {"-DIAMOND", "COLUMN", "4"}, {"LIGHT", "CONVERGENCE", "4"}, {"FIRE", "RADIAL", "4"},
                {"WATER", "CRUSH", "4"}, {"-VISION", "WEAVE", "4"}, {"WIND_UNDERFOOT", null, "0"}, {"EARTH", "LEVITATION", "4"},
                {"LIGHT", "WEAVE", "4"}, {"LIGHT", "PULL", "4"}, {"WATER", "PULL", "4"},
                {"-WINDOW", "DIRECTION", "4"}, {"LIGHT", "DIRECTION", "4"}, {"WIND", "BIRD", "2"}};
        for (String[] r : rows) {
            int n = Integer.parseInt(r[2]);
            List<GlyphLibrary.Signs> signs = r[1] == null ? List.of()
                    : List.of(new GlyphLibrary.Signs(SignType.valueOf(r[1]), n, n == 2 ? 90 : 45, 0.28));
            if (r[0].startsWith("-")) GLYPHS.add(new GlyphLibrary.Recipe(r[0] + r[1], null, SignType.valueOf(r[0].substring(1)), 0.55, signs, null));
            else GLYPHS.add(new GlyphLibrary.Recipe(r[0] + r[1], Sigil.valueOf(r[0]), 0.55, signs));
        }
    }

    @Test
    void eachWakingGlyphReadsWhenCopiedOntoTheCanvas() {
        List<String> weak = new ArrayList<>();
        int total = 0, ok = 0;
        for (GlyphLibrary.Recipe g : GLYPHS) {
            int good = 0, n = 30;
            for (long seed = 0; seed < n; seed++) {
                HandDrawn h = new HandDrawn(seed, 0.8);
                h.recipe(g, 0.85, 0);
                GlyphReading r = GlyphAnalyzer.analyze(h.strokes, 0.035);
                if (r.closed() && GlyphLibrary.readsAs(g, r)) good++;
            }
            total += n;
            ok += good;
            if (good < n * 0.75) weak.add(g.name() + " " + good + "/" + n);
        }
        System.out.println("waking glyphs read right " + ok + "/" + total + "; weak: " + weak);
        assertTrue(weak.isEmpty(), "these read poorly: " + weak);
    }

    private static GlyphLibrary.Recipe glyph(String name) {
        return GLYPHS.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
    }

    /** The guide's strokes with every stroke of one sign (all strokes centred near {@code at}) left out. */
    private static List<List<Pt>> withoutSignAt(List<List<Pt>> strokes, Pt at, double reach) {
        List<List<Pt>> out = new ArrayList<>();
        for (var s : strokes) if (s.size() < 2 || PointCloud.centroid(s).dist(at) > reach) out.add(s);
        return out;
    }

    @Test
    void aTracedGuideWithOneSmudgedSignStillWakes() {
        GlyphLibrary.Recipe barrel = glyph("WATERREPETITION");
        var guide = GlyphLibrary.strokesOf(GlyphLibrary.fresh(barrel));
        double at = GlyphLibrary.OUTER_RADIUS * 0.62;
        Pt corner = new Pt(Math.cos(Math.toRadians(45)) * at, Math.sin(Math.toRadians(45)) * at);
        List<List<Pt>> smudged = withoutSignAt(guide, corner, 0.15);
        List<Pt> blob = new ArrayList<>();
        for (int a = 0; a <= 40; a++) blob.add(new Pt(corner.x() + Math.cos(a * 2.3) * 0.03, corner.y() + Math.sin(a * 1.7) * 0.03));
        smudged.add(blob);
        GlyphReading r = GlyphAnalyzer.analyze(smudged, 0.035);
        assertFalse(GlyphLibrary.readsAs(barrel, r), "one sign is a blob: " + r.describe());
        assertTrue(GlyphLibrary.readsNearlyAs(barrel, r), "three of four signs and the sigil are right: " + r.describe());

        Pt other = new Pt(-corner.x(), -corner.y());
        GlyphReading two = GlyphAnalyzer.analyze(withoutSignAt(smudged, other, 0.15), 0.035);
        assertFalse(GlyphLibrary.readsNearlyAs(barrel, two), "two signs lost: " + two.describe());
    }

    @Test
    void nearlyIsNeverAnotherArtifactsGlyph() {
        for (GlyphLibrary.Recipe g : GLYPHS) {
            for (long seed = 0; seed < 4; seed++) {
                HandDrawn h = new HandDrawn(seed, 0.8);
                h.recipe(g, 0.85, 0);
                GlyphReading r = GlyphAnalyzer.analyze(h.strokes, 0.035);
                for (GlyphLibrary.Recipe other : GLYPHS) {
                    if (other != g) assertFalse(GlyphLibrary.readsNearlyAs(other, r), g.name() + " wakes " + other.name() + ": " + r.describe());
                }
            }
        }
    }

    @Test
    void theGuideReadsWhenTracedWithAShakyHand() {
        for (GlyphLibrary.Recipe g : GLYPHS) {
            var guide = GlyphLibrary.strokesOf(GlyphLibrary.fresh(g));
            int good = 0, n = 12;
            for (long seed = 0; seed < n; seed++) {
                java.util.Random rnd = new java.util.Random(seed);
                List<List<Pt>> traced = new ArrayList<>();
                for (var s : guide) {
                    double dx = rnd.nextGaussian() * 0.005, dy = rnd.nextGaussian() * 0.005, ph = rnd.nextDouble() * 10;
                    List<Pt> q = new ArrayList<>();
                    for (int i = 0; i < s.size(); i++) {
                        Pt p = s.get(i);
                        q.add(new Pt(p.x() + dx + Math.sin(ph + i * 0.7) * 0.006, p.y() + dy + Math.cos(ph + i * 0.5) * 0.006));
                    }
                    traced.add(q);
                }
                if (GlyphLibrary.readsNearlyAs(g, GlyphAnalyzer.analyze(traced, 0.035))) good++;
            }
            assertTrue(good >= n - 1, g.name() + " traced reads " + good + "/" + n);
        }
    }
}
