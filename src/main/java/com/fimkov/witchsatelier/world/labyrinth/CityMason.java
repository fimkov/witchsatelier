package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.world.labyrinth.CityBlocks.Kind;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DX;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DZ;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.FACING;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.ALLEY;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.E;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.HOUSE;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.M;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.N;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.STREET;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.WORK;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.YARD;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.at;

/**
 * Goes over the finished city and makes an old stone town of its plain boxes: arched and barred openings, upper floors jutting
 * out over the alleys, battlements and crumbled rims, blind arches in the terraces, and in the end every block of wall, roof and
 * paving chosen by where it is. Nothing solid is put where somebody has to pass, nor in a street where the dragon's body goes.
 */
final class CityMason {
    /** A door or window, two or three blocks high: its lower left block in the wall of that frame. */
    record Hole(House house, Frame wall, int u, int y, int wide, boolean door) {}

    private static final short CYAN = of("cyan_terracotta"), DARK = of("gray_concrete"), LIGHT = of("light_gray_concrete"), RIM = of(Quarter.RIM), ROOF = of(Quarter.ROOF),
            FLOOR = of("polished_deepslate"), STREETS = of(Quarter.STREET), BOARDS = of("witchsatelier:labyrinth_boards");

    private final City city;
    private final CityMap map;
    private final CityStone s;
    private final Random rnd;
    private final int salt;
    /** Whose wall stands in a column, also where it juts out over a way; one more than the house's number. */
    private final int[] owner;

    CityMason(City city) {
        this.city = city;
        map = city.map;
        s = city.s;
        rnd = new Random(city.rnd.nextLong());
        salt = rnd.nextInt(1 << 20);
        owner = map.house.clone();
    }

    void dress() {
        jetties();
        for (Hole h : city.holes) if (h.door) door(h); else window(h);
        crumble();
        for (House h : city.houses) roof(h);
        huts();
        arcades();
        soften();
        stones();
        paving();
        scars();
        cliffs();
    }

    private boolean chance(double p) {
        return rnd.nextDouble() < p;
    }

    /** The same answer for the same thing at every asking. */
    private double luck(int what, int a, int b) {
        return City.dot(salt + what, a, b);
    }

    private static boolean raw(short b) {
        return b == CYAN || b == DARK || b == LIGHT;
    }

    private Masonry masonry(House h) {
        return h == city.spellTower ? Masonry.DARK : Masonry.in(h.quarter, !h.wall.equals(h.quarter.wall));
    }

    private Frame frame(House h, int side) {
        return new Frame(s, h.x0, h.z0, h.x1, h.z1, side);
    }

    /** Whether something may stand out from a wall there: over people's heads, and in a street over the dragon's back. */
    private boolean juts(int x, int y, int z) {
        if (!CityMap.inside(x, z) || !s.spare(x, y, z)) return false;
        int top = map.top[at(x, z)];
        byte use = map.use[at(x, z)];
        return use == STREET ? y >= top + 8 : use != ALLEY && use != YARD || y >= top + 2;
    }

