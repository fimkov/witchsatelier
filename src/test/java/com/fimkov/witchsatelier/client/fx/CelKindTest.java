package com.fimkov.witchsatelier.client.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CelKindTest {
    @Test
    void steppedOnItsHold() {
        CelKind k = CelKind.FLAME;
        assertEquals(k.frame(0, 20), k.frame(1, 20), "a drawing is held two ticks");
        assertEquals(0, k.frame(0, 20), "the intro first");
    }

    @Test
    void introLoopOutro() {
        CelKind k = CelKind.FLAME; // 1 intro, 5 loop, 2 outro, on 2s
        int life = 20;
        assertEquals(1, k.frame(2, life));
        assertEquals(5, k.frame(10, life));
        assertEquals(1, k.frame(12, life), "the loop wraps");
        assertEquals(6, k.frame(16, life), "the outro starts so it ends on the last tick");
        assertEquals(7, k.frame(19, life));
        assertEquals(7, k.frame(25, life), "never past the last drawing");
    }

    @Test
    void oncePlaysThrough() {
        CelKind k = CelKind.BURST;
        assertTrue(k.once());
        for (int age = 0; age < 40; age++) {
            int f = k.frame(age, 12);
            assertTrue(f >= 0 && f < k.frames);
        }
        assertEquals(k.frames - 1, k.frame(11, 12));
    }

    @Test
    void everyFrameInRange() {
        for (CelKind k : CelKind.values())
            for (int life = 1; life < 40; life++)
                for (int age = -2; age < 45; age++) {
                    int f = k.frame(age, life);
                    assertTrue(f >= 0 && f < k.frames, k + " age " + age + " life " + life + " gave " + f);
                }
    }
}
