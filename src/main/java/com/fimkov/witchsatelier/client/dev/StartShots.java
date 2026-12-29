package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.client.PenMotion;
import com.fimkov.witchsatelier.client.TraceGuide;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerSpawner;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.worldgen.StrangerPassage;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A new witch's first steps ("start_" shots): the vial pulled off the pen, set down and dipped into, the pinned guide
 * warming under the pen, unread marks smoking, and the Stranger's evening visit, staged and in a village of the world.
 */
final class StartShots {
    private StartShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);
    private static final int VIAL_LEN = 250;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("start_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("start_")) return out;
        out.add(new VisualCheck.Shot("start_vial_placed", 40, StartShots::row, new Vec3(0.5, 222.35, 2.1), 180, 32, false));
        out.add(new VisualCheck.Shot("start_vial_close", 40, StartShots::row, new Vec3(0.1, 221.75, 1.15), 180, 28, false));
        out.add(new VisualCheck.Shot("start_vial_held", 40, l -> hold(l, vial(1024)), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("start_vial_held_low", 40, l -> hold(l, vial(300)), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("start_vial_main", 40, l -> alone(l, vial(1024)), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("start_vial_front", 40, StartShots::front, EYE, 180, 10, true, 12, null));
        out.add(new VisualCheck.Shot("start_vial_film_1p", 40, StartShots::bench, EYE, 180, 5, true, VIAL_LEN, StartShots::survival));
        out.add(new VisualCheck.Shot("start_vial_film_3p", 40, StartShots::bench, EYE, 180, 5, false, VIAL_LEN, StartShots::survival));
        out.add(new VisualCheck.Shot("start_guide_film", 40, StartShots::guide, EYE, 180, 50, true, 420, null));
        Vec3 over = new Vec3(0.5, 223.0, 2.3);
        out.add(new VisualCheck.Shot("start_smoke_fizzle_film", 40, l -> marks(l, false), over, 180, 45, false, 110, (l, t) -> close(l, t, 1.3)));
        out.add(new VisualCheck.Shot("start_smoke_works_film", 40, l -> marks(l, true), over, 180, 45, false, 110, (l, t) -> close(l, t, 1.3)));
        out.add(new VisualCheck.Shot("start_small_puff_film", 40, StartShots::small, new Vec3(0.5, 222.3, 1.7), 180, 45, false, 80, (l, t) -> close(l, t, 0.33)));
        out.add(new VisualCheck.Shot("start_stranger_staged", 80, StartShots::staged, new Vec3(1.5, 223, 9.5), 170, 8, false));
        out.add(new VisualCheck.Shot("start_stranger_village", 40, StartShots::stage, EYE, 0, 10, false, 640, StartShots::village));
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, B, 10);
        VisualCheck.platform(l, B, 9);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.getInventory().clearContent();
    }

    private static ItemStack vial(int amount) {
        ItemStack s = new ItemStack(ModItems.INK_VIAL.get());
        if (amount > 0) InkwellItem.setContents(s, new LoadedInk(InkType.CONJURING, amount));
        return s;
    }

    private static void row(ServerLevel l) {
        stage(l);
        for (int x = -4; x <= 4; x++) for (int z = -2; z <= 2; z++) l.setBlock(B.offset(x, 0, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        for (int f = 0; f < 4; f++)
            l.setBlock(B.offset(f - 2, 1, 0), ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkwellBlock.FILL, f), 3);
        l.setBlock(B.offset(2, 1, 0), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3), 3);
        l.setBlock(B.offset(-1, 1, -1), ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3).setValue(InkwellBlock.INK, InkType.BLOOD), 3);
    }

    private static void hold(ServerLevel l, ItemStack s) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.INK_PEN.get()));
        p.setItemSlot(EquipmentSlot.OFFHAND, s);
    }

    /** Nothing but this, in the main hand. */
    private static void alone(ServerLevel l, ItemStack s) {
        hold(l, ItemStack.EMPTY);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, s);
    }

    /** Seen from in front: a vial in each hand, one full, one low. */
    private static void front(ServerLevel l) {
        hold(l, vial(300));
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, vial(1024));
    }

    /** The capped pen in hand, a low table ahead. */
    private static void bench(ServerLevel l) {
        stage(l);
        for (int x = -1; x <= 1; x++) l.setBlock(B.offset(x, 1, -1), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, InkPenItem.withInkAttached());
    }

    /** As in a real game: what is set down leaves the hand. */
    private static void survival(ServerLevel l, int t) {
        var p = VisualCheck.player(l.getServer());
        if (t == 1 && p != null) p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
    }

    // ---- glyphs laid by hand of the server -------------------------------------------------------------------------

    private static final SurfacePlane FLOOR = SurfacePlane.of(B, Direction.UP);

    private static Pt middle() {
        return FLOOR.toUV(new Vec3(0.5, 221, 0.5));
    }

    /** A tangle no sign looks like. */
    private static double[] tangle(Pt at, double size, long seed) {
        Random r = new Random(seed);
        double[] out = new double[24];
        for (int i = 0; i < 12; i++) {
            out[i * 2] = at.x() + (r.nextDouble() - 0.5) * size;
            out[i * 2 + 1] = at.y() + (r.nextDouble() - 0.5) * size;
        }
        return out;
    }

    /** A tangle the reading makes nothing of beside those strokes, in the ring to come. */
    private static double[] unread(List<double[]> beside, Pt at, double size) {
        for (long seed = 1; seed < 80; seed++) {
            double[] t = tangle(at, size, seed);
            List<double[]> all = new ArrayList<>(beside);
            all.add(t);
            all.addAll(new GlyphSketch(middle(), 1.3).ring(0, 362).strokes);
            List<List<Pt>> pts = new ArrayList<>();
            for (double[] s : all) {
                List<Pt> p = new ArrayList<>();
                for (int i = 0; i + 1 < s.length; i += 2) p.add(new Pt(s[i], s[i + 1]));
                pts.add(p);
            }
            if (com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer.analyze(pts, GlyphService.INK_WIDTH).unread().contains(beside.size())) return t;
        }
        WitchsAtelier.LOGGER.warn("[visualcheck] start: every tangle reads as something");
        return tangle(at, size, 1);
    }

    private static void marks(ServerLevel l, boolean works) {
        stage(l);
        Pt c = middle();
        var g = new GlyphSketch(c, 1.3);
        if (works) g.sigil(Sigil.LIGHT, 0.75);
        g.signs(SignType.COLUMN, 1, Orientation.OUTWARD, 0.42, 200);
        var strokes = g.strokes;
        strokes.add(unread(strokes, new Pt(c.x() + 0.8, c.y() + 0.1), 0.5));
        if (!works) strokes.add(tangle(c, 0.55, 9));
        GlyphService.inscribe(l, FLOOR, strokes, VisualCheck.player(l.getServer()));
    }

    private static void small(ServerLevel l) {
        stage(l);
        GlyphService.inscribe(l, FLOOR, new GlyphSketch(middle(), 0.33).sigil(Sigil.LIGHT, 0.3).strokes, VisualCheck.player(l.getServer()));
    }

    /** The ring closes a second and a half into the film. */
    private static void close(ServerLevel l, int t, double r) {
        if (t == 25) GlyphService.inscribe(l, FLOOR, new GlyphSketch(middle(), r).ring(0, 362).strokes, VisualCheck.player(l.getServer()));
        if (t == 60) WitchsAtelier.LOGGER.info("[visualcheck] start: spells running {}", GlyphService.activeSpells(l).size());
    }

    // ---- the guide -------------------------------------------------------------------------------------------------

    private static GlyphPages.Page page() {
        var g = new GlyphSketch(new Pt(0, 0), 0.5).sigil(Sigil.FIRE, 0.36).signs(SignType.COLUMN, 3, Orientation.OUTWARD, 0.16, 90).ring(110, 468);
        List<GlyphPages.PageStroke> out = new ArrayList<>();
        for (double[] s : g.strokes) {
            float[] pts = new float[s.length];
            for (int i = 0; i < s.length; i++) pts[i] = (float) s[i];
            out.add(new GlyphPages.PageStroke(pts, InkType.CONJURING));
        }
        return new GlyphPages.Page(out);
    }

    private static void guide(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        p.setItemSlot(EquipmentSlot.MAINHAND, pen);
        ItemStack book = new ItemStack(ModItems.GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(4).withPage(0, page()));
        p.setItemSlot(EquipmentSlot.OFFHAND, book);
    }

    private record Step(Vec3 at, boolean down) {}

    private static List<Step> way;

    /** The pen's way over the guide: the sigil, two of the three signs and most of the ring, a tick a step. */
    private static List<Step> trace(Tracing.Pin pin) {
        List<Step> out = new ArrayList<>();
        List<List<Pt>> lines = Tracing.layOut(page(), pin);
        int signStrokes = (lines.size() - 1 - new GlyphSketch(new Pt(0, 0), 1).sigil(Sigil.FIRE, 1).strokes.size()) / 3;
        Pt last = null;
        for (int k = 0; k < lines.size(); k++) {
            boolean ring = k == lines.size() - 1;
            if (!ring && k >= lines.size() - 1 - signStrokes) continue;
            List<Pt> s = lines.get(k);
            double len = 0, gone = 0;
            for (int i = 1; i < s.size(); i++) len += s.get(i).dist(s.get(i - 1));
            Pt start = s.get(0);
            if (last != null) for (int i = 1; i <= 5; i++) {
                double e = i / 5.0;
                e = e * e * (3 - 2 * e);
                out.add(step(new Pt(last.x() + (start.x() - last.x()) * e, last.y() + (start.y() - last.y()) * e), false));
            }
            double pace = ring ? 0.05 : 0.04, at = 0, end = ring ? len * 0.72 : len;
            out.add(step(start, true));
            last = start;
            for (int i = 1; i < s.size() && at <= end; i++) {
                double seg = s.get(i).dist(s.get(i - 1));
                while (at + pace <= gone + seg && at + pace <= end) {
                    at += pace;
                    double e = (at - gone) / seg;
                    last = new Pt(s.get(i - 1).x() + (s.get(i).x() - s.get(i - 1).x()) * e, s.get(i - 1).y() + (s.get(i).y() - s.get(i - 1).y()) * e);
                    out.add(step(last, true));
                }
                gone += seg;
                if (gone >= end) break;
            }
            out.add(step(last, false));
        }
        return out;
    }

    private static Step step(Pt p, boolean down) {
        return new Step(FLOOR.toWorld(p.x(), p.y(), 0), down);
    }

    // ---- the Stranger ---------------------------------------------------------------------------------------------

    /** A plains street with a passage, and his evening visit to it. */
    private static void staged(ServerLevel l) {
        stage(l);
        ShowcaseShots.passageVillage(l, "plains", false);
        var seat = StrangerPassage.seat(B.offset(3, 0, 2), net.minecraft.world.level.block.Rotation.CLOCKWISE_180);
        var box = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(B.offset(-16, 0, -14), B.offset(17, 8, 20));
        var s = StrangerSpawner.evening(l, new StrangerPassage.Village(1, box, List.of(seat), List.of(), List.of()), 5_000_000 + l.getGameTime(), List.of());
        WitchsAtelier.LOGGER.info("[visualcheck] start: staged evening visit {}", s == null ? "none" : s.position());
    }

    private static StrangerPassage.Village met;

    /** A real village of this world, come to in the evening: whether, where and how soon he is there. */
    private static void village(ServerLevel l, int t) {
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        if (t == 1) {
            met = null;
            BlockPos at = l.findNearestMapStructure(StructureTags.VILLAGE, new BlockPos(9000, 64, 9000), 100, false);
            WitchsAtelier.LOGGER.info("[visualcheck] start: village at {}", at);
            if (at == null) return;
            l.setDayTime(l.getDayTime() - l.getDayTime() % 24000 + 12500);
            for (int dx = -2; dx <= 6; dx++) for (int dz = -3; dz <= 3; dz++) l.getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
            p.teleportTo(l, at.getX() + 60, l.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX() + 60, at.getZ()) + 14, at.getZ(), 90, 18);
        }
        if (t >= 40 && t % 40 == 0) {
            long from = System.nanoTime();
            var near = StrangerPassage.villages(l, p.blockPosition(), 6);
            long took = System.nanoTime() - from;
            var here = l.getEntitiesOfClass(StrangerEntity.class, new AABB(p.blockPosition()).inflate(200));
            if (!near.isEmpty()) met = near.get(0);
            WitchsAtelier.LOGGER.info("[visualcheck] start: t={} villages {} (scan {} us) passages {} strangers {} tillDawn {}", t, near.size(), took / 1000,
                    near.isEmpty() ? "-" : near.get(0).seats().stream().map(s -> BlockPos.containing(s.at()).toShortString()).toList(),
                    here.stream().map(s -> s.blockPosition().toShortString()).toList(), here.stream().map(StrangerEntity::staysTillDawn).toList());
            if (t >= 280 && t % 400 == 0 && !here.isEmpty() || t == 280 && !here.isEmpty()) {
                // before him, the way he faces: from the street, then close
                var s = here.get(0);
                Vec3 f = Vec3.directionFromRotation(0, s.stallYaw());
                Vec3 eye = s.position().add(f.scale(t < 400 ? 9 : 3.2)).add(0, t < 400 ? 1.2 : 1.5, 0);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(l, eye.x, eye.y - p.getEyeHeight(), eye.z, s.stallYaw() + 180, t < 400 ? 6 : 14);
            }
        }
    }

    // ---- the client side ------------------------------------------------------------------------------------------

    private static String current = "";

    private static void press(KeyMapping key) {
        KeyMapping.click(key.getKey());
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        if (mc.player == null) return;
        if (!current.equals(now.name())) {
            current = now.name();
            way = null;
            PenMotion.debugCamAt = null;
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
        }
        mc.getToasts().clear();
        mc.gui.getChat().clearMessages(false);
        mc.options.fov().set(70);
        if (now.name().startsWith("start_vial_film")) vialFilm(mc, now, filmTick);
        if (now.name().equals("start_vial_front")) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            PenMotion.debugCamAt = EYE.add(0.5, -0.1, -1.7);
            PenMotion.debugCamYaw = 16;
            PenMotion.debugCamPitch = 18;
        }
        if (now.name().equals("start_guide_film")) guideFilm(mc, filmTick);
    }

    private static void land(Minecraft mc) {
        if (!mc.player.getAbilities().flying) return;
        mc.player.getAbilities().flying = false;
        mc.player.onUpdateAbilities();
    }

    private static Vec3 aim = null;

    /** Pull the vial off, change hands, set it on the table, change back, dip. */
    private static void vialFilm(Minecraft mc, VisualCheck.Shot now, int t) {
        land(mc);
        Vec3 ahead = EYE.add(0, -0.1, -3), table = new Vec3(0.5, 222.0, -0.5), well = new Vec3(0.5, 222.2, -0.5);
        Vec3 want = t < 85 ? ahead : t < 135 ? table : t < 215 ? well : table.add(0.3, 0.25, 0);
        if (t < 0 || aim == null) aim = ahead;
        aim = aim.add(want.subtract(aim).scale(0.2));
        look(mc, aim);
        mc.options.keyUse.setDown(t >= 25 && t < 62);
        if (t == 90 || t == 140) press(mc.options.keySwapOffhand);
        if (t == 115 || t == 170) press(mc.options.keyUse);
        if (t == 80 || t == 130 || t == 200) {
            ItemStack main = mc.player.getMainHandItem(), off = mc.player.getOffhandItem();
            WitchsAtelier.LOGGER.info("[visualcheck] start: t={} main {} {} off {} table {}", t, main, InkPenItem.loaded(main), off, mc.level.getBlockState(B.offset(0, 2, -1)));
        }
        if (now.name().endsWith("3p")) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            Vec3 at = EYE.add(-0.9, 0.95, -1.75), d = EYE.add(0, -0.6, -0.45).subtract(at);
            PenMotion.debugCamAt = at;
            PenMotion.debugCamYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            PenMotion.debugCamPitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
        }
    }

    private static void guideFilm(Minecraft mc, int t) {
        land(mc);
        Vec3 mid = new Vec3(0.5, 221, -1.1);
        if (t < 10) look(mc, mid);
        mc.options.keyShift.setDown(t >= 0 && t < 24 && TraceGuide.debugPin() == null);
        if (t == 8 && TraceGuide.debugPin() == null) WitchsAtelier.LOGGER.info("[visualcheck] start: not pinned: sneaking {} key {} hit {} drawing {} screen {}",
                mc.player.isShiftKeyDown(), mc.options.keyShift.isDown(), mc.hitResult, com.fimkov.witchsatelier.client.ClientDrawing.plane(), mc.screen);
        if (t < 25) return;
        if (way == null) {
            Tracing.Pin pin = TraceGuide.debugPin();
            if (pin == null) return;
            way = trace(pin);
            WitchsAtelier.LOGGER.info("[visualcheck] start: tracing takes {} ticks", way.size());
        }
        int i = t - 25;
        if (i < way.size()) look(mc, way.get(i).at());
        mc.options.keyUse.setDown(i < way.size() && way.get(i).down());
        if (t % 40 == 0) WitchsAtelier.LOGGER.info("[visualcheck] start: t={} guide covered {}", t, String.format("%.2f", TraceGuide.debugCovered()));
    }

    private static void look(Minecraft mc, Vec3 w) {
        var p = mc.player;
        Vec3 d = w.subtract(p.getEyePosition());
        float yaw = p.getYRot() + net.minecraft.util.Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - p.getYRot());
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        p.setYRot(yaw);
        p.setXRot((float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }
}
