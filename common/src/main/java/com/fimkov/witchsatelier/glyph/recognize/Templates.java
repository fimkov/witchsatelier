package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;

import java.util.ArrayList;
import java.util.List;

public final class Templates {
    public record Template(String id, Sigil sigil, SignType sign, boolean reversed, List<List<Pt>> strokes, Pt[] cloud) {
        static Template sigil(Sigil s, Shapes shape) {
            List<List<Pt>> st = shape.build();
            return new Template(s.name().toLowerCase(), s, null, false, st, PointCloud.normalize(st));
        }

        static Template sign(SignType t, boolean reversed, Shapes shape) {
            List<List<Pt>> st = shape.build();
            String id = t.name().toLowerCase() + (reversed ? "_reversed" : "");
            return new Template(id, null, t, reversed, st, PointCloud.normalize(st));
        }
    }

    /** The current shapes: what new glyphs are drawn with and what the grimoire shows. */
    public static final List<Template> SIGILS = new ArrayList<>();
    public static final List<Template> SIGNS = new ArrayList<>();

    /**
     * Template sets are versioned so that a change of shape never breaks a glyph already drawn: every page and stroke
     * remembers the version it was drawn under, and is read with that version's shapes. Version 1 is everything drawn
     * before versions existed (saved data with no version reads as 1). A new drawing, or more ink on an old one, is
     * read with the current shapes only.
     * <p>
     * A version may also change only how the shapes are read: version 3 (1.9.0) has the shapes of version 2, read with a
     * more forgiving eye for rings drawn in pieces and for a Wind with no dots. A glyph drawn under version 2 keeps the
     * reading it had.
     */
    public static final int CURRENT = 3;
    /** Shapes of older versions, by version; a version missing here reads with the current shapes. */
    private static final java.util.Map<Integer, List<Template>> OLD_SIGILS = new java.util.HashMap<>(), OLD_SIGNS = new java.util.HashMap<>();
    private static final ThreadLocal<Integer> READING = new ThreadLocal<>();

    /** The template version being read now ({@link #CURRENT} outside {@link #readingAs}). */
    public static int readingVersion() {
        Integer v = READING.get();
        return v == null ? CURRENT : v;
    }

    /**
     * Shapes read from version 3 (1.9.0) on, beside the sigils: how a quick hand really draws some canon sigils. The
     * canon Crystal (a cross with two chevrons through it) is drawn by most as a lattice of crossed lines in a diamond,
     * which read as the Diamond sign (December 2026, a page of Crystal Needles cast a ward). They are only matched
     * against a mark that is a lattice ({@link SymbolRecognizer#latticeLike}), so rays or a triangle never read as one.
     */
    public static List<Template> handSigils() {
        return readingVersion() >= 3 ? HAND_SIGILS : List.of();
    }

    private static final List<Template> HAND_SIGILS;
    static {
        Shapes lattice = Shapes.of();
        for (double u : new double[]{-1, -1.0 / 3, 1.0 / 3, 1}) {
            double o = 0.15;
            lattice.line((u - 1 - o) / 2, (u + 1 + o) / 2, (u + 1 + o) / 2, (u - 1 - o) / 2);
            lattice.line((u - 1 - o) / 2, -(u + 1 + o) / 2, (u + 1 + o) / 2, -(u - 1 - o) / 2);
        }
        // three each way, the edges left off
        Shapes loose = Shapes.of();
        for (double u : new double[]{-0.5, 0, 0.5}) {
            loose.line((u - 1) / 2, (u + 1) / 2, (u + 1) / 2, (u - 1) / 2);
            loose.line((u - 1) / 2, -(u + 1) / 2, (u + 1) / 2, -(u - 1) / 2);
        }
        HAND_SIGILS = List.of(Template.sigil(Sigil.CRYSTAL, lattice), Template.sigil(Sigil.CRYSTAL, loose));
    }

    /** The sigil templates for the version being read now. */
    public static List<Template> sigils() {
        Integer v = READING.get();
        return v == null ? READ_SIGILS : OLD_SIGILS.getOrDefault(v, READ_SIGILS);
    }

