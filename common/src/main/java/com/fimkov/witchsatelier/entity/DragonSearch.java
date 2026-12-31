package com.fimkov.witchsatelier.entity;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.ToDoubleFunction;

/**
 * One search for a way: over streets, up steps and low roofs, and by leaps where the way is shut or drops off. It is done a
 * little each tick, and ends with the way there or, when there is none, the way to the nearest place to it.
 */
final class DragonSearch {
    /** The farthest and the highest it leaps, and the farthest down it jumps by its own will. */
    static final int LEAP_FAR = 18, LEAP_UP = 14, LEAP_DOWN = 30;
    private static final int GIVE_UP = 3600;
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};

    /** One step of a way. {@code over} is the height a leap has to clear, NaN when it is walked. */
    record Step(Vec3 at, double over) {
        boolean leap() { return !Double.isNaN(over); }
    }

    private static final class Node {
        final int x, y, z;
        float cost = Float.MAX_VALUE, guess;
        Node from;
        int over = -1;
        boolean closed;

        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private record Open(Node node, float rank) {}

    final Vec3 goal;
    private final double near, up, down;
    private final DragonGround ground;
    private final ToDoubleFunction<Vec3> shy;
    private final float leapCost;
    private final Int2ObjectOpenHashMap<Node> nodes = new Int2ObjectOpenHashMap<>();
    private final PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Float.compare(a.rank, b.rank));
    private Node best, last;
    private int looked;
    boolean done, reached;

    /**
     * @param near how close to the goal is there, on the flat; {@code up} and {@code down}: how far over and under its feet the goal may be
     * @param shy  how much more a place costs that it has reason to keep away from
     */
    DragonSearch(ServerLevel level, DragonGround ground, Vec3 from, Vec3 goal, double near, double up, double down, boolean keen, ToDoubleFunction<Vec3> shy) {
        this.goal = goal;
        this.near = near;
        this.up = up;
        this.down = down;
        this.ground = ground;
        this.shy = shy;
        this.leapCost = keen ? 9 : 16;
        ground.open(level, (from.x * 2 + goal.x) / 3, (from.y + goal.y) / 2, (from.z * 2 + goal.z) / 3);
        int x = ground.cellX(from.x), y = ground.cellY(from.y), z = ground.cellZ(from.z);
        Node start = null;
        // it may stand across two columns: the nearest one the body fits in
        for (int r = 0; r <= 3 && start == null; r++) {
            double nearest = Double.MAX_VALUE;
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
                if (Math.max(Math.abs(a), Math.abs(b)) != r) continue;
                int h = ground.standNear(x + a, z + b, y, 2, 3);
                if (h < 0) continue;
                double d = ground.at(x + a, h, z + b).distanceToSqr(from);
                if (d < nearest) { nearest = d; start = new Node(x + a, h, z + b); }
            }
        }
        if (start == null) { done = true; return; }
        start.cost = 0;
        start.guess = far(start);
        best = start;
        nodes.put(key(start.x, start.y, start.z), start);
        open.add(new Open(start, start.guess));
    }

    private static int key(int x, int y, int z) {
        return (x << 7 | z) << 6 | y;
    }

    private float far(Node n) {
        double dx = Math.abs(n.x + ground.x0 + 0.5 - goal.x), dz = Math.abs(n.z + ground.z0 + 0.5 - goal.z);
        double dy = Math.max(0, Math.max(goal.y - n.y - ground.y0 - up, n.y + ground.y0 - goal.y - down));
        return (float) (Math.max(0, Math.max(dx, dz) + 0.414 * Math.min(dx, dz) - near) + 0.6 * dy);
    }

    private boolean there(Node n) {
        double dx = n.x + ground.x0 + 0.5 - goal.x, dz = n.z + ground.z0 + 0.5 - goal.z, dy = goal.y - n.y - ground.y0;
        return dx * dx + dz * dz <= near * near && dy <= up && -dy <= down;
    }

    /** Goes on looking for so many nanoseconds. */
    void run(long nanos) {
        long until = System.nanoTime() + nanos;
        while (!done) {
            Open o = open.poll();
            if (o == null || looked > GIVE_UP) { done = true; break; }
            Node n = o.node;
            if (n.closed) continue;
            n.closed = true;
            looked++;
            if (n.guess < best.guess) best = n;
            if (there(n)) { best = n; reached = done = true; break; }
            spread(n);
            // one place with leaps to all sides may already mean reading hundreds of columns
            if (System.nanoTime() > until) break;
        }
        last = best;
    }

    private void spread(Node n) {
        long here = ground.under(n.x, n.z);
        for (int d = 0; d < 8; d++) {
            int x = n.x + DX[d], z = n.z + DZ[d];
            long there = ground.under(x, z);
            boolean shut = true;
            if (DragonGround.fits(there, n.y)) {
                int y = DragonGround.fall(there, n.y);
                shut = false;
                if (n.y - y <= 3) { if (y >= 1) reach(n, x, y, z, (d < 4 ? 1 : 1.414f) + 0.4f * (n.y - y), -1); }
                else shut = true;
            } else {
                int y = DragonGround.fall(there, n.y + 3);
                if (y > n.y && DragonGround.fits(there, y) && DragonGround.fits(here, y)) {
                    shut = false;
                    reach(n, x, y, z, (d < 4 ? 1 : 1.414f) + 0.8f * (y - n.y), -1);
                }
            }
            if (shut && (n.x + n.z & 1) == 0) leaps(n, here, d);
        }
    }

    /** Every place a leap that way comes down on: the first of each height. */
    private void leaps(Node n, long here, int d) {
        long all = here;
        int landed = -1, far = d < 4 ? LEAP_FAR : LEAP_FAR * 7 / 10;
        for (int k = 1; k <= far; k++) {
            int x = n.x + DX[d] * k, z = n.z + DZ[d] * k;
            long there = ground.under(x, z);
            if (there == -1L) return;
            all |= there;
            // what is higher than it can leap is a roof over it, or shuts the way
            int over = DragonGround.fall(all, Math.min(n.y + LEAP_UP, DragonGround.HIGH - 1));
            over = Math.max(over, n.y);
            // something juts out over it where it stands: it cannot rise there
            if ((here >>> n.y & (1L << over - n.y) - 1) != 0) return;
            int room = DragonGround.TALL + 4;
            if (over + room >= DragonGround.HIGH || (all >>> over & (1L << room) - 1) != 0) return;
            int y = DragonGround.fall(there, over);
            if (k < (y < n.y - 3 ? 2 : 4) || y == landed || y < 1 || n.y - y > LEAP_DOWN || !DragonGround.stands(there, y)) continue;
            landed = y;
            reach(n, x, y, z, leapCost + k * (d < 4 ? 1 : 1.414f) + 0.5f * (over - n.y) + 0.15f * Math.max(0, n.y - y), over);
        }
    }

    private void reach(Node from, int x, int y, int z, float cost, int over) {
        Node n = nodes.computeIfAbsent(key(x, y, z), k -> new Node(x, y, z));
        if (n.closed) return;
        // on a ledge only an edge of it would hold: better a place under its middle
        if ((ground.column(x, z) >>> (y - 1) & 1) == 0) cost += 1.5f;
        if (ground.hot(x, z)) cost += 25;
        // it swims, but slower than it walks
        if (ground.afloat(x, z, y)) cost += 1.2f;
        cost += (float) shy.applyAsDouble(ground.at(x, y, z));
        float all = from.cost + cost;
        if (all >= n.cost) return;
        n.cost = all;
        n.from = from;
        n.over = over;
        n.guess = far(n);
        open.add(new Open(n, all + n.guess * 1.25f));
    }

    /** The way found, from the first step on. */
    List<Step> way() {
        List<Step> out = new ArrayList<>();
        for (Node n = last; n != null; n = n.from) out.add(new Step(ground.at(n.x, n.y, n.z), n.over < 0 ? Double.NaN : n.over + ground.y0));
        Collections.reverse(out);
        return out;
    }

    /** What the way costs, near enough its length in blocks. */
    float length() {
        return last == null ? 0 : last.cost;
    }
}
