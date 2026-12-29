package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.world.labyrinth.CityBlocks.Kind;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Food;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Scene;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Random;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.FACING;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.ALLEY;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.E;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.M;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.N;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.YARD;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.at;

/**
 * What was left behind in the city: the few things in its rooms, and the places where there still is something to eat, each of
 * them a scene that somebody left in the middle of. Nothing here is a reward; it is what keeps people alive for some hours.
 */
final class CityLarder {
    private final City city;
    private final CityStone s;
    private final Random rnd;
    /** Where one can walk. */
    private BitSet walk;

    /** An empty floor with walls or drops round it: inside a house, on a roof, or a yard. */
    private record Room(House house, int storey, int x0, int z0, int x1, int z1, int y) {
        Frame from(CityStone s, int side) { return new Frame(s, x0, z0, x1, z1, side); }
    }

    private final List<Room> ground = new ArrayList<>(), upper = new ArrayList<>(), cellars = new ArrayList<>(), roofs = new ArrayList<>(), tops = new ArrayList<>(), yards = new ArrayList<>();
    final List<Food> food = new ArrayList<>();
    final List<LabyrinthPlan.Held> held = new ArrayList<>();
    final List<LabyrinthPlan.Laid> laid = new ArrayList<>();
    final List<Spot> arrivals = new ArrayList<>(), respawns = new ArrayList<>(), homes = new ArrayList<>();
    private int points;

    CityLarder(City city) {
        this.city = city;
        this.s = city.s;
        this.rnd = city.rnd;
    }

    BitSet fill() {
        int cx = (city.court[0] + city.court[2]) / 2, cz = (city.court[1] + city.court[3]) / 2, cy = Quarter.COURT.height();
        walk = s.walk(cx, cy, cz);
        survey();
        for (Scene kind : Scene.values()) {
            List<Room> where = switch (kind) {
                case TABLE -> roofs;
                case OVEN -> ground;
                case SHELF, MUSHROOMS -> cellars;
                case CAMP -> rnd.nextBoolean() ? cellars : ground;
                case BERRIES, WELL, CISTERN -> yards;
                case KEEPER -> tops;
                case BASKET -> List.of();
            };
            int made = 0;
            if (kind == Scene.BASKET) { while (made < kind.most && basket()) made++; continue; }
            for (int t = 0; t < 500 && made < kind.most && !where.isEmpty(); t++) {
                Room r = where.get(rnd.nextInt(where.size()));
                if (!apart(kind, r.x0, r.z0)) continue;
                for (int side = 0; side < 4; side++) {
                    Spot at = set(kind, r, r.from(s, (side + t) % 4));
                    if (at == null) continue;
                    food.add(new Food(kind, at, points));
                    made++;
                    break;
                }
            }
        }
        dress();
        CityClutter clutter = new CityClutter(city);
        clutter.yards(floors(yards));
        clutter.rooms(floors(ground));
        clutter.rooms(floors(upper));
        CityMason.joinUp(s);
        BitSet taken = new BitSet();
        for (LabyrinthPlan.Laid l : laid) taken.set(CityStone.at(l.x(), l.y(), l.z()));
        BitSet after = CityPits.mend(s, taken, cx, cy, cz);
        // a scene nobody gets to is only scenery
        food.removeIf(f -> !after.get(CityStone.at(f.at().x(), f.at().y(), f.at().z())));
        shelter(after, cx, cz);
        homes(after);
        return after;
    }

    private static List<CityClutter.Floor> floors(List<Room> rooms) {
        return rooms.stream().map(r -> new CityClutter.Floor(r.x0, r.z0, r.x1, r.z1, r.y)).toList();
    }

    /** Scenes of one kind lie far from each other, and any two not side by side. */
    private boolean apart(Scene kind, int x, int z) {
        for (Food f : food) if (Math.max(Math.abs(f.at().x() - x), Math.abs(f.at().z() - z)) < (f.scene() == kind ? 62 : 13)) return false;
        return true;
    }

    private boolean walked(int x, int y, int z) {
        return CityStone.within(x, y, z) && walk.get(CityStone.at(x, y, z));
    }

