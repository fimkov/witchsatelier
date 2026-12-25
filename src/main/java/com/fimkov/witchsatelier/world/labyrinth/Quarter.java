package com.fimkov.witchsatelier.world.labyrinth;

/**
 * The nine quarters of a labyrinth city. Each has its terrace, its stone and its own measure of houses, so that somebody who
 * looks about knows which one they are in. Roofs are always paler than the walls under them: that is what the city looks like.
 */
enum Quarter {
    //      level low  bar  comm slim tall  lane covered
    SUNKEN(0, 30, 12, 34, 16, 8, 2, 0.55, "polished_deepslate", "smooth_stone", "deepslate", "polished_deepslate", "deepslate", "deepslate", "polished_deepslate"),
    COURT(1, 62, 18, 16, 4, 0, 3, 0.1, "polished_tuff", "smooth_stone", "polished_andesite", "polished_andesite", "tuff", "polished_tuff", "tuff"),
    OLD(1, 26, 4, 34, 34, 2, 2, 0.45, "tuff", "smooth_stone", "andesite", "tuff", "tuff", "tuff", "tuff_bricks"),
    ROWS(2, 34, 46, 14, 4, 2, 3, 0.15, "stone", "smooth_stone", "andesite", "andesite", "stone", "stone", "andesite"),
    MIDDLE(2, 34, 12, 40, 10, 4, 3, 0.25, "polished_tuff", "smooth_stone", "andesite", "polished_tuff", "polished_tuff", "polished_tuff", "tuff"),
    HALLS(2, 30, 22, 36, 4, 8, 3, 0.25, "andesite", "smooth_stone", "polished_andesite", "andesite", "stone", "andesite", "cyan_terracotta"),
    TALL(3, 14, 8, 36, 14, 28, 2, 0.35, "cyan_terracotta", "smooth_stone", "stone", "stone", "polished_tuff", "cyan_terracotta", "polished_tuff"),
    FOOT(3, 24, 8, 44, 20, 4, 2, 0.35, "stone", "smooth_stone", "stone", "stone", "stone", "stone", "polished_tuff"),
    UPPER(4, 40, 26, 24, 4, 6, 3, 0.1, "stone", "clay", "polished_andesite", "stone", "stone", "stone", "andesite");

    /** The terrace it stands on, 0 the lowest. */
    final int level;
    /** How many in a hundred houses are low boxes, long bars, common houses, slim ones and tall blocks. */
    final int[] share;
    /** The breadth of its alleys, and how much of them runs under houses. */
    final int lane;
    final double covered;
    final String wall, roof, street, stair, terrace, brace;
    /** Another stone some of its houses are built of. */
    final String other;

    Quarter(int level, int low, int bar, int common, int slim, int tall, int lane, double covered, String wall, String roof, String street,
            String stair, String terrace, String brace, String other) {
        this.level = level;
        this.share = new int[]{low, bar, common, slim, tall};
        this.lane = lane;
        this.covered = covered;
        this.wall = wall;
        this.roof = roof;
        this.street = street;
        this.stair = stair;
        this.terrace = terrace;
        this.brace = brace;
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
