package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.WitchsAtelier;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client side of the Glyph Press: the moving head model and the renderer that draws it with the shaft. */
public final class GlyphPressClient {
    /** Created while the mod is constructed, before models load, as Flywheel needs. */
    public static final PartialModel HEAD = PartialModel.of(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/glyph_press/head"));

    private GlyphPressClient() {}

    static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerBlockEntityRenderer(CreateCompat.GLYPH_PRESS_BE.get(), GlyphPressRenderer::new));
    }
}
