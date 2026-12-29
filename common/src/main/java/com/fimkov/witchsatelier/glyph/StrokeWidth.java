package com.fimkov.witchsatelier.glyph;


/** Width as a percentage of the original ink line. */
public final class StrokeWidth {
    public static final int MIN = 35, FULL = 100;
    /** The broadest line there is: no pen draws it, only what is painted on a wall by the world itself. */
    public static final int BROAD = 250;

    private StrokeWidth() {}

    public static int clamp(int width) {
        return Math.clamp(width, MIN, FULL);
    }

    public static float scale(int width) {
        return Math.clamp(width, MIN, BROAD) / (float) FULL;
    }
}
