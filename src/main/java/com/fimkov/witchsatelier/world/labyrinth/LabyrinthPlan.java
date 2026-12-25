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

        static Part of(short[] all) {
            short[] kinds = new short[16];
            byte[] which = new byte[4096];
            int n = 0;
            for (int i = 0; i < 4096; i++) {
                int k = 0;
                while (k < n && kinds[k] != all[i]) k++;
                if (k == n) {
                    if (n == kinds.length) kinds = Arrays.copyOf(kinds, n * 2);
                    if (n == 256) throw new IllegalStateException("too many kinds of blocks in one section of a labyrinth");
                    kinds[n++] = all[i];
                }
                which[i] = (byte) k;
            }
            return new Part(Arrays.copyOf(kinds, n), n == 1 ? null : which);
        }
    }

    private final Part[][] parts = new Part[CHUNKS * CHUNKS][(TOP - BOTTOM) / 16];
    private final BitSet walk;
    /** Hidden, near the edge: where people come in. Then where they come to again, all over the city. */
    public final List<Spot> arrivals, respawns;
    public final List<Gate> gates;
    public final Face face;
    /** The spell's tower and the dragon's court, as x0, z0, x1, z1. */
    public final int[] tower, court;
    /** The middle of the court, where the dragon sleeps. */
    public final Spot bed;
    public final List<Food> food;
    public final List<Held> held;
    public final List<Laid> laid;
    public final List<Shaft> shafts;
    /** The great stairs: a place before their foot in the middle, and one on the landing they lead up to. */
    public final Spot stairsFoot, stairsTop;
    /** The middle lines of the wide streets, corner by corner; the first is the ring round the city and ends where it begins. */
    public final List<List<Spot>> streets;
    /** The name of the quarter in each ninth, for the log. */
    public final String quarters;
    public final int houses;

    private LabyrinthPlan(long seed, City city, CityLarder larder, BitSet walk) {
        this.seed = seed;
        this.walk = walk;
        short[] part = new short[4096];
        for (int c = 0; c < parts.length; c++) for (int k = 0; k < parts[c].length; k++) {
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++)
                part[y << 8 | z << 4 | x] = city.s.all[CityStone.at(c / CHUNKS * 16 + x, BOTTOM + k * 16 + y, c % CHUNKS * 16 + z)];
            parts[c][k] = Part.of(part);
        }
        arrivals = List.copyOf(larder.arrivals);
        respawns = List.copyOf(larder.respawns);
        food = List.copyOf(larder.food);
        held = List.copyOf(larder.held);
        laid = List.copyOf(larder.laid);
        gates = List.copyOf(city.gates);
        face = city.face;
        shafts = List.copyOf(city.shafts);
        stairsFoot = new Spot(city.flights.x(17, 2), city.stairsLow, city.flights.z(17, 2));
        stairsTop = new Spot(city.flights.x(17, 33), city.stairsLow + 12, city.flights.z(17, 33));
        court = city.court;
        tower = new int[]{city.spellTower.x0, city.spellTower.z0, city.spellTower.x1, city.spellTower.z1};
        bed = new Spot((court[0] + court[2]) / 2, Quarter.COURT.height(), (court[1] + court[3]) / 2);
        List<List<Spot>> ways = new ArrayList<>();
        for (int[][] road : city.map.roads) ways.add(Arrays.stream(road).map(p -> new Spot(p[0], city.map.top[CityMap.at(p[0], p[1])], p[1])).toList());
        streets = List.copyOf(ways);
        quarters = Arrays.toString(city.map.seat);
        houses = city.houses.size();
    }

    /** Draws up the city of that seed: always the same one. */
    public static LabyrinthPlan make(long seed) {
        for (int t = 0; ; t++) {
            City city = new City(new Random(seed + t * 0x9E3779B97F4A7C15L));
            if (!city.build()) continue;
            CityLarder larder = new CityLarder(city);
            BitSet walk = larder.fill();
            // rarely too little of what later work needs has found a place
            if (larder.arrivals.size() < 6 || larder.respawns.size() < 8 || larder.food.size() < 18) continue;
            return new LabyrinthPlan(seed, city, larder, walk);
        }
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
