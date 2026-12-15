package com.fimkov.witchsatelier.glyph.surface;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InkRubTest {
    private static final double R = 0.1;

    private static float[] line(float x0, float y0, float x1, float y1, int n) {
        float[] f = new float[n * 2];
        for (int i = 0; i < n; i++) {
            f[i * 2] = x0 + (x1 - x0) * i / (n - 1);
            f[i * 2 + 1] = y0 + (y1 - y0) * i / (n - 1);
        }
        return f;
    }

    private static double length(float[] p) {
        double d = 0;
        for (int i = 2; i + 1 < p.length; i += 2) d += Math.hypot(p[i] - p[i - 2], p[i + 1] - p[i - 1]);
        return d;
    }

    private static double total(List<float[]> pieces) {
        return pieces.stream().mapToDouble(InkRubTest::length).sum();
    }

    @Test
    void aDabCutsAStrokeInTwoAtTheCirclesEdge() {
        float[] stroke = line(-1, 0, 1, 0, 101);
        List<float[]> left = InkRub.cut(stroke, InkRub.dabs(new float[]{0, 0}, R), R);
        assertNotNull(left);
        assertEquals(2, left.size());
        float[] a = left.get(0), b = left.get(1);
        assertEquals(-1, a[0], 1e-6);
        assertEquals(-R, a[a.length - 2], 1e-5, "the first piece ends at the brush's edge");
        assertEquals(R, b[0], 1e-5, "the second piece starts at the brush's edge");
        assertEquals(1, b[b.length - 2], 1e-6);
        assertEquals(2 - 2 * R, total(left), 1e-5);
    }

    @Test
    void inkOutsideTheBrushIsLeftExactlyAsItWas() {
        float[] stroke = line(-1, 0, 1, 0, 101);
        List<float[]> left = InkRub.cut(stroke, InkRub.dabs(new float[]{0.5f, 0}, R), R);
        assertNotNull(left);
        for (int i = 0; i < stroke.length; i += 2) {
            if (Math.abs(stroke[i] - 0.5) <= R + 1e-6) continue;
            float x = stroke[i];
            boolean kept = left.stream().anyMatch(p -> {
                for (int j = 0; j < p.length; j += 2) if (p[j] == x && p[j + 1] == 0) return true;
                return false;
            });
            assertTrue(kept, "point at " + x + " should stay");
        }
        for (float[] p : left) for (int j = 0; j < p.length; j += 2) assertFalse(InkRub.under(p[j], p[j + 1], 0.5, 0, R - 1e-5));
    }

    @Test
    void aStrokeTheBrushMissesIsNotTouched() {
        float[] stroke = line(-1, 0.5f, 1, 0.5f, 21);
        assertNull(InkRub.cut(stroke, InkRub.dabs(new float[]{0, 0, 0.3f, 0}, R), R));
        float[] dot = {0.3f, 0.3f};
        assertNull(InkRub.cut(dot, InkRub.dabs(new float[]{0, 0}, R), R));
        assertEquals(List.of(), InkRub.cut(new float[]{0.02f, 0}, InkRub.dabs(new float[]{0, 0}, R), R));
    }

    @Test
    void aStrokeOfFewPointsIsCutWhereTheBrushCrossesItNotWhereItsPointsAre() {
        // a straight stroke of only two points: a test of its points alone would never reach the middle
        float[] stroke = {-1, 0, 1, 0};
        List<float[]> left = InkRub.cut(stroke, InkRub.dabs(new float[]{0, 0}, R), R);
        assertNotNull(left);
        assertEquals(2, left.size());
        assertEquals(2 - 2 * R, total(left), 1e-5);
    }

    @Test
    void aSweepLeavesNoInkBetweenItsPoints() {
        // a quick sweep sent as two far apart points still rubs out every line it passes
        float[] sweep = {-0.9f, 0, 0.9f, 0};
        float[] dabs = InkRub.dabs(sweep, R);
        for (int k = -8; k <= 8; k++) {
            float x = k * 0.1f;
            List<float[]> left = InkRub.cut(line(x, -0.5f, x, 0.5f, 11), dabs, R);
            assertNotNull(left, "line at " + x);
            assertEquals(2, left.size());
            assertEquals(1 - 2 * R, total(left), 2e-3, "line at " + x);
        }
    }

    @Test
    void aStrokeWhollyUnderTheBrushGoes() {
        assertEquals(List.of(), InkRub.cut(line(-0.05f, 0, 0.05f, 0, 6), InkRub.dabs(new float[]{0, 0}, R), R));
    }

    @Test
    void rubbingTheSamePlaceAgainTakesNothingMore() {
        float[] dabs = InkRub.dabs(new float[]{0, 0, 0.3f, 0.2f}, R);
        List<float[]> once = InkRub.cut(line(-1, 0.1f, 1, 0.1f, 51), dabs, R);
        assertNotNull(once);
        double after = total(once), again = 0;
        for (float[] p : once) {
            List<float[]> twice = InkRub.cut(p, dabs, R);
            again += twice == null ? length(p) : total(twice);
        }
        assertEquals(after, again, 1e-4);
    }

    @Test
    void theBrushIsTheRagsCircle() {
        assertTrue(InkRub.under(0.099, 0, 0, 0, R));
        assertFalse(InkRub.under(0.1, 0, 0, 0, R));
        assertFalse(InkRub.under(0.08, 0.08, 0, 0, R));
    }
}
