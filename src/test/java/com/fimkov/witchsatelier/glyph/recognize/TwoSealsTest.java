package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sylph shoes carry two seals: the flight seal under the forefoot and the small one on the heels. Both must read. */
class TwoSealsTest {
    /** A hand-drawn recipe, its ring {@code radius} round ({@code y}, 0) on the joined soles, split over the two soles. */
    private static List<float[]> onSoles(GlyphLibrary.Recipe recipe, long seed, double radius, double y) {
        HandDrawn h = new HandDrawn(seed, 0.7);
        h.recipe(recipe, GlyphLibrary.OUTER_RADIUS, 0);
        double k = radius / GlyphLibrary.OUTER_RADIUS;
        List<float[]> out = new ArrayList<>();
        for (List<Pt> s : h.strokes) {
            float[] f = new float[s.size() * 2];
            for (int i = 0; i < s.size(); i++) { f[i * 2] = (float) (s.get(i).x() * k); f[i * 2 + 1] = (float) (s.get(i).y() * k + y); }
            out.addAll(PageKind.splitForSoles(f, 1));
        }
        return out;
    }

    private static List<List<Pt>> joined(List<float[]> strokes) {
        List<List<Pt>> pts = new ArrayList<>();
        for (float[] f : strokes) {
            List<Pt> q = new ArrayList<>();
            for (int i = 0; i + 1 < f.length; i += 2) q.add(new Pt(f[i], f[i + 1]));
            pts.add(q);
        }
        return PageKind.joinSoles(pts);
    }

    @Test
    void forefootAndHeelSealsBothRead() {
        GlyphLibrary.Recipe flight = GlyphLibrary.byName("wind_underfoot");
        for (PageKind.Soles soles : List.of(PageKind.Soles.PLAIN, PageKind.Soles.REINFORCED)) {
            int toes = 0, heels = 0, stray = 0, n = 30;
            for (long seed = 0; seed < n; seed++) {
                List<float[]> all = new ArrayList<>(onSoles(flight, seed, soles.toeRadius(), soles.toeCentre()));
                all.addAll(onSoles(GlyphLibrary.SYLPH_HEEL, seed + 100, soles.heelRadius(), soles.heelCentre()));
                List<float[]> toe = new ArrayList<>(), heel = new ArrayList<>();
                for (float[] f : all) (soles.onHeel(f) ? heel : toe).add(f);
                GlyphReading t = GlyphAnalyzer.analyze(joined(toe), 0.035);
                if (t.closed() && GlyphLibrary.readsAs(flight, t)) toes++;
                GlyphReading h = GlyphAnalyzer.analyze(joined(heel), 0.035);
                if (h.closed() && h.sigil() == Sigil.WIND) heels++;
                // no stroke of the forefoot seal may fall to the heels
                for (float[] f : onSoles(flight, seed, soles.toeRadius(), soles.toeCentre())) if (soles.onHeel(f)) stray++;
            }
            System.out.println(soles + ": forefoot seals read " + toes + "/" + n + ", heel seals " + heels + "/" + n + ", strays " + stray);
            assertTrue(toes >= n * 0.6, "forefoot seals read only " + toes + "/" + n);
            assertTrue(heels >= n * 0.6, "heel seals read only " + heels + "/" + n);
            assertTrue(stray == 0, stray + " forefoot strokes fell to the heels");
        }
    }
}
