package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Random;

/**
 * One whole labyrinth city, ready to be copied into the world chunk by chunk, with the places later work asks for. It comes from
 * its seed alone and is never changed, so any thread may read it. All coordinates count from the city's own corner; only heights
 * are the world's. Directions: 0 to +x, 1 to -x, 2 to +z, 3 to -z.
 */
public final class LabyrinthPlan {
    /** Its breadth with the walls, a whole number of chunks, how thick these are, and the heights it is planned between. */
    public static final int SIZE = CityMap.N, WALL = CityMap.M, BOTTOM = CityStone.Y0, TOP = CityStone.Y1, CHUNKS = SIZE / 16;

    /** Where somebody can stand: their feet are in that block. */
    public record Spot(int x, int y, int z) {}

    /** An arch through the outer wall: the middle of its sill in the wall's face, the way it opens, and the number of the gate opposite, which is just like it. */
    public record Gate(int x, int y, int z, int side, int wide, int high, int pair) {}

    /** The clean wall the spell is drawn on: its middle block, the way it faces, and its size. */
    public record Face(int x, int y, int z, int side, int wide, int high) {}

    /** A shaft of pale light: where it comes down, the crack it comes from, how broad it is at both, and how strong. */
    public record Shaft(float x, float y, float z, float topX, float topY, float topZ, float radius, float topRadius, float strength) {}

    /** A house as a box: from x0, z0 to x1, z1 with them, its lowest floor and its roof, and whether it is a tower. */
    public record Box(int x0, int z0, int x1, int z1, int floor, int roof, int tower) {}

    /** A great pillar from its foot up into the vault: where it stands, how much it leans with each block of height, how thick it is, whether it is square. */
    public record Post(float x, float z, int from, float leanX, float leanZ, float thick, int square) {}

    /** The scenes that have something to eat in them, and how many of each there are at the most. */
    public enum Scene {
        TABLE(3), OVEN(3), SHELF(4), BASKET(3), BERRIES(3), WELL(2), MUSHROOMS(2), CISTERN(2), KEEPER(3), CAMP(4);

        final int most;

        Scene(int most) {
            this.most = most;
        }
    }

    /** A place with food: where one stands before it, and how many points of hunger it stills before anything grows again. */
    public record Food(Scene scene, Spot at, int points) {}

    public record Stack(String item, int count) {}

    /** A block that holds things; stacks in the order of its slots, an empty one where the item has no name. */
    public record Held(int x, int y, int z, String block, List<Stack> items) {}

    /** A thing lying flat on the block below. */
    public record Laid(int x, int y, int z, String item, int turn) {}

    public final long seed;
    /** The blocks of one section of a chunk: the few kinds there are in it, and which of them is where, nothing where it is all one. */
    record Part(short[] kinds, byte[] which) {
        boolean whole() {
            return which == null;
        }

        short at(int x, int y, int z) {
            return which == null ? kinds[0] : kinds[which[y << 8 | z << 4 | x] & 255];
        }

        /** {@code known} holds zeros, one for every kind there is, and does so again afterwards. */
        static Part of(short[] all, short[] known) {
            short[] kinds = new short[16];
            byte[] which = new byte[4096];
            int n = 0;
            for (int i = 0; i < 4096; i++) {
                int k = known[all[i]] - 1;
                if (k < 0) {
                    k = n;
                    if (n == kinds.length) kinds = Arrays.copyOf(kinds, n * 2);
                    if (n == 256) throw new IllegalStateException("too many kinds of blocks in one section of a labyrinth");
                    kinds[n++] = all[i];
                    known[all[i]] = (short) n;
                }
                which[i] = (byte) k;
            }
            for (int k = 0; k < n; k++) known[kinds[k]] = 0;
            return new Part(Arrays.copyOf(kinds, n), n == 1 ? null : which);
        }
    }

    /** Everything about a city but its blocks. */
    record Places(List<Spot> arrivals, List<Spot> respawns, List<Gate> gates, Face face, List<Integer> tower, List<Integer> court, Spot bed, List<Spot> rounds, List<Food> food,
                  List<Held> held, List<Laid> laid, List<Shaft> shafts, List<Spot> homes, Spot stairsFoot, Spot stairsTop, List<List<Spot>> streets, String quarters, int houses, List<Box> boxes, List<Post> posts) {}

