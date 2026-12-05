package com.fimkov.witchsatelier.registry;

import com.mojang.serialization.MapCodec;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.fx.StyledParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES = DeferredRegister.create(Registries.PARTICLE_TYPE, WitchsAtelier.MODID);

    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> MOTE = colored("mote");
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SPARK = colored("spark");
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> RUNE = colored("rune");

    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> DROPLET = colored("droplet");

    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> MIST = colored("mist");
    /** A large soft wash of haze in a colour (a Sandstorm's dust). */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> HAZE = colored("haze");

    // The Drawn effect style's ink-stroke gestures (the ids are older than the look). Each carries the particle the Classic style shows instead.
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_FLAME = styled("cel_flame");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_BURST = styled("cel_burst");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_PUFF = styled("cel_puff");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_SPLASH = styled("cel_splash");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_DROP = styled("cel_drop");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_SICKLE = styled("cel_sickle");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_STREAK = styled("cel_streak");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_STAR = styled("cel_star");
    public static final DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> CEL_BOLT = styled("cel_bolt");

    private static DeferredHolder<ParticleType<?>, ParticleType<StyledParticleOption>> styled(String name) {
        return TYPES.register(name, () -> new ParticleType<StyledParticleOption>(false) {
            @Override
            public MapCodec<StyledParticleOption> codec() {
                return StyledParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, StyledParticleOption> streamCodec() {
                return StyledParticleOption.streamCodec(this);
            }
        });
    }

    private static DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> colored(String name) {
        return TYPES.register(name, () -> new ParticleType<ColorParticleOption>(false) {
            @Override
            public MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        });
    }

    public static ColorParticleOption mote(int argb) { return ColorParticleOption.create(MOTE.get(), argb); }
    public static ColorParticleOption spark(int argb) { return ColorParticleOption.create(SPARK.get(), argb); }
    public static ColorParticleOption rune(int argb) { return ColorParticleOption.create(RUNE.get(), argb); }
    public static ColorParticleOption droplet(int argb) { return ColorParticleOption.create(DROPLET.get(), argb); }
    public static ColorParticleOption mist(int argb) { return ColorParticleOption.create(MIST.get(), argb); }

    private ModParticles() {}
}
