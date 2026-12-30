package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.PlayerData;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

public final class ModAttachments {
    private ModAttachments() {}

    public static final PlayerData<Boolean> IMAGINED_RING = make("imagined_ring", Codec.BOOL, () -> false);

    /** The Brushbuddy riding on a player, saved whole; empty for none. It holds on through her death too. */
    public static final PlayerData<CompoundTag> BRUSHBUDDY = make("brushbuddy", CompoundTag.CODEC, CompoundTag::new);

    /** Blocks a player has soared on enchanted shoes, all told: the habit of the wind. Kept through death. */
    public static final PlayerData<Double> WIND_HABIT = make("wind_habit", Codec.DOUBLE, () -> 0.0);

    /** Has them made while the loader still takes them. */
    public static void init() {}

    private static <T> PlayerData<T> make(String name, Codec<T> codec, Supplier<T> first) {
        return PlayerData.Maker.INSTANCE.make(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name), codec, first);
    }
}
