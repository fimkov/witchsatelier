package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import java.util.ArrayList;
import java.util.List;

/** What is out of doors: the market and its stalls, the square at the tower, yards, trees and lamps. */
final class KalhnCourts extends KalhnPart {
    KalhnCourts(KalhnTown town) { super(town); }

    void market() {
        int z0 = C;
        while (use[at(C, z0)] != KalhnTown.WALL) z0++;
        int mid = C + (int) Math.round(KalhnTown.main(z0 - C));
        Block[] cloth = {Blocks.LIGHT_GRAY_WOOL, Blocks.WHITE_WOOL, Blocks.BROWN_WOOL, Blocks.BROWN_TERRACOTTA, Blocks.GREEN_WOOL};
        int[] kind = {TownTrades.INKS, TownTrades.STATIONER, TownTrades.HATTER, TownTrades.BAKER, TownTrades.HERBS};
        int n = 0;
        for (int z = z0 - 18; z <= z0 - 6; z += 6) for (int s = -1; s <= 0; s += 2) stall(mid + s * 13, z, s, cloth[n % cloth.length], kind[n++ % kind.length]);
        for (int s = -1; s <= 1; s += 2) stall(mid + s * 5, z0 - 7, s, cloth[n % cloth.length], kind[n++ % kind.length]);
        pavilion(mid - 7, z0 - 15);
        cart();
    }

