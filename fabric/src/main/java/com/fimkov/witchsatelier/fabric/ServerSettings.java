package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** The server's settings, told to who joins: some of them her client goes by as well. */
record ServerSettings(List<Double> values) implements CustomPacketPayload {
    static final Type<ServerSettings> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "server_settings"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ServerSettings> CODEC =
            StreamCodec.composite(ByteBufCodecs.DOUBLE.<RegistryFriendlyByteBuf>cast().apply(ByteBufCodecs.list()), ServerSettings::values, ServerSettings::new);

    static SettingsFile file;

    static void register() {
        file = SettingsFile.keep("witchsatelier-server", ServerConfig.SPEC);
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> {
            // who plays in the same game reads the same file
            if (!server.isSingleplayerOwner(h.player.getGameProfile()) && ServerPlayNetworking.canSend(h, TYPE)) sender.sendPacket(new ServerSettings(file.told()));
        });
    }

    @Override
    public Type<ServerSettings> type() { return TYPE; }
}
