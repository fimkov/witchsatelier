package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.DrawingSheetBlock;
import com.fimkov.witchsatelier.client.ClientDrawing;
import com.fimkov.witchsatelier.client.GuideToggle;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Every drawing screen as a player sees it mid-drawing: one shot per kind of page and per dormant artifact, each with a
 * half-finished glyph (a ring not yet closed and signs, the last one still under the pen) put on through the screen's
 * own mouse handling, so it renders as player ink. Read-only pages show content and no pen. Named
 * {@code drawscreen_...}; only made when asked for by name.
 */
final class DrawScreenShots {
    private DrawScreenShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final BlockPos SHEET = BASE.offset(0, 2, 0);
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);
    private static final int DELAY = 110;

    /** What a shot holds and how it is drawn on; {@code hand} is the hand the screen opens on (null: the sheet on the desk). */
    private record Scene(String name, InteractionHand hand, int page, boolean pen, Function<ServerLevel, ItemStack> held, boolean strokes) {}

    private static final List<Scene> SCENES = new ArrayList<>();

    static {
        SCENES.add(new Scene("paper", InteractionHand.MAIN_HAND, 0, true, l -> new ItemStack(Items.PAPER), true));
        SCENES.add(new Scene("palm_quire", InteractionHand.MAIN_HAND, 2, true, DrawScreenShots::quire, true));
        SCENES.add(new Scene("torn_page", InteractionHand.MAIN_HAND, 0, false, l -> GlyphLibrary.preparedPageItem(RandomSource.create(9)), false));
        SCENES.add(new Scene("torn_page_pen", InteractionHand.MAIN_HAND, 0, true, l -> GlyphLibrary.preparedPageItem(RandomSource.create(9)), true));
        SCENES.add(new Scene("boots", InteractionHand.MAIN_HAND, 0, true, l -> new ItemStack(Items.LEATHER_BOOTS), true));
        SCENES.add(new Scene("boots_noguide", InteractionHand.MAIN_HAND, 0, true, l -> new ItemStack(Items.LEATHER_BOOTS), true));
        for (Awakening.Entry e : Awakening.ALL)
            SCENES.add(new Scene("artifact_" + e.glyph().name(), InteractionHand.MAIN_HAND, 0, true, l -> Awakening.dormantStack(e), true));
        SCENES.add(new Scene("grimoire", InteractionHand.MAIN_HAND, 2, false,
                l -> GlyphLibrary.grimoireBook(RandomSource.create(5), 4, "lantern", "pillar_of_flame"), false));
        SCENES.add(new Scene("grimoire_basics", InteractionHand.MAIN_HAND, 0, false,
                l -> GlyphLibrary.grimoireBook(RandomSource.create(5), 4, "lantern", "pillar_of_flame"), false));
        // an old volume read with a pen carried: the clicks of a stroke go in and must lay no ink, nor show a pen hand
        SCENES.add(new Scene("grimoire_rings", InteractionHand.MAIN_HAND, 1, false, DrawScreenShots::rings, false));
        SCENES.add(new Scene("grimoire_rings_pen", InteractionHand.MAIN_HAND, 1, true, DrawScreenShots::rings, true));
        SCENES.add(new Scene("witch_grimoire", InteractionHand.MAIN_HAND, 2, true, DrawScreenShots::witchGrimoire, true));
        SCENES.add(new Scene("plate", InteractionHand.MAIN_HAND, 0, true, l -> new ItemStack(ModItems.GLYPH_PLATE.get()), true));
        SCENES.add(new Scene("sheet", null, 0, true, l -> ItemStack.EMPTY, true));
        SCENES.add(new Scene("pickaxe", InteractionHand.MAIN_HAND, 0, true, l -> MiningShots.toolWith(Items.IRON_PICKAXE, "wall_breaker"), false));
        SCENES.add(new Scene("shovel", InteractionHand.MAIN_HAND, 0, true, l -> new ItemStack(Items.DIAMOND_SHOVEL), true));
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("drawscreen_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("drawscreen_")) return out;
        for (Scene sc : SCENES)
            out.add(new VisualCheck.Shot("drawscreen_" + sc.name(), DELAY, l -> stage(l, sc), EYE, 180, 10, true));
        // the same on a block face: a ring not yet closed and a sign inked on the floor, the pen mid-stroke on another
        out.add(new VisualCheck.Shot("drawscreen_world_floor", DELAY, DrawScreenShots::stageWorld, new Vec3(0.5, 224.0, 1.6), 180, 62, true));
        WitchsAtelier.LOGGER.info("[visualcheck] draw screen shots: {}", out.size());
        return out;
    }

    private static ItemStack quire(ServerLevel l) {
        ItemStack q = new ItemStack(ModItems.PALM_QUIRE.get());
        var rnd = RandomSource.create(3);
        GlyphPages gp = GlyphPages.blank(4)
                .withPage(0, GlyphLibrary.draw(GlyphLibrary.byName("lantern"), rnd, false, InkType.CONJURING))
                .withPage(1, GlyphLibrary.draw(GlyphLibrary.byName("fire_bolts"), rnd, false, InkType.CONJURING))
                .withCurrent(2);
        q.set(ModComponents.GLYPH_PAGES.get(), gp);
        return q;
    }

    private static ItemStack rings(ServerLevel l) {
        for (GlyphLibrary.Volume v : GlyphLibrary.VOLUMES)
            if (v.id().equals("rings_within_rings")) return GlyphLibrary.volumeBook(v, RandomSource.create(6));
        return ItemStack.EMPTY;
    }

    private static ItemStack witchGrimoire(ServerLevel l) {
        ItemStack book = new ItemStack(ModItems.WITCH_GRIMOIRE.get());
        var rnd = RandomSource.create(4);
        book.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(16)
                .withPage(0, GlyphLibrary.draw(GlyphLibrary.byName("fire_bolts"), rnd, false, InkType.CONJURING))
                .withPage(1, GlyphLibrary.draw(GlyphLibrary.byName("lantern"), rnd, false, InkType.LASTING))
                .withCurrent(2));
        List<String> titles = new ArrayList<>(java.util.Collections.nCopies(16, ""));
        List<String> notes = new ArrayList<>(java.util.Collections.nCopies(16, ""));
        titles.set(0, "Hailstorm of embers");
        notes.set(0, "Bolts, four of them. Draw the ring wide for more shots.");
        titles.set(1, "#glyph.witchsatelier.lantern");
        titles.set(2, "A new page");
        book.set(ModComponents.PAGE_TITLES.get(), titles);
        book.set(ModComponents.PAGE_NOTES.get(), notes);
        return book;
    }

    private static ItemStack pen() {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    private static void stage(ServerLevel l, Scene sc) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        if (sc.hand() == null) {
            for (int x = 0; x <= 1; x++) l.setBlock(BASE.offset(x, 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            l.setBlock(BASE.offset(0, 1, 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 3);
            l.setBlock(SHEET, ModBlocks.DRAWING_SHEET.get().defaultBlockState().setValue(DrawingSheetBlock.FACING, Direction.NORTH), 3);
        }
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        ItemStack held = sc.held().apply(l);
        if (sc.hand() == null) {
            p.getInventory().setItem(9, pen());
        } else {
            p.setItemSlot(EquipmentSlot.MAINHAND, held);
            if (sc.pen()) p.setItemSlot(EquipmentSlot.OFFHAND, pen());
        }
    }

    /** Stages the named scene (for the films, which use the same scenes). */
    static void stageScene(ServerLevel l, String name) {
        for (Scene sc : SCENES) if (sc.name().equals(name)) stage(l, sc);
    }

    /** The screen the named scene opens, made as the game makes it when the thing is used. */
    static PageScreen screenFor(String name) {
        for (Scene sc : SCENES)
            if (sc.name().equals(name))
                return sc.hand() == null ? new PageScreen(SHEET) : sc.page() > 0 || sc.name().startsWith("grimoire") ? new PageScreen(sc.hand(), sc.page()) : new PageScreen(sc.hand());
        return null;
    }

    private static void stageWorld(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
        Pt c = floor.toUV(new Vec3(0.5, BASE.getY() + 1, 0.5));
        Pt at = new Pt(c.x(), c.y() + 1.6);
        var g = new GlyphSketch(at, 1.4).ring(100, 400).signs(SignType.PULL, 2, Orientation.OUTWARD, 0.5, 200);
        com.fimkov.witchsatelier.glyph.GlyphService.inscribe(l, floor, g.strokes, VisualCheck.player(l.getServer()));
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.MAINHAND, pen());
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    // ---- the client side ----------------------------------------------------------------------------------------

    private static Scene sceneOf(VisualCheck.Shot s) {
        String n = s.name().substring("drawscreen_".length());
        for (Scene sc : SCENES) if (sc.name().equals(n)) return sc;
        return null;
    }

    /** Where the ring and the signs go on the page's own drawing area, in page units. */
    private static GlyphSketch sketch(Scene sc) {
        Pt c = new Pt(0, 0);
        double r = 0.55;
        if (sc.name().startsWith("boots")) {
            PageKind.Soles s = PageKind.Soles.PLAIN;
            c = new Pt(0, s.toeCentre());
            r = s.toeRadius() * 0.9;
        }
        return new GlyphSketch(c, r).ring(100, 400).signs(SignType.PULL, 2, Orientation.OUTWARD, r * 0.55, 200);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        String faded = System.getProperty("witchsatelier.handopacity");
        if (faded != null) com.fimkov.witchsatelier.config.ClientConfig.HAND_OPACITY.set(Integer.parseInt(faded));
        int t = DELAY + 50 - timer;
        if (now.name().equals("drawscreen_world_floor")) {
            if (t == 20 && !ClientDrawing.active()) worldStroke();
            return;
        }
        Scene sc = sceneOf(now);
        if (sc == null) return;
        // the guide hidden for the _noguide shots, shown for the rest
        if (t == 10) PageScreen.debugFrame = null;
        if (t == 10) for (PageKind k : new PageKind[]{PageKind.BOOTS, PageKind.ARTIFACT})
            if (GuideToggle.shown(k) == sc.name().endsWith("_noguide")) GuideToggle.toggle(k);
        if (t == 10 && !(mc.screen instanceof PageScreen)) {
            mc.setScreen(sc.hand() == null ? new PageScreen(SHEET) : sc.page() > 0 || sc.name().startsWith("grimoire") ? new PageScreen(sc.hand(), sc.page()) : new PageScreen(sc.hand()));
        }
        if (!(mc.screen instanceof PageScreen ps) || !sc.strokes()) return;
        List<double[]> strokes = sketch(sc).strokes;
        // stroke k is put on at tick 20 + 18 k; the last one stops half way with the pen still down
        for (int k = 0; k < strokes.size(); k++) {
            if (t != 20 + 18 * k) continue;
            double[] s = strokes.get(k);
            boolean last = k == strokes.size() - 1;
            int n = s.length / 2, end = last ? n / 2 : n;
            for (int i = 0; i < end; i++) ps.debugCursor((float) s[i * 2], (float) s[i * 2 + 1], true);
            if (!last) ps.debugCursor((float) s[(n - 1) * 2], (float) s[(n - 1) * 2 + 1], false);
        }
    }

    private static void worldStroke() {
        SurfacePlane floor = SurfacePlane.of(BASE, Direction.UP);
        Pt c = floor.toUV(new Vec3(0.5, BASE.getY() + 1, 0.5));
        var g = new GlyphSketch(new Pt(c.x(), c.y() + 0.4), 0.5).ring(100, 250);
        double[] s = g.strokes.get(0);
        ClientDrawing.debugImagine(floor, s);
    }
}
