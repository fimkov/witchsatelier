package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.SlateBoardBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.world.kalhn.KalhnRooms.Kind;
import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

import static com.fimkov.witchsatelier.world.kalhn.KalhnRooms.*;

/**
 * The manor of a teacher: below a long table with stools on both sides, the slate on the end wall, books; the stair at the other end,
 * where the door is, and over that the beds of the teacher and the pupils with a corner to sit in. Here a counts from the wall with
 * the slate to that with the stair, j from the wall with the door as everywhere.
 */
final class KalhnAtelier {
    private final KalhnRooms r;
    /** How long the room is, and the way from the slate to the class. */
    private final int long0;
    private final Direction on;

    private KalhnAtelier(KalhnRooms r) {
        this.r = r;
        long0 = r.wide;
        on = r.stair == 0 ? r.along.getOpposite() : r.along;
    }

    /** Whether this house will do for one: long enough, and the door in a long wall, clear of the stair. */
    static boolean will(H h) {
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1, wide = h.side < 2 ? d : w, deep = h.side < 2 ? w : d;
        int at = Math.min(h.side < 2 ? h.door - h.z0 : h.door - h.x0, h.side < 2 ? h.z1 - h.door : h.x1 - h.door) - 1;
        return wide >= 10 && deep >= 7 && at > 0;
    }

    /** A house for a teacher from the beginning on: people look for their seats and beds in it before the others furnish theirs. */
    static KalhnRooms settle(KalhnTown town, H h) {
        KalhnRooms r = new KalhnRooms(town, h, true);
        r.stairs();
        // its windows first, or one could still open behind a hanging or a shelf
        new KalhnHouse(town).light(h);
        r.furnish(Kind.TEACHER, 0);
        return r;
    }

    static void furnish(KalhnRooms r) {
        KalhnAtelier a = new KalhnAtelier(r);
        if (r.storey() == 0) a.hall(); else a.home();
    }

    private int i(int a) { return r.stair == 0 ? long0 - 1 - a : a; }

    private void put(int a, int y, int j, BlockState s) { r.put(i(a), y, j, s); }

    private void put(int a, int y, int j, Block b) { r.put(i(a), y, j, b.defaultBlockState()); }

