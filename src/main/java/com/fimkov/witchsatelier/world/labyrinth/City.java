package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DX;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DZ;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.ALLEY;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.E;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.FILL;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.FREE;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.HOUSE;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.M;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.N;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.ROCK;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.STREET;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.WORK;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.YARD;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.at;

/**
 * Builds one city: first the streets and squares on the map, then the great works, then alleys, then houses packed into what is
 * left, and all of it in stone; the pillars and the rock overhead come last. Everything comes from one {@link Random}.
 */
final class City {
    final Random rnd;
    final CityMap map;
    final CityStone s = new CityStone();
    final List<House> houses = new ArrayList<>();
    final List<LabyrinthPlan.Gate> gates = new ArrayList<>();
    final List<LabyrinthPlan.Shaft> shafts = new ArrayList<>();
    final List<int[]> halls = new ArrayList<>();
    /** The dragon's court and the great stairs, as x0, z0, x1, z1. */
    int[] court, stairs;
    Frame flights;
    int stairsLow;
    LabyrinthPlan.Face face;
    House spellTower;
    /** Every door and window, for the mason to dress. */
    final List<CityMason.Hole> holes = new ArrayList<>();

    private record Pillar(double x, double z, int from, double leanX, double leanZ, double r, boolean square) {
        double x(int y) { return x + leanX * (y - from); }
        double z(int y) { return z + leanZ * (y - from); }

        boolean holds(int px, int pz, int y, double more) {
            // against the slanting middle itself: rounded first, whole discs would shift at once and lie on each other like slabs
            double a = px - x(y), b = pz - z(y), q = r + more;
            return square ? Math.abs(a) <= q && Math.abs(b) <= q : a * a + b * b <= q * q + 0.4;
        }
    }
    private final List<Pillar> pillars = new ArrayList<>();

    City(Random rnd) {
        this.rnd = rnd;
        this.map = new CityMap(rnd);
    }

    /** False when the ground came out so that something the city must have has no place; another try is made then. */
    boolean build() {
        if (!map.ring(8) || !squares()) return false;
        pillars();
        if (!outlets()) return false;
        map.cut(STREET, 40, 92, 5400, 7);
        arches();
        if (!works()) return false;
        map.cut(ALLEY, 14, 23, 380, 5);
        for (Pillar p : pillars) for (int x = M; x < E; x++) for (int z = M; z < E; z++)
            if (map.use[at(x, z)] == FREE && p.holds(x, z, map.quarter(x, z).height(), -2)) map.fill(x, z, x, z, WORK, map.quarter(x, z).height());
        lie();
        CityHouses in = new CityHouses(this);
        in.pack();
        ground();
        rock();
        squaresInStone();
        in.raise();
        spell();
        for (Runnable r : later) r.run();
        in.join();
        stand();
        in.open();
        new CityMason(this).dress();
        overhead();
        return true;
    }

    int between(int from, int to) {
        return from + rnd.nextInt(to - from + 1);
    }

    boolean chance(double p) {
        return rnd.nextDouble() < p;
    }

    // ------------------------------------------------------------------------------------------------ the map

    /** The dragon's court, forty by forty, and the great stairs: two flights with a blank block between them. */
    private boolean squares() {
        int[] c = map.middleOf(Quarter.COURT);
        for (int t = 0; t < 200 && court == null; t++) {
            int x = Math.clamp(c[0] - 20 + between(-t / 8, t / 8), M + 52, E - 93), z = Math.clamp(c[1] - 20 + between(-t / 8, t / 8), M + 52, E - 93);
            if (map.free(x - 14, z - 14, x + 53, z + 53)) court = new int[]{x, z, x + 39, z + 39};
        }
        if (court == null) return false;
        map.fill(court[0], court[1], court[2], court[3], STREET, Quarter.COURT.height());
        int best = Integer.MAX_VALUE;
        for (int t = 0; t < 900; t++) {
            int side = rnd.nextInt(4), w = side < 2 ? 38 : 40, d = side < 2 ? 40 : 38;
            int x = between(M + 48, E - 49 - w), z = between(M + 48, E - 49 - d);
            if (!map.free(x - 13, z - 13, x + w + 12, z + d + 12)) continue;
            Frame f = new Frame(s, x, z, x + w - 1, z + d - 1, side);
            int low = map.quarter(f.x(20, 0), f.z(20, 0)).level, high = map.quarter(f.x(20, 37), f.z(20, 37)).level, base = Math.clamp((low + high - 2 + 1) / 2, 0, 2);
            int bad = Math.abs(low - base) + Math.abs(high - base - 2);
            if (bad >= best) continue;
            best = bad;
            flights = f;
            stairs = new int[]{x, z, x + w - 1, z + d - 1};
            stairsLow = Quarter.height(base);
        }
        if (flights == null) return false;
        Frame f = flights;
        int h = stairsLow;
        for (int u = 0; u < 40; u++) for (int v = 0; v < 38; v++) {
            int x = f.x(u, v), z = f.z(u, v);
            boolean flight = u >= 2 && u <= 10 || u >= 23 && u <= 31;
            if (v >= 28) map.fill(x, z, x, z, STREET, h + 12);
            else if (v < 16) {
                if (u >= 34 && v > 5) map.fill(x, z, x, z, WORK, h + 2 * (1 + (u - 34) / 2));
                else map.fill(x, z, x, z, STREET, h);
            }
            else if (flight) {
                map.fill(x, z, x, z, STREET, h + v - 15);
                map.ramp[at(x, z)] = (byte) (f.in() + 1);
            } else map.fill(x, z, x, z, WORK, u >= 34 ? h + 2 * (1 + (u - 34) / 2) : h + 12);
        }
        return true;
    }

