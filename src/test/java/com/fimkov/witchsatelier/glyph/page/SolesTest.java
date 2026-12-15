package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The soles are a canvas of their own shape: the boots' guide glyph fits on them. */
class SolesTest {
    private static double onSoles(PageKind.Soles soles, float scale) {
        GlyphSketch g = new GlyphSketch(new Pt(0, 0), GlyphLibrary.OUTER_RADIUS).ring(0, 360).sigil(Sigil.WIND, 0.55)
                .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.28, 45);
        int on = 0, all = 0;
        for (double[] d : g.strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            for (float[] part : PageKind.splitForSoles(f, scale)) {
                for (int i = 0; i + 1 < part.length; i += 2) {
                    all++;
                    if (soles.contains(part[i], part[i + 1])) on++;
                }
            }
        }
        return on / (double) all;
    }

    @Test
    void theGuideFitsTheSoles() {
        double plain = onSoles(PageKind.Soles.PLAIN, PageKind.Soles.PLAIN.guideScale());
        assertTrue(plain >= 0.99, "plain guide on plain soles: " + plain);
    }
}
