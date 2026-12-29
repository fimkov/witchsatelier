package com.fimkov.witchsatelier.world.labyrinth;


/** One house of the city: a flat-roofed box. */
final class House {
    static final int LOW = 0, BAR = 1, COMMON = 2, SLIM = 3, BLOCK = 4, TOWER = 5;

    int x0, z0, x1, z1;
    final int type;
    final Quarter quarter;
    /** The height of its lowest floor and of its roof, as feet stand on them. */
    int floor, roof;
    /** Whether it can be entered, and whether one gets from inside onto the roof. */
    boolean open, hatch;
    /** Set when something else than a house stands or runs on its roof. */
    boolean topped;
    /** Set when part of its roof or wall is gone, so that nobody is hidden in it. */
    boolean broken;
    String wall;
    int storeys = 1;
    /** The ladder to its roof: where, and which way along x it is left. */
    int[] ladder;
    /** Its cellar's floor, or 0. */
    int cellar;

    House(int x0, int z0, int x1, int z1, int type, Quarter quarter) {
        this.x0 = x0;
        this.z0 = z0;
        this.x1 = x1;
        this.z1 = z1;
        this.type = type;
        this.quarter = quarter;
    }

    int wide() { return x1 - x0 + 1; }
    int deep() { return z1 - z0 + 1; }

    /** The floor of that storey; that of the last but one after the top is the roof. */
    int storey(int k) {
        return floor + (roof - floor) * k / storeys;
    }

    boolean holds(int x, int z) {
        return x >= x0 && x <= x1 && z >= z0 && z <= z1;
    }
}