    private void pillars() {
        int[] lean = {3, 6, 13, 11, 23, 8, 27, 15, 4, 19, 2};
        for (int i = 0; i < lean.length; i++) {
            double r = i < 3 ? 8 + rnd.nextDouble() * 2 : i < 8 ? 4.5 + rnd.nextDouble() * 2 : 2.5 + rnd.nextDouble();
            for (int t = 0; t < 160; t++) {
                int x = between(M + 6, E - 7), z = between(M + 6, E - 7);
                if (i == 0) {
                    int[] m = map.middleOf(Quarter.FOOT);
                    x = m[0] + between(-8 - t / 5, 8 + t / 5);
                    z = m[1] + between(-8 - t / 5, 8 + t / 5);
                }
                if (!CityMap.inside(x, z)) continue;
                double way = rnd.nextDouble() * Math.PI * 2, k = Math.tan(Math.toRadians(lean[i]));
                int h = map.quarter(x, z).height();
                Pillar p = new Pillar(x, z, h, Math.cos(way) * k, Math.sin(way) * k, r, i > 8);
                double tx = p.x(135), tz = p.z(135);
                if (tx < M || tz < M || tx > E || tz > E) continue;
                boolean apart = pillars.stream().allMatch(o -> Math.hypot(o.x - p.x, o.z - p.z) > (o.r + p.r) * 2.4 + 16);
                if (!apart || !clear(p, h)) continue;
                pillars.add(p);
                for (int y = h - 4; y < Math.max(h + 18, 80); y++) for (int a = -12; a <= 12; a++) for (int b = -12; b <= 12; b++) {
                    int px = (int) Math.round(p.x(y)) + a, pz = (int) Math.round(p.z(y)) + b;
                    if (CityMap.inside(px, pz) && p.holds(px, pz, y, 0)) map.foot[at(px, pz)] = true;
                }
                break;
            }
        }
    }

    private boolean clear(Pillar p, int h) {
        for (int y = h - 4; y < Math.max(h + 18, 80); y += 2) for (int a = -12; a <= 12; a++) for (int b = -12; b <= 12; b++) {
            int x = (int) Math.round(p.x(y)) + a, z = (int) Math.round(p.z(y)) + b;
            if (p.holds(x, z, y, 1) && CityMap.inside(x, z) && map.use[at(x, z)] != FREE) return false;
        }
        return true;
    }

    /** Streets out of the squares, the first ones after the ring. */
    private boolean outlets() {
        int n = 0;
        for (int side = 0; side < 4; side++) if (outlet(new Frame(s, court[0], court[1], court[2], court[3], side), 5, 34)) n++;
        if (n < 3) return false;
        Frame f = flights;
        boolean front = outlet(f, 5, 32), back = outlet(new Frame(s, stairs[0], stairs[1], stairs[2], stairs[3], f.in()), 5, 34);
        if (!front || !back) return false;
        // and one off the upper landing or the lower court to the side
        for (int side : new int[]{f.more(), f.less()}) {
            Frame g = new Frame(s, stairs[0], stairs[1], stairs[2], stairs[3], side);
            boolean flip = g.x(0, 0) != f.x(side == f.more() ? 39 : 0, 0) || g.z(0, 0) != f.z(side == f.more() ? 39 : 0, 0);
            if (chance(0.5)) outlet(g, flip ? 4 : 32, flip ? 5 : 33);
        }
        return true;
    }

    private boolean outlet(Frame f, int from, int to) {
        for (int t = 0; t < 60; t++) {
            int u = between(from, to), v = -between(13, 34), jog = chance(0.3) ? 0 : (chance(0.5) ? 1 : -1) * between(8, 16);
            int x = f.x(u, v), z = f.z(u, v);
            if (CityMap.inside(x, z) && map.lay(x, z, f.side() < 2, 8, STREET, jog, map.quarter(x, z).height(), 7)) return true;
        }
        return false;
    }

    private record Arch(CityMap.Lane lane, int at, int thick) {}
    private final List<Arch> arches = new ArrayList<>();

