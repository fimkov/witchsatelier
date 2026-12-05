package com.fimkov.witchsatelier.api;

import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Posted on the NeoForge event bus (server side) every time a closed glyph is read, before its spell is cast: drawn on
 * a surface in the world or on a page in hand. For addons and servers that want to react to what witches draw.
 *
 * @param player     who drew it, when known
 * @param onSurface  true for a glyph drawn on a block surface, false for a page
 * @param strokes    the strokes as read (surface glyphs in surface units, pages in page units)
 * @param inkWidth   the ink width the reader used
 * @param upAngle    which way was up for the reader, in radians
 * @param reading    what the glyph was read as
 * @param version    the template version the glyph was drawn under
 */
public class GlyphReadEvent extends Event {
    public final @Nullable ServerPlayer player;
    public final boolean onSurface;
    public final List<List<Pt>> strokes;
    public final double inkWidth, upAngle;
    public final GlyphReading reading;
    public final int version;

    public GlyphReadEvent(@Nullable ServerPlayer player, boolean onSurface, List<List<Pt>> strokes, double inkWidth, double upAngle,
                          GlyphReading reading, int version) {
        this.player = player;
        this.onSurface = onSurface;
        this.strokes = List.copyOf(strokes);
        this.inkWidth = inkWidth;
        this.upAngle = upAngle;
        this.reading = reading;
        this.version = version;
    }
}
