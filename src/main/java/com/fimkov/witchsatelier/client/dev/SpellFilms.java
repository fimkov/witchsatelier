package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.Starfall;
import com.fimkov.witchsatelier.compat.SableFilm;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.entity.GlyphArrow;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

final class SpellFilms {
    private SpellFilms() {}

    private static final BlockPos B = VisualCheck.BASE;

    private static final Vec3 EYE = new Vec3(0.5, 224.8, 7.0);
    private static final int CLOSE_AT = 30, LENGTH = 200;

    record Glyph(SurfacePlane plane, List<double[]> open, List<double[]> closer) {}

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        List<GlyphLibrary.Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        for (GlyphLibrary.Recipe r : all) {
            if (r.name().equals("windowway")) continue;
            out.add(recipeFilm(r));
        }
        out.add(windowwayFilm());
        // beams seen up close, from beside the glyph looking up along them
        for (String name : List.of("pillar_of_flame", "light_beam", "crystal_lance")) {
            GlyphLibrary.Recipe r = GlyphLibrary.byName(name);
            if (r == null) continue;
            VisualCheck.Shot f = recipeFilm(r);
            BiConsumer<ServerLevel, Integer> during = f.during();
            // stopped part way, so the film shows the beam leaving as well as coming
            out.add(new VisualCheck.Shot("film_close_" + name, f.delay(), f.setup(), new Vec3(0.5, 222.8, 6.5), 180, -22, false, f.film(),
                    (l, t) -> {
                        if (during != null) during.accept(l, t);
                        if (t == 150) for (var spell : GlyphService.activeSpells(l)) GlyphService.stop(l, spell);
                    }));
        }
        // the stones lit under the feet of whoever a Floatglow Lamp drifts after, looked at from just beside the glyph
        GlyphLibrary.Recipe fg = GlyphLibrary.byName("floatglow_lamp");
        if (fg != null) {
            VisualCheck.Shot f = recipeFilm(fg);
            out.add(new VisualCheck.Shot("film_floatglow_feet", f.delay(), f.setup(), new Vec3(0.5, 223.62, 3.2), 180, 58, false, f.film(), f.during()));
        }
        if (ModList.get().isLoaded("sable")) {
            out.add(shipFilm());
            out.add(flyingShipFilm());
            out.add(lampShipFilm());
            out.add(deckGlowFilm());
            for (String glyph : new String[]{"ship", "floatglow_lamp", "beast_repellent", "wind_underfoot"}) out.add(flightProbe(glyph));
        }
        out.add(flightProbe("none"));
        for (InkType ink : new InkType[]{InkType.CONJURING, InkType.INVISIBLE}) {
            out.add(repellent(ink));
        }
        out.add(hiddenLamps("lamps_conjuring", InkType.CONJURING, false));
        out.add(hiddenLamps("lamps_invisible", InkType.INVISIBLE, false));
        out.add(hiddenLamps("lamps_invisible_pen", InkType.INVISIBLE, true));
        out.add(voidBasinFilm());
        out.add(bootsFilm());
        for (int look = 0; look < 4; look++) out.add(soleSealsFilm(look));
        out.add(integrationFilm());
        out.add(chainFilm());
        out.add(arrowFilm());
        out.add(mixedFilm());
        out.add(wearFilm());
        out.add(sketchFilm("empty_ring", 1.4, g -> g, LENGTH, false));
        out.add(passageStarsFilm());
        out.add(guidanceOrbFilm());
        out.add(knightsFilm());
        out.add(riteBaseFilm());
        out.add(riteSideFilm());

