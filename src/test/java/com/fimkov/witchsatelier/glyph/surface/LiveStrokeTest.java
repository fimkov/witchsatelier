package com.fimkov.witchsatelier.glyph.surface;

import com.fimkov.witchsatelier.glyph.StrokeWidth;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.network.Payloads;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A stroke streams out in small, bounded batches while drawn, and watchers rebuild it point for point. */
class LiveStrokeTest {
    private static StrokeStream.Batch tickUntilBatch(StrokeStream s, int count) {
        for (int i = 0; i < StrokeStream.EVERY; i++) {
            StrokeStream.Batch b = s.tick(count);
            if (b != null) return b;
        }
        return null;
    }

    @Test
    void batchesComeEveryFewTicksAndPickUpWhereTheLastLeftOff() {
        StrokeStream s = new StrokeStream();
        assertNull(s.tick(5));
        assertNull(s.tick(8));
        StrokeStream.Batch first = s.tick(10);
        assertEquals(new StrokeStream.Batch(0, 10, true), first);
        StrokeStream.Batch next = tickUntilBatch(s, 14);
        assertEquals(new StrokeStream.Batch(10, 14, false), next);
    }

    @Test
    void aBatchIsNeverLargerThanTheCap() {
        StrokeStream s = new StrokeStream();
        int n = StrokeStream.MAX_BATCH * 2 + 7, covered = 0;
        for (int guard = 0; covered < n && guard < 100; guard++) {
            StrokeStream.Batch b = s.tick(n);
            if (b == null) continue;
            assertTrue(b.to() - b.from() <= StrokeStream.MAX_BATCH);
            assertEquals(covered, b.from());
            covered = b.to();
        }
        assertEquals(n, covered);
    }

    @Test
    void aRestingPenSendsKeepAlivesOnlyWhileAPreviewIsOpen() {
        StrokeStream s = new StrokeStream();
        for (int i = 0; i < StrokeStream.KEEP_ALIVE * 2; i++) assertNull(s.tick(0));
        assertTrue(tickUntilBatch(s, 3).fresh());
        int keepAlives = 0;
        for (int i = 0; i < StrokeStream.KEEP_ALIVE * 3; i++) {
            StrokeStream.Batch b = s.tick(3);
            if (b != null) {
                assertTrue(b.empty());
                keepAlives++;
            }
        }
        assertTrue(keepAlives >= 2 && keepAlives <= 4, "keep-alives: " + keepAlives);
    }

    @Test
    void afterTheStrokeIsSentWholeTheNextPointsStartAFreshPreview() {
        StrokeStream s = new StrokeStream();
        tickUntilBatch(s, 20);
        assertTrue(s.open());
        s.restart();
        assertFalse(s.open());
        assertEquals(new StrokeStream.Batch(0, 1, true), tickUntilBatch(s, 1));
    }

    @Test
    void watchersRebuildTheStrokeFromItsBatches() {
        SurfacePlane plane = new SurfacePlane(Direction.UP, 64);
        double[] uv = {10.25, -3.5, 10.5, -3.25, 11.75, -2.0, 12.0, -1.5};
        LivePreview live = new LivePreview(plane, 0xFF202020, 50, 0);
        for (int from = 0; from < 4; from += 2) {
            int au = (int) Math.floor(uv[from * 2]), av = (int) Math.floor(uv[from * 2 + 1]);
            float[] rel = new float[4];
            for (int i = 0; i < 2; i++) {
                rel[i * 2] = (float) (uv[(from + i) * 2] - au);
                rel[i * 2 + 1] = (float) (uv[(from + i) * 2 + 1] - av);
            }
            live.append(au, av, rel, 100);
        }
        assertEquals(4, live.size());
        for (int i = 0; i < uv.length; i++) assertEquals(uv[i], live.uv()[i], 1e-5);
        assertTrue(live.continues(plane, 0xFF202020, 50));
        assertFalse(live.continues(plane, 0xFF202020, 80));
        assertFalse(live.continues(new SurfacePlane(Direction.UP, 65), 0xFF202020, 50));
    }

