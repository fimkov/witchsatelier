package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.TownTrades;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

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
            } else if (k == 2 && (g == 6 ? chance(0.6) : hash(px, pz, 150) < 0.6)) set(px, g + 1, pz, g > 6 ? Blocks.BARREL : one(Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.BARREL, Blocks.BOOKSHELF, Blocks.CHEST));
            if (k == 1 && dz == 2) set(px, g + 3, pz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** A cloth's fringe hangs one lower as a slab of like colour. */
    private static BlockState carpet(Block cloth) {
        Block b = cloth == Blocks.BROWN_WOOL ? Blocks.BROWN_CARPET : cloth == Blocks.LIGHT_GRAY_WOOL ? Blocks.LIGHT_GRAY_CARPET : cloth == Blocks.WHITE_WOOL ? Blocks.WHITE_CARPET : cloth == Blocks.GREEN_WOOL ? Blocks.GREEN_CARPET : Blocks.BROWN_CARPET;
        return b.defaultBlockState();
    }

    BlockState ware() {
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

    /** What no house took: little gardens, a tree, crates against a wall. */
    void yards() {
        for (int x = 1; x < N - 1; x++) for (int z = 1; z < N - 1; z++) if (use[at(x, z)] == KalhnTown.FREE) {
            use[at(x, z)] = KalhnTown.YARD;
            int g = (int) Math.floor(ground[at(x, z)] + 0.25);
            if (!open(x, g + 1, z)) continue;
            double t = hash(x, z, 100), green = noise(x / 6.0, z / 6.0, 101);
            if (green < 0.42) { set(x, g, z, paving(x, z)); if (t < 0.06) set(x, g + 1, z, one(Blocks.BARREL, Blocks.COMPOSTER, Blocks.SPRUCE_LOG)); continue; }
            set(x, g, z, Blocks.GRASS_BLOCK);
            if (t < 0.12) set(x, g + 1, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            else if (t < 0.4) set(x, g + 1, z, one(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.FLOWERING_AZALEA));
            else if (t < 0.425) tree(x, g + 1, z);
        }
    }

    private void tree(int x, int y, int z) {
        int h = 4 + rnd.nextInt(3);
        for (int k = 0; k < h; k++) set(x, y + k, z, Blocks.OAK_LOG);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 2; dy++)
            if (dx * dx + dz * dz + dy * dy * 1.4 < 5.2 + rnd.nextDouble() && open(x + dx, y + h + dy, z + dz)) set(x + dx, y + h + dy, z + dz, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
    }

    /** The trees of the square, from the middle of the town. */
    static final int[][] TREES = {{17, 9}, {-12, -17}};

    /** The round square at the foot of the tower: stalls on the way to its door, a well, a tree with a bench round it, tubs of flowers and lamps. */
    void square() {
        int g = 35;
        stall(C + 8, g, C + 17, 1, Blocks.WHITE_WOOL, TownTrades.BAKER);
        stall(C - 9, g, C + 17, -1, Blocks.GREEN_WOOL, TownTrades.HERBS);
        stall(C + 19, g, C - 9, 1, Blocks.LIGHT_GRAY_WOOL, TownTrades.STATIONER);
        // the well
        int wx = C - 20, wz = C + 2;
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
