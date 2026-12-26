package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

/**
 * The ground as something five blocks broad sees it: a window of {@link #SIZE} by {@link #SIZE} columns, {@link #HIGH} high,
 * each column's solid blocks held as the bits of one long and read from the world only when first asked for. Whether the
 * whole body fits at a place is then a few bit operations. Chunks that are not loaded count as solid; none is ever loaded.
 */
final class DragonGround {
    static final int SIZE = 128, HIGH = 64;
    /** Blocks to each side of the middle column the body covers, and blocks of height it needs. */
    static final int HALF = 2, TALL = 7;
    private static final long BODY = (1L << TALL) - 1;
    /** How deep it lies in water it swims in. What is deeper is ground to it, that far under the surface. */
    static final int DRAUGHT = 3;

    int x0, y0, z0;
    private final long[] solid = new long[SIZE * SIZE], body = new long[SIZE * SIZE];
    private final int[] solidAt = new int[SIZE * SIZE], bodyAt = new int[SIZE * SIZE];
    private final boolean[] hot = new boolean[SIZE * SIZE];
    /** The height its feet hang at where it swims in that column, 0 where there is no deep water. */
    private final int[] afloat = new int[SIZE * SIZE];
    private int round;
    private ServerLevel level;
    private LevelChunk chunk;
    private long chunkAt;

    /** Opens the window afresh round a place; what was read before is forgotten. */
    void open(ServerLevel level, double x, double y, double z) {
        this.level = level;
        x0 = Mth.floor(x) - SIZE / 2;
        z0 = Mth.floor(z) - SIZE / 2;
        y0 = Mth.floor(y) - HIGH / 2;
        round++;
        chunk = null;
        chunkAt = Long.MIN_VALUE;
    }

    /** The solid blocks of one column, by its place in the window. */
    long column(int x, int z) {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE) return -1L;
        int i = x * SIZE + z;
        if (solidAt[i] == round) return solid[i];
        solidAt[i] = round;
        hot[i] = false;
        afloat[i] = 0;
        return solid[i] = read(x + x0, z + z0, i);
    }

    private long read(int x, int z, int i) {
        long at = (long) (x >> 4) << 32 | (z >> 4) & 0xFFFFFFFFL;
        if (at != chunkAt) {
            chunkAt = at;
            chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        }
        if (chunk == null) return -1L;
        long bits = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        LevelChunkSection section = null;
        int sectionY = Integer.MIN_VALUE, water = 0;
        for (int k = 0; k < HIGH; k++) {
            int y = y0 + k;
            if (y < level.getMinBuildHeight()) { bits |= 1L << k; continue; }
            if (y >= level.getMaxBuildHeight()) break;
            if (y >> 4 != sectionY) {
                sectionY = y >> 4;
                section = chunk.getSection(chunk.getSectionIndex(y));
            }
            BlockState s = section.hasOnlyAir() ? null : section.getBlockState(x & 15, y & 15, z & 15);
            if (s != null && still(s) && s.getCollisionShape(level, pos.set(x, y, z)).isEmpty()) { water++; continue; }
            if (water > DRAUGHT) bits |= swims(i, k, water);
            water = 0;
            if (s == null || s.isAir()) continue;
            if (!s.getCollisionShape(level, pos.set(x, y, z)).isEmpty()) bits |= 1L << k;
            else if (s.getFluidState().is(FluidTags.LAVA)) hot[i] = true;
        }
        return water > DRAUGHT ? bits | swims(i, HIGH, water) : bits;
    }

    /** Water that stands, not what runs or falls. */
    static boolean still(BlockState s) {
        return s.getFluidState().is(FluidTags.WATER) && s.getFluidState().isSource();
    }

    /** The water of a column that ends under {@code top}, as something solid from its bottom up to where the feet hang. */
    private long swims(int i, int top, int deep) {
        afloat[i] = top - DRAUGHT;
        return (1L << (deep - DRAUGHT)) - 1 << (top - deep);
    }

    /** Whether at that height it would swim there. */
    boolean afloat(int x, int z, int y) {
        column(x, z);
        return y > 0 && afloat[x * SIZE + z] == y;
    }

    /** All that is solid anywhere under or over the body with its middle in that column. */
    long under(int x, int z) {
        if (x < HALF || z < HALF || x >= SIZE - HALF || z >= SIZE - HALF) return -1L;
        int i = x * SIZE + z;
        if (bodyAt[i] == round) return body[i];
        long all = 0;
        for (int a = -HALF; a <= HALF; a++) for (int b = -HALF; b <= HALF; b++) all |= column(x + a, z + b);
        bodyAt[i] = round;
        return body[i] = all;
    }

    /** The same with a block to spare on every side, for a body that flies. */
    long wide(int x, int z) {
        return under(x - 1, z - 1) | under(x + 1, z - 1) | under(x - 1, z + 1) | under(x + 1, z + 1);
    }

    boolean hot(int x, int z) {
        column(x, z);
        return hot[x * SIZE + z];
    }

    /** Whether the body fits with its feet at that height. */
    static boolean fits(long under, int y) {
        return y >= 1 && y < HIGH - TALL && (under >>> y & BODY) == 0;
    }

    /** Whether it fits and has something to stand on. */
    static boolean stands(long under, int y) {
        return fits(under, y) && (under >>> (y - 1) & 1) == 1;
    }

    /** The first height at or under {@code y} with something under it, 0 when there is none in the window. */
    static int fall(long under, int y) {
        long below = y >= 64 ? under : under & (1L << y) - 1;
        return below == 0 ? 0 : 64 - Long.numberOfLeadingZeros(below);
    }

    int cellX(double x) { return Mth.floor(x) - x0; }
    int cellZ(double z) { return Mth.floor(z) - z0; }
    /** The height feet stand at, counted up to the next whole block: it stands on slabs and clouds too. */
    int cellY(double y) { return Mth.ceil(y - 0.05) - y0; }

    Vec3 at(int x, int y, int z) {
        return new Vec3(x + x0 + 0.5, y + y0, z + z0 + 0.5);
    }

    /** The height nearest to {@code y} at which it could stand in that column, or -1. */
    int standNear(int x, int z, int y, int up, int down) {
        long u = under(x, z);
        for (int d = 0; d <= Math.max(up, down); d++) {
            if (d <= up && stands(u, y + d)) return y + d;
            if (d <= down && stands(u, y - d)) return y - d;
        }
        return -1;
    }
}
