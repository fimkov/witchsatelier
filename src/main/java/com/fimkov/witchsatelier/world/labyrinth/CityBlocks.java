package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The blocks a {@link LabyrinthPlan} is made of, each a small number for a block state written as in a command. The plan knows
 * nothing of the game's own registries, so that it can be drawn up and looked at without a game running.
 */
public final class CityBlocks {
    private CityBlocks() {}

    /** What a block is to somebody on foot. {@code HALF} is stood on at half its height, {@code SMALL} is in the way. */
    public enum Kind { AIR, SOLID, HALF, PASS, LADDER, WATER, SMALL }

    private static final List<String> NAMES = new ArrayList<>();
    private static final Map<String, Short> IDS = new HashMap<>();
    private static volatile Kind[] kinds = new Kind[0];

    private static final String[] LET_THROUGH = {"cobweb", "button", "vines", "sweet_berry", "mushroom", "tripwire_hook", "dead_bush"};
    private static final String[] SMALL = {"candle", "cake", "decorated_pot", "flower_pot", "potted", "carpet", "chain", "lectern", "campfire", "trapdoor", "shutter", "labyrinth_beam", "_wall", "iron_bars", "_fence", "lantern", "grindstone", "bell"};

    public static final short AIR = of("air");
    /** The rock round the city, under it and over it: none of these can be broken. */
    public static final short ROCK = of("witchsatelier:labyrinth_rock"), DEEP_ROCK = of("witchsatelier:labyrinth_deep_rock"), CRAG = of("witchsatelier:labyrinth_crag"),
            VAULT = of("witchsatelier:labyrinth_vault"), GLEAM = of("witchsatelier:labyrinth_gleam");
    /** What the labyrinth's spell is drawn on, and nothing else in the city is made of. */
    public static final short SPELL_FACE = of("calcite");

    public static synchronized short of(String name) {
        Short known = IDS.get(name);
        if (known != null) return known;
        short id = (short) NAMES.size();
        NAMES.add(name);
        IDS.put(name, id);
        Kind[] more = java.util.Arrays.copyOf(kinds, id + 1);
        more[id] = tell(name);
        kinds = more;
        return id;
    }

    /** All the states known so far, by number. */
    public static synchronized List<String> names() {
        return List.copyOf(NAMES);
    }

    static synchronized String name(short id) {
        return NAMES.get(id);
    }

    public static Kind kind(short id) {
        return kinds[id];
    }

    private static Kind tell(String name) {
        if (name.equals("air")) return Kind.AIR;
        if (name.startsWith("ladder")) return Kind.LADDER;
        if (name.startsWith("water") || name.startsWith("kelp") || name.contains("seagrass")) return Kind.WATER;
        // a mushroom is walked through, a potted one is not
        for (String s : SMALL) if (name.contains(s)) return Kind.SMALL;
        for (String s : LET_THROUGH) if (name.contains(s)) return Kind.PASS;
        if (name.contains("_slab") && !name.contains("type=top") && !name.contains("type=double")) return Kind.HALF;
        return Kind.SOLID;
    }

    // directions: 0 to +x, 1 to -x, 2 to +z, 3 to -z; the opposite one is d ^ 1
    static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    static final String[] FACING = {"east", "west", "south", "north"};

    /** A step of that stone, going up towards {@code d}. */
    static short stair(String stone, int d) {
        return of(stone + "_stairs[facing=" + FACING[d] + "]");
    }

    /** The same hung upside down, its full side towards {@code d}. */
    static short corbel(String stone, int d) {
        return of(stone + "_stairs[facing=" + FACING[d] + ",half=top]");
    }

    static short slab(String stone, boolean top) {
        return of(stone + "_slab" + (top ? "[type=top]" : ""));
    }

    static short ladder(int away) {
        return of("ladder[facing=" + FACING[away] + "]");
    }
}
