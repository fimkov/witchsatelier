package com.fimkov.witchsatelier.spell;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TakeoffCurveTest {
    private static final double CRUISE = 0.375 * 0.75;

    @Test
    void onlyAFallStartsATakeoff() {
        assertTrue(TakeoffCurve.starts(false, -1.2));
        assertTrue(TakeoffCurve.starts(false, TakeoffCurve.FALL));
        assertFalse(TakeoffCurve.starts(false, -0.2), "a hop is not a fall");
        assertFalse(TakeoffCurve.starts(true, -1.2), "standing");
    }

    @Test
    void catchBrakesWithEaseOutAndNoShove() {
        double v0 = -1.5, peak = TakeoffCurve.peak(CRUISE);
        double prev = v0, prevStep = Double.MAX_VALUE;
        for (int t = 0; t < TakeoffCurve.CATCH; t++) {
            double v = TakeoffCurve.rise(t, v0, peak, CRUISE);
            assertTrue(v > prev, "slows the fall every tick");
            double step = v - prev;
            assertTrue(step < prevStep, "each brake step smaller than the last (ease-out)");
            prev = v;
            prevStep = step;
        }
        assertEquals(-0.04, prev, 1e-9, "nearly still at the end of the catch");
        assertTrue(TakeoffCurve.rise(0, v0, peak, CRUISE) < -0.5, "the first tick does not stop the fall dead");
    }

    @Test
    void windUpHoldsThenGustPeaks() {
        double peak = TakeoffCurve.peak(CRUISE);
        for (int t = TakeoffCurve.CATCH; t < TakeoffCurve.GUST_AT; t++) {
            double v = TakeoffCurve.rise(t, -1.5, peak, CRUISE);
            assertTrue(v < 0 && v > -0.1, "held almost still: " + v);
        }
        assertEquals(1.75 * CRUISE, TakeoffCurve.rise(TakeoffCurve.GUST_AT, -1.5, peak, CRUISE), 1e-9);
    }

    @Test
    void easesOutToTheWantedSpeed() {
        double peak = TakeoffCurve.peak(CRUISE);
        double prev = peak;
        for (int t = TakeoffCurve.GUST_AT + 1; t < TakeoffCurve.LENGTH; t++) {
            double v = TakeoffCurve.rise(t, -1.5, peak, CRUISE);
            assertTrue(v < prev && v > CRUISE, "falls back toward the cruise climb");
            prev = v;
        }
        assertEquals(CRUISE, prev, 0.01, "within a hundredth of the cruise climb when the curve ends");
        assertEquals(0, TakeoffCurve.rise(TakeoffCurve.LENGTH - 1, -1.5, peak, 0), 0.02, "close to hovering, if jump is let go (the usual easing takes it from there)");
    }

    @Test
    void peakNeverPassesTheCap() {
        assertEquals(SoaringSpeed.CAP, TakeoffCurve.peak(SoaringSpeed.CAP * 0.75), 1e-9);
        assertEquals(1.75 * 0.2, TakeoffCurve.peak(0), 1e-9, "a slow pair of shoes still gusts");
    }
}
