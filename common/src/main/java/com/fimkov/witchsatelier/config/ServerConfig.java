package com.fimkov.witchsatelier.config;

import com.fimkov.witchsatelier.platform.Settings;


/** Gameplay settings stored in witchsatelier-server.toml. */
public final class ServerConfig {
    public static final Settings SPEC;

    public static final Settings.DoubleValue PETRIFICATION_BASE_RADIUS;
    public static final Settings.IntValue PETRIFICATION_MAX_RADIUS, PETRIFICATION_TENDRILS, PETRIFICATION_TENDRIL_LENGTH;

    public static final Settings.DoubleValue WET_WEAR, FOOTSTEP_WEAR, MISFIRE_CHANCE;
    public static final Settings.BooleanValue RAIN_WASHES_INK, WATER_WASHES_INK;

    public static final Settings.DoubleValue LIFT_SPEED, HEEL_THRUST;
    public static final Settings.IntValue SOLE_WEAR_SECONDS, HAND_SPOUT_HEIGHT;

    public static final Settings.IntValue HUNT_THRESHOLD, DEBT_DECAY_PER_MINUTE;
    public static final Settings.DoubleValue HUNT_CHANCE;

    public static final Settings.IntValue STRANGER_CHECK_SECONDS, STRANGER_VISIT_SECONDS;
    public static final Settings.DoubleValue STRANGER_CHANCE;
    public static final Settings.BooleanValue STRANGER_NEAR_VILLAGES, STRANGER_EVENINGS;

    // WA 2.0.1: combat circles, the Tidal Ring's flood and the Vapor Bubble's charge
    public static final Settings.BooleanValue COMBAT_LIMITS, VAPOR_BUBBLE_NEEDS_CHARGE;
    public static final Settings.IntValue COMBAT_DURATION_SECONDS, COMBAT_COOLDOWN_SECONDS, FLOOD_RADIUS, FLOOD_BLOCKS,
            VAPOR_BUBBLE_BUCKETS;

    // WA 2.3.0: Tetia's Cloud
    public static final Settings.DoubleValue CLOUD_MAX_RADIUS;
    public static final Settings.DoubleValue BRUSHBUDDY_CHANCE;

    // the labyrinth dragon
    public static final Settings.DoubleValue DRAGON_DAMAGE;
    public static final Settings.BooleanValue DRAGON_BREAKS;

    // the way into the labyrinth
    public static final Settings.BooleanValue LABYRINTH_OPEN;
    public static final Settings.DoubleValue LABYRINTH_CHANCE;
    public static final Settings.IntValue LABYRINTH_MERCY;

    // the island town of the witches
    public static final Settings.BooleanValue KALHN;
    public static final Settings.DoubleValue WATER_DRAGON_DAMAGE;
    public static final Settings.BooleanValue DRAGON_CLEARS_WEATHER;

