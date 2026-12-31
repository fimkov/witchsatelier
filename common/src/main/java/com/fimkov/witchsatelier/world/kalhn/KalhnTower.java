package com.fimkov.witchsatelier.world.kalhn;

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
        for (int x = C - 3; x <= C + 2; x++) for (int y = y0 + 1; y <= y0 + 6; y++) for (int z = C + 12; z < C + 13; z++) if (x == C - 3 || x == C + 2 || y == y0 + 6 || y == y0 + 5 && (x == C - 2 || x == C + 1)) set(x, y, z, Blocks.STONE_BRICKS);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) climb(f, f + 8 > y0 + high ? 5 : 8);
        for (int f = y0, k = 0; f < y0 + high; f += 8, k++) storey(f, k);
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
        // a rail round the well in the floor above
        int top = f + rise;
        for (int x = -3; x <= 2; x++) for (int z = -3; z <= 2; z++) {
            if (Math.max(Math.abs(x + 0.5), Math.abs(z + 0.5)) != 2.5 || !open(C + x, top + 1, C + z) || open(C + x, top, C + z)) continue;
            boolean by = false;
            for (Direction d : WAYS) {
                int a = x + d.getStepX(), b = z + d.getStepZ();
                by |= Math.max(Math.abs(a + 0.5), Math.abs(b + 0.5)) == 1.5 && open(C + a, top, C + b);
            }
            if (by) set(C + x, top + 1, C + z, Blocks.SPRUCE_FENCE);
        }
    }

    /** What the watch has on this floor of the tower, along its wall. */
    void storey(int f, int k) {
        List<int[]> wall = new ArrayList<>();
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) {
            if (!inTower(x, f, z)) continue;
            Direction in = null;
            for (Direction d : WAYS) if (!inTower(x - d.getStepX(), f, z - d.getStepZ()) && (in == null || Math.abs(d.getAxis() == Direction.Axis.X ? x + 0.5 - C : z + 0.5 - C) > Math.abs(in.getAxis() == Direction.Axis.X ? x + 0.5 - C : z + 0.5 - C))) in = d;
            // the way in stays free
            if (in == null || k == 0 && z > C && Math.abs(x + 0.5 - C) < 3) continue;
            wall.add(new int[]{x, z, in.get2DDataValue()});
        }
        wall.sort(java.util.Comparator.comparingDouble(q -> Math.atan2(q[1] + 0.5 - C, q[0] + 0.5 - C)));
        int n = 0, chests = 0;
        for (int[] q : wall) {
            int x = q[0], z = q[1];
            Direction in = Direction.from2DDataValue(q[2]);
            double t = hash(x, z + f * 7, 130);
            n++;
            if (t > 0.86) continue;
            boolean chest = chests == 0 && n > 3 || chests == 1 && n > wall.size() * 0.6;
            BlockState barrel = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, hash(x, z, f) < 0.4 ? Direction.UP : in), books = Blocks.BOOKSHELF.defaultBlockState(), low, on = null, high = null;
            BlockState lit = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2 + (n & 1)).setValue(CandleBlock.LIT, true), bench = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in.getOpposite());
            switch (k % 6) {
                // the hall: benches, casks
                case 0 -> { low = n % 5 < 3 ? bench : barrel; if (low == barrel) on = n % 2 == 0 ? lit : Blocks.POTTED_FERN.defaultBlockState(); }
                case 1 -> { low = n % 4 == 3 ? Blocks.HAY_BLOCK.defaultBlockState() : barrel; if (n % 3 != 0) on = n % 4 == 3 ? null : barrel; }
                case 2 -> { low = n % 7 == 3 ? Blocks.LECTERN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in) : books; if (low == books) { on = books; high = n % 3 == 0 ? lit : books; } }
                case 3 -> { low = n % 6 == 0 ? Blocks.CARTOGRAPHY_TABLE.defaultBlockState() : n % 6 == 3 ? Blocks.CRAFTING_TABLE.defaultBlockState() : n % 2 == 0 ? barrel : bench; if (low == barrel) on = com.fimkov.witchsatelier.registry.ModBlocks.INKWELL.get().defaultBlockState(); }
                case 4 -> { low = n % 3 == 0 ? barrel : n % 3 == 1 ? bench : books; if (low == barrel) on = lit; if (low == books) on = Blocks.POTTED_AZALEA.defaultBlockState(); }
                default -> { low = n % 4 == 0 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, in.getAxis()) : barrel; if (n % 4 < 2) on = low; }
            }
            if (chest) { low = Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in); on = high = null; }
            int before = cut(f);
            set(x, f + 1, z, low);
            if (cut(f) > before) { set(x, f + 1, z, AIR); continue; }
            if (chest) chests++;
            if (on != null) set(x, f + 2, z, on);
            if (high != null) set(x, f + 3, z, high);
        }
        // a rug where there is room for one between the stair and the wall
        Block rug = new Block[]{Blocks.RED_CARPET, null, Blocks.GREEN_CARPET, Blocks.BROWN_CARPET, Blocks.CYAN_CARPET, null}[k % 6];
        for (int x = C - 11; x < C + 11; x++) for (int z = C - 11; z < C + 11; z++) {
            double d = Math.hypot(x + 0.5 - C, z + 0.5 - C), far = Math.max(Math.abs(x + 0.5 - C), Math.abs(z + 0.5 - C));
            if (rug != null && far > 3 && d < 5.4 && inTower(x, f, z) && open(x, f + 1, z) && !(k == 0 && z > C && Math.abs(x + 0.5 - C) < 2)) set(x, f + 1, z, rug);
        }
        // lamps on chains from the floor above
        int up = Math.min(f + 7, 35 + 92 - 1);
        for (int a = 0; a < 4; a++) {
            int x = (a & 1) == 0 ? C - 4 : C + 3, z = (a & 2) == 0 ? C - 4 : C + 3;
            if (!inTower(x, f, z) || open(x, up + 1, z) || !open(x, up, z) || !open(x, up - 2, z)) { x = (a & 1) == 0 ? C - 4 : C + 3; z = (a & 2) == 0 ? C - 1 : C; }
            if (!inTower(x, f, z) || open(x, up + 1, z)) continue;
            set(x, up, z, Blocks.CHAIN);
            set(x, up - 1, z, Blocks.CHAIN);
            set(x, up - 2, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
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
        for (int s = -1; s <= 1; s += 2) { set(mid + s * 4, 10, z1 + 2, Blocks.SPRUCE_FENCE); set(mid + s * 4, 9, z1 + 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)); }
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
    }
}
