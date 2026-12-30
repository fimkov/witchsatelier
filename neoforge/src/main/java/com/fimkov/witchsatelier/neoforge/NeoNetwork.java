package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.network.ModNetwork;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Channel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The mod's packets over NeoForge's own networking. */
public final class NeoNetwork implements Net.Link {
    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar(ModNetwork.VERSION);
        ModNetwork.register(new Channel() {
            @Override
            public <P extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler) {
                r.playToServer(type, codec, (p, ctx) -> handler.handle(p, ctx::player));
            }

            @Override
            public <P extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler) {
                r.playToClient(type, codec, (p, ctx) -> handler.handle(p, ctx::player));
            }
        });
    }

    @Override
    public void toServer(CustomPacketPayload payload) { PacketDistributor.sendToServer(payload); }

    @Override
    public void toPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.hasChannel(payload)) player.connection.send(payload);
    }
}
