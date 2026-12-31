package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;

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
    /** The colours of a house: the rug, a tone near it for borders and a second rug, the cloth beside the windows. */
    record Cloth(Block[] rug, Block[] edge, Block curtain) {}

    private static final Cloth[] CLOTHS = {new Cloth(GREEN, BROWN, Blocks.GREEN_WALL_BANNER), new Cloth(RED, BROWN, Blocks.RED_WALL_BANNER), new Cloth(CYAN, GRAY, Blocks.CYAN_WALL_BANNER),
            new Cloth(BLUE, GRAY, Blocks.BLUE_WALL_BANNER), new Cloth(BROWN, GRAY, Blocks.BROWN_WALL_BANNER), new Cloth(PALE, GRAY, Blocks.RED_WALL_BANNER), new Cloth(GRAY, PALE, Blocks.GREEN_WALL_BANNER)};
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
    /** What there is in the room already, so that there are not two of it: a small table by the fire, a loom. */
    private boolean tea, loom;
    /** How many tables one sits at: two are enough for any room, and one for a small one. */
    private int tables;
    /** Whether a pot hangs in the hearth, so that one cooks there. */
    private boolean pot;
    /** Where the groups would like a rug: corners, see {@link #rugs}. */
    private final List<int[]> mats = new ArrayList<>();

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
        // in a small room the way from the door to the stair stays open
        if (small()) for (int i = Math.min(r.door, r.side()); i <= Math.max(r.door, r.side()); i++) r.keep(i, 1);
    }

    /** Whether there is much room, so that it takes two things to look at. */
    boolean large() { return r.wide * r.deep >= 60; }

    /** Whether there is so little that every group has to be a small one. */
    boolean small() { return r.wide * r.deep <= 42; }

    // ------------------------------------------------------------------------------------------------ where

    static double middle(Spot s, boolean i) { return i ? (s.i(0, 0) + s.i(s.wide - 1, s.deep - 1)) / 2.0 : (s.j(0, 0) + s.j(s.wide - 1, s.deep - 1)) / 2.0; }

    static double from(Spot s, double i, double j) { return Math.hypot(middle(s, true) - i, middle(s, false) - j); }

    static ToDoubleFunction<Spot> near(double i, double j) { return s -> from(s, i, j); }

    static ToDoubleFunction<Spot> near(Spot o) { return s -> from(s, middle(o, true), middle(o, false)); }

    /** 0 where the left or the right end stands in a corner of the room, else 1. */
    double corner(Spot s) { return cornered(s, 0) || cornered(s, s.wide - 1) ? 0 : 1; }

    boolean cornered(Spot s, int a) { int n = a == 0 ? -1 : 1; return !r.room(s.i(a + n, 0), s.j(a + n, 0)); }

    /** Whether nobody sits right beside this place, nor stands a table there. */
    private boolean apart(int i, int j) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (r.room(i + a, j + b) && seated(i + a, j + b)) return false;
        return true;
    }

    /** Tables and seats in the room: what a rug goes on under. */
    private boolean seated(int i, int j) {
        BlockState s = r.get(i, 0, j);
        return i != r.stair && (s.is(ModBlocks.HOUSE_TABLE.get()) || s.is(ModBlocks.ATELIER_TABLE.get()) || s.is(ModBlocks.STOOL.get()) || s.getBlock() instanceof StairBlock || s.getBlock() instanceof SlabBlock);
    }

    // ------------------------------------------------------------------------------------------------ small things

    /** A chair or a piece of a settle whose back is toward {@code back}. */
    private BlockState seat(Direction back) { return seat.defaultBlockState().setValue(StairBlock.FACING, back); }

    /** Something small to stand on a shelf or a cupboard. */
    BlockState trinket() { return r.chance(0.3) ? candles(3 + r.r.nextInt(2)) : r.chance(0.3) ? r.vial() : r.chance(0.2) ? inkwell() : r.chance(0.15) ? Blocks.FLOWER_POT.defaultBlockState() : r.plant(); }

    /** On this place of a group, if nothing is in the way there. */
    private static void add(Spot s, int a, int y, BlockState b) { if (b != null && s.free(a, y, 0) && !(y > 0 && y < 3 && s.glass(a) && b.isSolid())) s.put(a, y, 0, b); }

    /** A shelf over a group with things on it, not across a window. */
    void shelf(Spot s, int from, int to) { shelf(s, from, to, s.into()); }

    /** Every part of it has something on it: a beam that runs along right over it makes room, and none is put where one ends. */
    private void shelf(Spot s, int from, int to, Direction into) {
        for (int a = from; a <= to; a++) if (!s.glass(a) && s.free(a, 2, 0) && room(s.i(a, 0), s.j(a, 0), into)) {
            s.put(a, 2, 0, ledge(into));
            s.put(a, 3, 0, trinket());
        }
    }

    /** Whether there is room right under the ceiling of this place at a wall; a beam that lies along the wall is taken away for it. */
    private boolean room(int i, int j, Direction into) {
        if (!headed(i, j, into)) return false;
        r.put(i, 3, j, AIR);
        return true;
    }

    private boolean headed(int i, int j, Direction into) { return r.free(i, 3, j) || (into == r.way(0, 1) || into == r.way(0, -1)) && j % 3 == 1 && r.get(i, 3, j).is(Blocks.DARK_OAK_SLAB); }

    /** A lantern on a chain over this place. */
    void lamp(int i, int j) {
        if (!r.free(i, 2, j) || r.steps(i, j)) return;
        r.put(i, 3, j, Blocks.CHAIN);
        r.put(i, 2, j, KalhnRooms.lamp());
    }

    // ------------------------------------------------------------------------------------------------ fires

    /**
     * A fireplace three wide. With {@code pot} it is a range: the fire is behind the door of a furnace and a cauldron stands on it under the flue. Without, it is an open
     * fire at the wall under a hood that comes out over the hearth stones, so that the smoke goes up behind it and is not seen in the room.
     */
    Spot fire(boolean pot, ToDoubleFunction<Spot> worse) {
        // the hood is no good over the foot of the stair, and it had better not stand in the light of a window beside it
        ToDoubleFunction<Spot> to = pot ? worse : s -> (hooded(s, 0) ? 0 : 99) + shaded(s) + worse.applyAsDouble(s);
        Spot s = r.spot(3, 1, 2, Wall.BLANK, to);
        if (s == null) s = r.spot(3, 1, 1, Wall.BLANK, to);
        if (s == null) return null;
        fire(s, 0, pot || !hooded(s, 0));
        hearth = s;
        for (int a = 0; a < 3; a++) if (a == 1 || !this.pot) r.keep(s.i(a, 1), s.j(a, 1));
        if (r.room(s.i(1, 2), s.j(1, 2))) r.keep(s.i(1, 2), s.j(1, 2));
        return s;
    }

    private double shaded(Spot s) { return r.glass(s.i(0, 1), s.j(0, 1)) || r.glass(s.i(2, 1), s.j(2, 1)) ? 6 : 0; }

    private boolean hooded(Spot s, int a0) { return hooded(r, s, a0); }

    static boolean hooded(KalhnRooms r, Spot s, int a0) {
        for (int a = a0; a < a0 + 3; a++) for (int y = 2; y < HEAD; y++) if (!r.room(s.i(a, 1), s.j(a, 1)) || r.steps(s.i(a, 1), s.j(a, 1)) || !s.free(a, y, 1) && !(y == 3 && r.get(s.i(a, 1), y, s.j(a, 1)).is(Blocks.DARK_OAK_SLAB))) return false;
        return true;
    }

    private void fire(Spot s, int a0, boolean pot) {
        this.pot = pot;
        for (int a = 0; a < 3; a += 2) {
            for (int y = 0; y < 2; y++) s.put(a0 + a, y, 0, stone.whole());
            s.put(a0 + a, 2, 0, stone.whole());
            s.put(a0 + a, 3, 0, stone.whole());
        }
        s.put(a0 + 1, 3, 0, stone.whole());
        for (int a = 0; a < 3; a++) for (int b = 0; b < 2; b++) s.put(a0 + a, -1, b, stone.whole());
        if (pot) {
            s.put(a0 + 1, 0, 0, lit(Blocks.FURNACE, s.into()));
            s.put(a0 + 1, 1, 0, water(3));
            // the flue over it, stone right up, so that no plaster shows behind the pot
            s.put(a0 + 1, 2, 0, under(stone.stairs(), s.into().getOpposite()));
            return;
        }
        s.put(a0 + 1, 0, 0, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, s.into()));
        hood(s, a0, stone, r.r.nextInt(3));
    }

    /** The hood over an open fire: sloping up to the ceiling with hipped ends, a plain breast on a log, or one on corbels. */
    static void hood(Spot s, int a0, Stone stone, int how) {
        Direction back = s.into().getOpposite();
        for (int a = 0; a < 3; a++) {
            s.put(a0 + a, 2, 1, how == 1 ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, s.right(1).getAxis()) : how == 0 ? stone.whole().defaultBlockState() : under(stone.stairs(), back));
            s.put(a0 + a, 3, 1, how > 0 ? stone.whole().defaultBlockState() : facing(stone.stairs(), back).setValue(StairBlock.SHAPE, a == 0 ? StairsShape.OUTER_RIGHT : a == 2 ? StairsShape.OUTER_LEFT : StairsShape.STRAIGHT));
        }
    }

    /** A fire with a settle on either hand, where one sits right by it, and a lamp of candles on the backs. */
    Spot inglenook(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(5, 2, 1, Wall.BLANK, q -> (hooded(q, 1) ? 0 : 99) + worse.applyAsDouble(q));
        if (s == null || !hooded(s, 1)) return null;
        fire(s, 1, false);
        hearth = s;
        for (int a = 0; a < 5; a += 4) for (int b = 0; b < 2; b++) s.put(a, 0, b, seat(s.right(a - 2)));
        for (int a = 0; a < 5; a += 4) { s.put(a, 1, 0, panel(Blocks.SPRUCE_TRAPDOOR, s.into())); s.put(a, 2, 0, ledge(s.into())); if (s.free(a, 3, 0)) s.put(a, 3, 0, a == 0 ? candles(3) : r.plant()); }
        for (int a = 1; a < 4; a++) r.keep(s.i(a, 1), s.j(a, 1));
        mat(s.i(1, 2), s.j(1, 2), s.i(3, 3), s.j(3, 3));
        s.ahead(1);
        return s;
    }

    /** An oven of masonry two deep, its mouth to the room, warm shelves on its shoulders. */
    Spot oven(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 2, 1, Wall.BLANK, worse);
        if (s == null) return null;
        for (int a = 0; a < 3; a++) {
            for (int b = 0; b < 2; b++) { s.put(a, 0, b, stone.whole()); s.put(a, -1, b, stone.whole()); }
            s.put(a, 1, 0, stone.whole());
            s.put(a, 1, 1, stone.stairs().defaultBlockState().setValue(StairBlock.FACING, a == 0 ? s.right(1) : a == 2 ? s.right(-1) : s.into().getOpposite()));
            s.put(a, -1, 2, stone.whole());
        }
        s.put(1, 0, 1, lit(Blocks.FURNACE, s.into()));
        s.put(1, 1, 1, stone.whole());
        s.put(1, 2, 0, stone.whole());
        s.put(1, 3, 0, stone.whole());
        s.put(1, 2, 1, stone.stairs().defaultBlockState().setValue(StairBlock.FACING, s.into().getOpposite()));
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
        for (int y = 1; y < HEAD; y++) s.put(a, y, 0, stone.wall());
        s.put(a, -1, 0, stone.whole());
        s.put(a, -1, 1, stone.whole());
        s.put(1 - a, 0, 0, lying(Blocks.SPRUCE_LOG, s.into()));
        s.put(1 - a, 1, 0, lying(Blocks.STRIPPED_SPRUCE_LOG, s.into()));
        s.ahead(1);
        return s;
    }

    /** Wood for the fire, stacked beside it. */
    void wood(Spot fire) {
        Spot s = r.spot(1, 1, 0, Wall.BLANK, near(fire));
        if (s == null || from(s, middle(fire, true), middle(fire, false)) > 3.3) return;
        for (int y = 0; y < 2; y++) s.put(0, y, 0, lying(r.chance(0.6) ? Blocks.SPRUCE_LOG : Blocks.STRIPPED_SPRUCE_LOG, s.into()));
    }

    /** Chairs on either hand of the fire, so many of them where nobody sits at a table right beside them, and a small table with a light on it by one. */
    void fireside(Spot fire, int chairs) {
        if (fire == null) return;
        int n = 0, mid = fire.wide / 2, b = fire.deep + 1;
        int[][] at = {{mid - 1, b}, {mid + 1, b}, {mid - 1, b + 1}, {mid + 1, b + 1}};
        List<int[]> sat = new ArrayList<>();
        for (int[] c : at) {
            int i = fire.i(c[0], c[1]), j = fire.j(c[0], c[1]);
            // the two across from each other, not one behind the other
            if (n >= chairs || sat.stream().anyMatch(o -> o[0] == c[0]) || !r.fits(new int[]{i, j}) || !lone(i, j, sat, fire)) continue;
            r.put(i, 0, j, seat(large() ? fire.right(c[0] - mid) : fire.into()));
            sat.add(c);
            n++;
        }
        if (large() && Math.min(r.wide, r.deep) > 6) for (int[] c : sat) {
            int i = fire.i(c[0], c[1] + 1), j = fire.j(c[0], c[1] + 1);
            if (!r.fits(new int[]{i, j}) || !lone(i, j, sat, fire)) continue;
            if (tables++ > 1) break;
            r.put(i, 0, j, ModBlocks.HOUSE_TABLE.get());
            r.put(i, 1, j, candles(4));
            tea = true;
            break;
        }
        if (n > 0) mat(fire.i(mid - 1, b), fire.j(mid - 1, b), fire.i(mid + 1, b + 1), fire.j(mid + 1, b + 1));
    }

    /** Whether there is no seat beside this place but those by the same fire. */
    private boolean lone(int i, int j, List<int[]> own, Spot fire) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            int p = i + a, q = j + b;
            if (r.room(p, q) && seated(p, q) && own.stream().noneMatch(o -> fire.i(o[0], o[1]) == p && fire.j(o[0], o[1]) == q)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ tables

    enum Seats { CHAIRS, BENCHES, STOOLS }

    /**
     * A table with seats along both sides, as near as can be to that place, with a lamp over it and a rug under it; shorter than
     * {@code len} where the room is. {@code on} is what stands on it, counted along it. Answers with its corners, or null.
     */
    int[] table(int len, int broad, Seats seats, double ci, double cj, boolean rug, IntFunction<BlockState> on) {
        if (small()) seats = Seats.STOOLS;
        // not back to back with those by the fire, but better so than with no table at all
        for (int close = 0; close < 2; close++) for (int l = small() ? 1 : len; l > 0; l--) for (int w = Math.min(l, broad); w > 0; w--) {
            int[] best = null;
            double least = 99;
            for (int[] c : r.cells()) for (int turn = 0; turn < 2; turn++) {
                int di = turn == 0 ? l : w, dj = turn == 0 ? w : l;
                double d = Math.hypot(c[0] + (di - 1) / 2.0 - ci, c[1] + (dj - 1) / 2.0 - cj) + (turn == 0 == r.wide >= r.deep ? 0 : 0.4);
                if (d >= least) continue;
                List<int[]> all = new ArrayList<>();
                // with the seats, and one free row for the feet of those who go by behind them where that is to be had
                for (int i = c[0] - (turn == 0 ? 0 : 1); i < c[0] + di + (turn == 0 ? 0 : 1); i++) for (int j = c[1] - (turn == 0 ? 1 : 0); j < c[1] + dj + (turn == 0 ? 1 : 0); j++) all.add(new int[]{i, j});
                // room behind the chairs is worth going a little out of the middle for
                for (int i = c[0] - (turn == 0 ? 0 : 2); i < c[0] + di + (turn == 0 ? 0 : 2); i++) for (int j = c[1] - (turn == 0 ? 2 : 0); j < c[1] + dj + (turn == 0 ? 2 : 0); j++) if (!r.room(i, j) || !r.clear(i, j)) d += 0.25;
                if (d >= least || close == 0 && !all.stream().allMatch(q -> apart(q[0], q[1])) || !r.fits(all.toArray(new int[0][]))) continue;
                least = d;
                best = new int[]{c[0], c[1], c[0] + di - 1, c[1] + dj - 1, turn};
            }
            if (best == null) continue;
            int n = 0;
            for (int i = best[0]; i <= best[2]; i++) for (int j = best[1]; j <= best[3]; j++) { r.put(i, 0, j, ModBlocks.HOUSE_TABLE.get()); BlockState o = on.apply(n++); if (o != null) r.put(i, 1, j, o); }
            for (int k = 0; k < l; k++) for (int s = 0; s < 2; s++) {
                // four at most, two in a small room, across from each other
                if (seats != Seats.BENCHES && (l > 2 && k > 0 && k < l - 1 || small() && k != s * (l - 1))) continue;
                int i = best[4] == 0 ? best[0] + k : s == 0 ? best[0] - 1 : best[2] + 1, j = best[4] == 0 ? s == 0 ? best[1] - 1 : best[3] + 1 : best[1] + k;
                Direction back = best[4] == 0 ? r.way(0, s == 0 ? -1 : 1) : r.way(s == 0 ? -1 : 1, 0);
                r.put(i, 0, j, seats == Seats.BENCHES ? Blocks.SPRUCE_SLAB.defaultBlockState() : seats == Seats.STOOLS || !small() && k + s > 1 && k + s == l ? stool() : seat(back));
            }
            lamp((best[0] + best[2]) / 2, (best[1] + best[3]) / 2);
            tables++;
            // it comes out from under the chairs
            int o = best[4] == 0 ? 0 : 1;
            if (rug) mat(best[0] - 1 - o, best[1] - 2 + o, best[2] + 1 + o, best[3] + 2 - o);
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
        tables++;
        int i = best[0], j = best[1], di = best[2], dj = best[3];
        for (int a = 0; a < 3; a++) {
            r.put(i + a * di, 0, j, seat(r.way(0, -dj)));
            if (a > 0) r.put(i, 0, j + a * dj, seat(r.way(-di, 0)));
        }
        for (int a = 1; a < 3; a++) for (int b = 1; b < 3; b++) r.put(i + a * di, 0, j + b * dj, ModBlocks.HOUSE_TABLE.get());
        r.put(i + di, 1, j + dj, candles(3));
        r.put(i + 2 * di, 1, j + dj, Blocks.FLOWER_POT);
        r.put(i + di, 1, j + 2 * dj, r.plant());
        lamp(i + 2 * di, j + 2 * dj);
        for (int[] c : new int[][]{{i + 3 * di, j + 2 * dj}, {i + 2 * di, j + 3 * dj}}) if (r.fits(c)) r.put(c[0], 0, c[1], stool());
        mat(i + di, j + dj, i + 3 * di, j + 3 * dj);
        // boards behind the backs
        for (int a = 0; a < 3; a++) for (int k = 0; k < 2; k++) {
            int p = k == 0 ? i + a * di : i, q = k == 0 ? j : j + a * dj;
            Direction into = k == 0 ? r.way(0, dj) : r.way(di, 0);
            if (!r.glass(p, q) && r.free(p, 1, q)) r.put(p, 1, q, panel(Blocks.SPRUCE_TRAPDOOR, into));
        }
        return true;
    }

    /** A group would like a rug from here to there. */
    private void mat(int i0, int j0, int i1, int j1) { mats.add(new int[]{Math.min(i0, i1), Math.min(j0, j1), Math.max(i0, i1), Math.max(j0, j1)}); }

    /** Whether a rug can lie here, or go on under what stands here; not on the stones before the fire. */
    private boolean good(int i, int j) {
        BlockState on = r.get(i, -1, j);
        return r.room(i, j) && i != r.stair && (r.bare(i, j) || seated(i, j)) && !on.is(stone.whole()) && !on.is(Blocks.STONE_BRICKS);
    }

    /** The largest whole piece of that place where nothing cuts into a rug, with how much of it would be seen: i0, j0, i1, j1, seen. Null if it is not worth it. */
    private int[] whole(int[] m) {
        int[] best = null;
        for (int i0 = m[0]; i0 <= m[2]; i0++) for (int j0 = m[1]; j0 <= m[3]; j0++) for (int i1 = i0 + 1; i1 <= m[2]; i1++) for (int j1 = j0 + 1; j1 <= m[3]; j1++) {
            int size = (i1 - i0 + 1) * (j1 - j0 + 1), seen = 0;
            if (size < 6 || size > Math.max(9, Math.min(25, r.wide * r.deep / 3)) || best != null && size <= size(best)) continue;
            boolean ok = true;
            for (int i = i0; i <= i1 && ok; i++) for (int j = j0; j <= j1 && ok; j++) { ok = good(i, j); if (ok && r.bare(i, j)) seen++; }
            // on all four sides some of it comes out from under the furniture
            if (ok && seen * 5 >= size * 3 && shown(i0, j0, i0, j1) && shown(i1, j0, i1, j1) && shown(i0, j0, i1, j0) && shown(i0, j1, i1, j1)) best = new int[]{i0, j0, i1, j1, seen};
        }
        return best;
    }

    private boolean shown(int i0, int j0, int i1, int j1) {
        for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) if (r.bare(i, j)) return true;
        return false;
    }

    private static int size(int[] m) { return (m[2] - m[0] + 1) * (m[3] - m[1] + 1); }

    /**
     * The rugs, when all the furniture stands. Two that would lie less than two boards apart become one under both groups, or only the one of which more
     * is seen is laid; so there are never two colours in one patch of floor.
     */
    void rugs() {
        List<int[]> laid = new ArrayList<>();
        mats.stream().map(this::whole).filter(java.util.Objects::nonNull).sorted((a, b) -> b[4] - a[4]).forEach(m -> {
            for (int[] o : laid) {
                if (Math.max(Math.max(o[0] - m[2], m[0] - o[2]), Math.max(o[1] - m[3], m[1] - o[3])) > 2) continue;
                int[] both = whole(new int[]{Math.min(o[0], m[0]), Math.min(o[1], m[1]), Math.max(o[2], m[2]), Math.max(o[3], m[3])});
                if (laid.size() == 1 && both != null && size(both) <= Math.min(25, r.wide * r.deep / 3) && size(both) > 1.3 * size(o)) laid.set(0, both);
                return;
            }
            if (laid.size() < 2) laid.add(m);
        });
        // where no group has one, at least one before the fire
        if (laid.isEmpty() && hearth != null) {
            int mid = hearth.wide / 2, b = hearth.deep + 1;
            int[] m = whole(new int[]{Math.min(hearth.i(mid - 1, b), hearth.i(mid + 1, b + 2)), Math.min(hearth.j(mid - 1, b), hearth.j(mid + 1, b + 2)), Math.max(hearth.i(mid - 1, b), hearth.i(mid + 1, b + 2)), Math.max(hearth.j(mid - 1, b), hearth.j(mid + 1, b + 2))});
            if (m != null) laid.add(m);
        }
        for (int n = 0; n < laid.size(); n++) lay(laid.get(n), n == 0 ? cloth.rug : cloth.edge, n == 0 ? cloth.edge : cloth.rug, n == 0 ? r.r.nextInt(3) : 0);
    }

    /** One rug: plain, with a border if it is large, or with its two ends of the other tone. */
    private void lay(int[] m, Block[] of, Block[] other, int how) {
        boolean lengthwise = m[2] - m[0] >= m[3] - m[1], wide = Math.min(m[2] - m[0], m[3] - m[1]) > 2, longer = Math.max(m[2] - m[0], m[3] - m[1]) > 2;
        // one colour where so much stands on the middle that only its edge would show
        int inner = 0;
        for (int i = m[0] + 1; i < m[2]; i++) for (int j = m[1]; j <= m[3]; j++) if ((how == 2 || j > m[1] && j < m[3]) && r.bare(i, j)) inner++;
        if (inner < 4) how = 0;
        for (int i = m[0]; i <= m[2]; i++) for (int j = m[1]; j <= m[3]; j++) {
            boolean end = lengthwise ? i == m[0] || i == m[2] : j == m[1] || j == m[3], edge = end || i == m[0] || i == m[2] || j == m[1] || j == m[3];
            Block[] b = how == 1 && wide && edge || how == 2 && longer && end ? other : of;
            if (r.bare(i, j)) r.put(i, 0, j, b[0]); else r.put(i, -1, j, b[1]);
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
                case 1 -> { s.put(a, 0, 0, s.wide > 3 || tables > 0 ? Blocks.CRAFTING_TABLE : ModBlocks.HOUSE_TABLE.get()); add(s, a, 1, r.chance(0.5) ? candles(3) : Blocks.FLOWER_POT.defaultBlockState()); }
                case 2 -> { if (pot) { s.put(a, 0, 0, barrel(s.into())); add(s, a, 1, jug(s.into())); } else s.put(a, 0, 0, lit(Blocks.SMOKER, s.into())); }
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
            for (int y = 0; y < h; y++) s.put(a, y, 0, (a + y) % 3 == 0 ? r.books(s.into(), 0.7) : Blocks.BOOKSHELF.defaultBlockState());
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
        s.put(1, 0, 0, ledge(s.into()));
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
        if (tables++ < 2) s.put(1, 0, 2, ModBlocks.ATELIER_TABLE.get());
        s.put(0, 0, 2, stool());
        if (tables < 3) s.put(2, 0, 2, stool());
        for (int a = 0; a < 3; a++) r.keep(s.i(a, 1), s.j(a, 1));
        mat(s.i(0, 1), s.j(0, 1), s.i(2, 3), s.j(2, 3));
        // what they made, on a board over the boxes
        shelf(s, 0, 2);
        return true;
    }

    /** Looms side by side with stools before them, and the finished cloth folded on a chest. */
    boolean looms(ToDoubleFunction<Spot> worse) {
        Spot s = r.spot(3, 2, 0, Wall.ANY, worse);
        if (s == null) return false;
        loom = true;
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

    /** The hats of the house on their stand beside the door; where there is room for it a bench to put one's boots on, with the hats at its end. */
    void hats(int most) {
        Spot s = null;
        if (large()) s = r.spot(3, 1, 1, Wall.BLANK, Spot::fromDoor);
        if (s != null && s.fromDoor() < 6) {
            int end = r.r.nextInt(2) * 2;
            for (int a = 0; a < 3; a++) {
                if (a == end) { s.put(a, 0, 0, barrel(s.into())); s.put(a, 1, 0, r.hat()); continue; }
                s.put(a, 0, 0, seat(s.into().getOpposite()));
                add(s, a, 1, panel(Blocks.SPRUCE_TRAPDOOR, s.into()));
            }
            shelf(s, 0, 2);
            s.ahead(1);
            return;
        }
        s = null;
        for (int w = most; w > 0 && s == null; w--) s = r.spot(w, 1, 1, Wall.BLANK, Spot::fromDoor);
        if (s == null || s.fromDoor() > 4.5) return;
        for (int a = 0; a < s.wide; a++) {
            s.put(a, 0, 0, s.wide > 1 ? barrel(s.into()) : Blocks.SPRUCE_FENCE.defaultBlockState());
            s.put(a, 1, 0, r.hat());
        }
    }

    /**
     * Where a wide piece of the floor is left with nothing on it, one more group in the midst of it with a lamp over it: children at a low table, two who
     * take tea, or somebody at a loom. Answers whether there was room.
     */
    boolean gather(int what) {
        if (small() && tables > 0) return false;
        if (what == 1 && tea || what < 2 && tables > 1) what = 2;
        if (what == 2 && loom) return false;
        int[] best = null;
        double most = 0;
        for (int[] c : r.cells()) for (int turn = 0; turn < 2; turn++) {
            int di = turn == 0 ? 1 : 0, dj = 1 - di;
            boolean ok = true;
            double v = 0;
            // three in a row, one can walk all round them
            for (int a = -2; a <= 2 && ok; a++) for (int b = -1; b <= 1 && ok; b++) ok = open(c[0] + a * di + b * dj, c[1] + a * dj + b * di) && (Math.abs(a) == 2 || b != 0 || !r.kept(c[0] + a * di, c[1] + a * dj));
            if (!ok || !r.fits(new int[]{c[0] - di, c[1] - dj}, c, new int[]{c[0] + di, c[1] + dj})) continue;
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (open(c[0] + a, c[1] + b)) v++;
            if (v > most) { most = v; best = new int[]{c[0], c[1], di, dj}; }
        }
        if (best == null) return false;
        int i = best[0], j = best[1], di = best[2], dj = best[3];
        if (what == 2) {
            loom = true;
            r.put(i - di, 0, j - dj, stool());
            r.put(i, 0, j, facing(Blocks.LOOM, r.way(-di, -dj)));
            r.put(i + di, 0, j + dj, barrel(Direction.UP));
            r.put(i + di, 1, j + dj, cloth.edge[0]);
        } else {
            for (int a = -1; a <= 1; a += 2) r.put(i + a * di, 0, j + a * dj, what == 1 ? seat(r.way(a * di, a * dj)) : stool());
            r.put(i, 0, j, what == 0 ? ModBlocks.ATELIER_TABLE.get() : ModBlocks.HOUSE_TABLE.get());
            r.put(i, 1, j, what == 0 ? r.vial() : candles(3));
            if (what == 1) tea = true;
            tables++;
        }
        lamp(i, j);
        mat(i - 1, j - 1, i + 1, j + 1);
        int[] by = {i + di + dj, j + dj + di};
        if (what == 0 && r.fits(by)) r.put(by[0], 0, by[1], facing(ModBlocks.TOY_BOX.get(), r.way(-dj, -di)));
        return true;
    }

    private boolean open(int i, int j) { return r.room(i, j) && r.clear(i, j); }

    /** Herbs in pots and tubs at the light. */
    boolean plants(int most, ToDoubleFunction<Spot> worse) {
        Spot s = null;
        for (int w = most; w > 1 && s == null; w--) s = r.spot(w, 1, 1, Wall.ANY, q -> (q.glass(q.wide / 2) ? 0 : 6) + worse.applyAsDouble(q));
        if (s == null) return false;
        for (int a = 0; a < s.wide; a++) {
            boolean tub = a % 2 == 1;
            s.put(a, 0, 0, tub ? Blocks.MOSS_BLOCK.defaultBlockState() : ledge(s.into()));
            s.put(a, 1, 0, tub ? r.one(Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN).defaultBlockState() : r.plant());
        }
        return true;
    }

    /** Whether its post would stand clear of the seats and of the hearth. */
    private boolean ends(Spot s) {
        int i = s.i(0, 2), j = s.j(0, 2);
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (r.room(i + a, j + b) && r.get(i + a, -1, j + b).is(stone.whole())) return false;
        return apart(i, j);
    }

    /** A half wall of shelves out into the room between the fire and the table, with a post at its end that carries the beam. */
    void screen() {
        Spot s = r.spot(1, 3, 0, Wall.BLANK, q -> (!ends(q) || corner(q) == 0 || r.glass(q.i(0, 1), q.j(0, 1)) || r.glass(q.i(0, 2), q.j(0, 2)) ? 50 : 0) + from(q, (fi + ti) / 2, (fj + tj) / 2));
        if (s == null || !ends(s) || corner(s) == 0 || r.glass(s.i(0, 1), s.j(0, 1)) || r.glass(s.i(0, 2), s.j(0, 2)) || from(s, (fi + ti) / 2, (fj + tj) / 2) > 4) return;
        for (int b = 0; b < 2; b++) {
            s.put(0, 0, b, r.books(s.right(1), 0.7));
            s.put(0, 1, b, b == 0 ? jug(s.right(1)) : r.plant());
        }
        for (int y = 0; y < HEAD; y++) s.put(0, y, 2, Blocks.STRIPPED_SPRUCE_LOG);
    }

    // ------------------------------------------------------------------------------------------------ what covers the walls

    /** Cloth on both sides of a window, where nothing stands before the wall; never on one alone. */
    void curtains() {
        for (int[] c : r.cells()) for (int[] o : STEPS) {
            // the first pane of a window as one goes along the wall
            int di = Math.abs(o[1]), dj = Math.abs(o[0]);
            if (!pane(c[0], c[1], o) || pane(c[0] - di, c[1] - dj, o)) continue;
            int n = 1;
            while (pane(c[0] + n * di, c[1] + n * dj, o)) n++;
            int[] a = {c[0] - di, c[1] - dj}, b = {c[0] + n * di, c[1] + n * dj};
            if (drape(a, o) && drape(b, o)) for (int[] e : new int[][]{a, b}) r.put(e[0], 2, e[1], hanging(cloth.curtain, r.way(o[0], o[1])));
        }
    }

    private boolean pane(int i, int j, int[] o) { return r.room(i, j) && !r.room(i - o[0], j - o[1]) && r.pane(i - o[0], 1, j - o[1]); }

    private boolean drape(int[] c, int[] o) {
        return r.room(c[0], c[1]) && !r.pane(c[0] - o[0], 1, c[1] - o[1]) && !r.steps(c[0], c[1]) && r.free(c[0], 1, c[1]) && r.free(c[0], 2, c[1]) && !(r.storey() == 0 && c[1] == 0 && Math.abs(c[0] - r.door) < 2);
    }

    /** Boards along the foot of the walls wherever nothing else stands, {@code high} of them one over the other, and something in the corners. */
    void panels(Block of, int high) {
        for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            if (o == null || c[1] == 0 && Math.abs(c[0] - r.door) < 2 || !r.fits(c)) continue;
            Direction into = r.way(o[0], o[1]);
            if ((c[0] == 0 || c[0] == r.wide - 1) && (c[1] == 0 || c[1] == r.deep - 1)) {
                if (small() && r.chance(0.6)) continue;
                if (r.chance(0.35)) r.put(c[0], 0, c[1], jug(into)); else { r.put(c[0], 0, c[1], barrel(Direction.UP)); r.put(c[0], 1, c[1], r.pot()); }
                continue;
            }
            for (int y = 0; y < high; y++) if (r.free(c[0], y, c[1]) && !(y > 0 && r.glass(c[0], c[1])) || y == 0) r.put(c[0], y, c[1], panel(of, into));
        }
    }

    /** What hangs on the long bare pieces of a wall over the things at its foot, by turns and never the same twice running. */
    void hang() {
        int n = r.r.nextInt(4);
        for (int side = 0; side < 4; side++) {
            int len = side < 2 ? r.deep : r.wide, from = 0;
            for (int t = 0; t <= len; t++) {
                int i = side == 0 ? 0 : side == 1 ? r.wide - 1 : t, j = side == 2 ? 0 : side == 3 ? r.deep - 1 : t;
                if (t < len && (r.free(i, 1, j) || r.get(i, 1, j).getBlock() instanceof TrapDoorBlock) && r.free(i, 2, j) && !r.glass(i, j) && !r.steps(i, j) && !(j == 0 && Math.abs(i - r.door) < 2)) continue;
                int w = t - from, parts = w > 6 ? 2 : w > 0 ? 1 : 0;
                for (int k = 0; k < parts; k++) if (hang(side, from + k * w / parts, (k + 1) * w / parts - k * w / parts, n % 4)) n++;
                from = t + 1;
            }
        }
    }

    private boolean hung;

    /** One of them on the {@code w} places of this wall that begin there. */
    private boolean hang(int side, int from, int w, int what) {
        Direction into = side == 0 ? r.way(1, 0) : side == 1 ? r.way(-1, 0) : side == 2 ? r.way(0, 1) : r.way(0, -1);
        int[][] at = new int[w][];
        boolean walk = false, bench = false;
        for (int k = 0; k < w; k++) {
            int t = from + k;
            at[k] = new int[]{side == 0 ? 0 : side == 1 ? r.wide - 1 : t, side == 2 ? 0 : side == 3 ? r.deep - 1 : t};
            walk |= r.clear(at[k][0], at[k][1]);
            bench |= r.get(at[k][0], 0, at[k][1]).getBlock() instanceof StairBlock;
        }
        if (walk) {
            // herbs under the ceiling are out of the way of every hat; once in a room it is a cloth with a light on either hand
            if (what % 2 == 0 || w < 3 || hung) return dried(at);
        } else if (w == 1 && !bench) { board(at, 0, 1, into, false); return false; }
        if (!walk && (bench || what == 1 && r.free(at[0][0], 1, at[0][1]))) {
            // a field of panels
            for (int[] c : at) for (int y = 1; y < 3; y++) if (r.free(c[0], y, c[1])) r.put(c[0], y, c[1], panel(Blocks.DARK_OAK_TRAPDOOR, into));
            return true;
        }
        if ((walk || what == 2) && w > 2 && !hung) {
            // a cloth between two lights, as near the middle as the ends of the beams let them be
            int m = 0;
            for (int k = 1; k < w - 1; k++) if (headed(at[k - 1][0], at[k - 1][1], into) && headed(at[k + 1][0], at[k + 1][1], into) && (m == 0 || Math.abs(k - w / 2) < Math.abs(m - w / 2))) m = k;
            if (m > 0) {
                hung = true;
                r.put(at[m][0], 2, at[m][1], hanging(cloth.curtain, into));
                for (int k = m - 1; k <= m + 1; k += 2) { room(at[k][0], at[k][1], into); r.put(at[k][0], 2, at[k][1], ledge(into)); r.put(at[k][0], 3, at[k][1], candles(3)); }
                return true;
            }
        }
        if (walk) return dried(at);
        if (what == 3 && dried(at)) return true;
        int many = Math.min(w, 4);
        board(at, (w - many) / 2, many, into, what == 2);
        return true;
    }

    /** A shelf on the wall, so many places long, with things on each part of it or with hats. */
    private void board(int[][] at, int from, int many, Direction into, boolean hats) {
        for (int k = from; k < from + many; k++) if (room(at[k][0], at[k][1], into)) {
            r.put(at[k][0], 2, at[k][1], ledge(into));
            r.put(at[k][0], 3, at[k][1], hats && k % 2 == 0 ? r.hat() : trinket());
        }
    }

    /** Herbs side by side right under the boards of the ceiling. */
    private boolean dried(int[][] at) {
        int n = 0;
        for (int[] c : at) if ((r.free(c[0], 3, c[1]) || r.get(c[0], 3, c[1]).is(Blocks.DARK_OAK_SLAB)) && r.get(c[0], 4, c[1]).is(Blocks.SPRUCE_PLANKS)) { r.put(c[0], 3, c[1], r.herbs()); n++; }
        return n > 0;
    }

    /** Whether more than half of the floor is still bare. */
    boolean empty() { int n = 0; for (int[] c : r.cells()) if (r.clear(c[0], c[1])) n++; return n > r.wide * r.deep * 0.5; }
}
