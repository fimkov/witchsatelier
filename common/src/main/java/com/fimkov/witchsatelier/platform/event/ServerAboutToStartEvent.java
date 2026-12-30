package com.fimkov.witchsatelier.platform.event;

import net.minecraft.server.MinecraftServer;

public final class ServerAboutToStartEvent {
    private final MinecraftServer server;

    public ServerAboutToStartEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() { return server; }
}
