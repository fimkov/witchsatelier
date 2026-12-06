package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.gametest.SoleSketches;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.spell.SoaringSpeed;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Neatness on the soles: a careful hand flies faster than a hurried one, and both still fly. */
class SoleNeatnessTest {
    private static final GlyphLibrary.Recipe FLIGHT = GlyphLibrary.byName("wind_underfoot");

    private static GlyphReading read(List<float[]> soles) {
        return read(soles, com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT);
    }

    private static GlyphReading read(List<float[]> soles, int version) {
        List<List<Pt>> strokes = new ArrayList<>();
        for (float[] f : soles) {
            List<Pt> s = new ArrayList<>();
            for (int i = 0; i + 1 < f.length; i += 2) s.add(new Pt(f[i], f[i + 1]));
            strokes.add(s);
        }
        return GlyphAnalyzer.analyze(PageKind.joinSoles(strokes), 0.035, version);
    }

    private static GlyphReading handDrawn(long seed, double sloppiness) {
        HandDrawn h = new HandDrawn(seed, sloppiness);
        h.recipe(FLIGHT, 0.85, 0);
        List<double[]> flat = new ArrayList<>();
        for (List<Pt> s : h.strokes) {
            double[] d = new double[s.size() * 2];
            for (int i = 0; i < s.size(); i++) { d[i * 2] = s.get(i).x(); d[i * 2 + 1] = s.get(i).y(); }
            flat.add(d);
        }
        return read(SoleSketches.onSoles(flat));
    }

    @Test
    void theCarefulSketchIsNeatAndTheHurriedOneIsNot() {
        // the hurried sketch is an old pair of shoes, drawn under the version 1 shapes
        GlyphReading neat = read(SoleSketches.neat()), sloppy = read(SoleSketches.sloppy(), 1);
        System.out.printf("neat sketch:   %.2f  %s%n", SoaringSpeed.neatness(neat), neat.describe());
        System.out.printf("sloppy sketch: %.2f  %s%n", SoaringSpeed.neatness(sloppy), sloppy.describe());
        assertTrue(neat.closed() && GlyphLibrary.readsAs(FLIGHT, neat), "the careful sketch must fly: " + neat.describe());
        assertTrue(sloppy.closed() && GlyphLibrary.readsAs(FLIGHT, sloppy), "the hurried sketch must still fly: " + sloppy.describe());
        assertTrue(SoaringSpeed.neatness(neat) >= 0.9, "careful sketch only " + SoaringSpeed.neatness(neat));
        assertTrue(SoaringSpeed.neatness(sloppy) <= 0.05, "hurried sketch earns " + SoaringSpeed.neatness(sloppy));
    }

    @Test
    void steadierHandsFlyFaster() {
        double[] levels = {0.2, 0.5, 0.8, 1.2, 1.6};
        double[] mean = new double[levels.length];
        for (int l = 0; l < levels.length; l++) {
            int n = 0;
            double sum = 0, round = 0, sym = 0, clean = 0;
            for (long seed = 0; seed < 40; seed++) {
                GlyphReading r = handDrawn(seed, levels[l]);
                if (!r.closed() || !GlyphLibrary.readsAs(FLIGHT, r)) continue;
                n++;
                sum += SoaringSpeed.neatness(r);
                round += r.ring().roundness();
                sym += r.symmetry();
                clean += r.neatness();
            }
            mean[l] = n == 0 ? 0 : sum / n;
            System.out.printf("sloppiness %.1f: %d/40 fly, neatness %.2f (round %.3f sym %.2f clean %.2f) -> %.1f b/s%n", levels[l], n, mean[l],
                    round / Math.max(1, n), sym / Math.max(1, n), clean / Math.max(1, n),
                    SoaringSpeed.blocksPerSecond(SoaringSpeed.blocksPerTick(mean[l], 0, 0)));
        }
        for (int l = 1; l < levels.length; l++) assertTrue(mean[l] <= mean[l - 1] + 0.03, "neatness should fall as the hand shakes: " + java.util.Arrays.toString(mean));
        assertTrue(mean[0] >= 0.85, "a steady hand should earn most of it: " + mean[0]);
        assertTrue(mean[mean.length - 1] <= 0.35, "a shaking hand should earn little: " + mean[mean.length - 1]);
    }
}
