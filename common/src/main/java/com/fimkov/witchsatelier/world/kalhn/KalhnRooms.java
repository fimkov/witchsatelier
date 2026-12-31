package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;

/**
 * The inside of one house of Kalhn: its grid, the stair and the beds, and the pieces every room is made of. First come the beds and
 * the stairs; once it is known who lives there ({@link KalhnFolk}) each storey is furnished for them by the class of its rooms:
 * {@link KalhnFamily}, {@link KalhnScholar}, {@link KalhnTraders}, {@link KalhnUpstairs}, {@link KalhnAtelier}.
 * Nothing is put where it would cut off a bed, the stair or any corner of the room from the door.
 * <p>
 * Places are counted from the wall with the door: i along it, j away from it, y from the floor of the storey worked on (-1 are the
 * boards). From 0 to {@link #HEAD} - 1 a room is free; the beams take the topmost of these.
 */
final class KalhnRooms {
    enum Kind { FAMILY, ELDER, SCHOLAR, TRADER, TEACHER }

    static final int STOREY = KalhnTown.STOREY, HEAD = STOREY - 1;
    static final Direction[] WAYS = KalhnTown.WAYS;
    static final Block[] BEDS = {Blocks.WHITE_BED, Blocks.LIGHT_BLUE_BED, Blocks.CYAN_BED, Blocks.GREEN_BED, Blocks.BROWN_BED, Blocks.PURPLE_BED, Blocks.YELLOW_BED, Blocks.RED_BED};
    /** Rugs, and the wool of the same colour that goes under the furniture on them. */
    static final Block[] BROWN = {Blocks.BROWN_CARPET, Blocks.BROWN_WOOL}, GREEN = {Blocks.GREEN_CARPET, Blocks.GREEN_WOOL}, PALE = {Blocks.LIGHT_GRAY_CARPET, Blocks.LIGHT_GRAY_WOOL}, RED = {Blocks.RED_CARPET, Blocks.RED_WOOL},
            GRAY = {Blocks.GRAY_CARPET, Blocks.GRAY_WOOL}, CYAN = {Blocks.CYAN_CARPET, Blocks.CYAN_WOOL}, BLUE = {Blocks.BLUE_CARPET, Blocks.BLUE_WOOL}, WHITE = {Blocks.WHITE_CARPET, Blocks.WHITE_WOOL};
    private static final Block[][] RUGS = {BROWN, GREEN, PALE, RED, GRAY};
    /** What a fireplace or a stove is built of. */
    record Stone(Block whole, Block stairs, Block wall) {}
    static final BlockState AIR = KalhnTown.AIR;

    final KalhnTown town;
    final KalhnTown.H h;
    /** Chance; every storey has its own, so that a change in one changes nothing in the others. */
    Random r;
    private int tries;
    /** From the door into the house, and along the wall with the door (the way i grows). */
    final Direction in, along;
    /** How wide and how deep the room is, where the door is, the column of the stair and its lowest step. */
    final int wide, deep, door, stair, first;
    /** How many stairs lead up, one over the other. */
    final int flights;
    /** Which storey is worked on, 0 at the street. */
    private int storey;
    private final List<int[]> keep = new ArrayList<>();
    Kind kind;
    int shop;

    /** In a {@code manor} the stair is at the end where the door is, so that the other end is the teacher's. */
    KalhnRooms(KalhnTown town, KalhnTown.H h, boolean manor) {
        this.town = town;
        this.h = h;
        r = new Random(h.x0 * 31L + h.z0 * 1009L + 5);
        in = WAYS[h.side].getOpposite();
        along = in.getClockWise();
        boolean x = in.getAxis() == Direction.Axis.X;
        int w = h.x1 - h.x0 - 1, d = h.z1 - h.z0 - 1;
        wide = x ? d : w;
        deep = x ? w : d;
        door = x ? along.getStepZ() > 0 ? h.doorZ - h.z0 - 1 : h.z1 - 1 - h.doorZ : along.getStepX() > 0 ? h.doorX - h.x0 - 1 : h.x1 - 1 - h.doorX;
        stair = door < wide / 2 == manor ? 0 : wide - 1;
        first = deep > STOREY + 1 ? 1 : 0;
        flights = (h.top - h.floor) / STOREY - 1;
    }

