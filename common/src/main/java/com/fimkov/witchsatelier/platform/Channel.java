package com.fimkov.witchsatelier.platform;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;

/** Says which of the mod's packets there are and who takes them in. They are taken in on the game's own thread. */
public interface Channel {
    @FunctionalInterface
    interface Handler<P extends CustomPacketPayload> {
        void handle(P payload, Context context);
    }

    @FunctionalInterface
    interface Context {
        /** Who sent it, or on the client whoever plays there. */
        Player player();
    }

    <P extends CustomPacketPayload> void playToServer(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler);

    <P extends CustomPacketPayload> void playToClient(CustomPacketPayload.Type<P> type, StreamCodec<? super RegistryFriendlyByteBuf, P> codec, Handler<P> handler);
}
