package com.fimkov.witchsatelier.client.dev;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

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
        // the pier, with the same posts as over there
        for (int z = pier.getZ() - 7; z <= z0 + 1; z++) for (int x = -2; x <= 2; x++) {
            l.setBlock(p.set(px + x, sea + 1, z), (r.nextInt(10) < 7 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS).defaultBlockState(), 18);
            for (int y = sea + 2; y < sea + 6; y++) l.setBlock(p.set(px + x, y, z), Blocks.AIR.defaultBlockState(), 18);
            int k = Math.floorMod(z - pier.getZ() + 2, 4);
            if (Math.abs(x) == 2 && k == 0) {
                for (int y = sea - 12; y <= sea + 2; y++) l.setBlock(p.set(px + x, y, z), Blocks.SPRUCE_LOG.defaultBlockState(), 18);
                l.setBlock(p.set(px + x, sea + 3, z), (Math.floorMod(z - pier.getZ() + 2, 8) == 0 ? Blocks.LANTERN : Blocks.SPRUCE_FENCE).defaultBlockState(), 18);
            }
        }
        BlockPos bell = new BlockPos(px - 2, sea + 2, pier.getZ());
        l.setBlock(bell, Blocks.BELL.defaultBlockState(), 18);
        // the shelter: a bench under a steep roof
        int hx = px - 7, hz = z0 + 4, y = sea + 2;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            set(l, hx + x, y - 1, hz + z, Blocks.SPRUCE_PLANKS);
            boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
            for (int k = 0; k < 3; k++) set(l, hx + x, y + k, hz + z, corner ? Blocks.DARK_OAK_LOG : x == -2 ? k == 0 ? Blocks.STONE_BRICKS : Blocks.CALCITE : Math.abs(z) == 2 && x < 1 && k == 0 ? Blocks.STONE_BRICKS : Blocks.AIR);
            if (x == -1 && Math.abs(z) < 2) l.setBlock(p.set(hx + x, y, hz + z), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST), 18);
        }
        for (int z = -3; z <= 3; z++) for (int k = 0; k <= 3; k++) for (int s = -1; s <= 1; s += 2) {
            BlockState t = k == 3 ? Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM) : Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, s < 0 ? Direction.EAST : Direction.WEST);
            l.setBlock(p.set(hx + s * (3 - k), y + 2 + k + (k == 3 ? 0 : 0), hz + z), t, 18);
            if (Math.abs(z) == 2 && k < 3) for (int x = -(2 - k); x <= 2 - k; x++) set(l, hx + x, y + 3 + k, hz + z, Blocks.CALCITE);
        }
        l.setBlock(p.set(hx, y + 4, hz), Blocks.SPRUCE_FENCE.defaultBlockState(), 18);
        l.setBlock(p.set(hx, y + 3, hz), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 18);
        BlockPos board = new BlockPos(px - 4, y, z0 + 1);
        l.setBlock(board, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 2), 18);
        if (l.getBlockEntity(board) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
            String[] says = {"Ferry to Kalhn", "Pointed hats only", "Ring the bell"};
            for (int i = 0; i < 3; i++) sign.setText(sign.getFrontText().setMessage(i, net.minecraft.network.chat.Component.literal(says[i])), true);
        }
        for (int[] t : new int[][]{{14, 20}, {-18, 22}, {24, 28}, {-28, 27}, {9, 31}, {-10, 34}, {34, 30}}) tree(l, r, px + t[0], z0 + t[1]);
        return bell;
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
