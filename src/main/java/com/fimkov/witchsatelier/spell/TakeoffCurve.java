package com.fimkov.witchsatelier.spell;

/**
 * Vertical speed through a takeoff on enchanted shoes that starts in a fall: instead of one smooth pull out of the
 * fall (whose biggest change is the first tick, a shove), the shoes catch the fall, hold a beat as the witch winds
 * up, then a gust throws her up and eases out to the cruise climb. Speeds in blocks a tick, ticks from the moment
 * the shoes take hold.
 * <ul>
 *     <li>catch, 3 ticks: brake on an ease-out to nearly still;</li>
 *     <li>wind-up, 2 ticks: a small dip, then held (the impact frames show here);</li>
 *     <li>gust, 1 tick: the peak, 1.75 times the cruise climb, never above {@link SoaringSpeed#CAP};</li>
 *     <li>ease-out, 10 ticks: back toward the speed the player asks for.</li>
 * </ul>
 */
public final class TakeoffCurve {
    private TakeoffCurve() {}

    public static final int CATCH = 3, HOLD = 2, GUST_AT = CATCH + HOLD, EASE = 10, LENGTH = GUST_AT + 1 + EASE;
    /** A fall at least this fast (blocks a tick, downward) when the shoes take hold starts a takeoff. */
    public static final double FALL = -0.45;
    public static final double PEAK = 1.75;
    private static final double CAUGHT = -0.04, DIP = -0.07, HELD = -0.02, EASE_KEEP = 0.72;

    public static boolean starts(boolean onGround, double fallSpeed) {
        return !onGround && fallSpeed <= FALL;
    }

    /** The gust's climb for shoes whose cruise climb is {@code cruiseClimb}. */
    public static double peak(double cruiseClimb) {
        return Math.min(SoaringSpeed.CAP, PEAK * Math.max(0.2, cruiseClimb));
    }

    /** Vertical speed at tick {@code t} of a takeoff begun at fall speed {@code v0}, easing toward {@code want}. */
    public static double rise(int t, double v0, double peak, double want) {
        if (t < CATCH) {
            double u = (t + 1.0) / CATCH;
            double e = 1 - (1 - u) * (1 - u);
            return v0 + (CAUGHT - v0) * e;
        }
        if (t < GUST_AT) return t == CATCH ? DIP : HELD;
        if (t == GUST_AT) return peak;
        return want + (peak - want) * Math.pow(EASE_KEEP, t - GUST_AT);
    }
}
