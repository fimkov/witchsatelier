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
 * A spell particle that each client draws in its own effect style: in the Classic style it spawns {@code classic}
 * (the particle the spell always used, or nothing), in the Drawn style the cel flipbook of its own type, tinted by
 * {@code argb} where the drawing is grey, at {@code scale} times the flipbook's size.
 */
public record StyledParticleOption(ParticleType<StyledParticleOption> type, Optional<ParticleOptions> classic, int argb, float scale)
        implements ParticleOptions {

    @Override
    public ParticleType<?> getType() {
        return type;
    }

    public static MapCodec<StyledParticleOption> codec(ParticleType<StyledParticleOption> type) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                ParticleTypes.CODEC.optionalFieldOf("classic").forGetter(StyledParticleOption::classic),
                Codec.INT.optionalFieldOf("color", 0xFFFFFFFF).forGetter(StyledParticleOption::argb),
                Codec.FLOAT.optionalFieldOf("scale", 1f).forGetter(StyledParticleOption::scale)
        ).apply(i, (c, a, s) -> new StyledParticleOption(type, c, a, s)));
    }

    public static StreamCodec<RegistryFriendlyByteBuf, StyledParticleOption> streamCodec(ParticleType<StyledParticleOption> type) {
        return StreamCodec.composite(
                ByteBufCodecs.optional(ParticleTypes.STREAM_CODEC), StyledParticleOption::classic,
                ByteBufCodecs.INT, StyledParticleOption::argb,
                ByteBufCodecs.FLOAT, StyledParticleOption::scale,
                (c, a, s) -> new StyledParticleOption(type, c, a, s));
    }
}