    /** Great arches over the streets, their piers standing among the houses at both sides. */
    private void arches() {
        List<CityMap.Lane> lanes = new ArrayList<>(map.lanes);
        java.util.Collections.shuffle(lanes, rnd);
        int most = between(6, 9);
        for (CityMap.Lane l : lanes) {
            if (arches.size() >= most) break;
            int two = l.to() - l.from() > 26 && chance(0.4) ? 2 : 1, first = l.from() + 5 + rnd.nextInt(Math.max(1, l.to() - l.from() - 9 - (two - 1) * 8));
            for (int k = 0; k < two; k++) {
                int a = first + k * 8, lo = (l.wide() - 1) / 2, hi = l.wide() - 1 - lo;
                boolean ok = a + 1 <= l.to() - 2;
                for (int b = a; b <= a + 1 && ok; b++) for (int o = -lo - 3; o <= hi + 3 && ok; o++) {
                    int x = l.alongX() ? b : l.at() + o, z = l.alongX() ? l.at() + o : b;
                    if (!CityMap.inside(x, z)) ok = false;
                    else if (o >= -lo && o <= hi) ok = map.use[at(x, z)] == STREET && map.flat(x, z) && map.top[at(x, z)] == l.h();
                    else ok = map.use[at(x, z)] == FREE;
                }
                if (!ok) continue;
                for (int b = a; b <= a + 1; b++) for (int o = -lo - 3; o <= hi + 3; o++) {
                    int x = l.alongX() ? b : l.at() + o, z = l.alongX() ? l.at() + o : b;
                    if (map.use[at(x, z)] == FREE) map.fill(x, z, x, z, WORK, l.h());
                }
                arches.add(new Arch(l, a, 2));
            }
        }
    }

    /** A free plot whose {@code side} lies on level street, the one that suits best of many tried. */
    private Frame plot(int wide, int deep, java.util.function.ToDoubleFunction<int[]> suits) {
        Frame best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (int t = 0; t < 9000; t++) {
            int side = rnd.nextInt(4), w = side < 2 ? deep : wide, d = side < 2 ? wide : deep;
            int x = between(M, E - w), z = between(M, E - d);
            Frame f = new Frame(s, x, z, x + w - 1, z + d - 1, side);
            int ox = f.x(wide / 2, -1), oz = f.z(wide / 2, -1);
            if (!map.flat(ox, oz) || map.use[at(ox, oz)] != STREET || !map.free(x, z, x + w - 1, z + d - 1)) continue;
            boolean ok = true;
            for (int u = 1; u < wide - 1 && ok; u++) {
                int px = f.x(u, -1), pz = f.z(u, -1);
                ok = map.flat(px, pz) && map.top[at(px, pz)] == map.top[at(ox, oz)];
            }
            for (int px = x; px < x + w && ok; px++) for (int pz = z; pz < z + d && ok; pz++) ok = !map.foot[at(px, pz)];
            if (!ok) continue;
            double how = suits.applyAsDouble(new int[]{x + w / 2, z + d / 2, side}) + rnd.nextDouble() * 12;
            if (how > most) { most = how; best = f; }
        }
        return best;
    }

    /** How much of the view of a place, from where it is looked at, the pillars take. The plot's middle and its side. */
    private double hidden(int[] p) {
        double bad = 0;
        for (int far = 12; far <= 44; far += 8) for (Pillar o : pillars)
            if (Math.hypot(o.x(80) - p[0] - DX[p[2]] * far, o.z(80) - p[1] - DZ[p[2]] * far) < o.r + 9) bad += 14;
        return bad;
    }

    /** Whether a pillar comes near the spell's tower, or the space before its face, at any height. */
    private boolean leans(int[] p) {
        for (Pillar o : pillars) for (int y = 36; y < 104; y++)
            if (Math.abs(o.x(y) - p[0] - DX[p[2]] * 3) < o.r + 14 && Math.abs(o.z(y) - p[1] - DZ[p[2]] * 3) < o.r + 14) return true;
        return false;
    }

    private int street(Frame f) {
        return map.top[at(f.x(f.wide() / 2, -1), f.z(f.wide() / 2, -1))];
    }

    private double off(int[] p, int[] rect) {
        return Math.hypot(p[0] - (rect[0] + rect[2]) / 2.0, p[1] - (rect[1] + rect[3]) / 2.0);
    }

    private final List<Runnable> later = new ArrayList<>();

    private House tower(Frame f, int h, int storeys, String wall) {
        House t = new House(f.x0(), f.z0(), f.x1(), f.z1(), House.TOWER, map.quarter(f.x0(), f.z0()));
        t.floor = street(f);
        t.roof = t.floor + h;
        t.storeys = storeys;
        t.open = t.hatch = true;
        t.wall = wall;
        t.topped = true;
        houses.add(t);
        map.fill(t.x0, t.z0, t.x1, t.z1, WORK, t.floor);
        for (int x = t.x0; x <= t.x1; x++) for (int z = t.z0; z <= t.z1; z++) map.house[at(x, z)] = houses.size();
        return t;
    }

