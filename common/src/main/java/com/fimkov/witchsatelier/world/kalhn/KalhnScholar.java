package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Spot;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Wall;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * Where scholars live. Each has a calling, and the ground floor shows it: one reads, one draws maps, one boils and distils, one
 * collects odd things. Over the bedroom there is an archive, a loft to draw in, or the room from which the stars are watched.
 * <p>
 * What stands at a wall is drawn as one sees it from the room: a row of signs for each height, the topmost first ({@link #sign}).
 * Of several such drawings the first is taken for which there is a place, so the wide ones come first.
 */
final class KalhnScholar {
    private static final Direction UP = Direction.UP;
    /** The stone of a hearth, the cloth of the hangings, and rugs with the wool that goes under what stands on them. */
    private static final Block[] STONES = {Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.MUD_BRICKS, Blocks.POLISHED_ANDESITE};
    private static final Block[] CLOTHS = {Blocks.WHITE_WALL_BANNER, Blocks.LIGHT_GRAY_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.GREEN_WALL_BANNER};
    private static final Block[] RED = {Blocks.RED_CARPET, Blocks.RED_WOOL}, GREEN = {Blocks.GREEN_CARPET, Blocks.GREEN_WOOL}, BLUE = {Blocks.BLUE_CARPET, Blocks.BLUE_WOOL},
            BROWN = {Blocks.BROWN_CARPET, Blocks.BROWN_WOOL}, GRAY = {Blocks.LIGHT_GRAY_CARPET, Blocks.LIGHT_GRAY_WOOL};

    final KalhnRooms r;
    private final Block stone;
    Block cloth;
    /** The hearth of this storey while no chair stands before it yet, and which of its columns the fire burns in. */
    private Spot hearth;
    private int middle;

    KalhnScholar(KalhnRooms r) {
        this.r = r;
        stone = r.one(STONES);
        cloth = r.one(CLOTHS);
    }

    static void furnish(KalhnRooms r) {
        KalhnScholar s = new KalhnScholar(r);
        // neighbours should not have the same calling: by the place of the house, not by chance alone
        int calling = (int) (4 * KalhnTown.hash(r.h.x0, r.h.z0, 611));
        if (r.storey() == 0) {
            s.boards();
            r.beams();
            switch (calling) { case 0 -> s.reader(); case 1 -> s.mapmaker(); case 2 -> s.alchemist(); default -> s.collector(); }
        } else {
            r.beams();
            if (r.storey() == 3 || r.top() && calling % 2 == 1) s.stars(); else if (calling < 2) s.archive(); else s.loft();
        }
        s.finish();
    }

    // ------------------------------------------------------------------------------------------------ the callings

    /** Shelves to the ceiling round the fire, a ladder to the upper ones, and a chair to read in. */
    private void reader() {
        fire(new String[]{"BBc#fBB", "BC###CB", "CB#.#BB", "bb#F#bb"}, new String[]{"Bc#fB", "C###B", "B#.#C", "b#F#b"}, new String[]{"c#f", "###", "#.#", "#F#"});
        desk(new String[]{"BvfB", "BssC", "Bi z", "bTTb"}, new String[]{"vfB", "ssC", "izB", "TTb"}, new String[]{"  ", "  ", "iz", "TT"});
        books();
        divide();
        island(2, 1, ModBlocks.HOUSE_TABLE.get(), n -> n == 0 ? candles(3) : sheet(), RED);
        nook();
        rest(3);
    }

    /** Charts on the wall over the table they are drawn on, and pigeonholes full of rolls. */
    private void mapmaker() {
        fire(new String[]{"oc#fo", "o###o", "o#.#o", "b#F#b"}, new String[]{"c#f", "###", "#.#", "#F#"});
        scene(1.5, away(), new String[]{"       ", "n n n n", " c i f ", "bmbubmb"}, new String[]{"     ", "n n n", " c f ", "bubmb"}, new String[]{"   ", "n n", " c ", "bmb"});
        desk(new String[]{"     ", "     ", "zi cz", "AAAAA"}, new String[]{"    ", "    ", "zicv", "AAAA"}, new String[]{"   ", "   ", "zic", "AAA"}, new String[]{"  ", "  ", "iz", "AA"});
        scene(3, away(), new String[]{"cooof", "ooooo", "oCooo", "bbbbb"}, new String[]{"ooof", "ooCo", "oooo", "bbbb"}, new String[]{"oof", "oCo", "bbb", "bbb"}, new String[]{"oc", "oo", "bb"});
        divide();
        island(2, 2, ModBlocks.ATELIER_TABLE.get(), n -> n == 0 ? candles(4) : n == 3 ? sheet() : n == 1 ? inkwell() : null, GREEN);
        nook();
        rest(2);
    }

    /** A long bench to distil at under a shelf of vials, a pot over the fire, herbs drying and green things in the window. */
    private void alchemist() {
        fire(new String[]{"Hc#fH", " ### ", "f#K#v", "b#F#b"}, new String[]{"c#f", "###", "#K#", "#F#"});
        scene(1.5, away(), new String[]{"HvvfvvH", " sssss ", "ev v ce", "KTTTTTb"}, new String[]{"HvfvH", " sss ", "evcve", "KTTTb"}, new String[]{"vvf", "sss", "vec", "KTb"});
        desk(new String[]{"     ", "     ", "ffjff", "buxub"}, new String[]{"   ", "   ", "fff", "bub"});
        books();
        divide();
        island(3, 1, ModBlocks.HOUSE_TABLE.get(), n -> n == 0 ? r.vial() : n == 1 ? candles(3) : r.plant(), BROWN);
        nook();
        r.dry(0.5);
        rest(2);
    }

    /** Crystals, old pots and stranger things in a cabinet, each on a place of its own. */
    private void collector() {
        fire(new String[]{"jc#fj", " ### ", "a#.#t", "b#F#b"}, new String[]{"c#f", "###", "#.#", "#F#"});
        scene(1.5, away(), new String[]{"BtcjvtB", "BsssssB", "BajtfcB", "bbbbbbb"}, new String[]{"tcjvt", "sssss", "ajfta", "bbbbb"}, new String[]{"tcj", "sss", "aja", "bbb"});
        desk(new String[]{"BhfB", "BssB", "iz B", "TTTb"}, new String[]{"hvc", "sss", "iz ", "TTT"}, new String[]{"  ", "  ", "iz", "TT"});
        books();
        divide();
        island(2, 1, ModBlocks.HOUSE_TABLE.get(), n -> n == 0 ? candles(3) : Blocks.LARGE_AMETHYST_BUD.defaultBlockState(), GRAY);
        nook();
        rest(3);
    }

    /** Stacks of shelves with aisles between them, and a desk with a light at the window. */
    private void archive() {
        desk(new String[]{"    ", "    ", "ciz ", "TTTb"}, new String[]{"   ", "   ", "ciz", "TTT"}, new String[]{"  ", "  ", "iz", "TT"});
        // the stacks stand out from the walls, a lamp at the end of each
        for (int n = 0, most = r.wide * r.deep / 18; n < most; n++) if (!stack(3) && !stack(2)) break;
        books();
        scene(2, away(), new String[]{"cof", "ooo", "ooo", "bbb"}, new String[]{"of", "oo", "bb"});
        nook();
        rest(3);
        r.rug();
    }

    /** One great table with sheets on it, chests for the plans, and what was drawn hung up to dry. */
    private void loft() {
        if (!island(3, 2, ModBlocks.ATELIER_TABLE.get(), n -> n == 0 ? candles(4) : n == 1 || n == 3 ? sheet() : n == 2 ? inkwell() : n == 5 ? r.vial() : null, GRAY))
            island(2, 2, ModBlocks.ATELIER_TABLE.get(), n -> n == 0 ? candles(4) : n == 1 ? inkwell() : n == 2 ? sheet() : null, GRAY);
        scene(1.5, away(), new String[]{"       ", "n n n n", " v c v ", "bbbbbbb"}, new String[]{"     ", "n n n", " v c ", "bbbbb"}, new String[]{"   ", "n n", " c ", "bbb"});
        scene(1.5, away(), new String[]{"vvfvv", "sssss", "vcivv", "bTGTb"}, new String[]{"vfv", "sss", "vci", "bGb"});
        books();
        nook();
        rest(3);
    }

    /** A telescope at the window, a model of the heavens over a table with charts, and crystals under the ceiling for the stars. */
    private void stars() {
        cloth = r.one(Blocks.BLUE_WALL_BANNER, Blocks.PURPLE_WALL_BANNER);
        telescope();
        heavens();
        scene(1.5, away(), new String[]{"     ", "n n n", " c a ", "bbmbb"}, new String[]{"   ", "n n", " c ", "bmb"});
        books();
        scene(1.5, away(), new String[]{"afa", "sss", "vca", "bbb"}, new String[]{"ca", "ss", "aj", "bb"});
        nook();
        for (int[] c : r.cells()) if (c[0] != r.stair && r.free(c[0], HEAD - 1, c[1]) && r.free(c[0], HEAD - 2, c[1]) && r.get(c[0], HEAD, c[1]).isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO) && r.chance(0.16))
            r.put(c[0], HEAD - 1, c[1], r.one(Blocks.SMALL_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD, Blocks.AMETHYST_CLUSTER).defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.DOWN));
        rest(2);
    }

    // ------------------------------------------------------------------------------------------------ groups

    /** The best walls are far from the door and not too near to a corner. */
    static ToDoubleFunction<Spot> away() { return q -> (q.across() ? 0 : q.atDoor() ? 2.5 : 1) + q.off() * 0.4; }

    /** The hearth, stone before it, and one or two chairs to warm oneself in. */
    Spot fire(String[]... of) {
        Spot s = scene(4, away(), of);
        if (s == null) return null;
        int m = 0;
        while (!r.get(s.i(m, 0), 0, s.j(m, 0)).is(Blocks.CAMPFIRE)) m++;
        for (int a = m - 1; a <= m + 1; a++) for (int b = 0; b < 2 && r.storey() == 0; b++) s.put(a, -1, b, Blocks.STONE_BRICKS);
        r.keep(s.i(m, 1), s.j(m, 1));
        hearth = s;
        middle = m;
        // in a small room the table comes first
        if (!small()) warm();
        return s;
    }

    private void warm() {
        if (hearth == null) return;
        BlockState c = chair(hearth.into());
        if (!seat(hearth, middle - 1, 2, c) || r.wide * r.deep > 50) seat(hearth, middle + 1, 2, c);
        hearth = null;
    }

    private boolean small() { return r.wide * r.deep <= 42; }

    /** A table under a window with a chair or a stool to it. */
    void desk(String[]... of) {
        Spot s = scene(-2, q -> q.off() * 0.3, of);
        if (s == null) return;
        int seats = 0;
        for (int a = 0; a < s.wide && seats < 1 + s.wide / 5; a++) if (table(r.get(s.i(a, 0), 0, s.j(a, 0))) && a % 3 == 1 && seat(s, a, 1, seats == 0 ? chair(s.into().getOpposite()) : stool())) seats++;
    }

    static boolean table(BlockState s) { return s.is(ModBlocks.HOUSE_TABLE.get()) || s.is(ModBlocks.ATELIER_TABLE.get()); }

    /** Shelves up to the ceiling, and a ladder where the room is wide enough for one. */
    void books() {
        Spot s = scene(2, away(), new String[]{"BBBBB", "BCBcB", "CBBBC", "bbbbb"}, new String[]{"BBBB", "BcCB", "CBBB", "bbbb"}, new String[]{"BBB", "CfB", "BBC", "bbb"}, new String[]{"BB", "CB", "bB"});
        if (s == null || s.wide < 4 || r.wide * r.deep < 56) return;
        int a = r.chance(0.5) ? 1 : s.wide - 2;
        if (r.get(s.i(a, 0), 2, s.j(a, 0)).is(Blocks.CANDLE) || s.glass(a) || !r.fits(new int[]{s.i(a, 1), s.j(a, 1)})) return;
        for (int y = 0; y < HEAD; y++) s.put(a, y, 1, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, s.into()));
    }

    /** A seat in a window, with something green and a light beside it. */
    void nook() { scene(-3, q -> q.off() * 0.2, new String[]{"   ", "   ", "f c", "bWb"}, new String[]{"  ", "  ", " f", "Wb"}); }

    /** In a long room shelves stand out into it from the wall, under a beam with a post at its end: two rooms, and yet one. */
    void divide() { if (Math.max(r.wide, r.deep) >= 9) stack(r.wide * r.deep > 60 ? 3 : 2); }

    private boolean stack(int deep) {
        boolean x = r.wide > r.deep;
        ToDoubleFunction<Spot> worse = q -> {
            // it has to stand across the longer way, clear of everything on both sides
            double v = Math.abs((x ? q.i - (r.wide - 1) / 2.0 : q.j - (r.deep - 1) / 2.0)) + ((q.out[0] == 0) == x ? 0 : 6);
            for (int b = 0; b < deep + 1; b++) for (int k = -1; k < 2; k += 2) if (r.room(q.i(k, b), q.j(k, b)) && !r.clear(q.i(k, b), q.j(k, b))) v += 4;
            // nor may it stand before a window of the wall beside it
            for (int b = 0; b < deep; b++) if (r.glass(q.i(0, b), q.j(0, b))) v += 900;
            return v;
        };
        Spot s = r.spot(1, deep, 0, Wall.BLANK, worse);
        if (s == null || worse.applyAsDouble(s) > 900) return false;
        for (int b = 0; b < deep; b++) {
            boolean end = b == deep - 1;
            for (int y = 0; y < 2; y++) s.put(0, y, b, r.chance(0.35) ? shelf(s.right(r.chance(0.5) ? 1 : -1), 0.75) : Blocks.BOOKSHELF.defaultBlockState());
            // a slender post carries the end of the beam
            s.put(0, 2, b, end ? Blocks.DARK_OAK_FENCE.defaultBlockState() : b == 0 ? Blocks.BOOKSHELF.defaultBlockState() : r.one(candles(3), r.plant(), r.vial()));
            s.put(0, 3, b, end ? Blocks.DARK_OAK_FENCE.defaultBlockState() : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, s.into().getAxis()));
            r.keep(s.i(1, b), s.j(1, b));
            r.keep(s.i(-1, b), s.j(-1, b));
        }
        return true;
    }

    /** The tube on its stand looks out of the window, the stool under its end. */
    private void telescope() {
        Spot s = r.spot(1, 3, 0, Wall.WINDOW, q -> q.off() + (q.atDoor() ? 1 : 0));
        if (s == null) return;
        BlockState tube = Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING, s.into().getOpposite());
        for (int b = 0; b < 3; b++) s.put(0, 1, b, tube);
        s.put(0, 0, 1, Blocks.DARK_OAK_FENCE);
        s.put(0, 0, 2, stool());
    }

    /** The sun and what goes round it, over a table in the form of a cross; in a small room a plain table with a crystal. */
    private void heavens() {
        int[] best = null;
        double least = 99;
        for (int[] c : r.cells()) {
            double d = Math.hypot(c[0] - (r.wide - 1) / 2.0, c[1] - (r.deep - 1) / 2.0);
            int[][] all = new int[9][];
            boolean ok = d < least;
            for (int n = 0; n < 9; n++) { all[n] = new int[]{c[0] + n % 3 - 1, c[1] + n / 3 - 1}; ok = ok && r.room(all[n][0], all[n][1]) && r.free(all[n][0], 2, all[n][1]); }
            if (ok && r.fits(all)) { least = d; best = c; }
        }
        if (best == null) { island(2, 1, ModBlocks.HOUSE_TABLE.get(), n -> n == 0 ? candles(3) : sheet(), BLUE); return; }
        int i = best[0], j = best[1];
        r.put(i, 0, j, Blocks.WAXED_CUT_COPPER);
        r.put(i, 1, j, Blocks.LIGHTNING_ROD);
        r.put(i, 2, j, Blocks.LANTERN);
        int n = 0;
        for (int[] d : STEPS) {
            r.put(i + d[0], 0, j + d[1], ModBlocks.HOUSE_TABLE.get());
            r.put(i + d[0], 1, j + d[1], n == 0 ? candles(2) : n == 1 ? sheet() : n == 2 ? inkwell() : Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState());
            r.put(i + d[0], 2, j + d[1], Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING, r.way(d[0], d[1])));
            n++;
        }
        r.rug(BLUE, Math.max(i - 2, 0), Math.max(j - 2, 0), i + 2, j + 2);
    }

    /**
     * A table standing free, so many long and so many wide, near to the middle, with things on it, a lamp on a chain over it, stools
     * and a rug.
     */
    boolean island(int long0, int wide0, Block of, IntFunction<BlockState> on, Block[] rug) {
        double least = 99;
        int[] best = null;
        for (int[] c : r.cells()) for (int turn = 0; turn < 2; turn++) {
            int w = turn == 0 ? long0 : wide0, d = turn == 0 ? wide0 : long0;
            double v = Math.hypot(c[0] + (w - r.wide) / 2.0, c[1] + (d - r.deep) / 2.0);
            if (v >= least) continue;
            boolean ok = true;
            List<int[]> all = new ArrayList<>();
            for (int i = -1; i <= w && ok; i++) for (int j = -1; j <= d && ok; j++) {
                int a = c[0] + i, b = c[1] + j;
                boolean top = i >= 0 && j >= 0 && i < w && j < d;
                ok = r.room(a, b) && r.bare(a, b) && (top || r.clear(a, b));
                if (top) all.add(new int[]{a, b});
            }
            if (!ok || !r.fits(all.toArray(new int[0][]))) continue;
            least = v;
            best = new int[]{c[0], c[1], w, d};
        }
        if (best == null) return long0 > 1 && island(wide0 > 1 && long0 <= 2 ? long0 : long0 - 1, wide0 > 1 && long0 <= 2 ? 1 : wide0, of, on, rug);
        int w = best[2], d = best[3], n = 0;
        for (int i = 0; i < w; i++) for (int j = 0; j < d; j++) {
            r.put(best[0] + i, 0, best[1] + j, of);
            BlockState o = on.apply(n++);
            if (o != null) r.put(best[0] + i, 1, best[1] + j, o);
        }
        // on both long sides, not all of them opposite each other
        boolean x = w >= d;
        int len = x ? w : d;
        for (int k = 0; k < len; k++) for (int s = 0; s < 2; s++) {
            if ((k + s) % 2 == 1 && len > 1) continue;
            int[] c = x ? new int[]{best[0] + k, s == 0 ? best[1] - 1 : best[1] + d} : new int[]{s == 0 ? best[0] - 1 : best[0] + w, best[1] + k};
            Direction back = x ? r.way(0, s == 0 ? -1 : 1) : r.way(s == 0 ? -1 : 1, 0);
            if (r.fits(c)) r.put(c[0], 0, c[1], s == 0 ? chair(back) : stool());
        }
        if (rug != null) r.rug(rug, best[0] - 1, best[1] - 1, best[0] + w, best[1] + d);
        return true;
    }

    boolean seat(Spot s, int a, int b, BlockState seat) {
        int[] c = {s.i(a, b), s.j(a, b)};
        if (!r.fits(c) || !r.free(c[0], 1, c[1])) return false;
        r.put(c[0], 0, c[1], seat);
        return true;
    }

    /** What is left of the walls: high shelves over free floor, small things where a corner is empty, and wainscot. */
    void rest(int shelves) {
        warm();
        for (int n = 0; n < Math.max(shelves, r.wide * r.deep / 16); n++) aloft();
        for (int[] c : r.cells()) {
            int[] o = r.wall(c[0], c[1]);
            if (o == null || flight(c[0], c[1]) || !r.free(c[0], 1, c[1]) || !corner(c) || !r.fits(c)) continue;
            int k = r.r.nextInt(3);
            r.put(c[0], 0, c[1], k == 0 ? facing(Blocks.DECORATED_POT, r.way(o[0], o[1])) : barrel(UP));
            if (k > 0) r.put(c[0], 1, c[1], k == 1 ? candles(3) : r.plant());
        }
    }

    private boolean corner(int[] c) { return (c[0] == 0 || c[0] == r.wide - 1) && (c[1] == 0 || c[1] == r.deep - 1); }

    /** A board over the heads on a naked piece of wall, with books and small things on it; not where one needs the height to step on the stair. */
    private void aloft() {
        int[] best = null, out = null;
        int most = 1;
        for (int[] c : r.cells()) for (int[] o : STEPS) {
            if (r.room(c[0] - o[0], c[1] - o[1])) continue;
            int w = 0;
            while (w < 4 && naked(c[0] + w * Math.abs(o[1]), c[1] + w * Math.abs(o[0]))) w++;
            if (w > most) { most = w; best = c; out = o; }
        }
        if (best == null) return;
        Direction to = r.way(out[0], out[1]);
        for (int a = 0; a < most; a++) {
            int i = best[0] + a * Math.abs(out[1]), j = best[1] + a * Math.abs(out[0]);
            r.put(i, 2, j, sign('s', to));
            if (r.free(i, 3, j)) r.put(i, 3, j, sign("BfvcvBo".charAt(r.r.nextInt(7)), to));
        }
    }

    /** Whether this is the column of the stair; below, behind its cupboard, that is a wall like any other. */
    private boolean flight(int i, int j) { return i == r.stair && (r.storey() > 0 || j < r.first + STOREY); }

    private boolean naked(int i, int j) {
        return r.room(i, j) && !flight(i, j) && (i != r.side() || j > r.first) && !r.glass(i, j) && r.free(i, 1, j) && r.free(i, 2, j) && (r.storey() > 0 || j > 0 || i != r.door);
    }

    // ------------------------------------------------------------------------------------------------ what is drawn

    /**
     * Puts up the first of these drawings there is a place for, with a free row before it. {@code sun} is what a window behind it
     * costs, less than nothing where one is wanted; stone and cloth need a whole wall.
     */
    Spot scene(double sun, ToDoubleFunction<Spot> worse, String[]... of) {
        boolean flip = r.chance(0.5);
        for (String[] one : of) {
            String[] rows = one.clone();
            for (int n = 0; n < rows.length && flip; n++) rows[n] = new StringBuilder(rows[n]).reverse().toString();
            int w = rows[0].length();
            ToDoubleFunction<Spot> cost = q -> {
                double v = worse.applyAsDouble(q);
                int panes = 0;
                for (int a = 0; a < w; a++) if (q.glass(a)) {
                    panes++;
                    for (String s : rows) if ("#nF".indexOf(s.charAt(a)) >= 0) return 999;
                }
                return v + sun * Math.min(panes, 2) + (sun < 0 && panes == 0 ? 500 : 0);
            };
            Spot s = r.spot(w, 1, 1, Wall.ANY, cost);
            // where no window is left a desk does without
            if (s == null || cost.applyAsDouble(s) > 900 || cost.applyAsDouble(s) > 400 && one != of[of.length - 1]) continue;
            if (cost.applyAsDouble(s) > 400 && sun < -2) continue;
            draw(s, rows);
            if (!small()) s.ahead(1);
            return s;
        }
        return null;
    }

    /** Before a window only what is low and small stays; full shelves may go on over it. */
    void draw(Spot s, String... rows) {
        for (int a = 0; a < rows[0].length(); a++) for (int y = 0; y < rows.length; y++) {
            char c = rows[rows.length - 1 - y].charAt(a);
            if (c == ' ' || s.glass(a) && (y == 1 && "cifvz".indexOf(c) < 0 || y == 2 || y == 3 && "BCo".indexOf(c) < 0)) continue;
            s.put(a, y, 0, sign(c, s.into()));
        }
    }

    BlockState sign(char c, Direction to) {
        return switch (c) {
            case 'B' -> r.chance(0.3) ? shelf(to, 0.8) : Blocks.BOOKSHELF.defaultBlockState();
            case 'C' -> shelf(to, 0.65);
            case 'o' -> shelf(to, 0.3);
            // a low press: not all of them of the same make
            case 'b' -> r.chance(0.5) ? shelf(to, 0.6) : barrel(to);
            case 'u' -> barrel(UP);
            case 'x' -> facing(Blocks.CHEST, to);
            case 'c' -> candles(2 + r.r.nextInt(3));
            case 'i' -> inkwell();
            case 'v' -> r.vial();
            case 'f' -> r.plant();
            case 'h' -> r.hat();
            case 'z' -> sheet().setValue(HorizontalDirectionalBlock.FACING, to.getOpposite());
            case 'T' -> ModBlocks.HOUSE_TABLE.get().defaultBlockState();
            case 'A' -> ModBlocks.ATELIER_TABLE.get().defaultBlockState();
            case 'G' -> facing(ModBlocks.PEN_BENCH.get(), to);
            case 'm' -> Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
            case 'W' -> chair(to.getOpposite());
            case 's' -> Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.FACING, to);
            case 'p' -> Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, to);
            case 'n' -> cloth.defaultBlockState().setValue(WallBannerBlock.FACING, to);
            case 'j' -> facing(Blocks.DECORATED_POT, to);
            case 'a' -> r.one(Blocks.AMETHYST_CLUSTER, Blocks.LARGE_AMETHYST_BUD, Blocks.MEDIUM_AMETHYST_BUD).defaultBlockState();
            case 't' -> r.one(Blocks.TURTLE_EGG, Blocks.HEAVY_CORE, Blocks.SNIFFER_EGG, Blocks.POTTED_WARPED_FUNGUS, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_CACTUS).defaultBlockState();
            case 'e' -> Blocks.BREWING_STAND.defaultBlockState().setValue(BrewingStandBlock.HAS_BOTTLE[r.r.nextInt(3)], true).setValue(BrewingStandBlock.HAS_BOTTLE[0], true);
            case 'K' -> water(3);
            case 'H' -> r.herbs();
            case 'g' -> facing(Blocks.GRINDSTONE, to.getClockWise());
            case 'l' -> facing(Blocks.LOOM, to);
            case 'Y' -> Blocks.SMITHING_TABLE.defaultBlockState();
            case '=' -> Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, to.getClockWise().getAxis());
            case '#' -> stone.defaultBlockState();
            case 'F' -> Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, to);
            default -> AIR;
        };
    }

    BlockState sheet() { return facing(ModBlocks.DRAWING_SHEET.get(), r.one(WAYS)); }

    /** A shelf in which so many of the six places are taken. */
    BlockState shelf(Direction to, double full) {
        BlockState s = facing(Blocks.CHISELED_BOOKSHELF, to);
        for (var slot : ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES) s = s.setValue(slot, r.chance(full));
        return s;
    }

    // ------------------------------------------------------------------------------------------------ the end

    /** Boards of a darker wood along the walls round a floor of a lighter one, or the other way round. */
    void boards() {
        boolean light = r.chance(0.5);
        r.floor(light ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS);
        for (int[] c : r.cells()) if (r.wall(c[0], c[1]) != null && !r.get(c[0], -1, c[1]).is(Blocks.SPRUCE_STAIRS)) r.put(c[0], -1, c[1], light ? Blocks.DARK_OAK_PLANKS : Blocks.STRIPPED_SPRUCE_LOG);
    }

    /** Lamps between the beams until there is none too far from one: who draws and reads all evening wants light in every corner. */
    private void lamps() {
        List<int[]> lit = new ArrayList<>();
        for (int[] c : r.cells()) if (r.get(c[0], HEAD - 1, c[1]).is(Blocks.LANTERN) || r.get(c[0], 2, c[1]).is(Blocks.LANTERN) || r.get(c[0], 0, c[1]).is(Blocks.CAMPFIRE)) lit.add(c);
        for (int n = 0; n < 5; n++) {
            int[] best = null;
            int most = 0;
            for (int[] c : r.cells()) {
                if (c[0] == r.stair || !r.free(c[0], HEAD - 1, c[1]) || !r.free(c[0], 2, c[1]) || !r.get(c[0], HEAD, c[1]).isSolid()) continue;
                // how many dark places it would light
                int v = 0;
                for (int[] d : r.cells()) if (far(d, c) <= 3 && lit.stream().noneMatch(q -> far(d, q) <= 3)) v++;
                if (v > most) { most = v; best = c; }
            }
            if (best == null || most < 5) return;
            r.put(best[0], HEAD - 1, best[1], lamp());
            lit.add(best);
        }
    }

    private static int far(int[] a, int[] b) { return Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]); }

    /** Wainscot along what is still free of the walls of a large room, and the tables, which know their neighbours only now that all of them stand. */
    void finish() {
        lamps();
        if (r.wide * r.deep >= 60) for (int[] o : STEPS) {
            Direction to = r.way(o[0], o[1]);
            List<int[]> run = new ArrayList<>();
            for (int n = 0; n <= (o[0] == 0 ? r.wide : r.deep); n++) {
                int[] c = o[0] == 0 ? new int[]{n, o[1] > 0 ? 0 : r.deep - 1} : new int[]{o[0] > 0 ? 0 : r.wide - 1, n};
                if (r.room(c[0], c[1]) && !flight(c[0], c[1]) && r.free(c[0], 0, c[1]) && r.free(c[0], 1, c[1]) && r.fits(c)) { run.add(c); continue; }
                // a single panel is none, and the way must stay free for all of them together
                if (run.size() > 1 && r.fits(run.toArray(new int[0][]))) for (int[] q : run) r.put(q[0], 0, q[1], sign('p', to));
                run.clear();
            }
        }
        for (int[] c : r.cells()) {
            BlockState t = r.get(c[0], 0, c[1]);
            if (!table(t)) continue;
            for (int[] d : STEPS) t = t.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(r.way(d[0], d[1])), r.room(c[0] + d[0], c[1] + d[1]) && r.get(c[0] + d[0], 0, c[1] + d[1]).is(t.getBlock()));
            r.put(c[0], 0, c[1], t);
        }
    }
}