    static {
        Settings.Builder builder = new Settings.Builder();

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
        HAND_SPOUT_HEIGHT = builder.comment("How high above the ground a Rising Water spout cast from the hand can carry its witch, in blocks.")
                .defineInRange("handSpoutMaxHeight", 12, 2, 32);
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
        STRANGER_CHANCE = builder.comment("Probability per eligible player per check, from zero to one. Zero disables all natural visits.")
                .defineInRange("spawnChance", 0.012, 0, 1);
        STRANGER_NEAR_VILLAGES = builder.comment("Whether the Stranger only visits players near a village.")
                .define("onlyNearVillages", true);
        STRANGER_EVENINGS = builder.comment("Whether the Stranger is certain to sit in every village a player comes near between dusk and dawn, once a night, until dawn. Off, evenings go by spawnChance like the day. A spawnChance of zero turns these visits off too.")
                .define("certainEveningVisit", true);
        STRANGER_VISIT_SECONDS = builder.comment("How long the Stranger stays after a natural visit by chance, in seconds.")
                .defineInRange("visitDurationSeconds", 1200, 30, 7200);
        builder.pop();

        // WA 2.0.1: combat circles, the Tidal Ring's flood and the Vapor Bubble's charge
        builder.push("combat");
        COMBAT_LIMITS = builder.comment("Whether lasting combat glyphs on blocks, plates and gear rest between bursts. Utility glyphs (light, windows, lifts, water) always run while whole.")
                .define("combatLimits", true);
        COMBAT_DURATION_SECONDS = builder.comment("How long a lasting combat glyph works before it rests, in seconds.")
                .defineInRange("combatDurationSeconds", 20, 1, 3600);
        COMBAT_COOLDOWN_SECONDS = builder.comment("How long a combat glyph rests (dimmed) before it works again, in seconds.")
                .defineInRange("combatCooldownSeconds", 40, 0, 3600);
        builder.pop();
        builder.push("tidalRing");
        FLOOD_RADIUS = builder.comment("How far, in blocks, the water a Tidal Ring pours may spread from it. Zero turns the flood off: the ring only sends out waves.")
                .defineInRange("floodRadius", 16, 0, 64);
        FLOOD_BLOCKS = builder.comment("The most water source blocks one Tidal Ring pours.")
                .defineInRange("floodBlocks", 768, 1, 8192);
        builder.pop();
        builder.push("vaporBubble");
        VAPOR_BUBBLE_NEEDS_CHARGE = builder.comment("Whether the Vapor Bubble holds a limited charge of water, refilled by holding it open over a lit Water glyph. Off, its water never runs out.")
                .define("vaporBubbleNeedsCharge", false);
        VAPOR_BUBBLE_BUCKETS = builder.comment("How many buckets of water a charged Vapor Bubble holds.")
                .defineInRange("vaporBubbleBuckets", 16, 1, 256);
        builder.pop();

        // WA 2.3.0: Tetia's Cloud
        builder.push("tetiasCloud");
        CLOUD_MAX_RADIUS = builder.comment("How far, in blocks, the largest Tetia's Cloud reaches from its middle, however large its ring.")
                .defineInRange("cloudMaxRadius", 6.0, 1.5, 10.0);
        builder.pop();

        builder.push("brushbuddy");
        BRUSHBUDDY_CHANCE = builder.comment("How often a Brushbuddy appears where the world would place one, from zero to one. Zero stops them appearing by themselves.")
                .defineInRange("brushbuddySpawnChance", 0.5, 0, 1);
        builder.pop();

        builder.push("labyrinthDragon");
        DRAGON_DAMAGE = builder.comment("Multiplier for the damage of the Labyrinth Dragon's blows. Zero makes them only push.")
                .defineInRange("dragonDamageMultiplier", 1.0, 0, 5);
        DRAGON_BREAKS = builder.comment("Whether the Labyrinth Dragon may break blocks with its blows and landings, where the mobGriefing rule allows it. Hard blocks and those that hold something are always spared.")
                .define("dragonBreaksBlocks", true);
        builder.pop();

        builder.push("labyrinth");
        LABYRINTH_OPEN = builder.comment("Whether the Stranger may turn up in Kalhn for those who have his book, run from them into an alley and lead whoever follows into his labyrinth through the mist. Turned off, everybody in a labyrinth comes home.")
                .define("strangerLeadsIntoLabyrinth", true);
        LABYRINTH_CHANCE = builder.comment("How likely he is to turn up on any one day for each player in Kalhn who has his book, from zero to one. He leaves those alone for eight days who have been in a labyrinth.")
                .defineInRange("strangerInKalhnChance", 0.5, 0, 1);
        LABYRINTH_MERCY = builder.comment("After how many deaths in one labyrinth a bank of mist that leads home gathers near the place somebody comes to again.")
                .defineInRange("deathsUntilWayHome", 3, 1, 100);
        builder.pop();

        builder.push("kalhn");
        KALHN = builder.comment("Whether a place in the sea is looked for Kalhn, the town of the witches, and the town and the pier of its ferry are built there when somebody first comes near. Turned off, worlds that do not have the town yet stay without it. A town that people live in already stays as it is.")
                .define("kalhnAppears", true);
        builder.pop();

        builder.push("waterDragon");
        WATER_DRAGON_DAMAGE = builder.comment("Multiplier for the damage of a Water Dragon's strike and of its wave. Zero makes them only push.")
                .defineInRange("waterDragonDamageMultiplier", 1.0, 0, 5);
        DRAGON_CLEARS_WEATHER = builder.comment("Whether calling a Water Dragon ends rain and thunder, where the doWeatherCycle rule lets the weather change. Turned off, the clouds only open over the place.")
                .define("waterDragonClearsWeather", true);
        builder.pop();

        SPEC = builder.build();
    }

    private ServerConfig() {}

    public static <T> T get(Settings.Value<T> setting) {
        return setting.get();
    }
}
