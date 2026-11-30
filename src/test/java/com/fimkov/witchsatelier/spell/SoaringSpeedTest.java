package com.fimkov.witchsatelier.spell;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoaringSpeedTest {
    private static double bps(double neat, double ring, double soared) {
        return SoaringSpeed.blocksPerSecond(SoaringSpeed.blocksPerTick(neat, ring, soared));
    }

    @Test
    void theTargetNumbers() {
        assertEquals(7.5, bps(0, 0, 0), 1e-9, "any working glyph");
        assertEquals(12.5, bps(1, 0, 0), 1e-9, "a neat glyph adds 5");
        assertEquals(11.25, bps(0, 1, 0), 1e-9, "a ring wider than plain soles hold adds 3.75");
        assertEquals(11.25, bps(0, 0, SoaringSpeed.HABIT_FULL), 1e-9, "a whole habit adds 3.75");
        assertEquals(20, bps(1, 1, SoaringSpeed.HABIT_FULL), 1e-9, "all three reach the cap");
        assertEquals(10, bps(0.5, 0, 0), 1e-9);
    }

    @Test
    void nothingFliesPastTheCap() {
        assertTrue(SoaringSpeed.blocksPerTick(5, 5, 1e9) <= SoaringSpeed.CAP);
        assertEquals(SoaringSpeed.CAP, SoaringSpeed.BASE + SoaringSpeed.NEAT + SoaringSpeed.RING + SoaringSpeed.HABIT, 1e-12,
                "the three sources together are exactly the cap");
        assertEquals(7.5, bps(-3, -2, -100), 1e-9, "nothing takes away from the base");
        assertEquals(7.5, bps(Double.NaN, Double.NaN, Double.NaN), 1e-9);
    }

    @Test
    void habitComesQuicklyThenSlowly() {
        assertEquals(0, SoaringSpeed.habitShare(0), 1e-12);
        assertEquals(1, SoaringSpeed.habitShare(SoaringSpeed.HABIT_FULL), 1e-12);
        assertEquals(1, SoaringSpeed.habitShare(SoaringSpeed.HABIT_FULL * 3), 1e-12);
        assertEquals(7.0 / 16, SoaringSpeed.habitShare(SoaringSpeed.HABIT_FULL / 4), 1e-12);
        assertEquals(0.75, SoaringSpeed.habitShare(SoaringSpeed.HABIT_FULL / 2), 1e-12);
        double prev = 0, prevGain = Double.MAX_VALUE;
        for (int km = 4; km <= 40; km += 4) {
            double s = SoaringSpeed.habitShare(km * 1000);
            assertTrue(s > prev, "the habit always grows");
            assertTrue(s - prev < prevGain + 1e-12, "and each stretch adds less than the last");
            prevGain = s - prev;
            prev = s;
        }
        // the first kilometre already counts: nearly a fifth of a block a second
        assertTrue(bps(0, 0, 1000) - 7.5 > 0.18, "first kilometre adds " + (bps(0, 0, 1000) - 7.5));
    }

    @Test
    void habitAccumulatesFlightOnly() {
        double h = 0;
        for (int t = 0; t < 200; t++) h = SoaringSpeed.addHabit(h, 0.9);
        assertEquals(180, h, 1e-6, "two hundred ticks at 0.9 a tick");
        assertEquals(180, SoaringSpeed.addHabit(h, 0), 1e-9, "standing still adds nothing");
        assertEquals(180, SoaringSpeed.addHabit(h, 40), 1e-9, "a jump through a window adds nothing");
        assertEquals(180, SoaringSpeed.addHabit(h, Double.NaN), 1e-9);
        assertEquals(180, SoaringSpeed.addHabit(h, -1), 1e-9);
        assertEquals(180 + SoaringSpeed.MAX_STEP, SoaringSpeed.addHabit(h, SoaringSpeed.MAX_STEP), 1e-9, "the fastest flight still counts");
        assertTrue(SoaringSpeed.MAX_STEP > SoaringSpeed.CAP, "full speed must count towards the habit");
        assertEquals(SoaringSpeed.HABIT_FULL, SoaringSpeed.addHabit(SoaringSpeed.HABIT_FULL - 0.1, 1), 1e-9, "the habit stops growing once whole");
        assertEquals(1, SoaringSpeed.addHabit(Double.NaN, 1), 1e-9, "a broken value starts over");
    }

    @Test
    void neatnessNeedsAllThree() {
        assertEquals(1, SoaringSpeed.neatness(0.99, 1, 0.9), 1e-9);
        assertEquals(0, SoaringSpeed.neatness(0.80, 1, 0.9), 1e-9, "an egg of a ring");
        assertEquals(0, SoaringSpeed.neatness(0.99, 0.3, 0.9), 1e-9, "signs crowded to one side");
        assertEquals(0, SoaringSpeed.neatness(0.99, 1, 0.4), 1e-9, "scrawled signs");
        double half = SoaringSpeed.neatness((SoaringSpeed.ROUND_FROM + SoaringSpeed.ROUND_TO) / 2, 1, 1);
        assertEquals(Math.cbrt(0.5), half, 1e-9);
        assertTrue(SoaringSpeed.neatness(0.95, 0.85, 0.75) > SoaringSpeed.neatness(0.93, 0.8, 0.7));
    }

    @Test
    void onlyARingWiderThanPlainSolesHoldEarnsTheRingSpeed() {
        double plain = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.OUTER_RADIUS
                * com.fimkov.witchsatelier.glyph.page.PageKind.Soles.PLAIN.guideScale();
        double wide = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.OUTER_RADIUS
                * com.fimkov.witchsatelier.glyph.page.PageKind.Soles.REINFORCED.guideScale();
        assertEquals(0, SoaringSpeed.ringShare(plain), 1e-12, "the plain guide's ring earns nothing");
        assertEquals(0, SoaringSpeed.ringShare(plain * 0.5), 1e-12);
        assertEquals(1, SoaringSpeed.ringShare(wide), 1e-12, "the reinforced guide's ring earns it all");
        double mid = SoaringSpeed.ringShare((plain + wide) / 2);
        assertTrue(mid > 0.2 && mid < 0.8, "in between earns part: " + mid);
    }
}