    /** The sign templates for the version being read now. */
    public static List<Template> signs() {
        Integer v = READING.get();
        return v == null ? READ_SIGNS : OLD_SIGNS.getOrDefault(v, READ_SIGNS);
    }

    /** Runs {@code work} reading with the shapes of {@code version}. */
    public static <T> T readingAs(int version, java.util.function.Supplier<T> work) {
        Integer was = READING.get();
        READING.set(version);
        try {
            return work.get();
        } finally {
            if (was == null) READING.remove(); else READING.set(was);
        }
    }

    private static final List<Template> V1_SIGILS = new ArrayList<>(), V1_SIGNS = new ArrayList<>();
    /**
     * The current templates the reader matches against: all of them, except canon shapes that are only drawn (the
     * grimoire shows them) because they are near copies of an old shape and steal other marks when read.
     */
    private static final List<Template> READ_SIGILS = new ArrayList<>(), READ_SIGNS = new ArrayList<>();
    private static final java.util.Set<SignType> DRAWN_ONLY = java.util.EnumSet.of(SignType.FLOAT);
    /** Signs whose shape the canon pass (version 2) replaced, as the 1.7.0 notes list them. */
    private static final java.util.Set<SignType> REPLACED = java.util.EnumSet.of(SignType.BEND, SignType.REPETITION, SignType.RAIN,
            SignType.BIRD, SignType.DISPERSION, SignType.PULL, SignType.COLLECTION, SignType.BILLOWING, SignType.EYE, SignType.ENLARGE,
            SignType.REGION);

    static {
        v1(V1_SIGILS, V1_SIGNS);
        OLD_SIGILS.put(1, V1_SIGILS);
        OLD_SIGNS.put(1, V1_SIGNS);
        // the current set: the canon shapes, and of the old ones only those of marks the canon pass left as they were
        // (their several hand-drawn variants are still the same mark). A shape the canon replaced (every sigil, and the
        // signs in REPLACED) is read only on glyphs drawn under version 1. A mark with no canon shape to read (Apple,
        // and the drawn-only canon Float) keeps its old shape.
        canon(SIGILS, SIGNS);
        java.util.Set<Sigil> canonSigils = java.util.EnumSet.noneOf(Sigil.class);
        for (Template t : SIGILS) canonSigils.add(t.sigil());
        for (Template t : V1_SIGILS) if (!canonSigils.contains(t.sigil())) SIGILS.add(t);
        java.util.Set<String> readable = new java.util.HashSet<>();
        for (Template t : SIGNS) if (!DRAWN_ONLY.contains(t.sign())) readable.add(t.sign() + "/" + t.reversed());
        int canonSigns = SIGNS.size();
        for (Template t : V1_SIGNS)
            if (!REPLACED.contains(t.sign()) || !readable.contains(t.sign() + "/" + t.reversed())) SIGNS.add(t);
        READ_SIGILS.addAll(SIGILS);
        for (int i = 0; i < SIGNS.size(); i++) {
            Template t = SIGNS.get(i);
            if (i < canonSigns && DRAWN_ONLY.contains(t.sign())) continue;
            READ_SIGNS.add(t);
        }
    }

