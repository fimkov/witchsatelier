package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.StrokeWidth;

/** The local brush setting shared by page and block drawing. */
final class BrushSize {
    private static final int[] WIDTHS = {StrokeWidth.MIN, 50, 65, 80, StrokeWidth.FULL};
    private static int selected = 1;

    private BrushSize() {}

    static int width() {
        return WIDTHS[selected];
    }

    static void scroll(double delta) {
        selected = Math.clamp(selected + (delta > 0 ? 1 : -1), 0, WIDTHS.length - 1);
    }
}
