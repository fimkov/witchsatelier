package com.fimkov.witchsatelier.world.labyrinth;


/**
 * The nine quarters of a labyrinth city. Each has its terrace, its stone and its own measure of houses, so that somebody who
 * looks about knows which one they are in. Roofs are always paler than the walls under them: that is what the city looks like.
 */
enum Quarter {
    //      level low  bar  comm slim tall  lane covered
    SUNKEN(0, 30, 12, 34, 16, 8, 2, 0.55, "gray_concrete", "cyan_terracotta"),
    COURT(1, 62, 18, 16, 4, 0, 3, 0.1, "cyan_terracotta", "light_gray_concrete"),
    OLD(1, 26, 4, 34, 34, 2, 2, 0.45, "light_gray_concrete", "cyan_terracotta"),
    ROWS(2, 34, 46, 14, 4, 2, 3, 0.15, "cyan_terracotta", "gray_concrete"),
    MIDDLE(2, 34, 12, 40, 10, 4, 3, 0.25, "cyan_terracotta", "light_gray_concrete"),
    HALLS(2, 30, 22, 36, 4, 8, 3, 0.25, "gray_concrete", "light_gray_concrete"),
    TALL(3, 14, 8, 36, 14, 28, 2, 0.35, "cyan_terracotta", "gray_concrete"),
    FOOT(3, 24, 8, 44, 20, 4, 2, 0.35, "light_gray_concrete", "cyan_terracotta"),
    UPPER(4, 40, 26, 24, 4, 6, 3, 0.1, "light_gray_concrete", "cyan_terracotta");

    /**
     * What all quarters share, so that no seam runs through a street or a flight of steps where two of them meet: the paving and
     * the steps, the pale rim of every roof, and the roof within it, which is never what the streets are paved with.
     */
    static final String STREET = "stone", STAIR = "stone", RIM = "smooth_stone", ROOF = "clay", TERRACE = "cyan_terracotta";

    /** The terrace it stands on, 0 the lowest. */
    final int level;
    /** How many in a hundred houses are low boxes, long bars, common houses, slim ones and tall blocks. */
    final int[] share;
    /** The breadth of its alleys, and how much of them runs under houses. */
    final int lane;
    final double covered;
    /** What stands for its walls until the {@link CityMason} dresses them, and for those of some houses that differ: neither is left in a finished city. */
    final String wall, other;

    Quarter(int level, int low, int bar, int common, int slim, int tall, int lane, double covered, String wall, String other) {
        this.level = level;
        this.share = new int[]{low, bar, common, slim, tall};
        this.lane = lane;
        this.covered = covered;
        this.wall = wall;
        this.other = other;
    }

    /** The height feet stand at on that terrace. */
    static int height(int level) {
        return 36 + level * 6;
    }

    int height() {
        return height(level);
    }
}