    @Test
    void aPreviewThatGoesQuietIsDroppedAndAKeepAliveHoldsItOpen() {
        LivePreview live = new LivePreview(new SurfacePlane(Direction.NORTH, 3), 0xFF000000, StrokeWidth.FULL, 0);
        assertFalse(live.stale(LivePreview.QUIET_MS));
        live.append(0, 0, new float[0], LivePreview.QUIET_MS);
        assertFalse(live.stale(LivePreview.QUIET_MS * 2));
        assertTrue(live.stale(LivePreview.QUIET_MS * 2 + 1));
    }

    @Test
    void aPreviewStopsGrowingAtTheStrokeCap() {
        LivePreview live = new LivePreview(new SurfacePlane(Direction.UP, 0), 0xFF000000, StrokeWidth.FULL, 0);
        float[] rel = new float[StrokeStream.MAX_BATCH * 2];
        for (int i = 0; i < InkStroke.MAX_POINTS / StrokeStream.MAX_BATCH + 3; i++) live.append(0, 0, rel, 0);
        assertEquals(InkStroke.MAX_POINTS, live.size());
    }

    @Test
    void theLivePacketRoundTripsAndRefusesAnOversizedBatch() {
        float[] rel = {0.25f, 0.5f, 0.75f, 1.0f};
        Payloads.InkLive sent = new Payloads.InkLive(42, new SurfacePlane(Direction.EAST, -7), 3, -9, rel, 0xFF112233, true, 50);
        ByteBuf buf = Unpooled.buffer();
        Payloads.InkLive.CODEC.encode(buf, sent);
        Payloads.InkLive got = Payloads.InkLive.CODEC.decode(buf);
        assertEquals(sent.drawer(), got.drawer());
        assertEquals(sent.plane(), got.plane());
        assertEquals(sent.au(), got.au());
        assertEquals(sent.av(), got.av());
        assertArrayEquals(rel, got.rel());
        assertEquals(sent.color(), got.color());
        assertTrue(got.fresh());
        assertEquals(sent.width(), got.width());

        float[] huge = new float[StrokeStream.MAX_BATCH * 2 + 2];
        ByteBuf big = Unpooled.buffer();
        Payloads.StrokeLive.CODEC.encode(big, new Payloads.StrokeLive(new SurfacePlane(Direction.UP, 0), 0, 0, huge, true, 35));
        assertThrows(IllegalArgumentException.class, () -> Payloads.StrokeLive.CODEC.decode(big));
    }

    @Test
    void thinBlockInkKeepsItsWidthAcrossUpdatesAndStorage() {
        InkStroke stroke = InkStroke.of(17, new double[]{0, 0, 2, 1}, InkType.CONJURING, null, StrokeState.IDLE, 0, 35);
        assertEquals(35, stroke.withState(StrokeState.ACTIVE, 0xFFAABBCC).width());
        assertEquals(35, InkStroke.load(stroke.save()).width());
        var oldTag = stroke.save();
        oldTag.remove("width");
        assertEquals(StrokeWidth.FULL, InkStroke.load(oldTag).width());

        ByteBuf buffer = Unpooled.buffer();
        try {
            var sent = new Payloads.DrawStroke(new SurfacePlane(Direction.UP, 64), stroke.au(), stroke.av(), stroke.rel(), stroke.width());
            Payloads.DrawStroke.CODEC.encode(buffer, sent);
            assertEquals(35, Payloads.DrawStroke.CODEC.decode(buffer).width());
            InkStroke.STREAM_CODEC.encode(buffer, stroke);
            assertEquals(35, InkStroke.STREAM_CODEC.decode(buffer).width());
        } finally {
            buffer.release();
        }
    }
}
