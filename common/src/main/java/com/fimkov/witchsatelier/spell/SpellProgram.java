package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public record SpellProgram(
        Sigil element,
        SignType centerSign,
        Form form,
        boolean inverted,
        Vec3 origin,
        Vec3 normal,
        Vec3 direction,
        double radius,
        double power,
        int duration,
        boolean focused,
        boolean gentle,
        boolean spread,
        double vortex,
        int bolts,
        double misfire,
        boolean hidden,
        int birds,
        List<SpellProgram> layers,
        boolean cushion,
        int mods,
        Curse curse
) {
    public static final int AIM = 1;

    public static final int WARD = 2;

    public static final int BIND = 4;

    public static final int PUPPET = 8;

    public static final int GATHER = 16;

    public static final int TREAD = 32;

    public static final int SOFT = 64;

    public static final int MIST = 128;

    public static final int DRY = 256;

    public static final int REPEL = 512;

    public static final int WALL = 1024;

    public static final int BEND = 2048;

    public static final int CAGE = 4096;

    public static final int STEED = 8192;

    /** Fire with a Wind lune: the pull becomes a burning whirlwind (Firestorm). */
    public static final int FIRESTORM = 1 << 14;

    /** Water with a Wind lune: what it touches freezes (Rime). */
    public static final int RIME = 1 << 15;

    /** Water with an Earth lune: what it touches is mired (Mud). */
    public static final int MUD = 1 << 16;

    /** Earth with a Wind lune: a cloud of grit that blinds and grinds (Sandstorm). */
    public static final int SANDSTORM = 1 << 17;

    /** Light with a Crystal lune: the beam splits in three (Prism). */
    public static final int PRISM = 1 << 18;

    /** Wind with a Fire lune: a hot wind that thaws, dries and singes (Scorching Gale). */
    public static final int SCORCH = 1 << 21;

    /** Earth with a Fire lune: the ground under the glyph glows red hot for a while (Molten Ground). */
    public static final int MAGMA = 1 << 20;

    /** A Bend with a Direction: the beam lashes (Water Whip) or cuts a crescent (Gale Slash). */
    public static final int LASH = 1 << 19;

    public static final int REGION_IN = 1 << 22, REGION_OUT = 1 << 23, REGION_SIDE = 1 << 24, REGION_OCTANT = 25, TREAD_INVERTED = 1 << 28;

    public boolean has(int mod) {
        return (mods & mod) != 0;
    }

    public SpellProgram(Sigil element, SignType centerSign, Form form, boolean inverted, Vec3 origin, Vec3 normal, Vec3 direction,
                        double radius, double power, int duration, boolean focused, boolean gentle, boolean spread, double vortex,
                        int bolts, double misfire, boolean hidden, int birds, List<SpellProgram> layers, boolean cushion) {
        this(element, centerSign, form, inverted, origin, normal, direction, radius, power, duration, focused, gentle, spread,
                vortex, bolts, misfire, hidden, birds, layers, cushion, 0, null);
    }

    public SpellProgram withMods(int mods) {
        return new SpellProgram(element, centerSign, form, inverted, origin, normal, direction, radius, power, duration,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, layers, cushion, mods, curse);
    }

    public SpellProgram(Sigil element, SignType centerSign, Form form, boolean inverted, Vec3 origin, Vec3 normal, Vec3 direction,
                        double radius, double power, int duration, boolean focused, boolean gentle, boolean spread, double vortex,
                        int bolts, double misfire, boolean hidden, int birds) {
        this(element, centerSign, form, inverted, origin, normal, direction, radius, power, duration, focused, gentle, spread,
                vortex, bolts, misfire, hidden, birds, List.of(), false, 0, null);
    }

    public enum Form {
        BEAM,

        SPILL,

        BOLTS,

        LIFT,

        PULL,

        CRUSH,

        RESTORE,

        BIRD,

        RAIN,

        MANIFEST,

        CENTER_SIGN,

        BURST,

        FIZZLE,

        PETRIFY,

        OBLIVION,

        /** Forbidden magic on bodies, time and space; which one is {@link #curse()}. */
        CURSE,

        /** Earthworks (see {@link Mining}): the Wall Breaker's bore, straight into what it is drawn on. */
        BORE,

        /** Earthworks: a Wall Breaker steered by a Direction, a stair. */
        STAIR,

        /** Earthworks: crushing that follows one kind of block through a seam. */
        VEIN,

        /** Earthworks: loose grains packed rigid round the glyph. */
        SHORE,

        /** Earthworks: the stone stretched out as a ribbon (Boulder Stretch Rope). */
        ROPE,

        /** Qifrey's dragon out of the water of the clouds (see {@link WaterDragon}); {@link #bolts()} is its length in blocks. */
        WATER_DRAGON
    }

    /** The forbidden spells (see {@link Curses}); each is cast once and leaves its mark on what it took. */
    public enum Curse {
        SPIKE, SCALEWOLF, BLIGHT, STOLEN_BREATH, MARIONETTE, DREAD, LABYRINTH, TIME_REVERSAL, SKIN_GLYPH, TWIN_BOTTLE, BRITTLE, LEECH
    }

    public SpellProgram withPose(Vec3 origin, Vec3 normal, Vec3 direction) {
        List<SpellProgram> posed = layers.isEmpty() ? layers
                : layers.stream().map(l -> l.withPose(origin, normal, direction)).toList();
        return new SpellProgram(element, centerSign, form, inverted, origin, normal, direction, radius, power, duration,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, posed, cushion, mods, curse);
    }

    /**
     * This program carried along rigidly: {@code place} maps its origin and {@code turn} its normal and direction, its
     * layers' too (a Glyph Plate riding a Create contraption, see {@link ActiveSpell#follow}).
     */
    public SpellProgram moved(java.util.function.UnaryOperator<Vec3> place, java.util.function.UnaryOperator<Vec3> turn) {
        List<SpellProgram> ml = layers.isEmpty() ? layers : layers.stream().map(l -> l.moved(place, turn)).toList();
        return new SpellProgram(element, centerSign, form, inverted, place.apply(origin), turn.apply(normal), turn.apply(direction),
                radius, power, duration, focused, gentle, spread, vortex, bolts, misfire, hidden, birds, ml, cushion, mods, curse);
    }

    public SpellProgram withCurse(Curse c) {
        return new SpellProgram(element, centerSign, c == null ? form : Form.CURSE, inverted, origin, normal, direction, radius, power, duration,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, layers, cushion, mods, c);
    }

    /** A curse that lasts so many ticks (a banded glyph's core gives its own duration otherwise). */
    public SpellProgram withCurse(Curse c, int ticks) {
        return new SpellProgram(element, centerSign, c == null ? form : Form.CURSE, inverted, origin, normal, direction, radius, power, ticks,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, List.of(), cushion, mods, c);
    }

    public SpellProgram withForm(Form f) {
        return new SpellProgram(element, centerSign, f, inverted, origin, normal, direction, radius, power, duration,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, layers, cushion, mods, curse);
    }

    public SpellProgram amplified(double factor) {
        List<SpellProgram> amp = layers.stream().map(l -> l.amplified(factor)).toList();
        return new SpellProgram(element, centerSign, form, inverted, origin, normal, direction, radius, power * factor,
                (int) (duration * (1 + (factor - 1) * 0.4)), focused, gentle, spread, vortex,
                form == Form.BOLTS ? (int) Math.ceil(bolts * factor) : bolts, misfire, hidden, (int) Math.ceil(birds * factor), amp, cushion, mods, curse);
    }

    public SpellProgram layered(Sigil element, double radius, double power, int duration, boolean focused, int birds, int bolts,
                                List<SpellProgram> layers, boolean cushion) {
        return new SpellProgram(element, centerSign, form, inverted, origin, normal, direction, radius, power, duration,
                focused, gentle, spread, vortex, bolts, misfire, hidden, birds, layers, cushion, mods, curse);
    }

    public String summary() {
        StringBuilder sb = new StringBuilder();
        if (form == Form.BURST) return "empty ring";
        if (form == Form.FIZZLE) return "the ring closes, but nothing answers";
        if (form == Form.CURSE && curse != null) return "forbidden: " + pretty(curse.name()) + String.format(" · power %.1f", power);
        sb.append(element != null ? pretty(element.name()) : centerSign != null ? pretty(centerSign.name()) : "?");
        sb.append(" · ").append(pretty(form.name()));
        if (inverted) sb.append(" (reversed)");
        if (focused) sb.append(" · focused");
        if (gentle) sb.append(" · gentle");
        if (spread) sb.append(" · fanned");
        if (Math.abs(vortex) > 0.01) sb.append(" · swirling");
        if (form == Form.BOLTS) sb.append(" ×").append(bolts);
        if (birds > 0) sb.append(" · birds ×").append(birds);
        if (cushion) sb.append(" · cushioned");
        if (has(AIM)) sb.append(" · aiming");
        if (has(WARD)) sb.append(" · warding");
        if (has(BIND)) sb.append(" · binding");
        if (has(PUPPET)) sb.append(" · puppets");
        if (has(GATHER)) sb.append(" · gathering");
        for (SpellProgram l : layers) sb.append(" + [").append(l.element() == null ? "?" : pretty(l.element().name())).append(' ').append(pretty(l.form().name())).append(']');
        sb.append(String.format(" · power %.1f · %.1fs", power, duration / 20.0));
        return sb.toString();
    }

    private static String pretty(String s) {
        String l = s.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(l.charAt(0)) + l.substring(1);
    }
}
