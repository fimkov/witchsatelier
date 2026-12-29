package com.fimkov.witchsatelier.client.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InkMathTest {
    @Test
    void bornStretchedSnapped() {
        float grow = 0.3f, snap = 0.5f;
        assertEquals(0, InkMath.head(0, grow), 1e-6, "born as a point");
        assertEquals(1, InkMath.head(grow, grow), 1e-6, "full length at grow");
        assertTrue(InkMath.head(0.1f, grow) > 0.1f / grow, "the head shoots out (ease-out)");
        assertEquals(0, InkMath.tail(0.4f, snap), 1e-6, "the tail holds until snap");
        assertEquals(1, InkMath.tail(1, snap), 1e-6, "nothing left at the end: it snaps, not fades");
        float last = -1;
        for (int i = 0; i <= 20; i++) {
            float t = InkMath.tail(i / 20f, snap);
            assertTrue(t >= last && t <= InkMath.head(i / 20f, grow) + 1e-6, "the tail never passes the head");
            last = t;
        }
    }

    @Test
    void taperedToPoints() {
        for (int mode : new int[]{InkMath.SPEAR, InkMath.HEAD}) {
            assertEquals(0, InkMath.taper(mode, 0), 1e-6);
            assertEquals(0, InkMath.taper(mode, 1), 1e-6);
            float max = 0;
            for (int i = 0; i <= 100; i++) max = Math.max(max, InkMath.taper(mode, i / 100f));
            assertEquals(1, max, 0.03);
        }
        assertTrue(InkMath.taper(InkMath.BASE, 0.02f) > 0.5f, "a flame tongue is wide at its base");
        assertTrue(InkMath.taper(InkMath.HEAD, 0.8f) > InkMath.taper(InkMath.HEAD, 0.2f), "a burst line is wide toward its head");
    }

    @Test
    void steppedNoise() {
        assertEquals(InkMath.noise(7, 3, 11), InkMath.noise(7, 3, 11));
        boolean differs = false;
        for (int i = 0; i < 1000; i++) {
            float n = InkMath.noise(42, i, 5);
            assertTrue(n >= -1 && n <= 1.0001f);
            if (Math.abs(n - InkMath.noise(42, i, 6)) > 0.05f) differs = true;
        }
        assertTrue(differs, "the next step boils");
    }

    @Test
    void curlsWithoutGrowing() {
        float[] t = new float[(InkMath.CURVE_STEPS + 1) * 2];
        InkMath.curve(0, 0, t, 0);
        assertEquals(1, t[InkMath.CURVE_STEPS * 2], 1e-4, "no curl: a straight unit line");
        assertEquals(0, t[InkMath.CURVE_STEPS * 2 + 1], 1e-6);
        InkMath.curve(0, 4, t, 0);
        float len = 0;
        for (int i = 0; i < InkMath.CURVE_STEPS; i++)
            len += (float) Math.hypot(t[i * 2 + 2] - t[i * 2], t[i * 2 + 3] - t[i * 2 + 1]);
        assertEquals(1, len, 0.02, "a curl keeps its length");
        assertTrue(t[InkMath.CURVE_STEPS * 2] < 0.8f && t[InkMath.CURVE_STEPS * 2 + 1] > 0.2f, "and turns toward its bend side");
        float[] at = new float[2];
        InkMath.curveAt(t, 0, 0, at);
        assertEquals(0, at[0], 1e-6);
        InkMath.curveAt(t, 0, 1, at);
        assertEquals(t[InkMath.CURVE_STEPS * 2], at[0], 1e-6);
        InkMath.curve(0, -4, t, 0);
        assertTrue(t[InkMath.CURVE_STEPS * 2 + 1] < -0.2f, "a negative curl turns the other way");
    }
}
