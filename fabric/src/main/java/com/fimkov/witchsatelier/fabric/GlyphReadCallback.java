package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Told on the server every time a closed glyph is read, before its spell is cast. For addons that react to what witches draw. */
@FunctionalInterface
public interface GlyphReadCallback {
    Event<GlyphReadCallback> EVENT = EventFactory.createArrayBacked(GlyphReadCallback.class, all -> (player, onSurface, strokes, inkWidth, upAngle, reading, version) -> {
        for (GlyphReadCallback one : all) one.read(player, onSurface, strokes, inkWidth, upAngle, reading, version);
    });

    /**
     * @param onSurface true for a glyph drawn on a block surface, false for a page
     * @param upAngle   which way was up for the reader, in radians
     * @param version   the template version the glyph was drawn under
     */
    void read(@Nullable ServerPlayer player, boolean onSurface, List<List<Pt>> strokes, double inkWidth, double upAngle, GlyphReading reading, int version);
}