    /** The spell's tower, two or three halls with open roofs and four or five towers, no two alike. */
    private boolean works() {
        Frame f = plot(17, 13, p -> Math.min(90, off(p, court)) - 0.3 * Math.max(0, Math.max(Math.abs(p[0] - N / 2), Math.abs(p[1] - N / 2)) - 80) - hidden(p) - (leans(p) ? 1000 : 0));
        if (f == null || leans(new int[]{(f.x0() + f.x1()) / 2, (f.z0() + f.z1()) / 2, f.side()})) return false;
        spellTower = tower(f, 45, 9, "cyan_terracotta");
        spellFrame = f;
        for (int k = 0; k < 2; k++) {
            Frame g = plot(27, 17, p -> (map.quarter(p[0], p[1]) == Quarter.HALLS ? 60 : 0) + halls.stream().mapToDouble(h -> Math.min(80, off(p, h))).min().orElse(0));
            if (g == null) g = plot(19, 13, p -> 0);
            if (g != null) hall(g);
        }
        // towers stand far apart, and rather near the walls
        List<int[]> stand = new ArrayList<>(List.of(new int[]{f.x0(), f.z0(), f.x1(), f.z1()}));
        for (int kind = 0; kind < 5; kind++) {
            int w = kind == 0 ? 17 : kind == 1 ? 13 : kind == 2 ? 11 : 9, d = kind == 0 ? 8 : kind == 1 ? 13 : kind == 2 ? 11 : 9;
            Frame g = plot(w, d, p -> stand.stream().mapToDouble(o -> Math.min(95, off(p, o))).min().orElse(0) + 0.25 * Math.max(Math.abs(p[0] - N / 2), Math.abs(p[1] - N / 2)));
            if (g == null) continue;
            stand.add(new int[]{g.x0(), g.z0(), g.x1(), g.z1()});
            Quarter q = map.quarter(g.x0(), g.z0());
            int h = street(g);
            if (kind == 0) {
                // twins with a bridge between them
                Frame a = part(g, 0, 0, 6, 7), b = part(g, 10, 0, 16, 7);
                House one = tower(a, 35, 7, q.wall), two = tower(b, 30, 6, q.wall);
                map.fill(Math.min(g.x(7, 0), g.x(9, 7)), Math.min(g.z(7, 0), g.z(9, 7)), Math.max(g.x(7, 0), g.x(9, 7)), Math.max(g.z(7, 0), g.z(9, 7)), YARD, h);
                later.add(() -> {
                    for (int y : new int[]{h + 15, h + 25}) {
                        g.box(6, y - 1, 3, 10, y - 1, 4, of("smooth_stone"));
                        g.box(6, y, 3, 10, y + 1, 4, AIR);
                        for (int u = 5; u <= 11; u++) for (int v = 3; v <= 4; v++) s.keep(g.x(u, v), y, g.z(u, v));
                    }
                });
            } else if (kind == 1) {
                House low = tower(g, 15, 3, q.wall);
                House mid = nested(low, 2, 12, 2), high = nested(mid, 2, 9, 2);
            } else if (kind == 2) {
                House t = tower(g, 39, 7, q.other);
                t.hatch = false;
                // broken off at a slant
                later.add(() -> {
                    int salt = rnd.nextInt(1 << 20);
                    int[][] cut = new int[11][11];
                    for (int u = 0; u < 11; u++) for (int v = 0; v < 11; v++) cut[u][v] = h + 24 + (int) (u * 0.9 + noise(salt, u / 3.4, v / 3.4) * 7);
                    for (int u = 0; u < 11; u++) for (int v = 0; v < 11; v++) {
                        // nothing stands up alone: no higher than the second highest beside it
                        int one = 0, two = 0;
                        for (int side = 0; side < 4; side++) {
                            int a = u + DX[side], b = v + DZ[side], c = a < 0 || b < 0 || a > 10 || b > 10 || a > 0 && b > 0 && a < 10 && b < 10 ? 0 : cut[a][b];
                            if (c > one) { two = one; one = c; } else two = Math.max(two, c);
                        }
                        boolean wall = u == 0 || v == 0 || u == 10 || v == 10;
                        for (int y = wall ? Math.min(cut[u][v], Math.max(two, h + 24)) : cut[u][v]; y <= t.roof + 4; y++) g.set(u, y, v, AIR);
                    }
                    // some of it lies on the floors it fell on
                    for (int k = 0; k < 14; k++) {
                        int u = 1 + rnd.nextInt(9), v = 1 + rnd.nextInt(9), y = h + 38;
                        while (y > h + 12 && g.spare(u, y - 1, v)) y--;
                        if (y > h + 12 && g.spare(u, y, v) && g.solid(u, y - 1, v)) g.set(u, y, v, k % 3 == 0 ? of(t.wall) : CityBlocks.slab("smooth_stone", false));
                    }
                });
            } else {
                House t = tower(g, kind == 3 ? 42 : 31, kind == 3 ? 8 : 6, kind == 3 ? q.wall : q.other);
                if (kind == 4) later.add(() -> gallery(t));
            }
        }
        return true;
    }

