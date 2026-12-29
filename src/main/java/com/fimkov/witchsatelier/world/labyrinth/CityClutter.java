package com.fimkov.witchsatelier.world.labyrinth;

import java.util.List;
import java.util.Random;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.FACING;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.ALLEY;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.E;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.M;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.at;

/**
 * What the people of the town worked with, long useless: a market cross or a dry fountain in the yards, a cart on its axle, a loom,
 * a cold hearth. Sparse, always against a wall or in the middle of a yard, and only where nothing lies and nobody has to pass.
 */
final class CityClutter {
    private final City city;
    private final CityStone s;
    private final Random rnd;

    /** An empty floor: a room or a yard, and the height one stands at. */
    record Floor(int x0, int z0, int x1, int z1, int y) {}

    CityClutter(City city) {
        this.city = city;
        s = city.s;
        rnd = new Random(city.rnd.nextLong());
    }

    private boolean chance(double p) {
        return rnd.nextDouble() < p;
    }

    private boolean bare(Frame f, int u0, int v0, int u1, int v1, int y, int high) {
        if (u0 < 0 || v0 < 0 || u1 >= f.wide() || v1 >= f.deep()) return false;
        for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) {
            if (!f.solid(u, y - 1, v)) return false;
            for (int k = 0; k < high; k++) if (!f.spare(u, y + k, v)) return false;
        }
        return true;
    }

    private Frame frame(Floor r) {
        return new Frame(s, r.x0, r.z0, r.x1, r.z1, rnd.nextInt(4));
    }

    void yards(List<Floor> yards) {
        for (Floor r : yards) {
            Frame f = frame(r);
            int u = f.wide() / 2, v = f.deep() / 2, y = r.y;
            if (chance(0.9) && bare(f, u - 1, v - 1, u + 1, v + 1, y, 5)) {
                if (chance(0.45)) cross(f, u, y, v);
                else fountain(f, u, y, v);
            }
            for (int t = 0; t < 6; t++) if (cart(frame(r), y)) break;
        }
        alleys();
    }

    private void cross(Frame f, int u, int y, int v) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a * b == 0 || chance(0.7)) f.set(u + a, y, v + b, CityBlocks.slab("stone_brick", false));
        f.set(u, y, v, of("chiseled_stone_bricks"));
        int high = 2 + rnd.nextInt(2);
        for (int k = 1; k <= high; k++) f.set(u, y + k, v, of("stone_brick_wall"));
        if (high == 3) for (int a : new int[]{-1, 1}) if (chance(0.75)) f.set(u + a, y + 2, v, of("stone_brick_wall"));
    }

    private void fountain(Frame f, int u, int y, int v) {
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if ((a != 0 || b != 0) && chance(0.93))
            f.set(u + a, y, v + b, a * b != 0 ? of("stone_bricks") : CityBlocks.stair("stone_brick", a < 0 ? f.more() : a > 0 ? f.less() : b < 0 ? f.in() : f.out()));
        f.set(u, y, v, of("stone_brick_wall"));
        f.set(u, y + 1, v, of("stone_brick_wall"));
        f.set(u, y + 2, v, CityBlocks.slab("stone_brick", false));
        f.set(u, y - 1, v, of("cobbled_deepslate"));
    }

    /** One wheel is off. */
    private boolean cart(Frame f, int y) {
        if (f.wide() < 5 || !chance(0.35)) return false;
        int u = rnd.nextInt(f.wide() - 4);
        if (!bare(f, u, 0, u + 3, 1, y, 2)) return false;
        f.set(u, y, 0, of("witchsatelier:labyrinth_shutter"));
        for (int k = 1; k <= 2; k++) f.set(u + k, y, 0, of("witchsatelier:labyrinth_shutter[half=top]"));
        f.set(u + 1, y, 1, wheel(f.in() ^ 1));
        if (chance(0.5)) f.set(u + 2, y + 1, 0, of("witchsatelier:labyrinth_boards"));
        if (chance(0.6)) f.set(u + 3, y, 1, of("witchsatelier:labyrinth_shutter"));
        return true;
    }

    private static short wheel(int faces) {
        return of("witchsatelier:labyrinth_shutter[facing=" + FACING[faces] + ",open=true]");
    }

    /** Corners of the alleys, out of everybody's way. */
    private void alleys() {
        CityMap map = city.map;
        for (int x = M + 1; x < E - 1; x++) for (int z = M + 1; z < E - 1; z++) {
            if (map.use[at(x, z)] != ALLEY || !map.flat(x, z)) continue;
            int y = map.top[at(x, z)], walls = 0;
            if (!s.spare(x, y, z) || !s.spare(x, y + 1, z) || !s.solid(x, y - 1, z)) continue;
            for (int d = 0; d < 4; d++) if (s.solid(x + CityBlocks.DX[d], y, z + CityBlocks.DZ[d]) && s.solid(x + CityBlocks.DX[d], y + 1, z + CityBlocks.DZ[d])) walls++;
            boolean corner = walls == 2 && s.solid(x + 1, y, z) != s.solid(x - 1, y, z);
            if (!corner || !chance(0.3)) continue;
            int what = rnd.nextInt(5);
            s.set(x, y, z, what < 2 ? of("witchsatelier:labyrinth_boards") : what == 2 ? CityBlocks.slab("dark_oak", false) : what == 3 ? of("cobblestone_wall") : CityBlocks.slab("cobblestone", false));
        }
    }

    void rooms(List<Floor> rooms) {
        for (Floor r : rooms) {
            if (chance(0.45)) continue;
            Frame f = frame(r);
            int y = r.y, w = f.wide(), u = rnd.nextInt(Math.max(1, w - 2));
            switch (rnd.nextInt(6)) {
                case 0 -> {
                    if (bare(f, u, 0, u, 0, y, 2)) f.set(u, y, 0, of("loom[facing=" + FACING[f.in()] + "]"));
                    if (bare(f, u + 1, 0, u + 1, 0, y, 2)) f.set(u + 1, y, 0, CityBlocks.stair("dark_oak", f.out()));
                }
                case 1 -> {
                    // a cold hearth with its hood
                    if (!bare(f, u, 0, u + 2, 1, y, 3)) break;
                    for (int k : new int[]{0, 2}) f.box(u + k, y, 0, u + k, y + 1, 0, of("cobblestone"));
                    f.box(u, y + 2, 0, u + 2, y + 2, 0, of("stone_bricks"));
                    f.set(u + 1, y, 0, CityBlocks.slab("cobbled_deepslate", false));
                    if (chance(0.4) && bare(f, u + 3, 0, u + 3, 0, y, 2)) f.set(u + 3, y, 0, of(chance(0.5) ? "cauldron" : "damaged_anvil[facing=" + FACING[f.in()] + "]"));
                }
                case 2 -> {
                    // table and bench
                    if (!bare(f, u, 0, u + 1, 1, y, 2)) break;
                    f.box(u, y, 0, u + 1, y, 0, CityBlocks.slab("dark_oak", true));
                    f.set(u, y, 1, CityBlocks.stair("dark_oak", f.out()));
                }
                case 3 -> {
                    for (int k = 5; k >= 3; k--) if (f.spare(u, y + k, 0) && f.solid(u, y + k + 1, 0)) {
                        f.set(u, y + k, 0, of("chain"));
                        if (chance(0.6) && f.spare(u, y + k - 1, 0)) f.set(u, y + k - 1, 0, of("chain"));
                        break;
                    }
                }
                case 4 -> { for (int k = 0; k < 2; k++) if (bare(f, k, 0, k, 0, y, 2) && chance(0.8)) f.set(k, y, 0, k == 0 ? of("witchsatelier:labyrinth_boards") : of("witchsatelier:labyrinth_boards")); }
                default -> { for (int k = 0; k < 4; k++) { int a = rnd.nextInt(w), b = rnd.nextInt(f.deep()); if (bare(f, a, b, a, b, y, 2) && chance(0.5)) f.set(a, y, b, CityBlocks.slab(k % 2 == 0 ? "cobblestone" : "dark_oak", false)); } }
            }
        }
    }
}
