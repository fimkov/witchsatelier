package com.fimkov.witchsatelier.registry;

import com.mojang.serialization.Codec;
import com.fimkov.witchsatelier.WitchsAtelier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class ModAttachments {
    private ModAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, WitchsAtelier.MODID);

    public static final Supplier<AttachmentType<Boolean>> IMAGINED_RING = TYPES.register("imagined_ring",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).copyOnDeath().build());

    /** The Brushbuddy riding on a player, saved whole; empty for none. It holds on through her death too. */
    public static final Supplier<AttachmentType<net.minecraft.nbt.CompoundTag>> BRUSHBUDDY = TYPES.register("brushbuddy",
            () -> AttachmentType.builder(() -> new net.minecraft.nbt.CompoundTag()).serialize(net.minecraft.nbt.CompoundTag.CODEC).copyOnDeath().build());

    /** Blocks a player has soared on enchanted shoes, all told: the habit of the wind. Kept through death. */
    public static final Supplier<AttachmentType<Double>> WIND_HABIT = TYPES.register("wind_habit",
            () -> AttachmentType.builder(() -> 0.0).serialize(Codec.DOUBLE).copyOnDeath().build());
}
