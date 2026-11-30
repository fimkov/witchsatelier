package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** {@link PortalFrame#crossing}: the crosshair line stopped where it passes through a window's disc. */
class PortalFrameCrossingTest {
    /** A wall window at (0, 65, 0) facing +z (the eye stands at z > 0), radius 1.5: disc radius 1.38. */
    private static final PortalFrame WALL = PortalFrame.of(1, new Vec3(0, 65, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1.5, 0);

    @Test
    void lineThroughTheMiddleStopsOnTheDisc() {
        Vec3 at = WALL.crossing(new Vec3(0, 65, 3), new Vec3(0, 65, -2), 1.0);
        assertNotNull(at);
        assertEquals(0, at.z, 1e-9);
        assertEquals(65, at.y, 1e-9);
    }

    @Test
    void slantedLineStopsWhereItMeetsThePlane() {
        // from (1, 65, 2) to (-1, 65, -2): crosses z = 0 at x = 0
        Vec3 at = WALL.crossing(new Vec3(1, 65, 2), new Vec3(-1, 65, -2), 1.0);
        assertNotNull(at);
        assertEquals(0, at.x, 1e-9);
    }

    @Test
    void lineBesideTheDiscIsLeftAlone() {
        // crosses the plane 2 blocks to the side, past the 1.38 disc: the wall around the window
        assertNull(WALL.crossing(new Vec3(2, 65, 2), new Vec3(2, 65, -1), 1.0));
    }

    @Test
    void aHalfOpenIrisStopsOnlyItsOpening() {
        // 1 block off centre: inside the full disc (1.38), outside a half-open iris (0.69)
        assertNotNull(WALL.crossing(new Vec3(1, 65, 2), new Vec3(1, 65, -1), 1.0));
        assertNull(WALL.crossing(new Vec3(1, 65, 2), new Vec3(1, 65, -1), 0.5));
    }

    @Test
    void targetsInFrontOrOnTheFaceAreLeftAlone() {
        // a block between the eye and the window, and the window's own face
        assertNull(WALL.crossing(new Vec3(0, 65, 3), new Vec3(0, 65, 1), 1.0));
        assertNull(WALL.crossing(new Vec3(0, 65, 3), new Vec3(0, 65, 0), 1.0));
        // looking at it from behind (the eye behind the plane)
        assertNull(WALL.crossing(new Vec3(0, 65, -3), new Vec3(0, 65, 2), 1.0));
    }
}
