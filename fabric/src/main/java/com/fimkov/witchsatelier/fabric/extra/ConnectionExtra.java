package com.fimkov.witchsatelier.fabric.extra;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Whether the other side knows a packet. */
public interface ConnectionExtra {
    default boolean hasChannel(CustomPacketPayload.Type<?> type) {
        return this instanceof ServerGamePacketListenerImpl s && ServerPlayNetworking.canSend(s, type);
    }

    default boolean hasChannel(CustomPacketPayload payload) { return hasChannel(payload.type()); }
}
