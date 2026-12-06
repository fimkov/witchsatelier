package com.fimkov.witchsatelier.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveRubTest {
    @Test
    void theRubUnderWayShowsOnlyWhileTheRagIsDown() {
        assertTrue(LiveRub.shown(true, 3, 0, 0), "a rub under way rubs the page on screen");
        // a plate rubbed and drawn on again: the last rub point was kept, and new ink round it stayed hidden
        assertFalse(LiveRub.shown(false, 1, 0, 0), "a lifted rag rubs nothing more on screen");
        assertFalse(LiveRub.shown(true, 0, 0, 0), "no points, nothing to show");
        assertFalse(LiveRub.shown(true, 3, 1, 0), "a rub on another page does not show on this one");
    }
}
