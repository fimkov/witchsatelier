package com.fimkov.witchsatelier.spell;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Contiguous crystal paths entering the world one cell per branch and pulse. */
final class StoneBranches {
    static final int PULSE = 2;

    record Cell(BlockPos pos, Direction facing, boolean tip) {}

    private static final class Path {
        final BlockPos root;
        final List<Cell> cells;
        final int delay;
        int cursor;

        Path(BlockPos root, List<Cell> cells, int delay) {
            this.root = root;
            this.cells = cells;
            this.delay = delay;
        }
    }

    private final List<Path> paths = new ArrayList<>();
    private int pulse;

    StoneBranches(Vec3 origin, Vec3 normal, GlyphFrame frame, double radius, int count, int length, long seed) {
        RandomSource random = RandomSource.create(seed);
        double start = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double angle = start + (i + random.nextDouble() * 0.45) * Math.PI * 2 / count;
            Vec3 along = frame.planeVector(Math.cos(angle), Math.sin(angle));
            Vec3 across = normal.cross(along);
            double bend = (random.nextDouble() * 2 - 1) * 2;
            double lift = random.nextDouble();
            boolean spear = i % 3 != 1;
            double clearance = spear ? 0.65 : 0;
            double rise = length * (spear ? 0.58 + lift * 0.34 : 0.14 + lift * 0.20);
            Vec3 root = origin.add(along.scale(Math.max(0.5, radius - 2.5))).add(normal.scale(0.35 + clearance));
            double distance = length * (0.62 + random.nextDouble() * 0.32) + 1.8;
            int delay = i % 4;
            Path main = build(root, along, across, normal, distance, bend, rise, delay);
            paths.add(main);
            if (main.cells.size() >= 5 && i % 3 != 1) {
                int forkIndex = main.cells.size() / 2;
                Vec3 fork = Vec3.atCenterOf(main.cells.get(forkIndex).pos());
                double side = i % 2 == 0 ? 1 : -1;
                Vec3 forkAlong = along.scale(0.7).add(across.scale(side * 0.75)).normalize();
                paths.add(build(fork, forkAlong, normal.cross(forkAlong), normal,
                        distance * 0.43, side * 0.55, rise * 0.65 + 0.5, delay + forkIndex + 1));
            }
        }
    }

    private static Path build(Vec3 root, Vec3 along, Vec3 across, Vec3 normal, double distance, double bend, double rise, int delay) {
        BlockPos at = BlockPos.containing(root);
        BlockPos start = at;
        List<Cell> cells = new ArrayList<>();
        int samples = (int) Math.ceil(distance * 5);
        for (int i = 1; i <= samples; i++) {
            double t = i / (double) samples;
            Vec3 point = root.add(along.scale(distance * t)).add(across.scale(bend * t * t))
                    .add(normal.scale(rise * t * (0.72 + 0.28 * t)));
            BlockPos to = BlockPos.containing(point);
            while (!at.equals(to)) {
                Direction next = nextStep(at, to);
                at = at.relative(next);
                cells.add(new Cell(at, next, false));
            }
        }
        if (!cells.isEmpty()) {
            int end = cells.size() - 1;
            Cell tip = cells.get(end);
            cells.set(end, new Cell(tip.pos(), tip.facing(), true));
        }
        return new Path(start, cells, delay);
    }

    private static Direction nextStep(BlockPos from, BlockPos to) {
        int x = to.getX() - from.getX(), y = to.getY() - from.getY(), z = to.getZ() - from.getZ();
        if (x != 0) return x > 0 ? Direction.EAST : Direction.WEST;
        if (z != 0) return z > 0 ? Direction.SOUTH : Direction.NORTH;
        return y > 0 ? Direction.UP : Direction.DOWN;
    }

    int duration() {
        return PULSE * paths.stream().mapToInt(p -> p.delay + p.cells.size()).max().orElse(0);
    }

    void grow(Predicate<BlockPos> attached, Predicate<Cell> place) {
        int time = pulse++;
        for (Path path : paths) {
            if (time < path.delay || path.cursor >= path.cells.size()) continue;
            if (path.cursor == 0 && !attached.test(path.root)) {
                path.cursor = path.cells.size();
                continue;
            }
            if (!place.test(path.cells.get(path.cursor++))) path.cursor = path.cells.size();
        }
    }
}
