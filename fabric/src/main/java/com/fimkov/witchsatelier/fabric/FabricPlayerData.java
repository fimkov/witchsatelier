package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.PlayerData;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;

/** Keeps {@link PlayerData} as Fabric's data attachments. */
@SuppressWarnings("UnstableApiUsage")
public final class FabricPlayerData implements PlayerData.Maker {
    @Override
    public <T> PlayerData<T> make(ResourceLocation id, Codec<T> codec, Supplier<T> first) {
        AttachmentType<T> type = AttachmentRegistry.<T>builder().persistent(codec).copyOnDeath().buildAndRegister(id);
        return new PlayerData<>() {
            @Override
            public T get(Player player) { return player.getAttachedOrElse(type, first.get()); }

            @Override
            public void set(Player player, T value) { player.setAttached(type, value); }
        };
    }
}
