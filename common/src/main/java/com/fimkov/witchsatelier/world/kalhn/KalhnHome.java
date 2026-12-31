package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The groups of things {@link KalhnFamily} makes the living rooms of: fires, tables, kitchens, corners to sit in, and what covers the
 * walls between them. Each looks for the best place there is by itself and leaves the room as it is where there is none.
 */
final class KalhnHome {
    /** The colours of a house: the rug, its border, the cloth beside the windows. */
    record Cloth(Block[] rug, Block[] edge, Block curtain) {}

    /** What a fireplace is built of. */
    record Stone(Block whole, Block stairs, Block wall) {}

    static final Block[] BROWN = {Blocks.BROWN_CARPET, Blocks.BROWN_WOOL}, GREEN = {Blocks.GREEN_CARPET, Blocks.GREEN_WOOL}, PALE = {Blocks.LIGHT_GRAY_CARPET, Blocks.LIGHT_GRAY_WOOL},
            RED = {Blocks.RED_CARPET, Blocks.RED_WOOL}, GRAY = {Blocks.GRAY_CARPET, Blocks.GRAY_WOOL}, CYAN = {Blocks.CYAN_CARPET, Blocks.CYAN_WOOL}, BLUE = {Blocks.BLUE_CARPET, Blocks.BLUE_WOOL}, WHITE = {Blocks.WHITE_CARPET, Blocks.WHITE_WOOL};
    private static final Cloth[] CLOTHS = {new Cloth(GREEN, BROWN, Blocks.GREEN_WALL_BANNER), new Cloth(RED, BROWN, Blocks.RED_WALL_BANNER), new Cloth(CYAN, GRAY, Blocks.CYAN_WALL_BANNER),
            new Cloth(PALE, BLUE, Blocks.BLUE_WALL_BANNER), new Cloth(BROWN, PALE, Blocks.BROWN_WALL_BANNER), new Cloth(WHITE, RED, Blocks.RED_WALL_BANNER), new Cloth(PALE, GREEN, Blocks.GREEN_WALL_BANNER)};
    private static final Stone[] STONES = {new Stone(Blocks.BRICKS, Blocks.BRICK_STAIRS, Blocks.BRICK_WALL), new Stone(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL),
            new Stone(Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_WALL), new Stone(Blocks.COBBLESTONE, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_WALL)};

    final KalhnRooms r;
    final Cloth cloth;
    final Stone stone;
    /** The seats, of another wood than the floor. */
    final Block seat;
    /** The wall across from the stair. */
    final int far;
    /** The middle of the room without the stair, and where the fire and the table have their places: in a large room each at an end of its own. */
    final double mi, mj, fi, fj, ti, tj;
    private Spot hearth;
    private final BooleanProperty[] slots = {BlockStateProperties.CHISELED_BOOKSHELF_SLOT_0_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_1_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_2_OCCUPIED,
            BlockStateProperties.CHISELED_BOOKSHELF_SLOT_3_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_4_OCCUPIED, BlockStateProperties.CHISELED_BOOKSHELF_SLOT_5_OCCUPIED};

    KalhnHome(KalhnRooms r) {
        this.r = r;
        cloth = r.one(CLOTHS);
        stone = r.one(STONES);
        BlockState floor = r.get(r.door, -1, 0);
        seat = floor.is(Blocks.OAK_PLANKS) ? r.one(Blocks.SPRUCE_STAIRS, Blocks.DARK_OAK_STAIRS) : floor.is(Blocks.SPRUCE_PLANKS) ? r.one(Blocks.OAK_STAIRS, Blocks.DARK_OAK_STAIRS) : r.one(Blocks.OAK_STAIRS, Blocks.SPRUCE_STAIRS);
        far = r.stair == 0 ? r.wide - 1 : 0;
        mi = (r.wide - 1 + (r.stair == 0 ? 1 : -1)) / 2.0;
        mj = (r.deep - 1) / 2.0;
        boolean end = r.deep > r.wide || !large() && r.chance(0.5);
        fi = end ? mi : far;
        fj = end ? r.deep - 1 : mj;
        ti = large() && !end ? mi + (r.stair - mi) * 0.35 : mi;
        tj = large() && end ? mj - r.deep * 0.17 : mj;
        // the lamp goes where the people sit, not where the middle of the house is
        for (int[] c : r.cells()) if (r.get(c[0], HEAD - 1, c[1]).getBlock() instanceof LanternBlock) r.put(c[0], HEAD - 1, c[1], AIR);
    }

    /** Whether there is much room, so that it takes two things to look at. */
    boolean large() { return r.wide * r.deep >= 60; }

    // ------------------------------------------------------------------------------------------------ where

    static double middle(Spot s, boolean i) { return i ? (s.i(0, 0) + s.i(s.wide - 1, s.deep - 1)) / 2.0 : (s.j(0, 0) + s.j(s.wide - 1, s.deep - 1)) / 2.0; }

    static double from(Spot s, double i, double j) { return Math.hypot(middle(s, true) - i, middle(s, false) - j); }

