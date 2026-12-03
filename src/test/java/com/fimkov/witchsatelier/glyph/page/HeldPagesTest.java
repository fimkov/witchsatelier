package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Which pages hold their spell, and how a held spell knows its page again. */
class HeldPagesTest {
    @Test
    void loosePagesHoldLastingSpellsAndSpendTheRest() {
        assertEquals(HeldPages.Outcome.HOLD, HeldPages.outcome(PageKind.PAPER, true));
        assertEquals(HeldPages.Outcome.HOLD, HeldPages.outcome(PageKind.TORN_PAGE, true));
        assertEquals(HeldPages.Outcome.BURN, HeldPages.outcome(PageKind.PAPER, false));
        assertEquals(HeldPages.Outcome.BURN, HeldPages.outcome(PageKind.TORN_PAGE, false));
    }

    @Test
    void aQuirePageHoldsLastingSpellsAndIsWipedAndTurnedByTheRest() {
        assertEquals(HeldPages.Outcome.HOLD, HeldPages.outcome(PageKind.PALM_QUIRE, true));
        assertEquals(HeldPages.Outcome.TURN, HeldPages.outcome(PageKind.PALM_QUIRE, false));
    }

    @Test
    void boundAndWornPagesNeverHold() {
        for (PageKind k : new PageKind[]{PageKind.BOOK, PageKind.BOOTS, PageKind.PLATE, PageKind.GRIMOIRE}) {
            assertEquals(false, HeldPages.holding(k), k.name());
            assertNotEquals(HeldPages.Outcome.HOLD, HeldPages.outcome(k, true), k.name());
        }
    }

    @Test
    void aPageIsKnownByItsDrawingNotByTheObject() {
        Page a = new Page(List.of(new PageStroke(new float[]{0, 0, 0.5f, 0.5f}, InkType.CONJURING)));
        Page same = new Page(List.of(new PageStroke(new float[]{0, 0, 0.5f, 0.5f}, InkType.CONJURING)));
        Page rubbed = new Page(List.of());
        Page redrawn = new Page(List.of(new PageStroke(new float[]{0, 0, 0.5f, 0.51f}, InkType.CONJURING)));
        Page otherInk = new Page(List.of(new PageStroke(new float[]{0, 0, 0.5f, 0.5f}, InkType.WATERPROOF)));
        assertEquals(a, same);
        assertNotEquals(a, rubbed);
        assertNotEquals(a, redrawn);
        assertNotEquals(a, otherInk);
    }
}