    final Part[][] parts;
    final BitSet walk;
    final Places places;
    /** Hidden, near the edge: where people come in. Then where they come to again, all over the city. */
    public final List<Spot> arrivals, respawns;
    public final List<Gate> gates;
    public final Face face;
    /** The spell's tower and the dragon's court, as x0, z0, x1, z1. */
    public final int[] tower, court;
    /** The middle of the court, where the dragon sleeps. */
    public final Spot bed;
    /** Where the dragon passes on its rounds: all along the wide streets, never far from one to the next, and before the spell's tower. */
    public final List<Spot> rounds;
    public final List<Food> food;
    public final List<Held> held;
    public final List<Laid> laid;
    public final List<Shaft> shafts;
    /** One place in every house that can be entered. */
    public final List<Spot> homes;
    /** The great stairs: a place before their foot in the middle, and one on the landing they lead up to. */
    public final Spot stairsFoot, stairsTop;
    /** The middle lines of the wide streets, corner by corner; the first is the ring round the city and ends where it begins. */
    public final List<List<Spot>> streets;
    /** The name of the quarter in each ninth, for the log. */
    public final String quarters;
    public final int houses;
    /** What stands in the city and can fall. */
    public final List<Box> boxes;
    public final List<Post> posts;

    LabyrinthPlan(long seed, Part[][] parts, BitSet walk, Places p) {
        this.seed = seed;
        this.parts = parts;
        this.walk = walk;
        places = p;
        arrivals = p.arrivals;
        respawns = p.respawns;
        gates = p.gates;
        face = p.face;
        tower = p.tower.stream().mapToInt(i -> i).toArray();
        court = p.court.stream().mapToInt(i -> i).toArray();
        bed = p.bed;
        rounds = p.rounds;
        food = p.food;
        held = p.held;
        laid = p.laid;
        shafts = p.shafts;
        homes = p.homes;
        stairsFoot = p.stairsFoot;
        stairsTop = p.stairsTop;
        streets = p.streets;
        quarters = p.quarters;
        houses = p.houses;
        boxes = p.boxes;
        posts = p.posts;
    }

