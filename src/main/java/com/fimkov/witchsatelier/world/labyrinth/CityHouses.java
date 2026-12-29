package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.world.labyrinth.CityBlocks.Kind;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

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
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.STREET;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.WORK;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.YARD;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.at;

/** The houses: packed into the ground between the ways, raised, joined over roofs and under streets, and opened with doors and windows. */
final class CityHouses {
    private final City city;
    private final CityMap map;
    private final CityStone s;
    private final Random rnd;
    /** Two houses with a door between them. */
    private final List<House[]> links = new ArrayList<>();
    /** Steps up a house's own outer wall: x, z, direction, the steps' number, and the height they start from. */
    private final List<int[]> outer = new ArrayList<>();

    CityHouses(City city) {
        this.city = city;
        this.map = city.map;
        this.s = city.s;
        this.rnd = city.rnd;
    }

    // ------------------------------------------------------------------------------------------------ on the map

    void pack() {
        boolean[] seen = new boolean[N * N];
        int[] queue = new int[N * N];
        for (int i = 0; i < N * N; i++) {
            if (map.use[i] != FREE || seen[i]) continue;
            int head = 0, tail = 0, x0 = N, z0 = N, x1 = 0, z1 = 0;
            queue[tail++] = i;
            seen[i] = true;
            while (head < tail) {
                int p = queue[head++], x = p / N, z = p % N;
                x0 = Math.min(x0, x); x1 = Math.max(x1, x); z0 = Math.min(z0, z); z1 = Math.max(z1, z);
                for (int d = 0; d < 4; d++) {
                    int q = at(x + DX[d], z + DZ[d]);
                    if (map.use[q] == FREE && !seen[q]) { seen[q] = true; queue[tail++] = q; }
                }
            }
            for (int[] r; (r = map.largest(x0, z0, x1, z1, 5, null)) != null; ) settle(r);
        }
        inner();
        rest();
    }

    /** How the flat ground beside a rectangle lies: heights, and how many cells touch it there. */
    private TreeMap<Integer, Integer> beside(int x0, int z0, int x1, int z1) {
        TreeMap<Integer, Integer> out = new TreeMap<>();
        for (int x = x0; x <= x1; x++) for (int z : new int[]{z0 - 1, z1 + 1}) if (map.flat(x, z)) out.merge(map.top[at(x, z)], 1, Integer::sum);
        for (int z = z0; z <= z1; z++) for (int x : new int[]{x0 - 1, x1 + 1}) if (map.flat(x, z)) out.merge(map.top[at(x, z)], 1, Integer::sum);
        return out;
    }

    private int touching(int x0, int z0, int x1, int z1, byte what) {
        int n = 0;
        for (int x = x0; x <= x1; x++) for (int z : new int[]{z0 - 1, z1 + 1}) if (map.use[at(x, z)] == what) n++;
        for (int z = z0; z <= z1; z++) for (int x : new int[]{x0 - 1, x1 + 1}) if (map.use[at(x, z)] == what) n++;
        return n;
    }

