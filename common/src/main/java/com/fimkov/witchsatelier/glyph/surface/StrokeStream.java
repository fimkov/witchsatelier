package com.fimkov.witchsatelier.glyph.surface;


/**
 * Decides which freshly drawn points of a stroke go out live, and when: a small batch every few ticks
 * while the pen moves, a bare keep-alive while it rests on the surface, never more than {@link #MAX_BATCH}
 * points at once. The finished stroke still goes to the server whole; this only feeds the preview that
 * players nearby watch being drawn.
 */
public final class StrokeStream {
    /** Ticks between batches. */
    public static final int EVERY = 3;
    /** Ticks a resting pen may stay silent before a keep-alive tells watchers the stroke is still open. */
    public static final int KEEP_ALIVE = 20;
    /** Most points one batch carries; the rest wait for the next batch. */
    public static final int MAX_BATCH = 96;

    /** Points {@code [from, to)} of the stroke drawn so far; {@code fresh} starts a new preview. Empty is a keep-alive. */
    public record Batch(int from, int to, boolean fresh) {
        public boolean empty() { return to <= from; }
    }

    private int sent;
    private boolean open;
    private int ticks, idle;

    /** Called once a tick with the stroke's point count; returns the batch to send now, or null. */
    public Batch tick(int count) {
        if (count < sent) restart();
        if (++ticks < EVERY) return null;
        ticks = 0;
        if (count > sent) {
            int to = Math.min(count, sent + MAX_BATCH);
            Batch b = new Batch(sent, to, !open);
            sent = to;
            open = true;
            idle = 0;
            return b;
        }
        if (open && (idle += EVERY) >= KEEP_ALIVE) {
            idle = 0;
            return new Batch(sent, sent, false);
        }
        return null;
    }

    /** The stroke went to the server whole, or was abandoned: the next point starts a new preview. */
    public void restart() {
        sent = 0;
        open = false;
        ticks = 0;
        idle = 0;
    }

    /** Whether watchers are being shown a preview that has to be taken back if the stroke is abandoned. */
    public boolean open() {
        return open;
    }
}