    static ToDoubleFunction<Spot> near(double i, double j) { return s -> from(s, i, j); }

    static ToDoubleFunction<Spot> near(Spot o) { return s -> from(s, middle(o, true), middle(o, false)); }

    /** 0 where the left or the right end stands in a corner of the room, else 1. */
    double corner(Spot s) { return cornered(s, 0) || cornered(s, s.wide - 1) ? 0 : 1; }

    boolean cornered(Spot s, int a) { int n = a == 0 ? -1 : 1; return !r.room(s.i(a + n, 0), s.j(a + n, 0)); }

    // ------------------------------------------------------------------------------------------------ small things

    /** A board as thin as a shelf is, in the upper half of its place. */
    static BlockState shelf(Direction into) { return Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, into); }

    static BlockState panel(Block of, Direction into) { return of.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, into); }

    static BlockState corbel(Block stairs, Direction full) { return stairs.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, full); }

    static BlockState jug(Direction to) { return Blocks.DECORATED_POT.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, to); }

    BlockState books(Direction to) {
        BlockState s = Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, to);
        for (BooleanProperty p : slots) s = s.setValue(p, r.chance(0.7));
        return s;
    }

    /** A chair or a piece of a settle whose back is toward {@code back}. */
    private BlockState seat(Direction back) { return seat.defaultBlockState().setValue(StairBlock.FACING, back); }

    /** Something small to stand on a shelf or a cupboard. */
    BlockState trinket() { return r.chance(0.45) ? candles(3 + r.r.nextInt(2)) : r.chance(0.3) ? r.vial() : r.plant(); }

    /** On this place of a group, if nothing is in the way there. */
    private static void add(Spot s, int a, int y, BlockState b) { if (b != null && s.free(a, y, 0) && !(y > 0 && y < 3 && s.glass(a) && b.isSolid())) s.put(a, y, 0, b); }

    /** A shelf over a group with things on it, not across a window. */
    void shelf(Spot s, int from, int to) {
        for (int a = from; a <= to; a++) if (!s.glass(a) && s.free(a, 2, 0)) {
            s.put(a, 2, 0, shelf(s.into()));
            if (s.free(a, 3, 0) && r.chance(0.75)) s.put(a, 3, 0, trinket());
        }
    }

    /** A lantern on a chain over this place. */
    void lamp(int i, int j) {
        if (!r.free(i, 2, j) || foot(i, j)) return;
        r.put(i, 3, j, Blocks.CHAIN);
        r.put(i, 2, j, KalhnRooms.lamp());
    }

    /** The foot of the stair and what is over its steps, where there has to be room for a hat. */
    private boolean foot(int i, int j) { return i == r.side() && j == r.first || i == r.stair && j <= r.first + HEAD; }

    /** Tables that touch become one. */
    void join() {
        for (Block b : new Block[]{ModBlocks.HOUSE_TABLE.get(), ModBlocks.ATELIER_TABLE.get()}) for (int[] c : r.cells()) {
            if (!r.get(c[0], 0, c[1]).is(b)) continue;
            BlockState t = b.defaultBlockState();
            for (int[] s : STEPS) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(r.way(s[0], s[1])), r.room(c[0] + s[0], c[1] + s[1]) && r.get(c[0] + s[0], 0, c[1] + s[1]).is(b));
            r.put(c[0], 0, c[1], t);
        }
    }

    // ------------------------------------------------------------------------------------------------ fires

    /** An open fire three wide under a hood of stone up to the ceiling; with {@code pot} a cauldron hangs over it. */
    Spot fire(boolean pot, ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 1, 2, Wall.BLANK, worse);
        if (s == null) s = r.spot(3, 1, 1, Wall.BLANK, worse);
        if (s == null) return null;
        fire(s, 0, pot);
        hearth = s;
        for (int b = 1; b < 3; b++) if (r.room(s.i(1, b), s.j(1, b))) r.keep(s.i(1, b), s.j(1, b));
        return s;
    }

    private void fire(Spot s, int a0, boolean pot) {
        for (int a = 0; a < 3; a += 2) {
            for (int y = 0; y < 2; y++) s.put(a0 + a, y, 0, stone.whole);
            s.put(a0 + a, 2, 0, pot ? corbel(stone.stairs, s.right(a - 1)) : stone.whole.defaultBlockState());
            // a hood that narrows towards the ceiling, or a breast as wide as the fire
            s.put(a0 + a, 3, 0, pot ? stone.whole.defaultBlockState() : stone.stairs.defaultBlockState().setValue(StairBlock.FACING, s.right(1 - a)));
        }
        s.put(a0 + 1, 0, 0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, s.into()));
        if (pot) s.put(a0 + 1, 1, 0, water(3));
        s.put(a0 + 1, 2, 0, pot ? Blocks.CHAIN.defaultBlockState() : corbel(stone.stairs, s.into().getOpposite()));
        s.put(a0 + 1, 3, 0, stone.whole);
        for (int a = 0; a < 3; a++) for (int b = 0; b < 2; b++) s.put(a0 + a, -1, b, stone.whole);
    }

    /** A fire with a settle on either hand, where one sits right by it, and a lamp of candles on the backs. */
    Spot inglenook(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(5, 2, 1, Wall.BLANK, worse);
        if (s == null) return null;
        fire(s, 1, false);
        for (int a = 0; a < 5; a += 4) for (int b = 0; b < 2; b++) s.put(a, 0, b, seat(s.right(a - 2)));
        for (int a = 0; a < 5; a += 4) { s.put(a, 1, 0, panel(Blocks.SPRUCE_TRAPDOOR, s.into())); s.put(a, 2, 0, shelf(s.into())); if (s.free(a, 3, 0)) s.put(a, 3, 0, a == 0 ? candles(3) : r.plant()); }
        for (int a = 1; a < 4; a++) r.keep(s.i(a, 1), s.j(a, 1));
        rug(cloth.edge, Math.min(s.i(1, 2), s.i(3, 3)), Math.min(s.j(1, 2), s.j(3, 3)), Math.max(s.i(1, 2), s.i(3, 3)), Math.max(s.j(1, 2), s.j(3, 3)));
        s.ahead(1);
        return s;
    }

    /** An oven of masonry two deep, its mouth to the room, warm shelves on its shoulders. */
    Spot oven(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 2, 1, Wall.BLANK, worse);
        if (s == null) return null;
        for (int a = 0; a < 3; a++) {
            for (int b = 0; b < 2; b++) { s.put(a, 0, b, stone.whole); s.put(a, -1, b, stone.whole); }
            s.put(a, 1, 0, stone.whole);
            s.put(a, 1, 1, stone.stairs.defaultBlockState().setValue(StairBlock.FACING, a == 0 ? s.right(1) : a == 2 ? s.right(-1) : s.into().getOpposite()));
            s.put(a, -1, 2, stone.whole);
        }
        s.put(1, 0, 1, lit(Blocks.FURNACE, s.into()));
        s.put(1, 1, 1, stone.whole);
        s.put(1, 2, 0, stone.whole);
        s.put(1, 3, 0, stone.whole);
        s.put(1, 2, 1, stone.stairs.defaultBlockState().setValue(StairBlock.FACING, s.into().getOpposite()));
        s.put(0, 2, 0, jug(s.into()));
        s.put(2, 2, 0, candles(3));
        s.ahead(1);
        hearth = s;
        return s;
    }

    /** A small iron stove with its pipe, wood beside it. */
    Spot stove(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(2, 1, 1, Wall.BLANK, worse);
        if (s == null) return null;
        int a = r.r.nextInt(2);
        s.put(a, 0, 0, lit(Blocks.BLAST_FURNACE, s.into()));
        for (int y = 1; y < HEAD; y++) s.put(a, y, 0, stone.wall);
        s.put(a, -1, 0, stone.whole);
        s.put(a, -1, 1, stone.whole);
        s.put(1 - a, 0, 0, lying(Blocks.SPRUCE_LOG, s.into()));
        s.put(1 - a, 1, 0, lying(Blocks.STRIPPED_SPRUCE_LOG, s.into()));
        s.ahead(1);
        return s;
    }

    /** Where hardly any of the floor has a rug on it, one more on the largest open piece of it, near the fire if that can be. */
    void mat() {
        int laid = 0;
        for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).getBlock() instanceof CarpetBlock) laid++;
        if (laid > r.wide * r.deep / 8) return;
        int[] best = null;
        double most = 0;
        for (int[] c : r.cells()) for (int w = 2; w < 5; w++) for (int d = 2; d < 5; d++) {
            if (w * d < 6 || w * d > 12) continue;
            boolean ok = true;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = i > 0 && i < r.wide - 1 && j > 0 && j < r.deep && r.free(i, 0, j) && !r.get(i, -1, j).is(stone.whole);
            // clear of the other rugs, or the two run into one
            for (int i = c[0] - 1; i <= c[0] + w && ok; i++) for (int j = c[1] - 1; j <= c[1] + d && ok; j++) ok = !(r.get(i, 0, j).getBlock() instanceof CarpetBlock);
            double v = w * d - (hearth == null ? 0 : 0.7 * Math.hypot(c[0] + (w - 1) / 2.0 - middle(hearth, true), c[1] + (d - 1) / 2.0 - middle(hearth, false)));
            if (ok && v > most) { most = v; best = new int[]{c[0], c[1], c[0] + w - 1, c[1] + d - 1}; }
        }
        if (best != null) rug(cloth.edge, best[0], best[1], best[2], best[3]);
    }

    /** Wood for the fire, stacked beside it. */
    void wood(Spot fire) {
        Spot s = r.spot(1, 1, 0, Wall.BLANK, near(fire));
        if (s == null || from(s, middle(fire, true), middle(fire, false)) > 3.3) return;
        for (int y = 0; y < 2; y++) s.put(0, y, 0, lying(r.chance(0.6) ? Blocks.SPRUCE_LOG : Blocks.STRIPPED_SPRUCE_LOG, s.into()));
    }

    /** Chairs on either hand of the fire, so many of them, a rug between them and a small table with a cup beside one. */
    void fireside(Spot fire, int chairs) {
        if (fire == null) return;
        int n = 0, mid = fire.wide / 2, b = fire.deep + 1;
        int[][] at = {{mid - 1, b}, {mid + 1, b}, {mid, b + 1}, {mid - 1, b + 1}, {mid + 1, b + 1}};
        List<int[]> sat = new ArrayList<>();
        for (int[] c : at) {
            int i = fire.i(c[0], c[1]), j = fire.j(c[0], c[1]);
            if (n >= chairs || !r.fits(new int[]{i, j})) continue;
            r.put(i, 0, j, n > 1 ? stool() : seat(large() && c[0] != mid ? fire.right(c[0] - mid) : fire.into()));
            sat.add(c);
            n++;
        }
        if (large()) for (int[] c : sat) {
            int i = fire.i(c[0], c[1] + 1), j = fire.j(c[0], c[1] + 1);
            if (c[0] == mid || !r.fits(new int[]{i, j})) continue;
            r.put(i, 0, j, ModBlocks.HOUSE_TABLE.get());
            r.put(i, 1, j, sat.indexOf(c) == 0 ? candles(4) : r.vial());
            break;
        }
        rug(cloth.edge, Math.min(fire.i(mid - 1, b), fire.i(mid + 1, b + 1)), Math.min(fire.j(mid - 1, b), fire.j(mid + 1, b + 1)), Math.max(fire.i(mid - 1, b), fire.i(mid + 1, b + 1)), Math.max(fire.j(mid - 1, b), fire.j(mid + 1, b + 1)));
    }

    // ------------------------------------------------------------------------------------------------ tables

    enum Seats { CHAIRS, BENCHES, STOOLS }

    /**
     * A table with seats along both sides, as near as can be to that place, with a lamp over it and a rug under it; shorter than
     * {@code len} where the room is. {@code on} is what stands on it, counted along it. Answers with its corners, or null.
     */
    int[] table(int len, int broad, Seats seats, double ci, double cj, boolean rug, IntFunction<BlockState> on) {
        for (int l = len; l > 0; l--) for (int w = Math.min(l, broad); w > 0; w--) {
            int[] best = null;
            double least = 99;
            for (int[] c : r.cells()) for (int turn = 0; turn < 2; turn++) {
                int di = turn == 0 ? l : w, dj = turn == 0 ? w : l;
                double d = Math.hypot(c[0] + (di - 1) / 2.0 - ci, c[1] + (dj - 1) / 2.0 - cj) + (turn == 0 == r.wide >= r.deep ? 0 : 0.4);
                if (d >= least) continue;
                List<int[]> all = new ArrayList<>();
                // with the seats, and one free row for the feet of those who go by behind them where that is to be had
                for (int i = c[0] - (turn == 0 ? 0 : 1); i < c[0] + di + (turn == 0 ? 0 : 1); i++) for (int j = c[1] - (turn == 0 ? 1 : 0); j < c[1] + dj + (turn == 0 ? 1 : 0); j++) all.add(new int[]{i, j});
                if (!r.fits(all.toArray(new int[0][]))) continue;
                least = d;
                best = new int[]{c[0], c[1], c[0] + di - 1, c[1] + dj - 1, turn};
            }
            if (best == null) continue;
            int n = 0;
            for (int i = best[0]; i <= best[2]; i++) for (int j = best[1]; j <= best[3]; j++) { r.put(i, 0, j, ModBlocks.HOUSE_TABLE.get()); BlockState o = on.apply(n++); if (o != null) r.put(i, 1, j, o); }
            for (int k = 0; k < l; k++) for (int s = 0; s < 2; s++) {
                int i = best[4] == 0 ? best[0] + k : s == 0 ? best[0] - 1 : best[2] + 1, j = best[4] == 0 ? s == 0 ? best[1] - 1 : best[3] + 1 : best[1] + k;
                Direction back = best[4] == 0 ? r.way(0, s == 0 ? -1 : 1) : r.way(s == 0 ? -1 : 1, 0);
                r.put(i, 0, j, seats == Seats.BENCHES ? Blocks.SPRUCE_SLAB.defaultBlockState() : seats == Seats.STOOLS || (k + s) % 3 == 2 ? stool() : seat(back));
            }
            join();
            lamp((best[0] + best[2]) / 2, (best[1] + best[3]) / 2);
            if (rug) rug(best[0] - 1, best[1] - 1, best[2] + 1, best[3] + 1);
            return best;
        }
        return null;
    }

    /** A bench round a corner of the room with a table before it. */
    boolean nook(double ci, double cj) {
        int[] best = null;
        double least = 99;
        for (int ei = 0; ei < 2; ei++) for (int ej = 0; ej < 2; ej++) {
            int i = ei * (r.wide - 1), j = ej * (r.deep - 1), di = 1 - 2 * ei, dj = 1 - 2 * ej;
            double d = Math.hypot(i - ci, j - cj);
            List<int[]> all = new ArrayList<>();
            for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) all.add(new int[]{i + a * di, j + b * dj});
            if (d >= least || !r.fits(all.toArray(new int[0][]))) continue;
            least = d;
            best = new int[]{i, j, di, dj};
        }
        if (best == null) return false;
        int i = best[0], j = best[1], di = best[2], dj = best[3];
        for (int a = 0; a < 3; a++) {
            r.put(i + a * di, 0, j, seat(r.way(0, -dj)));
            if (a > 0) r.put(i, 0, j + a * dj, seat(r.way(-di, 0)));
        }
        for (int a = 1; a < 3; a++) for (int b = 1; b < 3; b++) r.put(i + a * di, 0, j + b * dj, ModBlocks.HOUSE_TABLE.get());
        join();
        r.put(i + di, 1, j + dj, candles(3));
        r.put(i + 2 * di, 1, j + dj, Blocks.FLOWER_POT);
        r.put(i + di, 1, j + 2 * dj, r.plant());
        lamp(i + 2 * di, j + 2 * dj);
        for (int[] c : new int[][]{{i + 3 * di, j + 2 * dj}, {i + 2 * di, j + 3 * dj}}) if (r.fits(c)) r.put(c[0], 0, c[1], stool());
        rug(i + di, j + dj, i + 3 * di, j + 3 * dj);
        // boards behind the backs
        for (int a = 0; a < 3; a++) for (int k = 0; k < 2; k++) {
            int p = k == 0 ? i + a * di : i, q = k == 0 ? j : j + a * dj;
            Direction into = k == 0 ? r.way(0, dj) : r.way(di, 0);
            if (!r.glass(p, q) && r.free(p, 1, q)) r.put(p, 1, q, panel(Blocks.SPRUCE_TRAPDOOR, into));
        }
        return true;
    }

    /** A rug from here to there with a border, but not under what stands along the walls, nor on the stones before the fire. */
    void rug(int i0, int j0, int i1, int j1) { rug(cloth.rug, i0, j0, i1, j1); }

    private void rug(Block[] of, int i0, int j0, int i1, int j1) {
        int a0 = Math.max(i0, r.stair == 0 ? 1 : 0), a1 = Math.min(i1, r.wide - (r.stair == 0 ? 1 : 2)), b0 = Math.max(j0, 1), b1 = Math.min(j1, r.deep - 1);
        for (int i = a0; i <= a1; i++) for (int j = b0; j <= b1; j++) {
            BlockState under = r.get(i, -1, j);
            if (under.is(stone.whole) || under.is(Blocks.STONE_BRICKS)) continue;
            boolean edge = Math.min(a1 - a0, b1 - b0) >= 4 && (i == a0 || i == a1 || j == b0 || j == b1);
            if (r.get(i, 0, j).getBlock() instanceof CarpetBlock) continue;
            r.rug(edge ? cloth.edge : of, i, j, i, j);
        }
    }

    // ------------------------------------------------------------------------------------------------ along the walls

    /** Where one cooks: a cask, the basin, a board to cut on and a stove, under a shelf with pots. */
    Spot kitchen(int most, ToDoubleFunction<Spot> worse) {
        Spot s = null;
        for (int w = most; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.ANY, worse);
        if (s == null) return null;
        boolean turn = r.chance(0.5);
        for (int n = 0; n < s.wide; n++) {
            int a = turn ? s.wide - 1 - n : n;
            switch (n) {
                case 0 -> { s.put(a, 0, 0, water(3)); }
                case 1 -> { s.put(a, 0, 0, s.wide > 3 ? Blocks.CRAFTING_TABLE : ModBlocks.HOUSE_TABLE.get()); add(s, a, 1, r.chance(0.5) ? candles(3) : Blocks.FLOWER_POT.defaultBlockState()); }
                case 2 -> { s.put(a, 0, 0, lit(Blocks.SMOKER, s.into())); }
                case 3 -> { s.put(a, 0, 0, barrel(s.into())); add(s, a, 1, r.plant()); }
                default -> { s.put(a, 0, 0, barrel(Direction.UP)); add(s, a, 1, candles(3)); }
            }
        }
        shelf(s, 0, s.wide - 1);
        s.ahead(1);
        return s;
    }

    /** A cupboard for the plates: drawers below, a board with cups and jugs, and over it a shelf. */
    Spot dresser(int most, ToDoubleFunction<Spot> worse) {
        Spot s = null;
        for (int w = most; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.BLANK, worse);
        if (s == null) return null;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, a % 2 == 1 && s.wide > 2 ? facing(Blocks.CHEST, s.into()) : barrel(s.into()));
            if (a % 2 == 0 || s.wide < 3) s.put(a, 1, 0, a == 0 ? r.chance(0.4) ? jug(s.into()) : candles(4) : r.plant());
        }
        shelf(s, 0, s.wide - 1);
        return s;
    }

    /** A wall of books so high, with an end that is lower and has a light on it. */
    Spot library(int most, int high, ToDoubleFunction<Spot> worse) {
        Spot s = null;
        for (int w = most; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.BLANK, worse);
        if (s == null) return null;
        int low = cornered(s, 0) ? s.wide - 1 : 0;
        for (int a = 0; a < s.wide; a++) {
            int h = a == low ? Math.min(high, 1 + r.r.nextInt(2)) : high;
            for (int y = 0; y < h; y++) s.put(a, y, 0, (a + y) % 3 == 0 ? books(s.into()) : Blocks.BOOKSHELF.defaultBlockState());
            if (s.free(a, h, 0) && (a == low || r.chance(0.5))) s.put(a, h, 0, a == low ? candles(3) : trinket());
        }
        return s;
    }

    /** A bench under a window with curtains beside it. */
    boolean windowseat(ToDoubleFunction<Spot> worse) {
        for (int w = 3; w > 1; w--) {
            Spot s = r.spot(w, 1, 1, Wall.ANY, q -> { int g = 0; for (int a = 0; a < q.wide; a++) if (q.glass(a)) g++; return (g == 0 ? 50 : 0) + (q.glass(q.wide / 2) ? 0 : 5) + worse.applyAsDouble(q); });
            if (s == null || !s.glass(0) && !s.glass(1) && !s.glass(w - 1)) continue;
            for (int a = 0; a < w; a++) s.put(a, 0, 0, seat(s.into().getOpposite()));
            s.ahead(1);
            return true;
        }
        return false;
    }

    /** A chair to read in, in a corner, with a light at the elbow and something to put the feet on. */
    boolean reading(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(2, 2, 0, Wall.ANY, q -> 9 * corner(q) + worse.applyAsDouble(q));
        if (s == null) return false;
        int a = cornered(s, 0) ? 0 : 1;
        s.put(a, 0, 0, barrel(Direction.UP));
        s.put(a, 1, 0, candles(3));
        s.put(1 - a, 0, 0, seat(s.into().getOpposite()));
        s.put(1 - a, 0, 1, stool());
        r.keep(s.i(a, 1), s.j(a, 1));
        if (!s.glass(a) && s.free(a, 2, 0)) shelf(s, a, a);
        return true;
    }

    /** A table to write at with a stool before it, under a window if there is one to be had. */
    boolean desk(ToDoubleFunction<Spot> worse, boolean ink) {
        Spot s = r.spot(3, 2, 0, Wall.ANY, q -> (q.glass(1) ? 0 : 6) + worse.applyAsDouble(q));
        if (s == null) return false;
        s.put(0, 0, 0, barrel(s.into()));
        s.put(1, 0, 0, shelf(s.into()));
        s.put(2, 0, 0, barrel(s.into()));
        s.put(1, 0, 1, stool());
        s.put(0, 1, 0, candles(2));
        s.put(1, 1, 0, ink ? inkwell() : Blocks.FLOWER_POT.defaultBlockState());
        s.put(2, 1, 0, ink ? r.vial() : r.plant());
        r.keep(s.i(0, 1), s.j(0, 1));
        r.keep(s.i(2, 1), s.j(2, 1));
        for (int a = 0; a < 3; a++) if (!s.glass(a)) shelf(s, a, a);
        return true;
    }

    /** Where the children play: their boxes under a slate, a low table with stools, a rug of their own. */
    boolean children(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 3, 0, Wall.BLANK, worse);
        if (s == null) {
            s = r.spot(2, 1, 1, Wall.ANY, worse);
            if (s == null) return false;
            s.put(0, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
            s.put(1, 0, 0, stool());
            s.ahead(1);
            return true;
        }
        s.put(0, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(1, 0, 0, barrel(Direction.UP));
        s.put(1, 1, 0, r.hat());
        s.put(2, 0, 0, facing(ModBlocks.TOY_BOX.get(), s.into()));
        s.put(1, 0, 2, ModBlocks.ATELIER_TABLE.get());
        s.put(0, 0, 2, stool());
        s.put(2, 0, 2, stool());
        for (int a = 0; a < 3; a++) r.keep(s.i(a, 1), s.j(a, 1));
        rug(Math.min(s.i(0, 1), s.i(2, 2)), Math.min(s.j(0, 1), s.j(2, 2)), Math.max(s.i(0, 1), s.i(2, 2)), Math.max(s.j(0, 1), s.j(2, 2)));
        return true;
    }

    /** The slate the children draw on, two wide. */
    void slate(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(2, 1, 1, Wall.BLANK, worse);
        if (s == null) return;
        for (int a = 0; a < 2; a++) {
            s.put(a, 0, 0, a == 0 ? barrel(s.into()) : facing(ModBlocks.TOY_BOX.get(), s.into()));
            s.put(a, 1, 0, slate(s, a));
        }
    }

    private static BlockState slate(Spot s, int a) { return facing(ModBlocks.SLATE_BOARD.get(), s.into()).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.LEFT, a > 0).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.RIGHT, a < 1); }

    /** Looms side by side with stools before them, and the finished cloth folded on a chest. */
    boolean looms(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 2, 0, Wall.ANY, worse);
        if (s == null) return false;
        for (int a = 0; a < 2; a++) { s.put(a, 0, 0, facing(Blocks.LOOM, s.into())); s.put(a, 0, 1, stool()); }
        s.put(2, 0, 0, barrel(Direction.UP));
        s.put(2, 1, 0, cloth.rug[0]);
        if (!s.glass(2)) shelf(s, 2, 2);
        r.keep(s.i(2, 1), s.j(2, 1));
        return true;
    }

    /** A rack with cloths laid over it to dry, and the tub they were washed in. */
    boolean washing(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 1, 1, Wall.ANY, worse);
        if (s == null) return false;
        s.put(0, 0, 0, water(3));
        for (int a = 1; a < 3; a++) {
            BlockState f = Blocks.SPRUCE_FENCE.defaultBlockState().setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(s.right(a == 1 ? 1 : -1)), true);
            s.put(a, 0, 0, f);
            s.put(a, 1, 0, a == 1 ? Blocks.WHITE_CARPET : cloth.rug[0]);
        }
        s.ahead(1);
        return true;
    }

    /** The hats of the house on their stand beside the door. */
    void hats(int most) {
        Spot s = null;
        for (int w = most; w > 0 && s == null; w--) s = r.spot(w, 1, 1, Wall.BLANK, Spot::fromDoor);
        if (s == null || s.fromDoor() > 4.5) return;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, s.wide > 1 ? barrel(s.into()) : Blocks.SPRUCE_FENCE.defaultBlockState());
            s.put(a, 1, 0, r.hat());
        }
    }

    /** Herbs in pots and tubs at the light. */
    boolean plants(int most, ToDoubleFunction<Spot> worse) {
        Spot s = null;
        for (int w = most; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.ANY, q -> (q.glass(q.wide / 2) ? 0 : 6) + worse.applyAsDouble(q));
        if (s == null) return false;
        for (int a = 0; a < s.wide; a++) {
            boolean tub = a % 2 == 1;
            s.put(a, 0, 0, tub ? Blocks.MOSS_BLOCK.defaultBlockState() : shelf(s.into()));
            s.put(a, 1, 0, tub ? r.one(Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN).defaultBlockState() : r.plant());
        }
        return true;
    }

    /** A half wall of shelves out into the room between the fire and the table, with a post at its end that carries the beam. */
    void screen() {
        Spot s = r.spot(1, 3, 0, Wall.BLANK, q -> (corner(q) == 0 || r.glass(q.i(0, 1), q.j(0, 1)) || r.glass(q.i(0, 2), q.j(0, 2)) ? 50 : 0) + from(q, (fi + ti) / 2, (fj + tj) / 2));
        if (s == null || corner(s) == 0 || r.glass(s.i(0, 1), s.j(0, 1)) || r.glass(s.i(0, 2), s.j(0, 2)) || from(s, (fi + ti) / 2, (fj + tj) / 2) > 4) return;
        for (int b = 0; b < 2; b++) {
            s.put(0, 0, b, books(s.right(1)));
            s.put(0, 1, b, b == 0 ? jug(s.right(1)) : r.plant());
        }
        for (int y = 0; y < HEAD; y++) s.put(0, y, 2, Blocks.STRIPPED_SPRUCE_LOG);
    }

    // ------------------------------------------------------------------------------------------------ what covers the walls

    /** Cloth beside the windows, where nothing stands before the wall. */
    void curtains() {
        for (int[] c : r.cells()) for (int[] o : STEPS) {
            if (r.room(c[0] - o[0], c[1] - o[1]) || pane(c[0] - o[0], c[1] - o[1])) continue;
            boolean by = false;
            for (int s = -1; s <= 1; s += 2) by |= pane(c[0] - o[0] + s * o[1], c[1] - o[1] + s * o[0]);
            if (!by || foot(c[0], c[1]) || !r.free(c[0], 1, c[1]) || !r.free(c[0], 2, c[1]) || r.storey() == 0 && c[1] == 0 && Math.abs(c[0] - r.door) < 2) continue;
            r.put(c[0], 2, c[1], cloth.curtain.defaultBlockState().setValue(WallBannerBlock.FACING, r.way(o[0], o[1])));
        }
    }

    private boolean pane(int i, int j) { return r.get(i, 1, j).getBlock() instanceof IronBarsBlock; }

    /** Boards along the foot of the walls wherever nothing else stands, {@code high} of them one over the other, and something in the corners. */
    void panels(Block of, int high) {
        for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            if (o == null || c[1] == 0 && Math.abs(c[0] - r.door) < 2 || !r.fits(c)) continue;
            Direction into = r.way(o[0], o[1]);
            if ((c[0] == 0 || c[0] == r.wide - 1) && (c[1] == 0 || c[1] == r.deep - 1)) {
                if (r.chance(0.5)) r.put(c[0], 0, c[1], jug(into)); else { r.put(c[0], 0, c[1], barrel(Direction.UP)); r.put(c[0], 1, c[1], r.pot()); }
                continue;
            }
            for (int y = 0; y < high; y++) if (r.free(c[0], y, c[1]) && !(y > 0 && r.glass(c[0], c[1])) || y == 0) r.put(c[0], y, c[1], panel(of, into));
        }
    }

    /** Shelves and hangings by turns on the long bare pieces of a wall, over what stands at its foot. */
    void hang() {
        int n = r.r.nextInt(2);
        for (int side = 0; side < 4; side++) {
            int len = side < 2 ? r.deep : r.wide, from = 0;
            for (int t = 0; t <= len; t++) {
                int i = side == 0 ? 0 : side == 1 ? r.wide - 1 : t, j = side == 2 ? 0 : side == 3 ? r.deep - 1 : t;
                if (t < len && r.free(i, 1, j) && r.free(i, 2, j) && !r.glass(i, j) && !foot(i, j) && !(j == 0 && Math.abs(i - r.door) < 2) && !(r.get(i, 0, j).getBlock() instanceof StairBlock)) continue;
                int w = t - from, parts = w > 6 ? 2 : w > 1 ? 1 : 0;
                for (int k = 0; k < parts; k++) hang(side, from + k * w / parts, w / parts, n++ % 2 == 0);
                from = t + 1;
            }
        }
    }

    /** One of them in the middle of the {@code w} places of this wall that begin there. */
    private void hang(int side, int from, int w, boolean cloths) {
        Direction into = side == 0 ? r.way(1, 0) : side == 1 ? r.way(-1, 0) : side == 2 ? r.way(0, 1) : r.way(0, -1);
        // only cloth hangs where one walks
        for (int t = from; t < from + w; t++) cloths |= r.clear(side == 0 ? 0 : side == 1 ? r.wide - 1 : t, side == 2 ? 0 : side == 3 ? r.deep - 1 : t);
        int many = w > 3 && !cloths ? 3 : 2;
        for (int k = 0; k < many; k++) {
            int t = from + (w - many) / 2 + k, i = side == 0 ? 0 : side == 1 ? r.wide - 1 : t, j = side == 2 ? 0 : side == 3 ? r.deep - 1 : t;
            r.put(i, 2, j, cloths ? cloth.curtain.defaultBlockState().setValue(WallBannerBlock.FACING, into) : shelf(into));
            if (!cloths && r.free(i, 3, j)) r.put(i, 3, j, k == 0 ? candles(4) : trinket());
        }
    }

    /** A lantern where there are places far from a light: on a piece of furniture if one is near, or else under the ceiling, well apart from the others. */
    void light() {
        for (int n = 0; n < 6; n++) {
            List<int[]> lights = new ArrayList<>(), lamps = new ArrayList<>(), dark = new ArrayList<>();
            for (int[] c : r.cells()) for (int y = 0; y < HEAD; y++) if (r.get(c[0], y, c[1]).getLightEmission() > 13) (y > 1 ? lamps : lights).add(c);
            lights.addAll(lamps);
            for (int[] c : r.cells()) if (r.clear(c[0], c[1]) && far(c, lights) > 3) dark.add(c);
            if (dark.size() < 3 && !lights.isEmpty()) return;
            int[] best = null;
            double most = 0;
            for (int[] c : r.cells()) {
                boolean on = r.get(c[0], 0, c[1]).is(Blocks.BARREL) && (r.free(c[0], 1, c[1]) || r.get(c[0], 1, c[1]).getBlock() instanceof FlowerPotBlock) && c[0] != r.stair;
                if (!on && (!r.free(c[0], HEAD - 1, c[1]) || !r.free(c[0], HEAD - 2, c[1]) || r.get(c[0], HEAD, c[1]).isAir() || foot(c[0], c[1]) || r.wall(c[0], c[1]) != null || far(c, lamps) < 4)) continue;
                double v = on ? 2.5 : 0;
                for (int[] q : dark) if (far(q, List.of(c)) <= 3) v++;
                if (v > most) { most = v; best = new int[]{c[0], c[1], on ? 1 : HEAD - 1}; }
            }
            if (best == null) return;
            r.put(best[0], best[2], best[1], best[2] == 1 ? Blocks.LANTERN.defaultBlockState() : KalhnRooms.lamp());
        }
    }

    private static int far(int[] c, List<int[]> from) { return from.stream().mapToInt(l -> Math.abs(l[0] - c[0]) + Math.abs(l[1] - c[1])).min().orElse(99); }

    /** Whether more than half of the floor is still bare. */
    boolean empty() { int n = 0; for (int[] c : r.cells()) if (r.clear(c[0], c[1])) n++; return n > r.wide * r.deep * 0.5; }
}
