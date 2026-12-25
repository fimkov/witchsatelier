package com.fimkov.witchsatelier.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Personal settings stored in witchsatelier-client.toml. */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue HAND_OPACITY;
    public static final ModConfigSpec.BooleanValue KEY_HINTS, DRAWN_EFFECTS, GLOWSTONE_PATH, NESTED_WINDOWS, FAR_PARTICLES, BRUSHBUDDY_PRINTS, KEEP_SHADERS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        HAND_OPACITY = builder.comment("How solid your drawing hand looks while you draw, in percent. The pen always stays solid.")
                .defineInRange("handOpacity", 100, 10, 100);
        KEY_HINTS = builder.comment("Whether the Pen-Maker's Table and the glyph stamp show their key hints along the bottom of the screen.")
                .define("keyHints", true);
        DRAWN_EFFECTS = builder.comment("Whether spell effects are drawn as ink strokes. Off uses plain particles instead.")
                .define("drawnEffects", true);
        GLOWSTONE_PATH = builder.comment("Whether a Floatglow Lamp lights the ground under the feet of whoever it follows.")
                .define("glowstonePath", true);
        NESTED_WINDOWS = builder.comment("Whether a Windowway seen through another Windowway shows its own far side. Off is faster.")
                .define("nestedWindows", true);
        FAR_PARTICLES = builder.comment("Whether particles on the far side of a Windowway are drawn. Off is faster.")
                .define("farSideParticles", true);
        BRUSHBUDDY_PRINTS = builder.comment("Whether a Brushbuddy with ink on its tail leaves faint prints that fade. They are only drawn, never ink.")
                .define("brushbuddyPrints", true);
        KEEP_SHADERS = builder.comment("Whether a shader pack stays loaded for both dimensions a Windowway joins, so stepping through does not freeze the game. Uses more video memory.")
                .define("keepShadersLoaded", true);
        SPEC = builder.build();
    }

    private ClientConfig() {}

    private static <T> T get(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    /** The hand's opacity from 0.1 to 1. */
    public static float handOpacity() { return get(HAND_OPACITY) / 100f; }

    public static boolean keyHints() { return get(KEY_HINTS); }

    public static boolean drawnEffects() { return get(DRAWN_EFFECTS); }

    public static boolean glowstonePath() { return get(GLOWSTONE_PATH); }

    public static boolean nestedWindows() { return get(NESTED_WINDOWS); }

    public static boolean brushbuddyPrints() { return get(BRUSHBUDDY_PRINTS); }

    public static boolean farParticles() { return get(FAR_PARTICLES); }

    public static boolean keepShaders() { return get(KEEP_SHADERS); }
}
