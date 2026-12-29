package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageStrokeWidthTest {
    @Test
    void oldStrokesKeepTheirOriginalWidth() {
        var old = JsonParser.parseString("""
                {"pts":[0,0,1,1],"ink":"conjuring"}
                """);
        assertEquals(PageStroke.LEGACY_WIDTH, PageStroke.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow().width());
    }

    @Test
    void aFineStrokeKeepsItsWidthInSavesAndPackets() {
        PageStroke fine = new PageStroke(new float[]{0, 0, 1, 0}, InkType.CONJURING, 50);
        var saved = PageStroke.CODEC.encodeStart(JsonOps.INSTANCE, fine).getOrThrow();
        assertEquals(fine, PageStroke.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());

        var buf = Unpooled.buffer();
        try {
            PageStroke.STREAM_CODEC.encode(buf, fine);
            assertEquals(fine, PageStroke.STREAM_CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void erasingTheMiddleKeepsTheWidthOfBothEnds() {
        PageStroke fine = new PageStroke(new float[]{-0.8f, 0, 0, 0, 0.8f, 0}, InkType.CONJURING, 50);
        Page rubbed = PageService.rubbed(new Page(List.of(fine)), new float[]{0, 0}, 0.12f);
        assertNotNull(rubbed);
        assertEquals(2, rubbed.strokes().size());
        assertTrue(rubbed.strokes().stream().allMatch(s -> s.width() == fine.width()));
    }
}
