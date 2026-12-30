package com.fimkov.witchsatelier.platform;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;

/** Something the mod remembers of a player, saved with them and kept through death. */
public interface PlayerData<T> {
    T get(Player player);

    void set(Player player, T value);

    /** Makes them; each loader keeps them its own way. */
    interface Maker {
        Maker INSTANCE = Platform.load(Maker.class);

        <T> PlayerData<T> make(ResourceLocation id, Codec<T> codec, Supplier<T> first);
    }
}
