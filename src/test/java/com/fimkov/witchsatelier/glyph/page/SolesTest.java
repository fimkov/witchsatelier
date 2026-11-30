package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reinforced soles are a bigger canvas: the boots' guide glyph, drawn larger, fits on them and not on plain soles. */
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
    void eachGuideFitsItsSoles() {
        double plain = onSoles(PageKind.Soles.PLAIN, PageKind.Soles.PLAIN.guideScale());
        double wide = onSoles(PageKind.Soles.REINFORCED, PageKind.Soles.REINFORCED.guideScale());
        System.out.printf("guide on plain soles %.3f, larger guide on reinforced soles %.3f%n", plain, wide);
        assertTrue(plain >= 0.99, "plain guide on plain soles: " + plain);
        assertTrue(wide >= 0.99, "reinforced guide on reinforced soles: " + wide);
    }

    @Test
    void theLargerRingOnlyFitsReinforcedSoles() {
        double cramped = onSoles(PageKind.Soles.PLAIN, PageKind.Soles.REINFORCED.guideScale());
        assertTrue(cramped < 0.97, "the larger guide should not fit plain soles: " + cramped);
        assertTrue(PageKind.Soles.REINFORCED.guideScale() > PageKind.Soles.PLAIN.guideScale());
    }

    @Test
    void reinforcedSolesStayWithinWhatTheServerTakes() {
        // PageService refuses page strokes further than MAX_COORD * 1.42 = 1.53 from the middle
        PageKind.Soles s = PageKind.Soles.REINFORCED;
        double far = 0;
        for (float y = -1.1f; y <= 1.1f; y += 0.005f) {
            float hw = s.halfWidth(y);
            if (hw > 0) far = Math.max(far, Math.hypot(s.centre() + hw, y));
        }
        assertTrue(far < 1.08 * 1.42, "reinforced soles reach " + far);
        int plain = 0, wide = 0;
        for (float x = -1.2f; x <= 1.2f; x += 0.01f) for (float y = -1.2f; y <= 1.2f; y += 0.01f) {
            if (PageKind.Soles.PLAIN.contains(x, y)) plain++;
            if (s.contains(x, y)) wide++;
        }
        System.out.printf("sole area: plain %d, reinforced %d (+%.0f%%)%n", plain, wide, 100.0 * (wide - plain) / plain);
        assertTrue(wide > plain * 1.15, "reinforced soles should give clearly more room: " + wide + " against " + plain);
    }
}
