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
            if (d == 0) set(cx, 11, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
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
            BlockState roof = cloth.defaultBlockState();
            set(px, k < 1 ? g + 3 : g + 4, pz, k == -1 ? carpet(cloth) : roof);
            if ((dz == 0 || dz == 4) && (k == 0 || k == 3)) for (int y = 1; y <= (k == 0 ? 2 : 3); y++) set(px, g + y, pz, Blocks.SPRUCE_FENCE);
            else if (k == 0) {
                // from the customer's left to the right
                set(px, g + 1, pz, counter(s > 0 ? Direction.WEST : Direction.EAST, kind, s > 0 ? dz - 1 : 3 - dz));
                set(px, g + 2, pz, AIR);
            } else if (k == 2 && (g == 6 ? hash(px, pz, 195) < 0.6 : hash(px, pz, 150) < 0.6)) set(px, g + 1, pz, g > 6 ? Blocks.BARREL : one(Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.BARREL, Blocks.BOOKSHELF, Blocks.CHEST));
            if (k == 1 && dz == 2) set(px, g + 3, pz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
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

    /** The courts with their walls and what is in them, and a little green on what is left over. */
    void yards() {
        for (Court c : courts) court(c);
        for (Plot p : plots) plot(p);
    }

    /** One of the pieces left over: strips are paved; the rest is a garden with a kerb, and in it one thing to find. */
    private void plot(Plot p) {
        List<int[]> beds = new ArrayList<>();
        for (int[] c : p.all) { set(c[0], top(c[0], c[1]), c[1], paving(c[0], c[1])); }
        for (int[] c : p.green) {
            int x = c[0], z = c[1], g = top(x, z);
            boolean kerb = false;
            for (Direction d : WAYS) { int a = x + d.getStepX(), b = z + d.getStepZ(); kerb |= !house(a, b) && (top(a, b) < g || paved(a, b)); }
            if (kerb) { for (int y = g - 2; y <= g; y++) set(x, y, z, masonry(x, y, z)); continue; }
            set(x, g, z, Blocks.GRASS_BLOCK);
            beds.add(c);
        }
        if (!p.green.isEmpty()) {
            boolean wood = hash(p.all.get(0)[0], p.all.get(0)[1], 198) < 0.4;
            if (!(wood ? stack(p) || seat(beds) : seat(beds) || stack(p))) herbs(beds);
        }
        for (int[] c : p.all) use[at(c[0], c[1])] = KalhnTown.YARD;
        for (int[] c : beds) {
            int x = c[0], z = c[1], g = top(x, z);
            double t = hash(x, z, 100);
            if (!open(x, g + 1, z) || !get(x, g, z).is(Blocks.GRASS_BLOCK)) continue;
            // bushes stand by the walls of the houses
            boolean by = false;
            for (Direction d : WAYS) by |= house(x + d.getStepX(), z + d.getStepZ());
            if (by && t < 0.4) bush(x, g + 1, z);
            else if (t < 0.5) set(x, g + 1, z, flower(x, z));
        }
    }

    private boolean level(int x, int z, int g) { return unused(x, z) && top(x, z) == g; }

    /** Wood stacked against the wall of a house, three wide, under a little roof. */
    private boolean stack(Plot p) {
        for (int[] c : p.green) for (Direction d : WAYS) {
            Direction r = d.getClockWise();
            int g = top(c[0], c[1]);
            boolean ok = true;
            for (int s = -1; s <= 1 && ok; s++) {
                int x = c[0] + s * r.getStepX(), z = c[1] + s * r.getStepZ();
                ok = level(x, z, g) && level(x - d.getStepX(), z - d.getStepZ(), g) && house(x + d.getStepX(), z + d.getStepZ());
                for (int y = g + 1; y <= g + 3 && ok; y++) ok = open(x, y, z) && get(x + d.getStepX(), y, z + d.getStepZ()).isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO);
            }
            if (!ok) continue;
            for (int s = -1; s <= 1; s++) {
                int x = c[0] + s * r.getStepX(), z = c[1] + s * r.getStepZ();
                set(x, g, z, Blocks.COARSE_DIRT);
                for (int y = 1; y < 3; y++) set(x, g + y, z, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, d.getAxis()));
                set(x, g + 3, z, Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d));
            }
            return true;
        }
        return false;
    }

    /** A tree with a bench before it, where there is grass all round. */
    private boolean seat(List<int[]> beds) {
        for (int[] c : beds) {
            int g = top(c[0], c[1]);
            boolean ok = true;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) ok &= level(c[0] + dx, c[1] + dz, g) && open(c[0] + dx, g + 6, c[1] + dz);
            for (Direction d : WAYS) if (ok && get(c[0] + d.getStepX(), g, c[1] + d.getStepZ()).is(Blocks.GRASS_BLOCK)) {
                tree(c[0], g + 1, c[1]);
                Direction r = d.getClockWise();
                for (int s = 0; s < 2; s++) set(c[0] + d.getStepX() + s * r.getStepX(), g + 1, c[1] + d.getStepZ() + s * r.getStepZ(), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d.getOpposite()));
                return true;
            }
        }
        return false;
    }

    /** Else a bed of herbs. */
    private void herbs(List<int[]> beds) {
        for (int[] c : beds) if ((c[0] + c[1]) % 3 != 0) {
            set(c[0], top(c[0], c[1]), c[1], Blocks.ROOTED_DIRT);
            set(c[0], top(c[0], c[1]) + 1, c[1], flower(c[0], c[1]));
        }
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
            set(cx, f, cz, masonry(cx, f, cz));
            if (b == 1) set(cx, f + 3, cz, Blocks.SPRUCE_PLANKS);
            else for (int y = 1; y < 3; y++) set(cx, f + y, cz, a == w / 2 && y == 1 ? Blocks.GLASS_PANE.defaultBlockState() : a == 0 || a == w - 1 ? Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState() : Blocks.CALCITE.defaultBlockState());
            if (a == 0 || a == w - 1) set(cx, f - 1, cz, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, a == 0 ? to.getOpposite() : to).setValue(StairBlock.HALF, Half.TOP));
            else if (b == 1 && a == w / 2) set(cx, f - 1, cz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        return true;
    }

    private void bush(int x, int y, int z) { set(x, y, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)); }

    private static BlockState flower(int x, int z) {
        Block[] of = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.FLOWERING_AZALEA, Blocks.CORNFLOWER, Blocks.ALLIUM};
        return of[(int) (of.length * hash(x, z, 102))].defaultBlockState();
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
            if (gate) { set(x, g, z, paving(x, z)); continue; }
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

    /** What a court is for: a garden with a tree, beds of herbs, a wood store under a lean-to, or a well. */
    private void inside(Court c) {
        int g = c.g, cx = (c.x0 + c.x1) / 2, cz = (c.z0 + c.z1) / 2, wide = c.x1 - c.x0 - 1, deep = c.z1 - c.z0 - 1;
        int kind = (int) (4 * hash(c.x0, c.z0, 180));
        if (kind == 3 && Math.min(wide, deep) < 5) kind = 1;
        boolean store = leanTo(c, kind == 2);
        if (kind == 2 && !store) kind = 0;
        for (int x = c.x0 + 1; x < c.x1; x++) for (int z = c.z0 + 1; z < c.z1; z++) {
            if (!open(x, g + 1, z)) continue;
            double t = hash(x, z, 181);
            int far = Math.max(Math.abs(x - cx), Math.abs(z - cz));
            boolean by = x == c.x0 + 1 || x == c.x1 - 1 || z == c.z0 + 1 || z == c.z1 - 1;
            // straight in from the gate stays a path
            boolean path = c.gx >= 0 && (c.gx == c.x0 || c.gx == c.x1 ? z == c.gz && Math.abs(x - c.gx) <= Math.abs(cx - c.gx) : x == c.gx && Math.abs(z - c.gz) <= Math.abs(cz - c.gz));
            if (path || kind == 2 || kind == 3 && far > 1) { set(x, g, z, paving(x, z)); if (kind == 3 && by && !path && t < 0.35) set(x, g + 1, z, t < 0.2 ? Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true) : Blocks.BARREL.defaultBlockState()); continue; }
            if (kind == 1) {
                boolean bed = (wide > deep ? x - c.x0 : z - c.z0) % 2 == 1;
                set(x, g, z, bed ? Blocks.ROOTED_DIRT : Blocks.DIRT_PATH);
                if (bed && t < 0.85) set(x, g + 1, z, flower(x, z));
                continue;
            }
            if (by && t < 0.75) { if (t < 0.25) bush(x, g + 1, z); else set(x, g + 1, z, flower(x, z)); }
            else if (t < 0.2) set(x, g + 1, z, Blocks.SHORT_GRASS);
        }
        if (kind == 3) well(cx, g, cz);
        if (kind != 0 || Math.min(wide, deep) < 3) return;
        int tx = cx == c.gx ? cx + 1 : cx, tz = cz == c.gz ? cz + 1 : cz;
        set(tx, g, tz, Blocks.GRASS_BLOCK);
        tree(tx, g + 1, tz);
        for (Direction d : WAYS) if (open(tx + d.getStepX(), g + 1, tz + d.getStepZ()) || get(tx + d.getStepX(), g + 1, tz + d.getStepZ()).getBlock() instanceof BushBlock) { set(tx + d.getStepX(), g + 1, tz + d.getStepZ(), Blocks.SPRUCE_SLAB); break; }
    }

    /** A roof on posts against the wall of a house, wood stacked under it; without {@code large} only over a corner of the court. */
    private boolean leanTo(Court c, boolean large) {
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
        if (best == null) return false;
        if (!large) long0 = Math.min(long0, 3);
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
        return true;
    }

    private void tree(int x, int y, int z) {
        from(x, z, 194);
        int h = 4 + rnd.nextInt(3);
        for (int k = 0; k < h; k++) set(x, y + k, z, Blocks.OAK_LOG);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 2; dy++)
            if (dx * dx + dz * dz + dy * dy * 1.4 < 5.2 + rnd.nextDouble() && open(x + dx, y + h + dy, z + dz)) set(x + dx, y + h + dy, z + dz, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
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
        set(wx, g + 3, wz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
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
            if (lamp) { set(x, g + 1, z, Blocks.STONE_BRICKS); set(x, g + 2, z, Blocks.SPRUCE_FENCE); set(x, g + 3, z, Blocks.SPRUCE_FENCE); set(x, g + 4, z, Blocks.LANTERN); }
            else if (k % 2 == 0) set(x, g + 1, z, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        }
    }

    void lamps() {
        for (int x = 2; x < N - 2; x++) for (int z = 2; z < N - 2; z++) if (use[at(x, z)] == KalhnTown.STREET && hash(x, z, 110) < 0.03) {
            int g = (int) Math.floor(ground[at(x, z)] + 0.25);
            for (Direction d : WAYS) {
                int wx = x + d.getStepX(), wz = z + d.getStepZ();
                if (use[at(wx, wz)] != KalhnTown.HOUSE || open(wx, g + 5, wz) || !open(x, g + 5, z) || !open(x, g + 4, z)) continue;
                set(x, g + 5, z, Blocks.SPRUCE_FENCE);
                set(x, g + 4, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                break;
            }
        }
    }
}