    /** Whether a ladder hangs on that block. */
    private boolean carries(int x, int y, int z) {
        for (int d = 0; d < 4; d++) if (s.kind(x + DX[d], y, z + DZ[d]) == Kind.LADDER) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ walls

    /** Upper floors that stand out a block over the way below, on corbels or on the ends of their beams. */
    private void jetties() {
        for (int i = 0; i < city.houses.size(); i++) {
            House h = city.houses.get(i);
            if (h.type == House.TOWER || h.storeys < 2 || h.roof - h.floor < 7) continue;
            for (int side = 0; side < 4; side++) {
                Frame f = frame(h, side);
                int from = h.storey(1), run = 0;
                if (!chance(0.5)) continue;
                boolean beams = chance(0.4);
                for (int u = 0; u <= f.wide(); u++) {
                    boolean ok = u < f.wide();
                    if (ok) {
                        int x = f.x(u, -1), z = f.z(u, -1);
                        ok = CityMap.inside(x, z) && map.house[at(x, z)] == 0 && from - 1 >= map.top[at(x, z)] + (map.use[at(x, z)] == STREET ? 8 : 3) && f.solid(u, h.roof - 1, 0) && !f.solid(u, h.roof, 0);
                        for (int y = from - 1; y <= h.roof + 1 && ok; y++) ok = s.spare(x, y, z);
                    }
                    if (ok) { run++; continue; }
                    if (run >= 4) for (int k = u - run; k < u; k++) {
                        int x = f.x(k, -1), z = f.z(k, -1);
                        owner[at(x, z)] = i + 1;
                        for (int y = from; y < h.roof - 1; y++) if (f.solid(k, y, 0)) s.set(x, y, z, of(h.wall));
                        s.set(x, h.roof - 1, z, RIM);
                        if (k > 0 && k < f.wide() - 1) f.set(k, h.roof - 1, 0, ROOF);
                        if (beams ? (k - u + run) % 2 == 0 : true) s.set(x, from - 1, z, beams ? of("witchsatelier:labyrinth_beam[facing=" + FACING[side] + "]") : CityBlocks.corbel(masonry(h).cut, f.in()));
                    }
                    run = 0;
                }
            }
        }
    }

    private void door(Hole h) {
        Frame f = h.wall;
        Masonry m = masonry(h.house);
        int u = h.u, y = h.y, wide = h.wide;
        if (wide == 1 && h.house.roof - y >= 5 && chance(0.55)) {
            // a second leaf's breadth, so that it can have a round head
            for (int by : new int[]{1, -1}) {
                int n = u + by, lo = Math.min(u, n);
                if (n < 1 || n > f.wide() - 2 || !f.solid(u + 2 * by, y, 0) || !f.solid(u + 2 * by, y + 1, 0) || !f.solid(n, y - 1, 0) || !f.solid(n, y - 1, 1) || !f.solid(n, y - 1, -1)) continue;
                boolean ok = f.solid(lo, y + 3, 0) && f.solid(lo + 1, y + 3, 0);
                for (int k = 0; k < 3; k++) ok &= f.solid(n, y + k, 0) && raw(at0(f, n, y + k)) && (k == 2 || free(f, n, y + k, 1) && free(f, n, y + k, -1));
                if (!ok) continue;
                f.box(lo, y, 0, lo + 1, y + 1, 0, AIR);
                f.set(lo, y + 2, 0, CityBlocks.corbel(m.cut, f.less()));
                f.set(lo + 1, y + 2, 0, CityBlocks.corbel(m.cut, f.more()));
                // of the doors themselves hardly anything is left
                if (chance(0.2)) f.set(n, y, 0, leaf(by > 0 ? f.less() : f.more()));
                if (chance(0.1)) f.set(n, y + 1, 0, leaf(by > 0 ? f.less() : f.more()));
                u = lo;
                wide = 2;
                break;
            }
        }
        int head = y + (wide == 3 ? 4 : wide == 2 ? 3 : 2);
        if (wide == 1 && !f.solid(u, y + 2, 0)) {
            f.set(u, y + 2, 0, CityBlocks.slab(m.cut, true));
            head = y + 3;
        }
        frame(f, m, u, y, wide, head, true);
        for (int k = 0; k < wide; k++) {
            if (raw(at0(f, u + k, y - 1)) || at0(f, u + k, y - 1) == FLOOR) f.set(u + k, y - 1, 0, of("andesite"));
            if (f.solid(u + k, y - 1, -1)) f.set(u + k, y - 1, -1, of("stone_bricks"));
        }
        // a small roof before the door
        if (chance(0.4)) {
            boolean ok = true;
            for (int k = -1; k <= wide; k++) ok &= u + k >= 0 && u + k < f.wide() && juts(f.x(u + k, -1), head, f.z(u + k, -1)) && f.solid(u + k, head, 0);
            if (ok) for (int k = -1; k <= wide; k++) f.set(u + k, head, -1, k == -1 || k == wide ? CityBlocks.corbel(m.cut, f.in()) : CityBlocks.slab(m.cut, true));
        }
    }

    private short at0(Frame f, int u, int y) {
        return s.get(f.x(u, 0), y, f.z(u, 0));
    }

    private boolean free(Frame f, int u, int y, int v) {
        return s.air(f.x(u, v), y, f.z(u, v));
    }

    /** What is left of a wooden door or shutter, lying against the side it once hung on. */
    private static short leaf(int faces) {
        return of("witchsatelier:labyrinth_shutter[facing=" + FACING[faces] + ",open=true]");
    }

    /** Dressed stones round an opening: a whole lintel, and jambs of which every other reaches into the wall. */
    private void frame(Frame f, Masonry m, int u, int y, int wide, int head, boolean always) {
        if (!always && !chance(0.6)) return;
        for (int k = y; k < head; k++) for (int a : new int[]{u - 1, u + wide}) if (raw(at0(f, a, k)) && (always || (k - y) % 2 == 0 || chance(0.4))) f.set(a, k, 0, m.quoin);
        for (int a = u - 1; a <= u + wide; a++) if (raw(at0(f, a, head))) f.set(a, head, 0, m.quoin);
    }

    private void window(Hole h) {
        Frame f = h.wall;
        House in = h.house;
        Masonry m = masonry(in);
        int u = h.u, y = h.y, w = f.wide();
        if (!free(f, u, y, 0) || !free(f, u, y + 1, 0)) return;
        // where an upper floor stands out the wall is two deep
        boolean deep = f.solid(u - 1, y, -1) && f.solid(u + 1, y, -1);
        boolean tall = in.type == House.TOWER || in.type == House.BLOCK;
        double how = rnd.nextDouble();
        int wide = 1, head = y + 2;
        if (how < (tall ? 0.6 : 0.68)) {
            boolean ok = u + 2 < w && y + 3 < in.roof - 1;
            for (int k = -1; k <= 3 && ok; k++) ok = raw(at0(f, u + 1, y + k)) && raw(at0(f, u + 2, y + k)) && (k < 2 || raw(at0(f, u, y + k)));
            for (int k = 0; k < 3 && ok; k++) for (int c = 0; c < 2 && ok; c++) ok = (in.open ? free(f, u + c, y + k, 1) : f.solid(u + c, y + k, 1) || c == 0 && k < 2) && (deep ? raw(s.get(f.x(u + c, -1), y + k, f.z(u + c, -1))) || c == 0 && k < 2 : free(f, u + c, y + k, -1));
            if (ok) for (int v = deep ? -1 : 0; v <= 0; v++) {
                f.box(u, y, v, u + 1, y + 1, v, AIR);
                f.set(u, y + 2, v, CityBlocks.corbel(m.cut, f.less()));
                f.set(u + 1, y + 2, v, CityBlocks.corbel(m.cut, f.more()));
                wide = 2;
                head = y + 3;
            }
            if (ok && !in.open) f.box(u, y, 1, u + 1, y + 2, 1, of("polished_blackstone"));
        } else if (how < 0.82 && raw(at0(f, u, y + 2)) && f.solid(u, y + 3, 0) && y + 3 < in.roof && (!in.open || free(f, u, y + 2, 1))) {
            f.set(u, y + 2, 0, CityBlocks.slab(m.cut, true));
            head = y + 3;
        }
        for (int v = deep ? -1 : 0; v <= 0; v++) frame(new Frame(s, v < 0 ? f.x0() - 1 : f.x0(), v < 0 ? f.z0() - 1 : f.z0(), v < 0 ? f.x1() + 1 : f.x1(), v < 0 ? f.z1() + 1 : f.z1(), f.side()), m, v < 0 ? u + 1 : u, y, wide, head, false);
        double more = rnd.nextDouble();
        if (more < 0.16) for (int k = 0; k < wide; k++) for (int c = 0; c < 2; c++) f.set(u + k, y + c, 0, of("iron_bars[" + (f.side() < 2 ? "north=true,south=true]" : "east=true,west=true]")));
        else if (more < 0.27) {
            // walled up, long ago or halfway
            f.box(u, y, 0, u + wide - 1, chance(0.6) ? y + 1 : y, 0, m.low);
        } else if (more < 0.4 && !deep) {
            // a pair of them, laid back against the wall, of which a board or a whole one may be gone
            boolean hung = true;
            for (int a : new int[]{u - 1, u + wide}) for (int k = 0; k < 2; k++) hung &= f.solid(a, y + k, 0) && juts(f.x(a, -1), y + k, f.z(a, -1));
            int gone = rnd.nextInt(6);
            if (hung) for (int k = 0; k < 4; k++) if (k != gone && !(gone == 4 && k < 2)) f.set(k < 2 ? u - 1 : u + wide, y + k % 2, -1, leaf(f.side()));
            // over a street it lies in the opening itself
            if (!hung && wide == 2 && chance(0.5)) for (int k = 0; k < 2; k++) f.set(u, y + k, 0, leaf(f.more()));
        }
        // a sill
        if (!deep && chance(0.4)) for (int k = 0; k < wide; k++) if (juts(f.x(u + k, -1), y - 1, f.z(u + k, -1))) f.set(u + k, y - 1, -1, CityBlocks.corbel(m.cut, f.in()));
    }

    /** Corners the dragon has knocked off in passing, and walls it has burst; what fell lies below. */
    private void crumble() {
        List<House> by = new ArrayList<>();
        for (House h : city.houses) if (h.type != House.TOWER && h.roof - h.floor >= 5 && h.wide() >= 6 && h.deep() >= 6) by.add(h);
        Collections.shuffle(by, rnd);
        int most = 26;
        for (House h : by) {
            if (most <= 0) break;
            boolean lowX = rnd.nextBoolean(), lowZ = rnd.nextBoolean(), burst = most % 5 == 0;
            int x = lowX ? h.x0 : h.x1, z = lowZ ? h.z0 : h.z1, ox = x + (lowX ? -1 : 1), oz = z + (lowZ ? -1 : 1);
            if (map.use[at(ox, z)] != STREET && map.use[at(x, oz)] != STREET) continue;
            double r = 2.2 + rnd.nextDouble() * 1.6;
            int y = burst ? h.floor + 3 : h.roof - 1, q = (int) r + 1;
            if (burst) { if (map.use[at(ox, z)] == STREET) z += (lowZ ? 1 : -1) * 3; else x += (lowX ? 1 : -1) * 3; }
            boolean ok = true;
            for (int a = -q - 1; a <= q + 1 && ok; a++) for (int b = -q - 1; b <= q + 1 && ok; b++) for (int c = -q; c <= q + 3 && ok; c++) {
                if (!CityStone.within(x + a, y + c, z + b)) continue;
                Kind k = s.kind(x + a, y + c, z + b);
                ok = k != Kind.LADDER && !(s.kept(x + a, y + c, z + b) && h.holds(x + a, z + b));
            }
            if (!ok) continue;
            most--;
            h.broken = true;
            for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) for (int c = -q; c <= q; c++) {
                int px = x + a, py = y + c, pz = z + b;
                double far = Math.sqrt(a * a + b * b + c * c * 0.8) + luck(3, px * 31 + py, pz * 17 - py) * 1.1;
                if (far > r || !h.holds(px, pz) || py < h.floor + 1 || py > h.roof - 1) continue;
                s.set(px, py, pz, AIR);
            }
            for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b++) {
                int px = x + a, pz = z + b;
                if (!CityMap.inside(px, pz) || luck(4, px, pz) > 0.5) continue;
                boolean in = h.holds(px, pz);
                if (!in && (map.use[at(px, pz)] != STREET && map.use[at(px, pz)] != ALLEY || !beside(px, pz))) continue;
                int py = in ? y : map.top[at(px, pz)];
                while (in && py > h.floor && s.air(px, py - 1, pz)) py--;
                if (s.spare(px, py, pz) && s.solid(px, py - 1, pz) && (in || map.ramp[at(px, pz)] == 0)) s.set(px, py, pz, CityBlocks.slab(luck(5, px, pz) < 0.5 ? "cobblestone" : masonry(h).cut, false));
            }
        }
    }

    /** At the very edge of a way. */
    private boolean beside(int x, int z) {
        for (int d = 0; d < 4; d++) if (!map.way(x + DX[d], z + DZ[d])) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ roofs

    private void roof(House h) {
        Masonry m = masonry(h);
        if (h.type == House.TOWER || h.roof - h.floor >= 15) { battlements(h, m); return; }
        if (pitched(h, m)) return;
        if (h.open && !h.hatch && !h.topped && h.wide() >= 6 && h.deep() >= 6 && chance(0.2)) fallen(h);
        double how = rnd.nextDouble();
        for (int side = 0; side < 4; side++) {
            Frame f = frame(h, side);
            for (int u = 0; u < f.wide(); u++) {
                int v = f.solid(u, h.roof - 1, -1) && owner[at(f.x(u, -1), f.z(u, -1))] == owner[at(f.x(u, 0), f.z(u, 0))] && map.house[at(f.x(u, -1), f.z(u, -1))] == 0 ? -1 : 0;
                int x = f.x(u, v), z = f.z(u, v), ox = x + DX[side], oz = z + DZ[side];
                // only over a drop: where the next house goes on higher or level there is no rim to see
                if (!s.spare(x, h.roof, z) || !s.solid(x, h.roof - 1, z) || !s.air(ox, h.roof - 1, oz) || !s.air(x, h.roof + 1, z)) continue;
                double n = City.noise(salt + 11, x / 2.7 + side * 9, z / 2.7);
                if (how < 0.34) { if (n > 0.64 && s.solid(x, h.roof - 2, z) && !carries(x, h.roof - 1, z)) s.set(x, h.roof - 1, z, CityBlocks.slab(m.cut, false)); }
                else if (how < 0.58) { if (n > 0.36) s.set(x, h.roof, z, CityBlocks.slab(m.cut, false)); }
                else if (how < 0.86) {
                    if (n > 0.47) s.set(x, h.roof, z, of(h.wall));
                    else if (n > 0.38) s.set(x, h.roof, z, CityBlocks.slab(m.cut, false));
                } else if (n > 0.42) s.set(x, h.roof, z, of("cobblestone_wall"));
            }
        }
        chimney(h, m);
        vigas(h);
    }

    /** The little houses over the ladders have a ridge, or have lost half of it. */
    private void huts() {
        for (int[] r : city.huts) {
            boolean along = r[2] - r[0] <= r[3] - r[1];
            int across = Math.min(r[2] - r[0], r[3] - r[1]) + 1, most = Math.max(r[2] - r[0], r[3] - r[1]) + 1, y = r[4], n = map.house[at(r[0], r[1])];
            if (across > 5 || n == 0) continue;
            String cut = masonry(city.houses.get(n - 1)).cut;
            boolean ok = true;
            for (int x = r[0]; x <= r[2]; x++) for (int z = r[1]; z <= r[3]; z++) for (int k = 0; k < 3; k++) ok &= s.spare(x, y + k, z) && s.solid(x, y - 1, z);
            if (!ok) continue;
            int left = chance(0.35) ? 1 + rnd.nextInt(most - 1) : most;
            for (int b = 0; b < left; b++) for (int a = 0; a < across; a++) {
                int k = Math.min(a, across - 1 - a), x = r[0] + (along ? a : b), z = r[1] + (along ? b : a), up = along ? a < across / 2 ? 0 : 1 : a < across / 2 ? 2 : 3;
                boolean ridge = across % 2 == 1 && a == across / 2;
                s.box(x, y, z, x, y + k - 1, z, of(city.houses.get(n - 1).wall));
                s.set(x, y + k, z, ridge ? CityBlocks.slab(cut, false) : CityBlocks.stair(cut, up));
            }
        }
    }

    private void chimney(House h, Masonry m) {
        if (!h.open || !chance(0.42)) return;
        for (int t = 0; t < 8; t++) {
            int x = chance(0.5) ? h.x0 + 1 : h.x1 - 1, z = h.z0 + 1 + rnd.nextInt(h.deep() - 2);
            boolean ok = s.solid(x, h.roof - 1, z);
            for (int k = 0; k < 4; k++) ok &= s.spare(x, h.roof + k, z);
            for (int d = 0; d < 4; d++) ok &= !s.kept(x + DX[d], h.roof, z + DZ[d]);
            if (!ok) continue;
            int high = 1 + rnd.nextInt(2);
            s.box(x, h.roof, z, x, h.roof + high - 1, z, m.bare);
            s.set(x, h.roof + high, z, of("cobblestone_wall"));
            if (chance(0.5)) s.set(x, h.roof + high + 1, z, CityBlocks.slab(m.cut, false));
            return;
        }
    }

    /** The ends of the beams that carry the roof, along the two longer walls. */
    private void vigas(House h) {
        if (h.broken || h.roof - h.floor < 5 || !chance(0.3)) return;
        int side = h.wide() >= h.deep() ? 2 : 0;
        for (int d = side; d < side + 2; d++) {
            Frame f = frame(h, d);
            for (int u = 1 + rnd.nextInt(2); u < f.wide() - 1; u += 2 + rnd.nextInt(3)) {
                if (!raw(at0(f, u, h.roof - 2)) || !raw(at0(f, u, h.roof - 3)) ) continue;
                if (juts(f.x(u, -1), h.roof - 2, f.z(u, -1)) && h.roof - 2 >= map.top[at(f.x(u, -1), f.z(u, -1))] + 3) f.set(u, h.roof - 2, -1, of("witchsatelier:labyrinth_beam[facing=" + FACING[d] + "]"));
            }
        }
    }

    /** A low roof of stone slabs, leaning on one wall or with a ridge; only on houses nobody gets out onto. */
    private boolean pitched(House h, Masonry m) {
        boolean along = h.wide() <= h.deep();
        int across = Math.min(h.wide(), h.deep()), long_ = Math.max(h.wide(), h.deep());
        if (h.hatch || h.topped || h.broken || across > 9 || !chance(0.42)) return false;
        for (int x = h.x0; x <= h.x1; x++) for (int z = h.z0; z <= h.z1; z++) for (int k = 0; k < 5; k++) if (!s.spare(x, h.roof + k, z) || !s.solid(x, h.roof - 1, z)) return false;
        boolean ridge = across >= 6 && chance(0.6), flip = chance(0.5), slate = chance(0.4);
        String cut = slate ? "cobbled_deepslate" : chance(0.5) ? "andesite" : "stone_brick";
        short whole = of(slate ? cut : cut.equals("andesite") ? cut : "stone_bricks");
        for (int a = 0; a < across; a++) for (int b = 0; b < long_; b++) {
            int k = ridge ? Math.min(a, across - 1 - a) : flip ? across - 1 - a : a, x = h.x0 + (along ? a : b), z = h.z0 + (along ? b : a), y = h.roof + k / 2;
            for (int c = h.roof; c < y; c++) s.set(x, c, z, of(h.wall));
            boolean gone = City.noise(salt + 12, x / 3.0, z / 3.0) > 0.74;
            if (gone && k % 2 == 1) s.set(x, y, z, CityBlocks.slab(cut, false));
            else if (!gone) s.set(x, y, z, k % 2 == 0 ? CityBlocks.slab(cut, false) : whole);
        }
        h.topped = true;
        return true;
    }

    /** Its roof has come down, all but the rafters; the pieces lie in the room. */
    private void fallen(House h) {
        boolean alongX = h.wide() <= h.deep();
        double cx = h.x0 + 2 + rnd.nextDouble() * (h.wide() - 4), cz = h.z0 + 2 + rnd.nextDouble() * (h.deep() - 4), r = 2.2 + rnd.nextDouble() * 1.8;
        h.broken = true;
        int start = rnd.nextInt(2);
        for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
            if (Math.hypot(x - cx, z - cz) + luck(6, x, z) > r || !s.solid(x, h.roof - 1, z) || !s.spare(x, h.roof, z)) continue;
            boolean rafter = ((alongX ? z : x) + start) % 2 == 0 && luck(7, alongX ? z : x, 0) < 0.8;
            s.set(x, h.roof - 1, z, rafter ? BOARDS : AIR);
            int y = h.roof - 2;
            while (y > h.floor && s.air(x, y - 1, z)) y--;
            if (luck(8, x, z) < 0.45 && s.spare(x, y, z) && s.solid(x, y - 1, z)) s.set(x, y, z, luck(9, x, z) < 0.2 ? BOARDS : CityBlocks.slab("cobblestone", false));
        }
    }

    /** Merlons round a tower or a tall block, standing out on corbels where there is room, with gaps where some have fallen. */
    private void battlements(House h, Masonry m) {
        boolean out = h.roof - h.floor >= 15 && chance(0.75);
        boolean[] wide = new boolean[4];
        for (int side = 0; side < 4; side++) {
            Frame f = frame(h, side);
            boolean ok = out;
            for (int u = -1; u <= f.wide() && ok; u++) for (int y = h.roof - 2; y <= h.roof + 1 && ok; y++) {
                int x = f.x(u, -1), z = f.z(u, -1);
                ok = CityMap.inside(x, z) && s.spare(x, y, z) && y > map.top[at(x, z)] + 8;
            }
            for (int u = 0; u < f.wide() && ok; u++) ok = f.solid(u, h.roof - 1, 0) && f.solid(u, h.roof - 2, 0);
            wide[side] = ok;
        }
        int two = Math.max(h.wide(), h.deep()) >= 11 ? 2 : 1;
        for (int side = 0; side < 4; side++) {
            Frame f = frame(h, side);
            int v = wide[side] ? -1 : 0, from = v < 0 && wide[f.less()] ? -1 : 0, to = f.wide() - 1 + (v < 0 && wide[f.more()] ? 1 : 0);
            for (int u = from; u <= to; u++) {
                int x = f.x(u, v), z = f.z(u, v);
                if (v < 0) {
                    if (u >= 0 && u < f.wide()) f.set(u, h.roof - 2, v, CityBlocks.corbel(m.cut, f.in()));
                    f.set(u, h.roof - 1, v, m.quoin);
                } else if (!s.solid(x, h.roof - 1, z) || !s.spare(x, h.roof, z) || !s.air(x + DX[side], h.roof, z + DZ[side])) continue;
                if (!s.spare(x, h.roof, z) || !s.spare(x, h.roof + 1, z)) continue;
                int n = Math.min(u - from, to - u);
                boolean gone = City.noise(salt + 13, x / 3.1, z / 3.1) < 0.3;
                if (gone) { if (luck(10, x, z) < 0.5) s.set(x, h.roof, z, CityBlocks.slab(m.cut, false)); continue; }
                if (n % (two + 1) < two) {
                    s.set(x, h.roof, z, m.bare);
                    if (luck(14, x, z) < 0.7) s.set(x, h.roof + 1, z, CityBlocks.slab(m.cut, false));
                }
            }
        }
        // lines of stone round it where its floors lie
        if (h.roof - h.floor < 20) return;
        for (int k = 2; k < h.storeys - 1; k += 2) for (int side = 0; side < 4; side++) {
            Frame f = frame(h, side);
            int y = h.storey(k) - 1;
            for (int u = 0; u < f.wide(); u++) if (raw(at0(f, u, y)) && juts(f.x(u, -1), y, f.z(u, -1)) && y > map.top[at(f.x(u, -1), f.z(u, -1))] + 8 && luck(15, f.x(u, -1), f.z(u, -1) + y) < 0.93) f.set(u, y, -1, CityBlocks.corbel(m.cut, f.in()));
        }
    }

    // ------------------------------------------------------------------------------------------------ terraces and arches

    /** What breaks up long blank walls, always cut inwards, for the way before them is the dragon's: blind arches, walled up doors, niches. */
    private void arcades() {
        for (int d = 0; d < 4; d++) for (int line = M + 1; line < E - 1; line++) {
            int run = 0, low = 0;
            for (int k = M + 1; k <= E - 1; k++) {
                int x = d < 2 ? line : k, z = d < 2 ? k : line, top = map.top[at(x, z)];
                boolean ok = k < E - 1 && map.flat(x, z) && (run == 0 || top == low) && recess(x, z, d, top);
                if (ok) { low = top; run++; continue; }
                if (run >= 5 && (run >= 8 || chance(0.7))) {
                    boolean row = chance(0.45);
                    int step = row ? 4 : 6, bays = Math.max(1, (run - 1) / step), first = k - run + (run - bays * step) / 2;
                    if (run - 1 < step) first = k - run;
                    for (int b = 0; b < bays; b++) {
                        double what = row ? 0 : rnd.nextDouble();
                        if (what < 0.45) blind(d, line, first + b * step + (row || run - 1 < step ? 0 : rnd.nextInt(3)), low);
                        else if (what < 0.75) walledUp(d, line, first + b * step + (run - 1 < step ? 0 : rnd.nextInt(3)), low);
                        else if (what < 0.92) niche(d, line, first + b * step + 2, low);
                    }
                }
                run = 0;
                if (k < E - 1 && map.flat(x, z) && recess(x, z, d, top)) { run = 1; low = top; }
            }
        }
    }

    /** Takes one block out of the face of a wall; behind it there is wall again, also where a room was. */
    private void hollow(int d, int line, int k, int y, short with) {
        int x = (d < 2 ? line : k) + DX[d], z = (d < 2 ? k : line) + DZ[d], bx = x + DX[d], bz = z + DZ[d];
        if (s.air(bx, y, bz)) s.set(bx, y, bz, s.get(x, y, z));
        s.set(x, y, z, with);
    }

    private void face(int d, int line, int k, int y, short with) {
        int x = (d < 2 ? line : k) + DX[d], z = (d < 2 ? k : line) + DZ[d];
        if (raw(s.get(x, y, z))) s.set(x, y, z, with);
    }

    private Masonry built(int d, int line, int k) {
        int x = (d < 2 ? line : k) + DX[d], z = (d < 2 ? k : line) + DZ[d], n = owner[at(x, z)];
        return n > 0 ? masonry(city.houses.get(n - 1)) : terrace(x, z);
    }

    private static short springer(Masonry m, int d, boolean first) {
        return CityBlocks.corbel(m.cut, d < 2 ? first ? 3 : 2 : first ? 1 : 0);
    }

    private void blind(int d, int line, int from, int low) {
        Masonry m = built(d, line, from);
        for (int a = 1; a <= 3; a++) {
            for (int y = low; y < low + 3; y++) hollow(d, line, from + a, y, AIR);
            hollow(d, line, from + a, low + 3, a == 2 ? AIR : springer(m, d, a == 1));
            face(d, line, from + a, low + 4, m.quoin);
        }
    }

    private void walledUp(int d, int line, int from, int low) {
        Masonry m = built(d, line, from);
        for (int a = 1; a <= 2; a++) {
            for (int y = low; y < low + 2; y++) {
                hollow(d, line, from + a, y, AIR);
                int bx = (d < 2 ? line : from + a) + DX[d] * 2, bz = (d < 2 ? from + a : line) + DZ[d] * 2;
                if (raw(s.get(bx, y, bz)) && !carries(bx, y, bz)) s.set(bx, y, bz, m.low);
            }
            hollow(d, line, from + a, low + 2, springer(m, d, a == 1));
        }
        for (int y = low; y < low + 3; y++) for (int a = 0; a <= 3; a += 3) face(d, line, from + a, y, m.quoin);
        for (int a = 0; a <= 3; a++) face(d, line, from + a, low + 3, m.quoin);
    }

    /** Where some small thing stood that somebody prayed to. */
    private void niche(int d, int line, int k, int low) {
        Masonry m = built(d, line, k);
        hollow(d, line, k, low + 1, AIR);
        hollow(d, line, k, low + 2, CityBlocks.slab(m.cut, true));
        for (int y = low; y < low + 4; y++) face(d, line, k, y, m.quoin);
    }

    /** Whether the wall on that side of a level place is so high that it can be hollowed, and thick or with an empty room behind it. */
    private boolean recess(int x, int z, int d, int top) {
        int ax = x + DX[d], az = z + DZ[d], bx = ax + DX[d], bz = az + DZ[d];
        if (!CityMap.inside(bx, bz) || city.stairs[0] - 1 <= x && x <= city.stairs[2] + 1 && city.stairs[1] - 1 <= z && z <= city.stairs[3] + 1) return false;
        boolean room = s.air(bx, top, bz);
        for (int y = top; y < top + 4; y++) if (!s.air(x, y, z) || !raw(s.get(ax, y, az)) || (room ? !s.spare(bx, y, bz) : !s.solid(bx, y, bz))) return false;
        return s.solid(ax, top + 4, az);
    }

    /** Rounds the steps under every great arch and beam with stones hung upside down, and props what is built over an alley. */
    private void soften() {
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            int i = at(x, z);
            byte use = map.use[i];
            if (use == HOUSE || map.house[i] > 0) continue;
            int from = map.top[i] + (use == STREET ? 8 : 2);
            for (int y = from; y < Math.min(from + 26, 118); y++) {
                if (!raw(s.get(x, y + 1, z)) || !s.spare(x, y, z)) continue;
                for (int axis = 0; axis < 4; axis += 2) {
                    boolean a = s.solid(x + DX[axis], y, z + DZ[axis]), b = s.solid(x + DX[axis + 1], y, z + DZ[axis + 1]);
                    if (a == b) continue;
                    s.set(x, y, z, CityBlocks.corbel("stone_brick", a ? axis : axis + 1));
                    break;
                }
            }
        }
        // round the gates, on the city's side of the rock
        for (LabyrinthPlan.Gate g : city.gates) {
            int along = g.side() < 2 ? 2 : 0, wx = g.side() == 0 ? M : g.side() == 1 ? E - 1 : g.x(), wz = g.side() == 2 ? M : g.side() == 3 ? E - 1 : g.z();
            for (int o = -8; o <= 8; o++) for (int k = 0; k <= 23; k++) {
                double r = k < 15 ? Math.abs(o) : Math.hypot(o, k - 14.5);
                int x = wx + DX[along] * o, z = wz + DZ[along] * o, y = g.y() + k;
                if (r < 5.9 || r > 7.6 || !CityMap.inside(x, z) || !s.spare(x, y, z) && !raw(s.get(x, y, z)) || map.use[at(x, z)] == STREET && k < 8) continue;
                s.set(x, y, z, k % 5 == 4 ? of("andesite") : of("stone_bricks"));
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ stone by stone

    private boolean open(int x, int y, int z) {
        return s.kind(x, y, z) != Kind.SOLID;
    }

    private void stones() {
        short[] steps = new short[4];
        for (int d = 0; d < 4; d++) steps[d] = CityBlocks.stair(Quarter.STAIR, d);
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            int i = at(x, z), n = owner[i];
            House h = n > 0 ? city.houses.get(n - 1) : null;
            Masonry m = h != null ? masonry(h) : terrace(x, z);
            for (int y = 28; y < 120; y++) {
                short b = s.get(x, y, z);
                if (b == AIR) continue;
                if (raw(b)) s.set(x, y, z, stone(x, y, z, h, m));
                else if (b == ROOF) s.set(x, y, z, roofing(x, z, n));
                else if (b == RIM) s.set(x, y, z, rim(x, y, z, h, n, m));
                else if (b == FLOOR) s.set(x, y, z, floor(x, y, z, h, n));
                else for (int d = 0; d < 4; d++) if (b == steps[d]) { s.set(x, y, z, tread(x, y, z, d)); break; }
            }
        }
    }

    private Masonry terrace(int x, int z) {
        // the great stairs are of one make, dark as the rock they climb
        if (x >= city.stairs[0] && x <= city.stairs[2] && z >= city.stairs[1] && z <= city.stairs[3]) return Masonry.DARK;
        Quarter q = map.quarter(x, z);
        return q == Quarter.SUNKEN || q == Quarter.HALLS || q == Quarter.TALL ? Masonry.DARK : Masonry.ASHLAR;
    }

    /** One stone of a wall, by where in it it lies. */
    private short stone(int x, int y, int z, House h, Masonry m) {
        boolean e = open(x + 1, y, z), w = open(x - 1, y, z), so = open(x, y, z + 1), no = open(x, y, z - 1), ex = e || w, ez = so || no;
        // within a wall lies whatever was at hand
        if (!ex && !ez) return s.air(x, y + 1, z) ? m.bare : m.low;
        int ox = x + (e ? 1 : w ? -1 : 0), oz = z + (ex ? 0 : so ? 1 : -1), o = at(ox, oz), u = ex ? z : x, plane = ex ? x * 2 + (e ? 1 : 0) : z * 2 + (so ? 1 : 0);
        int base = map.way(ox, oz) || map.use[o] == YARD ? map.top[o] : h != null ? h.floor : map.top[at(x, z)], up = y - base;
        if (h != null && up > h.roof - base) up = 9;
        double fine = luck(20, x * 7 + y * 131, z * 5 + y);
        int foot = 1 + (int) (City.noise(salt + 21 + plane, u / 4.0, 0) * 2.4) + (h != null && h.roof - h.floor > 14 ? 1 : 0);
        if (up >= 0 && up < foot && up <= 3) return up == 0 && City.noise(salt + 27 + plane, u / 3.0, 0) > 0.2 ? m.foot : m.low;
        if (s.air(x, y - 1, z) && up > 1) return m.quoin;
        int who = h == null ? 0 : owner[at(x, z)];
        boolean dressed = h == null || luck(22, who, 0) < 0.75;
        if (dressed && fine < 0.9) {
            if (ex && ez) return m.quoin;
            if ((y & 1) == 0 && (ex ? open(x, y, z + 2) && open(x, y, z + 2) && !open(x, y, z + 1) && open(x + (e ? 1 : -1), y, z + 1) || open(x, y, z - 2) && !open(x, y, z - 1) && open(x + (e ? 1 : -1), y, z - 1)
                    : open(x + 2, y, z) && !open(x + 1, y, z) && open(x + 1, y, z + (so ? 1 : -1)) || open(x - 2, y, z) && !open(x - 1, y, z) && open(x - 1, y, z + (so ? 1 : -1)))) return m.quoin;
        }
        if (h != null && h.storeys > 1 && luck(23, who, 1) < 0.4 && fine < 0.88) for (int k = 1; k < h.storeys; k++) if (y == h.storey(k) - 1) return m.quoin;
        // the render has come off in great patches, most of it low down and under the eaves
        double worn = City.noise(salt + 24 + plane * 3, u / 5.2, y / 3.8) * 0.7 + (fine - 0.5) * 0.07, age = 0.52 + luck(25, who, 2) * 0.22;
        if (up < 5) worn += (5 - up) * 0.045;
        if (h != null && y >= h.roof - 3) worn += (y - h.roof + 4) * 0.05;
        // and under every sill the rain has run off
        for (int k = 1; k < 5; k++) if (s.air(x, y + k, z)) { worn += 0.24 - k * 0.04; break; }
        if (worn > age) return m.bare;
        return City.noise(salt + 26 + plane * 5, u / 7.0, y / 5.0) > 0.62 ? m.second : m.field;
    }

    /** Calm and pale, with a few broad patches where it was mended. Nothing that falls: the room below is hollow. */
    private short roofing(int x, int z, int who) {
        double kind = luck(30, who, 0), n = City.noise(salt + 31, x / 4.6, z / 4.6) + (luck(32, x, z) - 0.5) * 0.08;
        if (kind < 0.8) return of(n > 0.72 ? "cobblestone" : n < 0.26 ? "stone" : "andesite");
        return of(n > 0.7 ? "stone_bricks" : n < 0.3 ? "andesite" : "stone");
    }

    /** The rim of a roof, a ledge or the top of a wall. */
    private short rim(int x, int y, int z, House h, int who, Masonry m) {
        double kind = luck(33, who, 0);
        if (h == null) return of("andesite");
        if (y != h.roof - 1) return m.quoin;
        if (kind < 0.35) return of("andesite");
        if (kind < 0.7) return m.bare;
        return City.noise(salt + 34, x / 3.0, z / 3.0) > 0.4 ? of("andesite") : m.quoin;
    }

    private short floor(int x, int y, int z, House h, int who) {
        double fine = luck(35, x + y * 7, z);
        if (h != null && y >= h.floor && luck(36, who, 0) < 0.5) return BOARDS;
        return luck(36, who, 1) < 0.5 ? of(fine < 0.7 ? "cobbled_deepslate" : "polished_deepslate") : of(fine < 0.6 ? "stone" : fine < 0.85 ? "andesite" : "cobblestone");
    }

    /** Steps, the ones people trod most worn smooth. */
    private short tread(int x, int y, int z, int d) {
        double n = City.noise(salt + 37, x / 2.3, z / 2.3) + (luck(38, x, z + y) - 0.5) * 0.3;
        boolean edge = map.ramp[at(x, z)] != 0 && beside(x, z);
        return CityBlocks.stair(edge ? n > 0.45 ? "cobblestone" : "stone_brick" : n > 0.62 ? "andesite" : n < 0.3 ? "cobblestone" : "stone", d);
    }

    // ------------------------------------------------------------------------------------------------ underfoot

    private void paving() {
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            int i = at(x, z), y = map.top[i] - 1;
            byte use = map.use[i];
            if (use != STREET && use != ALLEY && use != YARD || s.get(x, y, z) != STREETS || map.ramp[i] != 0) continue;
            double n = City.noise(salt + 40, x / 6.5, z / 6.5), m = City.noise(salt + 41, x / 2.4, z / 2.4), fine = luck(42, x, z);
            String b;
            if (use == STREET) {
                int in = 9;
                for (int d = 0; d < 4; d++) for (int k = 1; k < in && k < 5; k++) if (map.use[at(x + DX[d] * k, z + DZ[d] * k)] != STREET) in = k;
                if (in == 1) b = m > 0.62 ? "cobbled_deepslate" : fine < 0.75 ? "cobblestone" : "stone";
                else if (in == 2) b = m > 0.45 ? "cobblestone" : "stone";
                // what is left of the old flagging, down the trodden middle
                else if (in > 2 && n + (in - 5) * 0.05 + (fine - 0.5) * 0.14 > 0.5) b = m > 0.78 ? "cracked_stone_bricks" : "stone_bricks";
                else b = m > 0.7 ? "cobblestone" : n < 0.3 ? "stone" : "andesite";
            } else if (use == ALLEY) b = m < 0.34 ? "stone" : m > 0.7 ? "andesite" : "cobblestone";
            else b = n > 0.6 ? "stone" : m > 0.62 ? "andesite" : n < 0.4 ? "stone_bricks" : "cobblestone";
            s.set(x, y, z, of(b));
        }
        // loose stones along the walls
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            int i = at(x, z), y = map.top[i];
            if (map.ramp[i] != 0 || !map.flat(x, z) || !beside(x, z) || !s.spare(x, y, z) || !s.solid(x, y - 1, z)) continue;
            double heap = City.noise(salt + 43, x / 5.0, z / 5.0), fine = luck(44, x, z);
            if (heap > 0.72 && fine < 0.4) s.set(x, y, z, CityBlocks.slab(fine < 0.2 ? "cobblestone" : "stone_brick", false));
            else if (fine > 0.965) s.set(x, y, z, of("stone_button[face=floor,facing=" + FACING[(x + z) & 3] + "]"));
        }
    }

    /** Where the dragon has dragged its claws: three furrows side by side, across paving and up walls. */
    private void scars() {
        short deep = of("cobbled_deepslate");
        for (int t = 0, made = 0; t < 6000 && made < 34; t++) {
            int x = M + 2 + rnd.nextInt(E - M - 4), z = M + 2 + rnd.nextInt(E - M - 4);
            if (map.use[at(x, z)] != STREET || map.ramp[at(x, z)] != 0) continue;
            int y = map.top[at(x, z)], along = rnd.nextInt(4), long_ = 4 + rnd.nextInt(4), side = along ^ 2;
            if (made % 2 == 0) {
                for (int k = 0; k < long_; k++) for (int c = 0; c < 3; c++) {
                    int px = x + DX[along] * k + DX[side] * (c * 2 + k / 3), pz = z + DZ[along] * k + DZ[side] * (c * 2 + k / 3);
                    if (CityMap.inside(px, pz) && map.use[at(px, pz)] == STREET && map.top[at(px, pz)] == y && map.ramp[at(px, pz)] == 0 && k >= c) s.set(px, y - 1, pz, deep);
                }
                made++;
                continue;
            }
            // cut deep into a wall, where it is thick enough
            int wx = x + DX[along], wz = z + DZ[along], cut = 0;
            for (int pass = 0; pass < 2; pass++) for (int c = 0; c < 3; c++) for (int k = 0; k < long_ + 1; k++) {
                int far = c * 2 + k / 2, px = wx + DX[side] * far, pz = wz + DZ[side] * far, py = y + 7 - k - c % 2;
                if (!CityMap.inside(px + DX[along], pz + DZ[along]) || py < y + 1) continue;
                boolean ok = s.solid(px, py, pz) && s.solid(px + DX[along], py, pz + DZ[along]) && s.solid(px, py + 1, pz) && s.air(px - DX[along], py, pz - DZ[along]) && s.get(px, py, pz) != CityBlocks.SPELL_FACE;
                if (pass == 0) cut += ok ? 1 : -9;
                else if (cut > 11 && ok) s.set(px, py, pz, AIR);
            }
            if (cut <= 11) continue;
            made++;
        }
    }

    // ------------------------------------------------------------------------------------------------ the rock round it

    /**
     * The rock all round, rough as it grew: above the roofs that stand against it it draws back in uneven beds, and water has
     * run down it. Only rock takes the place of rock, and what is hollowed nobody gets to on foot.
     */
    private void cliffs() {
        int[] high = new int[N * N];
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) if (x < M + 5 || z < M + 5 || x >= E - 5 || z >= E - 5) {
            int y = city.sky[at(x, z)] - 1;
            while (y > 28 && s.air(x, y, z)) y--;
            high[at(x, z)] = y;
        }
        for (int x = M - 5; x < E + 5; x++) for (int z = M - 5; z < E + 5; z++) {
            if (CityMap.inside(x, z)) continue;
            int cx = Math.clamp(x, M, E - 1), cz = Math.clamp(z, M, E - 1), in = Math.max(Math.abs(x - cx), Math.abs(z - cz));
            boolean alongZ = Math.abs(x - cx) >= Math.abs(z - cz);
            int along = alongZ ? z : x, side = salt + 60 + (alongZ ? x < M ? 0 : 1 : z < M ? 2 : 3) * 10, over = 0;
            for (int k = -4; k <= 4; k++) for (int q = 0; q < 5; q++) {
                int px = Math.clamp(alongZ ? cx + (x < M ? q : -q) : cx + k, M, E - 1), pz = Math.clamp(alongZ ? cz + k : cz + (z < M ? q : -q), M, E - 1);
                over = Math.max(over, high[at(px, pz)]);
            }
            for (LabyrinthPlan.Gate g : city.gates) if (Math.hypot(g.x() - x, g.z() - z) < 14) over = Math.max(over, g.y() + 24);
            for (int y = 28; y < city.sky[at(x, z)]; y++) {
                short b = s.get(x, y, z);
                if (b != CityBlocks.ROCK && b != CityBlocks.DEEP_ROCK) continue;
                double fine = luck(50, x * 5 + y * 37, z * 3 + y) - 0.5;
                double back = City.noise(side, along / 17.0, y / 13.0) * 5.6 + City.noise(side + 1, along / 5.0, y / 3.2) * 2.2 - 1.8 + Math.min(0, (y - over - 14) * 0.2);
                if (y > over + 5 && in <= Math.min(4, back)) { s.set(x, y, z, AIR); continue; }
                double streak = City.noise(side + 2, along / 1.9, y / 34.0), bed = City.noise(side + 3, along / 24.0, y / 2.4);
                boolean dark = y < 42 + City.noise(side + 4, along / 9.0, 0) * 16 + fine * 4 || streak + fine * 0.12 > 0.83;
                s.set(x, y, z, dark ? CityBlocks.DEEP_ROCK : bed + fine * 0.15 > 0.56 ? CityBlocks.CRAG : CityBlocks.ROCK);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ joined up

    /** Gives low walls and bars their arms, as the game would once somebody touched them; the very last thing done. */
    static void joinUp(CityStone s) {
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) for (int y = 28; y < 124; y++) {
            short b = s.get(x, y, z);
            if (s.kind(x, y, z) != Kind.SMALL) continue;
            String name = CityBlocks.name(b);
            if (!name.endsWith("_wall")) continue;
            StringBuilder arms = new StringBuilder(name).append('[');
            boolean[] on = new boolean[4];
            for (int d = 0; d < 4; d++) {
                int ax = x + DX[d], az = z + DZ[d];
                on[d] = s.solid(ax, y, az) || s.kind(ax, y, az) == Kind.SMALL && CityBlocks.name(s.get(ax, y, az)).contains("_wall");
                if (on[d]) arms.append(FACING[d]).append("=low,");
            }
            boolean straight = on[0] && on[1] && !on[2] && !on[3] || on[2] && on[3] && !on[0] && !on[1];
            s.set(x, y, z, of(arms.append("up=").append(!straight || !s.air(x, y + 1, z)).append(']').toString()));
        }
    }
}
