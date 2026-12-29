package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

public final class RenderGuiEvent {
    private RenderGuiEvent() {}

    public static final class Pre extends CancellableEvent {
        private final GuiGraphics guiGraphics;
        private final DeltaTracker partialTick;

        public Pre(GuiGraphics guiGraphics, DeltaTracker partialTick) {
            this.guiGraphics = guiGraphics;
            this.partialTick = partialTick;
        }

        public GuiGraphics getGuiGraphics() { return guiGraphics; }

        public DeltaTracker getPartialTick() { return partialTick; }
    }

    public static final class Post {
        private final GuiGraphics guiGraphics;
        private final DeltaTracker partialTick;

        public Post(GuiGraphics guiGraphics, DeltaTracker partialTick) {
            this.guiGraphics = guiGraphics;
            this.partialTick = partialTick;
        }

        public GuiGraphics getGuiGraphics() { return guiGraphics; }

        public DeltaTracker getPartialTick() { return partialTick; }
    }
}
