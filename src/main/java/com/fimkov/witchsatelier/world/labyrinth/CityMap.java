package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DX;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DZ;

/**
 * The city seen from straight above while it is planned: what each column is used for and how high its ground lies. Ways are
 * laid by going both ways from a free spot until older ways are met, so every way has two ends and there is always a way round.
 */
final class CityMap {
    /** The whole breadth of a cell's city with its walls, and how thick those are. */
    static final int N = 288, M = 16, E = N - M;
    static final byte FREE = 0, STREET = 1, ALLEY = 2, WORK = 3, HOUSE = 4, ROCK = 5, YARD = 6, FILL = 7;

    final Random rnd;
    final byte[] use = new byte[N * N];
    /** The height feet stand at. */
    final int[] top = new int[N * N];
    /** 0, or one more than the direction the steps there go up to. */
    final byte[] ramp = new byte[N * N];
    /** One more than the number of the house there. */
    final int[] house = new int[N * N];
    /** Where a pillar comes down among the houses. */
    final boolean[] foot = new boolean[N * N];
    private final int[] seedX = new int[9], seedZ = new int[9];
    final Quarter[] seat = new Quarter[9];

    /** A straight flat piece of street: along x or along z, its middle line and how far it goes. */
    record Lane(boolean alongX, int from, int to, int at, int wide, int h) {}
    final List<Lane> lanes = new ArrayList<>();
    /** The main streets' middle lines, corner by corner. */
    final List<int[][]> roads = new ArrayList<>();