    private void survey() {
        for (House h : city.houses) {
            boolean in = false;
            for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) in |= walked(x, h.floor, z);
            if (in && h.open) for (int k = 0; k < h.storeys; k++) {
                Room r = new Room(h, k, h.x0 + 1, h.z0 + 1, h.x1 - 1, h.z1 - 1, h.storey(k));
                if (h.type == House.TOWER && k == h.storeys - 1) tops.add(r);
                else (k == 0 ? ground : upper).add(r);
            }
            if (h.cellar > 0) cellars.add(new Room(h, -1, h.x0 + 1, h.z0 + 1, h.x1 - 1, h.z1 - 1, h.cellar));
            if (h.type != House.TOWER) roofs.add(new Room(h, h.storeys, h.x0, h.z0, h.x1, h.z1, h.roof));
        }
        // yards, as the rectangles they were laid out in
        boolean[] seen = new boolean[N * N];
        for (int x = M; x < E; x++) for (int z = M; z < E; z++) {
            if (city.map.use[at(x, z)] != YARD || seen[at(x, z)]) continue;
            int x1 = x, z1 = z, h = city.map.top[at(x, z)];
            while (yard(x1 + 1, z, h)) x1++;
            for (boolean all = true; all; ) {
                for (int k = x; k <= x1; k++) all &= yard(k, z1 + 1, h);
                if (all) z1++;
            }
            for (int a = x; a <= x1; a++) for (int b = z; b <= z1; b++) seen[at(a, b)] = true;
            boolean hall = false;
            for (int[] r : city.halls) hall |= x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3];
            if (!hall && x1 - x >= 4 && z1 - z >= 4) yards.add(new Room(null, 0, x, z, x1, z1, h));
        }
    }

    private boolean yard(int x, int z, int h) {
        return CityMap.inside(x, z) && city.map.use[at(x, z)] == YARD && city.map.top[at(x, z)] == h;
    }

    // ------------------------------------------------------------------------------------------------ laying things down

    /** Whether nothing is there yet, over whole floor, and nobody has to pass through. */
    private boolean bare(Frame f, int u0, int v0, int u1, int v1, int y, int high) {
        if (u0 < 0 || v0 < 0 || u1 >= f.wide() || v1 >= f.deep()) return false;
        for (int u = u0; u <= u1; u++) for (int v = v0; v <= v1; v++) {
            if (!f.solid(u, y - 1, v)) return false;
            for (int k = 0; k < high; k++) if (!f.spare(u, y + k, v)) return false;
        }
        return true;
    }

    private boolean walled(Frame f, int u0, int u1, int y, int high) {
        for (int u = u0; u <= u1; u++) for (int k = 0; k < high; k++) if (!f.solid(u, y + k, -1)) return false;
        return true;
    }

    /** Puts something down that holds things: pairs of an item and how many of it. */
    private void hold(Frame f, int u, int y, int v, String block, Object... what) {
        f.set(u, y, v, of(block));
        List<LabyrinthPlan.Stack> in = new ArrayList<>();
        for (int i = 0; i + 1 < what.length; i += 2) {
            in.add(new LabyrinthPlan.Stack((String) what[i], (Integer) what[i + 1]));
            points += worth((String) what[i]) * (Integer) what[i + 1];
        }
        held.add(new LabyrinthPlan.Held(f.x(u, v), y, f.z(u, v), block, in));
    }

    /** Lays a thing flat on top of the block below. */
    private void lay(Frame f, int u, int y, int v, String item) {
        laid.add(new LabyrinthPlan.Laid(f.x(u, v), y, f.z(u, v), item, rnd.nextInt(8)));
        points += worth(item);
    }

    private static int worth(String item) {
        return switch (item) {
            case "bread", "baked_potato", "cooked_cod" -> 5;
            case "apple" -> 4;
            case "carrot" -> 3;
            case "potato", "beetroot", "dried_kelp" -> 1;
            case "cooked_mutton", "honey_bottle" -> 6;
            default -> 0;
        };
    }

    private Spot set(Scene kind, Room r, Frame f) {
        points = 0;
        int y = r.y, w = f.wide(), d = f.deep();
        for (int t = 0; t < 6; t++) {
            int u = w > 5 ? rnd.nextInt(w - 4) : 0;
            Spot at = switch (kind) {
                case TABLE -> table(f, u, d > 4 ? rnd.nextInt(d - 3) : 0, y);
                case OVEN -> oven(f, u, y);
                case SHELF -> shelf(f, u, y);
                case MUSHROOMS -> mushrooms(f, y);
                case CAMP -> camp(f, u, y);
                case BERRIES -> berries(f, y);
                case WELL -> well(f, y);
                case CISTERN -> cistern(f, y);
                case KEEPER -> keeper(f, u, y);
                case BASKET -> null;
            };
            if (at != null) return at;
        }
        return null;
    }

    private Spot spot(Frame f, int u, int y, int v) {
        return new Spot(f.x(u, v), y, f.z(u, v));
    }

    private boolean reached(Frame f, int u, int y, int v) {
        return walked(f.x(u, v), y, f.z(u, v));
    }

    /** They rose in the middle of the meal. */
    private Spot table(Frame f, int u, int v, int y) {
        if (!bare(f, u, v, u + 4, v + 3, y, 3) || !reached(f, u, y, v)) return null;
        short top = CityBlocks.slab("smooth_stone", true);
        for (int k = 1; k <= 4; k++) f.set(u + k, y, v + 1, top);
        f.set(u + 1, y + 1, v + 1, of("cake[bites=2]"));
        points += 10;
        lay(f, u + 2, y + 1, v + 1, "bread");
        f.set(u + 3, y + 1, v + 1, of("white_candle[candles=3,lit=true]"));
        lay(f, u + 4, y + 1, v + 1, "apple");
        f.set(u + 1, y, v, CityBlocks.stair("spruce", f.out()));
        f.set(u + 3, y, v, CityBlocks.stair("spruce", f.out()));
        f.set(u + 2, y, v + 2, CityBlocks.stair("spruce", f.in()));
        // one was pushed over
        f.set(u + 4, y, v + 3, CityBlocks.corbel("spruce", f.less()));
        f.set(u, y, v + 3, of("potted_dead_bush"));
        return spot(f, u, y, v);
    }

    private Spot oven(Frame f, int u, int y) {
        if (!bare(f, u, 0, u + 4, 1, y, 3) || !walled(f, u, u + 3, y, 3) || !reached(f, u + 2, y, 1)) return null;
        f.box(u, y, 0, u, y + 2, 0, of("stone_bricks"));
        f.box(u + 2, y, 0, u + 2, y + 2, 0, of("stone_bricks"));
        f.set(u + 1, y + 2, 0, of("stone_bricks"));
        hold(f, u + 1, y, 0, "campfire[lit=false,facing=" + FACING[f.in()] + "]");
        hold(f, u + 1, y + 1, 0, "smoker[lit=false,facing=" + FACING[f.in()] + "]", "", 0, "", 0, "bread", 2);
        hold(f, u + 3, y, 0, "barrel[facing=up]", "bread", 5, "wheat", 6);
        lay(f, u + 3, y + 1, 0, "bread");
        f.set(u + 4, y, 0, of("hay_block"));
        return spot(f, u + 2, y, 1);
    }

    private Spot shelf(Frame f, int u, int y) {
        if (!bare(f, u, 0, u + 4, 1, y, 4) || !walled(f, u, u + 3, y, 3) || !reached(f, u + 2, y, 1)) return null;
        short board = CityBlocks.slab("spruce", true);
        for (int k = 0; k < 4; k++) {
            f.set(u + k, y, 0, board);
            f.set(u + k, y + 2, 0, board);
        }
        hold(f, u, y + 1, 0, "decorated_pot", "potato", 4);
        hold(f, u + 1, y + 1, 0, "decorated_pot", "carrot", 5);
        hold(f, u + 3, y + 1, 0, "decorated_pot", "beetroot", 6);
        hold(f, u + 1, y + 3, 0, "decorated_pot");
        f.set(u + 2, y + 1, 0, of("candle[candles=1,lit=true]"));
        f.set(u + 3, y + 3, 0, of("cobweb"));
        hold(f, u + 4, y, 0, "barrel[facing=" + FACING[f.in()] + "]", "baked_potato", 4);
        return spot(f, u + 2, y, 1);
    }

    private Spot mushrooms(Frame f, int y) {
        int w = f.wide(), d = f.deep(), n = 0;
        if (w < 5 || d < 4 || !reached(f, 2, y, 2)) return null;
        for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) {
            if (v == 2 || v == 3 || !bare(f, u, v, u, v, y, 2) || !f.solid(u, y - 1, v)) continue;
            f.set(u, y - 1, v, of(rnd.nextInt(3) > 0 ? "podzol" : "mycelium"));
            if (n < 9 && rnd.nextInt(100) < 55) f.set(u, y, v, of(n++ % 2 == 0 ? "brown_mushroom" : "red_mushroom"));
        }
        points += n / 2 * 6;
        for (int u = 0; u < w; u++) if (bare(f, u, 3, u + 1, 3, y, 2)) {
            f.set(u, y, 3, of("crafting_table"));
            hold(f, u + 1, y, 3, "barrel[facing=up]", "bowl", 3);
            break;
        }
        return spot(f, 2, y, 2);
    }

    /** Others were shut in before you. */
    private Spot camp(Frame f, int u, int y) {
        if (!bare(f, u, 0, u + 4, 2, y, 2) || !walled(f, u, u + 4, y, 3) || !reached(f, u + 2, y, 2)) return null;
        for (int k : new int[]{0, 1}) {
            f.set(u + k, y, 0, of("gray_wool"));
            f.set(u + k, y, 1, of("gray_carpet"));
            f.set(u + k, y, 2, of("gray_carpet"));
        }
        hold(f, u + 3, y, 1, "campfire[lit=false]");
        hold(f, u + 4, y, 0, "barrel[facing=" + FACING[f.in()] + "]", "cooked_mutton", 3, "baked_potato", 2);
        f.set(u + 4, y, 1, of("cobblestone_wall"));
        // the days they counted
        for (int k = 2; k <= 3; k++) f.set(u + k, y + 1, 0, of("stone_button[face=wall,facing=" + FACING[f.in()] + "]"));
        return spot(f, u + 2, y, 2);
    }

    private Spot berries(Frame f, int y) {
        int w = f.wide(), d = f.deep(), u = w / 2, v = d / 2, n = 0;
        if (!bare(f, u - 1, v - 1, u + 1, v + 1, y, 3) || !reached(f, u, y, v)) return null;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            if (a * b != 0 && rnd.nextInt(4) == 0) continue;
            f.set(u + a, y - 1, v + b, of(rnd.nextInt(3) == 0 ? "coarse_dirt" : "rooted_dirt"));
            if (n < 3 && a * b != 0) { f.set(u + a, y, v + b, of("sweet_berry_bush[age=3]")); n++; }
            else if (rnd.nextInt(3) == 0) f.set(u + a, y, v + b, of("moss_carpet"));
        }
        points += n * 5;
        for (int k = 0; k < 2; k++) if (bare(f, k + 1, 0, k + 1, 0, y, 2)) f.set(k + 1, y, 0, CityBlocks.stair("stone", f.out()));
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.max(Math.abs(a), Math.abs(b)) == 2 && reached(f, u + a, y, v + b) && f.s().stands(f.x(u + a, v + b), y, f.z(u + a, v + b))) return spot(f, u + a, y, v + b);
        return null;
    }

    private Spot well(Frame f, int y) {
        int u = f.wide() / 2, v = f.deep() / 2;
        if (y < 40 || !bare(f, u - 2, v - 2, u + 2, v + 2, y, 5) || !reached(f, u, y, v)) return null;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) for (int k = 1; k <= 10; k++) if (!f.solid(u + a, y - k, v + b)) return null;
        for (int k : new int[]{-2, 2}) f.box(u + k, y, v, u + k, y + 2, v, of("stone_brick_wall"));
        for (int k = -2; k <= 2; k++) f.set(u + k, y + 3, v, CityBlocks.slab("smooth_stone", false));
        f.box(u - 1, y - 8, v - 1, u + 1, y - 1, v + 1, AIR);
        for (int k = -1; k <= 1; k++) {
            // it needs something whole to hang from
            f.set(u + k, y + 3, v, of("stone"));
            int n = 3 + rnd.nextInt(3);
            for (int i = 0; i < n; i++) f.set(u + k, y + 2 - i, v, of(i == n - 1 ? "cave_vines[berries=" + (i % 2 == 0 || k == 0) + "]" : "cave_vines_plant[berries=" + (i % 2 == 0) + "]"));
        }
        for (int k = 1; k <= 8; k++) f.set(u, y - k, v + 1, CityBlocks.ladder(f.out()));
        hold(f, u + 1, y - 8, v - 1, "decorated_pot", "bone_meal", 4);
        points += 14;
        return spot(f, u, y - 8, v);
    }

    private Spot cistern(Frame f, int y) {
        int w = f.wide(), d = f.deep();
        if (w < 7 || d < 7 || y < 36 || !bare(f, 1, 1, w - 2, d - 2, y, 2) || !reached(f, 0, y, 0)) return null;
        // nothing hollow beside it or under it, or it would run out there
        for (int u = 0; u < w; u++) for (int v = 0; v < d; v++) for (int k = 1; k <= 5; k++) if (!f.solid(u, y - k, v)) return null;
        f.box(1, y - 4, 1, w - 2, y - 4, d - 2, of("gravel"));
        f.box(1, y - 3, 1, w - 2, y - 1, d - 2, of("water"));
        for (int t = 0; t < 7; t++) {
            int u = 1 + rnd.nextInt(w - 2), v = 1 + rnd.nextInt(d - 2);
            if (rnd.nextBoolean()) f.set(u, y - 3, v, of("seagrass"));
            else { f.set(u, y - 3, v, of("kelp_plant")); f.set(u, y - 2, v, of("kelp")); }
        }
        f.set(w / 2, y - 1, 1, of("spruce_trapdoor[half=top,waterlogged=true]"));
        f.set(w / 2, y - 1, 2, of("spruce_trapdoor[half=top,waterlogged=true]"));
        if (bare(f, w - 1, 0, w - 1, 0, y, 2)) hold(f, w - 1, y, 0, "barrel[facing=up]", "cooked_cod", 3, "dried_kelp", 6);
        if (bare(f, w - 2, 0, w - 2, 0, y, 2)) lay(f, w - 2, y, 0, "fishing_rod");
        return spot(f, 0, y, 0);
    }

    /** He watched it. */
    private Spot keeper(Frame f, int u, int y) {
        if (!bare(f, u, 0, u + 3, 1, y, 2) || !walled(f, u, u + 3, y, 2) || !reached(f, u + 1, y, 1)) return null;
        String to = FACING[f.in()];
        hold(f, u, y, 0, "chiseled_bookshelf[facing=" + to + ",slot_0_occupied=true,slot_3_occupied=true]", "book", 1, "", 0, "", 0, "book", 1);
        f.set(u, y + 1, 0, of("candle[candles=1,lit=true]"));
        f.set(u + 1, y, 0, CityBlocks.slab("spruce", true));
        f.set(u + 1, y + 1, 0, of("cake[bites=3]"));
        points += 8;
        hold(f, u + 2, y, 0, "decorated_pot", "honey_bottle", 2);
        f.set(u + 3, y, 0, CityBlocks.stair("spruce", f.out()));
        return spot(f, u + 1, y, 1);
    }

    /** Someone ran: a basket on its side at the foot of an alley's steps, and what rolled out of it. */
    private boolean basket() {
        CityMap m = city.map;
        points = 0;
        for (int t = 0; t < 4000; t++) {
            int x = M + rnd.nextInt(E - M), z = M + rnd.nextInt(E - M), i = at(x, z);
            if (m.use[i] != ALLEY || m.ramp[i] == 0 || !apart(Scene.BASKET, x, z)) continue;
            int up = m.ramp[i] - 1, fx = x - CityBlocks.DX[up], fz = z - CityBlocks.DZ[up], y = m.top[i] - 1;
            // the foot of the steps, with room beside it
            if (!m.flat(fx, fz) || m.top[at(fx, fz)] != y || !s.spare(fx, y, fz) || !walked(fx, y, fz)) continue;
            Frame f = new Frame(s, fx, fz, fx, fz, up ^ 1);
            int beside = 0;
            for (int k : new int[]{-1, 1}) if (reached(f, k, y, 0) && m.flat(f.x(k, 0), f.z(k, 0))) beside++;
            if (beside == 0 || s.solid(fx, y + 1, fz)) continue;
            hold(f, 0, y, 0, "barrel[facing=" + FACING[up ^ 1] + "]", "apple", 3);
            Spot at = null;
            for (int k = 1; k <= 3; k++) {
                int side = k == 2 ? reached(f, 1, y, -k) ? 1 : -1 : 0;
                if (!reached(f, side, y, -k) || !m.flat(f.x(side, -k), f.z(side, -k)) || !f.spare(side, y, -k)) break;
                lay(f, side, y, -k, "apple");
                at = spot(f, side, y, -k);
            }
            if (at == null) at = spot(f, reached(f, 1, y, 0) ? 1 : -1, y, 0);
            food.add(new Food(Scene.BASKET, at, points));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ rooms

    /** What stands about in the rooms: little, and never in the way. */
    private void dress() {
        List<Room> all = new ArrayList<>(ground);
        all.addAll(upper);
        all.addAll(cellars);
        for (Room r : all) {
            if (rnd.nextInt(100) < 38) continue;
            Frame f = r.from(s, rnd.nextInt(4));
            int w = f.wide(), y = r.y, u = rnd.nextInt(w);
            switch (rnd.nextInt(7)) {
                case 0, 1 -> {
                    // a bench along the wall
                    for (int k = u; k < Math.min(w, u + 3); k++) if (bare(f, k, 0, k, 0, y, 2) && walled(f, k, k, y, 1)) f.set(k, y, 0, CityBlocks.slab("smooth_stone", false));
                }
                case 2 -> { if (bare(f, 0, 0, 0, 0, y, 2) && walled(f, 0, 0, y, 1)) hold(f, 0, y, 0, "decorated_pot"); }
                case 3 -> { if (bare(f, 0, 0, 0, 0, y, 1)) f.set(0, y, 0, of("candle[candles=" + (1 + rnd.nextInt(3)) + ",lit=false]")); }
                case 4 -> { if (bare(f, u, 0, u, 0, y, 1)) f.set(u, y, 0, of("stone_button[face=floor,facing=" + FACING[rnd.nextInt(4)] + "]")); }
                case 5 -> {
                    // a niche in the wall, where the house next door is as thick
                    int x = f.x(u, -1), z = f.z(u, -1);
                    if (f.solid(u, y + 1, -1) && f.solid(u, y + 1, -2) && f.solid(u, y + 2, -1) && f.spare(u, y + 1, 0) && s.get(x, y + 1, z) != CityBlocks.SPELL_FACE) f.set(u, y + 1, -1, of("candle[candles=1,lit=false]"));
                }
                default -> { }
            }
            // webs high in the corners
            if (rnd.nextInt(3) == 0) for (int k = 5; k >= 2; k--) if (f.spare(w - 1, y + k, 0)) {
                if (f.solid(w - 1, y + k + 1, 0) && f.solid(w - 1, y + k, -1)) f.set(w - 1, y + k, 0, of("cobweb"));
                break;
            }
        }
    }

    /** A place in every house one can walk into, on its lowest floor. */
    private void homes(BitSet after) {
        for (Room r : ground) {
            if (r.house.type == House.TOWER || r.house.broken) continue;
            search:
            for (int a = r.x0; a <= r.x1; a++) for (int b = r.z0; b <= r.z1; b++) {
                if (!after.get(CityStone.at(a, r.y, b)) || !s.air(a, r.y, b) || !s.air(a, r.y + 1, b)) continue;
                homes.add(new Spot(a, r.y, b));
                break search;
            }
        }
    }

    /** Blocks on foot from where people come in to the spell, by the shortest way: over two and a half minutes at a walk for one who knows it, and two at a run. */
    static final int JOURNEY = 690;

    /** Where people come in, hidden and near the walls and a long way from the spell, and where they come to again, all over the city. */
    private void shelter(BitSet after, int cx, int cz) {
        List<Room> all = new ArrayList<>(ground);
        java.util.Collections.shuffle(all, rnd);
        Spot spell = city.seal.before();
        short[] far = s.far(after, spell, city.gates);
        for (int pass = 0; pass < 2; pass++) for (Room r : all) {
            List<Spot> to = pass == 0 ? arrivals : respawns;
            if (to.size() >= (pass == 0 ? 12 : 16)) break;
            int x = (r.x0 + r.x1) / 2, z = (r.z0 + r.z1) / 2, edge = Math.min(Math.min(x - M, E - 1 - x), Math.min(z - M, E - 1 - z)), y = r.y;
            if (r.house.type == House.TOWER || r.house.broken || Math.hypot(x - cx, z - cz) < (pass == 0 ? 70 : 45) || pass == 0 && edge > 52) continue;
            boolean near = false;
            for (Spot o : to) near |= Math.hypot(o.x() - x, o.z() - z) < (pass == 0 ? 34 : 38);
            // not where they would trip over a scene
            for (Food f : food) near |= pass == 0 && Math.hypot(f.at().x() - x, f.at().z() - z) < 7;
            if (near) continue;
            search:
            for (int a = r.x0; a <= r.x1; a++) for (int b = r.z0; b <= r.z1; b++) {
                if (!after.get(CityStone.at(a, y, b)) || !s.air(a, y, b) || !s.air(a, y + 1, b) || s.kind(a, y - 1, b) != Kind.SOLID) continue;
                if (pass == 0 && (far[CityStone.at(a, y, b)] < JOURNEY * 5 || far[CityStone.at(a, y, b)] == Short.MAX_VALUE)) continue;
                to.add(new Spot(a, y, b));
                break search;
            }
        }
    }
}