    private static Frame part(Frame g, int u0, int v0, int u1, int v1) {
        int xa = g.x(u0, v0), xb = g.x(u1, v1), za = g.z(u0, v0), zb = g.z(u1, v1);
        return new Frame(g.s(), Math.min(xa, xb), Math.min(za, zb), Math.max(xa, xb), Math.max(za, zb), g.side());
    }

    /** A smaller box standing on the roof of another, entered from that roof. */
    private House nested(House on, int in, int h, int storeys) {
        House t = new House(on.x0 + in, on.z0 + in, on.x1 - in, on.z1 - in, House.TOWER, on.quarter);
        t.floor = on.roof;
        t.roof = t.floor + h;
        t.storeys = storeys;
        t.open = t.hatch = true;
        t.topped = true;
        t.wall = on.wall;
        houses.add(t);
        later.add(() -> {
            int z = (t.z0 + t.z1) / 2;
            for (int x : new int[]{t.x0, t.x1}) {
                int in_ = x == t.x0 ? 1 : -1;
                if (!s.air(x + in_, t.floor, z) || s.kept(x + in_, t.floor + 1, z) && !s.air(x + in_, t.floor + 1, z)) continue;
                s.box(x, t.floor, z, x, t.floor + 1, z, AIR);
                s.keep(x, t.floor, z);
                s.keep(x + in_, t.floor, z);
                s.keep(x - in_, t.floor, z);
            }
        });
        return t;
    }

    /** A ledge round a tower's upper floor, with a door to it. */
    private void gallery(House t) {
        int y = t.storey(t.storeys - 1);
        for (int x = t.x0 - 2; x <= t.x1 + 2; x++) for (int z = t.z0 - 2; z <= t.z1 + 2; z++) {
            if (t.holds(x, z)) continue;
            if (s.air(x, y - 1, z)) s.set(x, y - 1, z, of("smooth_stone"));
        }
        int z = (t.z0 + t.z1) / 2;
        s.box(t.x0, y, z, t.x0, y + 2, z, AIR);
        s.box(t.x1, y, z, t.x1, y + 2, z, AIR);
        for (int x : new int[]{t.x0 - 1, t.x0, t.x0 + 1, t.x1 - 1, t.x1, t.x1 + 1}) s.keep(x, y, z);
    }

    Frame spellFrame;

    /** The blank face high on the spell's tower, a ledge before it and a door to the ledge at both its ends. */
    private void spell() {
        Frame f = spellFrame;
        int y = spellTower.storey(5);
        f.box(2, y, 0, 14, y + 12, 0, CityBlocks.SPELL_FACE);
        f.box(0, y - 1, -3, 16, y - 1, -1, of("smooth_stone"));
        for (int u : new int[]{1, 5, 11, 15}) for (int v = -2; v <= -1; v++) f.set(u, y - 2, v, CityBlocks.corbel("stone", f.in()));
        for (int u : new int[]{1, 15}) {
            f.box(u, y, 0, u, y + 2, 0, AIR);
            for (int v = -1; v <= 1; v++) s.keep(f.x(u, v), y, f.z(u, v));
        }
        // it lies two steps deep in a carved frame that stands out over the ledge
        short stone = of("stone_bricks"), carved = of("chiseled_stone_bricks"), smooth = of("andesite");
        for (int u : new int[]{0, 16}) {
            f.box(u, y, -2, u, y + 14, -1, stone);
            for (int v = -2; v <= -1; v++) for (int k : new int[]{0, 6, 12}) f.set(u, y + k, v, k == 0 ? smooth : carved);
        }
        for (int u : new int[]{1, 15}) for (int k = 3; k <= 12; k++) f.set(u, y + k, -1, k % 4 == 0 ? smooth : of("cracked_stone_bricks"));
        f.box(1, y + 13, -1, 15, y + 13, -1, stone);
        for (int u = 0; u <= 16; u++) {
            f.set(u, y + 14, -2, u % 4 == 0 ? carved : smooth);
            f.set(u, y + 14, -1, smooth);
            f.set(u, y + 15, -2, CityBlocks.stair("stone_brick", f.in()));
            f.set(u, y + 15, -1, stone);
            if (u % 2 == 1) f.set(u, y + 13, -2, CityBlocks.corbel("stone_brick", f.in()));
            // a blind arch over it takes the weight
            int top = (int) Math.round(4.2 * Math.sqrt(1 - (u - 8) * (u - 8) / 72.0)), next = (int) Math.round(4.2 * Math.sqrt(Math.max(0, 1 - (Math.abs(u - 8) + 1) * (Math.abs(u - 8) + 1) / 72.0)));
            for (int k = Math.min(top, next + 1); k <= top; k++) f.set(u, y + 15 + k, -1, u == 8 ? carved : stone);
        }
        face = new LabyrinthPlan.Face(f.x(8, 0), y + 6, f.z(8, 0), f.side(), 13, 13);
    }

