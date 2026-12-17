package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.Templates;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The creative stamp lays every library glyph so that it reads as itself, wherever and however large it is put. */
class CreativeStampTest {
    private static List<List<Pt>> points(List<float[]> strokes) {
        List<List<Pt>> out = new ArrayList<>();
        for (float[] f : strokes) {
            List<Pt> q = new ArrayList<>();
            for (int i = 0; i + 1 < f.length; i += 2) q.add(new Pt(f[i], f[i + 1]));
            out.add(q);
        }
        return out;
    }

    private static void readsAsItself(double x, double y, double scale, double turn, double inkWidth) {
        List<String> wrong = new ArrayList<>();
        for (GlyphLibrary.Recipe r : GlyphStamp.stampable()) {
            GlyphReading g = GlyphAnalyzer.analyze(points(GlyphStamp.placed(r, x, y, scale, turn)), inkWidth, Templates.CURRENT);
            if (!g.closed() || !GlyphLibrary.readsAs(r, g)) wrong.add(r.name() + ": " + g.describe());
        }
        assertTrue(wrong.isEmpty(), "stamps that misread at scale " + scale + ": " + wrong);
    }

    @Test
    void everyGlyphStampedFullSizeOnAPageReadsAsItself() {
        readsAsItself(0, 0, 1, Math.PI / 2, PageService.PAGE_INK);
    }

    @Test
    void everyGlyphStampedSmallAndOffCentreOnAPageReadsAsItself() {
        readsAsItself(0.4, -0.3, 0.5, Math.PI / 2, PageService.PAGE_INK);
    }

    @Test
    void everyGlyphStampedOnAWallReadsAsItself() {
        // the stamp is turned upright to the reader (as the tracing guide is), so it is read upright here
        readsAsItself(3, -7, 2, Math.PI / 2, GlyphService.INK_WIDTH);
        readsAsItself(0, 0, 4, Math.PI / 2, GlyphService.INK_WIDTH);
    }

    @Test
    void theStampListsTheWholeLibraryForbiddenPagesLast() {
        List<GlyphLibrary.Recipe> all = GlyphStamp.stampable();
        assertEquals(GlyphLibrary.ALL.size() + GlyphLibrary.FORBIDDEN.size(), all.size());
        assertEquals(GlyphLibrary.FORBIDDEN.getLast(), all.getLast());
    }

    @Test
    void aStampIsMovedAndGrownAsAsked() {
        GlyphLibrary.Recipe lantern = GlyphLibrary.byName("lantern");
        List<float[]> a = GlyphStamp.placed(lantern, 0, 0, 1, Math.PI / 2), b = GlyphStamp.placed(lantern, 0.5, -0.25, 0.5, Math.PI / 2);
        for (int s = 0; s < a.size(); s++)
            for (int i = 0; i + 1 < a.get(s).length; i += 2) {
                assertEquals(a.get(s)[i] * 0.5 + 0.5, b.get(s)[i], 1e-5);
                assertEquals(a.get(s)[i + 1] * 0.5 - 0.25, b.get(s)[i + 1], 1e-5);
            }
    }
}
