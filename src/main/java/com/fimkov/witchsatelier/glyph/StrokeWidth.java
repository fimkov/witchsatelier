package com.fimkov.witchsatelier.glyph;

/** Width as a percentage of the original ink line. */
public final class StrokeWidth {
    public static final int MIN = 35, FULL = 100;

    private StrokeWidth() {}

    public static int clamp(int width) {
        return Math.clamp(width, MIN, FULL);
    }

    public static float scale(int width) {
        return clamp(width) / (float) FULL;
    }
}
