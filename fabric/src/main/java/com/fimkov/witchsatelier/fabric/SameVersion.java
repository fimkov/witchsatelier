package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.ModNetwork;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Never sent: a client names it among what it understands, and the version of the mod's packets is in its name. Whoever
 * does not name it has another version, or not the mod at all, and is told so rather than let in to see things go wrong.
 */
record SameVersion() implements CustomPacketPayload {
    static final Type<SameVersion> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "packets_" + ModNetwork.VERSION));

    static void register() {
        PayloadTypeRegistry.configurationS2C().register(TYPE, StreamCodec.<FriendlyByteBuf, SameVersion>unit(new SameVersion()));
        ServerConfigurationConnectionEvents.CONFIGURE.register((client, server) -> {
            if (!ServerConfigurationNetworking.canSend(client, TYPE)) client.disconnect(Component.translatableWithFallback("disconnect.witchsatelier.version",
                    "This server has the mod Witch's Atelier %s. Join it with the same version.", FabricLoader.getInstance().getModContainer(WitchsAtelier.MODID).orElseThrow().getMetadata().getVersion().getFriendlyString()));
        });
    }

    @Override
    public Type<SameVersion> type() { return TYPE; }
}
