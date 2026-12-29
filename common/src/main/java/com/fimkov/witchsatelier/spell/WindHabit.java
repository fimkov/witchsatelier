package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.glyph.Techniques;
import com.fimkov.witchsatelier.registry.ModAttachments;
import net.minecraft.server.level.ServerPlayer;

/**
 * The habit of the wind: every block a witch soars on enchanted shoes, kept on the player (through death and
 * relogging) and sent to their client, which shows it on the shoes' tooltip. The speed it earns reaches the client
 * with the flight itself, so the client never decides it.
 */
public final class WindHabit {
    private WindHabit() {}

    /** How often, in blocks soared, the client hears of the habit while it grows. */
    static final double SYNC_EVERY = 100;

    public static double of(ServerPlayer p) {
        Double d = p.getData(ModAttachments.WIND_HABIT.get());
        return d == null || !Double.isFinite(d) ? 0 : Math.max(0, d);
    }

    public static void set(ServerPlayer p, double soared) {
        p.setData(ModAttachments.WIND_HABIT.get(), Math.max(0, Math.min(SoaringSpeed.HABIT_FULL, soared)));
        Techniques.sync(p);
    }

    /** Adds one tick of soaring, {@code moved} blocks; returns the habit after it. */
    public static double soared(ServerPlayer p, double moved) {
        double before = of(p), after = SoaringSpeed.addHabit(before, moved);
        if (after == before) return before;
        p.setData(ModAttachments.WIND_HABIT.get(), after);
        if (Math.floor(after / SYNC_EVERY) != Math.floor(before / SYNC_EVERY) || after >= SoaringSpeed.HABIT_FULL) Techniques.sync(p);
        return after;
    }
}
