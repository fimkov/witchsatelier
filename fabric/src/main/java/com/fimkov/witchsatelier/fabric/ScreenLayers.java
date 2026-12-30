package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.event.RegisterGuiLayersEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiLayerEvent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the mod draws over the world, each at its place among the game's own layers. */
public final class ScreenLayers {
    private static final Map<ResourceLocation, Map<ResourceLocation, LayeredDraw.Layer>> BELOW = new HashMap<>(), ABOVE = new HashMap<>();
    private static final Map<ResourceLocation, LayeredDraw.Layer> TOP = new LinkedHashMap<>();

    private ScreenLayers() {}

    static final RegisterGuiLayersEvent REGISTER = new RegisterGuiLayersEvent() {
        @Override
        public void registerBelow(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer) { BELOW.computeIfAbsent(other, o -> new LinkedHashMap<>()).put(id, layer); }

        @Override
        public void registerAbove(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer) { ABOVE.computeIfAbsent(other, o -> new LinkedHashMap<>()).put(id, layer); }

        @Override
        public void registerAboveAll(ResourceLocation id, LayeredDraw.Layer layer) { TOP.put(id, layer); }
    };

    /** One of the game's own layers, with ours under and over it. */
    public static void draw(ResourceLocation name, GuiGraphics g, DeltaTracker delta, Runnable game) {
        draw(BELOW.getOrDefault(name, Map.of()), g, delta);
        if (!FabricEvents.tell(new RenderGuiLayerEvent.Pre(g, delta, name)).isCanceled()) game.run();
        draw(ABOVE.getOrDefault(name, Map.of()), g, delta);
    }

    public static void top(GuiGraphics g, DeltaTracker delta) { draw(TOP, g, delta); }

    private static void draw(Map<ResourceLocation, LayeredDraw.Layer> ours, GuiGraphics g, DeltaTracker delta) {
        ours.forEach((id, layer) -> {
            if (!FabricEvents.tell(new RenderGuiLayerEvent.Pre(g, delta, id)).isCanceled()) layer.render(g, delta);
        });
    }
}