    CityMap(Random rnd) {
        this.rnd = rnd;
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) if (x < M || z < M || x >= E || z >= E) use[at(x, z)] = ROCK;
        for (int i = 0; i < 9; i++) {
            seedX[i] = M + 43 + i % 3 * 85 + rnd.nextInt(31) - 15;
            seedZ[i] = M + 43 + i / 3 * 85 + rnd.nextInt(31) - 15;
        }
        settle();
    }

    static int at(int x, int z) {
        return x * N + z;
    }

    static boolean inside(int x, int z) {
        return x >= M && z >= M && x < E && z < E;
    }

    /** Who lives where: any order in which neighbouring terraces are not too far apart, and the dragon's court is not by the wall's corner. */
    private void settle() {
        Quarter[] q = Quarter.values();
        int least = Integer.MAX_VALUE;
        for (int n = 0; n < 90; n++) {
            for (int i = 8; i > 0; i--) {
                int j = rnd.nextInt(i + 1);
                Quarter t = q[i];
                q[i] = q[j];
                q[j] = t;
            }
            int bad = 0;
            for (int i = 0; i < 9; i++) {
                if (i % 3 < 2) bad += Math.abs(q[i].level - q[i + 1].level) * Math.abs(q[i].level - q[i + 1].level);
                if (i < 6) bad += Math.abs(q[i].level - q[i + 3].level) * Math.abs(q[i].level - q[i + 3].level);
                if (q[i] == Quarter.COURT && i != 4) bad += i % 2 == 0 ? 14 : 3;
            }
            if (bad >= least) continue;
            least = bad;
            System.arraycopy(q, 0, seat, 0, 9);
        }
    }

    int seatAt(int x, int z) {
        int best = 0, near = Integer.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            int a = Math.abs(x - seedX[i]), b = Math.abs(z - seedZ[i]), d = Math.max(a, b) * 4 + Math.min(a, b);
            if (d < near) { near = d; best = i; }
        }
        return best;
    }

    Quarter quarter(int x, int z) {
        return seat[seatAt(x, z)];
    }

    int[] middleOf(Quarter q) {
        for (int i = 0; i < 9; i++) if (seat[i] == q) return new int[]{seedX[i], seedZ[i]};
        throw new IllegalStateException();
    }

    boolean free(int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!inside(x, z) || use[at(x, z)] != FREE) return false;
        return true;
    }

    void fill(int x0, int z0, int x1, int z1, byte what, int h) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            use[at(x, z)] = what;
            top[at(x, z)] = h;
            ramp[at(x, z)] = 0;
        }
    }

    boolean way(int x, int z) {
        byte u = use[at(x, z)];
        return u == STREET || u == ALLEY;
    }

    /** Flat ground of a way, yard or square. */
    boolean flat(int x, int z) {
        if (!inside(x, z)) return false;
        byte u = use[at(x, z)];
        return (u == STREET || u == ALLEY || u == YARD) && ramp[at(x, z)] == 0;
    }

    // ------------------------------------------------------------------------------------------------ steps

    /**
     * The heights along a way of {@code n} cells from {@code h0} to {@code h1}, all steps within {@code from} and {@code to}; a long
     * flight rests once. Null when they do not fit. {@code out[0]} the heights, {@code out[1]} the steps as in {@link #ramp}.
     */
    private int[][] flight(int n, int h0, int h1, int from, int to, int dir) {
        int r = Math.abs(h1 - h0), rest = r > 12 ? 5 : 0, slack = to - from + 1 - r - rest;
        if (r > 0 && slack < 0) return null;
        int[][] out = new int[2][n];
        int s0 = r == 0 ? n : from + rnd.nextInt(slack + 1), h = h0, done = 0;
        for (int s = 0; s < n; s++) {
            boolean resting = rest > 0 && done == r / 2 && s < s0 + r / 2 + rest;
            if (s >= s0 && done < r && !resting) {
                done++;
                if (h1 > h0) { h = h0 + done; out[0][s] = h; out[1][s] = dir + 1; }
                else { out[0][s] = h; h = h0 - done; out[1][s] = (dir ^ 1) + 1; }
            } else out[0][s] = h;
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the ring

    /** Where the ring passes the gates: one pair west and east, one north and south, both of a pair at the same height. */
    int gateZ, gateX, gateHeightWE, gateHeightNS;

    /** The street round the whole city. False when it comes out impossible. */
    boolean ring(int w) {
        gateZ = M + 88 + rnd.nextInt(80);
        gateX = M + 88 + rnd.nextInt(80);
        int[][] lane = new int[4][3];
        for (int s = 0; s < 4; s++) for (int k = 0; k < 3; k++) {
            int in = 15 + rnd.nextInt(17);
            if (k > 0 && Math.abs(in - inset(lane[s][k - 1], s)) < 6) in = inset(lane[s][k - 1], s);
            lane[s][k] = s == 0 || s == 3 ? M + in : E - 1 - in;
        }
        // clockwise: north, east, south, west
        List<int[]> v = new ArrayList<>();
        int[] gates = {gateX, gateZ, gateX, gateZ}, gateAt = new int[4];
        for (int s = 0; s < 4; s++) {
            int prev = lane[(s + 3) % 4][2], next = lane[(s + 1) % 4][0], g = gates[s];
            int j1 = prev + (g - prev) * (45 + rnd.nextInt(15)) / 100, j2 = g + (next - g) * (40 + rnd.nextInt(15)) / 100;
            int[] along = {prev, j1, j1, g, j2, j2}, across = {lane[s][0], lane[s][0], lane[s][1], lane[s][1], lane[s][1], lane[s][2]};
            for (int k = 0; k < 6; k++) {
                if (k == 3) gateAt[s] = v.size();
                v.add(s % 2 == 0 ? new int[]{along[k], across[k]} : new int[]{across[k], along[k]});
            }
        }
        int n = v.size();
        int[] h = new int[n];
        for (int i = 0; i < n; i++) h[i] = quarter(v.get(i)[0], v.get(i)[1]).height();
        for (int s = 0; s < 4; s++) { h[gateAt[s] - 1] = h[gateAt[s] - 2] = rnd.nextBoolean() ? h[gateAt[s]] : h[gateAt[s] - 3]; h[gateAt[s] + 2] = h[gateAt[s] + 1]; }
        for (int round = 0; round < 400; round++) {
            boolean calm = true;
            for (int s = 0; s < 2; s++) if (h[gateAt[s]] != h[gateAt[s + 2]]) h[gateAt[s]] = h[gateAt[s + 2]] = Math.min(h[gateAt[s]], h[gateAt[s + 2]]);
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n, long_ = Math.abs(v.get(i)[0] - v.get(j)[0]) + Math.abs(v.get(i)[1] - v.get(j)[1]);
                int r = Math.abs(h[i] - h[j]), room = Math.max(0, long_ - w - 5 - (r > 12 ? 5 : 0));
                if (r <= room) continue;
                calm = false;
                if (h[i] > h[j]) h[i] -= 6;
                else h[j] -= 6;
            }
            if (calm) break;
            if (round == 399) return false;
        }
        gateHeightNS = h[gateAt[0]];
        gateHeightWE = h[gateAt[1]];
        int lo = (w - 1) / 2, hi = w - 1 - lo;
        for (int i = 0; i < n; i++) fill(v.get(i)[0] - lo, v.get(i)[1] - lo, v.get(i)[0] + hi, v.get(i)[1] + hi, STREET, h[i]);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n, ax = v.get(i)[0], az = v.get(i)[1], bx = v.get(j)[0], bz = v.get(j)[1];
            int len = Math.abs(ax - bx) + Math.abs(az - bz);
            if (len == 0) continue;
            int dir = bx > ax ? 0 : bx < ax ? 1 : bz > az ? 2 : 3;
            int[][] f = flight(len + 1, h[i], h[j], hi + 3, len - hi - 3, dir);
            if (f == null) return false;
            for (int s = 0; s <= len; s++) for (int o = -lo; o <= hi; o++) {
                int x = ax + DX[dir] * s + (dir < 2 ? 0 : o), z = az + DZ[dir] * s + (dir < 2 ? o : 0);
                if (use[at(x, z)] != FREE) continue;
                use[at(x, z)] = STREET;
                top[at(x, z)] = f[0][s];
                ramp[at(x, z)] = (byte) f[1][s];
            }
            flats(f, dir, ax, az, 0, len, w);
        }
        int[][] road = new int[n + 1][];
        for (int i = 0; i <= n; i++) road[i] = v.get(i % n);
        roads.add(road);
        // from the gates to the ring
        for (int s = 0; s < 4; s++) {
            int g = gates[s], c = lane[s][1], half = 5;
            for (int a = -half; a <= half; a++) {
                int k = s == 0 || s == 3 ? M : E - 1, by = s == 0 || s == 3 ? 1 : -1;
                for (; k != c; k += by) {
                    int x = s % 2 == 0 ? g + a : k, z = s % 2 == 0 ? k : g + a;
                    if (use[at(x, z)] != FREE) break;
                    use[at(x, z)] = STREET;
                    top[at(x, z)] = h[gateAt[s]];
                }
            }
        }
        return true;
    }

    private static int inset(int lane, int side) {
        return side == 0 || side == 3 ? lane - M : E - 1 - lane;
    }

    /** Notes the flat pieces of a street, for arches to stand on. */
    private void flats(int[][] f, int dir, int ax, int az, int from, int to, int w) {
        int start = from;
        for (int s = from; s <= to + 1; s++) {
            if (s <= to && f[1][s] == 0 && f[0][s] == f[0][start]) continue;
            if (s - start >= 14) {
                int a = (dir < 2 ? ax : az) + (dir % 2 == 0 ? start : -(s - 1)), b = (dir < 2 ? ax : az) + (dir % 2 == 0 ? s - 1 : -start);
                lanes.add(new Lane(dir < 2, a, b, dir < 2 ? az : ax, w, f[0][start]));
            }
            start = Math.min(s, to);
            while (start < to && f[1][start] != 0) start++;
            s = Math.max(s, start);
        }
    }

    // ------------------------------------------------------------------------------------------------ ways

    /** Where a way going one way from its start meets an older one: how far off, and how high. */
    private record End(int far, int h) {}

    private boolean meets(byte kind, int x, int z) {
        byte u = use[at(x, z)];
        return u == STREET || kind == ALLEY && u == ALLEY;
    }

    private End march(boolean alongX, int a0, int c, int by, int w, byte kind, int margin) {
        int lo = (w - 1) / 2, hi = w - 1 - lo, hit = -1, h = 0, slop = kind == STREET ? 4 : 1;
        for (int s = 0; s < N; s++) {
            int x = alongX ? a0 + by * s : c, z = alongX ? c : a0 + by * s;
            if (!inside(x, z)) return null;
            if (meets(kind, x, z)) { hit = s; h = top[at(x, z)]; break; }
            if (use[at(x, z)] != FREE) return null;
        }
        if (hit < hi + 3) return null;
        for (int o = -lo - margin; o <= hi + margin; o++) {
            boolean strip = o >= -lo && o <= hi, met = false;
            for (int s = 0; s <= hit + slop && !met; s++) {
                int x = alongX ? a0 + by * s : c + o, z = alongX ? c + o : a0 + by * s;
                if (!inside(x, z)) { if (strip) return null; break; }
                boolean m = meets(kind, x, z);
                if (!strip) {
                    if (s >= hit - margin - 1) break;
                    if (m) return null;
                    continue;
                }
                if (m) {
                    if (s < hit - slop || ramp[at(x, z)] != 0 || top[at(x, z)] != h) return null;
                    met = true;
                } else if (use[at(x, z)] != FREE || foot[at(x, z)]) return null;
            }
            if (strip && !met) return null;
        }
        return new End(hit, h);
    }

    /**
     * Lays a way through {@code (x, z)} from the older way on its one side to that on the other, shifted aside by {@code jog} where it
     * starts, and at {@code want} high in between where the steps allow it. False when there is no room for it.
     */
    boolean lay(int x, int z, boolean alongX, int w, byte kind, int jog, int want, int margin) {
        int a0 = alongX ? x : z, c0 = alongX ? z : x, c1 = c0 + jog, lo = (w - 1) / 2, hi = w - 1 - lo;
        for (int c = Math.min(c0, c1) - lo; c <= Math.max(c0, c1) + hi; c++) for (int a = a0 - hi; a <= a0 + hi; a++) {
            int px = alongX ? a : c, pz = alongX ? c : a;
            if (!inside(px, pz) || use[at(px, pz)] != FREE || foot[at(px, pz)]) return false;
        }
        End e0 = march(alongX, a0, c0, -1, w, kind, margin), e1 = march(alongX, a0, c1, 1, w, kind, margin);
        if (e0 == null || e1 == null) return false;
        int land = kind == STREET ? 6 : 2, d0 = alongX ? 1 : 3, d1 = alongX ? 0 : 2;
        int[] tries = {want, (e0.h + e1.h) / 12 * 6, e0.h, e1.h, (e0.h + e1.h) / 2};
        for (int hm : tries) {
            int[][] f0 = flight(e0.far + 6, hm, e0.h, hi + 1, e0.far - 1 - land, d0), f1 = f0 == null ? null : flight(e1.far + 6, hm, e1.h, hi + 1, e1.far - 1 - land, d1);
            if (f1 == null) continue;
            for (int c = Math.min(c0, c1) - lo; c <= Math.max(c0, c1) + hi; c++) for (int a = a0 - lo; a <= a0 + hi; a++) put(alongX ? a : c, alongX ? c : a, kind, hm, 0);
            for (int side = 0; side < 2; side++) for (int o = -lo; o <= hi; o++) for (int s = 0; s < (side == 0 ? e0 : e1).far + 6; s++) {
                int a = side == 0 ? a0 - s : a0 + s, c = (side == 0 ? c0 : c1) + o, px = alongX ? a : c, pz = alongX ? c : a;
                if (s > hi && use[at(px, pz)] != FREE) break;
                int[][] f = side == 0 ? f0 : f1;
                if (use[at(px, pz)] == FREE) put(px, pz, kind, f[0][s], f[1][s]);
            }
            if (kind == STREET) {
                flats(f0, d0, alongX ? a0 : c0, alongX ? c0 : a0, 0, e0.far - 1, w);
                flats(f1, d1, alongX ? a0 : c1, alongX ? c1 : a0, 0, e1.far - 1, w);
                int b0 = a0 - e0.far - 1, b1 = a0 + e1.far + 1;
                roads.add(alongX ? new int[][]{{b0, c0}, {a0, c0}, {a0, c1}, {b1, c1}} : new int[][]{{c0, b0}, {c0, a0}, {c1, a0}, {c1, b1}});
            }
            return true;
        }
        return false;
    }

    private void put(int x, int z, byte kind, int h, int steps) {
        use[at(x, z)] = kind;
        top[at(x, z)] = h;
        ramp[at(x, z)] = (byte) steps;
    }

    // ------------------------------------------------------------------------------------------------ free ground

    /** The largest free rectangle within bounds whose shorter side is at least {@code min}, as x0, z0, x1, z1. */
    int[] largest(int x0, int z0, int x1, int z1, int min, boolean[] skip) {
        int wide = z1 - z0 + 1, best = 0;
        int[] tall = new int[wide + 1], stack = new int[wide + 2], out = null;
        for (int x = x0; x <= x1; x++) {
            int n = 0;
            for (int k = 0; k <= wide; k++) {
                if (k < wide) {
                    int i = at(x, z0 + k);
                    tall[k] = use[i] == FREE && !(skip != null && skip[i]) ? tall[k] + 1 : 0;
                } else tall[k] = 0;
                while (n > 0 && tall[stack[n - 1]] >= tall[k]) {
                    int h = tall[stack[--n]], from = n == 0 ? 0 : stack[n - 1] + 1, d = k - from;
                    if (Math.min(h, d) < min || h * d <= best) continue;
                    best = h * d;
                    out = new int[]{x - h + 1, z0 + from, x, z0 + k - 1};
                }
                stack[n++] = k;
            }
        }
        return out;
    }

    /** Cuts all free ground larger than allowed with ways, until none is left or can be cut. */
    void cut(byte kind, int min, int longest, int areaMost, int margin) {
        boolean[] skip = new boolean[N * N];
        for (int n = 0; n < 900; n++) {
            int[] r = largest(M, M, E - 1, E - 1, min, skip);
            if (r == null) return;
            int w = r[2] - r[0] + 1, d = r[3] - r[1] + 1;
            boolean ok = false;
            if (Math.max(w, d) >= longest || w * d >= areaMost) {
                for (int t = 0; t < 26 && !ok; t++) {
                    // across its longer side, near the middle
                    boolean alongX = d > w ? t < 18 : t >= 18;
                    int side = alongX ? d : w, other = alongX ? w : d;
                    int off = (int) (side * (0.5 + (rnd.nextDouble() - 0.5) * (0.24 + t * 0.012)));
                    int x = alongX ? r[0] + other / 3 + rnd.nextInt(other / 3 + 1) : r[0] + off, z = alongX ? r[1] + off : r[1] + other / 3 + rnd.nextInt(other / 3 + 1);
                    Quarter q = quarter(x, z);
                    int breadth = kind == STREET ? 7 + rnd.nextInt(2) : rnd.nextInt(5) == 0 ? 5 - q.lane : q.lane;
                    int jog = t % 4 == 3 || rnd.nextInt(100) < (kind == STREET ? 12 : 35) ? 0 : (rnd.nextBoolean() ? 1 : -1) * (kind == STREET ? 9 + rnd.nextInt(9) : 2 + rnd.nextInt(5));
                    int want = q.height() + (kind == ALLEY ? 3 * (rnd.nextInt(3) - 1) : 0);
                    ok = lay(x, z, alongX, breadth, kind, jog, want, margin);
                }
            }
            if (!ok) for (int x = r[0] + w / 3; x <= r[2] - w / 3; x++) for (int z = r[1] + d / 3; z <= r[3] - d / 3; z++) skip[at(x, z)] = true;
        }
    }
}
