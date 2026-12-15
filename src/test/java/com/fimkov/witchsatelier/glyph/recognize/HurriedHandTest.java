package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The failure modes the 1.9.0 recognition benchmark found (see {@link RecognitionBench}), read under template version 3,
 * and the same drawings under version 2, which keeps the reading glyphs drawn before 1.9.0 had.
 */
class HurriedHandTest {
    static final double INK = 1.0 / 16;
    static final int BEFORE = 2;

    private static List<List<Pt>> load(String resource) throws Exception {
        List<List<Pt>> strokes = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(HurriedHandTest.class.getResource("/drawings/" + resource).toURI()))) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] t = line.trim().split(" ");
            List<Pt> s = new ArrayList<>();
            for (int i = 0; i + 1 < t.length; i += 2) s.add(new Pt(Double.parseDouble(t[i]), Double.parseDouble(t[i + 1])));
            strokes.add(s);
        }
        return strokes;
    }

    @Test
    void aRingInUnevenPiecesCloses() throws Exception {
        // three pieces of a ring that drifts outwards as it goes round: no single circle fits them as tightly as one stroke
        var strokes = load("ring_uneven_pieces_fire.txt");
        GlyphReading r = GlyphAnalyzer.analyze(strokes, INK);
        assertTrue(r.closed(), r.describe());
        assertEquals(Sigil.FIRE, r.sigil(), r.describe());
        assertTrue(r.signs().isEmpty(), "a piece of the ring is no sign: " + r.describe());
        assertFalse(GlyphAnalyzer.analyze(strokes, INK, BEFORE).closed(), "drawn under version 2 it reads as it did");
    }

    @Test
    void piecesMeetingWithASmallGapClose() throws Exception {
        // two halves whose ends miss each other by under an eighth of the radius, as a one-stroke ring's ends may
        var strokes = load("ring_pieces_small_gap_fire.txt");
        GlyphReading r = GlyphAnalyzer.analyze(strokes, INK);
        assertTrue(r.closed(), r.describe());
        assertEquals(Sigil.FIRE, r.sigil(), r.describe());
        assertFalse(GlyphAnalyzer.analyze(strokes, INK, BEFORE).closed(), "drawn under version 2 it reads as it did");
    }

    @Test
    void piecesWithAWideGapStayOpen() {
        for (int seed = 0; seed < 6; seed++) {
            double r = 1 + seed * 0.3, gap = 25 + seed * 3;
            Drawing d = new Drawing(seed, 0.01).ring(new Pt(0, 0), r, 10, 180).ring(new Pt(0, 0), r, 180 + gap, 370);
            GlyphReading g = GlyphAnalyzer.analyze(d.strokes, INK);
            assertFalse(g.closed(), "a gap of " + gap + " degrees is open: " + g.describe());
        }
    }

    @Test
    void anUnfinishedRingStaysOpen() {
        for (int seed = 0; seed < 6; seed++) {
            double r = 1 + seed * 0.3, sweep = 300 + seed * 6;
            Drawing d = new Drawing(seed, 0.01).ring(new Pt(0, 0), r, 0, sweep);
            GlyphReading g = GlyphAnalyzer.analyze(d.strokes, INK);
            assertFalse(g.closed(), "a ring of " + sweep + " degrees is open: " + g.describe());
        }
    }

    @Test
    void aPieceDrawnAcrossTheRingIsNoPartOfIt() {
        // a long curved stroke from the rim to the rim through the inside (a lune's arc) does not carry the ring on
        // the ring's own ends meet right where the arc leaves the rim (about 39 degrees round)
        Drawing d = new Drawing(3, 0.01).ring(new Pt(0, 0), 1.5, 39, 404);
        List<Pt> arc = new ArrayList<>();
        for (int i = 0; i <= 141; i++) {
            double a = Math.toRadians(109.5 + i);
            arc.add(new Pt(1.5 + Math.cos(a), Math.sin(a)));
        }
        d.strokes.add(arc);
        GlyphReading g = GlyphAnalyzer.analyze(d.strokes, INK);
        assertTrue(g.closed(), g.describe());
        assertFalse(g.ring().strokes().contains(1), "the arc across is not ring: " + g.describe());
    }

    @Test
    void aHurriedWindWithoutDotsIsWind() throws Exception {
        // its side ticks fan out like the arrow fans of Aeriforms, but Aeriforms has four dots and this has none
        var strokes = load("wind_hurried_ticks_no_dots.txt");
        GlyphReading r = GlyphAnalyzer.analyzeFromAnySide(strokes, INK, 0);
        assertTrue(r.closed(), r.describe());
        assertEquals(Sigil.WIND, r.sigil(), r.describe());
        assertEquals(Sigil.AERIFORMS, GlyphAnalyzer.analyzeFromAnySide(strokes, INK, 0, BEFORE).sigil(),
                "drawn under version 2 it reads as it did");
    }

    @Test
    void anAeriformsWithItsDotsStaysAeriforms() {
        int ok = 0;
        for (int seed = 0; seed < 8; seed++) {
            Scribe s = new Scribe(seed * 101L, Scribe.CAREFUL);
            s.glyph(1.4, 0, Scribe.sigil(Sigil.AERIFORMS), seed % 2 == 0 ? List.of() : List.of(SignType.COLUMN, SignType.COLUMN, SignType.COLUMN, SignType.COLUMN));
            GlyphReading r = GlyphAnalyzer.analyze(s.strokes, INK);
            if (r.sigil() == Sigil.AERIFORMS) ok++;
        }
        assertTrue(ok >= 7, "careful Aeriforms read right only " + ok + " of 8");
    }

    @Test
    void ringsDrawnByHurriedHandsClose() {
        // the benchmark's ordinary hand: gaps and overshoots where the ends meet, rings in two or three pieces
        int closed = 0, n = 40;
        for (int seed = 0; seed < n; seed++) {
            Scribe s = new Scribe(7_000L + seed, Scribe.ORDINARY);
            s.radius = 0.6 + (seed % 10) * 0.2;
            s.ring(s.radius, 360);
            if (GlyphAnalyzer.analyze(s.strokes, INK).closed()) closed++;
        }
        assertTrue(closed >= n * 0.95, "only " + closed + " of " + n + " rings closed");
    }
}
