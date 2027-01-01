package com.fimkov.witchsatelier.entity;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The way through a town on foot, over any distance: a mob's own path finding gives up past a few dozen blocks, so the
 * people of Kalhn take their way from here and walk it cell by cell.
 */
public final class TownWays {
    private TownWays() {}

    private static final int MOST = 60000;

    /** How high the feet are for one who stands in this cell, or NaN where no one can. */
    public static double floor(BlockGetter l, BlockPos p) {
        BlockState in = l.getBlockState(p);
        if (in.getBlock() instanceof BedBlock || !in.getFluidState().isEmpty() || in.getBlock() instanceof CampfireBlock
                // nor does anyone climb on a lantern or over flower pots
                || in.getBlock() instanceof net.minecraft.world.level.block.LanternBlock || in.getBlock() instanceof net.minecraft.world.level.block.FlowerPotBlock) return Double.NaN;
        // the upper half of a door is no place for the feet
        if (in.getBlock() instanceof DoorBlock && in.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) return Double.NaN;
        double low = 0;
        if (!passes(in)) {
            VoxelShape s = in.getCollisionShape(l, p);
            if (!s.isEmpty()) {
                low = s.max(Direction.Axis.Y);
                if (low > 0.6) return Double.NaN;
            }
        }
        if (low == 0) {
            BlockPos under = p.below();
            BlockState on = l.getBlockState(under);
            // no one walks over a bush, a hedge or a bed
            if (on.getBlock() instanceof BushBlock || on.getBlock() instanceof LeavesBlock) return Double.NaN;
            VoxelShape s = on.getCollisionShape(l, under);
            if (s.isEmpty() || Math.abs(s.max(Direction.Axis.Y) - 1) > 0.08) return Double.NaN;
            // the top of a pane, of an open shutter or of a door is no floor
            if (on.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock || s.max(Direction.Axis.X) - s.min(Direction.Axis.X) < 0.45 || s.max(Direction.Axis.Z) - s.min(Direction.Axis.Z) < 0.45) return Double.NaN;
        }
        if (!clear(l, p.above()) || low > 0.12 && !clear(l, p.above(2))) return Double.NaN;
        return p.getY() + low;
    }

    private static boolean passes(BlockState s) { return s.getBlock() instanceof DoorBlock d && d.type().canOpenByHand(); }

    private static boolean clear(BlockGetter l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return passes(s) || s.getCollisionShape(l, p).isEmpty();
    }

    /** The way from one place to within {@code near} blocks of another, cell by cell; empty where there is none. */
    public static List<BlockPos> route(BlockGetter l, BlockPos from, BlockPos to, double near) { return route(l, from, to, near, 0); }

    /** With {@code own} other than 0 everyone has their own lane of a wide street, so that a crowd does not walk in one file. */
    public static List<BlockPos> route(BlockGetter l, BlockPos from, BlockPos to, double near, int own) { return route(l, from, to, near, own, 1); }

    /** For one who has got up on a table or a garden wall, from where no way leads on foot: with {@code drop} over 1 they let themselves down as many blocks. */
    public static List<BlockPos> route(BlockGetter l, BlockPos from, BlockPos to, double near, int own, int drop) {
        BlockPos start = settle(l, from);
        List<BlockPos> out = new ArrayList<>();
        if (start == null) return out;
        Long2DoubleOpenHashMap cost = new Long2DoubleOpenHashMap();
        cost.defaultReturnValue(Double.MAX_VALUE);
        Long2LongOpenHashMap came = new Long2LongOpenHashMap();
        LongOpenHashSet done = new LongOpenHashSet();
        PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
        List<BlockPos> cells = new ArrayList<>();
        cells.add(start);
        cost.put(start.asLong(), 0);
        open.add(new double[]{far(start, to), 0});
        BlockPos end = null;
        while (!open.isEmpty() && done.size() < MOST) {
            BlockPos p = cells.get((int) open.poll()[1]);
            if (!done.add(p.asLong())) continue;
            if (Math.abs(p.getY() - to.getY()) <= 1 && Math.hypot(p.getX() - to.getX(), p.getZ() - to.getZ()) <= near) { end = p; break; }
            double h = floor(l, p), g = cost.get(p.asLong());
            BlockPos[] straight = new BlockPos[4];
            for (int i = 0; i < 8; i++) {
                Direction a = Direction.from2DDataValue(i & 3), b = a.getClockWise();
                boolean past = i > 3 && (straight[i & 3] == null || straight[(i + 1) & 3] == null);
                // off a barrel one gets over what is lower than one's feet
                if (past && (drop < 2 || !over(l, p.relative(a), h) || !over(l, p.relative(b), h))) continue;
                BlockPos q = step(l, p, i > 3 ? p.relative(a).relative(b) : p.relative(a), h, drop);
                if (i < 4) straight[i] = q;
                if (q == null || i > 3 && !past && Math.abs(floor(l, q) - h) > 0.6 || done.contains(q.asLong())) continue;
                // cutting a corner on a stair, one brushes past the cells beside
                if (i > 3 && !past) {
                    BlockPos c = straight[i & 3], d = straight[(i + 1) & 3];
                    double top = Math.max(floor(l, q), h), over = Math.max(top, Math.max(floor(l, c), floor(l, d)));
                    if (Math.abs(floor(l, q) - h) > 0.12 && (!head(l, c, top) || !head(l, d, top))) continue;
                    // and past a stool one steps on its edge, which goes only where the head has room for it
                    if (over - top > 0.12 && (!head(l, p, over) || !head(l, q, over))) continue;
                }
                double up = Math.abs(floor(l, q) - h), n = g + (i > 3 ? 1.42 : 1) + (up > 1.05 ? 40 : up > 0.6 ? 2 : 0) + (l.getBlockState(q.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) ? 1.5 : 0)
                        // over a stool only to sit on it
                        + (l.getBlockState(q).getBlock() instanceof com.fimkov.witchsatelier.block.StoolBlock ? 9 : 0)
                        + (own == 0 ? 0 : lane(q, own));
                if (n >= cost.get(q.asLong())) continue;
                cost.put(q.asLong(), n);
                came.put(q.asLong(), p.asLong());
                cells.add(q);
                open.add(new double[]{n + far(q, to), cells.size() - 1});
            }
        }
        if (end == null) return out;
        for (long k = end.asLong(); ; k = came.get(k)) {
            out.add(BlockPos.of(k));
            if (k == start.asLong()) break;
        }
        java.util.Collections.reverse(out);
        return out;
    }

