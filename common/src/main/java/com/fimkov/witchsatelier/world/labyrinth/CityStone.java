package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.world.labyrinth.CityBlocks.Kind;

import java.util.BitSet;

import static com.fimkov.witchsatelier.world.labyrinth.CityMap.N;

/** Every block of one city while it is built, and which places have to be left clear for somebody to get about. */
final class CityStone {
    static final int Y0 = 16, Y1 = 160, H = Y1 - Y0;

    final short[] all = new short[N * N * H];
    /** Before doors, at the foot and the head of stairs, in hatches: nothing is put down there later. */
    final BitSet keep = new BitSet();

    static int at(int x, int y, int z) {
        return (x * N + z) * H + y - Y0;
    }

    static boolean within(int x, int y, int z) {
        return x >= 0 && z >= 0 && x < N && z < N && y >= Y0 && y < Y1;
    }

    short get(int x, int y, int z) {
        return within(x, y, z) ? all[at(x, y, z)] : CityBlocks.ROCK;
    }

    void set(int x, int y, int z, short b) {
        if (within(x, y, z)) all[at(x, y, z)] = b;
    }

    void box(int x0, int y0, int z0, int x1, int y1, int z1, short b) {
        for (int x = Math.max(0, x0); x <= Math.min(N - 1, x1); x++) for (int z = Math.max(0, z0); z <= Math.min(N - 1, z1); z++) for (int y = y0; y <= y1; y++) set(x, y, z, b);
    }

    Kind kind(int x, int y, int z) {
        return CityBlocks.kind(get(x, y, z));
    }

    boolean air(int x, int y, int z) {
        return get(x, y, z) == CityBlocks.AIR;
    }

    boolean solid(int x, int y, int z) {
        return kind(x, y, z) == Kind.SOLID;
    }

    void keep(int x, int y, int z) {
        for (int k = 0; k < 2; k++) if (within(x, y + k, z)) keep.set(at(x, y + k, z));
    }

    boolean kept(int x, int y, int z) {
        return keep.get(at(x, y, z));
    }

    /** Air that nobody needs to pass. */
    boolean spare(int x, int y, int z) {
        return air(x, y, z) && !kept(x, y, z);
    }

    // ------------------------------------------------------------------------------------------------ on foot

    private boolean passes(int x, int y, int z) {
        Kind k = kind(x, y, z);
        return k == Kind.AIR || k == Kind.PASS || k == Kind.LADDER || k == Kind.WATER;
    }

    /** Whether somebody on foot can be there, their feet in that block. */
    boolean stands(int x, int y, int z) {
        if (!passes(x, y, z) || !passes(x, y + 1, z)) return false;
        Kind here = kind(x, y, z), under = kind(x, y - 1, z);
        return here == Kind.LADDER || here == Kind.WATER || under == Kind.SOLID || under == Kind.HALF || under == Kind.LADDER;
    }

    /** Whether they get from one such place to the next with a step, a jump of one block, a ladder or a harmless drop. */
    boolean moves(int x, int y, int z, int tx, int ty, int tz) {
        int up = ty - y;
        if (x == tx && z == tz) return up == 1 && kind(x, y, z) == Kind.LADDER || up == -1 && kind(x, ty, z) == Kind.LADDER || Math.abs(up) == 1 && kind(x, Math.min(y, ty), z) == Kind.WATER;
        if (up == 0) return true;
        if (up == 1) return passes(x, y + 2, z);
        if (up > 0 || up < -3) return false;
        for (int k = ty + 2; k <= y + 1; k++) if (!passes(tx, k, tz)) return false;
        return true;
    }

    /** All places that can be walked to from that one and back again, without breaking or placing anything. */
    BitSet walk(int x, int y, int z) {
        return spread(spread(null, x, y, z), x, y, z);
    }

