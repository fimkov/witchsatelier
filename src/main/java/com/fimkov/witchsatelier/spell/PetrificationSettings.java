package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.config.ServerConfig;

/** Server-side limits for the volume of crystal a glyph can leave behind. */
public final class PetrificationSettings {
    private PetrificationSettings() {}

    /** Blood ink grows the crystal by half again, past the usual limit, and sends out more and longer branches. */
    static final double BLOOD_GROWTH = 1.5;

    static double radius(SpellProgram spell, boolean blood) {
        double r = ServerConfig.get(ServerConfig.PETRIFICATION_BASE_RADIUS) + spell.radius() * 2.5 + spell.power() * 0.05;
        return blood ? Math.min(maxRadius() * BLOOD_GROWTH, r * BLOOD_GROWTH) : Math.min(maxRadius(), r);
    }

    private static int maxRadius() { return ServerConfig.get(ServerConfig.PETRIFICATION_MAX_RADIUS); }

    static int branches(boolean blood) {
        int n = ServerConfig.get(ServerConfig.PETRIFICATION_TENDRILS);
        return blood ? (int) Math.round(n * BLOOD_GROWTH) : n;
    }

    static int branchLength(boolean blood) {
        int n = ServerConfig.get(ServerConfig.PETRIFICATION_TENDRIL_LENGTH);
        return blood ? (int) Math.round(n * BLOOD_GROWTH) : n;
    }

    static double restorePadding() {
        // room for a crystal grown in blood, the biggest there can be
        return Math.max(0, maxRadius() * BLOOD_GROWTH - ServerConfig.PETRIFICATION_MAX_RADIUS.getDefault())
                + (branches(true) == 0 ? 0 : branchLength(true));
    }
}