    /** A hall with rows of arches and no roof left but its beams. */
    private void hall(Frame f) {
        int w = f.wide(), d = f.deep(), h = street(f);
        halls.add(new int[]{f.x0(), f.z0(), f.x1(), f.z1()});
        map.fill(f.x0(), f.z0(), f.x1(), f.z1(), WORK, h);
        for (int u = 2; u < w - 2; u++) for (int v = 2; v < d - 2; v++) map.fill(f.x(u, v), f.z(u, v), f.x(u, v), f.z(u, v), YARD, h);
        String wall = map.quarter(f.x0(), f.z0()).wall;
        later.add(() -> {
            short b = of(wall), pale = of("smooth_stone");
            f.box(0, h, 0, w - 1, h + 14, 1, b);
            f.box(0, h, d - 2, w - 1, h + 14, d - 1, b);
            f.box(0, h, 0, 1, h + 14, d - 1, b);
            f.box(w - 2, h, 0, w - 1, h + 14, d - 1, b);
            f.box(0, h + 14, 0, w - 1, h + 14, 1, pale);
            f.box(0, h + 14, d - 2, w - 1, h + 14, d - 1, pale);
            f.box(0, h + 14, 0, 1, h + 14, d - 1, pale);
            f.box(w - 2, h + 14, 0, w - 1, h + 14, d - 1, pale);
            for (int u = 3; u + 5 <= w - 2; u += 7) {
                f.arch(u, h, 5, 10, 0, 1, AIR);
                f.arch(u, h + 4, 5, 8, d - 2, d - 1, AIR);
                for (int v = -1; v <= 2; v++) s.keep(f.x(u + 2, v), h, f.z(u + 2, v));
            }
            // ledges along the back, each a seat for giants
            for (int k = 0; k < 3; k++) {
                f.box(2, h, d - 3 - k * 2 - 1, w - 3, h + 2 - k, d - 3 - k * 2, b);
                f.box(2, h + 2 - k, d - 3 - k * 2 - 1, w - 3, h + 2 - k, d - 3 - k * 2, pale);
            }
            for (int u = 6 + rnd.nextInt(3); u < w - 4; u += 8) f.box(u, h + 12, 2, u + 1, h + 13, d - 3, b);
            for (int k = 0; k < 9; k++) f.box(2 + k, h + 4 + k, d / 2, 3 + k, h + 5 + k, d / 2 + 1, b);
        });
    }