    private static LabyrinthPlan of(long seed, City city, CityLarder larder, BitSet walk) {
        Part[][] parts = new Part[CHUNKS * CHUNKS][(TOP - BOTTOM) / 16];
        short[] part = new short[4096], known = new short[CityBlocks.names().size()];
        for (int c = 0; c < parts.length; c++) for (int k = 0; k < parts[c].length; k++) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++)
                part[y << 8 | z << 4 | x] = city.s.all[CityStone.at(c / CHUNKS * 16 + x, BOTTOM + k * 16 + y, c % CHUNKS * 16 + z)];
            parts[c][k] = Part.of(part, known);
        }
        List<List<Spot>> ways = new ArrayList<>();
        for (int[][] road : city.map.roads) ways.add(Arrays.stream(road).map(p -> new Spot(p[0], city.map.top[CityMap.at(p[0], p[1])], p[1])).toList());
        int[] court = city.court;
        House t = city.spellTower;
        return new LabyrinthPlan(seed, parts, walk, new Places(List.copyOf(larder.arrivals), List.copyOf(larder.respawns), List.copyOf(city.gates), city.face, List.of(t.x0, t.z0, t.x1, t.z1),
                List.of(court[0], court[1], court[2], court[3]), new Spot((court[0] + court[2]) / 2, Quarter.COURT.height(), (court[1] + court[3]) / 2), rounds(city), List.copyOf(larder.food),
                List.copyOf(larder.held), List.copyOf(larder.laid), List.copyOf(city.shafts), List.copyOf(larder.homes), new Spot(city.flights.x(17, 2), city.stairsLow, city.flights.z(17, 2)),
                new Spot(city.flights.x(17, 33), city.stairsLow + 12, city.flights.z(17, 33)), List.copyOf(ways), Arrays.toString(city.map.seat), city.houses.size(),
                city.houses.stream().map(h -> new Box(h.x0, h.z0, h.x1, h.z1, h.floor, h.roof, h.type == House.TOWER ? 1 : 0)).toList(), city.posts()));
    }

    private static List<Spot> rounds(City city) {
        List<Spot> out = new ArrayList<>();
        out.add(new Spot(city.spellFrame.x(8, -5), city.map.top[CityMap.at(city.spellFrame.x(8, -1), city.spellFrame.z(8, -1))], city.spellFrame.z(8, -5)));
        for (int[][] road : city.map.roads) for (int i = 0; i + 1 < road.length; i++) {
            int dx = road[i + 1][0] - road[i][0], dz = road[i + 1][1] - road[i][1], n = Math.max(1, Math.round((Math.abs(dx) + Math.abs(dz)) / 18f));
            for (int k = 0; k <= n; k++) {
                int x = road[i][0] + dx * k / n, z = road[i][1] + dz * k / n;
                if (city.map.flat(x, z) && out.stream().allMatch(o -> Math.hypot(o.x() - x, o.z() - z) >= 12)) out.add(new Spot(x, city.map.top[CityMap.at(x, z)], z));
            }
        }
        return List.copyOf(out);
    }

    /** Draws up the city of that seed: always the same one. */
    public static LabyrinthPlan make(long seed) {
        for (int t = 0; ; t++) {
            City city = new City(new Random(seed + t * 0x9E3779B97F4A7C15L));
            if (!city.build()) continue;
            CityLarder larder = new CityLarder(city);
            BitSet walk = larder.fill();
            // rarely too little of what later work needs has found a place, or something was built where it must not be
            if (larder.arrivals.size() < 6 || larder.respawns.size() < 8 || larder.food.size() < 18) continue;
            LabyrinthPlan plan = of(seed, city, larder, walk);
            if (plan.flaw(city.s) == null) return plan;
        }
    }

    /** What is wrong with the city, or null: nothing that people or later work rely on may be left to luck. */
    public String flaw() {
        CityStone s = new CityStone();
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) for (int y = BOTTOM; y < TOP; y++) s.set(x, y, z, at(x, y, z));
        return flaw(s);
    }

    private String flaw(CityStone s) {
        boolean alongZ = face.side < 2;
        for (int u = -face.wide / 2; u <= face.wide / 2; u++) for (int v = -face.high / 2; v <= face.high / 2; v++) {
            int x = face.x + (alongZ ? 0 : u), z = face.z + (alongZ ? u : 0), y = face.y + v;
            if (s.get(x, y, z) != CityBlocks.SPELL_FACE) return "the spell's face has a hole at " + x + " " + y + " " + z;
            for (int k = 1; k <= 3; k++) if (!s.air(x + CityBlocks.DX[face.side] * k, y, z + CityBlocks.DZ[face.side] * k)) return "something stands before the spell's face";
        }
        if (!walked(new Spot(face.x + CityBlocks.DX[face.side], face.y - face.high / 2, face.z + CityBlocks.DZ[face.side]))) return "nobody gets to the spell";
        for (Gate g : gates) if (!walked(new Spot(g.x - CityBlocks.DX[g.side] * 5, g.y, g.z - CityBlocks.DZ[g.side] * 5))) return "nobody gets to a gate";
        for (List<Spot> road : streets) for (int i = 0; i + 1 < road.size(); i++) {
            Spot a = road.get(i), b = road.get(i + 1);
            int len = Math.abs(a.x - b.x) + Math.abs(a.z - b.z), y = a.y;
            for (int k = 0; k <= len; k++) {
                int x = a.x + Integer.signum(b.x - a.x) * k, z = a.z + Integer.signum(b.z - a.z) * k, at = -1;
                for (int up = 3; up >= -3 && at < 0; up--) if (fits(s, x, y + up, z)) at = y + up;
                if (at < 0) return "the dragon is stuck in a street at " + x + " " + y + " " + z;
                y = at;
            }
        }
        for (int x = WALL; x < SIZE - WALL; x++) for (int z = WALL; z < SIZE - WALL; z++) for (int y = BOTTOM + 1; y < TOP - 1; y++) {
            CityBlocks.Kind is = s.kind(x, y, z);
            if (is == CityBlocks.Kind.LADDER) {
                boolean hangs = false;
                for (int d = 0; d < 4; d++) hangs |= s.get(x, y, z) == CityBlocks.ladder(d) && s.solid(x - CityBlocks.DX[d], y, z - CityBlocks.DZ[d]);
                if (!hangs) return "a ladder hangs on nothing at " + x + " " + y + " " + z;
            } else if (is == CityBlocks.Kind.WATER) for (int d = 0; d < 5; d++) {
                CityBlocks.Kind by = d < 4 ? s.kind(x + CityBlocks.DX[d], y, z + CityBlocks.DZ[d]) : s.kind(x, y - 1, z);
                if (by == CityBlocks.Kind.AIR || by == CityBlocks.Kind.PASS || by == CityBlocks.Kind.LADDER) return "water runs out at " + x + " " + y + " " + z;
            }
        }
        int pits = CityPits.count(s, walk);
        return pits > 0 ? pits + " pits nobody gets out of" : null;
    }

    /** Whether the dragon's body has room there: five by five and seven high, with something under it. */
    private static boolean fits(CityStone s, int x, int y, int z) {
        boolean stands = false;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            for (int k = 0; k < 7; k++) if (!s.air(x + a, y + k, z + b)) return false;
            stands |= !s.air(x + a, y - 1, z + b);
        }
        return stands;
    }

    /** The block there, as {@link CityBlocks} counts them. */
    public short at(int x, int y, int z) {
        if (x < 0 || z < 0 || x >= SIZE || z >= SIZE || y < BOTTOM || y >= TOP) return CityBlocks.DEEP_ROCK;
        return part(x >> 4, y - BOTTOM >> 4, z >> 4).at(x & 15, y & 15, z & 15);
    }

    /** The blocks of one section, {@code k} counted from {@link #BOTTOM}. */
    Part part(int chunkX, int k, int chunkZ) {
        return parts[chunkX * CHUNKS + chunkZ][k];
    }

    /** Whether one walks there from the court and back again, without breaking or placing a block. */
    public boolean walked(Spot at) {
        return walk.get(CityStone.at(at.x(), at.y(), at.z()));
    }

    /** How many places can be walked to in all. */
    public int walkable() {
        return walk.cardinality();
    }
}
