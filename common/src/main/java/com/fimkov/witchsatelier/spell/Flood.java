package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The water a Tidal Ring pours: real water sources, set down a few each tick, that fill the ground round the ring the way
 * a rising flood would. The lowest free cell within reach is always filled first, so the water runs down into hollows and
 * along a slope before it spreads at the ring's own height, and it never climbs above where it wells up: drawn on a forest
 * floor it drowns the ground between the trunks, and drawn at the head of a slope it runs down it as a river.
 * <p>
 * It reaches at most {@link #radius} blocks out (and as far down), and holds at most {@link #cap} sources; every cell it
 * fills is asked of the claim mods first, as earthworks are ({@link Earthworks#mayChange}). Plants in the way are washed
 * off with their drops, as flowing water does; doors, signs, ladders and blocks that hold water of their own are left
 * be. Water taken out of the flood (with a bucket, say) is poured again while the glyph lasts.
 */
final class Flood {
    /** How many sources one tick pours. */
    static final int PER_TICK = 3;
    /** How many cells one tick looks at, at most, so a flood with nowhere to go costs little. */
    private static final int LOOK_PER_TICK = 48;

    static int radius() {
        return ServerConfig.get(ServerConfig.FLOOD_RADIUS);
    }

    static int cap() {
        return ServerConfig.get(ServerConfig.FLOOD_BLOCKS);
    }

    private final BlockPos source;
    private final int radius, cap;
    private final PriorityQueue<BlockPos> open;
    private final Set<BlockPos> seen = new HashSet<>();
    private final Set<BlockPos> wet = new LinkedHashSet<>();
    private double reach;

    Flood(BlockPos source, int radius, int cap) {
        this.source = source.immutable();
        this.radius = radius;
        this.cap = cap;
        this.open = new PriorityQueue<>(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(this::flat));
        offer(this.source);
    }

    private double flat(BlockPos p) {
        double dx = p.getX() - source.getX(), dz = p.getZ() - source.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** How many sources the flood holds. */
    int size() {
        return wet.size();
    }

    /** How far out from the ring the water has run. */
    double reach() {
        return reach;
    }

    boolean inReach(BlockPos p) {
        return p.getY() <= source.getY() && source.getY() - p.getY() <= radius && flat(p) <= radius + 0.01;
    }

    private void offer(BlockPos p) {
        if (seen.add(p)) open.add(p);
    }

    /**
     * Pours up to {@code most} sources where {@code may} allows them, lowest first; returns where they went.
     */
    List<BlockPos> pour(ServerLevel level, Predicate<BlockPos> may, int most) {
        List<BlockPos> poured = new ArrayList<>();
        int looked = 0;
        while (poured.size() < most && looked++ < LOOK_PER_TICK && !open.isEmpty() && wet.size() < cap) {
            BlockPos p = open.poll();
            if (!inReach(p) || !level.isLoaded(p)) continue;
            BlockState st = level.getBlockState(p);
            FluidState f = st.getFluidState();
            if (f.is(FluidTags.WATER) && f.isSource()) {
                // water already there (the world's, or a waterlogged block) carries the flood on without counting
                if (st.is(Blocks.WATER)) {
                    wet.add(p);
                    spread(p);
                }
                continue;
            }
            if (!fillable(st)) continue;
            BlockPos below = p.below();
            if (!holds(level.getBlockState(below))) {
                // nothing under it to stand on: the water falls, and fills from the bottom up
                if (!seen.contains(below) && inReach(below)) {
                    offer(below);
                    open.add(p);
                }
                continue;
            }
            if (!may.test(p)) continue;
            if (!st.isAir() && f.isEmpty()) level.destroyBlock(p, true);
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 3);
            wet.add(p);
            poured.add(p);
            reach = Math.max(reach, flat(p));
            spread(p);
        }
        return poured;
    }

    private void spread(BlockPos p) {
        offer(p.below());
        for (Direction d : Direction.Plane.HORIZONTAL) offer(p.relative(d));
    }

    /** Looks over what it has poured: any source taken away is poured again. */
    void refill(ServerLevel level) {
        List<BlockPos> gone = new ArrayList<>();
        for (BlockPos p : wet) {
            if (!level.isLoaded(p)) continue;
            FluidState f = level.getFluidState(p);
            if (!(f.is(FluidTags.WATER) && f.isSource())) gone.add(p);
        }
        for (BlockPos p : gone) {
            wet.remove(p);
            open.add(p);
        }
    }

    /** Whether water may be put in a cell holding {@code st}: air, flowing water, or a plant water would wash away. */
    static boolean fillable(BlockState st) {
        if (st.isAir()) return true;
        FluidState f = st.getFluidState();
        if (!f.isEmpty()) return f.is(FluidTags.WATER) && !f.isSource() && st.is(Blocks.WATER);
        if (st.hasBlockEntity() || st.getBlock() instanceof LiquidBlockContainer || st.getBlock() instanceof DoorBlock) return false;
        if (st.is(BlockTags.ALL_SIGNS) || st.is(Blocks.LADDER) || st.is(Blocks.SUGAR_CANE) || st.is(BlockTags.PORTALS)) return false;
        return !st.blocksMotion() && st.canBeReplaced(Fluids.WATER);
    }

    /** Whether a cell holding {@code st} bears water set on top of it. */
    private static boolean holds(BlockState st) {
        FluidState f = st.getFluidState();
        if (f.is(FluidTags.WATER)) return f.isSource();
        return !fillable(st);
    }
}
