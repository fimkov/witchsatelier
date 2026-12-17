package com.fimkov.witchsatelier.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Gameplay settings stored in witchsatelier-server.toml. */
public final class ServerConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue PETRIFICATION_BASE_RADIUS;
    public static final ModConfigSpec.IntValue PETRIFICATION_MAX_RADIUS, PETRIFICATION_TENDRILS, PETRIFICATION_TENDRIL_LENGTH;

    public static final ModConfigSpec.DoubleValue WET_WEAR, FOOTSTEP_WEAR, MISFIRE_CHANCE;
    public static final ModConfigSpec.BooleanValue RAIN_WASHES_INK, WATER_WASHES_INK;

    public static final ModConfigSpec.DoubleValue LIFT_SPEED, HEEL_THRUST;
    public static final ModConfigSpec.IntValue SOLE_WEAR_SECONDS;

    public static final ModConfigSpec.IntValue HUNT_THRESHOLD, DEBT_DECAY_PER_MINUTE;
    public static final ModConfigSpec.DoubleValue HUNT_CHANCE;

    public static final ModConfigSpec.IntValue STRANGER_CHECK_SECONDS, STRANGER_VISIT_SECONDS;
    public static final ModConfigSpec.DoubleValue STRANGER_CHANCE;
    public static final ModConfigSpec.BooleanValue STRANGER_NEAR_VILLAGES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("petrification");
        PETRIFICATION_BASE_RADIUS = builder.comment("Starting radius in blocks, before glyph size and spell power are added.")
                .defineInRange("baseRadius", 2.5, 1, 14);
        PETRIFICATION_MAX_RADIUS = builder.comment("Maximum radius of the crystal core. Larger cores change more blocks.")
                .defineInRange("maxRadius", 10, 3, 16);
        PETRIFICATION_TENDRILS = builder.comment("Primary crystal branches as the front reaches the edge of the core. Zero disables branching.")
                .defineInRange("tendrils", 6, 0, 10);
        PETRIFICATION_TENDRIL_LENGTH = builder.comment("How far tendrils can reach beyond the core, in blocks.")
                .defineInRange("tendrilLength", 6, 1, 9);
        builder.pop();

        builder.push("glyphs");
        WET_WEAR = builder.comment("Wear multiplier for active block glyphs exposed to rain or standing water. Zero disables this wear.")
                .defineInRange("wetWearMultiplier", 1.0, 0, 5);
        FOOTSTEP_WEAR = builder.comment("Wear multiplier for active block glyphs walked over. Zero disables footstep wear.")
                .defineInRange("footstepWearMultiplier", 1.0, 0, 5);
        RAIN_WASHES_INK = builder.comment("Whether rain can wash inactive, non-waterproof ink off blocks.")
                .define("rainWashesInactiveInk", true);
        WATER_WASHES_INK = builder.comment("Whether standing water can wash inactive, non-waterproof ink off blocks.")
                .define("waterWashesInactiveInk", true);
        MISFIRE_CHANCE = builder.comment("Multiplier for a spell's chance to misfire when cast. Zero disables random misfires.")
                .defineInRange("misfireChanceMultiplier", 1.0, 0, 3);
        builder.pop();

        builder.push("flight");
        LIFT_SPEED = builder.comment("Multiplier for the lift speed of flight seals on boots.")
                .defineInRange("liftSpeedMultiplier", 1.0, 0.25, 1.25);
        HEEL_THRUST = builder.comment("Multiplier for the heel seal's push. Zero leaves the boots in hover mode.")
                .defineInRange("heelThrustMultiplier", 1.0, 0, 1.5);
        SOLE_WEAR_SECONDS = builder.comment("Seconds between ink wear on active flight soles. Zero disables flight wear.")
                .defineInRange("soleWearIntervalSeconds", 60, 0, 3600);
        builder.pop();

        builder.push("pact");
        HUNT_THRESHOLD = builder.comment("Debt at which the Knights Moralis start hunting a player.")
                .defineInRange("huntThreshold", 30, 1, 100);
        DEBT_DECAY_PER_MINUTE = builder.comment("Forbidden-magic debt that fades each minute. Zero stops automatic decay.")
                .defineInRange("debtDecayPerMinute", 1, 0, 20);
        HUNT_CHANCE = builder.comment("Multiplier for the chance to start an automatic hunt. Zero prevents new hunts from starting.")
                .defineInRange("huntChanceMultiplier", 1.0, 0, 5);
        builder.pop();

        builder.push("stranger");
        STRANGER_CHECK_SECONDS = builder.comment("Seconds between checks for a natural Stranger visit in the Overworld.")
                .defineInRange("checkIntervalSeconds", 60, 1, 3600);
        STRANGER_CHANCE = builder.comment("Probability per eligible player per check, from zero to one. Zero disables natural visits.")
                .defineInRange("spawnChance", 0.012, 0, 1);
        STRANGER_NEAR_VILLAGES = builder.comment("Whether the Stranger only visits players near a village.")
                .define("onlyNearVillages", true);
        STRANGER_VISIT_SECONDS = builder.comment("How long the Stranger stays after a natural visit, in seconds.")
                .defineInRange("visitDurationSeconds", 1200, 30, 7200);
        builder.pop();

        SPEC = builder.build();
    }

    private ServerConfig() {}

    public static <T> T get(ModConfigSpec.ConfigValue<T> setting) {
        return SPEC.isLoaded() ? setting.get() : setting.getDefault();
    }
}
