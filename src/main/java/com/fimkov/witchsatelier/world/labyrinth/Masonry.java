package com.fimkov.witchsatelier.world.labyrinth;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;

/**
 * The ways walls are laid in the city: a rough foot, a calm field with the bare masonry showing where the render has come off,
 * and dressed stones at corners and openings. A house keeps to one of them.
 */
enum Masonry {
    //     foot                 above it             bare                field        within it              corners             steps, slabs and walls of
    RUBBLE("cobbled_deepslate", "cobblestone", "cobblestone", "stone", "stone", "stone_bricks", "cobblestone"),
    RENDER("cobbled_deepslate", "cobblestone", "stone_bricks", "stone", "stone", "stone_bricks", "stone_brick"),
    ASHLAR("cobbled_deepslate", "stone_bricks", "stone", "stone_bricks", "stone_bricks", "andesite", "stone_brick"),
    // dark from foot to eaves: black patches in a grey wall look like camouflage
    SLATE("deepslate", "cobbled_deepslate", "cobbled_deepslate", "deepslate_bricks", "deepslate_bricks", "polished_deepslate", "deepslate_brick"),
    DARK("cobbled_deepslate", "cobbled_deepslate", "cobbled_deepslate", "deepslate", "deepslate", "deepslate_bricks", "cobbled_deepslate");

    final short foot, low, bare, field, second, quoin;
    final String cut;

    Masonry(String foot, String low, String bare, String field, String second, String quoin, String cut) {
        this.foot = of(foot);
        this.low = of(low);
        this.bare = of(bare);
        this.field = of(field);
        this.second = of(second);
        this.quoin = of(quoin);
        this.cut = cut;
    }

    /** What the houses of a quarter are built in, and those that differ from their neighbours. */
    static Masonry in(Quarter q, boolean other) {
        return switch (q) {
            case SUNKEN -> other ? RUBBLE : DARK;
            case COURT -> other ? DARK : ASHLAR;
            case OLD -> other ? DARK : RUBBLE;
            case ROWS, HALLS -> other ? RENDER : DARK;
            case MIDDLE -> other ? DARK : RENDER;
            case TALL -> other ? ASHLAR : SLATE;
            case FOOT -> other ? RUBBLE : SLATE;
            case UPPER -> other ? SLATE : RENDER;
        };
    }
}
