package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;

/**
 * How fast a flight glyph on the soles carries its wearer, in blocks per tick. Every working glyph flies at
 * {@link #BASE}; three things a witch earns add to it: a neat glyph ({@link #neatness}), a ring wider than plain soles
 * hold ({@link #ringShare}: only reinforced soles have room for it, so the shoes themselves add nothing), and the habit
 * of the wind that grows with every block soared ({@link #habitShare}). Nothing flies faster than {@link #CAP},
 * whatever the ink. Rising and sinking go at three quarters of the flat speed, so they grow with it.
 */
public final class SoaringSpeed {
    private SoaringSpeed() {}

    /** 7.5 blocks a second: any boots glyph that flies at all. */
    public static final double BASE = 0.375;
    /** Up to 5 blocks a second more for a round ring, signs evenly set and cleanly drawn. */
    public static final double NEAT = 0.25;
    /** Up to 3.75 blocks a second more for a ring wider than plain soles hold (it fits only on reinforced soles). */
    public static final double RING = 0.1875;
    /** Up to 3.75 blocks a second more once the wind is a habit. */
    public static final double HABIT = 0.1875;
    /** 20 blocks a second, the most any shoes fly. */
    public static final double CAP = 1.0;

    /** Blocks soared before the habit is whole: forty kilometres. */
    public static final double HABIT_FULL = 40_000;
    /** The most one tick may add to the habit: a little over the fastest flight, so a jump through a window or a teleport adds nothing. */
    public static final double MAX_STEP = 1.25;

    // Below these a glyph earns nothing for that quality; at or above the upper bound it earns all of it.
    // Calibrated on simulated hands (SoleNeatnessTest): a steady hand reaches the upper bounds, and glyphs from a
    // shaking hand that still fly sit near the lower ones.
    static final double ROUND_FROM = 0.94, ROUND_TO = 0.985;
    static final double SYMMETRY_FROM = 0.80, SYMMETRY_TO = 0.96;
    static final double CLEAN_FROM = 0.62, CLEAN_TO = 0.82;

    /** Flight speed in blocks per tick. {@code neatness} and the habit share are in 0..1. */
    public static double blocksPerTick(double neatness, double ringShare, double soaredBlocks) {
        double v = BASE + NEAT * clamp01(neatness) + RING * clamp01(ringShare) + HABIT * habitShare(soaredBlocks);
        return Math.min(CAP, v);
    }

    /** Blocks per second, for text and tests. */
    public static double blocksPerSecond(double blocksPerTick) {
        return blocksPerTick * 20;
    }

    /**
     * How much of the habit's speed a witch who has soared {@code soaredBlocks} has earned, 0..1. It comes quickly at
     * first and slowly at the end: a quarter of the way there earns seven sixteenths, and forty kilometres earn it all.
     */
    public static double habitShare(double soaredBlocks) {
        if (!(soaredBlocks > 0)) return 0;
        double t = Math.min(1, soaredBlocks / HABIT_FULL);
        return 1 - (1 - t) * (1 - t);
    }

    /** What one tick of soaring adds to the habit: the distance flown, or nothing if it was a jump no flight makes. */
    public static double habitStep(double moved) {
        if (!(moved > 0) || moved > MAX_STEP) return 0;
        return moved;
    }

    /** The habit after one more tick of soaring, never past what it takes to make it whole. */
    public static double addHabit(double soaredBlocks, double moved) {
        double from = Math.max(0, Double.isFinite(soaredBlocks) ? soaredBlocks : 0);
        return Math.min(HABIT_FULL, from + habitStep(moved));
    }

    /**
     * How neat a glyph is for flight, 0..1, from how round its ring is, how evenly its signs sit around the middle,
     * and how cleanly they are drawn. Each is judged against what a careful hand manages; a glyph sloppy in any one
     * of them earns little, as the three are multiplied.
     */
    public static double neatness(double roundness, double symmetry, double signNeatness) {
        double ring = ramp(roundness, ROUND_FROM, ROUND_TO);
        double sym = ramp(symmetry, SYMMETRY_FROM, SYMMETRY_TO);
        double clean = ramp(signNeatness, CLEAN_FROM, CLEAN_TO);
        return Math.cbrt(ring * sym * clean);
    }

    /**
     * How much of the wide-ring speed a sole glyph earns, 0..1, from its ring's radius (in the joined soles' page units):
     * nothing up to the ring the plain soles' guide draws, all of it from close to the ring the reinforced soles' guide
     * draws. A ring that big only fits on reinforced soles, so the speed is the glyph's, not the shoes'.
     */
    public static double ringShare(double ringRadius) {
        double plain = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.OUTER_RADIUS
                * com.fimkov.witchsatelier.glyph.page.PageKind.Soles.PLAIN.guideScale();
        double wide = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.OUTER_RADIUS
                * com.fimkov.witchsatelier.glyph.page.PageKind.Soles.REINFORCED.guideScale();
        return ramp(ringRadius, plain * 1.02, wide * 0.97);
    }

    /**
     * {@link #ringShare(double)} for a forefoot seal beside a heel seal: nothing up to the ring the plain soles' guide
     * draws under the forefoot, all of it from close to the reinforced soles' one.
     */
    public static double toeRingShare(GlyphReading r) {
        if (r == null || r.ring() == null) return 0;
        double plain = com.fimkov.witchsatelier.glyph.page.PageKind.Soles.PLAIN.toeRadius();
        double wide = com.fimkov.witchsatelier.glyph.page.PageKind.Soles.REINFORCED.toeRadius();
        return ramp(r.ring().radius(), plain * 1.02, wide * 0.97);
    }

    /** {@link #ringShare(double)} of a reading (the joined soles' glyph); 0 without a ring. */
    public static double ringShare(GlyphReading r) {
        return r == null || r.ring() == null ? 0 : ringShare(r.ring().radius());
    }

    /** {@link #neatness(double, double, double)} of a reading; a glyph within a ring is only as neat as its sloppier ring. */
    public static double neatness(GlyphReading r) {
        if (r == null || r.ring() == null) return 0;
        double n = neatness(r.ring().roundness(), r.symmetry(), r.neatness());
        return r.core() != null ? Math.min(n, neatness(r.core())) : n;
    }

    private static double ramp(double x, double from, double to) {
        if (!Double.isFinite(x)) return 0;
        return clamp01((x - from) / (to - from));
    }

    private static double clamp01(double x) {
        return x > 0 ? Math.min(1, x) : 0;
    }
}
