package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;

/** Server-side limits for the volume of crystal a glyph can leave behind. */
public final class PetrificationSettings {
    private PetrificationSettings() {}

    static double radius(SpellProgram spell) {
        return Math.min(maxRadius(), ServerConfig.get(ServerConfig.PETRIFICATION_BASE_RADIUS) + spell.radius() * 2.5 + spell.power() * 0.05);
    }

    private static int maxRadius() { return ServerConfig.get(ServerConfig.PETRIFICATION_MAX_RADIUS); }

    static int branches() { return ServerConfig.get(ServerConfig.PETRIFICATION_TENDRILS); }

    static int branchLength() { return ServerConfig.get(ServerConfig.PETRIFICATION_TENDRIL_LENGTH); }

    static double restorePadding() {
        return Math.max(0, maxRadius() - ServerConfig.PETRIFICATION_MAX_RADIUS.getDefault()) + (branches() == 0 ? 0 : branchLength());
    }
}
