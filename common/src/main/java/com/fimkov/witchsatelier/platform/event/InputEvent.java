package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.InteractionHand;

public final class InputEvent {
    private InputEvent() {}

    public static final class InteractionKeyMappingTriggered extends CancellableEvent {
        private final boolean attack;
        private final boolean useItem;
        private final boolean pickBlock;
        private final InteractionHand hand;
        private boolean swingHand;

        public InteractionKeyMappingTriggered(boolean attack, boolean useItem, boolean pickBlock, InteractionHand hand, boolean swingHand) {
            this.attack = attack;
            this.useItem = useItem;
            this.pickBlock = pickBlock;
            this.hand = hand;
            this.swingHand = swingHand;
        }

        public boolean isAttack() { return attack; }

        public boolean isUseItem() { return useItem; }

        public boolean isPickBlock() { return pickBlock; }

        public InteractionHand getHand() { return hand; }

        public boolean shouldSwingHand() { return swingHand; }

        public void setSwingHand(boolean swingHand) { this.swingHand = swingHand; }
    }

    public static final class MouseScrollingEvent extends CancellableEvent {
        private final double scrollDeltaX;
        private final double scrollDeltaY;

        public MouseScrollingEvent(double scrollDeltaX, double scrollDeltaY) {
            this.scrollDeltaX = scrollDeltaX;
            this.scrollDeltaY = scrollDeltaY;
        }

        public double getScrollDeltaX() { return scrollDeltaX; }

        public double getScrollDeltaY() { return scrollDeltaY; }
    }
}
