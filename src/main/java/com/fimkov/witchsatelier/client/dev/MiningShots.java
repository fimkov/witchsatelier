package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.ToolGlyphs;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The earthworks filmed in a cave built in the sky over the test platform: each mining glyph drawn on the rock and
 * closed, and what it does; the Wall Breaker on a pickaxe head fired from the hand; and the glyph'd tools on a stand and
 * in frames. Named {@code mining_...}.
 */
final class MiningShots {
    private MiningShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final int CLOSE_AT = 30;

    private record Glyph(SurfacePlane plane, List<double[]> open, List<double[]> closer) {}

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(glyphFilm("mining_wall_breaker", "wall_breaker", Wall.BACK, new BlockPos(0, 2, -5), 1.0, eye(2.8, 2.8, 0.5), yaw(2.8, 0.5, 0.5, -5), 8, 200, null));
        out.add(glyphFilm("mining_stair", "breakers_stair", Wall.FLOOR, new BlockPos(0, 0, 1), 1.3, eye(0.5, 4.6, 5.8), 180, 42, 220, null));
        out.add(glyphFilm("mining_vein", "vein_unravelling", Wall.BACK, new BlockPos(-2, 2, -5), 1.0, eye(-0.5, 2.6, 2.0), 180, 4, 200, MiningShots::veinRock));
        out.add(glyphFilm("mining_shoring", "shoring_seal", Wall.FLOOR, new BlockPos(1, 0, -1), 1.2, eye(-2.5, 3.6, 4.0), yaw(-2.5, 4.0, 3, -1.5), 22, 220, MiningShots::looseRock));
        out.add(glyphFilm("mining_rope", "boulder_stretch_rope", Wall.FLOOR, new BlockPos(0, 0, 4), 0.9, eye(2.6, 3.9, 6.4), yaw(2.6, 6.4, 0.5, -1), 30, 220, MiningShots::lavaChannel));
        out.add(pickFilm());
        out.add(new VisualCheck.Shot("mining_tools_stand", 30, MiningShots::toolStand, new Vec3(0.5, 222.4, 1.9), 180, 8, false));
        out.add(new VisualCheck.Shot("mining_tools_frames", 30, MiningShots::toolStand, new Vec3(2.2, 222.9, 0.4), 180, 12, false));
        return out;
    }

    private static Vec3 eye(double x, double y, double z) {
        return new Vec3(B.getX() + x, B.getY() + y, B.getZ() + z);
    }

    /** The yaw that looks from (x0, z0) to (x1, z1). */
    private static float yaw(double x0, double z0, double x1, double z1) {
        return (float) Math.toDegrees(Math.atan2(-(x1 - x0), z1 - z0));
    }

    /** A glyph'd tool: the named page drawn on its head, as the drawing screen leaves it. */
    static ItemStack toolWith(Item item, String recipe) {
        ItemStack tool = new ItemStack(item);
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(3), false, InkType.CONJURING);
        tool.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
        return tool;
    }

    // ---- the cave -----------------------------------------------------------------------------------------------------

    /**
     * A cave room in a block of rock: stone with a few ores, deepslate further down, glowstone set in the ceiling. The
     * room is x -5..5, y 1..5, z -4..6 over the platform's middle; the rock reaches eight blocks past its back wall and
     * nine below its floor.
     */
    private static void cave(ServerLevel l) {
        VisualCheck.clear(l, B, 18);
        for (int x = -12; x <= 12; x++) for (int z = -16; z <= 10; z++) for (int y = -10; y <= 0; y++)
            l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        RandomSource rnd = RandomSource.create(17);
        for (int x = -8; x <= 8; x++) for (int z = -14; z <= 8; z++) for (int y = -9; y <= 7; y++) {
            boolean room = x >= -5 && x <= 5 && y >= 1 && y <= 5 && z >= -4 && z <= 6;
            if (room) continue;
            BlockState s = y < -3 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
            int k = rnd.nextInt(60);
            if (k == 0) s = (y < -3 ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE).defaultBlockState();
            else if (k == 1) s = (y < -3 ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COAL_ORE).defaultBlockState();
            else if (k < 5) s = Blocks.ANDESITE.defaultBlockState();
            else if (k < 8) s = Blocks.TUFF.defaultBlockState();
            l.setBlock(B.offset(x, y, z), s, 2);
        }
        for (int[] g : new int[][]{{-3, -2}, {3, -2}, {-3, 4}, {3, 4}, {0, 1}}) l.setBlock(B.offset(g[0], 6, g[1]), Blocks.GLOWSTONE.defaultBlockState(), 2);
        // the front of the room stays open to the camera's back: nothing behind z 6 but the shell
        l.setDayTime(18000);
        l.setWeatherParameters(12000, 0, false, false);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        }
    }

    /** A copper seam snaking over the back wall and into it. */
    private static void veinRock(ServerLevel l) {
        int[][] seam = {{-2, 2, -5}, {-3, 1, -5}, {-1, 3, -5}, {0, 3, -5}, {1, 3, -6}, {1, 4, -5}, {2, 4, -6}, {-2, 2, -6}, {-3, 1, -6}, {0, 2, -6}};
        for (int[] s : seam) l.setBlock(B.offset(s[0], s[1], s[2]), Blocks.COPPER_ORE.defaultBlockState(), 2);
        // another seam not touching it stays
        l.setBlock(B.offset(3, 1, -5), Blocks.COPPER_ORE.defaultBlockState(), 2);
        l.setBlock(B.offset(4, 1, -5), Blocks.COPPER_ORE.defaultBlockState(), 2);
    }

    /** Gravel and sand heaped against the east wall, the loose ground a miner fears. */
    private static void looseRock(ServerLevel l) {
        for (int x = 3; x <= 5; x++) for (int y = 1; y <= 4; y++) for (int z = -3; z <= 0; z++)
            l.setBlock(B.offset(x, y, z), ((x + y + z) % 3 == 0 ? Blocks.SAND : Blocks.GRAVEL).defaultBlockState(), 2);
    }

    /** A channel of lava across the room's floor. */
    private static void lavaChannel(ServerLevel l) {
        for (int x = -5; x <= 5; x++) for (int z = -3; z <= 2; z++) {
            l.setBlock(B.offset(x, -1, z), Blocks.DEEPSLATE.defaultBlockState(), 2);
            l.setBlock(B.offset(x, 0, z), Blocks.LAVA.defaultBlockState(), 2);
        }
    }

    private enum Wall { BACK, FLOOR }

    private static VisualCheck.Shot glyphFilm(String name, String recipe, Wall where, BlockPos at, double radius, Vec3 eye, float yaw, float pitch,
                                              int length, Consumer<ServerLevel> extra) {
        Glyph[] glyph = new Glyph[1];
        Consumer<ServerLevel> setup = l -> {
            cave(l);
            if (extra != null) extra.accept(l);
            BlockPos block = B.offset(at);
            SurfacePlane plane = where == Wall.BACK ? SurfacePlane.of(block, Direction.SOUTH) : SurfacePlane.of(block, Direction.UP);
            Vec3 face = Vec3.atCenterOf(block).add(where == Wall.BACK ? new Vec3(0, 0, 0.5) : new Vec3(0, 0.5, 0));
            // a stair drawn on the floor points its Direction north, away from the camera
            Vec3 up = where == Wall.BACK ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
            glyph[0] = page(GlyphLibrary.byName(recipe), plane, plane.toUV(face), radius, up);
            GlyphService.inscribe(l, plane, glyph[0].open(), null);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            // closed by no one, a floor rope runs north, away from the camera
            if (t == CLOSE_AT) GlyphService.inscribe(l, glyph[0].plane(), glyph[0].closer(), null);
            if (recipe.equals("shoring_seal") && t == 130) {
                // the bottom of the heap is dug out: what was packed stays up
                for (int x = 3; x <= 5; x++) for (int z = -3; z <= 0; z++) {
                    BlockPos q = B.offset(x, 1, z);
                    l.levelEvent(2001, q, Block.getId(l.getBlockState(q)));
                    l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        };
        return new VisualCheck.Shot(name, 10, setup, eye, yaw, pitch, false, length, during);
    }

    /** First person: the Wall Breaker on a pickaxe head fired at the back wall, twice. */
    private static VisualCheck.Shot pickFilm() {
        Consumer<ServerLevel> setup = l -> {
            cave(l);
            ServerPlayer p = VisualCheck.player(l.getServer());
            if (p != null) {
                p.setItemSlot(EquipmentSlot.MAINHAND, toolWith(Items.IRON_PICKAXE, "wall_breaker"));
                p.getCooldowns().removeCooldown(Items.IRON_PICKAXE);
            }
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            ServerPlayer p = VisualCheck.player(l.getServer());
            if (p == null) return;
            BlockPos at = t == 40 ? B.offset(0, 2, -5) : t == 120 ? B.offset(-3, 3, -5) : null;
            if (at == null) return;
            p.getCooldowns().removeCooldown(Items.IRON_PICKAXE);
            p.swing(InteractionHand.MAIN_HAND, true);
            ToolGlyphs.fire(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0, 0.5), Direction.SOUTH, at, false));
        };
        return new VisualCheck.Shot("mining_pick", 10, setup, eye(0.5, 2.62, 1.5), 180, 4, true, 220, during);
    }

    /** The glyph'd tools: a pickaxe and a shovel held by an armour stand, and in frames on a wall. */
    private static void toolStand(ServerLevel l) {
        VisualCheck.clear(l, B, 10);
        VisualCheck.platform(l, B, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        for (int x = -2; x <= 4; x++) for (int y = 1; y <= 4; y++) l.setBlock(B.offset(x, y, -2), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        ArmorStand stand = EntityType.ARMOR_STAND.create(l);
        if (stand != null) {
            stand.moveTo(B.getX() + 0.5, B.getY() + 1, B.getZ() - 0.4, 0, 0);
            stand.setShowArms(true);
            stand.setItemSlot(EquipmentSlot.MAINHAND, toolWith(Items.IRON_PICKAXE, "wall_breaker"));
            stand.setItemSlot(EquipmentSlot.OFFHAND, toolWith(Items.DIAMOND_SHOVEL, "breakers_stair"));
            l.addFreshEntity(stand);
        }
        Item[] items = {Items.IRON_PICKAXE, Items.DIAMOND_SHOVEL, Items.GOLDEN_PICKAXE};
        String[] glyphs = {"wall_breaker", "vein_unravelling", "shoring_seal"};
        for (int i = 0; i < 3; i++) {
            ItemFrame frame = new ItemFrame(l, B.offset(2 + i % 2, 3 - i / 2, -1), Direction.SOUTH);
            frame.setItem(toolWith(items[i], glyphs[i]), false);
            l.addFreshEntity(frame);
        }
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.MAINHAND, toolWith(Items.IRON_PICKAXE, "wall_breaker"));
        }
    }

    // ---- a library page drawn on a surface, its ring left open until the film closes it -------------------------------

    private static Glyph page(GlyphLibrary.Recipe r, SurfacePlane plane, Pt c, double radius, Vec3 up) {
        var page = GlyphLibrary.draw(r, RandomSource.create(r.name().hashCode()), true, InkType.CONJURING);
        List<List<Pt>> st = GlyphLibrary.strokesOf(page);
        double k = radius / 0.85, rot = turn(plane, up);
        List<double[]> open = new ArrayList<>();
        for (List<Pt> s : st) open.add(place(s, c, k, rot));
        // the ring is the stroke lying out at the page's ring radius (not always the first one drawn)
        List<Pt> ring = st.get(0);
        double best = Double.MAX_VALUE;
        for (List<Pt> s : st) {
            double m = 0;
            for (Pt q : s) m += Math.abs(Math.hypot(q.x(), q.y()) - 0.85);
            m /= Math.max(1, s.size());
            if (s.size() > 8 && m < best) {
                best = m;
                ring = s;
            }
        }
        double a0 = Math.atan2(ring.get(ring.size() - 1).y(), ring.get(ring.size() - 1).x()), a1 = Math.atan2(ring.get(0).y(), ring.get(0).x());
        while (a1 <= a0) a1 += Math.PI * 2;
        List<Pt> close = new ArrayList<>();
        for (double a = a0 - 0.12; a <= a1 + 0.12; a += 0.04) close.add(new Pt(Math.cos(a) * 0.85, Math.sin(a) * 0.85));
        return new Glyph(plane, open, List.of(place(close, c, k, rot)));
    }

    private static double turn(SurfacePlane plane, Vec3 up) {
        Vec3 pu = plane.planeVector(1, 0), pv = plane.planeVector(0, 1);
        return Math.atan2(up.dot(pv) / pv.lengthSqr(), up.dot(pu) / pu.lengthSqr()) - Math.PI / 2;
    }

    private static double[] place(List<Pt> s, Pt c, double k, double rot) {
        double[] out = new double[s.size() * 2];
        for (int i = 0; i < s.size(); i++) {
            Pt p = s.get(i).rotate(rot).scale(k).plus(c);
            out[i * 2] = p.x();
            out[i * 2 + 1] = p.y();
        }
        return out;
    }
}
