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
        EFFECT_STYLE = b.comment("How spell effects are drawn: DRAWN (storybook: magic drawn in fine pen and ink, curling lines, sparkles and softly glowing glyph lines) or CLASSIC (soft glows and vanilla particles, as before).")
                .translation("witchsatelier.configuration.effectStyle")
                .defineEnum("effectStyle", EffectStyle.DRAWN);
        IMPACT_FRAMES = b.comment("Ink flashes: for an instant the picture turns into a pen-and-ink drawing on paper at big moments, such as taking off on enchanted shoes from a fall or a hard landing on them (Drawn style).")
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