    /** Heights for whatever is not a way: that of the nearest one. */
    private void lie() {
        int[] queue = new int[N * N];
        int head = 0, tail = 0;
        boolean[] seen = new boolean[N * N];
        for (int i = 0; i < N * N; i++) if (map.use[i] != FREE && map.use[i] != ROCK) { queue[tail++] = i; seen[i] = true; }
        while (head < tail) {
            int i = queue[head++], x = i / N, z = i % N;
            for (int d = 0; d < 4; d++) {
                int a = x + DX[d], b = z + DZ[d];
                if (!CityMap.inside(a, b) || seen[at(a, b)]) continue;
                seen[at(a, b)] = true;
                map.top[at(a, b)] = map.top[i];
                queue[tail++] = at(a, b);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ in stone

    /** The ground of every column, paved. */
    private void ground() {
        short deep = of("deepslate");
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            int i = at(x, z), t = map.top[i];
            // the great stairs are of one stone, whatever quarters they reach into
            boolean great = x >= stairs[0] && x <= stairs[2] && z >= stairs[1] && z <= stairs[3];
            short under = of(great ? stairStone() : Quarter.TERRACE);
            s.box(x, CityStone.Y0, z, x, 27, z, CityBlocks.DEEP_ROCK);
            for (int y = 28; y < t; y++) s.set(x, y, z, y < Quarter.SUNKEN.height() - 1 ? deep : under);
            byte u = map.use[i];
            if (map.ramp[i] != 0) s.set(x, t - 1, z, CityBlocks.stair(Quarter.STAIR, map.ramp[i] - 1));
            else if (u == STREET || u == ALLEY || u == YARD) s.set(x, t - 1, z, of(Quarter.STREET));
            else if (u == FILL || u == WORK) s.set(x, t - 1, z, of(Quarter.RIM));
        }
    }

    /** The wall of the quarter they climb to; the darkest stone is black in a face this great, and gives way to the terrace's. */
    private String stairStone() {
        String wall = map.quarter(flights.x(17, 33), flights.z(17, 33)).wall;
        return wall.equals("gray_concrete") ? Quarter.TERRACE : wall;
    }

    static double noise(int salt, double x, double z) {
        int a = (int) Math.floor(x), b = (int) Math.floor(z);
        double u = x - a, v = z - b;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return (dot(salt, a, b) * (1 - u) + dot(salt, a + 1, b) * u) * (1 - v) + (dot(salt, a, b + 1) * (1 - u) + dot(salt, a + 1, b + 1) * u) * v;
    }

    static double dot(int salt, int a, int b) {
        long h = (salt * 31L + a) * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 29) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 32) & 0xFFFF) / 65535.0;
    }

    private int[] sky;

    /** The rock overhead and all round, and the gates through it. */
    private void rock() {
        int salt = rnd.nextInt(1 << 20);
        sky = new int[N * N];
        for (int x = 0; x < N; x++) for (int z = 0; z < N; z++) {
            boolean in = CityMap.inside(x, z);
            int y = 128 + (int) (noise(salt, x / 46.0, z / 46.0) * 12 + noise(salt + 1, x / 17.0, z / 17.0) * 4 + noise(salt + 3, x / 5.0, z / 5.0) * 4);
            sky[at(x, z)] = y;
            // the walls draw back in great panels high up
            int near = Math.min(Math.min(x, z), Math.min(N - 1 - x, N - 1 - z)), along = Math.abs(x - N / 2) > Math.abs(z - N / 2) ? z : x;
            for (int k = CityStone.Y0; k < CityStone.Y1; k++) {
                if (in) { if (k >= y) s.set(x, k, z, CityBlocks.VAULT); continue; }
                boolean back = k > 84 && k < y && near >= M - (int) (dot(salt + 2, along / 19, (k + along / 19 * 7) / 23) * 4);
                s.set(x, k, z, back ? AIR : k < 40 ? CityBlocks.DEEP_ROCK : CityBlocks.ROCK);
            }
            if (!in) for (int k = y; k < CityStone.Y1; k++) if (near >= M - 4) s.set(x, k, z, CityBlocks.VAULT);
        }
        int[] h = {map.gateHeightWE, map.gateHeightWE, map.gateHeightNS, map.gateHeightNS};
        for (int side = 0; side < 4; side++) {
            int g = side < 2 ? map.gateZ : map.gateX;
            // the west wall opens to the east
            Frame f = side == 0 ? new Frame(s, 3, g - 5, M - 1, g + 5, 0) : side == 1 ? new Frame(s, E, g - 5, N - 4, g + 5, 1)
                    : side == 2 ? new Frame(s, g - 5, 3, g + 5, M - 1, 2) : new Frame(s, g - 5, E, g + 5, N - 4, 3);
            f.arch(0, h[side], 11, 20, 0, 12, AIR);
            gates.add(new LabyrinthPlan.Gate(f.x(5, 0), h[side], f.z(5, 0), side, 11, 20, side ^ 1));
        }
    }

    private void squaresInStone() {
        Frame f = flights;
        int h = stairsLow;
        short b = of(stairStone()), pale = of("smooth_stone");
        f.box(11, h, 16, 22, h + 10, 27, b);
        f.box(11, h + 11, 16, 22, h + 11, 27, pale);
        f.box(0, h, 16, 1, h + 10, 27, b);
        // the wall of arches over the ledges; the rest of the landing stays free for the street that may come in there
        f.box(36, h, 8, 37, h + 21, 28, b);
        f.box(36, h + 21, 8, 37, h + 21, 28, pale);
        Frame side = new Frame(s, Math.min(f.x(36, 8), f.x(37, 28)), Math.min(f.z(36, 8), f.z(37, 28)), Math.max(f.x(36, 8), f.x(37, 28)), Math.max(f.z(36, 8), f.z(37, 28)), f.less());
        for (int u = 2; u + 5 <= 22; u += 7) side.arch(u, h + 12, 4, 8, 0, 1, AIR);
        // a beam from it over the stairs
        f.box(12, h + 19, 28, 36, h + 20, 29, b);
        f.box(12, h + 12, 28, 13, h + 20, 29, b);
        // stubs of walls about the court's corners, clear of every way in
        for (int t = 0; t < 400; t++) {
            int x = between(court[0], court[2]), z = between(court[1], court[3]), n = between(2, 6), high = between(1, 5), d = rnd.nextInt(2) * 2;
            int ex = x + DX[d] * n, ez = z + DZ[d] * n;
            if (ex > court[2] || ez > court[3]) continue;
            boolean ok = true;
            for (int k = 0; k <= n && ok; k++) {
                int px = x + DX[d] * k, pz = z + DZ[d] * k;
                ok = Math.max(Math.abs(px - (court[0] + court[2]) / 2), Math.abs(pz - (court[1] + court[3]) / 2)) > 15;
                for (int a = -7; a <= 7 && ok; a++) for (int c = -7; c <= 7 && ok; c++) {
                    int ox = px + a, oz = pz + c;
                    boolean outside = ox < court[0] || oz < court[1] || ox > court[2] || oz > court[3];
                    ok = !(outside && map.use[at(ox, oz)] == STREET) && s.get(ox, Quarter.COURT.height(), oz) != of(Quarter.COURT.wall) | outside;
                }
            }
            if (!ok) continue;
            for (int k = 0; k <= n; k++) for (int y = 0; y < high - (k * high / (n + 2)); y++) s.set(x + DX[d] * k, Quarter.COURT.height() + y, z + DZ[d] * k, of(Quarter.COURT.wall));
        }
        for (Arch a : arches) {
            CityMap.Lane l = a.lane;
            int lo = (l.wide() - 1) / 2, hi = l.wide() - 1 - lo;
            int c0 = l.at() - lo - 3, c1 = l.at() + hi + 3;
            Frame g = l.alongX() ? new Frame(s, a.at, c0, a.at + 1, c1, 1) : new Frame(s, c0, a.at, c1, a.at + 1, 3);
            short brace = of(map.quarter(g.x0(), g.z0()).wall);
            g.box(0, l.h(), 0, g.wide() - 1, l.h() + 16, 1, brace);
            g.box(0, l.h() + 16, 0, g.wide() - 1, l.h() + 16, 1, pale);
            g.arch(3, l.h(), l.wide(), 14, 0, 1, AIR);
        }
    }

    /** The pillars, through whatever stands in their way. */
    private void stand() {
        short plain = of("stone"), pale = of("andesite"), dark = of("tuff");
        int salt = 7;
        for (Pillar p : pillars) for (int y = Math.max(28, p.from - 8); y < CityStone.Y1; y++) {
            int cx = (int) Math.round(p.x(y)), cz = (int) Math.round(p.z(y)), r = (int) Math.ceil(p.r) + 1;
            for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++)
                if (CityMap.inside(x, z) && p.holds(x, z, y, 0) && y < sky[at(x, z)]) {
                    short b = plain;
                    // one stone from foot to vault, for the haze to fade; water has drawn long streaks down it
                    if (!p.holds(x, z, y, -1.5)) {
                        double round = Math.atan2(z - p.z(y), x - p.x(y)) * p.r / 1.7, streak = noise(salt + (int) p.x, round, y / 26.0);
                        if (streak > 0.72) b = dark;
                        else if (streak < 0.3) b = pale;
                    }
                    s.set(x, y, z, b);
                }
        }
    }

    /** Cracks in the rock overhead that the pale light falls through, and where it comes down. */
    private void overhead() {
        List<int[]> feet = new ArrayList<>();
        feet.add(new int[]{(court[0] + court[2]) / 2 + between(-6, 6), (court[1] + court[3]) / 2 + between(-6, 6)});
        feet.add(new int[]{flights.x(27, 22), flights.z(27, 22)});
        feet.add(new int[]{spellFrame.x(8, -6), spellFrame.z(8, -6)});
        int most = between(12, 14);
        for (int t = 0; t < 300 && feet.size() < most; t++) {
            int x = between(M + 14, E - 15), z = between(M + 14, E - 15);
            if (feet.stream().allMatch(f -> Math.hypot(f[0] - x, f[1] - z) > 42)) feet.add(new int[]{x, z});
        }
        // the light falls the same way everywhere, give or take
        double main = rnd.nextDouble() * Math.PI * 2;
        for (int[] f : feet) {
            double way = main + rnd.nextGaussian() * 0.35, k = Math.tan(Math.toRadians(between(9, 23)));
            int y = 40;
            for (int q = 120; q > 30; q--) if (!s.air(Math.clamp(f[0], M, E - 1), q, Math.clamp(f[1], M, E - 1))) { y = q + 1; break; }
            int tx = (int) Math.clamp(f[0] + Math.cos(way) * k * (138 - y), M + 8, E - 9), tz = (int) Math.clamp(f[1] + Math.sin(way) * k * (138 - y), M + 8, E - 9);
            int top = sky[at(tx, tz)], long_ = between(5, 9);
            boolean alongX = rnd.nextBoolean();
            for (int a = -long_; a <= long_; a++) {
                int bend = (int) Math.round(Math.sin(a * 0.45 + f[0]) * 1.6), half = Math.abs(a) > long_ - 2 ? 0 : Math.abs(a) > long_ / 2 ? 1 : 2;
                for (int b = -half; b <= half; b++) {
                    int x = tx + (alongX ? a : b + bend), z = tz + (alongX ? b + bend : a);
                    if (!CityMap.inside(x, z)) continue;
                    for (int q = sky[at(x, z)] - 1; q < Math.min(top + 6, 157); q++) s.set(x, q, z, AIR);
                    s.set(x, Math.min(top + 6, 157), z, CityBlocks.GLEAM);
                }
            }
            shafts.add(new LabyrinthPlan.Shaft(f[0] + 0.5f, y, f[1] + 0.5f, tx + 0.5f, top + 5, tz + 0.5f, between(6, 11), 2.5f + rnd.nextFloat(), 0.6f + rnd.nextFloat() * 0.4f));
        }
    }

}