    /**
     * The hall: the slate in its frame with the lectern beside it, the long table with sheets and ink for everybody, and at the other
     * end, by the fire, what this teacher is known for; no two of them are known for the same.
     */
    private void hall() {
        int mid = (r.deep - 1) / 2, end = Math.min(long0 - 5, 6), craft = r.town.ateliers.size();
        KalhnScholar s = new KalhnScholar(r);
        s.cloth = CLOTHS[craft % CLOTHS.length];
        s.boards();
        r.beams();
        slate(s, mid);
        List<int[]> seats = new ArrayList<>();
        for (int a = 3; a <= end; a++) for (int j = 0; j < 2; j++) {
            put(a, 0, mid + j, ModBlocks.ATELIER_TABLE.get());
            put(a, 1, mid + j, (a + j) % 2 == 1 ? facing(ModBlocks.DRAWING_SHEET.get(), j == 0 ? r.in : r.in.getOpposite()) : a % 3 == 1 ? candles(3) : j == 0 ? inkwell() : r.vial());
            int q = j == 0 ? mid - 1 : mid + 2;
            put(a, 0, q, stool());
            seats.add(new int[]{r.x(i(a), q), r.z(i(a), q), (int) (j == 0 ? r.in : r.in.getOpposite()).toYRot()});
        }
        // the lamps over the table, their light kept clear of the heads
        for (int a = 3; a <= end; a += end - 3) put(a, HEAD - 1, mid, lamp());
        // the teacher walks up and down before the slate, and the class comes in behind the stools
        for (int j = mid - 1; j <= mid + 2; j++) for (int a = 1; a < 3; a++) r.keep(i(a), j);
        r.rug(RUG[craft % RUG.length], Math.min(i(2), i(end + 1)), mid - 1, Math.max(i(2), i(end + 1)), mid + 2);
        s.fire(new String[]{"Bc#fB", "C###B", "B#.#C", "b#F#b"}, new String[]{"c#f", "###", "#.#", "#F#"});
        switch (craft % 5) {
            // books
            case 0 -> { s.books(); s.books(); }
            // inks
            case 1 -> { bench(s, new String[]{"vvfvv", "sssss", "vcivv", "bTGTb"}, new String[]{"vfv", "sss", "vci", "bGb"}, new String[]{"vf", "ss", "iv", "bG"}); }
            // herbs
            case 2 -> { bench(s, new String[]{"HvfvH", " sss ", "evcfe", "KTTTb"}, new String[]{"vvf", "sss", "vec", "KTb"}, new String[]{"Hv", " s", "fe", "Kb"}); r.dry(0.6); }
            // charts of the sky and the sea
            case 3 -> { bench(s, new String[]{"     ", "n n n", " c a ", "bmbbb"}, new String[]{"   ", "n n", " c ", "bmb"}, new String[]{"oc", "oo", "bm"}); }
            // the making of things
            default -> { bench(s, new String[]{"jcfvt", "sssss", "g  ci", "blYTb"}, new String[]{"tcf", "sss", "g c", "bYl"}, new String[]{"tc", "ss", " c", "lY"}); }
        }
        s.nook();
        if (craft % 5 > 0) s.books();
        s.divide();
        hang(s);
        s.rest(4);
        s.finish();
        r.town.ateliers.add(new KalhnTown.Atelier(r.h, new int[]{r.x(i(1), mid), r.z(i(1), mid)}, on.toYRot(), seats));
    }

    private static final Block[] CLOTHS = {Blocks.RED_WALL_BANNER, Blocks.CYAN_WALL_BANNER, Blocks.GREEN_WALL_BANNER, Blocks.BLUE_WALL_BANNER, Blocks.BROWN_WALL_BANNER};
    private static final Block[][] RUG = {{Blocks.RED_CARPET, Blocks.RED_WOOL}, {Blocks.CYAN_CARPET, Blocks.CYAN_WOOL}, {Blocks.GREEN_CARPET, Blocks.GREEN_WOOL}, {Blocks.BLUE_CARPET, Blocks.BLUE_WOOL}, {Blocks.BROWN_CARPET, Blocks.BROWN_WOOL}};

    private static void bench(KalhnScholar s, String[]... of) { s.scene(1.5, KalhnScholar.away(), of); }

