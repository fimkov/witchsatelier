package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.block.SlateBoardBlock;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;

/** The great watchtower on top of the town, the sea wall with its bastions round it, and the gate to the quay. */
final class KalhnTower extends KalhnPart {
    KalhnTower(KalhnTown town) {
        super(town);
        // the wall is the first that is built after the streets, and goes on from their chance
        rnd = town.rnd;
    }

    private BlockState rampart(int x, int y, int z) {
        double t = hash(x + y * 19, z + y * 7, 60);
        if (y < 3 && t < 0.35) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        double a = Math.atan2(z - C, x - C) * 14, patch = noise(a, y / 5.0, 61);
        if (patch > 0.74) return (t < 0.7 ? Blocks.STONE_BRICKS : Blocks.ANDESITE).defaultBlockState();
        return (patch < 0.16 ? t < 0.8 ? Blocks.SMOOTH_SANDSTONE : Blocks.CALCITE : t < 0.84 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE).defaultBlockState();
    }

    void seaWall() {
        int top = 11;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) if (use[at(x, z)] == KalhnTown.WALL) {
            double q = rr[at(x, z)] - KalhnTown.RIM;
            for (int y = LOW; y <= top; y++) set(x, y, z, rampart(x, y, z));
            if (q > 2.1) {
                double a = Math.atan2(z - C, x - C) * KalhnTown.RIM;
                boolean merlon = Math.floorMod((int) Math.floor(a), 4) < 2;
                set(x, top + 1, z, rampart(x, top + 1, z));
                if (merlon) set(x, top + 2, z, rampart(x, top + 2, z));
            }
        }
        // round bastions with slate caps
        for (int k = 0; k < 11; k++) {
            double a = Math.PI / 2 + (k + 0.5) * 2 * Math.PI / 11 + (rnd.nextDouble() - 0.5) * 0.2;
            double r = 60;
            while (r < 110 && rr[at((int) (C + Math.cos(a) * r), (int) (C + Math.sin(a) * r))] < KalhnTown.RIM + 1.6) r += 0.5;
            bastion(C + Math.cos(a) * r, C + Math.sin(a) * r, 4.6 + rnd.nextDouble() * 1.2, 15 + rnd.nextInt(5), chance(0.6));
        }
    }

    void bastion(double cx, double cz, double rad, int top, boolean capped) {
        bastions.add(new double[]{cx, cz, rad, top});
        for (int x = (int) (cx - rad - 2); x <= cx + rad + 2; x++) for (int z = (int) (cz - rad - 2); z <= cz + rad + 2; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz);
            for (int y = LOW; y <= top; y++) if (d < rad + Math.max(0, 1.5 - y * 0.25) * 0.8) set(x, y, z, rampart(x, y, z));
            if (d < rad + 0.9 && d >= rad - 1) { set(x, top + 1, z, rampart(x, top, z)); if (Math.floorMod((int) (Math.atan2(z + 0.5 - cz, x + 0.5 - cx) * rad), 3) != 0 || capped) set(x, top + 2, z, rampart(x, top, z)); }
            if (capped) cone(x, z, d, rad + 1.4, top + 3, 1.25);
        }
    }

    /** One column of a pointed slate roof. */
    void cone(int x, int z, double d, double rad, int y0, double steep) {
        if (d >= rad) return;
        int h = (int) ((rad - d) * steep);
        for (int y = Math.max(0, h - 2); y <= h; y++) set(x, y0 + y, z, hash(x + y, z, 70) < 0.7 ? Blocks.DEEPSLATE_TILES : Blocks.TUFF_BRICKS);
    }

    /** How far its walls stand from the middle at this height over its foot: it narrows evenly all the way up. */
    private static double girth(double up) { return 11 - 4 * Math.min(1, Math.max(0, up / 92)); }

    /** The great watchtower: a smooth pale shaft with few small windows and a domed lantern on top, as a lighthouse has. */
    void tower() {
        int y0 = 35, high = 92;
        for (int y = y0 - 3; y <= y0 + high; y++) {
            double r = girth(y - y0) + Math.max(0, 5 - (y - y0)) * 0.3;
            for (int x = C - 15; x < C + 15; x++) for (int z = C - 15; z < C + 15; z++) {
                double dx = x + 0.5 - C, dz = z + 0.5 - C, d = Math.hypot(dx, dz);
                if (d > r) continue;
                if (d < r - 2.2) { set(x, y, z, (y - y0) % 8 == 0 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR); continue; }
                double g = hash(x + y * 11, z - y * 5, 80), stain = noise(Math.atan2(dz, dx) * 4, y / 14.0, 81);
                set(x, y, z, stain > 0.86 && g < 0.4 ? Blocks.POLISHED_DIORITE : stain < 0.2 && g < 0.4 ? Blocks.SMOOTH_SANDSTONE : g < 0.95 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE);
            }
            // small windows, few of them, which climb round the shaft with the stair within
            int row = Math.floorDiv(y - y0 - 5, 8), in = Math.floorMod(y - y0 - 5, 8);
            if (y > y0 + 4 && y < y0 + high - 4 && in < 2) for (int k = 0; k < 3; k++) {
                double a = row * 0.55 + k * Math.PI * 2 / 3 + 0.4;
                for (double s = r - 2.8; s <= r + 0.6; s += 0.25) {
                    int x = (int) Math.floor(C + Math.cos(a) * s), z = (int) Math.floor(C + Math.sin(a) * s);
                    if (Math.hypot(x + 0.5 - C, z + 0.5 - C) <= r) set(x, y, z, s < r - 1.4 ? Blocks.BROWN_STAINED_GLASS.defaultBlockState() : AIR);
                }
            }
        }
        // a narrow walk round the lantern, with a rail
        int g = y0 + high;
        BlockState copper = Blocks.WAXED_EXPOSED_CUT_COPPER.defaultBlockState(), rib = Blocks.WAXED_EXPOSED_COPPER.defaultBlockState();
        for (int x = C - 16; x < C + 16; x++) for (int z = C - 16; z < C + 16; z++) {
            double d = Math.hypot(x + 0.5 - C, z + 0.5 - C), a = Math.atan2(z + 0.5 - C, x + 0.5 - C);
            double off = Math.abs(a / (Math.PI / 4) - Math.round(a / (Math.PI / 4))) * Math.PI / 4 * d;
            boolean bar = off < 0.75;
            if (d < 7.9 && d > 5) set(x, g, z, Blocks.CALCITE);
            if (d < 8.7) set(x, g + 1, z, Blocks.SMOOTH_STONE);
            // the rail runs from side to side, without a gap at the corners
            if (d < 8.7 && Math.hypot(Math.abs(x + 0.5 - C) + 1, Math.abs(z + 0.5 - C) + 1) >= 8.7) set(x, g + 2, z, Blocks.IRON_BARS);
            // the lantern: glass between ribs, and a ribbed dome over it
            if (d < 5.6 && d > 4.5) for (int y = g + 2; y <= g + 7; y++) set(x, y, z, y == g + 2 ? copper : bar ? rib : Blocks.GLASS.defaultBlockState());
            if (d < 6.4 && d > 4.5) set(x, g + 8, z, rib);
            for (int y = g + 9; y <= g + 15; y++) {
                double e = Math.hypot(d, y - g - 8.5);
                if (e < 6.1 && e > 4.7) set(x, y, z, bar && d > 1.2 ? rib : copper);
            }
            // the light is over the heads of those who come up to it
            if (d < 1.8) for (int y = g + 5; y <= g + 7; y++) set(x, y, z, Blocks.SHROOMLIGHT);
            if (d < 1) for (int y = g + 2; y <= g + 4; y++) set(x, y, z, Blocks.CHISELED_STONE_BRICKS);
        }
        for (int y = g + 14; y < g + 19; y++) if (open(C, y, C) && !open(C, y - 1, C)) set(C, y, C, y < g + 16 ? rib : Blocks.LIGHTNING_ROD.defaultBlockState());
        // out onto the walk
        for (int x = C - 1; x <= C; x++) for (int z = C + 3; z < C + 6; z++) for (int y = g + 2; y <= g + 4; y++) set(x, y, z, AIR);
        // its door, down the main street
        for (int x = C - 2; x <= C + 1; x++) for (int z = C + 6; z < C + 15; z++) for (int y = y0 + 1; y <= y0 + 5; y++) if (y < y0 + 5 || x == C - 1 || x == C) if (!open(x, y, z)) set(x, y, z, AIR);
        for (int x = C - 3; x <= C + 2; x++) for (int y = y0 + 1; y <= y0 + 6; y++) for (int z = C + 9; z < C + 13; z++) if (z == C + 12 || open(x, y, z)) if (x == C - 3 || x == C + 2 || y == y0 + 6 || y == y0 + 5 && (x == C - 2 || x == C + 1)) set(x, y, z, Blocks.STONE_BRICKS);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) climb(f, f + 8 > y0 + high ? 5 : 8);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) storey(f, k);
        // a lamp and a cloth to either side of the door
        for (int s = -1; s < 2; s += 2) {
            int x = s < 0 ? C - 4 : C + 3, z = C + 8, o = x + s;
            while (!open(x, y0 + 5, z) || !open(x, y0 + 4, z)) z++;
            set(x, y0 + 5, z, Blocks.SPRUCE_FENCE);
            set(x, y0 + 4, z, KalhnRooms.lamp());
            z = C + 8;
            while (!open(o, y0 + 5, z)) z++;
            if (!open(o, y0 + 5, z - 1)) set(o, y0 + 5, z, KalhnRooms.hanging(Blocks.CYAN_WALL_BANNER, Direction.SOUTH));
        }
    }

    /** The twelve places round the post in the middle of the tower, going up: a corner, then two steps, and so on. */
    private static final int[][] ROUND = {{-2, -2}, {-1, -2}, {0, -2}, {1, -2}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-2, 1}, {-2, 0}, {-2, -1}};

    /** A winding stair from this floor, once round the post to the next. */
    void climb(int f, int rise) {
        for (int y = f + 1; y <= f + rise; y++) for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) set(C + x, y, C + z, Blocks.STRIPPED_DARK_OAK_LOG);
        for (int n = 1, k = 1; n <= rise; k++) {
            int[] at = ROUND[k % 12], on = ROUND[(k + 1) % 12];
            int x = C + at[0], z = C + at[1];
            // room for the head, up through the next floor
            boolean corner = k % 3 == 0;
            int y = corner ? f + n - 1 : f + n;
            for (int u = y + 1; u <= Math.min(y + 4, f + rise + 1); u++) set(x, u, z, AIR);
            if (corner) { set(x, y, z, Blocks.SPRUCE_PLANKS); continue; }
            int[] from = ROUND[k - 1];
            set(x, y, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.getNearest(at[0] - from[0], 0, at[1] - from[1])));
            if (open(x, y - 1, z)) set(x, y - 1, z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.getNearest(from[0] - at[0], 0, from[1] - at[1])));
            n++;
        }
        // a rail round the well in the floor above, on all sides but where one steps off the stair, with a lantern on the post at either end
        int top = f + rise;
        List<int[]> rail = new ArrayList<>();
        for (int x = -3; x <= 2; x++) for (int z = -3; z <= 2; z++) {
            double ring = Math.max(Math.abs(x + 0.5), Math.abs(z + 0.5));
            if (ring < 1.5 || !open(C + x, top + 1, C + z) || open(C + x, top, C + z) || get(C + x, top, C + z).getBlock() instanceof StairBlock) continue;
            boolean by = false;
            for (int a = x - 1; a <= x + 1; a++) for (int b = z - 1; b <= z + 1; b++)
                by |= (ring == 2.5 || a == x || b == z) && Math.max(Math.abs(a + 0.5), Math.abs(b + 0.5)) == 1.5 && open(C + a, top, C + b);
            if (by) rail.add(new int[]{C + x, C + z});
        }
        for (int[] c : rail) set(c[0], top + 1, c[1], Blocks.SPRUCE_FENCE);
        for (int[] c : rail) {
            int by = 0;
            for (int[] o : rail) if (Math.abs(o[0] - c[0]) + Math.abs(o[1] - c[1]) == 1) by++;
            if (by > 1 || !open(c[0], top + 2, c[1]) || !open(c[0], top + 3, c[1])) continue;
            set(c[0], top + 2, c[1], Blocks.SPRUCE_FENCE);
            set(c[0], top + 3, c[1], Blocks.LANTERN);
        }
    }

    // ------------------------------------------------------------------------------------------------ the rooms of the watch

    /**
     * One side of a floor of the tower: {@code a} goes along the wall from its middle (-3 to 2), {@code b} from the wall inward; or,
     * for what stands out in the room, {@code n} from the post outward: 2 is right beside the stair, and that and 3 are to walk on.
     */
    private final class Bay {
        final int f;
        final Direction to, right;
        /** Where a panel stands before the curve of the wall: how far from it, for each place along it. */
        private final int[] before = new int[12];

        Bay(int f, Direction to) { this.f = f; this.to = to; right = to.getClockWise(); }

        private static int step(int s, int n) { return s > 0 ? n : -1 - n; }

        /** The place {@code n} out from the post. */
        int[] out(int a, int n) {
            int i = step(to.getStepX() + to.getStepZ(), n), j = step(right.getStepX() + right.getStepZ(), a);
            return to.getStepX() != 0 ? new int[]{C + i, C + j} : new int[]{C + j, C + i};
        }

        private int deep(int a) {
            for (int n = 11; n > 2; n--) { int[] c = out(a, n); if (inTower(c[0], f, c[1])) return n; }
            return -1;
        }

        int[] cell(int a, int b) {
            int n = deep(a);
            return n < 0 ? null : out(a, n - before[a + 6] - b);
        }

        /** Makes the wall flat here, with boards as high as {@code high} before its curve: what hangs there or stands along it is in one line. */
        void flush(int a, int len, int high, Block boards) {
            int least = 99;
            for (int i = a; i < a + len; i++) least = Math.min(least, deep(i));
            for (int i = a; i < a + len; i++) for (int n = least + 1; n <= deep(i); n++) {
                int[] c = out(i, n);
                for (int y = 1; y <= high; y++) set(c[0], f + y, c[1], y == high ? Blocks.DARK_OAK_PLANKS : boards);
                before[i + 6] = deep(i) - least;
            }
        }

        boolean put(int a, int y, int b, BlockState s) { return place(cell(a, b), y, s); }

        /** Puts it there if nothing is, and if one can still walk all round. */
        private boolean place(int[] c, int y, BlockState s) {
            if (c == null || s == null || !inTower(c[0], f, c[1]) || Math.max(Math.abs(c[0] + 0.5 - C), Math.abs(c[1] + 0.5 - C)) < 3 || !open(c[0], f + y, c[1])) return false;
            // the way in stays free
            if (f == 35 && c[1] > C && Math.abs(c[0] + 0.5 - C) < 3) return false;
            int before = y < 3 ? cut(f) : 0;
            set(c[0], f + y, c[1], s);
            if (y > 2 || cut(f) <= before) return true;
            set(c[0], f + y, c[1], AIR);
            return false;
        }

        /** Things side by side out in the room, {@code n} from the post. */
        void mid(int a, int y, int n, BlockState... of) { for (int i = 0; i < of.length; i++) if (y == 1 || y > 2 || !open(out(a + i, n)[0], f + 1, out(a + i, n)[1])) place(out(a + i, n), y, of[i]); }

        /** A lamp on a chain, as low over a table as at {@code y}. */
        void low(int a, int n, int y) {
            int[] c = out(a, n);
            int up = over(f) - 1;
            if (!open(c[0], up, c[1])) up--;
            for (int h = f + y; h <= up; h++) if (!open(c[0], h, c[1])) return;
            for (int h = f + y + 1; h <= up; h++) set(c[0], h, c[1], Blocks.CHAIN);
            set(c[0], f + y, c[1], KalhnRooms.lamp());
        }

        /** A rug from {@code a} to {@code a2} and from {@code n} to {@code n2}, with a border; laid when all else stands. */
        void rug(int a, int a2, int n, int n2, Block cloth, Block rim) {
            for (int i = a; i <= a2; i++) for (int m = n; m <= n2; m++) { int[] c = out(i, m); carpet(c[0], f, c[1], i == a || i == a2 || n2 - n > 1 && (m == n || m == n2) ? rim : cloth); }
        }

        /** Cloth high on the wall, where there is wall behind it. */
        void hang(int a, int y, Block... of) {
            for (int i = 0; i < of.length; i++) {
                int[] c = of[i] == null ? null : cell(a + i, 0);
                if (c != null && !open(c[0] + to.getStepX(), f + y, c[1] + to.getStepZ()) && open(c[0], f + y - 1, c[1])) place(c, y, hung(of[i]));
            }
        }

        /** Things side by side, the first at {@code a}; null leaves a gap. */
        void row(int a, int y, int b, BlockState... of) { for (int n = 0; n < of.length; n++) put(a + n, y, b, of[n]); }

        /** What stands on something that is there, or not at all. */
        void on(int a, int y, int b, BlockState... of) {
            for (int n = 0; n < of.length; n++) { int[] c = cell(a + n, b); if (c != null && !open(c[0], f + y - 1, c[1])) put(a + n, y, b, of[n]); }
        }

        /** A board on the wall with things on it. */
        void shelf(int a, BlockState... of) { for (int n = 0; n < of.length; n++) if (put(a + n, 3, 0, KalhnRooms.board())) put(a + n, 4, 0, of[n]); }

        void table(int a, int b, int len) { for (int n = 0; n < len; n++) put(a + n, 1, b, of(ModBlocks.HOUSE_TABLE.get())); }

        /** A table out in the room, two wide if {@code n2} is the next. */
        void board(int a, int len, int n, int n2) { for (int m = n; m <= n2; m++) for (int i = 0; i < len; i++) mid(a + i, 1, m, of(ModBlocks.HOUSE_TABLE.get())); }

        void bed(int a, Block of) {
            int[] h = cell(a, 0), t = cell(a, 1);
            BlockState s = of.defaultBlockState().setValue(BedBlock.FACING, to);
            if (!put(a, 1, 0, s.setValue(BedBlock.PART, BedPart.HEAD))) return;
            if (!put(a, 1, 1, s)) set(h[0], f + 1, h[1], AIR);
        }

        BlockState in(Block b) { return KalhnRooms.facing(b, to.getOpposite()); }

        BlockState cask() { return KalhnRooms.barrel(to.getOpposite()); }

        /** A chair at the wall, looking into the room. */
        BlockState seat() { return KalhnRooms.chair(to); }

        /** Cloth on the wall. */
        BlockState hung(Block banner) { return KalhnRooms.hanging(banner, to.getOpposite()); }

        BlockState books() { return KalhnRooms.books(to.getOpposite(), () -> chance(0.8)); }
    }

    private static final BlockState UP = KalhnRooms.barrel(Direction.UP);

    private static BlockState of(Block b) { return b.defaultBlockState(); }

    private BlockState vial() { return ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkVialBlock.FILL, 1 + rnd.nextInt(3)); }

    private BlockState hat() { return ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, rnd.nextInt(3)); }

    /** How high the boards over this floor of the tower are. */
    private static int over(int f) { return f + 8 > 35 + 92 ? 35 + 93 : f + 8; }

    private void carpet(int x, int f, int z, Block cloth) { if (open(x, f + 1, z) && !open(x, f, z)) set(x, f + 1, z, cloth); }

    /** One floor of the tower: its walls panelled, beams under the boards, and in it a room for one thing the watch does. */
    void storey(int f, int k) {
        from(k, f, 199);
        line(f, k);
        Bay n = new Bay(f, Direction.NORTH), e = new Bay(f, Direction.EAST), s = new Bay(f, Direction.SOUTH), w = new Bay(f, Direction.WEST);
        BlockState lit = KalhnRooms.candles(3), stool = KalhnRooms.stool(), fern = of(Blocks.POTTED_FERN), pot = of(Blocks.DECORATED_POT), ink = KalhnRooms.inkwell(), lantern = of(Blocks.LANTERN), table = of(ModBlocks.HOUSE_TABLE.get());
        BlockState west = KalhnRooms.chair(Direction.WEST), east = KalhnRooms.chair(Direction.EAST);
        switch (k) {
            // the hall: a carpet from the door to the stair, a fire with settles, the spring of the hill in its basin, a desk where one asks
            case 0 -> {
                hearth(n);
                n.put(-1, 6, 1, n.hung(Blocks.CYAN_WALL_BANNER));
                n.put(0, 6, 1, n.hung(Blocks.CYAN_WALL_BANNER));
                for (int m = 5; m < 7; m++) { n.mid(-3, 1, m, west); n.mid(2, 1, m, east); }
                n.mid(-3, 1, 4, UP); n.mid(2, 1, 4, UP);
                n.mid(-3, 2, 4, lantern); n.mid(2, 2, 4, lantern);
                n.mid(-1, 1, 5, table, table);
                n.mid(-1, 2, 5, of(Blocks.CAKE), lit);
                basin(e);
                e.row(-3, 1, 0, pot, e.seat(), e.seat(), e.seat(), e.seat(), pot);
                e.shelf(-2, fern, hat(), hat(), of(Blocks.POTTED_AZALEA));
                w.board(-2, 4, 6, 6);
                w.mid(-2, 2, 6, lantern, ink, of(Blocks.POTTED_AZALEA), lantern);
                w.mid(-1, 1, 7, stool, stool);
                w.row(-2, 1, 0, w.books(), w.in(Blocks.CHEST), w.books(), w.books());
                w.on(-2, 2, 0, w.books(), null, w.books(), w.books());
                w.shelf(-2, vial(), fern, pot, lit);
                for (Bay q : new Bay[]{e, w}) q.hang(-3, 6, Blocks.CYAN_WALL_BANNER, null, null, null, null, Blocks.CYAN_WALL_BANNER);
                // where cloaks and hats are left, beside the door
                s.row(3, 1, 0, s.seat(), s.seat());
                s.row(3, 3, 0, KalhnRooms.board(), KalhnRooms.board());
                s.row(3, 4, 0, hat(), hat());
                silver(C + 5, f, C + 5);
                post(C - 6, f, C - 6);
                post(C + 5, f, C - 6);
                // the first thing one sees: cloth on the post, books under it
                for (int x = C - 1; x <= C; x++) { set(x, f + 3, C + 1, KalhnRooms.hanging(Blocks.CYAN_WALL_BANNER, Direction.SOUTH)); set(x, f + 1, C + 1, KalhnRooms.books(Direction.SOUTH, () -> chance(0.8))); }
                for (int z = 2; z < 12; z++) for (int x = -1; x <= 0; x++) carpet(C + x, f, C + z, Blocks.RED_CARPET);
                for (int x = -4; x < -1; x++) for (int z = 2; z < 4; z++) carpet(C + x, f, C + z, Blocks.RED_CARPET);
                for (int x = -4; x < -2; x++) for (int z = -3; z < 2; z++) carpet(C + x, f, C + z, Blocks.RED_CARPET);
                carpet(C - 2, f, C - 3, Blocks.RED_CARPET);
                carpet(C - 2, f, C - 2, Blocks.RED_CARPET);
                n.rug(-2, 1, 4, 6, Blocks.RED_CARPET, Blocks.BROWN_CARPET);
            }
            // the kitchen, and the long table where they eat
            case 1 -> {
                hearth(n);
                n.put(-1, 2, 0, KalhnRooms.water(2));
                n.row(-4, 1, 0, KalhnRooms.water(3), n.cask());
                n.row(2, 1, 0, KalhnRooms.lit(Blocks.SMOKER, n.to.getOpposite()), UP);
                n.on(-3, 2, 0, fern);
                n.on(3, 2, 0, pot);
                // where they cut and knead
                n.mid(-2, 1, 4, UP, table, table, UP);
                n.mid(-2, 2, 4, of(Blocks.MELON), null, of(Blocks.POTTED_AZALEA), lantern);
                e.board(-3, 6, 5, 6);
                e.row(-3, 1, 0, e.seat(), e.seat(), e.seat(), e.seat(), e.seat(), e.seat());
                e.mid(-3, 1, 4, stool, stool, stool, stool, stool, stool);
                e.mid(-3, 2, 5, null, of(Blocks.CAKE), lit, null, null, fern);
                e.mid(-3, 2, 6, lit, null, null, pot, null, null);
                e.low(-2, 5, 4); e.low(1, 5, 4);
                e.shelf(-2, pot, fern, of(Blocks.FLOWER_POT), pot);
                e.hang(-3, 6, Blocks.BROWN_WALL_BANNER, null, null, null, null, Blocks.BROWN_WALL_BANNER);
                w.row(-3, 1, 0, UP, w.cask(), of(Blocks.CRAFTING_TABLE), UP, w.cask(), w.in(Blocks.CHEST));
                w.on(-3, 2, 0, pot, null, lit, of(Blocks.MELON), w.cask());
                w.shelf(-3, fern, pot, of(Blocks.FLOWER_POT), lit, pot, fern);
                w.board(-2, 4, 5, 5);
                w.mid(-2, 2, 5, of(Blocks.PUMPKIN), lit, null, fern);
                s.row(-3, 1, 0, ModBlocks.WASHING_BARREL.get().defaultBlockState(), KalhnRooms.water(3), of(Blocks.COMPOSTER), KalhnRooms.lying(Blocks.HAY_BLOCK, s.to), s.cask(), s.cask());
                s.on(0, 2, 0, lantern, s.cask(), s.cask());
                s.shelf(-3, pot, fern, pot);
                s.row(3, 1, 0, UP, UP);
                s.on(3, 2, 0, UP, pot);
                dry(f);
                n.rug(-2, 1, 5, 6, Blocks.BROWN_CARPET, Blocks.BROWN_CARPET);
            }
            // the store: casks in their rack, sacks, wood for the winter, and a hoist over what came last
            case 2 -> {
                n.flush(-3, 6, 3, Blocks.SPRUCE_PLANKS);
                for (int y = 1; y < 4; y++) n.row(-3, y, 0, n.cask(), n.cask(), of(Blocks.STRIPPED_SPRUCE_LOG), n.cask(), n.cask(), of(Blocks.STRIPPED_SPRUCE_LOG));
                n.on(-3, 4, 0, pot, null, UP, UP, null, pot);
                n.mid(-2, 1, 4, UP, n.cask(), null, pot);
                n.mid(-2, 2, 4, fern, lantern);
                // what came last, not yet put away: one stack out on the floor
                n.mid(-6, 1, 5, UP, UP, n.cask());
                n.mid(-6, 1, 4, UP, n.cask(), UP);
                n.mid(-6, 2, 5, UP, n.cask(), pot);
                n.mid(-6, 2, 4, UP, lantern);
                n.mid(-6, 3, 5, UP);
                BlockState bale = of(Blocks.HAY_BLOCK), wood = KalhnRooms.lying(Blocks.SPRUCE_LOG, Direction.WEST);
                e.row(-3, 1, 0, bale, bale, bale, UP, UP, pot);
                e.on(-3, 2, 0, bale, bale, null, UP, fern);
                e.shelf(-1, fern, lantern, pot, UP);
                e.mid(-2, 1, 4, UP, e.cask(), UP, bale);
                e.mid(-2, 1, 5, UP, UP, bale, bale);
                e.mid(-2, 2, 5, UP, UP, bale, lantern);
                e.mid(-2, 2, 4, lantern, UP);
                int[] c = e.out(-1, 4);
                for (int y = f + 5; y < f + 8; y++) if (open(c[0], y, c[1])) set(c[0], y, c[1], Blocks.CHAIN);
                set(c[0], f + 4, c[1], UP);
                // shelves with an aisle behind them
                for (int y = 1; y < 4; y++) { w.mid(-3, y, 5, of(Blocks.STRIPPED_SPRUCE_LOG)); w.mid(2, y, 5, of(Blocks.STRIPPED_SPRUCE_LOG)); }
                w.mid(-2, 1, 5, UP, pot, UP, w.cask());
                w.mid(-2, 2, 5, KalhnRooms.board(), KalhnRooms.board(), KalhnRooms.board(), KalhnRooms.board());
                w.mid(-2, 3, 5, pot, fern, lantern, pot);
                w.row(-3, 1, 0, wood, wood, wood, wood, w.in(Blocks.CHEST), w.cask());
                w.on(-3, 2, 0, wood, wood, wood);
                w.on(-3, 3, 0, wood, wood);
                w.hang(0, 5, Blocks.BROWN_WALL_BANNER, null, Blocks.BROWN_WALL_BANNER);
                s.row(-3, 1, 0, s.cask(), s.cask(), of(Blocks.CRAFTING_TABLE), of(Blocks.SMITHING_TABLE), UP, s.in(Blocks.CHEST));
                s.on(-3, 2, 0, s.cask(), null, lit, null, of(Blocks.COMPOSTER));
                s.shelf(-1, lantern, pot, fern);
                // where all that comes in is written down
                s.board(-2, 4, 5, 5);
                s.mid(-2, 2, 5, lit, ink, fern, UP);
                s.mid(-1, 1, 6, stool, stool);
            }
            // where those sleep who watch by night
            case 3 -> {
                Block[] beds = {Blocks.CYAN_BED, Blocks.LIGHT_BLUE_BED, Blocks.WHITE_BED, Blocks.BROWN_BED, Blocks.CYAN_BED, Blocks.GREEN_BED};
                for (Bay q : new Bay[]{n, s}) {
                    q.flush(-3, 6, 4, Blocks.SPRUCE_PLANKS);
                    for (int a = -3; a < 3; a += 2) q.bed(a, beds[(a + 3) / 2 + (q == s ? 3 : 0)]);
                    q.row(-2, 1, 0, UP, null, q.in(Blocks.CHEST), null, UP);
                    q.on(-2, 2, 0, lit, null, null, null, lantern);
                    q.shelf(-3, fern, pot, hat(), pot, hat(), fern);
                    q.hang(-3, 6, Blocks.BROWN_WALL_BANNER, null, null, null, null, Blocks.BROWN_WALL_BANNER);
                }
                w.board(-2, 4, 5, 5);
                w.mid(-2, 2, 5, fern, lit, of(Blocks.CAKE), null);
                w.row(-2, 1, 0, w.seat(), w.seat(), w.seat(), w.seat());
                w.mid(-1, 1, 4, stool, stool);
                w.low(0, 5, 4);
                w.hang(-1, 5, Blocks.CYAN_WALL_BANNER, Blocks.CYAN_WALL_BANNER);
                // a stove, water, and blankets that dry before it
                e.flush(-3, 6, 3, Blocks.STONE_BRICKS);
                e.row(-3, 1, 0, UP, KalhnRooms.water(3), KalhnRooms.lit(Blocks.FURNACE, e.to.getOpposite()), KalhnRooms.lit(Blocks.FURNACE, e.to.getOpposite()), ModBlocks.WASHING_BARREL.get().defaultBlockState(), UP);
                e.row(-1, 2, 0, of(Blocks.STONE_BRICKS), of(Blocks.STONE_BRICKS));
                for (int y = 3; y < 8; y++) e.put(0, y, 0, of(Blocks.STONE_BRICK_WALL));
                e.on(-1, 3, 0, lit);
                e.on(-3, 2, 0, hat());
                e.on(2, 2, 0, fern);
                BlockState rail = of(Blocks.SPRUCE_FENCE);
                e.mid(-2, 1, 4, rail, rail, rail, rail);
                e.mid(-2, 2, 4, of(Blocks.WHITE_CARPET), of(Blocks.WHITE_CARPET), of(Blocks.BROWN_CARPET), of(Blocks.CYAN_CARPET));
                for (Bay q : new Bay[]{n, s}) q.rug(-3, 2, 3, 4, Blocks.CYAN_CARPET, Blocks.BROWN_CARPET);
            }
            // the library: books in the walls up to the beams, cases that make a nook of each side, ladders
            case 4 -> {
                for (Bay q : new Bay[]{e, w}) {
                    for (int a = -3; a < 3; a += 5) for (int b = 0; b < 2; b++) {
                        for (int y = 1; y < 4; y++) q.put(a, y, b, of(Blocks.BOOKSHELF));
                        q.on(a, 4, b, b == 0 ? pot : lit);
                    }
                    q.board(-2, 4, 5, 5);
                    q.mid(-2, 2, 5, lit, ink, null, vial());
                    q.row(-2, 1, 0, null, q.seat(), q.seat());
                    q.mid(-1, 1, 4, stool, stool);
                    q.low(-1, 5, 4);
                }
                for (int a = -2; a < 2; a += 3) for (int y = 1; y < 8; y++) n.put(a, y, 0, n.in(Blocks.LADDER));
                n.mid(-1, 1, 5, n.in(Blocks.LECTERN), n.in(Blocks.LECTERN));
                n.row(-3, 1, 0, UP);
                n.row(2, 1, 0, n.in(Blocks.CHEST));
                n.on(-3, 2, 0, lantern);
                n.on(2, 2, 0, null, null);
                s.mid(-2, 1, 5, KalhnRooms.chair(s.right.getOpposite()), table, table, KalhnRooms.chair(s.right));
                s.mid(-1, 2, 5, fern, lantern);
                s.row(-3, 1, 0, pot, null, null, null, null, pot);
                n.rug(-2, 1, 3, 5, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET);
                s.rug(-3, 2, 4, 6, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET);
                for (Bay q : new Bay[]{e, w}) q.rug(-2, 1, 3, 6, Blocks.GREEN_CARPET, Blocks.GREEN_CARPET);
            }
            // hats and cloaks for every weather
            case 5 -> {
                Block[] cloaks = {Blocks.BLUE_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.CYAN_WALL_BANNER, Blocks.GRAY_WALL_BANNER, Blocks.GREEN_WALL_BANNER, Blocks.WHITE_WALL_BANNER};
                for (int a = -3; a < 3; a++) { n.hang(a, 4, cloaks[a + 3]); s.hang(a, 4, cloaks[(a + 5) % 6]); }
                n.row(-3, 1, 0, pot, n.seat(), n.seat(), n.seat(), n.seat(), pot);
                s.row(-3, 1, 0, UP, s.seat(), s.seat(), s.seat(), s.seat(), s.in(Blocks.CHEST));
                s.on(-3, 2, 0, lantern);
                // cloaks on their stands, a hat over each
                dummy(n, -3, 4, Blocks.CYAN_BANNER);
                dummy(n, 2, 4, Blocks.BROWN_BANNER);
                dummy(s, -3, 4, Blocks.GREEN_BANNER);
                dummy(s, 2, 4, Blocks.BLUE_BANNER);
                e.flush(-3, 6, 4, Blocks.SPRUCE_PLANKS);
                e.row(-3, 1, 0, UP, UP, UP, UP, UP, UP);
                e.on(-3, 2, 0, hat(), hat(), lantern, hat(), hat(), hat());
                e.shelf(-3, hat(), hat(), hat(), hat(), hat(), hat());
                // the tailor's table, cloth lying cut on it
                w.row(-3, 1, 0, w.in(Blocks.LOOM), UP, w.in(Blocks.LOOM), UP, w.in(Blocks.CHEST), w.in(Blocks.LOOM));
                w.on(-2, 2, 0, lit, null, hat());
                w.shelf(-2, pot, hat(), hat(), fern);
                w.board(-2, 4, 4, 4);
                w.mid(-2, 2, 4, of(Blocks.CYAN_CARPET), of(Blocks.CYAN_CARPET), lit, of(Blocks.WHITE_CARPET));
                w.low(0, 4, 4);
                for (Bay q : new Bay[]{n, s}) q.rug(-2, 1, 3, 5, Blocks.LIGHT_GRAY_CARPET, Blocks.BROWN_CARPET);
                e.rug(-3, 2, 3, 4, Blocks.LIGHT_GRAY_CARPET, Blocks.BROWN_CARPET);
            }
            // ink and signs: a slate for all to see, stools before it, the inks in their racks
            case 6 -> {
                n.flush(-2, 4, 4, Blocks.SPRUCE_PLANKS);
                for (int y = 2; y < 5; y++) for (int a = -2; a < 2; a++) n.put(a, y, 0, n.in(ModBlocks.SLATE_BOARD.get()).setValue(SlateBoardBlock.LEFT, a > -2).setValue(SlateBoardBlock.RIGHT, a < 1).setValue(SlateBoardBlock.UP, y < 4).setValue(SlateBoardBlock.DOWN, y > 2));
                n.row(-3, 1, 0, UP, null, null, null, null, UP);
                n.on(-3, 2, 0, lantern, null, null, null, null, lantern);
                n.mid(-2, 1, 3, stool, stool, stool, stool);
                e.flush(-3, 6, 4, Blocks.SPRUCE_PLANKS);
                e.board(-2, 4, 4, 5);
                e.mid(-2, 2, 5, vial(), lit, vial(), ink);
                e.mid(-2, 2, 4, of(Blocks.WHITE_CARPET), ink, of(Blocks.WHITE_CARPET), vial());
                e.mid(-2, 1, 3, stool, null, stool);
                e.shelf(-2, vial(), vial(), vial(), vial());
                e.row(-3, 1, 0, UP);
                e.row(2, 1, 0, UP);
                e.on(2, 2, 0, fern);
                e.low(0, 4, 4);
                w.flush(-3, 6, 4, Blocks.SPRUCE_PLANKS);
                w.row(-3, 1, 0, UP, w.cask(), w.cask(), UP, w.cask(), UP);
                w.on(-3, 2, 0, ink, vial(), vial(), lit, vial(), vial());
                w.shelf(-3, vial(), vial(), ink, vial(), vial(), lit);
                s.row(-2, 1, 0, s.books(), s.in(Blocks.CHEST), s.in(Blocks.LECTERN), s.books());
                s.on(-2, 2, 0, s.books(), null, null, s.books());
                s.on(-2, 3, 0, fern, null, null, lantern);
                n.rug(-3, 2, 3, 4, Blocks.CYAN_CARPET, Blocks.CYAN_CARPET);
                s.rug(-3, 2, 3, 4, Blocks.CYAN_CARPET, Blocks.BROWN_CARPET);
            }
            // herbs for the sick and the kitchen grow here all winter
            case 7 -> {
                BlockState edge = KalhnRooms.lying(Blocks.STRIPPED_SPRUCE_LOG, Direction.NORTH), soil = of(Blocks.PODZOL);
                BlockState[] tall = {of(Blocks.AZALEA), of(Blocks.FERN), of(Blocks.OAK_LOG), of(Blocks.FLOWERING_AZALEA), of(Blocks.ALLIUM), of(Blocks.LILY_OF_THE_VALLEY)}, small = {fern, of(Blocks.POTTED_ALLIUM), null, lit, of(Blocks.POTTED_BLUE_ORCHID), of(Blocks.POTTED_CORNFLOWER)};
                for (Bay q : new Bay[]{e, w}) {
                    q.flush(-3, 6, 1, Blocks.SPRUCE_PLANKS);
                    q.row(-3, 1, 0, soil, soil, soil, soil, soil, soil);
                    q.row(-3, 1, 1, edge, edge, edge, edge, edge, edge);
                    q.on(-3, 2, 0, tall);
                    q.on(-3, 2, 1, small);
                    q.put(-1, 3, 0, of(Blocks.OAK_LOG));
                    for (int a = -3; a < 2; a++) for (int b = 0; b < 3; b++) for (int y = 4; y < 7; y++) if (Math.abs(a + 1) + b + Math.abs(y - 5) < 3 && hash(a + b * 7, y, k + q.to.ordinal()) < 0.9) q.put(a, y, b, KalhnRooms.leaves(hash(a, y + b * 9, 5) < 0.4 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
                    for (int a = -5; a < 5; a++) for (int y = 6; y > 2 + (int) (hash(a, q.to.ordinal(), 77) * 4); y--) creeper(q, a, y);
                }
                n.row(-3, 1, 0, KalhnRooms.water(3), of(Blocks.COMPOSTER), UP, UP, n.in(Blocks.CHEST), pot);
                n.on(-1, 2, 0, of(Blocks.BREWING_STAND), lit);
                n.shelf(-2, of(Blocks.POTTED_CORNFLOWER), vial(), vial(), fern);
                n.mid(-2, 1, 3, table, table, table);
                n.mid(-2, 2, 3, of(Blocks.POTTED_AZALEA), lit, of(Blocks.FLOWER_POT));
                s.row(-3, 1, 0, pot, s.seat(), s.seat(), s.seat(), s.seat(), pot);
                s.hang(-2, 5, Blocks.GREEN_WALL_BANNER, null, null, Blocks.GREEN_WALL_BANNER);
                n.low(-1, 3, 4);
                s.low(0, 4, 4);
                dry(f);
                for (Bay q : new Bay[]{n, s}) q.rug(-3, 2, 3, 4, Blocks.MOSS_CARPET, Blocks.MOSS_CARPET);
            }
            // charts of the sea and of the sky's ways over it
            case 8 -> {
                n.board(-2, 4, 4, 5);
                n.mid(-2, 2, 4, of(Blocks.WHITE_CARPET), of(Blocks.LIGHT_BLUE_CARPET), of(Blocks.WHITE_CARPET), ink);
                n.mid(-2, 2, 5, lit, of(Blocks.WHITE_CARPET), of(Blocks.LIGHT_BLUE_CARPET), lantern);
                n.mid(-2, 1, 3, stool, null, null, stool);
                n.low(0, 4, 4);
                n.hang(-2, 5, Blocks.LIGHT_GRAY_WALL_BANNER, Blocks.WHITE_WALL_BANNER, Blocks.WHITE_WALL_BANNER, Blocks.LIGHT_GRAY_WALL_BANNER);
                e.row(-2, 1, 0, of(Blocks.CARTOGRAPHY_TABLE), e.books(), e.books(), of(Blocks.CARTOGRAPHY_TABLE));
                e.on(-2, 2, 0, lantern, e.books(), e.books(), fern);
                e.shelf(-1, pot, lit);
                e.mid(-1, 1, 4, stool, null);
                w.row(-2, 1, 0, w.cask(), w.in(Blocks.CHEST), w.cask(), w.cask());
                w.on(-2, 2, 0, w.cask(), null, w.cask(), w.cask());
                w.on(-2, 3, 0, lantern, null, fern, pot);
                w.hang(-2, 6, Blocks.BLUE_WALL_BANNER, null, null, Blocks.BLUE_WALL_BANNER);
                // the glass through which they look out
                s.row(-2, 1, 0, s.seat(), UP, UP, s.seat());
                s.on(-1, 2, 0, s.in(ModBlocks.ARCANE_LENS.get()), lit);
                s.hang(-2, 5, Blocks.WHITE_WALL_BANNER, null, null, Blocks.WHITE_WALL_BANNER);
                e.rug(-3, 2, 3, 4, Blocks.LIGHT_BLUE_CARPET, Blocks.BROWN_CARPET);
                s.rug(-3, 2, 3, 4, Blocks.LIGHT_BLUE_CARPET, Blocks.BROWN_CARPET);
            }
            // what was seen from up here in all the years, written down
            case 9 -> {
                for (int y = 1; y < 8; y++) n.put(0, y, 0, n.in(Blocks.LADDER));
                n.mid(-2, 1, 4, n.in(Blocks.LECTERN), null, null, n.in(Blocks.LECTERN));
                for (Bay q : new Bay[]{e, w}) {
                    q.board(-2, 4, 4, 4);
                    q.mid(-2, 2, 4, q == e ? lit : fern, ink, of(Blocks.WHITE_CARPET), q == e ? lantern : lit);
                    q.low(0, 4, 4);
                }
                e.mid(-1, 1, 3, stool, stool);
                w.row(-1, 1, 0, w.seat(), w.seat());
                s.row(-2, 1, 0, s.seat(), s.in(Blocks.CHEST), UP, s.seat());
                s.on(-1, 2, 0, null, lantern);
                for (Bay q : new Bay[]{n, s}) q.rug(-3, 2, 3, 4, Blocks.RED_CARPET, Blocks.BROWN_CARPET);
            }
            // the room of the stars: lights at many heights, as they hang over the sea at night
            case 10 -> {
                e.board(-2, 4, 4, 4);
                e.mid(-2, 2, 4, lit, e.in(ModBlocks.ARCANE_LENS.get()), of(Blocks.LIGHT_BLUE_CARPET), ink);
                e.mid(-1, 1, 3, stool, stool);
                w.row(-2, 1, 0, w.books(), w.in(Blocks.LECTERN), w.in(Blocks.CHEST), w.books());
                w.on(-2, 2, 0, of(Blocks.AMETHYST_CLUSTER), null, null, fern);
                n.row(-2, 1, 0, n.seat(), n.seat(), n.seat(), n.seat());
                s.row(-2, 1, 0, UP, of(Blocks.WAXED_CUT_COPPER), of(Blocks.CARTOGRAPHY_TABLE), UP);
                s.on(-2, 2, 0, KalhnRooms.candles(4), of(Blocks.LIGHTNING_ROD), null, of(Blocks.AMETHYST_CLUSTER));
                for (Bay q : new Bay[]{n, e, s, w}) { q.hang(-2, 5, Blocks.BLUE_WALL_BANNER, null, null, Blocks.BLUE_WALL_BANNER); q.low(-1, 4, 5); q.low(1, 4, 6); q.low(0, 3, 6); q.low(2, 3, 5); }
                for (Bay q : new Bay[]{n, e, s, w}) q.rug(-3, 2, 3, 4, Blocks.BLUE_CARPET, Blocks.LIGHT_BLUE_CARPET);
            }
            // whoever minds the light sleeps right under it, among the oil
            default -> {
                n.bed(-2, Blocks.CYAN_BED);
                n.row(-1, 1, 0, UP, UP);
                n.on(-1, 2, 0, lantern, hat());
                e.row(-2, 1, 0, e.cask(), e.cask(), UP, e.cask());
                e.on(-2, 2, 0, e.cask(), lantern, lantern, e.cask());
                w.row(-1, 1, 0, w.seat(), UP);
                w.on(0, 2, 0, lit);
                s.row(-2, 1, 0, s.in(Blocks.CHEST), table, table, s.seat());
                s.on(-1, 2, 0, fern, lit);
                for (Bay q : new Bay[]{n, e, s, w}) q.low(q == n ? 1 : -2, 3, 4);
                e.rug(-3, 2, 3, 3, Blocks.CYAN_CARPET, Blocks.CYAN_CARPET);
            }
        }
        corners(f, k);
        sconces(f);
        lamps(f);
    }

    /** What stands in the round of the wall between two sides, by floor: three low things and what is on them; and the cloth over it. */
    private void corners(int f, int k) {
        BlockState pot = of(Blocks.DECORATED_POT), fern = of(Blocks.POTTED_FERN), lantern = of(Blocks.LANTERN), lit = KalhnRooms.candles(3), bale = of(Blocks.HAY_BLOCK);
        for (int c = 0; c < 4; c++) {
            boolean one = c == 0 || c == 3;
            switch (k) {
                case 1 -> nook(f, c, Blocks.GREEN_WALL_BANNER, one ? new BlockState[]{UP, UP, pot, fern, UP, null} : new BlockState[]{UP, bale, UP, lantern, of(Blocks.MELON), pot});
                case 2 -> nook(f, c, null, one ? new BlockState[]{UP, UP, bale, UP, lantern, null} : new BlockState[]{bale, bale, UP, bale, null, pot});
                case 3 -> nook(f, c, Blocks.CYAN_WALL_BANNER, one ? new BlockState[]{UP, UP, pot, hat(), lantern, null} : new BlockState[]{pot, UP, UP, null, fern, hat()});
                case 5 -> nook(f, c, Blocks.LIGHT_GRAY_WALL_BANNER, one ? new BlockState[]{UP, pot, UP, hat(), null, lantern} : new BlockState[]{UP, UP, UP, fern, hat(), hat()});
                case 6 -> nook(f, c, Blocks.CYAN_WALL_BANNER, one ? new BlockState[]{UP, UP, pot, lit, vial(), null} : new BlockState[]{pot, UP, UP, null, lantern, vial()});
                case 7 -> nook(f, c, null, new BlockState[]{UP, UP, UP, of(Blocks.POTTED_AZALEA), one ? lantern : fern, of(Blocks.POTTED_FLOWERING_AZALEA)});
                case 8 -> nook(f, c, Blocks.LIGHT_BLUE_WALL_BANNER, one ? new BlockState[]{pot, UP, pot, null, lantern, null} : new BlockState[]{UP, pot, UP, fern, null, lit});
                case 10 -> nook(f, c, null, new BlockState[]{UP, UP, UP, KalhnRooms.candles(1), one ? of(Blocks.AMETHYST_CLUSTER) : KalhnRooms.candles(4), KalhnRooms.candles(2)});
                default -> { }
            }
        }
    }

    /** Fills one of these four places along the wall, from its middle to both sides. */
    private void nook(int f, int c, Block cloth, BlockState[] of) {
        int sx = (c & 1) == 0 ? 1 : -1, sz = (c & 2) == 0 ? 1 : -1;
        Bay q = new Bay(f, sz > 0 ? Direction.SOUTH : Direction.NORTH);
        List<int[]> all = new ArrayList<>();
        for (int i = 3; i < 9; i++) for (int j = 3; j < 9; j++) {
            int x = C + (sx > 0 ? i : -1 - i), z = C + (sz > 0 ? j : -1 - j);
            boolean wall = !inTower(x + sx, f, z) || !inTower(x, f, z + sz);
            if (inTower(x, f, z) && wall && (Math.max(i, j) > 3 || !inTower(C + 4, f, C + 3))) all.add(new int[]{x, z, Math.abs(i - j), i});
        }
        all.sort(java.util.Comparator.<int[]>comparingInt(p -> p[2]).thenComparingInt(p -> p[3]));
        for (int n = 0; n < Math.min(3, all.size()); n++) {
            int[] p = all.get(n);
            if (q.place(p, 1, of[n]) && of[n + 3] != null) q.place(p, 2, of[n + 3]);
            for (Direction d : WAYS) if (cloth != null && n == 0 && open(p[0], f + 6, p[1]) && open(p[0], f + 5, p[1]) && !inTower(p[0] + d.getStepX(), f, p[1] + d.getStepZ()) && !open(p[0] + d.getStepX(), f + 6, p[1] + d.getStepZ()))
                q.place(p, 6, KalhnRooms.hanging(cloth, d.getOpposite()));
        }
    }

    /** A basin of stone in the hall where the spring of the hill comes up, lit from below. */
    private void basin(Bay q) {
        for (int a = -2; a < 2; a++) for (int n = 4; n < 7; n++) {
            boolean end = a == -2 || a == 1;
            int[] c = q.out(a, n);
            if (!end && n == 5) { set(c[0], q.f, c[1], Blocks.SHROOMLIGHT); set(c[0], q.f + 1, c[1], Blocks.WATER); continue; }
            Direction in = n == 4 ? q.to : n == 6 ? q.to.getOpposite() : a < 0 ? q.right : q.right.getOpposite();
            if (end && n != 5) { q.mid(a, 1, n, of(Blocks.CHISELED_STONE_BRICKS)); q.mid(a, 2, n, of(n == 4 ? Blocks.LANTERN : Blocks.POTTED_FERN)); }
            else q.mid(a, 1, n, KalhnRooms.facing(Blocks.STONE_BRICK_STAIRS, in));
        }
    }

    /** A silverwood that grows in the hall, moss at its foot. */
    private void silver(int x, int f, int z) {
        for (int i = -1; i < 2; i++) for (int j = -1; j < 2; j++) if (inTower(x + i, f, z + j) && Math.abs(i) + Math.abs(j) < 2) set(x + i, f, z + j, Blocks.MOSS_BLOCK);
        for (int y = 1; y < 6; y++) set(x, f + y, z, ModBlocks.SILVERWOOD_LOG.get());
        for (int i = -2; i < 3; i++) for (int j = -2; j < 3; j++) for (int y = 4; y < 8; y++)
            if (inTower(x + i, f, z + j) && open(x + i, f + y, z + j) && Math.hypot(Math.hypot(i, j), (y - 5.5) * 1.2) < 2.3 + hash(x + i + y, z + j, 88) * 0.4) set(x + i, f + y, z + j, KalhnRooms.leaves(ModBlocks.SILVERWOOD_LEAVES.get()));
    }

    /** A lamp on a post. */
    private void post(int x, int f, int z) {
        if (!inTower(x, f, z) || !open(x, f + 1, z)) return;
        set(x, f + 1, z, Blocks.SPRUCE_FENCE);
        set(x, f + 2, z, Blocks.SPRUCE_FENCE);
        set(x, f + 3, z, Blocks.LANTERN);
    }

    /** A cloak on its stand, looking at the stair, and a hat over it. */
    private void dummy(Bay q, int a, int n, Block cloak) {
        int[] c = q.out(a, n);
        if (q.place(c, 1, cloak.defaultBlockState().setValue(BannerBlock.ROTATION, RotationSegment.convertToSegment(q.to.getOpposite())))) q.place(c, 3, hat());
    }

    /** Green that climbs the wall. */
    private void creeper(Bay q, int a, int y) {
        int[] c = q.cell(a, 0);
        if (c == null || open(c[0] + q.to.getStepX(), q.f + y, c[1] + q.to.getStepZ())) return;
        q.put(a, y, 0, Blocks.VINE.defaultBlockState().setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(q.to), true));
    }

    /** Lamps on brackets at every other post of the wall, so that there is light at the height of the eyes. */
    private void sconces(int f) {
        for (int k = 0; k < 12; k += 2) {
            double a = (k + 0.5) * Math.PI / 6;
            for (double r = 11; r > 3; r -= 0.2) {
                int x = (int) Math.floor(C + Math.cos(a) * r), z = (int) Math.floor(C + Math.sin(a) * r);
                if (!inTower(x, f, z)) continue;
                boolean free = over(f) - f > 6;
                for (int y = 3; y < 6; y++) free &= open(x, f + y, z);
                boolean by = false;
                for (Direction d : WAYS) by |= !inTower(x + d.getStepX(), f, z + d.getStepZ()) && get(x + d.getStepX(), f + 5, z + d.getStepZ()).isSolid();
                if (free && by) { set(x, f + 5, z, Blocks.SPRUCE_FENCE); set(x, f + 4, z, KalhnRooms.lamp()); }
                break;
            }
        }
    }

    /** An open fire between pillars of stone, its flue in the wall. */
    private void hearth(Bay q) {
        BlockState brick = of(Blocks.STONE_BRICKS);
        for (int a = -2; a < 2; a++) {
            boolean side = a == -2 || a == 1;
            int[] c = q.cell(a, 0), d = q.cell(a, 1);
            set(c[0], q.f, c[1], brick);
            set(d[0], q.f, d[1], brick);
            for (int y = 1; y < 8; y++) q.put(a, y, 0, y < 3 ? side ? brick : y == 1 ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.FACING, q.to.getOpposite()) : null : y > 3 && side ? null : brick);
            if (side) q.put(a, 4, 0, a < 0 ? KalhnRooms.candles(3) : of(Blocks.POTTED_FERN));
        }
    }

    /** Bundles of herbs under the beams. */
    private void dry(int f) {
        for (int x = C - 8; x < C + 8; x++) for (int z = C - 8; z < C + 8; z++)
            if (inTower(x, f, z) && beam(x, z) && hash(x, z, f) < 0.45 && open(x, over(f) - 2, z) && !open(x, over(f) - 1, z)) set(x, over(f) - 2, z, ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, rnd.nextInt(4)));
    }

    /** Whether a beam goes here: two and two of them, round the stair. */
    private static boolean beam(int x, int z) { return x == C - 4 || x == C + 3 || z == C - 4 || z == C + 3; }

    private static final Block[] PANELS = {Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.OAK_PLANKS, Blocks.CALCITE, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.STONE_BRICKS};

    /** Panels as high as one stands, plaster over them, posts between; books in the wall where they are kept; a floor with a border, and beams. */
    private void line(int f, int k) {
        int up = over(f);
        boolean books = k == 4 || k == 9;
        for (int x = C - 12; x < C + 12; x++) for (int z = C - 12; z < C + 12; z++) {
            boolean in = inTower(x, f, z), edge = false;
            for (Direction d : WAYS) edge |= inTower(x + d.getStepX(), f, z + d.getStepZ()) != in;
            if (in) {
                // the shaft narrows, but the room goes straight up; so no stone of the shaft shows in it either
                for (int y = f + 1; y < up; y++) if (!open(x, y, z) && Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C)) > 3) set(x, y, z, AIR);
                if (get(x, f, z).is(Blocks.SPRUCE_PLANKS) && (k == 0 || Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C)) > 2)) set(x, f, z, k == 0 ? edge ? Blocks.STONE_BRICKS : (x + z & 1) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.ANDESITE : edge ? Blocks.DARK_OAK_PLANKS : k == 1 || k == 5 || k == 8 ? Blocks.OAK_PLANKS : Blocks.SPRUCE_PLANKS);
                if (beam(x, z) && up - f > 6 && open(x, up - 1, z)) set(x, up - 1, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, x == C - 4 || x == C + 3 ? Direction.Axis.Z : Direction.Axis.X));
                continue;
            }
            // not over the way in
            if (!edge || k == 0 && z > C && Math.abs(x + 0.5 - C) < 3) continue;
            double a = Math.atan2(z + 0.5 - C, x + 0.5 - C) / (Math.PI / 6);
            boolean post = Math.abs(a - 0.5 - Math.round(a - 0.5)) * Math.PI / 6 * Math.hypot(x + 0.5 - C, z + 0.5 - C) < 0.55;
            for (int y = f + 1; y < up; y++) {
                int h = y - f;
                if (h > 3 && open(x, y, z) || get(x, y, z).is(Blocks.BROWN_STAINED_GLASS)) continue;
                set(x, y, z, post ? Blocks.STRIPPED_DARK_OAK_LOG : books && h < 7 ? h == 4 ? Blocks.DARK_OAK_PLANKS : Blocks.BOOKSHELF : h < 3 ? PANELS[k] : h == 3 || y == up - 1 ? Blocks.DARK_OAK_PLANKS : Blocks.CALCITE);
            }
        }
    }

    /** Lamps on chains round the stair: from the beams where these cross and, on the wide floors, from their middle too; or from the boards. */
    private void lamps(int f) {
        int up = over(f);
        for (int a = 0; a < 4; a++) {
            int x = (a & 1) == 0 ? C - 4 : C + 3, z = (a & 2) == 0 ? C - 4 : C + 3;
            if (!inTower(x, f, z)) { if (a % 3 == 0) z = a == 0 ? C - 1 : C; else x = a == 1 ? C : C - 1; }
            int y = up - 1;
            while (y > up - 3 && !open(x, y, z)) y--;
            if (!inTower(x, f, z) || !open(x, y, z)) continue;
            if (up - f > 6) set(x, y--, z, Blocks.CHAIN);
            set(x, y, z, KalhnRooms.lamp());
        }
        if (up - f > 6) for (int[] q : new int[][]{{C - 4, C}, {C + 3, C - 1}, {C, C - 4}, {C - 1, C + 3}}) {
            boolean wide = inTower(q[0] + (q[0] < C - 1 ? -2 : q[0] > C ? 2 : 0), f, q[1] + (q[1] < C - 1 ? -2 : q[1] > C ? 2 : 0));
            if (!wide || !open(q[0], up - 2, q[1]) || open(q[0], up - 1, q[1])) continue;
            set(q[0], up - 2, q[1], Blocks.CHAIN);
            set(q[0], up - 3, q[1], KalhnRooms.lamp());
        }
    }

    /** Whether this place is within the walls of the tower, on the floor at that height. */
    private static boolean inTower(int x, int f, int z) {
        double r = girth(f - 35 + 3) - 2.2;
        return Math.hypot(x + 0.5 - C, z + 0.5 - C) < r;
    }

    /** How many places on this floor of the tower one cannot get to from the foot of its stair. */
    private int cut(int f) {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        List<int[]> q = new ArrayList<>();
        q.add(new int[]{C - 2, C - 2});
        seen.add(at(C - 2, C - 2));
        for (int i = 0; i < q.size(); i++) for (Direction d : WAYS) {
            int x = q.get(i)[0] + d.getStepX(), z = q.get(i)[1] + d.getStepZ();
            if (inTower(x, f, z) && bare(x, f, z) && seen.add(at(x, z))) q.add(new int[]{x, z});
        }
        int out = 0;
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) if (inTower(x, f, z) && bare(x, f, z) && !seen.contains(at(x, z))) out++;
        return out;
    }

    private boolean bare(int x, int f, int z) { return !open(x, f, z) && open(x, f + 1, z) && open(x, f + 2, z); }

    void gate() {
        int z0 = C;
        while (use[at(C, z0)] != KalhnTown.WALL) z0++;
        int z1 = z0;
        while (use[at(C, z1)] == KalhnTown.WALL) z1++;
        int mid = C + (int) Math.round(KalhnTown.main(z0 - C));
        for (int x = mid - 9; x <= mid + 9; x++) for (int z = z0 - 2; z <= z1 + 1; z++) {
            int dx = Math.abs(x - mid);
            boolean turret = dx >= 5;
            int top = turret ? 19 : 15;
            for (int y = z < z0 ? 7 : LOW; y <= top; y++) {
                boolean arch = dx <= 2 && y >= 7 && y <= 11 || dx <= 1 && y == 12;
                set(x, y, z, arch ? AIR : y == 6 && dx <= 2 ? paving(x, z) : rampart(x, y, z));
            }
            boolean rim = z == z0 - 2 || z == z1 + 1 || dx == 9 || dx == 5 && turret;
            if (rim) { set(x, top + 1, z, rampart(x, top, z)); if (((x + z) & 1) == 0) set(x, top + 2, z, rampart(x, top, z)); }
        }
        for (int s = -1; s <= 1; s += 2) for (int x = mid - 12; x <= mid + 12; x++) for (int z = z0 - 5; z <= z1 + 4; z++)
            cone(x, z, Math.max(Math.abs(x - mid - s * 7), Math.abs(z + 0.0 - (z0 + z1 - 1) / 2.0) * 0.8), 3.6, 20, 1.7);
        for (int s = -1; s <= 1; s += 2) { set(mid + s * 4, 10, z1 + 2, Blocks.SPRUCE_FENCE); set(mid + s * 4, 9, z1 + 2, KalhnRooms.lamp()); }
        // the quay: a broad stair down to the water, then a wooden landing
        for (int x = mid - 6; x <= mid + 6; x++) for (int z = z1; z < z1 + 12; z++) {
            double h = Math.max(2, 6 - Math.max(0, z - z1 - 2) * 0.5);
            boolean side = Math.abs(x - mid) == 6;
            for (int y = LOW; y <= (int) h; y++) if (z > z1 + 1 || get(x, y, z) == null || y <= 6 && Math.abs(x - mid) > 2) set(x, y, z, y == (int) h ? paving(x, z) : rampart(x, y, z));
            for (int y = (int) h + 1; y < 9; y++) if (z > z1 + 1) set(x, y, z, AIR);
            if (h != (int) h) set(x, (int) h + 1, z, Blocks.STONE_BRICK_SLAB);
            if (side && z > z1 + 1) set(x, (int) h + 1, z, rampart(x, 5, z));
        }
        for (int z = z1 + 12; z < Math.min(N, z1 + 25); z++) for (int x = mid - 2; x <= mid + 2; x++) {
            set(x, 1, z, hash(x, z, 90) < 0.7 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS);
            if (Math.abs(x - mid) == 2 && (z - z1) % 4 == 0) { for (int y = -10; y <= 2; y++) set(x, y, z, Blocks.SPRUCE_LOG); set(x, 3, z, (z - z1) % 8 == 0 ? Blocks.LANTERN : Blocks.SPRUCE_FENCE); }
        }
        // whoever wants the ferry from the other shore rings for it
        set(mid - 2, 2, z1 + 18, Blocks.BELL);
        gateway = z0;
        // a grating drawn up under the arch, lamps along the way through, and cloth at the inner side
        for (int x = mid - 2; x <= mid + 2; x++) for (int y = 11; y < 13; y++) if (y == 11 || Math.abs(x - mid) < 2) set(x, y, z1 - 1, Blocks.IRON_BARS);
        for (int z = z0; z < z1 - 1; z += 3) set(mid, 12, z, KalhnRooms.lamp());
        for (int s = -1; s <= 1; s += 2) {
            set(mid + s * 4, 11, z0 - 3, KalhnRooms.hanging(Blocks.CYAN_WALL_BANNER, Direction.NORTH));
            set(mid + s * 3, 10, z0 - 3, Blocks.SPRUCE_FENCE);
            set(mid + s * 3, 9, z0 - 3, KalhnRooms.lamp());
        }
        wallWalk();
        for (int s = -1; s <= 1; s += 2) turret(mid, s, z0, z1);
    }

    // ------------------------------------------------------------------------------------------------ up on the wall

    /** The way along the top of the sea wall: through the bastions, a rail toward the town, lights, and stairs up to it from the street. */
    private void wallWalk() {
        int top = 11;
        for (int i = 0; i < bastions.size(); i++) { double[] b = bastions.get(i); guardroom(b[0], b[1], b[2], (int) b[3], i); }
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) if (use[at(x, z)] == KalhnTown.WALL && !rooms.contains(at(x, z))) {
            double q = rr[at(x, z)] - KalhnTown.RIM;
            boolean brink = false;
            for (Direction d : WAYS) brink |= paved(x + d.getStepX(), z + d.getStepZ()) || use[at(x + d.getStepX(), z + d.getStepZ())] == KalhnTown.YARD;
            if (q > 2.1) {
                // a light between two merlons
                if (Math.floorMod((int) Math.floor(Math.atan2(z - C, x - C) * KalhnTown.RIM), 24) == 2 && open(x, top + 2, z) && !open(x, top + 1, z)) set(x, top + 2, z, Blocks.LANTERN);
                continue;
            }
            if (gated(x, z)) continue;
            if (!brink) {
                for (int y = top + 1; y <= top + 3; y++) set(x, y, z, AIR);
                set(x, top, z, KalhnTown.paving(x, z).is(Blocks.SMOOTH_STONE) ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
            } else if (open(x, top + 1, z)) set(x, top + 1, z, Blocks.STONE_BRICK_WALL);
        }
        List<int[]> done = new ArrayList<>();
        for (int n = 0; n < N * N && done.size() < 6; n++) {
            int c = (int) (n * 4001L % (N * N)), x = c % N, z = c / N;
            if (x < 9 || z < 9 || x > N - 10 || z > N - 10 || !paved(x, z)) continue;
            boolean far = true;
            for (int[] o : done) far &= Math.hypot(o[0] - x, o[1] - z) > 48;
            if (!far) continue;
            for (Direction d : WAYS) for (int s = -1; s <= 1; s += 2) if (far && stair(x, z, d, s)) { done.add(new int[]{x, z}); far = false; }
        }
    }

    /** Whether this place is in the gatehouse, which is as wide as its two turrets. */
    private boolean gated(int x, int z) { return z > C && Math.abs(x - C - Math.round(KalhnTown.main(gateway - C))) <= 9; }

    private int gateway;

    /** Seven steps along the wall from here, going {@code d}; {@code s} is the hand on which the wall is. */
    private boolean stair(int x, int z, Direction d, int s) {
        Direction r = s > 0 ? d.getClockWise() : d.getCounterClockWise();
        int g = top(x, z), rise = 11 - g;
        if (g != 6) return false;
        for (int n = -1; n <= rise + 1; n++) for (int b = 0; b < 3; b++) {
            int px = x + n * d.getStepX() - b * r.getStepX(), pz = z + n * d.getStepZ() - b * r.getStepZ();
            if (!paved(px, pz) || top(px, pz) != g) return false;
            for (int y = g + 1; y < g + (b == 0 && n >= 0 ? 9 : 4); y++) if (!open(px, y, pz)) return false;
            if (b == 0 && n >= 0 && use[at(px + r.getStepX(), pz + r.getStepZ())] != KalhnTown.WALL) return false;
        }
        int lx = x + rise * d.getStepX() + r.getStepX(), lz = z + rise * d.getStepZ() + r.getStepZ();
        if (!open(lx, 13, lz) || gated(lx, lz) || !get(lx, 12, lz).is(Blocks.STONE_BRICK_WALL) || !open(lx + r.getStepX(), 12, lz + r.getStepZ())) return false;
        for (int n = 0; n <= rise; n++) {
            int px = x + n * d.getStepX(), pz = z + n * d.getStepZ(), y = Math.min(11, g + 1 + n);
            for (int u = g + 1; u < y; u++) set(px, u, pz, masonry(px, u, pz));
            set(px, y, pz, n < rise ? Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d) : Blocks.STONE_BRICKS.defaultBlockState());
        }
        // at its head the rail goes round the landing instead
        set(lx, 12, lz, AIR);
        set(x + rise * d.getStepX(), 12, z + rise * d.getStepZ(), AIR);
        return true;
    }

    private boolean is(int x, int y, int z, Block of) { BlockState s = get(x, y, z); return s != null && s.is(of); }

    /** Where the floors of the round rooms are. */
    private final java.util.Set<Integer> rooms = new java.util.HashSet<>();

    private final List<double[]> bastions = new ArrayList<>();

    /**
     * Inside a bastion, on the way along the wall: a round room with slits to the sea. The way leads through its inner half; in the
     * outer half the watch has its table, its rest, or its look-out, straight along one side, whatever way the wall runs there.
     */
    private void guardroom(double cx, double cz, double rad, int top, int k) {
        double ox = (cx - C) / Math.hypot(cx - C, cz - C), oz = (cz - C) / Math.hypot(cx - C, cz - C), way = Math.atan2(oz, ox);
        int f = 11, up = top > 15 ? 5 : 4;
        List<int[]> room = new ArrayList<>();
        for (int x = (int) (cx - rad); x <= cx + rad; x++) for (int z = (int) (cz - rad); z <= cz + rad; z++) {
            double d = Math.hypot(x + 0.5 - cx, z + 0.5 - cz), a = Math.atan2(z + 0.5 - cz, x + 0.5 - cx) - way;
            a = Math.abs(Math.atan2(Math.sin(a), Math.cos(a)));
            if (gated(x, z)) continue;
            if (d < rad - 1.2) {
                set(x, f, z, Blocks.SPRUCE_PLANKS);
                for (int y = f + 1; y < f + up; y++) set(x, y, z, AIR);
                set(x, f + up, z, Blocks.SPRUCE_PLANKS);
                room.add(new int[]{x, z});
            } else if (d < rad && (a * d < 0.55 || Math.abs(a - 1) * d < 0.55)) set(x, f + 2, z, AIR);
        }
        if (room.isEmpty()) return;
        for (int[] c : room) rooms.add(at(c[0], c[1]));
        // plaster, and posts of wood where the wall is thick enough to hide them from the sea
        List<int[]> posts = new ArrayList<>();
        for (int[] c : room) for (Direction d : WAYS) {
            int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
            if (open(x, f + 1, z) || rooms.contains(at(x, z))) continue;
            boolean thick = true;
            for (Direction o : WAYS) for (int y = 1; y < up; y++) thick &= rooms.contains(at(x + o.getStepX(), z + o.getStepZ())) || !open(x + o.getStepX(), f + y, z + o.getStepZ());
            for (int[] o : posts) thick &= Math.max(Math.abs(o[0] - x), Math.abs(o[1] - z)) > 1;
            if (thick) posts.add(new int[]{x, z});
            for (int y = 1; y < up; y++) if (!open(x, f + y, z) && (thick || !get(x, f + y, z).is(Blocks.STRIPPED_DARK_OAK_LOG))) set(x, f + y, z, thick ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.CALCITE);
        }
        Direction out = Direction.getNearest(ox, 0, oz), right = out.getClockWise();
        if (right.getStepX() * ox + right.getStepZ() * oz < 0) right = right.getOpposite();
        Guard g = new Guard((int) Math.floor(cx), (int) Math.floor(cz), f, out, right, ox, oz, room);
        BlockState table = of(ModBlocks.HOUSE_TABLE.get()), stool = KalhnRooms.stool(), lit = KalhnRooms.candles(3), lantern = of(Blocks.LANTERN);
        int far = g.deep(out);
        // along the outer side
        for (int u = -1; u < 2; u++) switch (k % 3) {
            case 0 -> {
                g.put(u, far, 1, KalhnRooms.chair(out));
                g.put(u, far - 1, 1, table);
                g.put(u, far - 1, 2, u == 0 ? lit : u > 0 ? KalhnRooms.inkwell() : of(Blocks.CAKE));
                g.put(u, far - 2, 1, stool);
            }
            case 1 -> {
                if (u == 0) continue;
                BlockState bed = (u < 0 ? Blocks.CYAN_BED : Blocks.BROWN_BED).defaultBlockState().setValue(BedBlock.FACING, out);
                if (!g.free(u, far, 1) || !g.free(u, far - 1, 1)) continue;
                g.put(u, far, 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
                g.put(u, far - 1, 1, bed);
            }
            default -> {
                g.put(u, far, 1, u == 0 ? KalhnRooms.barrel(Direction.UP) : KalhnRooms.chair(out));
                g.put(u, far, 2, u == 0 ? KalhnRooms.facing(ModBlocks.ARCANE_LENS.get(), out.getOpposite()) : null);
                g.put(u, far - 2, 1, u == 0 ? null : stool);
            }
        }
        if (k % 3 == 1) { g.put(0, far, 1, KalhnRooms.barrel(Direction.UP)); g.put(0, far, 2, lantern); }
        // a stove at one end, casks and a chest at the other
        int side = g.deep(right);
        BlockState cask = KalhnRooms.barrel(right.getOpposite());
        g.put(0, side, right, 1, KalhnRooms.lit(Blocks.FURNACE, right.getOpposite()));
        for (int y = 2; y < up; y++) g.put(0, side, right, y, of(y == 2 ? Blocks.STONE_BRICKS : Blocks.STONE_BRICK_WALL));
        g.put(1, side, right, 1, k % 2 == 0 ? cask : KalhnRooms.facing(Blocks.CHEST, right.getOpposite()));
        g.put(1, side, right, 2, k % 2 == 0 ? cask : null);
        g.put(-1, side, right, 1, KalhnRooms.barrel(Direction.UP));
        g.put(-1, side, right, 2, k % 2 == 0 ? of(Blocks.POTTED_FERN) : hat());
        // a bench along the side toward the town, a hat or two over it
        int back = g.deep(out.getOpposite());
        for (int u = -2; u < 3; u++) {
            int[] c = g.at(u, -back), b = g.at(u, -back - 1);
            if (!g.in(c) || g.in(b) || open(b[0], f + 1, b[1]) || open(b[0], f + 3, b[1]) || (c[0] - g.x) * ox + (c[1] - g.z) * oz > -1.3) continue;
            if (Math.abs(u) < 2) { set(c[0], f + 1, c[1], KalhnRooms.chair(out.getOpposite())); continue; }
            set(c[0], f + 1, c[1], KalhnRooms.barrel(Direction.UP));
            set(c[0], f + 2, c[1], u < 0 ? hat() : of(Blocks.POTTED_FERN));
        }
        for (int u = -1; u < 2; u++) for (int v = -1; v < 1; v++) { int[] c = g.at(u, v); if (g.in(c)) carpet(c[0], f, c[1], k % 2 == 0 ? Blocks.CYAN_CARPET : Blocks.BROWN_CARPET); }
        // two lamps, cloth on the wall
        for (int n = -1; n < 2; n += 2) { int[] c = g.at(n, 1); if (open(c[0], f + up - 1, c[1]) && !open(c[0], f + up, c[1])) set(c[0], f + up - 1, c[1], KalhnRooms.lamp()); }
        for (int[] c : room) for (Direction d : WAYS) {
            int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
            double a = Math.atan2(c[1] + 0.5 - cz, c[0] + 0.5 - cx) - way;
            a = Math.abs(Math.atan2(Math.sin(a), Math.cos(a)));
            if (Math.abs(a - 0.5) < 0.22 && Math.hypot(x + 0.5 - cx, z + 0.5 - cz) >= rad - 1.2 && !open(x, f + 3, z) && open(c[0], f + 3, c[1]) && open(c[0], f + 2, c[1]))
                set(c[0], f + 3, c[1], KalhnRooms.hanging(k % 2 == 0 ? Blocks.CYAN_WALL_BANNER : Blocks.BROWN_WALL_BANNER, d.getOpposite()));
        }
        // boards at the foot of the walls, breast-high; not under the slits, nor where the way comes in
        for (int[] c : room) for (Direction d : WAYS) {
            int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
            if (rooms.contains(at(x, z)) || open(x, f + 1, z) || open(x, f + 2, z) || !open(c[0], f + 1, c[1])) continue;
            set(c[0], f + 1, c[1], KalhnRooms.panel(Blocks.SPRUCE_TRAPDOOR, d.getOpposite()));
            if (open(c[0], f + 2, c[1])) set(c[0], f + 2, c[1], KalhnRooms.panel(Blocks.SPRUCE_TRAPDOOR, d.getOpposite()));
        }
    }

    /** The places of a round room by its own two ways: {@code u} along its outer side, {@code v} toward the sea. */
    private final class Guard {
        final int x, z, f;
        final Direction out, right;
        final double ox, oz;
        final List<int[]> room;

        Guard(int x, int z, int f, Direction out, Direction right, double ox, double oz, List<int[]> room) { this.x = x; this.z = z; this.f = f; this.out = out; this.right = right; this.ox = ox; this.oz = oz; this.room = room; }

        int[] at(int u, int v) { return new int[]{x + u * right.getStepX() + v * out.getStepX(), z + u * right.getStepZ() + v * out.getStepZ()}; }

        boolean in(int[] c) { for (int[] r : room) if (r[0] == c[0] && r[1] == c[1]) return true; return false; }

        /** How far one can go from the middle, three abreast. */
        int deep(Direction d) {
            int n = 0;
            for (Direction s = d.getClockWise(); in(new int[]{x + (n + 1) * d.getStepX() + s.getStepX(), z + (n + 1) * d.getStepZ() + s.getStepZ()}) && in(new int[]{x + (n + 1) * d.getStepX() - s.getStepX(), z + (n + 1) * d.getStepZ() - s.getStepZ()}); ) n++;
            return n;
        }

        /** Free, and off the way along the wall. */
        boolean free(int u, int v, int y) { int[] c = at(u, v); return in(c) && (c[0] - x) * ox + (c[1] - z) * oz > 0.9 && open(c[0], f + y, c[1]); }

        void put(int u, int v, int y, BlockState s) { int[] c = at(u, v); if (s != null && free(u, v, y) && (y == 1 || !open(c[0], f + y - 1, c[1]))) set(c[0], f + y, c[1], s); }

        /** The same along the side {@code d}, one step further out than its middle. */
        void put(int t, int n, Direction d, int y, BlockState s) { put(d == right ? n : t, d == right ? t + 2 : n, y, s); }
    }

    /** The room in a turret of the gate: in from the way along the wall, up a stair, and out over the arch to the other one. */
    private void turret(int mid, int s, int z0, int z1) {
        int f = 11, deck = 15, a = z0 - 1, b = z1;
        for (int d = 6; d < 9; d++) for (int z = a; z <= b; z++) {
            int x = mid + s * d;
            set(x, f, z, Blocks.SPRUCE_PLANKS);
            for (int y = f + 1; y < 19; y++) set(x, y, z, AIR);
            set(x, 19, z, Blocks.SPRUCE_PLANKS);
        }
        for (int d = 5; d < 10; d++) for (int z = a - 1; z <= b + 1; z++) {
            // boards on the inner side of its walls; they are one stone thick, so only where the stair and the arch are behind
            if (d == 5 && z >= a && z <= b) for (int y = f + 1; y < deck; y++) set(mid + s * d, y, z, y == f + 3 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
        }
        // the door to the wall
        int door = 0;
        for (int z = a; z <= b; z++) {
            int x = mid + s * 10;
            if (door > 1 || !open(x, f + 1, z) || !open(x, f + 2, z) || open(x, f, z)) continue;
            door++;
            for (int y = f + 1; y < f + 4; y++) set(mid + s * 9, y, z, AIR);
            set(mid + s * 9, f, z, Blocks.STONE_BRICKS);
        }
        // the stair goes up along the inner side toward the sea, and through the wall onto the deck
        for (int n = 0; n < 5; n++) {
            int x = mid + s * 6, z = b - 4 + n, y = Math.min(deck, f + 1 + n);
            for (int u = f + 1; u < y; u++) set(x, u, z, u == y - 1 && n < 4 ? KalhnRooms.under(Blocks.SPRUCE_STAIRS, Direction.NORTH) : AIR);
            set(x, y, z, n < 4 ? KalhnRooms.chair(Direction.SOUTH) : of(Blocks.SPRUCE_PLANKS));
        }
        for (int y = deck + 1; y < deck + 4; y++) set(mid + s * 5, y, b, AIR);
        set(mid + s * 6, f + 1, b, KalhnRooms.barrel(Direction.UP));
        set(mid + s * 6, f + 1, b - 1, KalhnRooms.barrel(Direction.NORTH));
        // slits to the sea and to the town
        for (int y : new int[]{f + 2, f + 6}) { set(mid + s * 7, y, b + 1, AIR); set(mid + s * 7, y, a - 1, AIR); }
        // who keeps the gate sits here
        Direction in = s > 0 ? Direction.WEST : Direction.EAST;
        BlockState[] low = {KalhnRooms.chair(Direction.SOUTH), of(ModBlocks.HOUSE_TABLE.get()), KalhnRooms.chair(Direction.NORTH), KalhnRooms.facing(Blocks.CHEST, in)}, on = {null, KalhnRooms.candles(3), null, null};
        for (int n = 0; n < low.length; n++) {
            int x = mid + s * 8, z = b - n;
            boolean way = open(mid + s * 9, f + 1, z) || open(mid + s * 9, f + 1, z - 1) && n < 3 && open(mid + s * 9, f + 1, z);
            if (way) break;
            set(x, f + 1, z, low[n]);
            if (on[n] != null) set(x, f + 2, z, on[n]);
        }
        for (int y = f + 5; y < 19; y++) set(mid + s * 7, y, (a + b) / 2, y == f + 5 ? KalhnRooms.lamp() : of(Blocks.CHAIN));
        set(mid + s * 8, 14, a, KalhnRooms.hanging(Blocks.CYAN_WALL_BANNER, Direction.SOUTH));
        // out on the deck, beside its door: a bench and a lantern before one turret, casks and the glass they look through before the other
        BlockState cask = KalhnRooms.barrel(in), up = KalhnRooms.barrel(Direction.UP), bench = KalhnRooms.chair(in.getOpposite());
        BlockState[] there = s > 0 ? new BlockState[]{up, bench, bench, up} : new BlockState[]{up, cask, cask, up};
        BlockState[] over = s > 0 ? new BlockState[]{of(Blocks.LANTERN), null, null, of(Blocks.POTTED_FERN)} : new BlockState[]{KalhnRooms.facing(ModBlocks.ARCANE_LENS.get(), in), null, up, of(Blocks.LANTERN)};
        for (int n = 0; n < there.length && b - 2 - n >= a; n++) {
            int x = mid + s * 4, z = b - 2 - n;
            if (!open(x, deck + 1, z)) continue;
            set(x, deck + 1, z, there[n]);
            if (over[n] != null) set(x, deck + 2, z, over[n]);
            if (n == 1 || n == 2 && s > 0) set(x, deck + 3, z, KalhnRooms.hanging(Blocks.CYAN_WALL_BANNER, in));
        }
    }
}