    /** Version 2: the canon shapes from the Witch Hat Atelier wiki (see delta-work/todo/wa-canon/shapes.md). */
    private static void canon(List<Template> sigils, List<Template> signs) {
        sigils.add(Template.sigil(Sigil.FIRE, Shapes.of()
                .polygon(-0.89, -0.53, 0.89, -0.53, 0, 1)
                .line(0, -0.53, 0, -1)
                .line(-0.45, 0.24, -0.85, 0.46)
                .line(0.45, 0.24, 0.85, 0.46)));
        sigils.add(Template.sigil(Sigil.WATER, teardrop(teardrop(Shapes.of()
                .wave(0, 0.2, -0.9, 0.9).poly(0, 0.9, 0.07, 0.95, 0.22, 0.97).poly(0, -0.9, -0.07, -0.95, -0.22, -0.97),
                -0.6, -0.3, 0.19, 0.78, 90), 0.6, 0.3, 0.19, 0.78, -90)));
        sigils.add(Template.sigil(Sigil.EARTH, Shapes.of()
                .line(-0.73, 0.67, 0.73, 0.67)
                .line(0, 0.67, 0, -0.7)
                .poly(-0.35, 0.23, -0.74, -0.14, 0, -0.7, 0.74, -0.14, 0.35, 0.23)
                .dot(-1, 0.1).dot(1, 0.1)));
        sigils.add(Template.sigil(Sigil.WIND, Shapes.of()
                .spiral(0, 0.42, 0.07, 0.38, 1.2, 108)
                .line(-0.38, 0.42, 0.38, -0.42)
                .spiral(0, -0.42, 0.07, 0.38, 1.2, 288)
                .line(-1, 0, -0.47, 0).line(-0.84, 0.37, -0.63, 0.18).line(-0.84, -0.37, -0.63, -0.18)
                .line(1, 0, 0.47, 0).line(0.84, 0.37, 0.63, 0.18).line(0.84, -0.37, 0.63, -0.18)));
        sigils.add(Template.sigil(Sigil.LIGHT, Shapes.of()
                .polygon(-0.56, -0.56, 0.56, -0.56, 0.56, 0.56, -0.56, 0.56)
                .polygon(0, 0.56, 0.56, 0, 0, -0.56, -0.56, 0)
                .line(0, 0.56, 0, 1).line(0, -0.56, 0, -1).line(0.56, 0, 1, 0).line(-0.56, 0, -1, 0)));
        sigils.add(Template.sigil(Sigil.WIND_UNDERFOOT, Shapes.of()
                .spiral(0.03, 0.52, 0.05, 0.36, 1.75, -45)
                .line(-0.22, 0.27, 0.22, -0.27)
                .spiral(-0.03, -0.52, 0.05, 0.36, 1.75, 135)
                .arc(0.1, 0, 0.62, 130, 230).arc(0.1, 0, 0.82, 120, 240).arc(0.05, 0, 1.0, 112, 248)
                .arc(-0.1, 0, 0.62, -50, 50).arc(-0.1, 0, 0.82, -60, 60).arc(-0.05, 0, 1.0, -68, 68)));
        sigils.add(Template.sigil(Sigil.AERIFORMS, Shapes.of()
                .spiral(0, 0.38, 0.06, 0.33, 1.2, 108)
                .line(-0.33, 0.38, 0.33, -0.38)
                .spiral(0, -0.38, 0.06, 0.33, 1.2, 288)
                .line(-1, 0, -0.53, 0).line(-0.93, 0.27, -0.53, 0).line(-0.93, -0.27, -0.53, 0)
                .line(-0.73, 0.42, -0.53, 0).line(-0.73, -0.42, -0.53, 0)
                .line(1, 0, 0.53, 0).line(0.93, 0.27, 0.53, 0).line(0.93, -0.27, 0.53, 0)
                .line(0.73, 0.42, 0.53, 0).line(0.73, -0.42, 0.53, 0)
                .dot(-0.78, 0.61).dot(-0.78, -0.61).dot(0.78, 0.61).dot(0.78, -0.61)));
        sigils.add(Template.sigil(Sigil.CRYSTAL, Shapes.of()
                .line(-0.84, -0.84, 0.84, 0.84)
                .line(-0.84, 0.84, 0.84, -0.84)
                .poly(-1, -0.39, 0, 0.61, 1, -0.39)
                .poly(-1, 0.39, 0, -0.61, 1, 0.39)));
        sign(signs, SignType.COLUMN, Shapes.of().line(0, -0.8, 0, 0.8).line(-0.8, 0.8, 0.8, 0.8));
        sign(signs, SignType.DISPERSION, Shapes.of()
                .line(0, 1, 0, -0.37).line(-0.7, -0.37, 0.7, -0.37)
                .arc(0, -0.125, 0.875, 217, 323));
        sign(signs, SignType.LEVITATION, Shapes.of()
                .line(0, -1, 0, 1).poly(-0.63, 0.19, 0, 1, 0.63, 0.19).line(-0.72, -1, 0.72, -1));
        sign(signs, SignType.PULL, Shapes.of()
                .line(0, 1, 0, -1)
                .polygon(-0.38, 0, 0.38, 0, 0, -0.55)
                .poly(-0.62, -0.34, 0, -1, 0.62, -0.34));
        sign(signs, SignType.CRUSH, Shapes.of().poly(-1, -0.3, -0.5, 0.3, 0, -0.3, 0.5, 0.3, 1, -0.3));
        sign(signs, SignType.FLOAT, Shapes.of().wave(-0.25, 0.2, -1, 1).wave(0.25, 0.2, -1, 1));
        sign(signs, SignType.DIRECTION, Shapes.of().poly(-0.8, -0.5, 0, 0.5, 0.8, -0.5));
        sign(signs, SignType.CONVERGENCE, Shapes.of().polygon(-0.8, 0.6, 0.8, 0.6, 0, -0.8));
        sign(signs, SignType.DIAMOND, Shapes.of().polygon(0, 1, 0.64, 0, 0, -1, -0.64, 0));
        sign(signs, SignType.WINDOW, Shapes.of().polygon(-0.57, -0.57, 0.57, -0.57, 0.57, 0.57, -0.57, 0.57).line(-1, 0, 1, 0).line(0, -1, 0, 1));
        sign(signs, SignType.COLLECTION, Shapes.of().poly(0.86, -1, -0.86, 1, 0.86, 1, -0.86, -1));
        sign(signs, SignType.CROSSHAIR, Shapes.of().line(0, 0.2, 0, 1).line(0, -0.2, 0, -1).line(0.2, 0, 0.8, 0).line(-0.2, 0, -0.8, 0));
        sign(signs, SignType.RADIAL, Shapes.of().arc(0, -0.46, 1, 0, 180).arc(0, -0.54, 0.43, 0, 180));
        sign(signs, SignType.BOLT, Shapes.of().line(0, -1, 0, 1).polygon(0, 0.32, 0.26, 0, 0, -0.32, -0.26, 0));
        sign(signs, SignType.BILLOWING, Shapes.of()
                .drop(0, 0.68, 0.28, -90).drop(0, -0.68, 0.28, 90).drop(0.68, 0, 0.28, 180).drop(-0.68, 0, 0.28, 0));
        sign(signs, SignType.EYE, Shapes.of()
                .arc(0, -0.6, 1.17, 31, 149).arc(0, 0.6, 1.17, 211, 329)
                .spiral(0, 0, 0.03, 0.22, 2.5, 0));
        sign(signs, SignType.BEND, Shapes.of().poly(-0.49, -0.48, 0, -1, 0, 1, 0.5, 0.45));
        sign(signs, SignType.REPETITION, Shapes.of()
                .circle(0, 0, 0.68)
                .poly(-0.99, -0.2, -0.68, 0.12, -0.4, -0.13, -0.15, -0.27, 0.1, -0.25, 0.26, -0.06)
                .poly(-0.3, 0.06, -0.15, 0.25, 0.05, 0.29, 0.35, 0.12, 0.65, -0.13, 1.0, 0.2)
                .dot(0, 0));
        sign(signs, SignType.VISION, Shapes.of().line(-1, 0, 1, 0).line(0, -1, 0, 1).line(-0.71, -0.71, 0.71, 0.71).line(-0.71, 0.71, 0.71, -0.71));
        sign(signs, SignType.WEAVE, Shapes.of().arc(0, 0.08, 1.0, -51, 231).line(-0.66, -0.73, -0.98, -1).line(0.66, -0.73, 0.98, -1));
        Shapes en = Shapes.of();
        for (int qx = -1; qx <= 1; qx += 2)
            for (int qy = -1; qy <= 1; qy += 2)
                for (int k = 0; k < 3; k++) {
                    double o = 1 - 0.2 * k;
                    en.poly(qx * 0.18, qy * o, qx * o, qy * o, qx * o, qy * 0.18);
                }
        sign(signs, SignType.ENLARGE, en);
        sign(signs, SignType.RAIN, Shapes.of()
                .arc(0, 1.825, 1.325, 238, 302).arc(0, -1.825, 1.325, 58, 122)
                .arc(1.825, 0, 1.325, 148, 212).arc(-1.825, 0, 1.325, -32, 32)
                .line(0, 0.5, 0, 1).line(-0.17, 0.53, -0.17, 0.8).line(0.17, 0.53, 0.17, 0.8)
                .line(0, -0.5, 0, -1).line(-0.17, -0.53, -0.17, -0.8).line(0.17, -0.53, 0.17, -0.8)
                .line(0.5, 0, 1, 0).line(0.53, -0.17, 0.8, -0.17).line(0.53, 0.17, 0.8, 0.17)
                .line(-0.5, 0, -1, 0).line(-0.53, -0.17, -0.8, -0.17).line(-0.53, 0.17, -0.8, 0.17));
        sign(signs, SignType.BIRD, Shapes.of()
                .poly(-0.34, 0.34, -0.15, 0.45, -0.04, 0.6, 0, 0.71, 0.04, 0.6, 0.15, 0.45, 0.35, 0.34)
                .arc(-0.05, -0.12, 0.75, 128, 232)
                .poly(-0.56, 0.16, -0.74, -0.11, -0.56, -0.41)
                .line(-0.92, 0.05, -0.83, -0.03).line(-1, -0.12, -0.86, -0.12).line(-0.92, -0.29, -0.83, -0.2)
                .arc(0.05, -0.12, 0.75, -52, 52)
                .poly(0.56, 0.16, 0.74, -0.11, 0.56, -0.41)
                .line(0.92, 0.05, 0.83, -0.03).line(1, -0.12, 0.86, -0.12).line(0.92, -0.29, 0.83, -0.2));
        // ours, not canon: a closed box on a stem, kept well apart from the canon Dispersion's bowl
        sign(signs, SignType.REGION, Shapes.of().line(0, -1, 0, 0.2).polygon(-0.55, 0.2, 0.55, 0.2, 0.55, 0.95, -0.55, 0.95));
        sign(signs, SignType.DANCING_PUPPET, Shapes.of()
                .circle(0, 0.69, 0.16).circle(0, -0.69, 0.16).circle(0.69, 0, 0.16).circle(-0.69, 0, 0.16)
                .arc(0, 0, 0.69, 13, 77).arc(0, 0, 0.69, 103, 167).arc(0, 0, 0.69, 193, 257).arc(0, 0, 0.69, 283, 347)
                .arc(0, 1.6, 0.71, 234, 306).arc(0, -1.6, 0.71, 54, 126).arc(1.6, 0, 0.71, 144, 216).arc(-1.6, 0, 0.71, -36, 36)
                .line(0.51, 0.52, 0.72, 0.73).line(-0.51, 0.52, -0.72, 0.73).line(0.51, -0.52, 0.72, -0.73).line(-0.51, -0.52, -0.72, -0.73));
    }

