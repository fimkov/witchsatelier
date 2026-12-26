package com.fimkov.witchsatelier.entity;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * One search for a way through the air, over roofs and round towers, on a lattice of {@link #STEP} blocks through a
 * {@link DragonGround} window. Done a little each tick like {@link DragonSearch}; where the goal lies past the window or
 * cannot be got at, it ends with the way to the nearest place to it.
 */
final class DragonAir {
    private static final int STEP = 4, GIVE_UP = 1400;

    private static final class Node {
        final int x, y, z;
        float cost = Float.MAX_VALUE, guess;
        Node from;
        boolean closed;

        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private record Open(Node node, float rank) {}

    final DragonGround ground;
    final Vec3 goal;
    private final LabyrinthDragonEntity dragon;
    private final int sx, sy, sz;
    private final Int2ObjectOpenHashMap<Node> nodes = new Int2ObjectOpenHashMap<>();
    private final PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Float.compare(a.rank, b.rank));
    private Node best;
    private int looked;
    boolean done;

    DragonAir(LabyrinthDragonEntity dragon, DragonGround ground, Vec3 from, Vec3 goal) {
        this.dragon = dragon;
        this.ground = ground;
        this.goal = goal;
        Vec3 on = goal.subtract(from);
        double far = on.horizontalDistance(), lean = Math.min(1, 40 / Math.max(far, 1));
        ground.open((ServerLevel) dragon.level(), from.x + on.x * lean / 2, (from.y + Math.clamp(goal.y, from.y - 24, from.y + 24)) / 2 + 4, from.z + on.z * lean / 2);
        sx = ground.cellX(from.x);
        sy = ground.cellY(from.y);
        sz = ground.cellZ(from.z);
        best = new Node(0, 0, 0);
        best.cost = 0;
        best.guess = far(best);
        nodes.put(key(0, 0, 0), best);
        open.add(new Open(best, best.guess));
    }

    private static int key(int x, int y, int z) {
        return (x + 64) << 14 | (z + 64) << 7 | y + 64;
    }

    private float far(Node n) {
        Vec3 at = at(n);
        double dy = (at.y - goal.y) * 1.2, dx = at.x - goal.x, dz = at.z - goal.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private Vec3 at(Node n) {
        return ground.at(sx + n.x * STEP, sy + n.y * STEP, sz + n.z * STEP);
    }

    void run(long nanos) {
        long until = System.nanoTime() + nanos;
        while (!done) {
            Open o = open.poll();
            if (o == null || looked > GIVE_UP) { done = true; return; }
            Node n = o.node;
            if (n.closed) continue;
            n.closed = true;
            looked++;
            if (n.guess < best.guess) best = n;
            if (n.guess < STEP * 1.2) { done = true; return; }
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = -1; dy <= 1; dy++) {
                // it cannot hang in one place and rise
                if (dx == 0 && dz == 0) continue;
                int x = n.x + dx, y = n.y + dy, z = n.z + dz, cx = sx + x * STEP, cy = sy + y * STEP, cz = sz + z * STEP;
                if (Math.max(Math.abs(x), Math.abs(z)) > 40 || Math.abs(y) > 30) continue;
                int k = key(x, y, z);
                Node m = nodes.get(k);
                if (m != null && m.closed) continue;
                float all = n.cost + STEP * (float) Math.sqrt(dx * dx + dz * dz + dy * dy * 1.6);
                if (m != null && all >= m.cost) continue;
                if (m == null) {
                    if (!DragonGround.fits(ground.wide(cx, cz), cy) || !dragon.within(ground.at(cx, cy, cz))) continue;
                    nodes.put(k, m = new Node(x, y, z));
                    m.guess = far(m);
                }
                m.cost = all;
                m.from = n;
                open.add(new Open(m, all + m.guess * 1.15f));
            }
            if (System.nanoTime() > until) return;
        }
    }

    List<Vec3> way() {
        List<Vec3> out = new ArrayList<>();
        for (Node n = best; n != null; n = n.from) out.add(at(n));
        Collections.reverse(out);
        return out;
    }
}