    /** The little pavilion by the foot of the stairs: four posts, a pointed cloth roof and counters all round. */
    private void pavilion(int cx, int cz) {
        from(cx, cz, 197);
        town.pavilion = new int[]{cx, cz};
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (use[at(cx + x, cz + z)] != KalhnTown.MARKET) continue;
            if (d == 3) set(cx + x, 10, cz + z, Blocks.BROWN_CARPET);
            else set(cx + x, 10 + (2 - d), cz + z, d == 0 ? Blocks.BROWN_TERRACOTTA : Blocks.BROWN_WOOL);
            if (d == 2 && Math.abs(x) == Math.abs(z)) for (int y = 7; y <= 9; y++) set(cx + x, y, cz + z, Blocks.SPRUCE_FENCE);
            else if (d == 2 && z == 2) set(cx + x, 7, cz + z, counter(Direction.SOUTH, TownTrades.CONTRAPTIONS, x + 1));
            else if (d == 2 && z != -2) { set(cx + x, 7, cz + z, Blocks.SPRUCE_PLANKS); set(cx + x, 8, cz + z, ware()); }
            if (d == 0) set(cx, 11, cz, KalhnRooms.lamp());
        }
    }

    /** A stall five long: posts, a sloping cloth, a counter toward the passage and wares behind. {@code s}: the side it backs onto. */
    private static BlockState counter(Direction to, int kind, int part) {
        return com.fimkov.witchsatelier.registry.ModBlocks.STALL.get().defaultBlockState().setValue(StallBlock.FACING, to).setValue(StallBlock.KIND, kind).setValue(StallBlock.PART, part);
    }

    private void stall(int x, int z, int s, Block cloth, int kind) { stall(x, 6, z, s, cloth, kind); }

    private void stall(int x, int g, int z, int s, Block cloth, int kind) {
        from(x, z, 196);
        town.stalls.add(new KalhnTown.Stall(x + s, g, z + 2, s, kind));
        for (int dz = 0; dz < 5; dz++) for (int k = -1; k < 4; k++) {
            int px = x + s * k, pz = z + dz;
            byte u = use[at(px, pz)];
            if (u != KalhnTown.MARKET && (g == 6 || u != KalhnTown.STREET) || !open(px, g + 3, pz) || Math.abs(ground[at(px, pz)] - g) > 0.2) continue;
            if (k >= 0) set(px, g + 1, pz, AIR);
            // striped along, the lighter stripe white or gray
            Block stripe = dz % 2 == 0 ? cloth : cloth == Blocks.WHITE_WOOL ? Blocks.LIGHT_GRAY_WOOL : Blocks.WHITE_WOOL;
            BlockState roof = stripe.defaultBlockState();
            set(px, k < 1 ? g + 3 : g + 4, pz, k == -1 ? carpet(stripe) : roof);
            if ((dz == 0 || dz == 4) && (k == 0 || k == 3)) for (int y = 1; y <= (k == 0 ? 2 : 3); y++) set(px, g + y, pz, Blocks.SPRUCE_FENCE);
            else if (k == 0) {
                // from the customer's left to the right
                set(px, g + 1, pz, counter(s > 0 ? Direction.WEST : Direction.EAST, kind, s > 0 ? dz - 1 : 3 - dz));
                set(px, g + 2, pz, AIR);
            } else if (k == 3) goods(px, g, pz, dz, kind, s > 0 ? Direction.WEST : Direction.EAST);
            if (k == 1 && dz == 2) set(px, g + 3, pz, KalhnRooms.lamp());
        }
    }

    /** What a seller has behind them: crates and what goes with the trade, stacked up between the posts. */
    private void goods(int x, int g, int z, int n, int kind, Direction to) {
        BlockState crate = KalhnRooms.barrel(to), up = KalhnRooms.barrel(Direction.UP), low, on = null;
        switch (kind) {
            case TownTrades.INKS -> { low = n == 2 ? up : crate; on = n == 2 ? KalhnRooms.inkwell() : n == 1 ? crate : null; }
            case TownTrades.STATIONER -> { low = n == 2 ? up : Blocks.BOOKSHELF.defaultBlockState(); on = n == 2 ? KalhnRooms.inkwell() : n == 1 ? low : null; }
            case TownTrades.HATTER -> { low = up; on = n == 3 ? Blocks.CYAN_CARPET.defaultBlockState() : com.fimkov.witchsatelier.registry.ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(com.fimkov.witchsatelier.block.HatBlock.KIND, n % 3); }
            case TownTrades.BAKER -> { low = n == 1 ? Blocks.HAY_BLOCK.defaultBlockState() : up; on = n == 2 ? Blocks.CAKE.defaultBlockState() : n == 3 ? crate : null; }
            default -> { low = n == 1 ? Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 6) : up; on = n == 2 ? Blocks.POTTED_FERN.defaultBlockState() : n == 3 ? Blocks.POTTED_ALLIUM.defaultBlockState() : null; }
        }
        set(x, g + 1, z, low);
        if (on != null) set(x, g + 2, z, on);
    }

    /** A handcart with its load, where the market has room for one. */
    private void cart() {
        for (int n = 0; n < N * N; n++) {
            int c = (int) (n * 7001L % (N * N)), x = c % N, z = c / N;
            if (use[at(x, z)] != KalhnTown.MARKET || Math.abs(x + 0.5 - C - KalhnTown.main(z - C)) < 6) continue;
            Nook q = new Nook(x, z, 6, Direction.WEST);
            boolean ok = true, by = false;
            for (int a = -2; a < 6 && ok; a++) for (int b = -2; b < 5 && ok; b++) {
                int px = q.x(a, b), pz = q.z(a, b);
                boolean near = a >= -1 && a < 5 && b >= -1 && b < 4;
                for (int y = 7; y < 10; y++) if (near) ok &= open(px, y, pz); else by |= !open(px, y, pz);
                ok &= !near || use[at(px, pz)] == KalhnTown.MARKET;
            }
            // beside something, not in the middle of the way
            if (!ok || !by) continue;
            for (int a = 0; a < 3; a++) q.put(a, 1, 1, KalhnRooms.board());
            q.put(0, 2, 1, Blocks.HAY_BLOCK);
            q.put(1, 2, 1, KalhnRooms.barrel(Direction.UP));
            q.put(2, 2, 1, Blocks.PUMPKIN);
            q.put(1, 3, 1, Blocks.POTTED_FERN);
            q.put(3, 1, 1, Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, q.right).setValue(FenceGateBlock.OPEN, true));
            for (int b = 0; b < 3; b += 2) q.put(1, 1, b, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.WALL).setValue(HorizontalDirectionalBlock.FACING, b == 0 ? q.back : q.back.getOpposite()));
            return;
        }
    }

    /** A cloth's fringe hangs one lower as a slab of like colour. */
    private static BlockState carpet(Block cloth) {
        Block b = cloth == Blocks.BROWN_WOOL ? Blocks.BROWN_CARPET : cloth == Blocks.LIGHT_GRAY_WOOL ? Blocks.LIGHT_GRAY_CARPET : cloth == Blocks.WHITE_WOOL ? Blocks.WHITE_CARPET : cloth == Blocks.GREEN_WOOL ? Blocks.GREEN_CARPET : Blocks.BROWN_CARPET;
        return b.defaultBlockState();
    }

    private BlockState ware() {
        return switch (rnd.nextInt(9)) {
            case 0 -> Blocks.POTTED_FERN.defaultBlockState();
            case 1 -> Blocks.POTTED_BLUE_ORCHID.defaultBlockState();
            case 2 -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3);
            case 3 -> Blocks.BREWING_STAND.defaultBlockState();
            case 4 -> Blocks.POTTED_RED_TULIP.defaultBlockState();
            case 5 -> Blocks.PURPLE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2);
            case 6 -> Blocks.FLOWER_POT.defaultBlockState();
            case 7 -> Blocks.SMALL_AMETHYST_BUD.defaultBlockState();
            default -> Blocks.POTTED_AZALEA.defaultBlockState();
        };
    }

    // ------------------------------------------------------------------------------------------------ courts

    /** A walled court between the houses: its corners with the wall, the height of its ground, and where its gate is (or -1). */
    private record Court(int x0, int z0, int x1, int z1, int g, int gx, int gz) {
        boolean rim(int x, int z) { return x == x0 || x == x1 || z == z0 || z == z1; }
    }

    private final List<Court> courts = new ArrayList<>();

    /** Before the ground is made: strips too narrow for anything are paved, and of the rest level courts are cut, the largest first. */
    void lay() {
        for (int n = 0; n < 2; n++) {
            List<int[]> verge = new ArrayList<>();
            for (int x = 3; x < N - 3; x++) for (int z = 3; z < N - 3; z++) if (use[at(x, z)] == KalhnTown.FREE) for (Direction d : WAYS) {
                if (!paved(x + d.getStepX(), z + d.getStepZ())) continue;
                int back = 1;
                while (back < 3 && use[at(x - back * d.getStepX(), z - back * d.getStepZ())] == KalhnTown.FREE) back++;
                if (back < 3 && !paved(x - back * d.getStepX(), z - back * d.getStepZ())) { verge.add(new int[]{at(x, z), at(x + d.getStepX(), z + d.getStepZ())}); break; }
            }
            for (int[] v : verge) { use[v[0]] = KalhnTown.STREET; ground[v[0]] = ground[v[1]]; }
        }
        while (true) {
            Court best = null;
            double most = 0;
            for (int x = 3; x < N - 14; x++) for (int z = 3; z < N - 14; z++) if (use[at(x, z)] == KalhnTown.FREE) {
                int wide = 11;
                for (int d = 0; d < 11 && wide >= 5; d++) {
                    int w = 0;
                    while (w < wide && use[at(x + w, z + d)] == KalhnTown.FREE) w++;
                    wide = w;
                    // neither slivers nor squares without end
                    if (d < 4 || wide < 5 || d == 4 && wide == 5) continue;
                    double v = wide * (d + 1) - 0.8 * Math.abs(wide - d - 1);
                    if (v > most) { most = v; best = new Court(x, z, x + wide - 1, z + d, 0, -1, -1); }
                }
            }
            if (best == null) break;
            best = gated(best);
            courts.add(best);
            for (int x = best.x0; x <= best.x1; x++) for (int z = best.z0; z <= best.z1; z++) { use[at(x, z)] = KalhnTown.YARD; ground[at(x, z)] = best.g; }
        }
        plots();
    }

    /** A piece of ground between the houses that is no court, and those of its cells that are more than a strip. */
    private record Plot(List<int[]> all, List<int[]> green) {}

    private final List<Plot> plots = new ArrayList<>();

    private boolean unused(int x, int z) { return use[at(x, z)] == KalhnTown.FREE; }

    /** What is left over is laid out in level terraces, one or two steps high, before the ground is made. */
    private void plots() {
        boolean[] seen = new boolean[N * N];
        for (int x0 = 1; x0 < N - 1; x0++) for (int z0 = 1; z0 < N - 1; z0++) if (unused(x0, z0) && !seen[at(x0, z0)]) {
            Plot p = new Plot(new ArrayList<>(), new ArrayList<>());
            p.all.add(new int[]{x0, z0});
            seen[at(x0, z0)] = true;
            float low = 99, high = 0;
            for (int n = 0; n < p.all.size(); n++) {
                int[] c = p.all.get(n);
                low = Math.min(low, ground[at(c[0], c[1])]);
                high = Math.max(high, ground[at(c[0], c[1])]);
                for (Direction d : WAYS) {
                    int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
                    if (unused(x, z) && !seen[at(x, z)]) { seen[at(x, z)] = true; p.all.add(new int[]{x, z}); }
                }
                // in a square of four of them
                boolean wide = false;
                for (int k = 0; k < 4; k++) { int a = c[0] - (k & 1), b = c[1] - (k >> 1); wide |= unused(a, b) && unused(a + 1, b) && unused(a, b + 1) && unused(a + 1, b + 1); }
                if (wide) p.green.add(c);
            }
            if (p.green.size() < 12) p.green.clear();
            else {
                int steps = Math.max(1, Math.round((high - low) / 3));
                for (int[] c : p.green) { int i = at(c[0], c[1]); ground[i] = Math.round(low + (high - low) * (0.5F + Math.min(steps - 1, (int) ((ground[i] - low) / (high - low + 0.01F) * steps))) / steps); }
            }
            plots.add(p);
        }
    }

    /** With its gate in the middle of the longest side to a street, on the height of that; without one, as high as the ground is on the whole. */
    private Court gated(Court c) {
        double best = 99, sum = 0;
        int gx = -1, gz = -1, n = 0;
        for (int x = c.x0; x <= c.x1; x++) for (int z = c.z0; z <= c.z1; z++) {
            sum += ground[at(x, z)];
            n++;
            boolean ex = x == c.x0 || x == c.x1, ez = z == c.z0 || z == c.z1;
            if (ex == ez) continue;
            int ox = ex ? x == c.x0 ? -1 : 1 : 0, oz = ez ? z == c.z0 ? -1 : 1 : 0;
            if (!paved(x + ox, z + oz) || !paved(x + 2 * ox, z + 2 * oz)) continue;
            // on level ground
            double bad = Math.abs(ex ? z - (c.z0 + c.z1) / 2.0 : x - (c.x0 + c.x1) / 2.0) + 4 * Math.abs(ground[at(x + ox + oz, z + oz + ox)] - ground[at(x + ox - oz, z + oz - ox)]);
            if (bad < best) { best = bad; gx = x; gz = z; }
        }
        if (gx < 0) return new Court(c.x0, c.z0, c.x1, c.z1, (int) Math.round(sum / n), -1, -1);
        int ox = gx == c.x0 ? -1 : gx == c.x1 ? 1 : 0, oz = ox != 0 ? 0 : gz == c.z0 ? -1 : 1;
        return new Court(c.x0, c.z0, c.x1, c.z1, top(gx + ox, gz + oz), gx, gz);
    }

    private boolean house(int x, int z) { return use[at(x, z)] == KalhnTown.HOUSE; }

    /** The courts with their walls and what is in them, the gardens, and before all that the paving of the streets. */
    void yards() {
        streets();
        for (Court c : courts) court(c);
        for (Plot p : plots) plot(p);
    }

    /** One of the pieces left over: strips are paved; the rest is a garden with a kerb, and in it a few things to find. */
    private void plot(Plot p) {
        for (int[] c : p.all) set(c[0], top(c[0], c[1]), c[1], sett(c[0], c[1]));
        List<int[]> beds = new ArrayList<>(), kerbs = new ArrayList<>();
        for (int[] c : p.green) {
            int x = c[0], z = c[1], g = top(x, z), low = g;
            boolean kerb = false;
            for (Direction d : WAYS) { int a = x + d.getStepX(), b = z + d.getStepZ(); if (!house(a, b) && (top(a, b) < g || paved(a, b))) { kerb = true; low = Math.min(low, top(a, b)); } }
            if (kerb) { for (int y = low; y < g; y++) set(x, y, z, masonry(x, y, z)); set(x, g, z, Blocks.STONE_BRICKS); kerbs.add(new int[]{x, z, g - low}); }
            else { set(x, g, z, Blocks.GRASS_BLOCK); beds.add(c); }
            free[at(x, z)] = g + 100;
        }
        if (!p.green.isEmpty()) scenes(p.green, 1 + p.green.size() / 22);
        for (int[] c : p.all) use[at(c[0], c[1])] = KalhnTown.YARD;
        // a low wall where it goes down to the street, a lantern on it now and then
        for (int[] k : kerbs) if (k[2] > 1 && free[at(k[0], k[1])] > 0 && open(k[0], top(k[0], k[1]) + 1, k[1])) parapet(k[0], top(k[0], k[1]) + 1, k[1]);
        for (int[] c : beds) if (free[at(c[0], c[1])] > 0) green(c[0], top(c[0], c[1]), c[1]);
    }

    private void parapet(int x, int y, int z) {
        set(x, y, z, Blocks.STONE_BRICK_WALL);
        if (hash(x, z, 184) < 0.12 && open(x, y + 1, z)) set(x, y + 1, z, Blocks.LANTERN);
    }

    /** What grows here: bushes and tall flowers by the walls of the houses, and flowers that stand together by their kind. */
    private void green(int x, int g, int z) {
        if (!open(x, g + 1, z) || !get(x, g, z).is(Blocks.GRASS_BLOCK)) return;
        double t = hash(x, z, 100);
        boolean by = false;
        for (Direction d : WAYS) by |= house(x + d.getStepX(), z + d.getStepZ());
        if (by && t < 0.3) bush(x, g + 1, z);
        else if (by && t < 0.6 && open(x, g + 2, z)) {
            BlockState tall = (noise(x / 4.0, z / 4.0, 103) < 0.5 ? Blocks.LILAC : Blocks.ROSE_BUSH).defaultBlockState();
            set(x, g + 1, z, tall);
            set(x, g + 2, z, tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        } else if (t < 0.7) set(x, g + 1, z, flower(x, z));
    }

    // ------------------------------------------------------------------------------------------------ things to find in them

    /** The ground of the gardens and the courts that nothing stands on yet: its height and a hundred, or 0. */
    private final int[] free = new int[N * N];
    /** Which thing is next, so that neighbours have different ones. */
    private int turn;

    /** A piece of a garden, seen from the wall behind it: {@code a} goes along that and {@code b} away from it. */
    private final class Nook {
        final int x, z, g;
        final Direction back, right;

        Nook(int x, int z, int g, Direction back) { this.x = x; this.z = z; this.g = g; this.back = back; right = back.getClockWise(); }

        int x(int a, int b) { return x + a * right.getStepX() - b * back.getStepX(); }

        int z(int a, int b) { return z + a * right.getStepZ() - b * back.getStepZ(); }

        /** {@code y} is 0 for the ground, 1 for what stands on it. Nothing solid is put before a window. */
        void put(int a, int y, int b, BlockState s) {
            int px = x(a, b), pz = z(a, b);
            if (y > 0 && whole(s) && !(s.getBlock() instanceof LeavesBlock)) for (Direction d : WAYS) for (int n = 1; n < 3; n++) {
                BlockState o = get(px + n * d.getStepX(), g + y, pz + n * d.getStepZ());
                if (o != null && o.getBlock() instanceof IronBarsBlock) return;
            }
            if (y == 0) for (Direction d : WAYS) if (open(px + d.getStepX(), g, pz + d.getStepZ())) s = Blocks.STONE_BRICKS.defaultBlockState();
            // on a kerb flowers stand in pots
            if (y == 1 && s.getBlock() instanceof BushBlock && !get(px, g, pz).is(net.minecraft.tags.BlockTags.DIRT) && !get(px, g, pz).is(Blocks.WATER)) s = get(px, g, pz).is(Blocks.STONE_BRICKS) && hash(px, pz, 183) < 0.5 ? Blocks.POTTED_ALLIUM.defaultBlockState() : AIR;
            set(px, g + y, pz, s);
        }

        void put(int a, int y, int b, Block s) { put(a, y, b, s.defaultBlockState()); }

        void ground(int a0, int a1, int b0, int b1, java.util.function.Supplier<Block> of) { for (int a = a0; a <= a1; a++) for (int b = b0; b <= b1; b++) put(a, 0, b, of.get()); }

        void post(int a, int b, int high) { for (int y = 1; y <= high; y++) put(a, y, b, Blocks.SPRUCE_FENCE); }

        BlockState stair(Block s, Direction to) { return s.defaultBlockState().setValue(StairBlock.FACING, to); }

        BlockState along(Block log) { return log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, right.getAxis()); }
    }

    private static boolean whole(BlockState s) { return s != null && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO); }

    /** The best place for something so wide, deep and high, or null; with {@code wall} only before one without windows, and else rather by a wall too. */
    private Nook nook(List<int[]> cells, int wide, int deep, int high, boolean wall) { return nook(cells, wide, deep, high, wall, 0); }

    /** The same, for a seat too: whoever sits there looks {@code view} places out into the open and not at a wall. */
    private Nook nook(List<int[]> cells, int wide, int deep, int high, boolean wall, int view) {
        Nook best = null;
        double most = -1;
        for (int[] c : cells) for (Direction d : WAYS) {
            int g = free[at(c[0], c[1])] - 100;
            if (g < 0) continue;
            Nook q = new Nook(c[0], c[1], g, d);
            double v = hash(c[0], c[1], 187 + d.ordinal());
            boolean ok = true;
            for (int a = 0; a < wide && ok; a++) {
                for (int b = 0; b < deep && ok; b++) {
                    int x = q.x(a, b), z = q.z(a, b);
                    ok = free[at(x, z)] == g + 100;
                    for (int y = 1; y <= high && ok; y++) ok = open(x, g + y, z);
                }
                boolean behind = true;
                for (int y = 1; y <= 3; y++) behind &= whole(get(q.x(a, -1), g + y, q.z(a, -1)));
                ok &= behind || !wall;
                if (behind) v += 2;
            }
            if (ok && view > 0) ok = looks(q, 0, wide, deep, view);
            if (ok && v > most) { most = v; best = q; }
        }
        if (best != null) for (int a = 0; a < wide; a++) for (int b = 0; b < deep; b++) free[at(best.x(a, b), best.z(a, b))] = 0;
        // nothing else is built right before a seat
        if (best != null && view > 0) for (int a = 0; a < wide; a++) for (int b = deep; b < deep + 3; b++) free[at(best.x(a, b), best.z(a, b))] = 0;
        return best;
    }

    /** Whether nothing is in the sight of who sits in one of these places, from the row {@code from} on. */
    private boolean looks(Nook q, int a0, int a1, int from, int view) {
        for (int a = a0; a < a1; a++) for (int b = from; b < from + view; b++) {
            BlockState low = get(q.x(a, b), q.g + 1, q.z(a, b));
            if (!open(q.x(a, b), q.g + 2, q.z(a, b)) || !open(q.x(a, b), q.g + 3, q.z(a, b)) || whole(low)) return false;
        }
        return true;
    }

    /** Puts up to {@code most} things into a garden, the ones that were not seen for the longest first. */
    private void scenes(List<int[]> cells, int most) {
        from(cells.get(0)[0], cells.get(0)[1], 198);
        int n = 0;
        for (int k = 0; k < SCENES && n < most; k++) if (scene((turn + k) % SCENES, cells)) { n++; if (k == 0) turn++; }
        turn += 3;
    }

    private static final int SCENES = 11;

    private boolean scene(int kind, List<int[]> cells) {
        return switch (kind) {
            case 0 -> tea(cells);
            case 1 -> washing(cells);
            case 2 -> wood(cells);
            case 3 -> arbour(cells);
            case 4 -> pond(cells);
            case 5 -> seat(cells);
            case 6 -> hives(cells);
            case 7 -> herbs(cells);
            case 8 -> circle(cells);
            case 9 -> kitchen(cells);
            default -> swing(cells);
        };
    }

    private Block flags() { return one(Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.COBBLESTONE); }

    /** A table laid under the open sky, a stool on either hand, and a lamp on a post. */
    private boolean tea(List<int[]> cells) {
        Nook q = nook(cells, 4, 3, 4, false);
        if (q == null) return false;
        // nobody has their tea with a wall in their face
        boolean seats = looks(q, 1, 3, 1, 3), cake = chance(0.5), third = chance(0.6);
        q.ground(0, 3, 0, 2, this::flags);
        lamppost(q, 0, 0);
        int b = seats ? 1 : 0;
        for (int a = 1; a <= 2; a++) q.put(a, 1, b, com.fimkov.witchsatelier.registry.ModBlocks.HOUSE_TABLE.get());
        if (!seats) { potting(q); return true; }
        q.put(1, 2, 1, KalhnRooms.candles(3));
        q.put(2, 2, 1, cake ? Blocks.CAKE : Blocks.POTTED_CORNFLOWER);
        q.put(1, 1, 0, KalhnRooms.chair(q.back));
        q.put(2, 1, 0, KalhnRooms.chair(q.back));
        q.put(1, 1, 2, KalhnRooms.stool());
        if (third) q.put(3, 1, 1, KalhnRooms.stool());
        return true;
    }

    /** In a yard that is too narrow to sit in, things are potted on that table, with the earth for it beside it. */
    private void potting(Nook q) {
        q.put(1, 2, 0, Blocks.POTTED_FERN);
        q.put(2, 2, 0, Blocks.FLOWER_POT);
        q.put(3, 1, 0, Blocks.COMPOSTER.defaultBlockState().setValue(net.minecraft.world.level.block.ComposterBlock.LEVEL, 5));
        q.put(3, 1, 2, KalhnRooms.leaves(Blocks.FLOWERING_AZALEA_LEAVES));
    }

    private void lamppost(Nook q, int a, int b) {
        q.put(a, 0, b, Blocks.STONE_BRICKS);
        q.put(a, 1, b, Blocks.STONE_BRICK_WALL);
        q.put(a, 2, b, Blocks.SPRUCE_FENCE);
        q.put(a, 3, b, Blocks.SPRUCE_FENCE);
        q.put(a, 4, b, Blocks.LANTERN);
    }

    /** Linen on a line between two posts, and the tub it was washed in. */
    private boolean washing(List<int[]> cells) {
        Nook q = nook(cells, 5, 3, 4, false);
        if (q == null && (q = nook(cells, 4, 3, 4, false)) == null) return false;
        int end = free(q, 4) ? 4 : 3;
        for (int a = 0; a <= end; a += end) { q.put(a, 0, 1, Blocks.STONE_BRICKS); q.post(a, 1, 3); }
        Block[] cloth = {Blocks.WHITE_WALL_BANNER, Blocks.LIGHT_BLUE_WALL_BANNER, Blocks.LIGHT_GRAY_WALL_BANNER, Blocks.WHITE_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.CYAN_WALL_BANNER};
        int first = rnd.nextInt(cloth.length);
        for (int a = 1; a < end; a++) {
            q.put(a, 3, 1, Blocks.SPRUCE_FENCE);
            q.put(a, 3, 2, KalhnRooms.hanging(cloth[(first + a) % cloth.length], q.back.getOpposite()));
        }
        q.put(1, 0, 0, Blocks.ANDESITE);
        q.put(1, 1, 0, com.fimkov.witchsatelier.registry.ModBlocks.WASHING_BARREL.get());
        q.put(2, 1, 0, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        return true;
    }

    /** Whether the place so far along is one of the nook's own. */
    private boolean free(Nook q, int a) { return free[at(q.x(a, 1), q.z(a, 1))] == 0 && get(q.x(a, 1), q.g, q.z(a, 1)).is(Blocks.GRASS_BLOCK) && open(q.x(a, 1), q.g + 3, q.z(a, 1)); }

    /** Wood stacked against a wall under a little roof on posts, and the block it is split on. */
    private boolean wood(List<int[]> cells) {
        Nook q = nook(cells, 4, 3, 4, true);
        int wide = 4;
        if (q == null) { q = nook(cells, 3, 2, 4, true); wide = 3; }
        if (q == null) return false;
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, q.back.getAxis());
        for (int a = 0; a < wide; a++) {
            q.put(a, 0, 0, Blocks.COARSE_DIRT);
            q.put(a, 0, 1, Blocks.COARSE_DIRT);
            for (int y = 1; y <= (a == wide - 1 ? 1 : a == 1 ? 3 : 2); y++) q.put(a, y, 0, y == 1 && a == wide - 1 ? KalhnRooms.barrel(q.back.getOpposite()) : log);
            q.put(a, 4, 0, Blocks.SPRUCE_SLAB);
            q.put(a, 3, 1, KalhnRooms.board());
        }
        for (int a = 0; a < wide; a += wide - 1) q.post(a, 1, 2);
        if (wide > 3) { q.put(1, 0, 2, Blocks.COARSE_DIRT); q.put(1, 1, 2, Blocks.STRIPPED_SPRUCE_LOG); q.put(2, 0, 2, Blocks.COARSE_DIRT); }
        return true;
    }

    /** A bench under a roof of blossom on four posts. */
    private boolean arbour(List<int[]> cells) {
        Nook q = nook(cells, 4, 3, 5, false, 5);
        if (q == null) return false;
        q.ground(0, 3, 0, 2, this::flags);
        for (int a = 0; a < 4; a += 3) for (int b = 0; b < 3; b += 2) q.post(a, b, 3);
        for (int a = 0; a < 4; a++) for (int b = 0; b < 3; b++) {
            boolean edge = b != 1;
            q.put(a, 4, b, edge ? q.along(Blocks.STRIPPED_SPRUCE_LOG) : leaves(a + b));
            if (hash(q.x(a, b), q.z(a, b), 188) < 0.55) q.put(a, 5, b, leaves(a));
        }
        for (int a = 1; a <= 2; a++) q.put(a, 1, 0, KalhnRooms.chair(q.back));
        if (whole(get(q.x(1, 2), q.g + 4, q.z(1, 2)))) q.put(1, 3, 2, KalhnRooms.lamp());
        for (int a = 0; a < 4; a += 3) q.put(a, 1, 1, leaves(1));
        return true;
    }

    private static BlockState leaves(int n) { return KalhnRooms.leaves(n % 2 == 0 ? Blocks.OAK_LEAVES : Blocks.FLOWERING_AZALEA_LEAVES); }

    /** Still water between stones, with lilies on it and a seat to look into it from. */
    private boolean pond(List<int[]> cells) {
        Nook q = nook(cells, 5, 4, 3, false);
        int wide = 5;
        if (q == null) { q = nook(cells, 4, 4, 3, false); wide = 4; }
        if (q == null) return false;
        for (int a = 0; a < wide; a++) for (int b = 0; b < 4; b++) {
            boolean rim = a == 0 || a == wide - 1 || b == 0 || b == 3;
            q.put(a, -1, b, Blocks.STONE_BRICKS);
            q.put(a, 0, b, rim ? one(Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.MOSS_BLOCK, Blocks.ANDESITE) : Blocks.WATER);
            if (!rim && (a + b) % 3 == 0) q.put(a, 1, b, Blocks.LILY_PAD);
        }
        q.put(0, 1, 0, Blocks.FLOWERING_AZALEA);
        q.put(wide - 1, 1, 0, leaves(0));
        q.put(wide - 2, 1, 0, Blocks.MOSS_CARPET);
        q.put(1, 1, 3, Blocks.STONE_BRICK_SLAB);
        q.put(2, 1, 3, Blocks.STONE_BRICK_SLAB);
        q.put(0, 1, 3, Blocks.STONE_BRICK_WALL);
        q.put(0, 2, 3, Blocks.LANTERN);
        return true;
    }

    /** A tree with a bench round two sides of it. */
    private boolean seat(List<int[]> cells) {
        Nook q = nook(cells, 3, 3, 6, false, 5);
        if (q == null) return false;
        q.put(1, 0, 1, Blocks.GRASS_BLOCK);
        tree(q.x(1, 1), q.g + 1, q.z(1, 1));
        for (int a = 0; a < 3; a++) q.put(a, 1, 2, q.stair(Blocks.SPRUCE_STAIRS, q.back));
        q.put(0, 1, 1, Blocks.FLOWERING_AZALEA);
        q.put(2, 1, 1, Blocks.FERN);
        q.put(2, 0, 1, Blocks.GRASS_BLOCK);
        q.put(0, 0, 1, Blocks.GRASS_BLOCK);
        return true;
    }

    /** Beehives on a shelf by the wall, and what the bees want before them. */
    private boolean hives(List<int[]> cells) {
        Nook q = nook(cells, 4, 3, 3, false);
        if (q == null) return false;
        for (int a = 0; a < 4; a++) {
            q.put(a, 1, 0, a % 3 == 0 ? Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState() : KalhnRooms.board());
            if (a != 1) q.put(a, 2, 0, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.FACING, q.back.getOpposite()));
            for (int b = 1; b < 3; b++) { q.put(a, 0, b, Blocks.GRASS_BLOCK); q.put(a, 1, b, (a + b) % 2 == 0 ? Blocks.CORNFLOWER : b == 1 ? Blocks.OXEYE_DAISY : Blocks.ALLIUM); }
        }
        q.put(1, 2, 0, Blocks.POTTED_OXEYE_DAISY);
        return true;
    }

    /** Beds of herbs with a path between them, and bundles of them drying under a beam. */
    private boolean herbs(List<int[]> cells) {
        Nook q = nook(cells, 5, 3, 3, false);
        int end = 4;
        if (q == null) { q = nook(cells, 4, 3, 3, false); end = 3; }
        if (q == null) return false;
        for (int a = 0; a <= end; a++) {
            q.put(a, 0, 1, Blocks.DIRT_PATH);
            q.put(a, 0, 2, Blocks.ROOTED_DIRT);
            q.put(a, 1, 2, new Block[]{Blocks.FERN, Blocks.ALLIUM, Blocks.AZALEA, Blocks.LILY_OF_THE_VALLEY, Blocks.FERN}[a]);
            q.put(a, 0, 0, Blocks.GRAVEL);
            q.put(a, 3, 0, q.along(Blocks.STRIPPED_SPRUCE_LOG));
            if (a == 0 || a == end) q.post(a, 0, 2);
            else if (whole(get(q.x(a, 0), q.g + 3, q.z(a, 0)))) q.put(a, 2, 0, com.fimkov.witchsatelier.registry.ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(com.fimkov.witchsatelier.block.HerbBundleBlock.KIND, (a + q.x) % 4));
        }
        q.put(1, 1, 0, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 5));
        return true;
    }

    /** Where pupils practise: a ring of pale stone in the paving, candles round it, a slate on the wall if there is one to hang it on. */
    private boolean circle(List<int[]> cells) {
        Nook q = nook(cells, 5, 5, 3, false);
        int n = 5;
        if (q == null) { q = nook(cells, 4, 4, 3, false); n = 4; }
        if (q == null) return false;
        for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) {
            boolean corner = (a == 0 || a == n - 1) && (b == 0 || b == n - 1), rim = a == 0 || b == 0 || a == n - 1 || b == n - 1;
            q.put(a, 0, b, corner ? Blocks.STONE_BRICKS : rim ? Blocks.CALCITE : n == 5 && a == 2 && b == 2 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_TUFF);
            if (corner) { q.put(a, 1, b, Blocks.STONE_BRICK_WALL); if (b == 0) q.put(a, 2, b, Blocks.LANTERN); else q.put(a, 2, b, KalhnRooms.candles(2)); }
        }
        boolean wall = true;
        for (int a = 1; a <= 2; a++) wall &= whole(get(q.x(a, -1), q.g + 2, q.z(a, -1)));
        // left and right as one looks at it
        if (wall) for (int a = 1; a <= 2; a++) q.put(a, 2, 0, com.fimkov.witchsatelier.registry.ModBlocks.SLATE_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, q.back.getOpposite())
                .setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.RIGHT, a == 1).setValue(com.fimkov.witchsatelier.block.SlateBoardBlock.LEFT, a == 2));
        q.put(n - 2, 1, 0, KalhnRooms.stool());
        return true;
    }

    /** Greens for the kitchen, one kind of bed here and another there: roots in rows, herbs and beans on their frame, bushes, or a pumpkin among its leaves. */
    private boolean kitchen(List<int[]> cells) {
        Nook q = nook(cells, 4, 3, 3, false);
        if (q == null) return false;
        int sort = (int) (hash(q.x, q.z, 233) * 4);
        // no berries: their thorns kill whoever is pushed among them
        BlockState bush = Blocks.FLOWERING_AZALEA.defaultBlockState(), heap = Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 7);
        for (int a = 0; a < 4; a++) for (int b = 0; b < 3; b++) q.put(a, 0, b, b == 1 ? Blocks.DIRT_PATH : sort == 0 ? Blocks.FARMLAND : one(Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT));
        q.put(0, 1, 0, sort % 2 == 0 ? heap : KalhnRooms.water(3));
        for (int a = 1; a < 4; a++) switch (sort) {
            case 0 -> { q.put(a, 1, 0, Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7)); }
            // beans up a frame of poles
            case 1 -> { q.post(a, 0, 2); if (a > 1) q.put(a, 3, 0, leaves(1)); }
            case 2 -> { q.put(a, 1, 0, bush); }
            default -> { q.put(a, 1, 0, a == 2 ? Blocks.PUMPKIN.defaultBlockState() : leaves(a == 1 ? 0 : 1)); }
        }
        for (int a = 0; a < 4; a++) switch (sort) {
            case 0 -> { q.put(a, 1, 2, (a < 2 ? Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE, 3) : Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7))); }
            case 1 -> { q.put(a, 1, 2, a % 2 == 0 ? Blocks.FERN : a == 1 ? Blocks.ALLIUM : Blocks.OXEYE_DAISY); }
            case 2 -> { q.put(a, 1, 2, a % 3 == 0 ? bush : Blocks.FERN.defaultBlockState()); }
            default -> { q.put(a, 1, 2, a < 3 ? Blocks.FERN : Blocks.AZALEA); }
        }
        return true;
    }

    /** A swing under the bough of a tree. */
    private boolean swing(List<int[]> cells) {
        Nook q = nook(cells, 4, 2, 6, false);
        if (q == null) return false;
        q.put(0, 0, 1, Blocks.GRASS_BLOCK);
        tree(q.x(0, 1), q.g + 1, q.z(0, 1));
        for (int a = 1; a < 4; a++) q.put(a, 4, 1, a < 3 ? q.along(Blocks.OAK_LOG) : leaves(0));
        // the bough goes on within the crown
        for (int a = 1; a < 4; a++) { q.put(a, 5, 1, leaves(1 + a % 2)); if (a > 1) for (int b = 0; b < 3; b += 2) q.put(a, 4, b, leaves(0)); }
        for (int y = 2; y < 4; y++) q.put(2, y, 1, Blocks.CHAIN);
        q.put(2, 1, 1, KalhnRooms.board());
        q.put(2, 0, 1, Blocks.COARSE_DIRT);
        q.put(0, 1, 0, Blocks.FLOWERING_AZALEA);
        q.put(3, 1, 0, com.fimkov.witchsatelier.registry.ModBlocks.TOY_BOX.get().defaultBlockState().setValue(com.fimkov.witchsatelier.block.ToyBoxBlock.FACING, q.back.getOpposite()));
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the streets

    private static final Block[] SETTS = {Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.STONE_BRICKS};

    /** Paving of a quiet kind: patches of one stone that run into the next. */
    private static BlockState sett(int x, int z) {
        double t = hash(x, z, 40);
        if (noise(x / 5.0, z / 5.0, 41) > 0.82 && t < 0.4) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        return SETTS[(int) Math.min(2, 3 * Math.min(0.99, Math.max(0, noise(x / 3.5, z / 3.5, 46) * 1.3 - 0.15 + (t - 0.5) * 0.5)))].defaultBlockState();
    }

    /** The streets are paved to a plan: a gutter of dressed stone along the houses, setts between, a runner up the main street and a ring of signs round the tower. */
    private void streets() {
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) if (paved(x, z)) {
            int y = top(x, z);
            boolean edge = false;
            for (Direction d : WAYS) edge |= !paved(x + d.getStepX(), z + d.getStepZ());
            double dx = x + 0.5 - C, dz = z + 0.5 - C, r = Math.hypot(dx, dz);
            boolean run = dz > 14 && Math.abs(dx - KalhnTown.main(dz)) < 1.1;
            BlockState s = get(x, y, z), over = get(x, y + 1, z);
            if (s.getBlock() instanceof StairBlock) set(x, y, z, (run ? Blocks.POLISHED_ANDESITE_STAIRS : Blocks.STONE_BRICK_STAIRS).withPropertiesOf(s));
            else if (whole(s)) set(x, y, z, edge ? Blocks.STONE_BRICKS.defaultBlockState() : run ? Blocks.POLISHED_ANDESITE.defaultBlockState() : y == 35 && r < 27 ? sign(x, z, dx, dz, r) : use[at(x, z)] == KalhnTown.MARKET ? bay(x, z) : sett(x, z));
            if (over != null && over.getBlock() instanceof SlabBlock) set(x, y + 1, z, run ? Blocks.POLISHED_ANDESITE_SLAB : Blocks.STONE_BRICK_SLAB);
        }
    }

    /** The market is laid out in square bays. */
    private static BlockState bay(int x, int z) { return x % 6 == 0 || z % 6 == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : x % 6 == 3 && z % 6 == 3 ? Blocks.POLISHED_ANDESITE.defaultBlockState() : sett(x, z); }

    /** A great seal in the square, of pale stone: two rings round the tower and eight small ones between them. */
    private static BlockState sign(int x, int z, double dx, double dz, double r) {
        double a = Math.atan2(dz, dx) / (Math.PI / 4), k = (Math.round(a - 0.5) + 0.5) * Math.PI / 4;
        double ring = Math.hypot(dx - 19.4 * Math.cos(k), dz - 19.4 * Math.sin(k)), ray = Math.abs(a - Math.round(a)) * Math.PI / 4 * r;
        boolean line = Math.abs(r - 15.2) < 0.55 || Math.abs(r - 23.8) < 0.55 || Math.abs(ring - 3.3) < 0.5 || r > 15.2 && r < 23.8 && ray < 0.55;
        return line ? Blocks.SMOOTH_STONE.defaultBlockState() : ring < 1 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : sett(x, z);
    }

    /** Here and there two houses are joined over the street by a little room on a stone floor, with a window each way and a lantern under it. */
    void passages() {
        List<int[]> done = new ArrayList<>();
        for (int n = 0; n < N * N && done.size() < 9; n++) {
            // all over the town, not from one corner on
            int c = (int) (n * 7919L % (N * N)), x = c % N, z = c / N;
            if (x < 8 || z < 8 || x > N - 9 || z > N - 9 || use[at(x, z)] != KalhnTown.STREET) continue;
            for (Direction to : new Direction[]{Direction.EAST, Direction.SOUTH}) {
                int dx = to.getStepX(), dz = to.getStepZ(), w = 1;
                if (!house(x - dx, z - dz)) continue;
                while (w < 6 && use[at(x + w * dx, z + w * dz)] == KalhnTown.STREET) w++;
                boolean far = true;
                for (int[] o : done) far &= Math.hypot(o[0] - x, o[1] - z) > 24;
                if (w < 3 || w > 5 || !far || !spans(x, z, dx, dz, w)) continue;
                done.add(new int[]{x, z});
                break;
            }
        }
        arches(done);
    }

    /** Elsewhere the houses lean on each other over a narrow way: an arch of stone with a lamp under it. */
    private void arches(List<int[]> done) {
        int most = done.size() + 14;
        for (int n = 0; n < N * N && done.size() < most; n++) {
            int c = (int) (n * 6131L % (N * N)), x = c % N, z = c / N;
            if (x < 8 || z < 8 || x > N - 9 || z > N - 9 || use[at(x, z)] != KalhnTown.STREET) continue;
            for (Direction to : new Direction[]{Direction.EAST, Direction.SOUTH}) {
                int dx = to.getStepX(), dz = to.getStepZ(), w = 1, f = top(x, z);
                while (w < 6 && use[at(x + w * dx, z + w * dz)] == KalhnTown.STREET) f = Math.max(f, top(x + w * dx, z + w++ * dz));
                f += 5;
                boolean ok = w > 2 && w < 6;
                for (int[] o : done) ok &= Math.hypot(o[0] - x, o[1] - z) > 13;
                for (int b = -1; b <= 1 && ok; b++) for (int a = -1; a <= w && ok; a++) for (int y = f - 1; y <= f + 1 && ok; y++) {
                    int cx = x + a * dx + b * dz, cz = z + a * dz + b * dx;
                    ok = a >= 0 && a < w ? open(cx, y, cz) : b != 0 || house(cx, cz) && whole(get(cx, y, cz));
                }
                if (!ok) continue;
                for (int a = 0; a < w; a++) {
                    int cx = x + a * dx, cz = z + a * dz;
                    boolean end = a == 0 || a == w - 1;
                    set(cx, f, cz, masonry(cx, f, cz));
                    set(cx, f + 1, cz, Blocks.STONE_BRICK_SLAB);
                    if (end) set(cx, f - 1, cz, KalhnRooms.under(Blocks.STONE_BRICK_STAIRS, a == 0 ? to.getOpposite() : to));
                    else if (a == w / 2) set(cx, f - 1, cz, KalhnRooms.lamp());
                }
                done.add(new int[]{x, z});
                break;
            }
        }
    }

    /** Builds one from here on, {@code w} wide and three deep, if there are plain walls at both ends and the air between is free. */
    private boolean spans(int x, int z, int dx, int dz, int w) {
        int f = 0;
        for (int b = 0; b < 3; b++) for (int a = 0; a < w; a++) {
            int cx = x + a * dx + b * dz, cz = z + a * dz + b * dx;
            if (use[at(cx, cz)] != KalhnTown.STREET) return false;
            f = Math.max(f, top(cx, cz) + 5);
        }
        for (int b = -1; b < 4; b++) for (int a = -1; a <= w; a++) for (int y = f - 1; y < f + 5; y++) {
            int cx = x + a * dx + b * dz, cz = z + a * dz + b * dx;
            if (a >= 0 && a < w ? !open(cx, y, cz) : b >= 0 && b < 3 && (!house(cx, cz) || open(cx, y, cz) || get(cx, y, cz).getBlock() instanceof IronBarsBlock)) return false;
        }
        Direction to = dx != 0 ? Direction.EAST : Direction.SOUTH, side = dx != 0 ? Direction.SOUTH : Direction.EAST;
        for (int b = -1; b < 4; b++) for (int a = 0; a < w; a++) {
            int cx = x + a * dx + b * dz, cz = z + a * dz + b * dx;
            // the roof runs from house to house
            if (b == 1) set(cx, f + 4, cz, Blocks.DEEPSLATE_TILE_SLAB);
            else set(cx, f + 3 - (b < 0 || b > 2 ? 1 : 0), cz, Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, b < 1 ? side : side.getOpposite()));
            if (b < 0 || b > 2) continue;
            boolean end = a == 0 || a == w - 1;
            // on beams of timber, with a row of windows between the posts and a light behind them
            set(cx, f, cz, b == 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, to.getAxis()));
            if (b == 1) {
                set(cx, f + 3, cz, Blocks.SPRUCE_PLANKS);
                if (a == w / 2) set(cx, f + 2, cz, KalhnRooms.lamp());
            } else {
                set(cx, f + 1, cz, end ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.SPRUCE_PLANKS);
                set(cx, f + 2, cz, end ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.GLASS_PANE);
            }
            if (end) set(cx, f - 1, cz, KalhnRooms.under(Blocks.STONE_BRICK_STAIRS, a == 0 ? to.getOpposite() : to));
            else if (b == 1 && a == w / 2) set(cx, f - 1, cz, KalhnRooms.lamp());
        }
        return true;
    }

    private void bush(int x, int y, int z) { set(x, y, z, KalhnRooms.leaves(Blocks.OAK_LEAVES)); }

    private static BlockState flower(int x, int z) {
        Block[] of = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.LILY_OF_THE_VALLEY, Blocks.WHITE_TULIP, Blocks.POPPY};
        double t = hash(x, z, 102);
        return (t < 0.2 ? Blocks.SHORT_GRASS : t < 0.35 ? Blocks.FERN : of[(int) Math.min(of.length - 1, of.length * noise(x / 3.0, z / 3.0, 104))]).defaultBlockState();
    }

    private void court(Court c) {
        int g = c.g;
        for (int x = c.x0; x <= c.x1; x++) for (int z = c.z0; z <= c.z1; z++) {
            set(x, g, z, Blocks.GRASS_BLOCK);
            if (!c.rim(x, z)) continue;
            // the wall, but not before that of a house; as high over the ground outside as over that within
            int out = 0;
            boolean bare = false;
            for (Direction d : WAYS) {
                int a = x + d.getStepX(), b = z + d.getStepZ();
                if (a >= c.x0 && a <= c.x1 && b >= c.z0 && b <= c.z1) continue;
                if (!house(a, b)) { bare = true; out = Math.max(out, top(a, b)); }
            }
            if (!bare) continue;
            boolean gate = x == c.gx && z == c.gz;
            if (gate) { set(x, g, z, sett(x, z)); continue; }
            int top = Math.max(g, out) + 2;
            if (top > g + 6) top = Math.max(g + 2, out);
            boolean post = Math.abs(x - c.gx) + Math.abs(z - c.gz) == 1 || (x == c.x0 || x == c.x1) && (z == c.z0 || z == c.z1);
            for (int y = g; y <= top; y++) set(x, y, z, masonry(x, y, z));
            if (post) set(x, top + 1, z, Blocks.STONE_BRICKS);
            set(x, top + (post ? 2 : 1), z, Blocks.STONE_BRICK_SLAB);
        }
        // the gate has a lintel of stone with a little roof
        if (c.gx >= 0) {
            boolean onX = c.gx == c.x0 || c.gx == c.x1;
            int top = 0;
            for (int s = -1; s <= 1; s += 2) for (int y = g + 8; y > g; y--) if (!open(c.gx + (onX ? 0 : s), y, c.gz + (onX ? s : 0))) { top = Math.max(top, y); break; }
            top = Math.max(g + 4, Math.min(top, g + 5));
            for (int s = -1; s <= 1; s++) {
                int x = c.gx + (onX ? 0 : s), z = c.gz + (onX ? s : 0);
                if (house(x, z)) continue;
                if (s != 0) for (int y = g + 1; y < top; y++) set(x, y, z, masonry(x, y, z));
                set(x, top, z, Blocks.STONE_BRICKS);
                set(x, top + 1, z, s == 0 ? Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState() : Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, onX ? s < 0 ? Direction.SOUTH : Direction.NORTH : s < 0 ? Direction.EAST : Direction.WEST));
            }
        }
        inside(c);
    }

    /** What is in a court: a path in from the gate, two or three things people do there, and green on the rest. */
    private void inside(Court c) {
        int g = c.g, cx = (c.x0 + c.x1) / 2, cz = (c.z0 + c.z1) / 2;
        boolean onX = c.gx == c.x0 || c.gx == c.x1;
        List<int[]> cells = new ArrayList<>();
        if (Math.max(c.x1 - c.x0, c.z1 - c.z0) > 8) leanTo(c);
        for (int x = c.x0; x <= c.x1; x++) for (int z = c.z0; z <= c.z1; z++) {
            if (!open(x, g + 1, z) || x == c.gx && z == c.gz) continue;
            boolean path = c.gx >= 0 && (onX ? z == c.gz && Math.abs(x - c.gx) <= Math.abs(cx - c.gx) : x == c.gx && Math.abs(z - c.gz) <= Math.abs(cz - c.gz));
            if (path) { set(x, g, z, sett(x, z)); continue; }
            cells.add(new int[]{x, z});
            free[at(x, z)] = g + 100;
        }
        scenes(cells, 1 + cells.size() / 13);
        for (int[] q : cells) if (free[at(q[0], q[1])] > 0) green(q[0], g, q[1]);
    }

    /** A roof on posts over a corner of the court, against the wall of a house, wood stacked under it. */
    private void leanTo(Court c) {
        int g = c.g;
        Direction best = null;
        int from = 0, long0 = 2;
        for (Direction d : WAYS) {
            boolean onX = d.getStepX() != 0;
            int fix = d.getStepX() > 0 ? c.x1 : d.getStepX() < 0 ? c.x0 : d.getStepZ() > 0 ? c.z1 : c.z0, run = 0;
            if ((onX ? c.x1 - c.x0 : c.z1 - c.z0) < 5) continue;
            for (int t = onX ? c.z0 : c.x0; t <= (onX ? c.z1 : c.x1) + 1; t++) {
                int x = onX ? fix : t, z = onX ? t : fix;
                boolean ok = t <= (onX ? c.z1 : c.x1) && house(x + d.getStepX(), z + d.getStepZ()) && !open(x + d.getStepX(), g + 4, z + d.getStepZ()) && open(x, g + 1, z) && (x != c.gx || z != c.gz) && (c.gx < 0 || Math.abs(x - c.gx) + Math.abs(z - c.gz) > 2);
                if (ok) { run++; continue; }
                if (run > long0) { long0 = run; from = t - run; best = d; }
                run = 0;
            }
        }
        if (best == null) return;
        long0 = Math.min(long0, 3);
        boolean onX = best.getStepX() != 0;
        int fix = best.getStepX() > 0 ? c.x1 : best.getStepX() < 0 ? c.x0 : best.getStepZ() > 0 ? c.z1 : c.z0;
        for (int t = from; t < from + long0; t++) for (int b = 0; b < 3; b++) {
            int x = (onX ? fix : t) - b * best.getStepX(), z = (onX ? t : fix) - b * best.getStepZ(), n = t - from;
            boolean end = n == 0 || n == long0 - 1;
            if (!open(x, g + 4 - (b + 1) / 2, z)) continue;
            set(x, g + 4 - (b + 1) / 2, z, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, b == 1 ? SlabType.TOP : SlabType.BOTTOM));
            if (b < 2) set(x, g, z, Blocks.COARSE_DIRT);
            if (b == 1 && end) { set(x, g + 1, z, Blocks.SPRUCE_FENCE); set(x, g + 2, z, Blocks.SPRUCE_FENCE); }
            if (b > 0) continue;
            BlockState log = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, best.getAxis());
            for (int y = 0; y < (n % 3 == 1 ? 3 : 2); y++) set(x, g + 1 + y, z, n % 4 == 3 ? Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, best.getOpposite()) : log);
        }
    }

    /** An oak with a full crown on a few boughs, some in blossom. */
    private void tree(int x, int y, int z) {
        from(x, z, 194);
        int h = 4 + rnd.nextInt(2);
        boolean blossom = rnd.nextDouble() < 0.4;
        for (int k = 0; k < h; k++) set(x, y + k, z, Blocks.OAK_LOG);
        Direction[] bough = {WAYS[rnd.nextInt(2)], WAYS[2 + rnd.nextInt(2)]};
        double[][] balls = {{x, y + h + 0.6, z, 2.3}, {x + 1.2 * bough[0].getStepX(), y + h - 0.3, z + 1.2 * bough[0].getStepZ(), 1.9}, {x + 1.2 * bough[1].getStepX(), y + h + 0.2, z + 1.2 * bough[1].getStepZ(), 1.8}};
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -2; dy <= 3; dy++) {
            int a = x + dx, b = y + h + dy, c = z + dz;
            boolean in = false;
            for (double[] q : balls) in |= Math.hypot(Math.hypot(a - q[0], c - q[2]), (b - q[1]) * 1.25) < q[3] + 0.35 * hash(a + b * 31, c, 185);
            // nobody shall lose a hat in it
            if (!in || !open(a, b, c) || b < y + 3) continue;
            set(a, b, c, KalhnRooms.leaves(blossom && hash(a, c + b * 17, 186) < 0.3 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES));
        }
    }

    /** A round well under a little roof on four posts. */
    private void well(int wx, int g, int wz) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d == 2) { if (Math.abs(x) + Math.abs(z) < 4) set(wx + x, g, wz + z, Blocks.STONE_BRICKS); continue; }
            set(wx + x, g, wz + z, d == 0 ? Blocks.WATER : Blocks.STONE_BRICKS);
            set(wx + x, g - 1, wz + z, Blocks.STONE_BRICKS);
            if (d == 1) set(wx + x, g + 1, wz + z, x != 0 && z != 0 ? Blocks.STONE_BRICKS : Blocks.STONE_BRICK_SLAB);
            if (d == 1 && x != 0 && z != 0) { set(wx + x, g + 2, wz + z, Blocks.SPRUCE_FENCE); set(wx + x, g + 3, wz + z, Blocks.SPRUCE_FENCE); }
            set(wx + x, g + 4, wz + z, d == 0 ? Blocks.SPRUCE_PLANKS : Blocks.SPRUCE_SLAB);
        }
        set(wx, g + 3, wz, KalhnRooms.lamp());
    }

    /** The trees of the square, from the middle of the town. */
    static final int[][] TREES = {{17, 9}, {-12, -17}};

    /** The round square at the foot of the tower: stalls on the way to its door, a well, a tree with a bench round it, tubs of flowers and lamps. */
    void square() {
        int g = 35;
        stall(C + 8, g, C + 17, 1, Blocks.WHITE_WOOL, TownTrades.BAKER);
        stall(C - 9, g, C + 17, -1, Blocks.GREEN_WOOL, TownTrades.HERBS);
        stall(C + 19, g, C - 9, 1, Blocks.LIGHT_GRAY_WOOL, TownTrades.STATIONER);
        well(C - 20, g, C + 2);
        // two trees in the paving, a bench round each
        for (int[] q : TREES) {
            int[] t = {C + q[0], C + q[1]};
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                if (d == 0) { set(t[0], g, t[1], Blocks.GRASS_BLOCK); continue; }
                if (d == 1) { set(t[0] + x, g, t[1] + z, Blocks.GRASS_BLOCK); set(t[0] + x, g + 1, t[1] + z, (x + z & 1) == 0 ? Blocks.FLOWERING_AZALEA : Blocks.FERN); }
                else if (x == 0 || z == 0) set(t[0] + x, g + 1, t[1] + z, Blocks.SPRUCE_SLAB);
                else if (Math.abs(x) == 2 && Math.abs(z) == 2) set(t[0] + x, g + 1, t[1] + z, Blocks.STONE_BRICKS);
                else set(t[0] + x, g + 1, t[1] + z, Blocks.SPRUCE_SLAB);
            }
            tree(t[0], g + 1, t[1]);
        }
        // tubs of flowers by the wall of the tower, and lamps on posts round the square
        for (int k = 0; k < 16; k++) {
            double a = (k + 0.5) * Math.PI / 8;
            boolean lamp = k % 4 == 1;
            double r = lamp ? 25 : 14.2;
            int x = (int) Math.floor(C + Math.cos(a) * r), z = (int) Math.floor(C + Math.sin(a) * r);
            if (use[at(x, z)] != KalhnTown.STREET || !open(x, g + 1, z) || Math.abs(ground[at(x, z)] - g) > 0.2 || z > C && Math.abs(x - C) < 4) continue;
            if (lamp) post(x, g, z, Math.abs(Math.cos(a)) > 0.707 ? Direction.NORTH : Direction.EAST);
            else if (k % 2 == 0) { set(x, g + 1, z, KalhnRooms.barrel(Direction.UP)); set(x, g + 2, z, leaves(k / 2)); }
        }
    }

    /** A post with an arm to either side and a lamp on each. */
    private void post(int x, int g, int z, Direction arm) {
        set(x, g + 1, z, Blocks.CHISELED_STONE_BRICKS);
        set(x, g + 2, z, Blocks.STONE_BRICK_WALL);
        for (int y = 3; y < 6; y++) set(x, g + y, z, Blocks.SPRUCE_FENCE);
        for (int s = -1; s < 2; s += 2) {
            int px = x + s * arm.getStepX(), pz = z + s * arm.getStepZ();
            if (!open(px, g + 5, pz) || !open(px, g + 4, pz)) continue;
            set(px, g + 5, pz, Blocks.SPRUCE_FENCE);
            set(px, g + 4, pz, KalhnRooms.lamp());
        }
    }

    /** Lamps on brackets along the streets, none further than a few steps from the next, and what people keep beside their houses. */
    void lamps() {
        List<int[]> lit = new ArrayList<>(), doors = new ArrayList<>();
        // every door gets a lantern of its own
        for (KalhnTown.H h : town.houses) if (h.side >= 0) doors.add(new int[]{h.doorX + WAYS[h.side].getStepX(), h.doorZ + WAYS[h.side].getStepZ(), h.floor});
        for (int n = 0; n < N * N; n++) {
            int c = (int) (n * 7919L % (N * N)), x = c % N, z = c / N, g = top(x, z);
            if (x < 2 || z < 2 || x > N - 3 || z > N - 3 || !paved(x, z) || !open(x, g + 5, z) || !open(x, g + 4, z) || !open(x, g + 3, z)) continue;
            boolean far = true;
            for (int[] o : lit) far &= Math.hypot(o[0] - x, o[1] - z) > 8.5 || Math.abs(o[2] - g) > 6;
            for (int[] o : doors) far &= Math.hypot(o[0] - x, o[1] - z) > 6.5 || Math.abs(o[2] - g) > 6;
            if (far) for (Direction d : WAYS) {
                int wx = x + d.getStepX(), wz = z + d.getStepZ();
                if (use[at(wx, wz)] != KalhnTown.HOUSE && use[at(wx, wz)] != KalhnTown.WALL || !whole(get(wx, g + 5, wz)) || !whole(get(wx, g + 4, wz)) || get(wx, g + 3, wz) != null && get(wx, g + 3, wz).getBlock() instanceof IronBarsBlock) continue;
                set(x, g + 5, z, KalhnFront.bracket(d.getOpposite()));
                set(x, g + 4, z, KalhnRooms.lamp());
                lit.add(new int[]{x, z, g});
                break;
            }
        }
        beside();
    }

    /** Casks, wood, tubs of flowers and seats against the walls, where the street stays wide before them and no door is near. */
    private void beside() {
        List<int[]> done = new ArrayList<>();
        for (int n = 0; n < N * N; n++) {
            int c = (int) (n * 5003L % (N * N)), x = c % N, z = c / N;
            if (x < 9 || z < 9 || x > N - 10 || z > N - 10 || !paved(x, z)) continue;
            boolean far = true;
            for (int[] o : done) far &= Math.hypot(o[0] - x, o[1] - z) > 8;
            if (!far) continue;
            for (Direction d : WAYS) {
                Nook q = new Nook(x, z, top(x, z), d);
                if (!stands(q)) continue;
                from(x, z, 189);
                int kind = done.size() % 6;
                store(q, kind == 1 && !looks(q, 1, 2, 1, 7) ? 4 : kind);
                done.add(new int[]{x, z});
                break;
            }
        }
    }

    private boolean stands(Nook q) {
        for (int a = -3; a < 6; a++) for (int b = -1; b < 2; b++) for (int y = 0; y < 4; y++) { BlockState s = get(q.x(a, b), q.g + y, q.z(a, b)); if (s != null && s.getBlock() instanceof DoorBlock) return false; }
        for (int a = 0; a < 3; a++) {
            if (!whole(get(q.x(a, -1), q.g + 1, q.z(a, -1)))) return false;
            for (int b = 0; b < 4; b++) {
                int x = q.x(a, b), z = q.z(a, b);
                if (!paved(x, z) || Math.abs(ground[at(x, z)] - q.g) > 0.2 || !whole(get(x, q.g, z))) return false;
                for (int y = 1; y < 4; y++) if (!open(x, q.g + y, z)) return false;
            }
        }
        return true;
    }

    private void store(Nook q, int kind) {
        Direction to = q.back.getOpposite();
        BlockState up = KalhnRooms.barrel(Direction.UP), log = KalhnRooms.lying(Blocks.SPRUCE_LOG, to);
        switch (kind) {
            case 0 -> { q.put(0, 1, 0, KalhnRooms.barrel(to)); q.put(1, 1, 0, up); q.put(0, 2, 0, up); q.put(1, 2, 0, ware()); }
            case 1 -> { q.put(0, 1, 0, leaves(1)); q.put(1, 1, 0, KalhnRooms.chair(q.back)); q.put(2, 1, 0, leaves(1)); }
            case 2 -> { for (int a = 0; a < 3; a++) q.put(a, 1, 0, log); q.put(0, 2, 0, log); q.put(1, 2, 0, log); q.put(2, 2, 0, Blocks.SPRUCE_SLAB); }
            case 3 -> { q.put(0, 1, 0, KalhnRooms.water(3)); q.put(1, 1, 0, com.fimkov.witchsatelier.registry.ModBlocks.WASHING_BARREL.get()); q.put(2, 1, 0, leaves(0)); }
            // pots on steps
            case 4 -> { q.put(0, 1, 0, KalhnRooms.board()); q.put(1, 1, 0, up); q.put(2, 1, 0, KalhnRooms.board()); q.put(0, 2, 0, Blocks.POTTED_ALLIUM); q.put(1, 2, 0, Blocks.POTTED_FLOWERING_AZALEA); q.put(2, 2, 0, Blocks.POTTED_FERN); }
            default -> { q.put(0, 1, 0, Blocks.HAY_BLOCK); q.put(1, 1, 0, Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 6)); q.put(2, 1, 0, up); q.put(2, 2, 0, Blocks.POTTED_AZALEA); }
        }
    }
}
