package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.DeltaTracker;

public final class RenderFrameEvent {
    private RenderFrameEvent() {}

    public static final class Pre {
        private final DeltaTracker partialTick;

        public Pre(DeltaTracker partialTick) {
            this.partialTick = partialTick;
        }

        public DeltaTracker getPartialTick() { return partialTick; }
    }

    public static final class Post {
        private final DeltaTracker partialTick;

        public Post(DeltaTracker partialTick) {
            this.partialTick = partialTick;
        }

        public DeltaTracker getPartialTick() { return partialTick; }
    }
}
