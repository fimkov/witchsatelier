package com.fimkov.witchsatelier.glyph.storage;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A glyph's strokes are read in the order they were drawn: the reader may lean on their order, and the same ink should
 * read the same however many strokes were drawn before it and wherever the glyph falls across the store's cells.
 */
class StrokeOrderTest {
    @Test
    void strokesNearAPointComeInTheOrderTheyWereDrawn() {
        GlyphLevelData data = new GlyphLevelData();
        SurfacePlane plane = new SurfacePlane(Direction.UP, 0);
        // ids a hash map keeps out of order, on both sides of a cell edge
        long[] ids = {1, 2, 16, 17, 30, 31, 33, 47};
        for (int i = 0; i < ids.length; i++) {
            double u = GlyphLevelData.CELL + (i % 2 == 0 ? -0.5 : 0.5), v = 3 + i * 0.1;
            data.add(plane, InkStroke.of(ids[i], new double[]{u, v, u + 0.2, v}, InkType.CONJURING, null, StrokeState.IDLE, 0));
        }
        List<Long> got = data.near(plane, GlyphLevelData.CELL, 3, 1).stream().map(InkStroke::id).toList();
        assertEquals(List.of(1L, 2L, 16L, 17L, 30L, 31L, 33L, 47L), got);
    }
}
