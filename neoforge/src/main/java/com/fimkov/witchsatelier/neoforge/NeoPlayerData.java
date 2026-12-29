package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.PlayerData;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/** Keeps {@link PlayerData} as NeoForge's data attachments. */
public final class NeoPlayerData implements PlayerData.Maker {
    static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, WitchsAtelier.MODID);

    @Override
    public <T> PlayerData<T> make(ResourceLocation id, Codec<T> codec, Supplier<T> first) {
        Supplier<AttachmentType<T>> type = TYPES.register(id.getPath(), () -> AttachmentType.builder(first).serialize(codec).copyOnDeath().build());
        return new PlayerData<>() {
            @Override
            public T get(Player player) { return player.getExistingData(type).orElseGet(first); }

            @Override
            public void set(Player player, T value) { player.setData(type, value); }
        };
    }
}