    /** Version 1: the shapes before the canon pass (2026-12). */
    private static void v1(List<Template> sigils, List<Template> signs) {
        sigils.add(Template.sigil(Sigil.FIRE, Shapes.of()
                .polygon(-0.7, -0.4, 0.7, -0.4, 0, 0.8)
                .line(0, 0.8, 0, -1)));

        sigils.add(Template.sigil(Sigil.FIRE, Shapes.of()
                .arc(0, -0.4, 0.75, 0, 180)
                .line(-0.75, -0.4, 0.75, -0.4)
                .line(0, 0.45, 0, -1)));
        sigils.add(Template.sigil(Sigil.FIRE, Shapes.of()
                .arc(0, -0.35, 0.7, 0, 180)
                .line(-0.7, -0.35, 0.7, -0.35)
                .line(0, 0.6, 0, -0.95)));
        sigils.add(Template.sigil(Sigil.WATER, Shapes.of()
                .wave(0, 0.3, -0.9, 0.9)
                .drop(-0.75, -0.2, 0.18, 90)
                .drop(0.75, 0.2, 0.18, -90)));
        sigils.add(Template.sigil(Sigil.EARTH, Shapes.of()
                .line(-0.8, 0.6, 0.8, 0.6)
                .poly(-0.5, 0.6, 0, -0.2, 0.5, 0.6)
                .line(0, 0.6, 0, -0.9)
                .dot(-0.95, 0.05)
                .dot(0.95, 0.05)));

        sigils.add(Template.sigil(Sigil.EARTH, Shapes.of()
                .polygon(-0.8, 0.6, 0.8, 0.6, 0, -0.22)
                .line(0, 0.6, 0, -0.95)
                .dot(-0.68, -0.22)
                .dot(0.68, -0.22)));
        sigils.add(Template.sigil(Sigil.WIND, Shapes.of()
                .arc(0, 0.3, 0.3, 0, 270)
                .arc(0, -0.3, 0.3, 90, -180)
                .line(-1, 0.4, -0.55, 0.15).line(-1, 0, -0.5, 0).line(-1, -0.4, -0.55, -0.15)
                .line(1, 0.4, 0.55, 0.15).line(1, 0, 0.5, 0).line(1, -0.4, 0.55, -0.15)));

        sigils.add(Template.sigil(Sigil.WIND, Shapes.of()
                .arc(0, 0.32, 0.28, 0, 270)
                .arc(0, -0.32, 0.28, 90, -180)
                .line(-0.95, 0.7, -0.45, 0.35).line(-1, 0, -0.5, 0).line(-0.95, -0.7, -0.45, -0.35)
                .line(0.95, 0.7, 0.45, 0.35).line(1, 0, 0.5, 0).line(0.95, -0.7, 0.45, -0.35)));
        sigils.add(Template.sigil(Sigil.LIGHT, Shapes.of()
                .polygon(0, 0.6, 0.6, 0, 0, -0.6, -0.6, 0)
                .line(-1, 0, 1, 0)
                .line(0, -1, 0, 1)));
        sigils.add(Template.sigil(Sigil.WIND_UNDERFOOT, Shapes.of()
                .circle(0, 0, 1)
                .spiral(0.3, 0, 0.45, 0.05, 1.2, 180)
                .spiral(-0.3, 0, 0.45, 0.05, 1.2, 0)));
        sigils.add(Template.sigil(Sigil.AERIFORMS, Shapes.of()
                .arc(0, 0.3, 0.3, 0, 270)
                .arc(0, -0.3, 0.3, 90, -180)
                .line(-1, 0, -0.45, 0).poly(-0.62, 0.17, -0.45, 0, -0.62, -0.17)
                .line(1, 0, 0.45, 0).poly(0.62, 0.17, 0.45, 0, 0.62, -0.17)
                .dot(-0.75, 0.6).dot(0.75, -0.6)));

        sigils.add(Template.sigil(Sigil.APPLE, Shapes.of().polygon(appleBody(true)).line(0, 0.4, 0.1, 0.95).drop(0.27, 0.78, 0.12, 15)));
        sigils.add(Template.sigil(Sigil.CRYSTAL, Shapes.of()
                .line(-1, -0.5, 0.5, 1).line(-1, -1, 1, 1).line(-0.5, -1, 1, 0.5)
                .line(-1, 0.5, 0.5, -1).line(-1, 1, 1, -1).line(-0.5, 1, 1, -0.5)));

        sign(signs, SignType.COLUMN, Shapes.of().line(0, -1, 0, 1).line(-0.5, 1, 0.5, 1));
        sign(signs, SignType.COLUMN, Shapes.of().line(0, -0.8, 0, 0.8).line(-0.8, 0.8, 0.8, 0.8));
        sign(signs, SignType.COLUMN, Shapes.of().line(0, -0.6, 0, 0.6).line(-1, 0.6, 1, 0.6));
        sign(signs, SignType.DISPERSION, Shapes.of().line(0, -0.2, 0, 1).line(-0.5, -0.2, 0.5, -0.2).arc(0, -0.2, 0.5, 180, 360));
        sign(signs, SignType.LEVITATION, Shapes.of().line(0, -1, 0, 1).poly(-0.4, 0.6, 0, 1, 0.4, 0.6).line(-0.4, -1, 0.4, -1));
        sign(signs, SignType.PULL, Shapes.of().line(0, 1, 0, -1)
                .poly(-0.45, -0.15, 0, -0.55, 0.45, -0.15)
                .poly(-0.45, -0.6, 0, -1, 0.45, -0.6));
        sign(signs, SignType.CRUSH, Shapes.of().poly(-1, -0.3, -0.5, 0.3, 0, -0.3, 0.5, 0.3, 1, -0.3));
        sign(signs, SignType.FLOAT, Shapes.of().wave(-0.35, 0.22, -1, 1).wave(0.35, 0.22, -1, 1));
        sign(signs, SignType.DIRECTION, Shapes.of().poly(-0.8, -0.5, 0, 0.5, 0.8, -0.5));
        sign(signs, SignType.CONVERGENCE, Shapes.of().polygon(-0.8, 0.6, 0.8, 0.6, 0, -0.8));
        sign(signs, SignType.DIAMOND, Shapes.of().polygon(0, 1, 0.5, 0, 0, -1, -0.5, 0));
        sign(signs, SignType.WINDOW, Shapes.of().polygon(-0.6, -0.6, 0.6, -0.6, 0.6, 0.6, -0.6, 0.6).line(-1, 0, 1, 0).line(0, -1, 0, 1));
        sign(signs, SignType.COLLECTION, Shapes.of().poly(-0.7, 1, 0.7, 1, -0.7, -1, 0.7, -1, -0.7, 1));
        sign(signs, SignType.CROSSHAIR, Shapes.of().line(0, 0.3, 0, 1).line(0, -0.3, 0, -1).line(0.3, 0, 1, 0).line(-0.3, 0, -1, 0));
        sign(signs, SignType.RADIAL, Shapes.of().arc(0, -0.5, 1, 0, 180).arc(0, -0.5, 0.55, 0, 180));
        sign(signs, SignType.BOLT, Shapes.of().line(0, -1, 0, 1).polygon(0, 0.35, 0.22, 0, 0, -0.35, -0.22, 0));
        sign(signs, SignType.BILLOWING, Shapes.of().circle(0, 0.5, 0.35).circle(0, -0.5, 0.35).circle(0.5, 0, 0.35).circle(-0.5, 0, 0.35));
        sign(signs, SignType.EYE, Shapes.of().arc(0, -0.6, 1.17, 31, 149).arc(0, 0.6, 1.17, 211, 329).circle(0, 0, 0.15));
        sign(signs, SignType.BEND, Shapes.of().poly(-0.35, 0.65, 0, 1, 0, -1));
        sign(signs, SignType.REPETITION, Shapes.of()
                .arc(0, -0.5, 0.95, 30, 150).arc(0, 0.5, 0.95, 210, 330)
                .spiral(0, 0, 0.32, 0.05, 1.3, 0)
                .line(-0.3, -0.45, -0.45, -0.85).line(0, -0.5, 0, -0.95).line(0.3, -0.45, 0.45, -0.85));
        sign(signs, SignType.VISION, Shapes.of().line(-1, 0, 1, 0).line(0, -1, 0, 1).line(-0.7, -0.7, 0.7, 0.7).line(-0.7, 0.7, 0.7, -0.7));
        sign(signs, SignType.WEAVE, Shapes.of().arc(0, 0.1, 0.8, -60, 240).line(-0.4, -0.59, -0.75, -0.9).line(0.4, -0.59, 0.75, -0.9));

        sign(signs, SignType.ENLARGE, false, enlarge(true));
        sign(signs, SignType.ENLARGE, true, enlarge(false));
        sign(signs, SignType.RAIN, Shapes.of()
                .polygon(0, 1, 0.3, 0.3, 1, 0, 0.3, -0.3, 0, -1, -0.3, -0.3, -1, 0, -0.3, 0.3)
                .line(0.45, 0.45, 0.75, 0.75).line(-0.45, 0.45, -0.75, 0.75)
                .line(0.45, -0.45, 0.75, -0.75).line(-0.45, -0.45, -0.75, -0.75));

        sign(signs, SignType.BIRD, Shapes.of()
                .arc(0, -0.35, 0.95, 20, 160)
                .line(0, 0.95, 0, -0.55)
                .poly(-0.32, -0.95, 0, -0.55, 0.32, -0.95));

        sign(signs, SignType.HORSE, Shapes.of()
                .poly(-0.55, -1, -0.45, 0.15, -0.15, 0.75, -0.05, 1, 0.08, 0.62, 0.9, 0.2, 0.8, -0.12, 0.15, 0, 0.35, -1));

        sign(signs, SignType.REGION, Shapes.of().line(0, -1, 0, 0.2).poly(-0.55, 0.95, -0.55, 0.2, 0.55, 0.2, 0.55, 0.95));

        sign(signs, SignType.TREAD, Shapes.of().poly(-0.9, -0.9, -0.9, -0.3, -0.3, -0.3, -0.3, 0.3, 0.3, 0.3, 0.3, 0.9, 0.9, 0.9));
        sign(signs, SignType.DANCING_PUPPET, Shapes.of()
                .circle(0, 0.75, 0.2).circle(0, -0.75, 0.2).circle(0.75, 0, 0.2).circle(-0.75, 0, 0.2)
                .arc(0, 0, 0.75, 15, 75).arc(0, 0, 0.75, 105, 165).arc(0, 0, 0.75, 195, 255).arc(0, 0, 0.75, 285, 345));
    }

