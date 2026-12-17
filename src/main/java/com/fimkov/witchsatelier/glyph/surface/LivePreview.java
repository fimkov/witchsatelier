package com.fimkov.witchsatelier.glyph.surface;

import java.util.Arrays;

/**
 * Another player's stroke as it is being drawn, built up from the live batches the server relays.
 * It holds at most {@link InkStroke#MAX_POINTS} points and is dropped once the stroke is committed,
 * cancelled, or has gone quiet for {@link #QUIET_MS}.
 */
public final class LivePreview {
    /** How long a preview survives without any batch or keep-alive. */
    public static final long QUIET_MS = 3000;

    private final SurfacePlane plane;
    private final int color;
    private final int width;
    private double[] uv = new double[64];
    private int n;
    private long seen;

    public LivePreview(SurfacePlane plane, int color, int width, long now) {
        this.plane = plane;
        this.color = color;
        this.width = width;
        this.seen = now;
    }

    /** Appends a batch given as offsets from ({@code au}, {@code av}); points past the cap are ignored. */
    public void append(int au, int av, float[] rel, long now) {
        seen = now;
        int add = Math.min(rel.length / 2, InkStroke.MAX_POINTS - n);
        if (add <= 0) return;
        if ((n + add) * 2 > uv.length) uv = Arrays.copyOf(uv, Math.max(uv.length * 2, (n + add) * 2));
        for (int i = 0; i < add; i++) {
            uv[(n + i) * 2] = au + (double) rel[i * 2];
            uv[(n + i) * 2 + 1] = av + (double) rel[i * 2 + 1];
        }
        n += add;
    }

    /** Whether this preview may keep the batch: same plane, colour and width, or the batch has to start a new one. */
    public boolean continues(SurfacePlane on, int c, int brushWidth) {
        return plane.equals(on) && color == c && width == brushWidth;
    }

    public boolean stale(long now) {
        return now - seen > QUIET_MS;
    }

    public SurfacePlane plane() { return plane; }
    public int color() { return color; }
    public int width() { return width; }
    public int size() { return n; }
    /** The points as u, v pairs; only the first {@link #size()} pairs are meaningful. */
    public double[] uv() { return uv; }
}
