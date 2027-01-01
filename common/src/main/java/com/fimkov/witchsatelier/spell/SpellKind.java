package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;

import java.util.Map;
import java.util.TreeMap;

/**
 * Whether a spell is a combat spell or a utility spell, in one place. A lasting combat glyph on a block, a plate or
 * gear runs for {@code combatDurationSeconds}, rests for {@code combatCooldownSeconds} and then works again (see
 * {@link ActiveSpell}); a utility glyph (light, windows, lifts, doors, water, growth) runs for as long as it is whole.
 * <p>
 * The rule is simple: a spell is a combat spell when it hurts or holds creatures (burns, cuts, sears, drowns, binds,
 * cages, freezes, mires, chokes or steers them). The table below names every spell of the library and of the forbidden
 * library; {@link #combat(SpellProgram)} is the rule a drawn glyph is judged by, and a test keeps the two in step, so
 * a glyph drawn a little differently from its grimoire page is judged the same.
 */
public final class SpellKind {
    private SpellKind() {}

    public enum Kind { COMBAT, UTILITY }

    /** Every spell of the grimoires and the forbidden library, by its page name. */
    public static final Map<String, Kind> TABLE = table(
            // fire
            "pillar_of_flame", Kind.COMBAT, "fire_bolts", Kind.COMBAT, "everburning_pillar", Kind.COMBAT,
            "sentinel_bolts", Kind.COMBAT, "pillar_and_volley", Kind.COMBAT, "fan_of_flame", Kind.COMBAT,
            "snare_of_flame", Kind.COMBAT, "ring_of_fire", Kind.COMBAT, "flare_shot", Kind.COMBAT,
            "ember_rain", Kind.COMBAT, "firewall", Kind.COMBAT, "firestorm", Kind.COMBAT, "steam_pillar", Kind.COMBAT,
            "warming_hearth", Kind.UTILITY, "pyreball", Kind.UTILITY,
            // water
            "spilling_water", Kind.UTILITY, "tidal_ring", Kind.UTILITY, "rising_water", Kind.UTILITY,
            "water_horse", Kind.UTILITY, "breath_of_the_deep", Kind.UTILITY, "rainflinger", Kind.UTILITY,
            "floating_drops", Kind.UTILITY, "fire_horse", Kind.UTILITY, "wind_horse", Kind.UTILITY, "earth_horse", Kind.UTILITY,
            "light_horse", Kind.UTILITY,
            "water_jet", Kind.COMBAT, "water_cage", Kind.COMBAT, "water_bolts", Kind.COMBAT, "rising_wave", Kind.COMBAT,
            "water_whip", Kind.COMBAT, "whirlpool", Kind.COMBAT, "water_dragon", Kind.COMBAT, "rime", Kind.COMBAT, "mud", Kind.COMBAT,
            // wind
            "wind_underfoot", Kind.UTILITY, "gathering_wind", Kind.UTILITY, "feather_fall", Kind.UTILITY,
            "sylph_step", Kind.UTILITY, "gathering_breeze", Kind.UTILITY, "updraft", Kind.UTILITY, "stoop", Kind.UTILITY,
            "wall_of_wind", Kind.COMBAT, "scorching_gale", Kind.COMBAT, "hurling_gale", Kind.COMBAT, "gale_slash", Kind.COMBAT, "stifling_air", Kind.COMBAT,
            // earth
            "stone_breaker", Kind.UTILITY, "bed_of_sand", Kind.UTILITY, "earthen_wall", Kind.UTILITY,
            "rising_earth", Kind.UTILITY, "quickening_soil", Kind.UTILITY, "wall_bend", Kind.UTILITY,
            "beast_repellent", Kind.UTILITY, "wall_breaker", Kind.UTILITY, "breakers_stair", Kind.UTILITY,
            "vein_unravelling", Kind.UTILITY, "shoring_seal", Kind.UTILITY, "boulder_stretch_rope", Kind.UTILITY,
            "pitfall", Kind.UTILITY,
            "mire", Kind.COMBAT, "stone_spear", Kind.COMBAT, "sand_cage", Kind.COMBAT, "spike_ring", Kind.COMBAT,
            "sandstorm", Kind.COMBAT, "molten_ground", Kind.COMBAT,
            // light and crystal
            "birds_of_light", Kind.UTILITY, "beacon_of_birds", Kind.UTILITY, "lantern", Kind.UTILITY,
            "great_lantern", Kind.UTILITY, "floatglow_lamp", Kind.UTILITY, "rain_of_light", Kind.UTILITY,
            "lance_of_light", Kind.COMBAT, "sunlit_spill", Kind.COMBAT, "binding_threads", Kind.COMBAT,
            "light_beam", Kind.COMBAT, "prism", Kind.COMBAT,
            "crystal_ward", Kind.UTILITY,
            "crystal_needles", Kind.COMBAT, "crystal_shard", Kind.COMBAT, "crystal_lance", Kind.COMBAT,
            // signs in the middle
            "windowway", Kind.UTILITY, "waymark_window", Kind.UTILITY, "night_eye", Kind.UTILITY,
            "veil_of_unseeing", Kind.UTILITY, "seal_of_obliviation", Kind.UTILITY,
            "puppet_dance", Kind.COMBAT, "tetias_cloud", Kind.UTILITY,
            // the forbidden library: every one of them is aimed at a body
            "petrification", Kind.COMBAT, "spike", Kind.COMBAT, "scalewolf_curse", Kind.COMBAT,
            "creeping_blight", Kind.COMBAT, "stolen_breath", Kind.COMBAT, "marionette", Kind.COMBAT, "dread", Kind.COMBAT,
            "illusory_labyrinth", Kind.COMBAT, "time_reversal", Kind.COMBAT, "skin_glyph", Kind.COMBAT,
            "twin_bottle", Kind.COMBAT, "brittle_flesh", Kind.COMBAT, "leech", Kind.COMBAT);

