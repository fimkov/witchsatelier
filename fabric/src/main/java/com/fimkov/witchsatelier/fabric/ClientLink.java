package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.Channel;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client's end of {@link FabricNetwork}, apart so that a dedicated server never loads it. */
final class ClientLink {
    private ClientLink() {}

    static <P extends CustomPacketPayload> void receive(CustomPacketPayload.Type<P> type, Channel.Handler<P> handler) {
        ClientPlayNetworking.registerGlobalReceiver(type, (p, ctx) -> handler.handle(p, ctx::player));
    }

    /** Names what the client understands besides, and goes by the settings of the server it is on. */
    static void register() {
        ClientConfigurationNetworking.registerGlobalReceiver(SameVersion.TYPE, (p, ctx) -> {});
        ClientPlayNetworking.registerGlobalReceiver(ServerSettings.TYPE, (p, ctx) -> ServerSettings.file.goBy(p.values()));
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> ServerSettings.file.goBy(null));
    }

    static void send(CustomPacketPayload payload) { ClientPlayNetworking.send(payload); }
}
