package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.world.kalhn.KalhnPier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/** The other shore, for the mock: a green headland, a pier like the one of the town, a shelter for those who wait, and a bell to call the ferry. */
final class KalhnShore {
    /** How far it is from pier to pier. */
    static final int RUN = 96;

    private KalhnShore() {}

    /** {@code pier}: the cell of the pier beside the gangway of the ferry, on the planks. */
    static BlockPos build(ServerLevel l, BlockPos pier) {
        Random r = new Random(5);
        int px = pier.getX(), sea = pier.getY() - 2, z0 = pier.getZ() + 12;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -46; x <= 46; x++) for (int z = -6; z <= 44; z++) {
            double edge = 5 * Math.sin(x * 0.13) + 3 * Math.sin(x * 0.31 + 1) + x * x * 0.011, in = z - edge + 3;
            if (Math.abs(x) < 9) in = Math.max(in, z + 1);
            double back = Math.min(46 - Math.abs(x), 44 - z);
            in = Math.min(in, back * 1.2);
            if (in < -9) continue;
            int top = sea + (int) Math.floor(in < 0 ? in * 0.75 : in < 5 ? Math.min(1, in * 0.4) : Math.min(6, 1 + (in - 5) * 0.22 + 0.9 * Math.sin(x * 0.2) * Math.sin(z * 0.17)));
            if (Math.abs(x) <= 7 && z < 22) top = Math.min(top, sea + 1);
            for (int y = 20; y <= top; y++) {
                BlockState s = y < top - 3 ? Blocks.STONE.defaultBlockState() : in < 5 ? (y == top || y > top - 2 ? Blocks.SAND : Blocks.SANDSTONE).defaultBlockState() : (y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState();
                l.setBlock(p.set(px + x, y, z0 + z), s, 18);
            }
            for (int y = Math.max(top + 1, sea + 1); y < top + 16; y++) l.setBlock(p.set(px + x, y, z0 + z), Blocks.AIR.defaultBlockState(), 18);
            boolean road = Math.abs(x - 2 * Math.sin(z * 0.12)) < 1.8 && z >= -1;
            if (road) l.setBlock(p.set(px + x, top, z0 + z), (r.nextInt(4) == 0 ? Blocks.COARSE_DIRT : r.nextInt(5) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH).defaultBlockState(), 18);
            else if (in > 6 && r.nextInt(3) == 0) l.setBlock(p.set(px + x, top + 1, z0 + z), (r.nextInt(9) == 0 ? Blocks.OXEYE_DAISY : r.nextInt(9) == 0 ? Blocks.CORNFLOWER : Blocks.SHORT_GRASS).defaultBlockState(), 18);
        }
        KalhnPier.build(l, new net.minecraft.world.level.levelgen.structure.BoundingBox(px - 60, 0, pier.getZ() - 60, px + 60, 200, pier.getZ() + 80), pier, z0, sea + 2,
                (x, z) -> l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
        for (int[] t : new int[][]{{14, 20}, {-18, 22}, {24, 28}, {-28, 27}, {9, 31}, {-10, 34}, {34, 30}}) tree(l, r, px + t[0], z0 + t[1]);
        return KalhnPier.bell(pier);
    }

    private static void set(ServerLevel l, int x, int y, int z, Block b) { l.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 18); }

    private static void tree(ServerLevel l, Random r, int x, int z) {
        int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z), h = 5 + r.nextInt(3);
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) for (int c = -2; c <= 3; c++)
            if (a * a + b * b + c * c * 1.6 < 8.6 + r.nextDouble() * 2) l.setBlock(new BlockPos(x + a, y + h + c, z + b), leaf, 18);
        for (int k = 0; k < h + 1; k++) set(l, x, y + k, z, Blocks.OAK_LOG);
    }
}