    /** The slate, four wide, or less where a window is in its way, and two high, books under it and a beam over it, and on either hand a press that reaches to the ceiling. */
    private void slate(KalhnScholar s, int mid) {
        boolean flip = on.getClockWise() == r.in;
        int from = mid - 1, to = mid + 2;
        if (r.glass(i(0), from)) from++;
        if (r.glass(i(0), to)) to--;
        for (int j = 0; j < r.deep; j++) {
            if (j >= from && j <= to) {
                put(0, 0, j, s.shelf(on, 0.8));
                // left as one looks at it from the class
                for (int y = 1; y < 3; y++) put(0, y, j, ModBlocks.SLATE_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, on)
                        .setValue(SlateBoardBlock.LEFT, flip ? j < to : j > from).setValue(SlateBoardBlock.RIGHT, flip ? j > from : j < to).setValue(SlateBoardBlock.UP, y == 1).setValue(SlateBoardBlock.DOWN, y == 2));
                put(0, 3, j, s.sign('=', on));
                continue;
            }
            if (!r.fits(new int[]{i(0), j})) continue;
            boolean next = j == from - 1 || j == to + 1, glass = r.glass(i(0), j);
            String up = glass ? "bf " : next ? "bBCB" : j == 0 ? "bjsf" : "bhsv";
            for (int y = 0; y < up.length(); y++) if (up.charAt(y) != ' ') put(0, y, j, s.sign(up.charAt(y), on));
        }
        for (int j : new int[]{mid + 3, mid - 2}) if (r.fits(new int[]{i(2), j})) { put(2, 0, j, facing(Blocks.LECTERN, on)); break; }
    }

    /** Hangings in the colour of the house on the naked wall behind the stools. */
    private void hang(KalhnScholar s) {
        for (int j : new int[]{0, r.deep - 1}) for (int a = 2; a < long0 - 1; a += 2) {
            int i = i(a);
            if (r.glass(i, j) || !r.free(i, 1, j) || !r.free(i, 2, j) || j == 0 && Math.abs(i - r.door) < 2) continue;
            r.put(i, 2, j, s.sign('n', j == 0 ? r.in : r.in.getOpposite()));
        }
    }

    /**
     * Upstairs the pupils sleep in a row at the one end, each under a hanging of their own colour, and the teacher behind a screen of
     * shelves by the wall with the door; by the stair there is a fire, a desk and what all of them wear.
     */
    private void home() {
        KalhnScholar s = new KalhnScholar(r);
        r.beams();
        int[] f = {i(1) - i(0), 0};
        int d = r.deep - 1, n = 0;
        for (int[] b : new int[][]{{4, 0}, {0, d}, {0, d - 2}, {0, d - 4}}) {
            Block[] own = OWN[(n + r.town.ateliers.size()) % OWN.length];
            r.bed(own[0], i(b[0]), b[1], f);
            r.h.beds.add(new int[]{r.x(i(b[0]), b[1]), r.z(i(b[0]), b[1]), on.getStepX(), on.getStepZ(), STOREY});
            if (n++ == 0) continue;
            s.cloth = own[1];
            if (!r.glass(i(0), b[1])) put(0, 2, b[1], s.sign('n', on));
            // a stand with what each of them holds dear
            if (!r.fits(new int[]{i(0), b[1] - 1})) continue;
            put(0, 0, b[1] - 1, barrel(on));
            put(0, 1, b[1] - 1, n == 2 ? candles(2) : n == 3 ? s.sign('t', on) : s.sign('f', on));
        }
        for (int j = 0; j < 2; j++) {
            for (int y = 0; y < 3 - j; y++) put(3, y, j, s.sign('B', on.getOpposite()));
            put(3, 3, j, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, r.in.getAxis()));
        }
        put(3, 2, 1, candles(3));
        r.rug(RUG[r.town.ateliers.size() % RUG.length], Math.min(i(2), i(3)), 2, Math.max(i(2), i(3)), d - 1);
        // and a corner to sit in of an evening
        s.fire(new String[]{"c#f", "###", "#.#", "#F#"});
        s.scene(1, KalhnScholar.away(), new String[]{"    ", "    ", "hfch", "bxbb"}, new String[]{"   ", "   ", "hcf", "bxb"}, new String[]{"  ", "  ", "hf", "bx"});
        s.desk(new String[]{"vfB", "ssC", "izB", "TTb"}, new String[]{"  ", "  ", "iz", "TT"});
        s.books();
        s.island(2, 1, ModBlocks.HOUSE_TABLE.get(), k -> k == 0 ? candles(3) : r.plant(), RUG[r.town.ateliers.size() % RUG.length]);
        s.nook();
        s.rest(3);
        s.finish();
    }

    /** The colours of those who sleep here: the bed and what hangs over it. */
    private static final Block[][] OWN = {{Blocks.CYAN_BED, Blocks.CYAN_WALL_BANNER}, {Blocks.RED_BED, Blocks.RED_WALL_BANNER}, {Blocks.GREEN_BED, Blocks.GREEN_WALL_BANNER}, {Blocks.PURPLE_BED, Blocks.PURPLE_WALL_BANNER}, {Blocks.YELLOW_BED, Blocks.YELLOW_WALL_BANNER}};
}
