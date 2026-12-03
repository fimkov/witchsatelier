package com.fimkov.witchsatelier.fx;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

import java.util.Locale;

/** The client's effect settings (witchsatelier-client.toml); every value is read live, no restart. */
public final class FxConfig {
    private FxConfig() {}

    public enum EffectStyle implements TranslatableEnum {
        CLASSIC, DRAWN;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("witchsatelier.configuration.effectStyle." + name().toLowerCase(Locale.ROOT));
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<EffectStyle> EFFECT_STYLE;
    public static final ModConfigSpec.BooleanValue IMPACT_FRAMES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        EFFECT_STYLE = b.comment("How spell effects are drawn: CLASSIC (as always) or DRAWN (anime-style uneven ink strokes, a prototype).")
                .translation("witchsatelier.configuration.effectStyle")
                .defineEnum("effectStyle", EffectStyle.CLASSIC);
        IMPACT_FRAMES = b.comment("Two-frame high-contrast flashes on big moments, such as taking off on enchanted shoes from a fall (Drawn style).")
                .translation("witchsatelier.configuration.impactFrames")
                .define("impactFrames", true);
        SPEC = b.build();
    }

    public static boolean drawn() {
        return SPEC.isLoaded() && EFFECT_STYLE.get() == EffectStyle.DRAWN;
    }

    public static boolean impactFrames() {
        return !SPEC.isLoaded() || IMPACT_FRAMES.get();
    }
}
