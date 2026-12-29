package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;

/** What the mod draws over the world, and between which of the game's own layers ({@link GuiLayers}). */
public interface RegisterGuiLayersEvent {
    void registerBelow(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer);

    void registerAbove(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer);

    void registerAboveAll(ResourceLocation id, LayeredDraw.Layer layer);
}