    /** Dearer or cheaper ground in patches of a few cells, other ones for each person. */
    private static double lane(BlockPos p, int own) {
        long h = (p.getX() * 73856093L ^ p.getZ() * 19349663L ^ own * 83492791L) * 0x9E3779B97F4A7C15L;
        return (h >>> 56) / 256.0 * 0.9;
    }

    /** Every cell one can walk to from here, no further off than {@code reach}. */
    public static LongOpenHashSet flood(BlockGetter l, BlockPos from, int reach) {
        LongOpenHashSet seen = new LongOpenHashSet();
        BlockPos start = settle(l, from);
        if (start == null) return seen;
        List<BlockPos> queue = new ArrayList<>();
        queue.add(start);
        seen.add(start.asLong());
        for (int i = 0; i < queue.size(); i++) {
            BlockPos p = queue.get(i);
            double h = floor(l, p);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = step(l, p, p.relative(d), h, 1);
                if (q == null || Math.abs(q.getX() - from.getX()) > reach || Math.abs(q.getZ() - from.getZ()) > reach || !seen.add(q.asLong())) continue;
                queue.add(q);
            }
        }
        return seen;
    }

    /** Whether one whose feet are as high as the upper side has room for the head over the lower cell. */
    private static boolean head(BlockGetter l, BlockPos low, double feet) {
        for (int y = low.getY() + 2; y < feet + 1.9; y++) if (!clear(l, low.atY(y))) return false;
        return true;
    }

    private static boolean over(BlockGetter l, BlockPos p, double feet) {
        for (int y = Mth.ceil(feet - 0.1); y < feet + 1.9; y++) if (!clear(l, p.atY(y))) return false;
        return true;
    }

    private static BlockPos step(BlockGetter l, BlockPos p, BlockPos q, double h, int drop) {
        for (int dy = 1; dy >= -drop; dy--) {
            BlockPos c = q.above(dy);
            if (l instanceof Level v && !v.hasChunk(c.getX() >> 4, c.getZ() >> 4)) return null;
            double f = floor(l, c);
            // a step up or down needs room over the head on the lower side: a lantern over a stair stops one
            if (!Double.isNaN(f) && f - h <= 1.05 && h - f <= (drop > 1 ? drop : 1.05) && (Math.abs(f - h) < 0.12 || head(l, f > h ? p : c, Math.max(f, h)))) return c;
        }
        return null;
    }

    /** The cell that carries someone who stands here: at the edge of a step it is not the one their middle is over. */
    public static BlockPos under(BlockGetter l, double x, double y, double z) {
        BlockPos at = BlockPos.containing(x, y, z), best = at;
        double least = Math.abs(floor(l, at) - y) < 0.3 ? 0 : 9;
        if (least > 0) for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
            double dx = Math.max(0, Math.abs(x - q.getX() - 0.5) - 0.5), dz = Math.max(0, Math.abs(z - q.getZ() - 0.5) - 0.5);
            if (dx > 0.27 || dz > 0.27 || !(Math.abs(floor(l, q) - y) < 0.3) || dx + dz >= least) continue;
            least = dx + dz;
            best = q.immutable();
        }
        // on the top of a wall or a post there is no such cell: then the nearest one to step down to, not one across the wall
        if (least == 9) for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 1, 1))) {
            double f = floor(l, q), far = Math.hypot(x - q.getX() - 0.5, z - q.getZ() - 0.5) + 0.3 * Math.abs(f - y);
            if (Double.isNaN(f) || f > y + 1.05 || far >= least) continue;
            least = far;
            best = q.immutable();
        }
        return best;
    }

    /** The nearest cell to stand in, by a mob whose feet may be over an edge or on a slab. */
    public static BlockPos settle(BlockGetter l, BlockPos p) {
        for (int r = 0; r <= 2; r++) for (int dy : new int[]{0, 1, -1, 2, -2}) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
            BlockPos q = p.offset(x, dy, z);
            if (!Double.isNaN(floor(l, q))) return q;
        }
        return null;
    }

    private static double far(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) + 0.5 * Math.abs(a.getY() - b.getY());
    }

    /** For the places of a town: no block here, but the ground of one. */
    public static boolean solid(BlockGetter l, BlockPos p) { return Block.isShapeFullBlock(l.getBlockState(p).getCollisionShape(l, p)); }
}
