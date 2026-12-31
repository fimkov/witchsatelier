package com.fimkov.witchsatelier.world.kalhn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.function.IntBinaryOperator;

/** The ferry's pier on the shore over against Kalhn: planks out to the deep water, a bell to call the boat, a shelter and a sign. */
public final class KalhnPier {
    private final WorldGenLevel l;
    private final BoundingBox box;
    private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

    private KalhnPier(WorldGenLevel l, BoundingBox box) { this.l = l; this.box = box; }

    /** The bell for a pier whose cell beside the gangway is {@code pier}. */
    public static BlockPos bell(BlockPos pier) { return pier.offset(-2, 0, 0); }

    /** How far to the sides of the pier, and inland, it reaches. */
    static final int WIDE = 12, IN = 18;

    /** The land begins at {@code land} (z); {@code ground} gives the first free cell over the ground, {@code floor} that in the shelter. */
    public static void build(WorldGenLevel l, BoundingBox box, BlockPos pier, int land, int floor, IntBinaryOperator ground) { new KalhnPier(l, box).all(pier, land, floor, ground); }

    private void set(int x, int y, int z, BlockState s) { if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) l.setBlock(p.set(x, y, z), s, 18); }

    private void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

    private static int dice(int x, int z, int of) { return (int) Math.floorMod(Mth.getSeed(x, 7, z) >> 5, (long) of); }

    private void all(BlockPos pier, int land, int floor, IntBinaryOperator ground) {
        int px = pier.getX(), sea = KalhnPlan.SEA, hx = px - 7, hz = land + 4;
        for (int x = Math.max(box.minX(), px - WIDE); x <= Math.min(box.maxX(), px + WIDE); x++) for (int z = Math.max(box.minZ(), pier.getZ() - 7); z <= Math.min(box.maxZ(), land + IN); z++) {
            int g = ground.applyAsInt(x, z), dx = x - px;
            boolean house = Math.abs(x - hx) <= 3 && Math.abs(z - hz) <= 3;
            // no tree stands in the way
            if (z >= land - 2 && (Math.abs(dx) < 5 || Math.abs(x - hx) <= 5 && Math.abs(z - hz) <= 5)) for (int y = Math.max(g, sea + 1); y < g + 20; y++) if (!l.getBlockState(p.set(x, y, z)).isAir()) set(x, y, z, Blocks.AIR);
            if (house) {
                for (int y = floor; y < g; y++) set(x, y, z, Blocks.AIR);
                if (Math.abs(x - hx) <= 2 && Math.abs(z - hz) <= 2) for (int y = Math.min(g, floor - 1); y < floor; y++) set(x, y, z, Blocks.STONE_BRICKS);
            }
            boolean deck = z <= land + 1 || z <= land + 9 && g < sea + 2;
            if (Math.abs(dx) <= 2 && deck) {
                set(x, sea + 1, z, dice(x, z, 10) < 7 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS);
                for (int y = sea + 2; y < sea + 6; y++) set(x, y, z, Blocks.AIR);
                int k = Math.floorMod(z - pier.getZ() + 2, 8);
                if (Math.abs(dx) == 2 && k % 4 == 0 && z <= land + 1) {
                    for (int y = sea - 14; y <= sea + 2; y++) if (y > sea || y >= g) set(x, y, z, Blocks.SPRUCE_LOG);
                    set(x, sea + 3, z, k == 0 ? Blocks.LANTERN : Blocks.SPRUCE_FENCE);
                }
            } else if (Math.abs(dx - 1.6 * Math.sin((z - land) * 0.3)) < 1.8 && z > land && !deck) {
                int t = dice(x, z, 20);
                // over the sand on planks
                if (l.getBlockState(p.set(x, g - 1, z)).is(BlockTags.SAND)) { set(x, g - 1, z, t < 14 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS); continue; }
                set(x, g - 1, z, t < 5 ? Blocks.COARSE_DIRT : t < 8 ? Blocks.GRAVEL : Blocks.DIRT_PATH);
                // nothing falls that lay on the sand
                if (!l.getBlockState(p.set(x, g - 2, z)).isSolid()) set(x, g - 2, z, Blocks.DIRT);
            }
        }
        set(px - 2, sea + 2, pier.getZ(), Blocks.BELL);
        shelter(hx, floor, hz);
        int sx = px - 4, sz = land + 1, sy = Math.max(sea + 2, ground.applyAsInt(Mth.clamp(sx, box.minX(), box.maxX()), Mth.clamp(sz, box.minZ(), box.maxZ())));
        BlockPos sign = new BlockPos(sx, sy, sz);
        if (box.isInside(sx, box.minY(), sz)) {
            if (!l.getBlockState(sign.below()).isSolid()) set(sx, sy - 1, sz, Blocks.SPRUCE_PLANKS);
            l.setBlock(sign, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 2), 18);
            KalhnPlan.write(l, sign, "Ferry to Kalhn", "Pointed hats only", "Ring the bell");
        }
    }

    /** A bench under a steep roof. */
    private void shelter(int hx, int y, int hz) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            set(hx + x, y - 1, hz + z, Blocks.SPRUCE_PLANKS);
            boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
            for (int k = 0; k < 3; k++) set(hx + x, y + k, hz + z, corner ? Blocks.DARK_OAK_LOG : x == -2 ? k == 0 ? Blocks.STONE_BRICKS : Blocks.CALCITE : Math.abs(z) == 2 && x < 1 && k == 0 ? Blocks.STONE_BRICKS : Blocks.AIR);
            if (x == -1 && Math.abs(z) < 2) set(hx + x, y, hz + z, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        }
        for (int z = -3; z <= 3; z++) for (int k = 0; k <= 3; k++) for (int s = -1; s <= 1; s += 2) {
            set(hx + s * (3 - k), y + 2 + k, hz + z, k == 3 ? Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM)
                    : Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, s < 0 ? Direction.EAST : Direction.WEST));
            if (Math.abs(z) == 2 && k < 3) for (int x = -(2 - k); x <= 2 - k; x++) set(hx + x, y + 3 + k, hz + z, Blocks.CALCITE);
        }
        set(hx, y + 4, hz, Blocks.SPRUCE_FENCE);
        set(hx, y + 3, hz, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
}
