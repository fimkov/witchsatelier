package com.fimkov.witchsatelier.fx;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;

/**
 * A spell particle drawn as the ink strokes of its own type (a stroke gesture, see StrokeParticle), tinted by {@code argb} where the look takes a tint, at {@code scale} times its size.
 */
public record StyledParticleOption(ParticleType<StyledParticleOption> type, int argb, float scale)
        implements ParticleOptions {

    @Override
    public ParticleType<?> getType() {
        return type;
    }

    public static MapCodec<StyledParticleOption> codec(ParticleType<StyledParticleOption> type) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("color", 0xFFFFFFFF).forGetter(StyledParticleOption::argb),
                Codec.FLOAT.optionalFieldOf("scale", 1f).forGetter(StyledParticleOption::scale)
        ).apply(i, (a, s) -> new StyledParticleOption(type, a, s)));
    }

    public static StreamCodec<RegistryFriendlyByteBuf, StyledParticleOption> streamCodec(ParticleType<StyledParticleOption> type) {
        return StreamCodec.composite(
                ByteBufCodecs.INT, StyledParticleOption::argb,
                ByteBufCodecs.FLOAT, StyledParticleOption::scale,
                (a, s) -> new StyledParticleOption(type, a, s));
    }
}
