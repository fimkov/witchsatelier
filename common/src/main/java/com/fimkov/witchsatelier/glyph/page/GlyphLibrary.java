package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.Templates;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class GlyphLibrary {
    private GlyphLibrary() {}

    /** Signs drawn round the ring; {@code inverted} turns each one to face the middle (a reversed sign). */
    public record Signs(SignType type, int count, double startDeg, double size, boolean inverted) {
        public Signs(SignType type, int count, double startDeg, double size) {
            this(type, count, startDeg, size, false);
        }
    }

    public record Band(Sigil sigil, List<Signs> signs) {}

    public record Lune(Sigil sigil, double angleDeg) {}

    public record Recipe(String name, Sigil sigil, SignType centerSign, double sigilSize, List<Signs> signs, List<Band> bands,
                         boolean framed, List<Lune> lunes) {
        public Recipe(String name, Sigil sigil, double sigilSize, List<Signs> signs) {
            this(name, sigil, null, sigilSize, signs, List.of(), false, List.of());
        }

        public Recipe(String name, Sigil sigil, SignType centerSign, double sigilSize, List<Signs> signs, Band band) {
            this(name, sigil, centerSign, sigilSize, signs, band == null ? List.of() : List.of(band), false, List.of());
        }

        public Recipe framedCentre() {
            return new Recipe(name, sigil, centerSign, sigilSize, signs, bands, true, lunes);
        }

        public Recipe withLunes(Sigil s, double... anglesDeg) {
            List<Lune> all = new ArrayList<>(lunes);
            for (double a : anglesDeg) all.add(new Lune(s, a));
            return new Recipe(name, sigil, centerSign, sigilSize, signs, bands, framed, List.copyOf(all));
        }

        public Recipe withBands(Band... more) {
            return new Recipe(name, sigil, centerSign, sigilSize, signs, List.of(more), framed, lunes);
        }

        public List<Sigil> sides() {
            List<Sigil> out = new ArrayList<>();
            for (Lune l : lunes) out.add(l.sigil());
            return out;
        }
    }

    public static final List<Recipe> ALL = List.of(
            new Recipe("pillar_of_flame", Sigil.FIRE, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28))),
            new Recipe("wind_underfoot", Sigil.WIND, 0.55, List.of(new Signs(SignType.LEVITATION, 4, 45, 0.28))),
            new Recipe("birds_of_light", Sigil.LIGHT, 0.55, List.of(new Signs(SignType.BIRD, 2, 90, 0.3))),
            new Recipe("beacon_of_birds", Sigil.LIGHT, 0.5, List.of(new Signs(SignType.COLUMN, 4, 45, 0.24), new Signs(SignType.BIRD, 2, 0, 0.24))),
            new Recipe("spilling_water", Sigil.WATER, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28))),
            new Recipe("stone_breaker", Sigil.EARTH, 0.55, List.of(new Signs(SignType.CRUSH, 4, 45, 0.28))),
            new Recipe("fire_bolts", Sigil.FIRE, 0.55, List.of(new Signs(SignType.BOLT, 4, 45, 0.28))),
            new Recipe("gathering_wind", Sigil.WIND, 0.55, List.of(new Signs(SignType.PULL, 4, 45, 0.28))),
            new Recipe("rain_of_light", Sigil.LIGHT, 0.55, List.of(new Signs(SignType.RAIN, 4, 45, 0.28))),
            new Recipe("lantern", Sigil.LIGHT, 0.6, List.of()),
            new Recipe("water_jet", Sigil.WATER, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28))),
            new Recipe("windowway", null, SignType.WINDOW, 0.6, List.of(), null),
            new Recipe("waymark_window", null, SignType.WINDOW, 0.5, List.of(new Signs(SignType.EYE, 1, 90, 0.28),
                    new Signs(SignType.BIRD, 1, 210, 0.28), new Signs(SignType.BIRD, 1, 330, 0.28)), null),
            new Recipe("bed_of_sand", Sigil.EARTH, null, 0.55, List.of(new Signs(SignType.CRUSH, 4, 45, 0.28)),
                    new Band(null, List.of(new Signs(SignType.BILLOWING, 4, 0, 0.14)))),
            new Recipe("everburning_pillar", Sigil.FIRE, null, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28)),
                    new Band(null, List.of(new Signs(SignType.REPETITION, 4, 0, 0.14)))),
            new Recipe("tidal_ring", Sigil.WATER, null, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28)),
                    new Band(null, List.of(new Signs(SignType.REPETITION, 4, 0, 0.14)))),
            new Recipe("sentinel_bolts", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.BOLT, 3, 90, 0.26), new Signs(SignType.CROSSHAIR, 1, 270, 0.26)), null),
            new Recipe("crystal_ward", null, SignType.DIAMOND, 0.55, List.of(), null),
            new Recipe("pillar_and_volley", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.COLUMN, 2, 45, 0.26), new Signs(SignType.BOLT, 2, 135, 0.26)), null),
            new Recipe("earthen_wall", Sigil.EARTH, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28))),
            new Recipe("rising_earth", Sigil.EARTH, 0.55, List.of(new Signs(SignType.LEVITATION, 4, 45, 0.28))),
            new Recipe("mire", Sigil.EARTH, 0.55, List.of(new Signs(SignType.PULL, 4, 45, 0.28))),
            new Recipe("quickening_soil", Sigil.EARTH, 0.6, List.of()),
            new Recipe("sunlit_spill", Sigil.LIGHT, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28))),
            new Recipe("fan_of_flame", Sigil.FIRE, 0.55, List.of(new Signs(SignType.DIRECTION, 4, 45, 0.28))),
            new Recipe("lance_of_light", Sigil.LIGHT, null, 0.5, List.of(new Signs(SignType.COLUMN, 3, 90, 0.26), new Signs(SignType.CONVERGENCE, 1, 270, 0.26)), null),
            new Recipe("great_lantern", Sigil.LIGHT, null, 0.6, List.of(), new Band(null, List.of(new Signs(SignType.ENLARGE, 4, 0, 0.14)))),
            new Recipe("night_eye", null, SignType.VISION, 0.55, List.of(), null),
            new Recipe("veil_of_unseeing", null, SignType.VISION, 0.5, List.of(new Signs(SignType.BEND, 4, 45, 0.26)), null),
            new Recipe("seal_of_obliviation", null, SignType.VISION, 0.4, List.of(new Signs(SignType.PULL, 4, 45, 0.26)), null).framedCentre(),
            new Recipe("feather_fall", Sigil.WIND, 0.55, List.of(new Signs(SignType.FLOAT, 4, 45, 0.28))),
            new Recipe("warming_hearth", Sigil.FIRE, 0.55, List.of(new Signs(SignType.RADIAL, 4, 45, 0.28))),
            new Recipe("sylph_step", Sigil.WIND_UNDERFOOT, 0.6, List.of()),
            new Recipe("breath_of_the_deep", Sigil.AERIFORMS, 0.6, List.of()),
            new Recipe("snare_of_flame", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.COLUMN, 3, 90, 0.26), new Signs(SignType.TREAD, 1, 270, 0.26)), null),
            new Recipe("binding_threads", Sigil.LIGHT, null, 0.5, List.of(new Signs(SignType.WEAVE, 4, 45, 0.26)), null),
            new Recipe("puppet_dance", null, SignType.DANCING_PUPPET, 0.6, List.of(), null),
            new Recipe("gathering_breeze", Sigil.WIND, null, 0.5, List.of(new Signs(SignType.COLLECTION, 4, 45, 0.26)), null),
            new Recipe("steam_pillar", Sigil.FIRE, null, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28)),
                    new Band(Sigil.WATER, List.of(new Signs(SignType.COLUMN, 3, 30, 0.14)))),
            new Recipe("floating_drops", Sigil.WIND, 0.38, List.of()).framedCentre().withLunes(Sigil.WATER, 90, 270),
            new Recipe("rainflinger", Sigil.WATER, 0.38, List.of()).framedCentre().withLunes(Sigil.FIRE, 90, 270),
            new Recipe("beast_repellent", Sigil.EARTH, 0.38, List.of()).framedCentre().withLunes(Sigil.LIGHT, 90, 270),
            new Recipe("pyreball", Sigil.FIRE, 0.55, List.of(new Signs(SignType.LEVITATION, 4, 45, 0.28))),
            new Recipe("floatglow_lamp", Sigil.LIGHT, 0.55, List.of(new Signs(SignType.LEVITATION, 4, 45, 0.28))),
            new Recipe("rising_water", Sigil.WATER, 0.55, List.of(new Signs(SignType.LEVITATION, 4, 45, 0.28))),
            new Recipe("water_cage", Sigil.WATER, 0.55, List.of(new Signs(SignType.CRUSH, 4, 45, 0.28))),
            new Recipe("wall_of_wind", Sigil.WIND, null, 0.5, List.of(new Signs(SignType.COLUMN, 2, 90, 0.26), new Signs(SignType.CONVERGENCE, 2, 0, 0.26)), null),
            new Recipe("ring_of_fire", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.24), new Signs(SignType.REGION, 4, 0, 0.24)), null),
            new Recipe("water_horse", Sigil.WATER, null, 0.5, List.of(new Signs(SignType.HORSE, 1, 90, 0.32)), null),
            new Recipe("fire_horse", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.HORSE, 1, 90, 0.32)), null),
            new Recipe("wind_horse", Sigil.WIND, null, 0.5, List.of(new Signs(SignType.HORSE, 1, 90, 0.32)), null),
            new Recipe("earth_horse", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.HORSE, 1, 90, 0.32)), null),
            new Recipe("light_horse", Sigil.LIGHT, null, 0.5, List.of(new Signs(SignType.HORSE, 1, 90, 0.32)), null),
            new Recipe("wall_bend", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.PULL, 2, 0, 0.26), new Signs(SignType.DIRECTION, 1, 270, 0.26)), null),
            new Recipe("water_bolts", Sigil.WATER, 0.55, List.of(new Signs(SignType.BOLT, 4, 45, 0.28))),
            new Recipe("stone_spear", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.BOLT, 3, 90, 0.26), new Signs(SignType.CONVERGENCE, 1, 270, 0.26)), null),
            new Recipe("crystal_needles", Sigil.CRYSTAL, 0.55, List.of(new Signs(SignType.BOLT, 4, 0, 0.28))),
            new Recipe("crystal_shard", Sigil.CRYSTAL, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28))),
            new Recipe("crystal_lance", Sigil.CRYSTAL, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28))),
            new Recipe("flare_shot", Sigil.FIRE, null, 0.5, List.of(new Signs(SignType.BOLT, 3, 90, 0.26), new Signs(SignType.CONVERGENCE, 1, 270, 0.26)), null),
            new Recipe("hurling_gale", Sigil.WIND, null, 0.5, List.of(new Signs(SignType.BOLT, 3, 90, 0.26), new Signs(SignType.CONVERGENCE, 1, 270, 0.26)), null),
            new Recipe("ember_rain", Sigil.FIRE, 0.55, List.of(new Signs(SignType.RAIN, 4, 45, 0.28))),
            new Recipe("stifling_air", Sigil.AERIFORMS, 0.55, List.of(new Signs(SignType.DISPERSION, 4, 45, 0.28))),
            new Recipe("sand_cage", Sigil.EARTH, 0.55, List.of(new Signs(SignType.WEAVE, 4, 45, 0.28))),
            new Recipe("firewall", Sigil.FIRE, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28, true))),
            new Recipe("firestorm", Sigil.FIRE, 0.38, List.of(new Signs(SignType.PULL, 2, 0, 0.24))).framedCentre().withLunes(Sigil.WIND, 90, 270),
            new Recipe("rising_wave", Sigil.WATER, 0.55, List.of(new Signs(SignType.RADIAL, 4, 45, 0.28))),
            new Recipe("water_whip", Sigil.WATER, null, 0.5, List.of(new Signs(SignType.BEND, 2, 0, 0.26), new Signs(SignType.DIRECTION, 1, 270, 0.26)), null),
            new Recipe("whirlpool", Sigil.WATER, 0.55, List.of(new Signs(SignType.PULL, 4, 45, 0.28))),
            new Recipe("rime", Sigil.WATER, 0.38, List.of(new Signs(SignType.DISPERSION, 2, 0, 0.24))).framedCentre().withLunes(Sigil.WIND, 90, 270),
            new Recipe("mud", Sigil.WATER, 0.38, List.of(new Signs(SignType.DISPERSION, 2, 0, 0.24))).framedCentre().withLunes(Sigil.EARTH, 90, 270),
            new Recipe("spike_ring", Sigil.EARTH, 0.55, List.of(new Signs(SignType.RADIAL, 4, 45, 0.28))),
            new Recipe("pitfall", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.CRUSH, 3, 90, 0.26), new Signs(SignType.TREAD, 1, 270, 0.26)), null),
            new Recipe("sandstorm", Sigil.EARTH, 0.38, List.of(new Signs(SignType.DISPERSION, 2, 0, 0.24))).framedCentre().withLunes(Sigil.WIND, 90, 270),
            new Recipe("scorching_gale", Sigil.WIND, 0.38, List.of(new Signs(SignType.DISPERSION, 2, 0, 0.24))).framedCentre().withLunes(Sigil.FIRE, 90, 270),
            new Recipe("molten_ground", Sigil.EARTH, 0.38, List.of(new Signs(SignType.DISPERSION, 2, 0, 0.24))).framedCentre().withLunes(Sigil.FIRE, 90, 270),
            new Recipe("updraft", Sigil.WIND, 0.55, List.of(new Signs(SignType.LEVITATION, 3, 90, 0.28))),
            new Recipe("gale_slash", Sigil.WIND, null, 0.5, List.of(new Signs(SignType.BEND, 2, 0, 0.26), new Signs(SignType.DIRECTION, 1, 270, 0.26)), null),
            new Recipe("stoop", Sigil.WIND_UNDERFOOT, 0.55, List.of(new Signs(SignType.BOLT, 2, 0, 0.28))),
            new Recipe("light_beam", Sigil.LIGHT, 0.55, List.of(new Signs(SignType.COLUMN, 4, 45, 0.28))),
            new Recipe("prism", Sigil.LIGHT, 0.38, List.of(new Signs(SignType.COLUMN, 2, 0, 0.24))).framedCentre().withLunes(Sigil.CRYSTAL, 90, 270),
            // canon: the Billowing Collection at the heart of the Serpent's Bed of Sand, Tetia's own cloud (see CloudBed)
            new Recipe("tetias_cloud", null, SignType.BILLOWING, 0.5, List.of(new Signs(SignType.COLLECTION, 4, 0, 0.28)), null),
            // earthworks (see Mining): the canon Wall Breaker, two Columns at the sides and two Crush signs across them
            new Recipe("wall_breaker", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.COLUMN, 2, 0, 0.26), new Signs(SignType.CRUSH, 2, 90, 0.26)), null),
            new Recipe("breakers_stair", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.CRUSH, 2, 0, 0.26), new Signs(SignType.COLUMN, 1, 90, 0.26),
                    new Signs(SignType.DIRECTION, 1, 270, 0.26)), null),
            new Recipe("vein_unravelling", Sigil.EARTH, null, 0.5, List.of(new Signs(SignType.BEND, 2, 0, 0.26), new Signs(SignType.CRUSH, 2, 90, 0.26)), null),
            new Recipe("shoring_seal", Sigil.EARTH, 0.55, List.of(new Signs(SignType.CONVERGENCE, 4, 45, 0.28))),
            new Recipe("boulder_stretch_rope", Sigil.EARTH, 0.55, List.of(new Signs(SignType.WEAVE, 1, 90, 0.3))),
            // canon: Qifrey's dragon of episode 5; its seal is not shown, this reading of it is the mod's own (see SpellCompiler#callsDragon)
            new Recipe("water_dragon", Sigil.WATER, null, 0.55, List.of(new Signs(SignType.CONVERGENCE, 4, 45, 0.31)),
                    new Band(null, List.of(new Signs(SignType.COLUMN, 1, 55, 0.17), new Signs(SignType.COLUMN, 1, 90, 0.17), new Signs(SignType.COLUMN, 1, 125, 0.17),
                            new Signs(SignType.ENLARGE, 1, 180, 0.17), new Signs(SignType.ENLARGE, 1, 270, 0.17), new Signs(SignType.ENLARGE, 1, 0, 0.17)))));

    /** What loose pages and old grimoires may hold by chance: the Water Dragon is taught by its volume alone. */
    private static final List<Recipe> STRAY = ALL.stream().filter(r -> !r.name().equals("water_dragon")).toList();

    public static final List<Recipe> FORBIDDEN = List.of(
            new Recipe("petrification", Sigil.EARTH, 0.4, List.of(new Signs(SignType.EYE, 4, 0, 0.26)))
                    .framedCentre().withLunes(Sigil.EARTH, 45, 135, 225, 315),
            curse("spike", Sigil.EARTH, null, SignType.BOLT),
            curse("scalewolf_curse", Sigil.EARTH, null, SignType.HORSE),
            curse("creeping_blight", Sigil.FIRE, null, SignType.DISPERSION),
            curse("stolen_breath", Sigil.AERIFORMS, null, SignType.PULL),
            curse("marionette", null, SignType.DANCING_PUPPET, SignType.PULL),
            curse("dread", Sigil.LIGHT, null, SignType.DISPERSION),
            curse("illusory_labyrinth", Sigil.LIGHT, null, SignType.REGION),
            // Repetition is a band sign: the time it turns back runs round the ring
            new Recipe("time_reversal", Sigil.WIND, null, 0.4, List.of(new Signs(SignType.EYE, 2, 0, 0.26)),
                    new Band(null, List.of(new Signs(SignType.REPETITION, 4, 0, 0.14)))).framedCentre(),
            curse("skin_glyph", Sigil.EARTH, null, SignType.WEAVE),
            curse("twin_bottle", Sigil.WATER, null, SignType.COLLECTION),
            curse("brittle_flesh", Sigil.CRYSTAL, null, SignType.CRUSH),
            curse("leech", Sigil.WATER, null, SignType.PULL));

    /** A glyph of the forbidden library: a sealed middle watched by two Eyes, with two signs that name what is done (see SpellCompiler#curseOf). */
    private static Recipe curse(String name, Sigil sigil, SignType centre, SignType what) {
        return new Recipe(name, sigil, centre, 0.4, List.of(new Signs(SignType.EYE, 2, 0, 0.26), new Signs(what, 2, 90, 0.26)), null).framedCentre();
    }

    public static Recipe byName(String name) {
        for (Recipe r : ALL) if (r.name().equals(name)) return r;
        for (Recipe r : FORBIDDEN) if (r.name().equals(name)) return r;
        return null;
    }

    public static ItemStack forbiddenPageItem(RandomSource rnd) {
        Recipe r = FORBIDDEN.get(rnd.nextInt(FORBIDDEN.size()));
        ItemStack page = new ItemStack(ModItems.TORN_PAGE.get());
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(draw(r, rnd, true, InkType.BLOOD)), 0));
        page.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.of(r.name()));
        return page;
    }

    public static final double OUTER_RADIUS = 0.85;

    /**
     * The small seal on the heels of sylph shoes, the one that drives its witch through the air: a ring round the sigil
     * of wind. Not a page of the library; the shoes' drawing screen shows it as a guide on the heels.
     */
    public static final Recipe SYLPH_HEEL = new Recipe("sylph_heel", Sigil.WIND, 0.7, List.of());

    public static double bandRatio(Recipe r) {
        return r.bands().size() > 1 ? 0.68 : 0.6;
    }

    public static Page draw(Recipe recipe, RandomSource rnd, boolean gap, InkType ink) {
        List<PageStroke> out = new ArrayList<>();
        double radius = OUTER_RADIUS;
        double from = gap ? 25 + rnd.nextInt(360) : 0, to = gap ? from + 310 : 360;
        out.add(new PageStroke(ring(radius, from, to, rnd), ink));
        double r = radius;
        for (Band band : recipe.bands()) {
            double inner = r * bandRatio(recipe);
            out.add(new PageStroke(ring(inner, 0, 360, rnd), ink));
            double mid = (r + inner) / 2, width = (r - inner) / (OUTER_RADIUS * 0.4);
            for (Signs s : band.signs()) signs(out, new Signs(s.type(), s.count(), s.startDeg(), s.size() * width, s.inverted()), mid, rnd, ink);
            if (band.sigil() != null) put(out, sigilTemplate(band.sigil()), new Pt(0, mid), 0.2 * width, 0, rnd, ink);
            r = inner;
        }
        core(out, recipe, r, r / radius, rnd, ink);
        return new Page(List.copyOf(out));
    }

    public static final double FRAME = 0.36, LUNE = 0.6, SEAL_RADIUS = 0.22, SEAL_SIGIL = 0.32;

    public record LuneShape(double rho, double sealAt, double sealRadius, double sealSigil, double frame) {}

    public static LuneShape luneShape(Recipe r) {
        int n = r.lunes().size();
        double k = n <= 2 ? 1.1 : n == 3 ? 0.9 : 0.8, seal = k;
        double rho = LUNE * k;
        return new LuneShape(rho, 1 - rho / 2, SEAL_RADIUS * seal, SEAL_SIGIL * seal, Math.min(FRAME, 1 - rho - 0.04));
    }

    private static void core(List<PageStroke> out, Recipe recipe, double radius, double scale, RandomSource rnd, InkType ink) {
        if (recipe.sigil() != null) {
            put(out, sigilTemplate(recipe.sigil()), new Pt(0, 0), recipe.sigilSize() * scale, 0, rnd, ink);
        } else if (recipe.centerSign() != null) {
            put(out, signTemplate(recipe.centerSign()), new Pt(0, 0), recipe.sigilSize() * scale, 0, rnd, ink);
        }
        LuneShape shape = luneShape(recipe);
        if (recipe.framed()) out.add(new PageStroke(circle(new Pt(0, 0), radius * shape.frame(), rnd), ink));
        for (Signs s : recipe.signs()) signs(out, new Signs(s.type(), s.count(), s.startDeg(), s.size() * scale, s.inverted()), radius * 0.62, rnd, ink);
        for (Lune l : recipe.lunes()) {
            double a = Math.toRadians(l.angleDeg());
            Pt dir = new Pt(Math.cos(a), Math.sin(a));
            out.add(new PageStroke(luneArc(radius, a, shape.rho(), rnd), ink));
            Pt seal = dir.scale(radius * shape.sealAt());
            out.add(new PageStroke(circle(seal, radius * shape.sealRadius(), rnd), ink));
            put(out, sigilTemplate(l.sigil()), seal, radius * shape.sealSigil(), 0, rnd, ink);
        }
    }

    public static List<Pt> luneArcPoints(double radius, double angle, double rhoFraction) {
        double rho = radius * rhoFraction;
        double half = Math.acos(rho / (2 * radius));
        List<Pt> pts = new ArrayList<>();
        Pt centre = new Pt(Math.cos(angle) * radius, Math.sin(angle) * radius);
        int n = 24;
        for (int i = 0; i <= n; i++) {
            double t = angle + Math.PI - half + 2 * half * i / n;
            pts.add(centre.plus(new Pt(Math.cos(t) * rho, Math.sin(t) * rho)));
        }
        return pts;
    }

    private static float[] luneArc(double radius, double angle, double rho, RandomSource rnd) {
        List<Pt> pts = luneArcPoints(radius, angle, rho);
        float[] f = new float[pts.size() * 2];
        for (int i = 0; i < pts.size(); i++) {
            f[i * 2] = (float) (pts.get(i).x() + rnd.nextGaussian() * 0.003);
            f[i * 2 + 1] = (float) (pts.get(i).y() + rnd.nextGaussian() * 0.003);
        }
        return f;
    }

    private static float[] circle(Pt at, double radius, RandomSource rnd) {
        int n = Math.max(16, (int) Math.ceil(Math.PI * 2 * radius / 0.02));
        float[] f = new float[(n + 1) * 2];
        double start = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i <= n; i++) {
            double a = start + Math.PI * 2 * i / n;
            f[i * 2] = (float) (at.x() + Math.cos(a) * radius);
            f[i * 2 + 1] = (float) (at.y() + Math.sin(a) * radius);
        }
        return f;
    }

    private static void signs(List<PageStroke> out, Signs s, double at, RandomSource rnd, InkType ink) {
        List<List<Pt>> t = signTemplate(s.type());
        double size = s.size() * canonSize(s.type());
        for (int k = 0; k < s.count(); k++) {
            double pos = Math.toRadians(s.startDeg() + k * 360.0 / s.count());
            put(out, t, new Pt(Math.cos(pos) * at, Math.sin(pos) * at), size, pos - Math.PI / 2 + (s.inverted() ? Math.PI : 0), rnd, ink);
        }
    }

    /**
     * How large each sign is drawn next to the others, from the wiki's sign table (drawn at one scale, so a Column is
     * a small mark and a Vision or a Rain sign fills its place), relative to a middling sign.
     */
    static double canonSize(SignType type) {
        double longest = switch (type) {
            case COLUMN, LEVITATION -> 60;
            case DIRECTION, CONVERGENCE -> 72;
            case COLLECTION -> 80;
            case DISPERSION, FLOAT, DIAMOND -> 92;
            case CRUSH, RADIAL -> 97;
            case EYE -> 100;
            case WINDOW -> 106;
            case PULL, CROSSHAIR, BEND -> 110;
            case REPETITION -> 116;
            case BILLOWING -> 120;
            case BOLT -> 130;
            case WEAVE, ENLARGE -> 136;
            case DANCING_PUPPET -> 140;
            case RAIN, BIRD, VISION -> 145;
            default -> 105;
        };
        // only ever smaller than the recipe asks: the big signs already fill their band
        return Math.max(0.7, Math.min(1.0, longest / 120));
    }

    private static List<List<Pt>> sigilTemplate(Sigil sigil) {
        return Templates.SIGILS.stream().filter(t -> t.sigil() == sigil).findFirst().orElseThrow().strokes();
    }

    private static List<List<Pt>> signTemplate(SignType type) {
        return Templates.SIGNS.stream().filter(x -> x.sign() == type && !x.reversed()).findFirst().orElseThrow().strokes();
    }

    private static float[] ring(double radius, double a0, double a1, RandomSource rnd) {
        int n = (int) Math.ceil(Math.abs(a1 - a0) / 360 * Math.PI * 2 * radius / 0.03);
        float[] f = new float[(n + 1) * 2];
        double wob = rnd.nextDouble() * 6;
        for (int i = 0; i <= n; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / n);
            double r = radius * (1 + 0.01 * Math.sin(a * 5 + wob));
            f[i * 2] = (float) (Math.cos(a) * r);
            f[i * 2 + 1] = (float) (Math.sin(a) * r);
        }
        return f;
    }

    private static void put(List<PageStroke> out, List<List<Pt>> template, Pt at, double size, double rot, RandomSource rnd, InkType ink) {
        for (List<Pt> s : template) {
            float[] f = new float[s.size() * 2];
            for (int i = 0; i < s.size(); i++) {
                Pt p = s.get(i).rotate(rot).scale(size / 2).plus(at);
                f[i * 2] = (float) (p.x() + rnd.nextGaussian() * 0.004);
                f[i * 2 + 1] = (float) (p.y() + rnd.nextGaussian() * 0.004);
            }
            out.add(new PageStroke(f, ink));
        }
    }

    public static Recipe recipeOf(ItemStack book, int page) {
        List<String> names = book.get(ModComponents.GRIMOIRE_ENTRIES.get());
        return names == null || page < 0 || page >= names.size() ? null : byName(names.get(page));
    }

    public static Page fresh(Recipe r) {
        return draw(r, RandomSource.create(r.name().hashCode()), false, InkType.LASTING);
    }

    public static List<List<Pt>> strokesOf(Page page) {
        List<List<Pt>> out = new ArrayList<>();
        for (PageStroke st : page.strokes()) {
            float[] f = st.pts();
            List<Pt> q = new ArrayList<>(f.length / 2);
            for (int i = 0; i + 1 < f.length; i += 2) q.add(new Pt(f[i], f[i + 1]));
            out.add(q);
        }
        return out;
    }

    public static boolean readsAs(Recipe r, GlyphReading g) {
        if (g.ring() == null) return false;
        GlyphReading core = g;
        for (Band band : r.bands()) {
            if (core.core() == null || core.sigil() != band.sigil() || !sameSigns(band.signs(), core)) return false;
            core = core.core();
        }
        if (core.core() != null) return false;
        Map<Sigil, Integer> sides = new EnumMap<>(Sigil.class), read = new EnumMap<>(Sigil.class);
        for (Sigil s : r.sides()) sides.merge(s, 1, Integer::sum);
        for (Sigil s : core.sides()) read.merge(s, 1, Integer::sum);
        return core.sigil() == r.sigil() && core.centerSign() == r.centerSign() && sameSigns(r.signs(), core) && sides.equals(read);
    }

    /**
     * Whether a glyph copied from a guide is close enough to wake an artifact: it reads as the recipe, or it has the
     * recipe's sigil, centre and sides and at most one of four or more signs is lost, misread or stray. The small
     * signs of a guide are easy to smudge when traced, and no other artifact's glyph is that close to this one.
     */
    public static boolean readsNearlyAs(Recipe r, GlyphReading g) {
        if (readsAs(r, g)) return true;
        if (g.ring() == null || g.core() != null || !r.bands().isEmpty()) return false;
        if (g.sigil() != r.sigil() || g.centerSign() != r.centerSign()) return false;
        Map<Sigil, Integer> sides = new EnumMap<>(Sigil.class), read = new EnumMap<>(Sigil.class);
        for (Sigil s : r.sides()) sides.merge(s, 1, Integer::sum);
        for (Sigil s : g.sides()) read.merge(s, 1, Integer::sum);
        if (!sides.equals(read)) return false;
        Map<SignType, Integer> want = new EnumMap<>(SignType.class), got = new EnumMap<>(SignType.class);
        int total = 0;
        for (Signs s : r.signs()) { want.merge(s.type(), s.count(), Integer::sum); total += s.count(); }
        if (total < 4) return false;
        for (var s : g.signs()) got.merge(s.type(), 1, Integer::sum);
        int off = g.unknown(), shortBy = 0;
        for (var e : got.entrySet()) {
            int w = want.getOrDefault(e.getKey(), 0);
            if (e.getValue() > w) {
                if (w > 0) return false;
                off += e.getValue();
            }
        }
        for (var e : want.entrySet()) shortBy += Math.max(0, e.getValue() - got.getOrDefault(e.getKey(), 0));
        return off <= 1 && shortBy <= 1;
    }

    private static boolean sameSigns(List<Signs> want, GlyphReading g) {
        Map<SignType, Integer> a = new EnumMap<>(SignType.class), b = new EnumMap<>(SignType.class);
        for (Signs s : want) a.merge(s.type(), s.count(), Integer::sum);
        for (var s : g.signs()) b.merge(s.type(), 1, Integer::sum);
        return a.equals(b);
    }

    public static boolean refreshPage(ItemStack book) {
        GlyphPages gp = book.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty()) return false;
        int page = gp.current();
        Recipe r = recipeOf(book, page);
        if (r == null) return false;
        var reading = GlyphAnalyzer.analyze(strokesOf(gp.page(page)), PageService.PAGE_INK, gp.page(page).version());
        if (readsAs(r, reading)) return false;
        book.set(ModComponents.GLYPH_PAGES.get(), gp.withPage(page, fresh(r)));
        return true;
    }

    public static final String BASICS = "basics";

    public static final String IMAGINED_RING = "imagined_ring";

    public static ItemStack grimoireBook(RandomSource rnd, int count, String... first) {
        List<Recipe> pool = new ArrayList<>(STRAY);
        List<Page> pages = new ArrayList<>();
        List<String> names = new ArrayList<>();
        pages.add(Page.EMPTY);
        names.add(BASICS);
        pages.add(Page.EMPTY);
        names.add(IMAGINED_RING);
        for (String f : first) {
            Recipe r = byName(f);
            if (r == null || (!pool.remove(r) && !FORBIDDEN.contains(r))) continue;
            pages.add(draw(r, rnd, false, InkType.LASTING));
            names.add(r.name());
        }
        while (pages.size() < Math.min(PageKind.GRIMOIRE.pages, count + 2) && !pool.isEmpty()) {
            Recipe r = pool.remove(rnd.nextInt(pool.size()));
            pages.add(draw(r, rnd, false, InkType.LASTING));
            names.add(r.name());
        }
        ItemStack book = new ItemStack(ModItems.GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), 0));
        book.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.copyOf(names));
        return book;
    }

    public record Volume(String id, List<String> entries) {
        public String titleKey() {
            return "item.witchsatelier.grimoire." + id;
        }
    }

    public static final Volume PRIMER = new Volume("primer", List.of(BASICS, "lantern", "birds_of_light", "pillar_of_flame", "petrification"));

    public static final Volume RING_NOTES = new Volume("imagined_ring", List.of(IMAGINED_RING));

    public static final Volume FORBIDDEN_BOOK = new Volume("forbidden", List.of("forbidden_magic", "the_pact", "blood_ink", "petrification", "brimhats", "knights_moralis", "seal_of_obliviation"));

    /** The other black-bound book: a Brimmed Cap's own notes, the forbidden library past Petrification. Never in a library, only taken from Brimhats. */
    public static final Volume BRIMHAT_NOTEBOOK = new Volume("brimhat_notebook", List.of("brimhat_notebook", "spike", "scalewolf_curse",
            "creeping_blight", "stolen_breath", "marionette", "dread", "illusory_labyrinth", "time_reversal", "skin_glyph", "twin_bottle",
            "brittle_flesh", "leech"));

    public static final List<Volume> VOLUMES = List.of(
            new Volume("flame", List.of("fan_of_flame", "fire_bolts", "warming_hearth", "snare_of_flame", "steam_pillar", "pyreball", "ring_of_fire", "fire_horse")),
            new Volume("waters", List.of("spilling_water", "water_jet", "tidal_ring", "breath_of_the_deep", "rainflinger", "rising_water", "water_cage", "water_horse")),
            new Volume("earth", List.of("stone_breaker", "bed_of_sand", "earthen_wall", "rising_earth", "mire", "quickening_soil", "beast_repellent", "wall_bend", "earth_horse")),
            new Volume("wind", List.of("wind_underfoot", "swift_soles", "gathering_wind", "gathering_breeze", "feather_fall", "sylph_step", "floating_drops", "wall_of_wind", "wind_horse")),
            new Volume("light", List.of("great_lantern", "rain_of_light", "sunlit_spill", "lance_of_light", "beacon_of_birds", "floatglow_lamp", "light_horse")),
            new Volume("rings_within_rings", List.of("everburning_pillar", "sentinel_bolts", "pillar_and_volley", "crystal_ward", "binding_threads", "water_dragon")),
            new Volume("self_defence", List.of("notes_on_self_defence", "water_bolts", "stone_spear", "crystal_needles", "crystal_shard", "crystal_lance", "sunlit_spill", "stone_breaker", "gathering_wind", "wind_underfoot", "flare_shot", "hurling_gale", "ember_rain", "stifling_air", "sand_cage")),
            new Volume("self_defence_ii", List.of("notes_on_reactions", "firewall", "firestorm", "rising_wave", "water_whip", "whirlpool", "rime", "mud",
                    "spike_ring", "pitfall", "sandstorm", "molten_ground", "scorching_gale", "updraft", "gale_slash", "stoop", "light_beam", "prism")),
            new Volume("earthworks", List.of("notes_on_earthworks", "wall_breaker", "breakers_stair", "vein_unravelling", "shoring_seal",
                    "boulder_stretch_rope", "stone_breaker")),
            new Volume("odd_signs", List.of("windowway", "waymark_window", "page_held_up", "night_eye", "veil_of_unseeing", "puppet_dance", "tetias_cloud")));

    /** What is drawn beside an entry: its glyph, the glyph that wakes a contraption, or a sketch. */
    private static Page pageOf(String entry, RandomSource rnd) {
        Recipe r = byName(entry);
        if (r == null) r = com.fimkov.witchsatelier.item.artifact.Awakening.named(entry);
        if (r != null) return draw(r, rnd, false, FORBIDDEN.contains(r) ? InkType.BLOOD : InkType.LASTING);
        Page picture = Illustrations.of(entry, rnd);
        return picture != null ? picture : Page.EMPTY;
    }

    /** Before 2.4.0 a book of more than sixteen entries lost its drawings when a leaf was turned: they are drawn anew. */
    public static void restore(ItemStack book, RandomSource rnd) {
        List<String> names = book.get(ModComponents.GRIMOIRE_ENTRIES.get());
        GlyphPages gp = book.get(ModComponents.GLYPH_PAGES.get());
        if (names == null || gp == null || names.size() <= gp.pages().size() || !gp.pages().stream().allMatch(Page::isEmpty)) return;
        book.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(names.stream().map(e -> pageOf(e, rnd)).toList(), gp.current()));
    }

    public static ItemStack volumeBook(Volume v, RandomSource rnd) {
        List<Page> pages = v.entries().stream().map(e -> pageOf(e, rnd)).toList();
        ItemStack book = new ItemStack(ModItems.GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), 0));
        book.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.copyOf(v.entries()));
        book.set(DataComponents.ITEM_NAME, Component.translatable(v.titleKey()));
        return book;
    }

    public static ItemStack randomVolume(RandomSource rnd) {
        return volumeBook(VOLUMES.get(rnd.nextInt(VOLUMES.size())), rnd);
    }

    public static final List<String> CONTRAPTIONS = List.of("contraptions", "pen_bench", "tailor_table", "drawing_tools", "washing_barrel", "snugstone", "vapor_bubble", "light_tracer_bangle",
            "guidance_orb", "raincleaver", "glyph_arrow", "mirror_mantle", "arcane_lens", "void_basin", "glowstone_path", "tent_staff", "capture_pennant", "linked_glyphs", "kalhn", "forbidden_magic");

    public static ItemStack contraptionsBook() {
        RandomSource rnd = RandomSource.create(9);
        List<Page> pages = CONTRAPTIONS.stream().map(e -> pageOf(e, rnd)).toList();
        ItemStack book = new ItemStack(ModItems.GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), 0));
        book.set(ModComponents.GRIMOIRE_ENTRIES.get(), CONTRAPTIONS);
        book.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.witchsatelier.book_of_contraptions").withStyle(ChatFormatting.ITALIC));
        return book;
    }

    public static ItemStack preparedPageItem(RandomSource rnd) {
        Recipe r = STRAY.get(rnd.nextInt(STRAY.size()));
        ItemStack page = new ItemStack(ModItems.TORN_PAGE.get());
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(draw(r, rnd, true, InkType.CONJURING)), 0));
        page.set(ModComponents.GRIMOIRE_ENTRIES.get(), List.of(r.name()));
        return page;
    }

    public static GlyphPages grimoire(RandomSource rnd, int count) {
        List<Recipe> pool = new ArrayList<>(STRAY);
        List<Page> pages = new ArrayList<>();
        for (int i = 0; i < PageKind.GRIMOIRE.pages; i++) {
            if (i < count && !pool.isEmpty()) pages.add(draw(pool.remove(rnd.nextInt(pool.size())), rnd, false, InkType.LASTING));
            else pages.add(Page.EMPTY);
        }
        return new GlyphPages(List.copyOf(pages), 0);
    }

    public static GlyphPages preparedPage(RandomSource rnd) {
        return new GlyphPages(List.of(draw(STRAY.get(rnd.nextInt(STRAY.size())), rnd, true, InkType.CONJURING)), 0);
    }
}