    /** Teardrop whose tip sits {@code tipDist} from the round end's centre. */
    private static Shapes teardrop(Shapes s, double x, double y, double r, double tipDist, double dirDeg) {
        double dir = Math.toRadians(dirDeg);
        List<Double> xy = new ArrayList<>();
        xy.add(x + Math.cos(dir) * tipDist); xy.add(y + Math.sin(dir) * tipDist);
        double half = Math.toDegrees(Math.acos(Math.min(1, r / tipDist)));
        for (int i = 0; i <= 18; i++) {
            double a = dir + Math.toRadians(half + i * (360 - 2 * half) / 18);
            xy.add(x + Math.cos(a) * r); xy.add(y + Math.sin(a) * r);
        }
        xy.add(xy.get(0)); xy.add(xy.get(1));
        return s.poly(xy.stream().mapToDouble(Double::doubleValue).toArray());
    }

    private static double[] appleBody(boolean dented) {
        int n = 36;
        double[] xy = new double[n * 2];
        for (int i = 0; i < n; i++) {
            double deg = 90 + i * 360.0 / n;
            double top = (deg - 90 + 180) % 360 - 180, bottom = (deg - 270 + 180) % 360 - 180;
            double r = 0.75 * (1 - (dented ? 0.24 * Math.exp(-Math.pow(top / 30, 2)) + 0.07 * Math.exp(-Math.pow(bottom / 30, 2)) : 0));
            xy[i * 2] = Math.cos(Math.toRadians(deg)) * r * 1.08;
            xy[i * 2 + 1] = -0.15 + Math.sin(Math.toRadians(deg)) * r;
        }
        return xy;
    }

    private static Shapes enlarge(boolean outward) {
        Shapes s = Shapes.of();
        for (int qx = -1; qx <= 1; qx += 2) {
            for (int qy = -1; qy <= 1; qy += 2) {
                double vx = outward ? qx * 1.0 : qx * 0.25, vy = outward ? qy * 1.0 : qy * 0.25;
                double dir = outward ? -1 : 1;
                s.poly(vx + dir * qx * 0.55, vy, vx, vy, vx, vy + dir * qy * 0.55);
                double ix = vx + dir * qx * 0.18, iy = vy + dir * qy * 0.18;
                s.poly(ix + dir * qx * 0.37, iy, ix, iy, ix, iy + dir * qy * 0.37);
            }
        }
        return s;
    }

    private static void sign(List<Template> signs, SignType t, Shapes shape) {
        sign(signs, t, false, shape);
    }

    private static void sign(List<Template> signs, SignType t, boolean reversed, Shapes shape) {
        signs.add(Template.sign(t, reversed, shape));
    }

    private Templates() {}
}
