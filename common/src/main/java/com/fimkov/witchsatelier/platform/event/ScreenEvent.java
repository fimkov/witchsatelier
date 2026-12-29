package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.gui.screens.Screen;

public final class ScreenEvent {
    private ScreenEvent() {}

    /** The screen is about to be drawn. */
    public static final class Rendering extends CancellableEvent {
        private final Screen screen;

        public Rendering(Screen screen) { this.screen = screen; }

        public Screen getScreen() { return screen; }
    }

    /** A letter was typed into the screen. */
    public record Typed(Screen screen) {
        public Screen getScreen() { return screen; }
    }

    public static final class Opening extends CancellableEvent {
        private final Screen currentScreen;
        private Screen newScreen;

        public Opening(Screen currentScreen, Screen newScreen) {
            this.currentScreen = currentScreen;
            this.newScreen = newScreen;
        }

        public Screen getCurrentScreen() { return currentScreen; }

        public Screen getNewScreen() { return newScreen; }

        public void setNewScreen(Screen newScreen) { this.newScreen = newScreen; }
    }
}
