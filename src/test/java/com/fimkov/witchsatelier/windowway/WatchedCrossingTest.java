package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link WatchedCrossing}: someone else walking through a pair, as a client that watches her sees it. Her place on
 * that client lags a few steps behind the server's; carried across the pair, it lies those few steps from where the
 * server set her down, inside the far window's hole, and not across the world.
 */
class WatchedCrossingTest {
    /** A wall window at (0, 65, 0) looking south (+z), and its partner 100 blocks off, at (100, 70, 50), looking east (+x). */
    private static final PortalFrame NEAR = PortalFrame.of(1, new Vec3(0, 65, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1.5, 2);
    private static final PortalFrame FAR = PortalFrame.of(2, new Vec3(100, 70, 50), new Vec3(0, 1, 0), new Vec3(1, 0, 0), 1.5, 1);
    private static final double HEIGHT = 1.8;

    /** Feet at {@code side} blocks in front of the near window, level with its middle. */
    private static Vec3 feetAt(double side) {
        return new Vec3(0.2, 65 - HEIGHT / 2, side);
    }

    @Test
    void aWatchersLaggingPlaceComesOutAFewStepsFromTheServers() {
        // the server carries her the tick her middle is an early step in front of the plane
        Vec3 server = WatchedCrossing.feet(NEAR, FAR, feetAt(0.1), HEIGHT);
        // the watcher still has her two steps back
        Vec3 watched = feetAt(0.5);
        assertTrue(watched.distanceTo(server) > 100, "left alone, she would slide across the world");
        Vec3 carried = WatchedCrossing.feet(NEAR, FAR, watched, HEIGHT);
        assertEquals(0.4, carried.distanceTo(server), 1e-9);
        // in the far window's hole, behind its plane, coming out of it toward where the server has her
        assertEquals(-0.5, FAR.side(carried.add(0, HEIGHT / 2, 0)), 1e-9);
        assertTrue(FAR.side(server.add(0, HEIGHT / 2, 0)) > FAR.side(carried.add(0, HEIGHT / 2, 0)));
    }

    @Test
    void seenThroughTheNearWindowSheStaysWhereSheWas() {
        // what the near window shows of the far side is that side mapped back: the carried place is where she stood
        Vec3 watched = feetAt(0.5);
        Vec3 carried = WatchedCrossing.feet(NEAR, FAR, watched, HEIGHT);
        Vec3 shown = WatchedCrossing.feet(FAR, NEAR, carried, HEIGHT);
        assertEquals(0, shown.distanceTo(watched), 1e-9);
    }

    @Test
    void herYawTurnsWithThePair() {
        // walking north (yaw 180) into the south-looking window, she comes out of the east-looking one walking east
        float turn = WatchedCrossing.turn(NEAR, FAR, 180, 0);
        assertEquals(90, turn, 0.05);
        float[] look = WatchedCrossing.look(NEAR, FAR, 180, 0);
        assertEquals(-90, look[0], 0.05);
        assertEquals(0, look[1], 0.05);
        // the same turn for any way she faces, so body, head and last tick's yaw all turn alike
        assertEquals(turn, WatchedCrossing.turn(NEAR, FAR, 135, 20), 0.05);
        assertEquals(turn, WatchedCrossing.turn(NEAR, FAR, -30, -40), 0.05);
    }

    @Test
    void onlyOneStillByTheWindowIsCarried() {
        assertTrue(WatchedCrossing.atWindow(NEAR, feetAt(0.5).add(0, HEIGHT / 2, 0)));
        assertTrue(WatchedCrossing.atWindow(NEAR, feetAt(-0.3).add(0, HEIGHT / 2, 0)));
        // seen nowhere near it on this client
        assertFalse(WatchedCrossing.atWindow(NEAR, feetAt(6).add(0, HEIGHT / 2, 0)));
        assertFalse(WatchedCrossing.atWindow(NEAR, new Vec3(5, 65, 0.5)));
        // already across (a thing this client carried itself)
        assertFalse(WatchedCrossing.atWindow(NEAR, FAR.center().add(1, 0, 0)));
    }
}