    private static Map<String, Kind> table(Object... pairs) {
        Map<String, Kind> m = new TreeMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], (Kind) pairs[i + 1]);
        return java.util.Collections.unmodifiableMap(m);
    }

    /** The mods that make any spell hold or hurt what it touches. */
    private static final int HOLDS = SpellProgram.AIM | SpellProgram.BIND | SpellProgram.PUPPET | SpellProgram.CAGE
            | SpellProgram.LASH | SpellProgram.FIRESTORM | SpellProgram.RIME | SpellProgram.MUD | SpellProgram.SANDSTORM
            | SpellProgram.PRISM | SpellProgram.WALL | SpellProgram.SCORCH | SpellProgram.MAGMA;

    public static Kind of(SpellProgram p) {
        return combat(p) ? Kind.COMBAT : Kind.UTILITY;
    }

    /** Whether the spell, or any layer of it, hurts or holds creatures. */
    public static boolean combat(SpellProgram p) {
        if (p == null) return false;
        if (p.form() == Form.CURSE || p.form() == Form.PETRIFY || p.curse() != null) return true;
        // (a Boulder-Stretch Rope's Weave ties stone, not a creature)
        if (p.form() != Form.ROPE && (p.mods() & HOLDS) != 0) return true;
        if (own(p)) return true;
        for (SpellProgram l : p.layers()) if (combat(l)) return true;
        return false;
    }

    private static boolean own(SpellProgram p) {
        Sigil el = p.element();
        if (el == null) return false;
        boolean gentle = p.gentle();
        return switch (p.form()) {
            // Stoop (Wind Underfoot with Bolts) drives the witch herself, at no one
            case BOLTS -> el != Sigil.WIND_UNDERFOOT;
            // the beam of a beacon (with birds round it) is a signal, not a weapon
            case BEAM -> switch (el) {
                case FIRE, CRYSTAL, WATER -> !gentle;
                case LIGHT -> !gentle && p.birds() == 0;
                default -> false;
            };
            case SPILL -> switch (el) {
                case FIRE -> !gentle;
                case LIGHT, CRYSTAL, AERIFORMS -> true;
                default -> false;
            };
            case PULL -> !p.has(SpellProgram.BEND) && !p.has(SpellProgram.GATHER) && switch (el) {
                case FIRE, WATER -> !gentle;
                case EARTH -> !p.inverted();
                default -> false;
            };
            case RAIN -> (el == Sigil.FIRE && !gentle) || el == Sigil.EARTH;
            case BIRD -> el == Sigil.FIRE;
            case WATER_DRAGON -> true;
            // a Radial sign sends Water out as a Rising Wave and Earth as a Spike Ring
            case MANIFEST -> gentle && (el == Sigil.WATER || el == Sigil.EARTH);
            default -> false;
        };
    }

    /** Whether combat glyphs are held to a duration and a cooldown on this server. */
    public static boolean limited() {
        return ServerConfig.get(ServerConfig.COMBAT_LIMITS);
    }

    public static int activeTicks() {
        return ServerConfig.get(ServerConfig.COMBAT_DURATION_SECONDS) * 20;
    }

    public static int cooldownTicks() {
        return ServerConfig.get(ServerConfig.COMBAT_COOLDOWN_SECONDS) * 20;
    }
}