    // ------------------------------------------------------------------------------------------------ the grid

    int x(int i, int j) { Direction a = in.getAxis() == Direction.Axis.X ? in : along; return a.getStepX() > 0 ? h.x0 + 1 + (a == in ? j : i) : h.x1 - 1 - (a == in ? j : i); }

    int z(int i, int j) { Direction a = in.getAxis() == Direction.Axis.Z ? in : along; return a.getStepZ() > 0 ? h.z0 + 1 + (a == in ? j : i) : h.z1 - 1 - (a == in ? j : i); }

    int storey() { return storey; }

    /** The one furnished from here on. */
    void storey(int k) { storey = k; }

    /** The uppermost storey, right under the roof. */
    boolean top() { return storey == flights; }

    void put(int i, int y, int j, BlockState s) { town.set(x(i, j), h.floor + 1 + storey * STOREY + y, z(i, j), s); }

    void put(int i, int y, int j, Block b) { put(i, y, j, b.defaultBlockState()); }

    BlockState get(int i, int y, int j) { return town.get(x(i, j), h.floor + 1 + storey * STOREY + y, z(i, j)); }

    boolean free(int i, int y, int j) { BlockState s = get(i, y, j); return s == null || s.isAir(); }

    boolean room(int i, int j) { return i >= 0 && j >= 0 && i < wide && j < deep; }

    Direction way(int di, int dj) { return di > 0 ? along : di < 0 ? along.getOpposite() : dj > 0 ? in : in.getOpposite(); }

    static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** From the wall this place stands at into the room, or null. */
    int[] wall(int i, int j) { return j == deep - 1 ? new int[]{0, -1} : i == 0 ? new int[]{1, 0} : i == wide - 1 ? new int[]{-1, 0} : j == 0 ? new int[]{0, 1} : null; }

    /** Whether there is a window in a wall beside this place. */
    boolean glass(int i, int j) {
        for (int[] d : STEPS) if (pane(i + d[0], 1, j + d[1])) return true;
        return false;
    }

    /** Whether there is glass in this place. */
    boolean pane(int i, int y, int j) { return get(i, y, j).getBlock() instanceof IronBarsBlock; }

    /** The foot and the head of the stair, and what is over its steps: there a hat needs all the room there is. */
    boolean steps(int i, int j) { return i == stair && j <= first + (storey > 0 ? STOREY : HEAD) || i == side() && (j == first || storey > 0 && j >= first + HEAD - 1 && j <= first + STOREY); }

    /** The column beside the stair: below its foot and its head are entered from there, above the rail stands in it. */
    int side() { return stair == 0 ? 1 : wide - 2; }

    boolean chance(double p) { return r.nextDouble() < p; }

    @SafeVarargs
    final <T> T one(T... of) { return of[r.nextInt(of.length)]; }

