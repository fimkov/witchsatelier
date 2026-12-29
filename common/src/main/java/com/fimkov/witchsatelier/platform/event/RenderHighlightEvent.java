package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.phys.BlockHitResult;

public final class RenderHighlightEvent {
    private RenderHighlightEvent() {}

    public static final class Block extends CancellableEvent {
        private final BlockHitResult target;

        public Block(BlockHitResult target) {
            this.target = target;
        }

        public BlockHitResult getTarget() { return target; }
    }
}