    /** What is reached from there; given that, what of it reaches there. */
    private BitSet spread(BitSet in, int x0, int y0, int z0) {
        BitSet seen = new BitSet(all.length);
        int[] queue = new int[1 << 16];
        int head = 0, tail = 0;
        if (!stands(x0, y0, z0)) return seen;
        seen.set(at(x0, y0, z0));
        queue[tail++] = at(x0, y0, z0);
        while (head < tail) {
            int p = queue[head++], y = p % H + Y0, z = p / H % N, x = p / H / N;
            for (int d = 0; d < 5; d++) for (int k = -3; k <= 3; k++) {
                int tx = d < 4 ? x + CityBlocks.DX[d] : x, tz = d < 4 ? z + CityBlocks.DZ[d] : z, ty = y + k;
                if (!within(tx, ty, tz) || !within(tx, ty - 1, tz)) continue;
                int t = at(tx, ty, tz);
                if (seen.get(t) || in != null && !in.get(t)) continue;
                if (in == null ? !moves(x, y, z, tx, ty, tz) || !stands(tx, ty, tz) : !moves(tx, ty, tz, x, y, z)) continue;
                seen.set(t);
                if (tail == queue.length) queue = java.util.Arrays.copyOf(queue, tail * 2);
                queue[tail++] = t;
            }
        }
        return seen;
    }

    /**
     * How far it is from everywhere in {@code walk} to that place, in fifths of a block, by the shortest way on foot and through the
     * gates; what is farther than {@link Short#MAX_VALUE} or cannot be reached is that far.
     */
    short[] far(BitSet walk, LabyrinthPlan.Spot to, java.util.List<LabyrinthPlan.Gate> gates) {
        short[] far = new short[all.length];
        java.util.Arrays.fill(far, Short.MAX_VALUE);
        java.util.Map<Integer, Integer> through = new java.util.HashMap<>();
        for (LabyrinthPlan.Gate g : gates) for (int a = -(g.wide() / 2); a <= g.wide() / 2; a++) through.put(sill(g, a), sill(gates.get(g.pair()), a));
        // as many rings of places as the longest step is long, each no farther than the next
        java.util.ArrayDeque<Integer>[] next = rings(13);
        int start = at(to.x(), to.y(), to.z());
        far[start] = 0;
        next[0].add(start);
        for (int now = 0, left = 1; left > 0 && now < Short.MAX_VALUE - 13; now++) for (Integer p; (p = next[now % 13].poll()) != null; left--) {
            if (far[p] != now) continue;
            int y = p % H + Y0, z = p / H % N, x = p / H / N;
            Integer gate = through.get(p);
            if (gate != null && walk.get(gate) && far[gate] > now + 5) { far[gate] = (short) (now + 5); next[(now + 5) % 13].add(gate); left++; }
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int k = -1; k <= 3; k++) {
                boolean across = a != 0 && b != 0;
                int tx = x + a, ty = y + k, tz = z + b;
                if (across && k != 0 || !within(tx, ty, tz) || !within(tx, ty - 1, tz)) continue;
                int t = at(tx, ty, tz), cost = now + (across ? 7 : a == 0 && b == 0 ? 12 : 5);
                if (far[t] <= cost || !walk.get(t) || !moves(tx, ty, tz, x, y, z)) continue;
                if (across && !(air(tx, y, z) && air(x, y, tz) && air(tx, y + 1, z) && air(x, y + 1, tz))) continue;
                far[t] = (short) cost;
                next[cost % 13].add(t);
                left++;
            }
        }
        return far;
    }

    private static int sill(LabyrinthPlan.Gate g, int a) {
        return at(g.x() + CityBlocks.DX[g.side()] + (g.side() < 2 ? 0 : a), g.y(), g.z() + CityBlocks.DZ[g.side()] + (g.side() < 2 ? a : 0));
    }

    @SuppressWarnings("unchecked")
    private static java.util.ArrayDeque<Integer>[] rings(int n) {
        java.util.ArrayDeque<Integer>[] out = new java.util.ArrayDeque[n];
        for (int i = 0; i < n; i++) out[i] = new java.util.ArrayDeque<>();
        return out;
    }
}
