package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.network.ModNetwork;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Channel;
import com.fimkov.witchsatelier.platform.Platform;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The mod's packets over Fabric's networking. */
public final class FabricNetwork implements Net.Link {
    static void register() {
        ModNetwork.register(new Channel() {
            @Override
            public <P extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler) {
                PayloadTypeRegistry.playC2S().register(type, codec);
                ServerPlayNetworking.registerGlobalReceiver(type, (p, ctx) -> handler.handle(p, ctx::player));
            }

            @Override
            public <P extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler) {
                PayloadTypeRegistry.playS2C().register(type, codec);
                if (Platform.INSTANCE.client()) ClientLink.receive(type, handler);
            }
        });
    }

    @Override
    public void toServer(CustomPacketPayload payload) { ClientLink.send(payload); }

    @Override
    public void toPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) ServerPlayNetworking.send(player, payload);
    }
}
