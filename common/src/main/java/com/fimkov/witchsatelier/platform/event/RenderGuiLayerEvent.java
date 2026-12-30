package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class RenderGuiLayerEvent {
    private RenderGuiLayerEvent() {}

    public static final class Pre extends CancellableEvent {
        private final GuiGraphics guiGraphics;
        private final DeltaTracker partialTick;
        private final ResourceLocation name;

        public Pre(GuiGraphics guiGraphics, DeltaTracker partialTick, ResourceLocation name) {
            this.guiGraphics = guiGraphics;
            this.partialTick = partialTick;
            this.name = name;
        }

        public GuiGraphics getGuiGraphics() { return guiGraphics; }

        public DeltaTracker getPartialTick() { return partialTick; }

        public ResourceLocation getName() { return name; }
    }
}
