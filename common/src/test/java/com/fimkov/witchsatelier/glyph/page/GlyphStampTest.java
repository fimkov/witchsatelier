package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the Glyph Press copies and what a copy costs. */
class GlyphStampTest {
    private static GlyphPages plate(PageStroke... strokes) {
        return new GlyphPages(List.of(new Page(List.of(strokes))), 0);
    }

    @Test
    void aStampCostsWhatDrawingTheStrokesOnAPlateWould() {
        // a stroke one unit long: ceil(1 * 0.9 * 4) = 4; a dot still costs 1, as a pen charges it
        PageStroke line = new PageStroke(new float[]{0, 0, 1, 0}, InkType.CONJURING);
        PageStroke dot = new PageStroke(new float[]{0.2f, 0.2f}, InkType.CONJURING);
        assertEquals(4, GlyphStamp.inkCost(plate(line)));
        assertEquals(5, GlyphStamp.inkCost(plate(line, dot)));
        assertEquals(0, GlyphStamp.inkCost(GlyphPages.blank(1)));
    }

    @Test
    void aLibraryGlyphCostsAFewDozenUnitsSoABottlePrintsMany() {
        Page lantern = GlyphLibrary.draw(GlyphLibrary.byName("lantern"), net.minecraft.util.RandomSource.create(5), false, InkType.CONJURING);
        int cost = GlyphStamp.inkCost(new GlyphPages(List.of(lantern), 0));
        assertTrue(cost > 10 && cost < 1024, "cost " + cost);
    }

    @Test
    void aCopyInTheSameInkIsTheSamePages() {
        GlyphPages gp = plate(new PageStroke(new float[]{0, 0, 0.5f, 0.5f}, InkType.CONJURING));
        assertSame(gp, GlyphStamp.inked(gp, InkType.CONJURING));
    }

    @Test
    void aCopyInAnotherInkKeepsEveryPointButTakesThePressInk() {
        GlyphPages gp = plate(new PageStroke(new float[]{0, 0, 0.5f, 0.5f}, InkType.WATERPROOF),
                new PageStroke(new float[]{0.1f, -0.3f, 0.2f, 0.4f, 0.6f, 0.1f}, InkType.CONJURING));
        GlyphPages copy = GlyphStamp.inked(gp, InkType.LASTING);
        assertEquals(gp.current(), copy.current());
        assertEquals(gp.pages().size(), copy.pages().size());
        List<PageStroke> a = gp.page(0).strokes(), b = copy.page(0).strokes();
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertTrue(java.util.Arrays.equals(a.get(i).pts(), b.get(i).pts()));
            assertEquals(InkType.LASTING, b.get(i).ink());
        }
        // the template keeps its own ink
        assertEquals(InkType.WATERPROOF, gp.page(0).strokes().get(0).ink());
    }

    @Test
    void onlyDrawnPagesAreTemplates() {
        assertFalse(GlyphStamp.hasInk(GlyphPages.blank(1)));
        assertTrue(GlyphStamp.hasInk(plate(new PageStroke(new float[]{0, 0}, InkType.CONJURING))));
    }

    @Test
    void thePressTakesBottledInksButNotBlood() {
        assertTrue(GlyphStamp.pressable(InkType.CONJURING));
        assertTrue(GlyphStamp.pressable(InkType.WATERPROOF));
        assertTrue(GlyphStamp.pressable(InkType.LASTING));
        assertFalse(GlyphStamp.pressable(InkType.BLOOD));
        assertFalse(GlyphStamp.pressable(InkType.CHALK));
        assertFalse(GlyphStamp.pressable(InkType.SEARED));
    }
}
