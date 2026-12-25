package com.fimkov.witchsatelier.world.labyrinth;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;

/**
 * The ways walls are laid in the city: a rough foot, a calm field with the bare masonry showing where the render has come off,
 * and dressed stones at corners and openings. A house keeps to one of them.
 */
enum Masonry {
    //     foot                 above it             bare            here and there           field        within it    corners             steps, slabs and walls of
    RUBBLE("cobbled_deepslate", "cobblestone", "cobblestone", "andesite", "stone", "andesite", "stone_bricks", "cobblestone"),
    RENDER("cobblestone", "cobblestone", "stone_bricks", "cobblestone", "andesite", "stone", "stone_bricks", "stone_brick"),
    ASHLAR("cobbled_deepslate", "cobblestone", "stone_bricks", "cracked_stone_bricks", "stone_bricks", "stone", "andesite", "stone_brick"),
    SLATE("cobbled_deepslate", "cobbled_deepslate", "cobbled_deepslate", "cobblestone", "stone", "cobblestone", "stone_bricks", "stone_brick"),
    DARK("deepslate", "cobbled_deepslate", "deepslate_bricks", "cracked_deepslate_bricks", "deepslate", "cobbled_deepslate", "stone_bricks", "cobbled_deepslate");

    final short foot, low, bare, odd, field, second, quoin;
    final String cut;

    Masonry(String foot, String low, String bare, String odd, String field, String second, String quoin, String cut) {
        this.foot = of(foot);
        this.low = of(low);
        this.bare = of(bare);
        this.odd = of(odd);
        this.field = of(field);
        this.second = of(second);
        this.quoin = of(quoin);
        this.cut = cut;
    }

    /** What the houses of a quarter are built in, and those that differ from their neighbours. */
    static Masonry in(Quarter q, boolean other) {
        return switch (q) {
            case SUNKEN -> other ? RUBBLE : DARK;
            case COURT, HALLS -> other ? RUBBLE : ASHLAR;
            case OLD -> other ? DARK : RUBBLE;
            case ROWS -> other ? RUBBLE : RENDER;
            case MIDDLE -> other ? ASHLAR : RUBBLE;
            case TALL -> other ? SLATE : DARK;
            case FOOT -> other ? DARK : SLATE;
            case UPPER -> other ? ASHLAR : RENDER;
        };
    }
}