    /** Puts one house, or a small yard, into a free rectangle. */
    private void settle(int[] r) {
        int w = r[2] - r[0] + 1, d = r[3] - r[1] + 1;
        Quarter q = map.quarter((r[0] + r[2]) / 2, (r[1] + r[3]) / 2);
        int type = 0, roll = rnd.nextInt(100);
        while (type < 4 && roll >= q.share[type]) roll -= q.share[type++];
        boolean street = touching(r[0], r[1], r[2], r[3], STREET) > 4;
        // the dragon wades among low houses: those along the streets are mostly so
        if (street && (type == House.COMMON || type == House.SLIM) && city.chance(0.45)) type = House.LOW;
        int a, b;
        switch (type) {
            case House.BAR -> { a = city.between(14, 24); b = city.between(6, 8); }
            case House.COMMON -> { a = city.between(7, 11); b = city.between(7, 11); }
            case House.SLIM -> { a = city.between(5, 7); b = city.between(5, 6); }
            case House.BLOCK -> { a = city.between(9, 14); b = city.between(9, 14); }
            default -> { a = city.between(6, 10); b = city.between(6, 10); }
        }
        if (w >= d != a >= b) { int t = a; a = b; b = t; }
        // what would be left too narrow for another house is taken in, or left for the walls to fill
        a = w - a < 5 && (w <= a + 2 || city.chance(0.6)) ? w : Math.min(a, w);
        b = d - b < 5 && (d <= b + 2 || city.chance(0.6)) ? d : Math.min(b, d);
        a = Math.min(a, type == House.BAR ? 26 : 15);
        b = Math.min(b, type == House.BAR ? 26 : 15);
        int best = -1, x0 = 0, z0 = 0;
        for (int c = 0; c < 4; c++) {
            int x = c % 2 == 0 ? r[0] : r[2] - a + 1, z = c < 2 ? r[1] : r[3] - b + 1;
            int n = beside(x, z, x + a - 1, z + b - 1).values().stream().max(Integer::compare).orElse(0) * 4 + rnd.nextInt(8);
            if (n > best) { best = n; x0 = x; z0 = z; }
        }
        // fronts do not stand in one line
        if (a >= 7 && city.chance(0.3)) { a--; if (city.chance(0.5)) x0++; }
        if (b >= 7 && city.chance(0.3)) { b--; if (city.chance(0.5)) z0++; }
        int x1 = x0 + a - 1, z1 = z0 + b - 1;
        TreeMap<Integer, Integer> ground = beside(x0, z0, x1, z1);
        int floor = map.top[at((x0 + x1) / 2, (z0 + z1) / 2)], most = 0;
        for (Map.Entry<Integer, Integer> e : ground.entrySet()) if (e.getValue() > most) { most = e.getValue(); floor = e.getKey(); }
        if (most >= 3 && a <= 10 && b <= 10 && city.chance(0.07)) {
            map.fill(x0, z0, x1, z1, YARD, floor);
            return;
        }
        House h = new House(x0, z0, x1, z1, type, q);
        h.floor = floor;
        h.open = most >= 2 && city.chance(0.82);
        h.wall = city.chance(0.2) ? q.other : q.wall;
        int high = switch (type) {
            case House.LOW -> city.between(4, 6);
            case House.BAR -> city.between(5, 6);
            case House.COMMON -> city.between(8, 12);
            case House.SLIM -> city.between(9, 15);
            default -> city.between(16, 27);
        };
        // no two neighbours' roofs in one line
        for (int t = 0; t < 8; t++) {
            boolean clash = false;
            for (int n : neighbours(h)) clash |= Math.abs(city.houses.get(n).roof - floor - high) < 2;
            if (!clash) break;
            high += t % 2 == 0 ? t + 1 : -t - 1;
            if (high < 4) high += 6;
        }
        h.roof = floor + high;
        h.storeys = Math.max(1, Math.round(high / 5.2f));
        steps(h, ground);
        city.houses.add(h);
        map.fill(x0, z0, x1, z1, HOUSE, floor);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) map.house[at(x, z)] = city.houses.size();
    }

    private List<Integer> neighbours(House h) {
        List<Integer> out = new ArrayList<>();
        for (int x = h.x0 - 1; x <= h.x1 + 1; x++) for (int z = h.z0 - 1; z <= h.z1 + 1; z++) {
            boolean ex = x < h.x0 || x > h.x1, ez = z < h.z0 || z > h.z1;
            if (ex == ez) continue;
            int n = map.house[at(x, z)] - 1;
            if (n >= 0 && !out.contains(n)) out.add(n);
        }
        return out;
    }

    /** One house in four has steps from the ground to its roof along an outer wall; the house itself is that much narrower. */
    private void steps(House h, Map<Integer, Integer> ground) {
        int high = h.roof - h.floor;
        if (ground.isEmpty() || high > 13 || !city.chance(0.42)) return;
        for (int t = 0; t < 12; t++) {
            int dir = rnd.nextInt(4), n = dir < 2 ? h.wide() : h.deep(), across = dir < 2 ? h.deep() : h.wide();
            if (n < high + 1 || across < 6) continue;
            boolean low = rnd.nextBoolean();
            int x = dir == 0 ? h.x0 : dir == 1 ? h.x1 : low ? h.x0 : h.x1, z = dir == 2 ? h.z0 : dir == 3 ? h.z1 : low ? h.z0 : h.z1;
            int px = x - DX[dir], pz = z - DZ[dir];
            if (!map.flat(px, pz) || map.top[at(px, pz)] != h.floor) continue;
            outer.add(new int[]{x, z, dir, high, h.floor, n, city.houses.size()});
            if (dir < 2) { if (low) h.z0++; else h.z1--; }
            else { if (low) h.x0++; else h.x1--; }
            return;
        }
    }

    /** Houses no way leads to are entered from a neighbour, or stand shut. */
    private void inner() {
        for (int round = 0; round < 2; round++) for (House h : city.houses) {
            if (h.open || h.type == House.TOWER || !beside(h.x0, h.z0, h.x1, h.z1).isEmpty()) continue;
            for (int n : neighbours(h)) {
                House o = city.houses.get(n);
                if (!o.open || o.type == House.TOWER) continue;
                int high = h.roof - h.floor;
                h.floor = o.floor;
                h.roof = h.floor + high;
                h.open = true;
                links.add(new House[]{h, o});
                for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) map.top[at(x, z)] = h.floor;
                break;
            }
        }
        for (int i = 0; i < city.houses.size(); i++) for (int n : neighbours(city.houses.get(i))) {
            House h = city.houses.get(i), o = city.houses.get(n);
            if (n > i && h.open && o.open && h.floor == o.floor && city.chance(0.22)) links.add(new House[]{h, o});
        }
    }

    /** The narrow ground nothing stood on: solid wall between the houses, lower than their roofs, or a widening of the street. */
    private void rest() {
        boolean[] seen = new boolean[N * N];
        int[] queue = new int[N * N];
        for (int i = 0; i < N * N; i++) {
            if (map.use[i] != FREE || seen[i]) continue;
            int head = 0, tail = 0, roof = Integer.MAX_VALUE;
            queue[tail++] = i;
            seen[i] = true;
            TreeMap<Integer, Integer> ground = new TreeMap<>();
            while (head < tail) {
                int p = queue[head++], x = p / N, z = p % N;
                for (int d = 0; d < 4; d++) {
                    int a = x + DX[d], b = z + DZ[d], q = at(a, b);
                    if (map.use[q] == FREE && !seen[q]) { seen[q] = true; queue[tail++] = q; }
                    if (map.house[q] > 0 && city.houses.get(map.house[q] - 1).type != House.TOWER) roof = Math.min(roof, city.houses.get(map.house[q] - 1).roof);
                    if (map.flat(a, b)) ground.merge(map.top[q], 1, Integer::sum);
                }
            }
            int g = map.top[i];
            byte what = FILL;
            int h = Math.max(g + 2, (roof == Integer.MAX_VALUE ? g + 2 : Math.min(roof - 1, g + 14)));
            if (ground.size() == 1 && ground.firstEntry().getValue() >= 2 && city.chance(0.35)) {
                what = YARD;
                h = ground.firstKey();
            }
            for (int k = 0; k < tail; k++) map.fill(queue[k] / N, queue[k] % N, queue[k] / N, queue[k] % N, what, h);
        }
    }

    // ------------------------------------------------------------------------------------------------ in stone

    void raise() {
        for (House h : city.houses) raise(h);
        for (int[] o : outer) {
            House h = city.houses.get(o[6]);
            short wall = of(h.wall);
            for (int k = 0; k < o[5]; k++) {
                int x = o[0] + DX[o[2]] * k, z = o[1] + DZ[o[2]] * k, y = o[4] + Math.min(k, o[3] - 1);
                s.box(x, o[4], z, x, y, z, wall);
                s.set(x, y, z, k < o[3] ? CityBlocks.stair(Quarter.STAIR, o[2]) : of(Quarter.RIM));
                s.box(x, y + 1, z, x, y + 3, z, AIR);
                s.keep(x, y + 1, z);
                if (k == o[3] - 1) for (int d = 0; d < 4; d++) s.keep(x + DX[d], h.roof, z + DZ[d]);
            }
            s.keep(o[0] - DX[o[2]], o[4], o[1] - DZ[o[2]]);
        }
    }

    private void raise(House h) {
        short wall = of(h.wall), roof = of(Quarter.RIM), floor = of("polished_deepslate");
        s.box(h.x0, h.floor, h.z0, h.x1, h.roof - 2, h.z1, wall);
        // one nobody can enter is solid
        if (h.open) s.box(h.x0 + 1, h.floor, h.z0 + 1, h.x1 - 1, h.roof - 2, h.z1 - 1, AIR);
        s.box(h.x0, h.roof - 1, h.z0, h.x1, h.roof - 1, h.z1, roof);
        // plain within its rim: laid with slabs all over it would look tiled
        s.box(h.x0 + 1, h.roof - 1, h.z0 + 1, h.x1 - 1, h.roof - 1, h.z1 - 1, of(Quarter.ROOF));
        if (h.floor - 1 >= 28) s.box(h.x0 + 1, h.floor - 1, h.z0 + 1, h.x1 - 1, h.floor - 1, h.z1 - 1, floor);
        if (!h.open) { crown(h); return; }
        for (int k = 1; k < h.storeys; k++) s.box(h.x0 + 1, h.storey(k) - 1, h.z0 + 1, h.x1 - 1, h.storey(k) - 1, h.z1 - 1, floor);
        if (h.type != House.TOWER) h.hatch = city.chance(0.62);
        for (int k = 0; k < h.storeys; k++) climb(h, h.storey(k), h.storey(k + 1), k, k + 1 == h.storeys);
        crown(h);
    }

    /** A way up from one storey to the next, or onto the roof: steps along a wall where they fit, else a ladder in a corner. */
    private void climb(House h, int from, int to, int k, boolean last) {
        if (last && !h.hatch) return;
        boolean alongX = h.wide() >= h.deep();
        int long_ = Math.max(h.wide(), h.deep()) - 2, short_ = Math.min(h.wide(), h.deep()) - 2, t = to - from;
        // onto a roof it is mostly a ladder: a long gap in the roof is seen from everywhere
        if (long_ >= t + 2 && short_ >= 3 && !(last && h.type != House.TOWER && city.chance(0.75))) {
            boolean low = k % 2 == 0, on = k % 4 < 2;
            int s0 = 1 + (long_ - t - 2) / 2, row = low ? 1 : short_;
            int d = alongX ? on ? 0 : 1 : on ? 2 : 3;
            run(h, alongX, on ? s0 + 1 : long_ - s0, row, d, from, t);
            return;
        }
        for (int c = 0; c < 4; c++) {
            int in = c % 2 == 0 ? 1 : -1, on = c < 2 ? 1 : -1, x = in > 0 ? h.x0 + 1 : h.x1 - 1, z = on > 0 ? h.z0 + 1 : h.z1 - 1;
            boolean ok = s.solid(x, from - 1, z) || CityBlocks.kind(s.get(x, from - 1, z)) == Kind.LADDER;
            for (int y = from; y < to - 1; y++) ok &= y == from ? s.air(x, y, z) : s.spare(x, y, z);
            if (!ok) continue;
            for (int y = from; y < to; y++) s.set(x, y, z, CityBlocks.ladder(in > 0 ? 0 : 1));
            for (int y : new int[]{from, to}) {
                s.keep(x, y, z);
                s.keep(x + in, y, z);
                s.keep(x, y, z + on);
            }
            if (last) h.ladder = new int[]{x, z, in};
            return;
        }
    }

    /** Steps inside a house, counted from its outer wall, solid below and open above. */
    private void run(House h, boolean alongX, int first, int row, int d, int from, int t) {
        short step = CityBlocks.stair(Quarter.STAIR, d), body = of(h.wall);
        for (int i = -1; i <= t; i++) {
            int a = first + (d % 2 == 0 ? i : -i), x = alongX ? h.x0 + a : h.x0 + row, z = alongX ? h.z0 + row : h.z0 + a;
            if (i == -1) { s.keep(x, from, z); continue; }
            if (i == t) { s.keep(x, from + t, z); continue; }
            s.box(x, from, z, x, from + i - 1, z, body);
            s.set(x, from + i, z, step);
            s.box(x, from + i + 1, z, x, from + i + 3, z, AIR);
            for (int y = 1; y <= 3; y++) s.keep(x, from + i + y, z);
        }
    }

    /** What stands on a roof: mostly nothing, or a second smaller box, or a rim one block high. */
    private void crown(House h) {
        if (h.topped) return;
        short wall = of(h.wall), roof = of(Quarter.RIM);
        if (h.ladder != null && h.wide() >= 6 && h.deep() >= 6 && city.chance(0.75)) {
            // a hutch over the ladder
            int high = city.between(3, 4), x = h.ladder[0], z = h.ladder[1], in = h.ladder[2];
            s.box(x - 1, h.roof, z - 1, x + 1, h.roof + high - 2, z + 1, wall);
            s.box(x - 1, h.roof + high - 1, z - 1, x + 1, h.roof + high - 1, z + 1, roof);
            s.box(Math.min(x, x + in), h.roof, z, Math.max(x, x + in), h.roof + 1, z, AIR);
            for (int k = 0; k <= 2; k++) s.keep(x + in * k, h.roof, z);
            city.huts.add(new int[]{x - 1, z - 1, x + 1, z + 1, h.roof + high});
            h.topped = true;
        } else if (!(h.open && h.hatch) && h.wide() >= 8 && h.deep() >= 6 && city.chance(0.34)) {
            int w = city.between(3, Math.min(5, h.wide() - 4)), d = city.between(3, Math.min(5, h.deep() - 3)), high = city.between(1, 4);
            int x = rnd.nextBoolean() ? h.x0 : h.x1 - w + 1, z = rnd.nextBoolean() ? h.z0 : h.z1 - d + 1;
            s.box(x, h.roof, z, x + w - 1, h.roof + high - 2, z + d - 1, wall);
            s.box(x, h.roof + high - 1, z, x + w - 1, h.roof + high - 1, z + d - 1, roof);
            if (city.chance(0.6)) city.huts.add(new int[]{x, z, x + w - 1, z + d - 1, h.roof + high});
            h.topped = true;
        }
        // a corner worn off
        if (city.chance(0.3)) {
            int x = rnd.nextBoolean() ? h.x0 : h.x1, z = rnd.nextBoolean() ? h.z0 : h.z1, n = city.between(1, 2), d = x == h.x0 ? 0 : 1;
            for (int k = 0; k < n; k++) if (s.air(x + DX[d] * k, h.roof, z) && s.get(x + DX[d] * k, h.roof - 1, z) == roof) s.set(x + DX[d] * k, h.roof - 1, z, CityBlocks.slab("andesite", false));
        }
    }

    // ------------------------------------------------------------------------------------------------ from house to house

    void join() {
        for (House[] two : links) through(two[0], two[1]);
        overRoofs();
        overAlleys();
        cellars();
    }

    /** A door through the walls of two houses that touch. */
    private void through(House a, House b) {
        int start = rnd.nextInt(97), y = a.floor;
        List<int[]> at = new ArrayList<>();
        for (int x = a.x0; x <= a.x1; x++) for (int z = a.z0; z <= a.z1; z++) for (int d = 0; d < 4; d++) {
            int bx = x + DX[d], bz = z + DZ[d];
            if (a.holds(bx, bz) || !b.holds(bx, bz)) continue;
            int ix = x - DX[d], iz = z - DZ[d], ox = bx + DX[d], oz = bz + DZ[d];
            if (s.air(ix, y, iz) && s.air(ix, y + 1, iz) && s.air(ox, y, oz) && s.air(ox, y + 1, oz) && s.solid(ix, y - 1, iz) && s.solid(ox, y - 1, oz)) at.add(new int[]{x, z, d});
        }
        if (at.isEmpty()) return;
        int[] p = at.get(start % at.size());
        for (int k = -1; k <= 2; k++) {
            int x = p[0] + DX[p[2]] * k, z = p[1] + DZ[p[2]] * k;
            if (k == 0 || k == 1) s.box(x, y, z, x, y + 1, z, AIR);
            s.keep(x, y, z);
        }
    }

    /** Small steps from a roof up to the next house's, along the wall between them. */
    private void overRoofs() {
        for (int i = 0; i < city.houses.size(); i++) {
            House h = city.houses.get(i);
            if (h.type == House.TOWER) continue;
            for (int n : neighbours(h)) {
                House o = city.houses.get(n);
                int up = o.roof - h.roof;
                if (o.type == House.TOWER || up < 1 || up > 6 || !city.chance(0.62)) continue;
                List<int[]> runs = new ArrayList<>();
                for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) for (int side = 0; side < 4; side++) {
                    if (!o.holds(x + DX[side], z + DZ[side])) continue;
                    for (int d = 0; d < 4; d++) {
                        if (d / 2 == side / 2) continue;
                        boolean ok = h.holds(x - DX[d], z - DZ[d]) && s.spare(x - DX[d], h.roof, z - DZ[d]) && s.solid(x - DX[d], h.roof - 1, z - DZ[d]);
                        for (int k = 0; k < up && ok; k++) {
                            int px = x + DX[d] * k, pz = z + DZ[d] * k;
                            ok = h.holds(px, pz) && o.holds(px + DX[side], pz + DZ[side]) && s.solid(px, h.roof - 1, pz);
                            for (int y = h.roof; y < h.roof + k + 4 && ok; y++) ok = s.spare(px, y, pz);
                        }
                        int ex = x + DX[d] * (up - 1) + DX[side], ez = z + DZ[d] * (up - 1) + DZ[side];
                        if (ok && s.spare(ex, o.roof, ez) && s.spare(ex, o.roof + 1, ez)) runs.add(new int[]{x, z, d, ex, ez});
                    }
                }
                if (runs.isEmpty()) continue;
                int[] r = runs.get(rnd.nextInt(runs.size()));
                for (int k = 0; k < up; k++) {
                    int x = r[0] + DX[r[2]] * k, z = r[1] + DZ[r[2]] * k;
                    s.box(x, h.roof, z, x, h.roof + k - 1, z, of(h.wall));
                    s.set(x, h.roof + k, z, CityBlocks.stair(Quarter.STAIR, r[2]));
                    s.keep(x, h.roof + k + 1, z);
                }
                s.keep(r[0] - DX[r[2]], h.roof, r[1] - DZ[r[2]]);
                s.keep(r[3], o.roof, r[4]);
                h.topped = true;
            }
        }
    }

    /** Houses built across the alleys, so that these run through the dark below, and slabs laid from roof to roof. */
    private void overAlleys() {
        for (int t = 0; t < 2600; t++) {
            int x = city.between(M, E - 1), z = city.between(M, E - 1);
            if (map.use[at(x, z)] != ALLEY) continue;
            for (int alongX = 0; alongX < 2; alongX++) {
                // across the alley to both sides
                int d = alongX == 1 ? 2 : 0, a = 0, b = 0;
                while (a < 5 && map.use[at(x - DX[d] * a, z - DZ[d] * a)] == ALLEY) a++;
                while (b < 5 && map.use[at(x + DX[d] * b, z + DZ[d] * b)] == ALLEY) b++;
                int wide = a + b - 1;
                if (wide > 3) continue;
                Quarter q = map.quarter(x, z);
                boolean house = city.chance(q.covered);
                int n = house ? city.between(3, 9) : 2, ux = DX[d ^ 2], uz = DZ[d ^ 2], low = 0, roof = Integer.MAX_VALUE, i0 = -1, i1 = -1;
                boolean ok = true;
                for (int k = 0; k < n && ok; k++) {
                    int px = x + ux * k, pz = z + uz * k, l = at(px - DX[d] * a, pz - DZ[d] * a), r = at(px + DX[d] * b, pz + DZ[d] * b);
                    for (int c = -a + 1; c < b && ok; c++) {
                        int cx = px + DX[d] * c, cz = pz + DZ[d] * c;
                        ok = map.use[at(cx, cz)] == ALLEY;
                        if (ok) low = Math.max(low, map.top[at(cx, cz)]);
                    }
                    ok &= map.house[l] > 0 && map.house[r] > 0;
                    if (!ok) break;
                    if (k == 0) { i0 = map.house[l]; i1 = map.house[r]; }
                    ok = map.house[l] == i0 && map.house[r] == i1;
                    roof = Math.min(city.houses.get(i0 - 1).roof, city.houses.get(i1 - 1).roof);
                }
                if (!ok || roof < low + (house ? 5 : 4)) continue;
                int from = house ? low + 3 + rnd.nextInt(Math.max(1, Math.min(3, roof - low - 4))) : roof - 1, to = house ? Math.min(roof - 1, from + 6) : roof - 1;
                if (house && city.chance(0.5)) to = roof - 1;
                int x0 = Math.min(x - DX[d] * (a - 1), x + DX[d] * (b - 1) + ux * (n - 1)), x1 = Math.max(x - DX[d] * (a - 1), x + DX[d] * (b - 1) + ux * (n - 1));
                int z0 = Math.min(z - DZ[d] * (a - 1), z + DZ[d] * (b - 1) + uz * (n - 1)), z1 = Math.max(z - DZ[d] * (a - 1), z + DZ[d] * (b - 1) + uz * (n - 1));
                for (int y = from; y <= to + 2 && ok; y++) for (int px = x0; px <= x1 && ok; px++) for (int pz = z0; pz <= z1 && ok; pz++) ok = s.spare(px, y, pz);
                if (!ok) continue;
                s.box(x0, from, z0, x1, to, z1, of(city.houses.get(i0 - 1).wall));
                s.box(x0, to, z0, x1, to, z1, of(Quarter.RIM));
                break;
            }
        }
    }

    /** Rooms under some houses, and ways from one to another under the streets, too narrow for anything but people. */
    private void cellars() {
        List<House> with = new ArrayList<>();
        for (House h : city.houses) {
            if (!h.open || h.type == House.TOWER || h.wide() < 6 || h.deep() < 6 || !city.chance(h.quarter == Quarter.SUNKEN ? 0.55 : 0.3)) continue;
            int y = h.floor - 5;
            boolean ok = y >= 31;
            for (int x = h.x0 - 1; x <= h.x1 + 1 && ok; x++) for (int z = h.z0 - 1; z <= h.z1 + 1 && ok; z++) ok = map.top[at(x, z)] >= h.floor - 1 && s.solid(x, y, z) && s.solid(x, y + 3, z);
            int lx = h.x1 - 1, lz = h.z1 - 1;
            ok &= s.spare(lx, h.floor, lz) && s.spare(lx - 1, h.floor, lz) && s.spare(lx, h.floor + 1, lz);
            if (!ok) continue;
            s.box(h.x0 + 1, y, h.z0 + 1, h.x1 - 1, y + 3, h.z1 - 1, AIR);
            s.box(h.x0 + 1, y - 1, h.z0 + 1, h.x1 - 1, y - 1, h.z1 - 1, of("deepslate_tiles"));
            for (int k = y; k < h.floor; k++) s.set(lx, k, lz, CityBlocks.ladder(1));
            for (int k : new int[]{y, h.floor}) { s.keep(lx, k, lz); s.keep(lx - 1, k, lz); s.keep(lx, k, lz - 1); }
            h.cellar = y;
            with.add(h);
        }
        for (int i = 0; i < with.size(); i++) for (int j = i + 1; j < with.size(); j++) {
            House a = with.get(i), b = with.get(j);
            if (a.cellar != b.cellar) continue;
            int ax = (a.x0 + a.x1) / 2, az = (a.z0 + a.z1) / 2, bx = (b.x0 + b.x1) / 2, bz = (b.z0 + b.z1) / 2;
            if (Math.abs(ax - bx) + Math.abs(az - bz) > 54 || !city.chance(0.8)) continue;
            List<int[]> cells = new ArrayList<>();
            for (int x = Math.min(ax, bx); x <= Math.max(ax, bx); x++) cells.add(new int[]{x, az});
            for (int z = Math.min(az, bz); z <= Math.max(az, bz); z++) cells.add(new int[]{bx, z});
            boolean ok = true;
            int y = a.cellar;
            for (int[] c : cells) for (int d = 0; d < 9 && ok; d++) {
                int x = c[0] + d / 3 - 1, z = c[1] + d % 3 - 1;
                if (a.holds(x, z) || b.holds(x, z)) continue;
                // nor may it take the wall from behind a ladder
                ok = CityMap.inside(x, z) && !held(x, y, z) && map.top[at(x, z)] >= y + 5 && s.solid(x, y, z) && s.solid(x, y + 2, z) && s.solid(x, y + 3, z);
            }
            for (int[] c : cells) ok &= !held(c[0], y, c[1]);
            if (!ok) continue;
            for (int[] c : cells) for (int k = 0; k < 3; k++) {
                if (s.solid(c[0], y + k, c[1])) s.set(c[0], y + k, c[1], AIR);
                s.keep(c[0], y, c[1]);
            }
        }
    }

    /** Whether a ladder hangs on the wall there, within a tunnel's height. */
    private boolean held(int x, int y, int z) {
        for (int k = 0; k < 3; k++) for (int d = 0; d < 4; d++) if (s.get(x + DX[d], y + k, z + DZ[d]) == CityBlocks.ladder(d)) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ doors and windows

    void open() {
        for (House h : city.houses) if (h.open) doors(h);
        for (House h : city.houses) for (int side = 0; side < 4; side++) windows(h, new Frame(s, h.x0, h.z0, h.x1, h.z1, side));
    }

    private boolean clear(int x, int y, int z) {
        return s.air(x, y, z) && s.air(x, y + 1, z);
    }

    /** One door to every side with level ground before it, two at the least where there are two such sides, so that few houses are a trap. */
    private void doors(House h) {
        int[] sides = {0, 1, 2, 3};
        for (int i = 3; i > 0; i--) { int j = rnd.nextInt(i + 1), t = sides[i]; sides[i] = sides[j]; sides[j] = t; }
        int made = 0;
        for (int side : sides) {
            Frame f = new Frame(s, h.x0, h.z0, h.x1, h.z1, side);
            List<Integer> at = new ArrayList<>();
            for (int u = 1; u < f.wide() - 1; u++) {
                int ox = f.x(u, -1), oz = f.z(u, -1), ix = f.x(u, 1), iz = f.z(u, 1);
                if (map.flat(ox, oz) && map.top[at(ox, oz)] == h.floor && clear(ox, h.floor, oz) && s.solid(ox, h.floor - 1, oz) && clear(ix, h.floor, iz) && s.solid(ix, h.floor - 1, iz)) at.add(u);
            }
            if (at.isEmpty() || made >= 2 && city.chance(0.6)) continue;
            int u = at.get(rnd.nextInt(at.size()));
            boolean wide = f.wide() >= 8 && h.roof - h.floor >= 6 && at.contains(u - 1) && at.contains(u + 1) && city.chance(h.type == House.TOWER ? 0.8 : 0.16);
            if (wide) {
                f.box(u - 1, h.floor, 0, u + 1, h.floor + 3, 0, AIR);
                        f.set(u - 1, h.floor + 3, 0, CityBlocks.corbel(Quarter.STAIR, f.less()));
                f.set(u + 1, h.floor + 3, 0, CityBlocks.corbel(Quarter.STAIR, f.more()));
            } else f.box(u, h.floor, 0, u, h.floor + (h.roof - h.floor >= 5 && city.chance(0.4) ? 2 : 1), 0, AIR);
            for (int v = -1; v <= 1; v++) for (int k = wide ? -1 : 0; k <= (wide ? 1 : 0); k++) s.keep(f.x(u + k, v), h.floor, f.z(u + k, v));
            city.holes.add(new CityMason.Hole(h, f, wide ? u - 1 : u, h.floor, wide ? 3 : 1, true));
            made++;
        }
    }

    private void windows(House h, Frame f) {
        int w = f.wide();
        if (f.s() != s || w < 5) return;
        double p = rnd.nextDouble();
        boolean tall = h.type == House.BLOCK || h.type == House.TOWER;
        List<Integer> us = new ArrayList<>();
        boolean row = false;
        if (h.type == House.BAR && w > 12) {
            if (p < 0.12) return;
            int u = city.between(2, 4);
            while (u < w - 2) { us.add(u); u += city.between(4, 9); }
        } else if (p < (tall ? 0.12 : 0.24)) return;
        else if (p < 0.6 && !tall) us.add(city.chance(0.5) ? w / 3 : w - 1 - w / 3);
        else if (p < 0.9 || w < 9) {
            int u = Math.max(1, w / 2 - 2 + rnd.nextInt(2) - (w < 8 ? 1 : 0));
            us.add(u);
            if (u + 4 < w - 1) us.add(u + 4);
        } else {
            row = true;
            for (int k = 0; k < 4; k++) us.add(w / 2 - 4 + k * 2 + (w % 2));
        }
        short dark = of("polished_blackstone");
        for (int k = row ? h.storeys - 1 : 0; k < h.storeys; k++) {
            int from = h.storey(k), high = h.storey(k + 1) - from;
            if (high < 4) continue;
            int y = row ? h.roof - 4 : from + (high >= 6 ? 2 : 1);
            for (int at : us) {
                // nobody measured: some are missing, some sit a little aside or higher
                int u = row ? at : at + (city.chance(0.4) ? city.between(-1, 1) : 0), up = !row && high >= 5 && city.chance(0.3) ? 1 : 0;
                if (!row && city.chance(0.2)) continue;
                y += up;
                window(h, f, u, y, dark);
                y -= up;
            }
        }
    }

    private void window(House h, Frame f, int u, int y, short dark) {
        int w = f.wide(), ox = f.x(u, -1), oz = f.z(u, -1);
        if (u < 1 || u > w - 2 || !clear(ox, y, oz) || !clear(f.x(u, -2), y, f.z(u, -2))) return;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 2; b++) if (!f.solid(u + a, y + b, 0) || f.s().get(f.x(u + a, 0), y + b, f.z(u + a, 0)) == CityBlocks.SPELL_FACE) return;
        if (h.open && !clear(f.x(u, 1), y, f.z(u, 1))) return;
        f.box(u, y, 0, u, y + 1, 0, AIR);
        if (!h.open) f.box(u, y, 1, u, y + 1, 1, dark);
        city.holes.add(new CityMason.Hole(h, f, u, y, 1, false));
    }
}