    List<int[]> cells() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) out.add(new int[]{i, j});
        return out;
    }

    // ------------------------------------------------------------------------------------------------ what must stay free

    /** Nothing may be put here any more. */
    void keep(int i, int j) { keep.add(new int[]{i, j, storey}); }

    boolean kept(int i, int j) {
        if (storey == 0 && i == door && j < 2) return true;
        for (int[] k : keep) if (k[0] == i && k[1] == j && k[2] == storey) return true;
        return false;
    }

    /** The opening in this floor over the stair that comes up through it. */
    private boolean well(int i, int j) { return storey > 0 && i == stair && j > first && j < first + HEAD; }

    /** One can stand here: nothing in the way up to the head, and not over the stairwell. */
    boolean clear(int i, int j) { return bare(i, j) && free(i, 1, j) && !well(i, j); }

    /** Nothing stands on the floor here, but a rug may lie on it. */
    boolean bare(int i, int j) { return free(i, 0, j) || get(i, 0, j).getBlock() instanceof CarpetBlock; }

    /** How many free places of this storey cannot be reached; many, if a bed or the stair cannot. */
    int lost() {
        boolean[][] seen = new boolean[wide][deep];
        List<int[]> q = new ArrayList<>();
        int[] from = storey == 0 ? new int[]{door, 0} : new int[]{stair, first + STOREY};
        q.add(from);
        seen[from[0]][from[1]] = true;
        for (int n = 0; n < q.size(); n++) for (int[] s : STEPS) {
            int i = q.get(n)[0] + s[0], j = q.get(n)[1] + s[1];
            if (room(i, j) && clear(i, j) && !seen[i][j]) { seen[i][j] = true; q.add(new int[]{i, j}); }
        }
        int out = 0;
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) if (clear(i, j) && !seen[i][j]) out++;
        if (storey < flights && !seen[side()][first]) out += 100;
        for (int i = 0; i < wide; i++) for (int j = 0; j < deep; j++) {
            if (!(get(i, 0, j).getBlock() instanceof BedBlock) || get(i, 0, j).getValue(BedBlock.PART) != BedPart.HEAD) continue;
            Direction foot = get(i, 0, j).getValue(BedBlock.FACING).getOpposite();
            boolean ok = false;
            for (int[] f : STEPS) if (way(f[0], f[1]) == foot) for (int[] s : STEPS) for (int k = 0; k < 2; k++) {
                int a = i + f[0] * k + s[0], b = j + f[1] * k + s[1];
                // near enough to the pillow to lie down
                ok |= room(a, b) && seen[a][b] && Math.hypot(a - i, b - j) < 1.5;
            }
            if (!ok) out += 100;
        }
        return out;
    }

    /** Whether something can stand on the floor here, on a rug too: every one of the places is free, and all can still get everywhere. */
    boolean fits(int[]... at) {
        for (int[] c : at) if (!room(c[0], c[1]) || !bare(c[0], c[1]) || kept(c[0], c[1]) || well(c[0], c[1])) return false;
        int before = lost();
        BlockState[] was = new BlockState[at.length];
        for (int n = 0; n < at.length; n++) was[n] = get(at[n][0], 0, at[n][1]);
        for (int[] c : at) put(c[0], 0, c[1], Blocks.BARREL);
        boolean ok = lost() <= before;
        for (int n = 0; n < at.length; n++) put(at[n][0], 0, at[n][1], was[n]);
        return ok;
    }

    // ------------------------------------------------------------------------------------------------ a place for a group

    /** What a group needs of the wall behind it. */
    enum Wall { ANY, BLANK, WINDOW }

    /**
     * A piece of the floor at a wall, to put a group of things on that belong together: a counts along the wall from the left as one
     * looks at it from the room, b from the wall into the room.
     */
    final class Spot {
        final int i, j, wide, deep;
        final int[] out;

        private Spot(int i, int j, int[] out, int wide, int deep) { this.i = i; this.j = j; this.out = out; this.wide = wide; this.deep = deep; }

        /** From left to right along the wall. */
        private int[] right() { boolean turn = way(out[0], out[1]).getCounterClockWise() == way(out[1], out[0]); return turn ? new int[]{out[1], out[0]} : new int[]{-out[1], -out[0]}; }

        int i(int a, int b) { return i + a * right()[0] + b * out[0]; }

        int j(int a, int b) { return j + a * right()[1] + b * out[1]; }

        void put(int a, int y, int b, BlockState s) { KalhnRooms.this.put(i(a, b), y, j(a, b), s); }

        void put(int a, int y, int b, Block s) { put(a, y, b, s.defaultBlockState()); }

        boolean free(int a, int y, int b) { return KalhnRooms.this.free(i(a, b), y, j(a, b)); }

        boolean glass(int a) { return KalhnRooms.this.glass(i(a, 0), j(a, 0)); }

        /** Away from the wall, and to the right along it. */
        Direction into() { return way(out[0], out[1]); }

        Direction right(int by) { int[] q = right(); return way(by * q[0], by * q[1]); }

        /** Whether its middle is at the wall across from the door, at the one with the door, or at one beside it. */
        boolean across() { return out[1] < 0; }

        boolean atDoor() { return out[1] > 0; }

        /** How far its middle is from the middle of its wall. */
        double off() { return out[0] == 0 ? Math.abs((i(0, 0) + i(wide - 1, 0) - KalhnRooms.this.wide + 1) / 2.0) : Math.abs((j(0, 0) + j(wide - 1, 0) - KalhnRooms.this.deep + 1) / 2.0); }

        /** How far its middle is from the door. */
        double fromDoor() { return Math.hypot((i(0, 0) + i(wide - 1, deep - 1)) / 2.0 - door, (j(0, 0) + j(wide - 1, deep - 1)) / 2.0); }

        /** Nothing is put before it from now on, {@code b} deep. */
        void ahead(int b) { for (int a = 0; a < wide; a++) for (int n = 0; n < b; n++) if (room(i(a, deep + n), j(a, deep + n))) keep(i(a, deep + n), j(a, deep + n)); }
    }

    /**
     * The best place at a wall for a group so many wide and so deep, with {@code before} rows of free floor ahead of it, or null where
     * there is none. Of all that will do it is the one for which {@code worse} is least.
     */
    Spot spot(int wide, int deep, int before, Wall behind, ToDoubleFunction<Spot> worse) {
        Spot best = null;
        double least = Double.MAX_VALUE;
        for (int[] c : cells()) for (int[] o : STEPS) {
            if (room(c[0] - o[0], c[1] - o[1])) continue;
            Spot s = new Spot(c[0], c[1], o, wide, deep);
            boolean ok = room(s.i(wide - 1, 0), s.j(wide - 1, 0));
            for (int a = 0; a < wide && ok; a++) {
                ok = behind == Wall.ANY || s.glass(a) == (behind == Wall.WINDOW);
                for (int b = deep; b < deep + before && ok; b++) ok = room(s.i(a, b), s.j(a, b)) && clear(s.i(a, b), s.j(a, b));
            }
            if (!ok) continue;
            double w = worse.applyAsDouble(s);
            if (w >= least) continue;
            int[][] all = new int[wide * deep][];
            for (int a = 0; a < wide; a++) for (int b = 0; b < deep; b++) all[a * deep + b] = new int[]{s.i(a, b), s.j(a, b)};
            if (!fits(all)) continue;
            least = w;
            best = s;
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------------ beds and stairs

    /** The stairs and the beds; what else is to stand there depends on who moves in. */
    void lodge() {
        stairs();
        storey = 1;
        int area = wide * deep, want = area <= 42 ? 2 : area <= 56 ? 3 : 4;
        Block bed = one(BEDS);
        while (h.beds.size() < want) {
            int[] best = null;
            double most = -99;
            // the head to a wall, in a corner before all, and side by side with room for a stand between
            for (int[] c : cells()) for (int[] f : STEPS) {
                int i = c[0], j = c[1], a = i + f[0], b = j + f[1];
                if (room(i - f[0], j - f[1]) || !room(a, b)) continue;
                double v = r.nextDouble() + 0.2 * Math.abs(i - stair);
                if (!room(i + f[1], j + f[0]) || !room(i - f[1], j - f[0])) v += 3;
                if (glass(i, j)) v -= 1;
                for (int[] q : h.beds) for (int d = -2; d <= 2; d++) if (q[0] == x(i + d * f[1], j + d * f[0]) && q[1] == z(i + d * f[1], j + d * f[0])) v += Math.abs(d) == 2 ? 2 : -3;
                if (v <= most || !fits(c, new int[]{a, b})) continue;
                bed(bed, i, j, f);
                boolean ok = lost() < 100;
                put(i, 0, j, AIR);
                put(a, 0, b, AIR);
                if (ok) { most = v; best = new int[]{i, j, f[0], f[1]}; }
            }
            if (best == null) break;
            int[] f = {best[2], best[3]};
            bed(bed, best[0], best[1], f);
            Direction q = way(f[0], f[1]);
            h.beds.add(new int[]{x(best[0], best[1]), z(best[0], best[1]), q.getStepX(), q.getStepZ(), storey * STOREY});
            if (chance(0.3)) bed = one(BEDS);
        }
        storey = 0;
    }

    /** A bed with its head here and its foot the way {@code f}. */
    void bed(Block bed, int i, int j, int[] f) {
        BlockState s = bed.defaultBlockState().setValue(BedBlock.FACING, way(-f[0], -f[1]));
        put(i, 0, j, s.setValue(BedBlock.PART, BedPart.HEAD));
        put(i + f[0], 0, j + f[1], s.setValue(BedBlock.PART, BedPart.FOOT));
    }

    /**
     * The stairs, one over the other along a side wall, each a step for every block and then a landing at the far wall. One comes up
     * there, walks round by the rail and goes on from over the foot of the last.
     */
    void stairs() {
        for (int k = 0; k < flights; k++) {
            int s = stair, g = side();
            Direction to = way(g - s, 0);
            storey = k;
            for (int n = 0; n < STOREY; n++) {
                put(s, n, first + n, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in));
                if (n > 0 && n < HEAD) put(s, HEAD, first + n, AIR);
                if (k > 0) continue;
                // below, a cupboard as high as the stair leaves room for
                if (n > 0) put(s, n - 1, first + n, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, in.getOpposite()));
                for (int y = 0; y < n - 1; y++) put(s, y, first + n, n == HEAD && y == 1 ? candles(2) : n == HEAD && y == 2 ? AIR : n == 2 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState() : barrel(to));
            }
            storey = k + 1;
            for (int n = 1; n < HEAD; n++) put(g, 0, first + n, Blocks.SPRUCE_FENCE);
            for (int n = 0; n <= STOREY; n++) keep(s, first + n);
            if (first > 0) keep(s, 0);
            keep(g, first + STOREY);
            keep(g, first + HEAD);
            keep(g, first);
            // no stair goes on from the last floor: there the rail closes the end of the opening too
            if (k == flights - 1) put(s, 0, first, Blocks.SPRUCE_FENCE);
        }
        storey = 0;
    }

    // ------------------------------------------------------------------------------------------------ things

    static BlockState facing(Block b, Direction to) { return b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, to); }

    static BlockState barrel(Direction to) { return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, to); }

    static BlockState board() { return Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP); }

    static BlockState candles(int n) { return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true); }

    static BlockState water(int level) { return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, level); }

    static BlockState lit(Block furnace, Direction to) { return facing(furnace, to).setValue(AbstractFurnaceBlock.LIT, true); }

    static BlockState lamp() { return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true); }

    /** A chair whose back is toward {@code back}. */
    static BlockState chair(Direction back) { return Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back); }

    static BlockState stool() { return ModBlocks.STOOL.get().defaultBlockState(); }

    static BlockState inkwell() { return ModBlocks.INKWELL.get().defaultBlockState(); }

    /** A log or a bale whose end looks into the room. */
    static BlockState lying(Block b, Direction to) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, to.getAxis()); }

    /** A stair upside down whose back is at {@code back}. */
    static BlockState under(Block stairs, Direction back) { return facing(stairs, back).setValue(StairBlock.HALF, Half.TOP); }

    static BlockState slab(Block of, SlabType type) { return of.defaultBlockState().setValue(SlabBlock.TYPE, type); }

    /** A trapdoor that is open lies flat at the wall it looks away from. */
    static BlockState panel(Block trap, Direction into) { return facing(trap, into).setValue(TrapDoorBlock.OPEN, true); }

    /** A closed one is a thin shelf at the wall, its top as high as the top of the block. */
    static BlockState ledge(Block trap, Direction into) { return facing(trap, into).setValue(TrapDoorBlock.HALF, Half.TOP); }

    static BlockState ledge(Direction into) { return ledge(Blocks.SPRUCE_TRAPDOOR, into); }

    static BlockState hanging(Block banner, Direction into) { return banner.defaultBlockState().setValue(WallBannerBlock.FACING, into); }

    static BlockState jug(Direction to) { return facing(Blocks.DECORATED_POT, to); }

    static BlockState leaves(Block of) { return of.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true); }

    /** A case with books in those of its six places where {@code there} says so. */
    static BlockState books(Direction to, BooleanSupplier there) {
        BlockState s = facing(Blocks.CHISELED_BOOKSHELF, to);
        for (BooleanProperty p : ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES) s = s.setValue(p, there.getAsBoolean());
        return s;
    }

    BlockState books(Direction to, double full) { return books(to, () -> chance(full)); }

    BlockState vial() { return ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + r.nextInt(3)).setValue(InkVialBlock.INK, one(InkVialBlock.INK.getPossibleValues().toArray(new InkType[0]))); }

    BlockState hat() { return ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, r.nextInt(3)); }

    BlockState herbs() { return ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, r.nextInt(4)); }

    BlockState plant() { return one(Blocks.POTTED_FERN, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_RED_TULIP, Blocks.POTTED_AZALEA, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_ALLIUM, Blocks.POTTED_OXEYE_DAISY).defaultBlockState(); }

    BlockState pot() { return one(Blocks.FLOWER_POT.defaultBlockState(), plant(), candles(1 + r.nextInt(3)), plant()); }

    // ------------------------------------------------------------------------------------------------ shared groups

    /** The boards of this storey, but not over the stairs. */
    void floor(Block boards) { for (int[] c : cells()) if (!well(c[0], c[1]) && !get(c[0], -1, c[1]).is(Blocks.SPRUCE_STAIRS)) put(c[0], -1, c[1], boards); }

    /** Timbers under the ceiling from wall to wall; those that would be in the way over the stair end at a trimmer beside it. */
    void beams() {
        for (int j = 0; j < deep; j++) for (int i = 0; i < wide; i++) {
            if (j % 3 != 1 && (i != side() || top()) || i == stair && !top() && j >= first && j <= first + HEAD || !free(i, HEAD - 1, j)) continue;
            put(i, HEAD - 1, j, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        }
    }

    /**
     * A table {@code most} long, or as long as there is room for, as near to the middle as can be, with {@code on} on each part of it
     * and seats at its first {@code seats} parts, on both sides or on one.
     */
    boolean table(int most, int seats, boolean both, IntFunction<BlockState> on) {
        for (int len = most; len > 0; len--) {
            double best = 99;
            int[][] top = null;
            int[] seat = null;
            for (int[] c : cells()) for (int turn = 0; turn < 2; turn++) {
                int di = turn == 0 ? 1 : 0, dj = 1 - di;
                double d = Math.hypot(c[0] + (len - 1) * di / 2.0 - (wide - 1) / 2.0, c[1] + (len - 1) * dj / 2.0 - (deep - 1) / 2.0);
                if (d >= best) continue;
                List<int[]> all = new ArrayList<>();
                for (int n = 0; n < len; n++) all.add(new int[]{c[0] + n * di, c[1] + n * dj});
                for (int n = 0; n < len; n++) { all.add(new int[]{c[0] + n * di + dj, c[1] + n * dj + di}); all.add(new int[]{c[0] + n * di - dj, c[1] + n * dj - di}); }
                if (!fits(all.toArray(new int[0][]))) continue;
                best = d;
                top = all.subList(0, len).toArray(new int[0][]);
                seat = new int[]{dj, di};
            }
            if (top == null) continue;
            for (int n = 0; n < top.length; n++) {
                put(top[n][0], 0, top[n][1], ModBlocks.HOUSE_TABLE.get());
                BlockState o = on.apply(n);
                if (o != null) put(top[n][0], 1, top[n][1], o);
            }
            for (int n = 0; n < Math.min(seats, top.length); n++) for (int s = -1; s <= 1; s += 2) {
                if (!both && s > 0) continue;
                int[] c = {top[n][0] + s * seat[0], top[n][1] + s * seat[1]};
                if (fits(c)) put(c[0], 0, c[1], (n + s & 2) == 0 ? stool() : chair(way(s * seat[0], s * seat[1])));
            }
            return true;
        }
        return false;
    }

    /** Bundles of herbs right under the boards, each in the place of a piece of a beam, over so many of the places at a wall. */
    void dry(double full) {
        for (int[] c : cells()) if (wall(c[0], c[1]) != null && c[0] != stair && chance(full) && get(c[0], HEAD - 1, c[1]).is(Blocks.DARK_OAK_SLAB) && free(c[0], HEAD - 2, c[1]) && !get(c[0], HEAD, c[1]).isAir() && !glass(c[0], c[1])) put(c[0], HEAD - 1, c[1], herbs());
    }

    /**
     * Lanterns until there is no place to stand where the eyes get less light than {@code want} from the next lamp, each where it helps
     * most: on a cask, or under the ceiling, better between the beams than in one, well apart from the others and never over the stair.
     */
    void light(int want) {
        for (int n = 0; n < 6; n++) {
            List<int[]> lamps = new ArrayList<>(), dim = new ArrayList<>();
            for (int[] c : cells()) for (int y = 0; y < HEAD; y++) { int s = get(c[0], y, c[1]).getLightEmission(); if (s > want) lamps.add(new int[]{c[0], y, c[1], s}); }
            for (int[] c : cells()) if (clear(c[0], c[1]) && lamps.stream().noneMatch(l -> lights(l, c, want))) dim.add(c);
            int[] best = null;
            double most = 1;
            for (int[] c : cells()) {
                boolean cask = c[0] != stair && get(c[0], 0, c[1]).is(Blocks.BARREL) && (free(c[0], 1, c[1]) || get(c[0], 1, c[1]).getBlock() instanceof FlowerPotBlock);
                boolean beam = get(c[0], HEAD - 1, c[1]).is(Blocks.DARK_OAK_SLAB);
                if (!cask && (c[0] == stair || steps(c[0], c[1]) || !free(c[0], HEAD - 1, c[1]) && !beam || !free(c[0], HEAD - 2, c[1]) || !get(c[0], HEAD, c[1]).isSolid() || lamps.stream().anyMatch(l -> l[1] > 1 && far(l[0], l[2], c) < 3))) continue;
                int[] lamp = {c[0], cask ? 1 : HEAD - 1, c[1], 15};
                double v = cask ? 1 : !beam && wall(c[0], c[1]) == null ? 0.5 : 0;
                for (int[] d : dim) if (lights(lamp, d, want)) v++;
                if (v > most) { most = v; best = lamp; }
            }
            if (best == null) return;
            put(best[0], best[1], best[2], best[1] == 1 ? Blocks.LANTERN.defaultBlockState() : lamp());
        }
    }

    private static int far(int i, int j, int[] c) { return Math.abs(i - c[0]) + Math.abs(j - c[1]); }

    private static boolean lights(int[] lamp, int[] c, int want) { return lamp[3] - far(lamp[0], lamp[2], c) - Math.abs(lamp[1] - 1) >= want; }

    /** A rug, whole and never in pieces: the largest there is room for near the middle. On the ground floor the table may stand on it. */
    void rug() {
        int[] best = null;
        double most = 0;
        for (int[] c : cells()) for (int w = 2; w < 6; w++) for (int d = 2; d < 6; d++) {
            double v = w * d - 1.5 * w * d / 9 * Math.hypot(c[0] + (w - wide) / 2.0, c[1] + (d - deep) / 2.0);
            if (v <= most || Math.abs(w - d) > 2) continue;
            boolean ok = true;
            for (int i = c[0]; i < c[0] + w && ok; i++) for (int j = c[1]; j < c[1] + d && ok; j++) ok = room(i, j) && !kept(i, j) && (bare(i, j) && !well(i, j) || seat(i, j));
            if (ok) { most = v; best = new int[]{c[0], c[1], c[0] + w - 1, c[1] + d - 1}; }
        }
        if (best != null) rug(one(RUGS), best[0], best[1], best[2], best[3]);
    }

    /** A rug from here to there; what stands on it already keeps standing. */
    void rug(Block[] of, int i0, int j0, int i1, int j1) {
        for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) if (room(i, j)) {
            if (seat(i, j)) put(i, -1, j, of[1]);
            else if (bare(i, j) && !well(i, j)) put(i, 0, j, of[0]);
        }
    }

    /** A table or a seat that a rug may go on under: downstairs only, for upstairs the wool would show in the ceiling below. */
    private boolean seat(int i, int j) {
        BlockState s = get(i, 0, j);
        return storey == 0 && i != stair && !get(i, -1, j).is(Blocks.STONE_BRICKS) && (s.is(ModBlocks.HOUSE_TABLE.get()) || s.is(ModBlocks.STOOL.get()) || s.is(Blocks.SPRUCE_STAIRS) || s.is(Blocks.OAK_STAIRS) || s.is(Blocks.DARK_OAK_STAIRS));
    }

    // ------------------------------------------------------------------------------------------------ who furnishes what

    void furnish(Kind kind, int shop) {
        this.kind = kind;
        this.shop = shop;
        tries++;
        for (int k = 0; k <= flights; k++) {
            storey = k;
            r = new Random(h.x0 * 31L + h.z0 * 1009L + 5 + 7919L * (k + 1) + 104729L * tries);
            switch (kind) {
                case FAMILY, ELDER -> { if (k == 0) KalhnFamily.furnish(this); else KalhnUpstairs.furnish(this); }
                case SCHOLAR -> { if (k == 1) KalhnUpstairs.furnish(this); else KalhnScholar.furnish(this); }
                case TRADER -> { if (k == 0 || k == 2) KalhnTraders.furnish(this); else KalhnUpstairs.furnish(this); }
                case TEACHER -> { if (k < 2) KalhnAtelier.furnish(this); else KalhnScholar.furnish(this); }
            }
        }
        chest();
    }

    /** Everybody has a chest somewhere for what they own: where none stands yet one is put in, for a barrel if need be. */
    private void chest() {
        for (storey = 0; storey <= flights; storey++) for (int[] c : cells()) if (get(c[0], 0, c[1]).is(Blocks.CHEST)) { storey = 0; return; }
        for (int pass = 0; pass < 2; pass++) for (storey = flights; storey >= 0; storey--) for (int[] c : cells()) {
            int[] o = wall(c[0], c[1]);
            boolean cask = get(c[0], 0, c[1]).is(Blocks.BARREL);
            if (o == null || !room(c[0] + o[0], c[1] + o[1]) || !clear(c[0] + o[0], c[1] + o[1]) && pass == 0 || pass == 0 && !fits(c) || pass == 1 && (!cask || c[0] == stair)) continue;
            put(c[0], 0, c[1], facing(Blocks.CHEST, way(o[0], o[1])));
            if (get(c[0], 1, c[1]).is(Blocks.BARREL)) put(c[0], 1, c[1], AIR);
            storey = 0;
            return;
        }
        storey = 0;
    }

    /** Takes everything out again but the beds, and builds the stairs anew. */
    void strip() {
        // the boards by the door never change
        Block boards = get(door, -1, 0).getBlock();
        floor(boards);
        for (storey = 0; storey <= flights; storey++) for (int[] c : cells()) for (int y = 0; y < HEAD; y++) if (!(get(c[0], y, c[1]).getBlock() instanceof BedBlock)) put(c[0], y, c[1], AIR);
        storey = 0;
        keep.clear();
        stairs();
    }
}
