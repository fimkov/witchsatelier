package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.player.LocalPlayer;

public final class ClientPlayerNetworkEvent {
    private ClientPlayerNetworkEvent() {}

    public static final class LoggingOut {
    }

    public static final class Clone {
        private final LocalPlayer oldPlayer;
        private final LocalPlayer newPlayer;

        public Clone(LocalPlayer oldPlayer, LocalPlayer newPlayer) {
            this.oldPlayer = oldPlayer;
            this.newPlayer = newPlayer;
        }

        public LocalPlayer getOldPlayer() { return oldPlayer; }

        public LocalPlayer getNewPlayer() { return newPlayer; }
    }
}