        VisualCheck.Shot apple = sketchFilm("apple", 1.5, g -> g.sigil(Sigil.APPLE, 1.0), 500, false);
        out.add(new VisualCheck.Shot(apple.name(), apple.delay(), apple.setup(), new Vec3(0.5, 224.6, 3.4), 180, 52, false, apple.film(), apple.during()));
        return out;
    }

    /**
     * The Drawn (storybook) effect style: takeoff out of a fall, a lift-off from the ground, fast flight with a turn
     * and a landing, fire bolts striking a ceiling, a water jet, a wall of wind and glyphs closing ({@code wha_*}), and a crowded scene timed with and without the
     * drawings ({@code wha_stress}, {@code wha_stress_off}).
     */
    static List<VisualCheck.Shot> styleShots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        List<GlyphLibrary.Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        boolean drawn = true;
        out.add(styled(takeoffFilm(), "wha_takeoff", drawn));
        out.add(styled(takeoffFilm(true), "wha_takeoff_low", drawn));
        out.add(styled(liftFilm(), "wha_liftoff", drawn));
        out.add(styled(flightFilm(), "wha_flight", drawn));
        out.add(styled(flightFilm(true), "wha_wake_night", drawn));
        out.add(styled(flightFilm(false), "wha_wake_day", drawn));
        out.add(styled(flightFilm(false, true), "wha_push_up", drawn));
        out.add(styled(brakeFilm(false), "wha_flight_brake", drawn));
        out.add(styled(brakeFilm(true), "wha_flight_charges_hud", drawn));
        for (String name : List.of("fire_bolts", "water_jet", "wall_of_wind", "lantern", "pillar_of_flame", "spilling_water")) {
            var r = all.stream().filter(x -> x.name().equals(name)).findFirst().orElse(null);
            if (r == null) continue;
            VisualCheck.Shot f = name.equals("fire_bolts") ? ceilingFilm(r) : recipeFilm(r);
            out.add(styled(f, "wha_" + name, drawn));
        }
        out.add(styled(stressFilm(true), "wha_stress", drawn));
        out.add(styled(stressFilm(false), "wha_stress_off", drawn));
        return out;
    }

    private static VisualCheck.Shot styled(VisualCheck.Shot s, String name, boolean style) {
        Consumer<ServerLevel> setup = l -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                com.fimkov.witchsatelier.client.fx.DrawnFx.devPlain = !style;
            });
            s.setup().accept(l);
        };
        return new VisualCheck.Shot(name, s.delay(), setup, s.eye(), s.yaw(), s.pitch(), s.firstPerson(), s.film(), s.during());
    }

    /** Fire bolts from a glyph on a west wall across to an east wall, filmed from the side: the flight and the landings. */
    private static VisualCheck.Shot ceilingFilm(GlyphLibrary.Recipe r) {
        Glyph[] glyph = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 2; z++) {
                l.setBlock(B.offset(-5, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                l.setBlock(B.offset(5, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
            BlockPos at = B.offset(-5, 3, 0);
            SurfacePlane plane = SurfacePlane.of(at, Direction.EAST);
            glyph[0] = page(r, plane, plane.toUV(Vec3.atCenterOf(at).add(0.5, 0, 0)), 1.4, new Vec3(0, 1, 0));
            GlyphService.inscribe(l, glyph[0].plane(), glyph[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, glyph[0].plane(), glyph[0].closer(), null);
        };
        return new VisualCheck.Shot("film_" + r.name(), 10, setup, new Vec3(0.5, 223.6, 7.5), 180, 8, false, 150, during);
    }

    /** Standing on the platform, then lifting off on the shoes with jump held. */
    private static VisualCheck.Shot liftFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            var p = VisualCheck.player(l.getServer());
            if (p != null) flightShoes(p);
        };
        int joinAt = 14, jumpAt = 30;
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            if (t == 4) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(0.5, B.getY() + 1, 0.5);
            }
            if (t == joinAt) PageService.handleBootsJoin(p);
            mc.execute(() -> {
                if (mc.player == null) return;
                mc.player.setXRot(18);
                mc.player.xRotO = 18;
                mc.options.keyJump.setDown(t >= jumpAt && t < jumpAt + 14);
            });
        };
        return new VisualCheck.Shot("film_liftoff", 10, setup, new Vec3(0.5, 222.6, 6.5), 180, 18, false, 90, during);
    }

    private static final java.util.Random STRESS = new java.util.Random(7);

    /**
     * A crowded scene for timing: every tick two glyph rings, three gusts, four flames, three wind curves, two water
     * spirals, four sparkles and two bursts round the platform ({@code on}), or nothing but the platform; the frame
     * times and the strokes' own drawing time go to the log.
     */
    private static VisualCheck.Shot stressFilm(boolean on) {
        Consumer<ServerLevel> setup = l -> stage(l, false);
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) mc.execute(() -> stressStart(on ? "wha_stress" : "wha_stress_off"));
            if (!on || t < 4) return;
            mc.execute(() -> {
                for (int i = 0; i < 20; i++) {
                    var look = switch (i) {
                        case 0, 1 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.RING_TRACE;
                        case 2, 3, 4 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.AIR_BURST;
                        case 5, 6, 7, 8 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.FLAME;
                        case 9, 10, 11 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.SICKLE;
                        case 12, 13 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.SPIRAL;
                        case 14, 15, 16, 17 -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.STAR;
                        default -> com.fimkov.witchsatelier.client.fx.StrokeParticle.Look.BURST;
                    };
                    double x = B.getX() + 0.5 + (STRESS.nextDouble() - 0.5) * 16, z = B.getZ() + 0.5 - STRESS.nextDouble() * 12;
                    double y = B.getY() + 1.1 + STRESS.nextDouble() * 2;
                    boolean ring = i < 2;
                    com.fimkov.witchsatelier.client.fx.DrawnFx.spawn(look, x, ring ? B.getY() + 1.02 : y, z, 0, ring ? 2 : 0.3, 0,
                            ring ? 0xFFFFB347 : -1, 1.2f);
                }
            });
        };
        return new VisualCheck.Shot(on ? "film_stress" : "film_stress_off", 10, setup, new Vec3(0.5, 223.5, 8.5), 180, 20, false, 200, during);
    }

    private static String stressName;
    private static int stressFrames;
    private static long stressNs, stressMax, strokeNs;

    private static void stressStart(String name) {
        stressName = name;
        stressFrames = 0;
        stressNs = 0;
        stressMax = 0;
        strokeNs = 0;
        com.fimkov.witchsatelier.client.fx.StrokeParticle.profileNs = 0;
        com.fimkov.witchsatelier.client.fx.StrokeParticle.profile = true;
    }

    /** Each drawn frame of a stress film (after the scene fills, from its 60th tick): the frame time; at its end, the log line. */
    static void stressFrame(String shot, int filmTick, int length, long dt) {
        if (stressName == null || !shot.equals(stressName)) return;
        if (filmTick < 60) {
            com.fimkov.witchsatelier.client.fx.StrokeParticle.profileNs = 0;
            return;
        }
        stressFrames++;
        stressNs += dt;
        stressMax = Math.max(stressMax, dt);
        if (filmTick >= length - 2) {
            Minecraft mc = Minecraft.getInstance();
            long strokes = com.fimkov.witchsatelier.client.fx.StrokeParticle.profileNs;
            WitchsAtelier.LOGGER.info("[visualcheck] {}: {} frames, mean {} ms, worst {} ms, stroke drawing {} ms a frame, particles {}",
                    stressName, stressFrames, String.format(java.util.Locale.ROOT, "%.2f", stressNs / 1e6 / Math.max(1, stressFrames)),
                    String.format(java.util.Locale.ROOT, "%.2f", stressMax / 1e6),
                    String.format(java.util.Locale.ROOT, "%.3f", strokes / 1e6 / Math.max(1, stressFrames)), mc.particleEngine.countParticles());
            com.fimkov.witchsatelier.client.fx.StrokeParticle.profile = false;
            stressName = null;
        }
    }

    /** Falling, then the shoes take hold mid-fall (jump held): the takeoff curve and gust. */
    private static VisualCheck.Shot takeoffFilm() {
        return takeoffFilm(false);
    }

    /** {@code low}: a long fall caught just over the floor, for the gust's lines meeting the ground. */
    private static VisualCheck.Shot takeoffFilm(boolean low) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            var p = VisualCheck.player(l.getServer());
            if (p != null) flightShoes(p);
        };
        int fallAt = 16, joinAt = low ? 37 : 30;
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            if (t == fallAt) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
            if (t == joinAt) {
                WitchsAtelier.LOGGER.info("[visualcheck] takeoff: shoes take hold at y {} falling {}", p.getY(), p.getDeltaMovement().y);
                PageService.handleBootsJoin(p);
            }
            mc.execute(() -> {
                if (mc.player == null) return;
                float pitch = low ? 30 : 12;
                mc.player.setXRot(pitch);
                mc.player.xRotO = pitch;
                mc.options.keyJump.setDown(t >= joinAt && t < joinAt + 36);
                if (t >= 150) mc.options.keyJump.setDown(false);
            });
            if (t > joinAt && t < joinAt + 24 && t % 2 == 0)
                WitchsAtelier.LOGGER.info("[visualcheck] takeoff t+{}: y {}", t - joinAt, String.format(java.util.Locale.ROOT, "%.2f", p.getY()));
        };
        return new VisualCheck.Shot(low ? "film_takeoff_low" : "film_takeoff", 10, setup,
                new Vec3(0.5, low ? 244.6 : 240.5, 6.5), 180, low ? 30 : 12, false, 150, during);
    }

    /** Leather shoes with both seals neatly drawn on the soles: the flight seal under the forefoot, the drive on the heels. */
    static void flightShoes(net.minecraft.server.level.ServerPlayer p) {
        var boots = new ItemStack(Items.LEATHER_BOOTS);
        List<GlyphPages.PageStroke> halves = new ArrayList<>();
        for (float[] part : com.fimkov.witchsatelier.gametest.SoleSketches.twoSeals(true, true))
            halves.add(new GlyphPages.PageStroke(part, InkType.CONJURING));
        boots.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1)
                .withPage(0, new GlyphPages.Page(List.copyOf(halves))));
        p.setItemSlot(EquipmentSlot.FEET, boots);
    }

    /**
     * Fast flight on enchanted shoes: soaring from a hover, straight ahead, a sharp turn, then sinking fast onto the
     * platform (a hard landing): the speed lines, the turn burst and the landing burst.
     */
    private static VisualCheck.Shot flightFilm() {
        return flightFilm(false);
    }

    private static VisualCheck.Shot flightFilm(boolean night) {
        return flightFilm(night, false);
    }

    /** {@code up}: she looks steeply up as she pushes off at t30, for the push straight up. */
    private static VisualCheck.Shot flightFilm(boolean night, boolean up) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, night);
            var p = VisualCheck.player(l.getServer());
            if (p != null) flightShoes(p);
        };
        int joinAt = 12, turnAt = 40, sinkAt = 54;
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            if (t == joinAt - 2) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
            if (t == joinAt) PageService.handleBootsJoin(p);
            mc.execute(() -> {
                if (mc.player == null) return;
                float yaw = t < turnAt ? 180 : t < turnAt + 3 ? 180 + (t - turnAt + 1) * 30 : 270;
                mc.player.setYRot(yaw);
                mc.player.yRotO = yaw;
                float pitch = up && t >= 27 && t < 50 ? -38 : 5;
                mc.player.setXRot(pitch);
                mc.player.xRotO = pitch;
                mc.options.keyUp.setDown(t > joinAt && t < sinkAt + 12);
                mc.options.keyShift.setDown(t >= sinkAt && t < sinkAt + 12);
                mc.options.keyJump.setDown(t >= 26 && t < 36);
                mc.options.keySprint.setDown(t == 30 || t == 31 || t == 50 || t == 51);
            });
            if (t > joinAt && t < 90)
                WitchsAtelier.LOGGER.info("[visualcheck] flight t{}: y {} vy {} speed {}", t,
                        String.format(java.util.Locale.ROOT, "%.2f", p.getY()),
                        String.format(java.util.Locale.ROOT, "%.3f", mc.player == null ? 0 : mc.player.getDeltaMovement().y),
                        String.format(java.util.Locale.ROOT, "%.2f", mc.player == null ? 0 : mc.player.getDeltaMovement().horizontalDistance()));
        };
        return new VisualCheck.Shot("film_flight", 10, setup, new Vec3(0.5, 224.5, 12.5), 180, 15, false, 110, during);
    }

    /**
     * Push, coast and a hard stop, seen from the side by a still camera: the lean into a fast push, the coast easing
     * off, then back held against the way she goes: the brake's puff, thrown back heels first, swung upright again.
     */
    /** {@code hud}: in her own eyes with the HUD on, for the push charges under the crosshair. */
    private static VisualCheck.Shot brakeFilm(boolean hud) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            var p = VisualCheck.player(l.getServer());
            if (p != null) flightShoes(p);
        };
        int joinAt = 12;
        net.minecraft.world.entity.decoration.ArmorStand[] cam = new net.minecraft.world.entity.decoration.ArmorStand[1];
        // counted from when her client sees her soaring, which lands a few ticks late or early from run to run
        int[] from = {-1};
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == joinAt - 2) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
            if (t == joinAt) PageService.handleBootsJoin(p);
            mc.execute(() -> {
                if (mc.player == null || mc.level == null) return;
                if (t == 1 && !hud) {
                    // a still camera off to the side, looking across her path
                    var c = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, B.getX() + 14.5, 222.0, B.getZ() - 6.5);
                    c.moveTo(B.getX() + 8, 222.4, 14.5, 90, 4);
                    c.setOldPosAndRot();
                    c.yHeadRot = 90; c.yHeadRotO = 90;
                    c.setInvisible(true);
                    cam[0] = c;
                    mc.setCameraEntity(c);
                }
                if (cam[0] != null) {
                    // the camera runs alongside her, a little behind her pace, so the floor slides past
                    var c = cam[0];
                    double z = c.getZ() + (mc.player.getZ() + (mc.player.getZ() - mc.player.zo) * 2.5 - c.getZ()) * 0.5;
                    c.setOldPosAndRot();
                    c.setPos(mc.player.getX() + 8.5, c.getY() + (mc.player.getY() - 1.6 - c.getY()) * 0.3, z);
                    if (t == 2) mc.options.fov().set(50);
                    if (t == 212) mc.options.fov().set(70);
                }
                mc.player.setYRot(180);
                mc.player.yRotO = 180;
                mc.player.setXRot(4);
                mc.player.xRotO = 4;
                if (from[0] < 0 && com.fimkov.witchsatelier.client.fx.SpellFxClient.soaring(mc.player)) from[0] = t;
                int k = from[0] < 0 ? -1 : t - from[0];
                // one push, a coast, then three struck fast for a rush, a coast, and a hard brake
                mc.options.keyUp.setDown(k >= 0 && k < 150);
                // up well clear of the hills round the stage first
                mc.options.keyJump.setDown(k >= 0 && k < 34);
                mc.options.keyDown.setDown(k >= 150 && k < 166);
                mc.options.keySprint.setDown(k == 36 || k == 37 || k == 92 || k == 93 || k == 97 || k == 98 || k == 102 || k == 103);
                if (t == 213) mc.setCameraEntity(mc.player);
            });
            if (t > joinAt && t < 212)
                WitchsAtelier.LOGGER.info("[visualcheck] brake t{}: z {} speed {} {}", t,
                        String.format(java.util.Locale.ROOT, "%.2f", p.getZ()),
                        String.format(java.util.Locale.ROOT, "%.2f", mc.player == null ? 0 : mc.player.getDeltaMovement().horizontalDistance()),
                        (mc.player == null ? "-" : com.fimkov.witchsatelier.client.FlightTilt.debug(mc.player))
                                + String.format(java.util.Locale.ROOT, " charges %.2f rush %s", com.fimkov.witchsatelier.client.SoaringClient.charges(), com.fimkov.witchsatelier.client.SoaringClient.rushing()));
        };
        return new VisualCheck.Shot(hud ? "film_flight_charges_hud" : "film_flight_brake", 10, setup, new Vec3(0.5, 224.5, 14.5), 180, 4, hud, 215, during);
    }

    private static VisualCheck.Shot recipeFilm(GlyphLibrary.Recipe r) {
        String name = r.name();
        boolean wall = name.equals("stone_breaker");
        boolean night = r.sigil() == Sigil.LIGHT || name.equals("night_eye") || name.equals("petrification");
        double radius = r.bands().isEmpty() && r.lunes().isEmpty() ? 1.6 : r.bands().size() > 1 ? 2.8 : 2.3;
        Glyph[] glyph = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, night);
            if (wall) {
                wall(l);
                BlockPos at = B.offset(0, 3, -2);
                SurfacePlane plane = SurfacePlane.of(at, Direction.SOUTH);
                glyph[0] = page(r, plane, plane.toUV(Vec3.atCenterOf(at).add(0, 0, 0.5)), 1.4, new Vec3(0, 1, 0));
            } else {
                SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
                glyph[0] = page(r, floor, floor.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), radius, new Vec3(0, 0, -1));
                props(l, name);
                pigs(l, radius);
            }
            GlyphService.inscribe(l, glyph[0].plane(), glyph[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, glyph[0].plane(), glyph[0].closer(), null);
            if (t == CLOSE_AT + 40) report(l, name);
            if (t == CLOSE_AT + 40 && GlyphService.activeSpells(l).isEmpty()) {
                Pt mid = glyph[0].plane().toUV(Vec3.atCenterOf(B).add(0, 0.5, 0));
                var near = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(l).near(glyph[0].plane(), mid.x(), mid.y(), 2);
                WitchsAtelier.LOGGER.info("[visualcheck] film {} reads as: {}", name, near.isEmpty() ? "no ink"
                        : GlyphService.describeAround(l, glyph[0].plane(), near.get(0).id()) + " states " + near.stream().map(s -> s.state().name()).distinct().toList());
            }
            events(l, name, t);
        };
        if (name.equals("night_eye")) {
            return new VisualCheck.Shot("film_" + name, 10, setup, new Vec3(0.5, 222.62, 2.6), 0, 6, false, LENGTH, during);
        }
        if (name.equals("ring_of_fire"))
            return new VisualCheck.Shot("film_" + name, 10, setup, new Vec3(0.5, 227.2, 5.0), 180, 50, false, 260, during);
        if (name.equals("petrification"))

            return new VisualCheck.Shot("film_" + name, 10, setup, new Vec3(0.5, 227.0, 12.5), 180, 22, false, 400, during);
        return film(name, setup, during, LENGTH);
    }

    private static net.minecraft.server.level.ServerPlayer filmer(ServerLevel l) {
        return l.players().isEmpty() ? null : l.players().get(0);
    }

    private static VisualCheck.Shot passageStarsFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            l.setWeatherParameters(12000, 0, false, false);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == 10) com.fimkov.witchsatelier.world.PassageStars.beginNow(l);
        };
        return new VisualCheck.Shot("film_passage_stars", 10, setup, new Vec3(0.5, 222.62, 4.5), 180, -60, false, 400, during);
    }

    /**
     * Knights Moralis come for the filming player (in the skin of {@code -Pskin}): they fight with spells only, bind
     * them, and take them alive; the rite is seen through the player's eyes, then from behind as the knights leave.
     * Over the shoulder while they fight, first person from the rite, over the shoulder again once the picture is back.
     */
    private static final net.minecraft.resources.ResourceLocation FILM_IRON =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("witchsatelier", "film_iron");

    private static VisualCheck.Shot knightsFilm() {
        Vec3 stand = new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 3.5);
        long[] taken = {-1};
        java.util.List<com.fimkov.witchsatelier.entity.KnightMoralisEntity> knights = new java.util.ArrayList<>();
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            knights.clear();
            taken[0] = -1;
            // the test world keeps the last run's end: should she have died then, she comes back first
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player != null && mc.player.isDeadOrDying()) {
                    mc.player.respawn();
                    mc.setScreen(null);
                }
            });
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = filmer(l);
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(l, stand.x, stand.y, stand.z, 180, 5);
                p.setHealth(p.getMaxHealth());
                p.getFoodData().setFoodLevel(20);
                p.removeAllEffects();
                // iron's worth of armour without the armour pieces, so the fight lasts and her own skin shows; her
                // feet stay put, so no gust throws her off the platform
                var armor = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
                var steady = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                if (armor != null && !armor.hasModifier(FILM_IRON)) armor.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        FILM_IRON, 15, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                if (steady != null && !steady.hasModifier(FILM_IRON)) steady.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        FILM_IRON, 1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
                com.fimkov.witchsatelier.entity.Taboo.add(p, 70);
                p.getPersistentData().putLong(com.fimkov.witchsatelier.entity.Taboo.HUNT, 4242);
                mc.execute(() -> {
                    FilmSkin.apply(mc);
                    mc.options.hideGui = true;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                });
            }
            if (t == 20) {
                for (int k = 0; k < 3; k++) {
                    double a = Math.PI + (k - 1) * 0.55;
                    Vec3 at = stand.add(Math.sin(a) * 8, 0, Math.cos(a) * 8);
                    var kn = com.fimkov.witchsatelier.registry.ModEntities.KNIGHT_MORALIS.get().spawn(l, BlockPos.containing(at), MobSpawnType.EVENT);
                    if (kn == null) continue;
                    kn.hunt(p, 4242);
                    kn.fitTo(Math.min(1, com.fimkov.witchsatelier.entity.KnightMoralisEntity.gearScore(p) + 0.1));
                    com.fimkov.witchsatelier.entity.KnightMoralisEntity.arrive(l, kn.position());
                    knights.add(kn);
                }
            }
            if (t > 1 && taken[0] < 0 && p.isAlive()) {
                // the witch stands her ground, facing the knights' middle
                Vec3 mid = Vec3.ZERO;
                int n = 0;
                for (var kn : knights) if (kn.isAlive()) { mid = mid.add(kn.position()); n++; }
                if (n > 0) {
                    mid = mid.scale(1.0 / n);
                    float yaw = (float) Math.toDegrees(Math.atan2(-(mid.x - p.getX()), mid.z - p.getZ()));
                    float pitch = 8;
                    p.setYRot(yaw);
                    p.setYHeadRot(yaw);
                    mc.execute(() -> { if (mc.player != null) { mc.player.setYRot(yaw); mc.player.setXRot(pitch); mc.player.setYHeadRot(yaw); } });
                }
            }
            // never off the platform: a push that carries her too far puts her back where she stood
            if (t > 1 && t < 880 && (p.getY() < stand.y - 0.6 || Math.hypot(p.getX() - stand.x, p.getZ() - stand.z) > 3.5)) {
                p.teleportTo(l, stand.x, stand.y, stand.z, p.getYRot(), p.getXRot());
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0;
            }
            // taken: the hunt is over (the rite clears it); seen from her own eyes, facing the knight that took her
            if (t > 20 && taken[0] < 0 && com.fimkov.witchsatelier.entity.Taboo.huntOf(p) == 0) {
                taken[0] = t;
                com.fimkov.witchsatelier.entity.KnightMoralisEntity near = null;
                for (var kn : knights) if (kn.isAlive() && (near == null || kn.distanceTo(p) < near.distanceTo(p))) near = kn;
                Vec3 face = near == null ? p.getEyePosition().add(0, 0, -1) : near.getEyePosition();
                Vec3 to = face.subtract(p.getEyePosition());
                float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
                float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)));
                mc.execute(() -> {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    if (mc.player != null) { mc.player.setYRot(yaw); mc.player.setXRot(pitch); mc.player.setYHeadRot(yaw); }
                });
            }
            if (taken[0] > 0 && t == taken[0] + 110) mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            // should the knights not have taken her by now, they bind her once more so the film reaches the rite
            if (taken[0] < 0 && t == 520) {
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 200, 4));
                p.setHealth(Math.min(p.getHealth(), p.getMaxHealth() * 0.4f));
            }
            if (t == 899) {
                mc.execute(() -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                var armor = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
                var steady = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                if (armor != null) armor.removeModifier(FILM_IRON);
                if (steady != null) steady.removeModifier(FILM_IRON);
            }
        };
        return new VisualCheck.Shot("film_knights_fimkov", 10, setup, stand.add(0, 1.62, 0), 180, 5, false, 900, during);
    }

    /**
     * Stills for the rite cutscene mock: the witch (in the film skin) from behind her shoulder, a knight before her
     * that raises its palm quire at tick 40; from tick 80 the camera looks down from higher.
     */
    private static VisualCheck.Shot riteBaseFilm() {
        Vec3 stand = new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 3.5);
        int[] id = {-1};
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player != null && mc.player.isDeadOrDying()) {
                    mc.player.respawn();
                    mc.setScreen(null);
                }
            });
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = filmer(l);
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.setItemSlot(EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
                p.teleportTo(l, stand.x, stand.y, stand.z, 180, 0);
                p.removeAllEffects();
                var k = stillKnight(l, stand.add(-1.0, 0, -1.3), stand.add(0, 0, 0));
                id[0] = k.getId();
                mc.execute(() -> {
                    FilmSkin.apply(mc);
                    mc.options.hideGui = true;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.options.fov().set(40);
                });
            }
            if (t >= 40 && t % 8 == 0 && id[0] >= 0 && l.getEntity(id[0]) != null)
                l.broadcastEntityEvent(l.getEntity(id[0]), com.fimkov.witchsatelier.entity.KnightMoralisEntity.CAST_EVENT);
            float pitch = t >= 80 ? 24 : 8;
            float yaw = 160;
            p.teleportTo(l, stand.x, stand.y, stand.z, yaw, pitch);
            mc.execute(() -> {
                if (mc.player == null) return;
                mc.player.setYRot(yaw); mc.player.yRotO = yaw; mc.player.setXRot(pitch); mc.player.xRotO = pitch;
                mc.player.setYHeadRot(yaw); mc.player.yBodyRot = yaw;
                if (t == 119) mc.options.fov().set(70);
            });
        };
        return new VisualCheck.Shot("film_rite_base", 10, setup, stand.add(0, 1.62, 0), 180, 4, false, 120, during);
    }

    /**
     * The rite of forgetting as the taken witch sees it, shot frame by frame: she stands on the platform with the knight
     * of the rite before her; the server takes her into the rite ({@link com.fimkov.witchsatelier.entity.RiteSession}),
     * the scene plays as her cutscene (the pennant knights are the scene's stand-ins), her sight goes out like an old
     * television's and comes back with the knights gone. The scene and the server's rite both run by the film's clock.
     */
    private static VisualCheck.Shot riteSideFilm() {
        Vec3 stand = new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 3.5);
        boolean[] begun = {false};
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            begun[0] = false;
            var p = filmer(l);
            if (p != null) {
                p.removeAllEffects();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
                p.teleportTo(l, stand.x, stand.y, stand.z, 180, 0);
            }
            // a knight with its wits about it, so that it goes when the rite is done
            stillKnight(l, stand.add(0, 0, -2.6), stand).setNoAi(false);
            com.fimkov.witchsatelier.client.fx.RiteScene.filmClock = FilmRecorder::clock;
            com.fimkov.witchsatelier.entity.RiteSession.filmTicks = () -> com.fimkov.witchsatelier.client.fx.RiteScene.running()
                    || com.fimkov.witchsatelier.client.fx.TvOff.active()
                    ? (int) (com.fimkov.witchsatelier.client.fx.RiteScene.clock() * 20) : 0;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player != null && mc.player.isDeadOrDying()) {
                    mc.player.respawn();
                    mc.setScreen(null);
                }
                FilmSkin.apply(mc);
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                float total = com.fimkov.witchsatelier.client.fx.RiteScene.ERASE + com.fimkov.witchsatelier.client.fx.TvOff.OFF
                        + com.fimkov.witchsatelier.client.fx.TvOff.DARK + com.fimkov.witchsatelier.client.fx.TvOff.BACK + 0.3f;
                FilmRecorder.fixedFrames = (int) (total * FilmRecorder.FPS);
            });
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = filmer(l);
            if (p == null || begun[0]) return;
            begun[0] = true;
            var knight = l.getEntitiesOfClass(com.fimkov.witchsatelier.entity.KnightMoralisEntity.class, p.getBoundingBox().inflate(6))
                    .stream().findFirst().orElse(null);
            com.fimkov.witchsatelier.entity.RiteSession.begin(p, knight);
        };
        return new VisualCheck.Shot("film_rite_side", 10, setup, stand.add(0, 1.62, 0), 180, 0, true, 2400, during);
    }

    /** A knight standing still at {@code at}, looking towards {@code look}, in its gear. */
    private static com.fimkov.witchsatelier.entity.KnightMoralisEntity stillKnight(ServerLevel l, Vec3 at, Vec3 look) {
        var k = com.fimkov.witchsatelier.registry.ModEntities.KNIGHT_MORALIS.get().create(l);
        float yaw = (float) Math.toDegrees(Math.atan2(-(look.x - at.x), look.z - at.z));
        k.moveTo(at.x, at.y, at.z, yaw, 0);
        k.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(at)), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
        k.setNoAi(true);
        k.setYHeadRot(yaw);
        k.setYBodyRot(yaw);
        l.addFreshEntity(k);
        return k;
    }

    private static VisualCheck.Shot guidanceOrbFilm() {
        BlockPos target = B.offset(5, 1, -7);
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            l.setBlock(target, Blocks.LODESTONE.defaultBlockState(), 3);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t >= 20 && t % 4 == 0) com.fimkov.witchsatelier.item.artifact.GuidanceOrbItem.showThread(l,
                    new Vec3(B.getX() + 0.2, B.getY() + 2.2, B.getZ() + 2.8), Vec3.atCenterOf(target));
        };
        return new VisualCheck.Shot("film_guidance_orb", 10, setup, new Vec3(0.5, 223.8, 4.2), 180, 22, false, 200, during);
    }

    private static VisualCheck.Shot windowwayFilm() {
        Glyph[] g = new Glyph[2];
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            wall(l);
            for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(B.offset(-12, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
            for (int y = 1; y <= 3; y++) l.setBlock(B.offset(-9, y, 1), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
            l.setBlock(B.offset(-8, 1, -1), Blocks.RED_WOOL.defaultBlockState(), 3);
            BlockPos a = B.offset(0, 3, -2), b = B.offset(-12, 3, 0);
            SurfacePlane pa = SurfacePlane.of(a, Direction.SOUTH), pb = SurfacePlane.of(b, Direction.EAST);
            g[0] = sketch(pa, pa.toUV(Vec3.atCenterOf(a).add(0, 0, 0.5)), 1.8, s -> s.centerSign(SignType.WINDOW, 1.0));
            g[1] = sketch(pb, pb.toUV(Vec3.atCenterOf(b).add(0.5, 0, 0)), 1.8, s -> s.centerSign(SignType.WINDOW, 1.0));
            var p = VisualCheck.player(l.getServer());
            GlyphService.inscribe(l, pa, g[0].open(), p);
            GlyphService.inscribe(l, pb, g[1].open(), p);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (t == 20) GlyphService.inscribe(l, g[1].plane(), g[1].closer(), p);
            if (t == CLOSE_AT + 10) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), p);
            if (t == CLOSE_AT + 13) report(l, "windowway");
        };
        return film("windowway", setup, during, 240);
    }

    /** Six Floatglow Lamps by night in one ink, seen by their author with a pen in hand or without. */
    private static VisualCheck.Shot hiddenLamps(String name, InkType ink, boolean pen) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            net.minecraft.world.item.ItemStack held = net.minecraft.world.item.ItemStack.EMPTY;
            if (pen) {
                held = new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.INK_PEN.get());
                com.fimkov.witchsatelier.item.InkPenItem.setLoaded(held, ink, com.fimkov.witchsatelier.item.InkPenItem.NIB_CAPACITY);
            }
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, held);
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
            for (int x : new int[]{-5, 0, 5}) for (int z : new int[]{-5, 0}) {
                BlockPos at = B.offset(x, 0, z);
                SurfacePlane floor = SurfacePlane.of(at, Direction.UP);
                Glyph g = page(GlyphLibrary.byName("floatglow_lamp"), floor, floor.toUV(Vec3.atCenterOf(at).add(0, 0.5, 0)), 1.6, new Vec3(0, 0, -1));
                GlyphService.inscribe(l, floor, g.open(), ink, p);
                GlyphService.inscribe(l, floor, g.closer(), ink, p);
            }
        };
        return new VisualCheck.Shot(name, 340, setup, new Vec3(0.5, 225.6, 9.0), 180, 24, false);
    }

    /** A Floatglow Lamp on a deck that sails off sideways by night, past a wall its light falls on. */
    private static VisualCheck.Shot lampShipFilm() {
        Glyph[] g = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            for (int x = -12; x <= 12; x++) for (int y = 1; y <= 8; y++) l.setBlock(B.offset(x, y, -5), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (int x = -9; x <= -5; x++) for (int z = -2; z <= 2; z++) l.setBlock(B.offset(x, 2, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            var toPlot = SableFilm.assemble(l, B.offset(-9, 2, -2), B.offset(-5, 2, 2));
            if (toPlot == null) return;
            Vec3 top = toPlot.apply(new Vec3(B.getX() - 6.5, B.getY() + 3, B.getZ() + 0.5));
            SurfacePlane plane = SurfacePlane.of(BlockPos.containing(top.x, top.y - 0.5, top.z), Direction.UP);
            g[0] = page(GlyphLibrary.byName("floatglow_lamp"), plane, plane.toUV(top), 1.6, new Vec3(0, 0, -1));
            GlyphService.inscribe(l, plane, g[0].open(), null);
            GlyphService.inscribe(l, plane, g[0].closer(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == 30) report(l, "ship_lamp");
            SableFilm.drift(l, new Vec3(t < 30 ? 0 : 1.6, 0.05, 0));
        };
        return new VisualCheck.Shot("film_ship_lamp", 10, setup, new Vec3(0.5, 226.5, 12.0), 180, 14, false, 200, during);
    }

    /** Beast Repellent by night with a pig under it, over it and beside it. */
    private static VisualCheck.Shot repellent(InkType ink) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, net.minecraft.world.item.ItemStack.EMPTY);
            SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
            Glyph g = page(GlyphLibrary.byName("beast_repellent"), floor, floor.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), 1.6, new Vec3(0, 0, -1));
            GlyphService.inscribe(l, floor, g.open(), ink, p);
            GlyphService.inscribe(l, floor, g.closer(), ink, p);
        };
        return new VisualCheck.Shot("repellent_" + ink.id, 160, setup, new Vec3(0.5, 229.5, 15.0), 180, 24, false);
    }

    /** A Floatglow Lamp on a moving, turning deck, with its witch standing on the planks it lights. */
    private static VisualCheck.Shot deckGlowFilm() {
        Glyph[] g = new Glyph[1];
        Vec3[] stand = new Vec3[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            for (int x = -9; x <= -3; x++) for (int z = -3; z <= 3; z++) l.setBlock(B.offset(x, 2, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            var toPlot = SableFilm.assemble(l, B.offset(-9, 2, -3), B.offset(-3, 2, 3));
            if (toPlot == null) return;
            Vec3 top = toPlot.apply(new Vec3(B.getX() - 5.5, B.getY() + 3, B.getZ() + 0.5));
            stand[0] = top.add(1.5, 0.02, 1.5);
            SurfacePlane plane = SurfacePlane.of(BlockPos.containing(top.x, top.y - 0.5, top.z), Direction.UP);
            g[0] = page(GlyphLibrary.byName("floatglow_lamp"), plane, plane.toUV(top), 1.4, new Vec3(0, 0, -1));
            GlyphService.inscribe(l, plane, g[0].open(), null);
            GlyphService.inscribe(l, plane, g[0].closer(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            SableFilm.drift(l, new Vec3(t < 60 ? 0 : 1.2, 0.05, 0));
            var p = VisualCheck.player(l.getServer());
            if (p == null || stand[0] == null || t != 1) return;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            Vec3 at = Ships.seen(l, stand[0]);
            p.teleportTo(l, at.x, at.y, at.z, 180, 40);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        };
        return new VisualCheck.Shot("film_deck_glow", 10, setup, new Vec3(-5.5, 224.7, 3.0), 180, 40, false, 180, during);
    }

    /** Creative flight with W held along a bobbing deck, with {@code glyph} drawn on it; the client's speed goes to the log. */
    private static VisualCheck.Shot flightProbe(String glyph) {
        boolean ship = !glyph.equals("none");
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            for (int x = -2; x <= 2; x++) for (int z = -12; z <= 12; z++) l.setBlock(B.offset(x, 3, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            if (!ship) return;
            var toPlot = SableFilm.assemble(l, B.offset(-2, 3, -12), B.offset(2, 3, 12));
            var r = GlyphLibrary.byName(glyph);
            if (toPlot == null || r == null) return;
            for (int z = -6; z <= 6; z += 6) {
                Vec3 top = toPlot.apply(new Vec3(B.getX() + 0.5, B.getY() + 4, B.getZ() + z + 0.5));
                SurfacePlane plane = SurfacePlane.of(BlockPos.containing(top.x, top.y - 0.5, top.z), Direction.UP);
                Glyph g = page(r, plane, plane.toUV(top), 1.6, new Vec3(0, 0, -1));
                GlyphService.inscribe(l, plane, g.open(), null);
                GlyphService.inscribe(l, plane, g.closer(), null);
            }
        };
        StringBuilder speeds = new StringBuilder();
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            SableFilm.drift(l, new Vec3(0, Math.sin(t * 0.4) * 0.6, 0));
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 1) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(l, B.getX() + 0.5, B.getY() + 4.3, B.getZ() + 11.5, 180, 0);
            }
            if (t == 20) {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            }
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player == null) return;
                if (t == 17) mc.options.keyJump.setDown(true);
                if (t == 24) mc.options.keyJump.setDown(false);
                if (t == 28) mc.options.keyUp.setDown(true);
                if (t >= 28 && t < 66) speeds.append(String.format("%.2f ", Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo)));
                if (t == 66) {
                    mc.options.keyUp.setDown(false);
                    com.fimkov.witchsatelier.WitchsAtelier.LOGGER.info("[visualcheck] flight {} flying={} spells={} speeds {}", glyph, mc.player.getAbilities().flying, GlyphService.activeSpells(l).size(), speeds);
                }
            });
        };
        return new VisualCheck.Shot("film_flight_" + glyph, 10, setup, new Vec3(0.5, 226.5, 12.0), 180, 0, true, 70, during);
    }

    private static VisualCheck.Shot shipFilm() {
        Glyph[] g = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            for (int x : new int[]{-3, 3}) for (int z : new int[]{-3, 3}) l.setBlock(B.offset(x, 1, z), Blocks.COBBLESTONE.defaultBlockState(), 3);
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) l.setBlock(B.offset(x, 2, z), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            for (int y = 3; y <= 6; y++) l.setBlock(B.offset(0, y, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
            for (int x = -1; x <= 1; x++) for (int y = 5; y <= 6; y++) l.setBlock(B.offset(x, y, 1), Blocks.WHITE_WOOL.defaultBlockState(), 3);
            l.setBlock(B.offset(3, 3, 0), Blocks.LANTERN.defaultBlockState(), 3);
            SableFilm.assemble(l, B.offset(-3, 2, -3), B.offset(3, 6, 3));
            SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
            g[0] = page(GlyphLibrary.byName("wind_underfoot"), floor, floor.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), 2.6, new Vec3(0, 0, -1));
            GlyphService.inscribe(l, floor, g[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), null);
            if (t == CLOSE_AT + 3) report(l, "aeronautics_lift");

            if (t == 200) GlyphService.eraseArea(l, new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 0.5), 3.5);
        };
        return new VisualCheck.Shot("film_aeronautics_lift", 10, setup, new Vec3(9.5, 225.5, 13.5), 146, 12, false, 360, during);
    }

    private static VisualCheck.Shot flyingShipFilm() {
        Glyph[] g = new Glyph[1];
        Vec3[] deckTop = new Vec3[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            for (int x : new int[]{-2, 2}) for (int z : new int[]{-3, 3}) for (int y = 1; y <= 2; y++) l.setBlock(B.offset(x, y, z), Blocks.COBBLESTONE.defaultBlockState(), 3);
            for (int x = -2; x <= 2; x++) for (int z = -3; z <= 3; z++) l.setBlock(B.offset(x, 3, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            for (int z = -3; z <= 3; z++) for (int x : new int[]{-2, 2}) l.setBlock(B.offset(x, 4, z), Blocks.SPRUCE_FENCE.defaultBlockState(), 3);
            for (int y = 4; y <= 7; y++) l.setBlock(B.offset(0, y, -3), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            for (int x = -1; x <= 1; x++) for (int y = 6; y <= 7; y++) l.setBlock(B.offset(x, y, -2), Blocks.WHITE_WOOL.defaultBlockState(), 3);
            var toPlot = SableFilm.assemble(l, B.offset(-2, 3, -3), B.offset(2, 7, 3));
            if (toPlot == null) return;

            Vec3 bottom = toPlot.apply(new Vec3(B.getX() + 0.5, B.getY() + 3, B.getZ() + 0.5));
            deckTop[0] = toPlot.apply(new Vec3(B.getX() + 0.5, B.getY() + 4.05, B.getZ() + 2.4));
            BlockPos hull = BlockPos.containing(bottom.x, bottom.y + 0.5, bottom.z);
            SurfacePlane plane = SurfacePlane.of(hull, Direction.DOWN);
            g[0] = page(GlyphLibrary.byName("wind_underfoot"), plane, plane.toUV(bottom), 1.4, new Vec3(0, 0, -1));
            GlyphService.inscribe(l, plane, g[0].open(), VisualCheck.player(l.getServer()));
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 1) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
            if (t == 70 && deckTop[0] != null) {
                Vec3 at = Ships.seen(l, deckTop[0]);
                p.teleportTo(l, at.x, at.y, at.z, 180, 20);
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            }
            if (t == CLOSE_AT) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), p);
            if (t == CLOSE_AT + 3) report(l, "flying_ship");

            float yaw = 180, pitch = 20;
            if (t > 90) pitch = -25;
            if (t > 170) pitch = 2;
            if (t > 230) yaw = 180 - Math.min(90, (t - 230) * 1.2f);

            final float fy = yaw, fp = pitch;
            final boolean crouch = t > 350 && t < 438;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player == null) return;
                if (t > 90) {
                    mc.player.setYRot(fy);
                    mc.player.yRotO = fy;
                    mc.player.setXRot(fp);
                    mc.player.xRotO = fp;
                }
                mc.options.keyShift.setDown(crouch);
            });
        };

        return new VisualCheck.Shot("film_flying_ship", 10, setup, new Vec3(0.5, 222.0, 4.5), 180, -55, false, 440, during);
    }

    /**
     * The seals on the soles lighting up, seen from in front and below: the heels click as the shoes come on, a hop up,
     * flight ahead, a hover, then down onto the platform. {@code look}: {@link com.fimkov.witchsatelier.client.SoleSeals#look}.
     */
    private static VisualCheck.Shot soleSealsFilm(int look) {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            var p = VisualCheck.player(l.getServer());
            if (p != null) flightShoes(p);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (t == 1) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                com.fimkov.witchsatelier.client.SoleSeals.look = look == 3 ? 1 : Math.min(look, 2);
                com.fimkov.witchsatelier.client.fx.SpellFxClient.hideCloud = look == 3;
                // the clean close-up: no wind strokes in the way of the soles
                com.fimkov.witchsatelier.client.fx.DrawnFx.devPlain = look == 3;
                mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            }
            if (t == 12) PageService.handleBootsJoin(p);
            mc.execute(() -> {
                if (mc.player == null || t < 12) return;
                mc.player.setYRot(180);
                mc.player.yRotO = 180;
                mc.player.setXRot(72);
                mc.player.xRotO = 72;
                var o = mc.options;
                o.keyJump.setDown(t >= 34 && t < 36);
            });
        };
        return new VisualCheck.Shot("film_sole_seals_" + new String[]{"glow", "trace", "ring", "nocloud"}[look], 10, setup,
                new Vec3(0.5, 222.62, 6.5), 180, 38, false, 100, during);
    }

    private static VisualCheck.Shot bootsFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            var boots = new ItemStack(Items.LEATHER_BOOTS);
            GlyphSketch g = new GlyphSketch(new Pt(0, 0), 0.85).ring(0, 360).sigil(Sigil.WIND, 0.55)
                    .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.28, 45);
            List<GlyphPages.PageStroke> halves = new ArrayList<>();
            for (double[] d : g.strokes) {
                float[] f = new float[d.length];
                for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
                for (float[] part : PageKind.splitForSoles(f, 0.82f))
                    halves.add(new GlyphPages.PageStroke(part, InkType.CONJURING));
            }
            boots.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1)
                    .withPage(0, new GlyphPages.Page(List.copyOf(halves))));
            p.setItemSlot(EquipmentSlot.FEET, boots);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 1) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            }
            if (t == CLOSE_AT) PageService.handleBootsJoin(p);

            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player == null || t < CLOSE_AT) return;
                mc.player.setXRot(10);
                mc.player.xRotO = 10;
                var o = mc.options;
                o.keyJump.setDown((t >= 40 && t < 80) || (t >= 330 && t < 333) || (t >= 336 && t < 339));
                o.keyUp.setDown(t >= 80 && t < 170);
                o.keyLeft.setDown(t >= 170 && t < 220);
                o.keyRight.setDown(t >= 220 && t < 270);
                if (t >= 378) { o.keyUp.setDown(false); o.keyLeft.setDown(false); o.keyRight.setDown(false); o.keyJump.setDown(false); o.keyShift.setDown(false); }
            });
        };
        return new VisualCheck.Shot("film_sylph_boots", 10, setup, new Vec3(0.5, 222.62, 6.5), 180, 10, false, 380, during);
    }

    private static VisualCheck.Shot voidBasinFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            l.setBlock(B.offset(0, 1, 0), ModBlocks.VOID_BASIN.get().defaultBlockState(), 3);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 40) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(l, B.getX() + 0.5, B.getY() + 2.2, B.getZ() + 0.5, 180, 50);
                p.setDeltaMovement(0, -0.3, 0);
            }
            if (t == 200 && Starfall.among(p.level(), p.position())) {
                ServerLevel stars = (ServerLevel) p.level();
                BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.5, p.getZ() - 2.5);
                SurfacePlane plane = SurfacePlane.of(under, Direction.UP);
                Pt c = plane.toUV(Vec3.atCenterOf(under).add(0, 0.5, 0));
                Glyph g = sketch(plane, c, 1.2, s -> s.sigil(Sigil.LIGHT, 0.7));
                GlyphService.inscribe(stars, plane, g.open(), p);
                g = sketch(plane, c, 1.2, s -> s);
                GlyphService.inscribe(stars, plane, g.closer(), p);
            }
        };
        return new VisualCheck.Shot("film_void_basin", 10, setup, new Vec3(0.5, 222.62, 3.5), 180, 30, false, 420, during);
    }

    private static VisualCheck.Shot integrationFilm() {
        Glyph[] g = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            wall(l);
            BlockPos at = B.offset(0, 3, -2);
            SurfacePlane plane = SurfacePlane.of(at, Direction.SOUTH);
            GlyphService.inscribe(l, plane, new GlyphSketch(plane.toUV(Vec3.atCenterOf(at).add(0, 0, 0.5)), 1.4).ring(0, 362).sigil(Sigil.EARTH, 0.8)
                    .signs(SignType.CRUSH, 4, Orientation.OUTWARD, 0.45, 45).strokes, null);
            SurfacePlane floor = SurfacePlane.of(B.offset(0, 0, 2), Direction.UP);
            g[0] = sketch(floor, floor.toUV(Vec3.atCenterOf(B.offset(0, 0, 2)).add(0, 0.5, 0)), 1.4,
                    s -> s.sigil(Sigil.EARTH, 0.8).signs(SignType.CRUSH, 4, Orientation.INWARD, 0.45, 45));
            GlyphService.inscribe(l, floor, g[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), null);
            if (t == CLOSE_AT + 3) report(l, "integration");
        };
        return film("integration", setup, during, LENGTH);
    }

    private static VisualCheck.Shot chainFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            List<double[]> ink = new ArrayList<>();
            double r = 1.0;
            Pt prev = null;
            for (int i = 0; i < 4; i++) {
                BlockPos at = B.offset(-5 + i * 3, 0, -1);
                SurfacePlane floor = SurfacePlane.of(at, Direction.UP);
                Pt c = floor.toUV(Vec3.atCenterOf(at).add(0, 0.5, 0));
                GlyphSketch g = new GlyphSketch(c, r).ring(20, i == 0 ? 382 : 340).sigil(Sigil.LIGHT, 0.55);
                if (i == 0) g.signs(SignType.TREAD, 1, Orientation.OUTWARD, 0.3, 270);
                if (prev != null) {
                    double dx = c.x() - prev.x(), dy = c.y() - prev.y(), len = Math.hypot(dx, dy), ux = dx / len, uy = dy / len;
                    double[] line = new double[42];
                    for (int k = 0; k <= 20; k++) {
                        double t = k / 20.0;
                        line[k * 2] = prev.x() + ux * r + (dx - 2 * ux * r) * t;
                        line[k * 2 + 1] = prev.y() + uy * r + (dy - 2 * uy * r) * t;
                    }
                    ink.add(line);
                }
                if (i > 0) ink.addAll(0, g.strokes); else ink.addAll(g.strokes);
                prev = c;
            }

            List<double[]> first = new ArrayList<>(ink.subList(0, ink.size()));
            GlyphService.inscribe(l, SurfacePlane.of(B.offset(-5, 0, -1), Direction.UP), first, null);
            l.setBlock(B.offset(-5, -1, -1), Blocks.STONE.defaultBlockState(), 3);
            l.setBlock(B.offset(-6, 1, -1), Blocks.LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE, AttachFace.FLOOR), 3);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            BlockPos lever = B.offset(-6, 1, -1);
            if (t == 50 || t == 190) {
                var st = l.getBlockState(lever);
                if (st.getBlock() instanceof LeverBlock lb) lb.pull(st, l, lever, null);
            }
        };
        return new VisualCheck.Shot("film_chain", 10, setup, new Vec3(-0.5, 224.2, 3.6), 180, 34, false, 320, during);
    }

    private static VisualCheck.Shot arrowFilm() {
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            wall(l);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == 30 || t == 120) {
                var page = GlyphLibrary.draw(GlyphLibrary.byName(t == 30 ? "pillar_of_flame" : "water_jet"), RandomSource.create(t), true, InkType.CONJURING);
                ItemStack ammo = new ItemStack(ModItems.GLYPH_ARROW.get());
                ammo.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
                Vec3 from = Vec3.atCenterOf(B.offset(t == 30 ? -2 : 2, 3, 4));
                var arrow = new GlyphArrow(l, from.x, from.y, from.z, ammo);
                arrow.shoot(0, 0.05, -1, 2.2f, 0);
                l.addFreshEntity(arrow);
            }
        };
        return new VisualCheck.Shot("film_glyph_arrow", 10, setup, new Vec3(0.5, 224.6, 8.5), 180, 12, false, 240, during);
    }

    private static VisualCheck.Shot mixedFilm() {
        Glyph[] g = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, true);
            SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
            Pt c = floor.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0));
            List<double[]> open = new ArrayList<>(new GlyphSketch(c, 1.6).ring(0, 320).sigil(Sigil.WIND, 0.8).strokes);
            for (double ox : new double[]{1.0, -1.0}) open.addAll(new GlyphSketch(new Pt(c.x() + ox, c.y()), 0.3).sigil(Sigil.WATER, 0.55).strokes);
            g[0] = new Glyph(floor, open, new GlyphSketch(c, 1.6).ring(316, 364).strokes);
            GlyphService.inscribe(l, floor, open, null);
            var pig = EntityType.PIG.create(l);
            if (pig != null) {
                pig.moveTo(B.getX() + 1.5, B.getY() + 1, B.getZ() + 0.5, 180, 0);
                pig.setNoAi(true);
                pig.igniteForSeconds(60);
                l.addFreshEntity(pig);
            }
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), null);
        };
        return new VisualCheck.Shot("film_floating_drops", 10, setup, new Vec3(0.5, 223.6, 3.4), 180, 30, false, 220, during);
    }

    private static VisualCheck.Shot wearFilm() {
        List<Pig> walkers = new ArrayList<>();
        int length = 900;
        Consumer<ServerLevel> setup = l -> {
            stage(l, false);
            wall(l);
            BlockPos at = B.offset(0, 3, -2);
            SurfacePlane plane = SurfacePlane.of(at, Direction.SOUTH);
            GlyphService.inscribe(l, plane, new GlyphSketch(plane.toUV(Vec3.atCenterOf(at).add(0, 0, 0.5)), 1.4).ring(0, 362).sigil(Sigil.LIGHT, 0.9).strokes, null);
            SurfacePlane floor = SurfacePlane.of(B.offset(0, 0, 1), Direction.UP);
            GlyphService.inscribe(l, floor, new GlyphSketch(floor.toUV(Vec3.atCenterOf(B.offset(0, 0, 1)).add(0, 0.5, 0)), 1.6).ring(0, 362).sigil(Sigil.FIRE, 1.0)
                    .signs(SignType.RADIAL, 4, Orientation.OUTWARD, 0.5, 45).strokes, InkType.WATERPROOF, null);
            walkers.clear();
            for (int i = 0; i < 2; i++) {
                var pig = EntityType.PIG.create(l);
                if (pig == null) continue;
                pig.moveTo(B.getX() - 2.5 + i * 5, B.getY() + 1, B.getZ() + 1.5 - i * 0.6, 0, 0);
                l.addFreshEntity(pig);
                walkers.add(pig);
            }

            l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withSuppressedOutput().withLevel(l),
                    "fillbiome " + (B.getX() - 16) + " " + (B.getY() - 2) + " " + (B.getZ() - 16) + " " + (B.getX() + 16) + " " + (B.getY() + 20) + " " + (B.getZ() + 16) + " minecraft:plains");
            l.setWeatherParameters(0, 20000, true, false);
            GlyphService.wearBoost = 4;
            report(l, "ink_wear");
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t % 50 == 0) for (int i = 0; i < walkers.size(); i++) {
                var pig = walkers.get(i);
                boolean east = (t / 50 + i) % 2 == 0;
                pig.getNavigation().moveTo(B.getX() + (east ? 3.2 : -2.2), B.getY() + 1, B.getZ() + 1.2 + i * 0.7, 1.1);
            }
            if (t % 150 == 0) report(l, "ink_wear");
            if (t >= length - 2) {
                GlyphService.wearBoost = 1;
                l.setWeatherParameters(20000, 0, false, false);
            }
        };
        return new VisualCheck.Shot("film_ink_wear", 10, setup, new Vec3(0.5, 224.0, 3.9), 180, 34, false, length, during);
    }

    private static VisualCheck.Shot sketchFilm(String name, double radius, UnaryOperator<GlyphSketch> inside, int length, boolean night) {
        Glyph[] g = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            stage(l, night);
            SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
            g[0] = sketch(floor, floor.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), radius, inside);
            if (!name.equals("apple")) pigs(l, radius);
            GlyphService.inscribe(l, floor, g[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == CLOSE_AT) GlyphService.inscribe(l, g[0].plane(), g[0].closer(), VisualCheck.player(l.getServer()));
            if (t == CLOSE_AT + 3) report(l, name);
        };
        return film(name, setup, during, length);
    }

    private static VisualCheck.Shot film(String name, Consumer<ServerLevel> setup, BiConsumer<ServerLevel, Integer> during, int length) {
        return new VisualCheck.Shot("film_" + name, 10, setup, EYE, 180, 24, false, length, during);
    }

    private static void stage(ServerLevel l, boolean night) {
        if (ModList.get().isLoaded("sable")) SableFilm.clearShips(l);
        for (var spell : GlyphService.activeSpells(l)) GlyphService.stop(l, spell);
        GlyphService.eraseArea(l, Vec3.atCenterOf(B), 24);
        VisualCheck.clear(l, B, 18);

        for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) for (int y = 15; y <= 60; y++)
            if (!l.getBlockState(B.offset(x, y, z)).isAir()) l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        VisualCheck.platform(l, B, 14);
        l.setDayTime(night ? 18000 : 6000);

        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
    }

    private static void wall(ServerLevel l) {
        for (int x = -4; x <= 4; x++) for (int y = 1; y <= 6; y++) l.setBlock(B.offset(x, y, -2), Blocks.STONE_BRICKS.defaultBlockState(), 3);
    }

    private static void pigs(ServerLevel l, double radius) {
        double[][] at = {{-0.6, 0.4}, {0.7, -0.3}, {0.1, -0.9}, {radius + 2, 0.5}, {-radius - 2, -0.5}};
        for (double[] a : at) {
            var pig = EntityType.PIG.create(l);
            if (pig == null) continue;
            pig.moveTo(B.getX() + 0.5 + a[0], B.getY() + 1, B.getZ() + 0.5 + a[1], 180, 0);
            pig.finalizeSpawn(l, l.getCurrentDifficultyAt(pig.blockPosition()), MobSpawnType.COMMAND, null);
            l.addFreshEntity(pig);
        }
    }

    private static void props(ServerLevel l, String name) {
        switch (name) {
            case "petrification" -> {
                for (int x = -6; x <= 6; x++) for (int z = -8; z <= 6; z++) l.setBlock(B.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
                for (int x = -3; x <= 3; x++) for (int z = -7; z <= -3; z++) {
                    l.setBlock(B.offset(x, 0, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
                    for (int y = 1; y <= 3; y++) {
                        boolean edge = x == -3 || x == 3 || z == -7 || z == -3;
                        boolean door = z == -3 && x == 0 && y <= 2, window = edge && y == 2 && (x == -2 || x == 2 || (z == -5 && Math.abs(x) == 3));
                        l.setBlock(B.offset(x, y, z), !edge || door ? Blocks.AIR.defaultBlockState() : window ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState(), 3);
                    }
                    l.setBlock(B.offset(x, 4, z), Blocks.SPRUCE_SLAB.defaultBlockState(), 3);
                }
                l.setBlock(B.offset(-2, 1, -6), Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
                l.setBlock(B.offset(2, 1, -6), Blocks.BOOKSHELF.defaultBlockState(), 3);
                for (int x = -5; x <= 5; x++) if (Math.abs(x) > 1) l.setBlock(B.offset(x, 1, 4), Blocks.OAK_FENCE.defaultBlockState(), 3);
                for (int[] f : new int[][]{{-4, 2}, {-2, 3}, {3, 2}, {5, 0}, {-5, -1}, {4, -2}})
                    l.setBlock(B.offset(f[0], 1, f[1]), (f[0] % 2 == 0 ? Blocks.POPPY : Blocks.CORNFLOWER).defaultBlockState(), 3);
                for (int[] v : new int[][]{{0, -5}, {2, 1}}) {
                    var villager = EntityType.VILLAGER.create(l);
                    if (villager == null) continue;
                    villager.moveTo(B.getX() + 0.5 + v[0], B.getY() + 1, B.getZ() + 0.5 + v[1], 180, 0);
                    villager.setNoAi(true);
                    l.addFreshEntity(villager);
                }
            }
            case "quickening_soil" -> {
                for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) l.setBlock(B.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
                for (int x = -4; x <= 4; x++) for (int z : new int[]{-4, 3}) {
                    l.setBlock(B.offset(x, 0, z), Blocks.FARMLAND.defaultBlockState(), 3);
                    l.setBlock(B.offset(x, 1, z), ((CropBlock) Blocks.WHEAT).getStateForAge(0), 3);
                }
                for (int[] s : new int[][]{{-4, -2}, {4, -2}, {-4, 1}, {4, 1}}) l.setBlock(B.offset(s[0], 1, s[1]), Blocks.OAK_SAPLING.defaultBlockState(), 3);
            }
            case "warming_hearth" -> {
                for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                    double d = Math.hypot(x, z);
                    if (d < 2 || d > 3.6) continue;
                    l.setBlock(B.offset(x, 0, z), Blocks.ICE.defaultBlockState(), 3);
                    if ((x + z) % 2 == 0) l.setBlock(B.offset(x, 1, z), Blocks.SNOW_BLOCK.defaultBlockState(), 3);
                }
            }
            case "gathering_breeze" -> {
                RandomSource rnd = RandomSource.create(3);
                for (int i = 0; i < 14; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, d = 3 + rnd.nextDouble() * 3;
                    ItemStack st = new ItemStack(i % 3 == 0 ? Items.APPLE : i % 3 == 1 ? Items.STICK : Items.WHEAT_SEEDS, 1 + rnd.nextInt(3));
                    l.addFreshEntity(new ItemEntity(l, B.getX() + 0.5 + Math.cos(a) * d, B.getY() + 1.2, B.getZ() + 0.5 + Math.sin(a) * d, st));
                }
            }
            case "sentinel_bolts" -> {
                for (int x : new int[]{-5, 5}) {
                    var z = EntityType.ZOMBIE.create(l);
                    if (z == null) continue;
                    z.moveTo(B.getX() + 0.5 + x, B.getY() + 1, B.getZ() - 3.5, 180, 0);
                    z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    l.addFreshEntity(z);
                }
            }
            default -> {
            }
        }
    }

    private static void events(ServerLevel l, String name, int t) {
        if (name.equals("petrification") && t == 100000) {
            SurfacePlane floor = SurfacePlane.of(B.offset(3, 0, 2), Direction.UP);
            GlyphService.inscribe(l, floor, new GlyphSketch(floor.toUV(Vec3.atCenterOf(B.offset(3, 0, 2)).add(0, 0.5, 0)), 1.2).ring(0, 362)
                    .sigil(Sigil.EARTH, 0.8).signs(SignType.CRUSH, 4, Orientation.INWARD, 0.45, 45).strokes, null);
        }
        if (name.equals("snare_of_flame") && t == 90) {
            var pigs = l.getEntitiesOfClass(Pig.class, new AABB(B).inflate(8));
            pigs.stream().filter(p -> p.distanceToSqr(Vec3.atCenterOf(B)) > 4).findFirst()
                    .ifPresent(p -> p.teleportTo(B.getX() + 0.5, B.getY() + 1, B.getZ() + 0.5));
        }
        if (name.equals("pyreball") && t == 70) {
            for (int k = 0; k < 3; k++) {
                var food = new net.minecraft.world.entity.item.ItemEntity(l, B.getX() + 0.5 + (k - 1) * 0.3, B.getY() + 3.2, B.getZ() + 0.5,
                        new net.minecraft.world.item.ItemStack(k == 1 ? net.minecraft.world.item.Items.CHICKEN : net.minecraft.world.item.Items.BEEF));
                food.setPickUpDelay(32767);
                food.setDeltaMovement(0, 0, 0);
                l.addFreshEntity(food);
            }
        }
        if ((name.equals("rising_water") || name.equals("water_cage")) && t == 45) {
            var pigs = l.getEntitiesOfClass(Pig.class, new AABB(B).inflate(8));
            pigs.stream().findFirst().ifPresent(p -> p.teleportTo(B.getX() + 0.5, B.getY() + 1, B.getZ() + 0.8));
        }
        if (name.equals("seal_of_obliviation") && t == 5) {
            var villager = EntityType.VILLAGER.create(l);
            if (villager != null) {
                villager.moveTo(B.getX() + 0.5, B.getY() + 1, B.getZ() + 0.2, 180, 0);
                villager.setNoAi(true);
                l.addFreshEntity(villager);
            }
        }
        if (name.equals("feather_fall") && t == 60) {
            for (int k = -1; k <= 1; k += 2) {
                var pig = EntityType.PIG.create(l);
                if (pig == null) continue;
                pig.moveTo(B.getX() + 0.5 + k * 0.6, B.getY() + 9, B.getZ() + 0.5, 180, 0);
                l.addFreshEntity(pig);
            }
        }
    }

    private static void report(ServerLevel l, String name) {
        List<String> running = new ArrayList<>();
        for (var s : GlyphService.activeSpells(l)) {
            if (Ships.seen(l, s.program.origin()).distanceTo(Vec3.atCenterOf(B)) < 16) running.add(s.program.summary());
        }
        WitchsAtelier.LOGGER.info("[visualcheck] film {}: {}", name, running.isEmpty() ? "no spell running" : String.join(" + ", running));
    }

    static Glyph page(GlyphLibrary.Recipe r, SurfacePlane plane, Pt c, double radius, Vec3 up) {
        var page = GlyphLibrary.draw(r, RandomSource.create(r.name().hashCode()), true, InkType.CONJURING);
        List<List<Pt>> st = GlyphLibrary.strokesOf(page);
        double k = radius / 0.85, rot = turn(plane, up);
        List<double[]> open = new ArrayList<>();
        for (List<Pt> s : st) open.add(place(s, c, k, rot));

        List<Pt> ring = st.get(0);
        double a0 = angle(ring.get(ring.size() - 1)), a1 = angle(ring.get(0));
        while (a1 <= a0) a1 += Math.PI * 2;
        List<Pt> close = new ArrayList<>();
        for (double a = a0 - 0.12; a <= a1 + 0.12; a += 0.04) close.add(new Pt(Math.cos(a) * 0.85, Math.sin(a) * 0.85));
        return new Glyph(plane, open, List.of(place(close, c, k, rot)));
    }

    private static Glyph sketch(SurfacePlane plane, Pt c, double radius, UnaryOperator<GlyphSketch> inside) {
        List<double[]> open = inside.apply(new GlyphSketch(c, radius).ring(0, 320)).strokes;
        return new Glyph(plane, open, new GlyphSketch(c, radius).ring(316, 364).strokes);
    }

    private static double angle(Pt p) {
        return Math.atan2(p.y(), p.x());
    }

    private static double turn(SurfacePlane plane, Vec3 up) {
        Vec3 pu = plane.planeVector(1, 0), pv = plane.planeVector(0, 1);
        return Math.atan2(up.dot(pv) / pv.lengthSqr(), up.dot(pu) / pu.lengthSqr()) - Math.PI / 2;
    }

    private static double[] place(List<Pt> s, Pt c, double k, double rot) {
        double[] out = new double[s.size() * 2];
        for (int i = 0; i < s.size(); i++) {
            Pt p = s.get(i).scale(k).rotate(rot).plus(c);
            out[i * 2] = p.x();
            out[i * 2 + 1] = p.y();
        }
        return out;
    }
}
