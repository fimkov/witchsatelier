package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GapSide#inHole} and {@link GapSide#setDownIn}: an eye half way out of a window stands in its hole, and sees
 * out of it, for as long as it stands there; an eye behind the wall, or one walking into the hole from the front, does
 * not count as in it.
 */
class HoleEyeTest {
    /** A wall window at (0, 65, 0) looking south (+z), radius 1.5 (disc 1.38); the block it opened spans z -1 to 0. */
    private static final PortalFrame WALL = PortalFrame.of(1, new Vec3(0, 65, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1.5, 2);

    @Test
    void anEyeInTheOpenedBlockIsInTheHole() {
        assertTrue(GapSide.inHole(WALL, new Vec3(0, 65.2, -0.08)));
        assertTrue(GapSide.inHole(WALL, new Vec3(0.5, 64.6, -0.9)));
        assertTrue(GapSide.inHole(WALL, new Vec3(0, 65, 0)));
    }

    @Test
    void anEyeInFrontBehindTheWallOrBesideTheDiscIsNot() {
        assertFalse(GapSide.inHole(WALL, new Vec3(0, 65, 0.3)));
        // someone standing against the back of the wall: her middle a half width past its back face
        assertFalse(GapSide.inHole(WALL, new Vec3(0, 65, -1.3)));
        assertFalse(GapSide.inHole(WALL, new Vec3(1.6, 65, -0.2)));
    }

    @Test
    void setDownInTheHoleCountsWhileSteppingInDoesNot() {
        Vec3 inHole = new Vec3(0, 65.2, -0.08);
        // the server set her down there after a crossing made far off, or this is the first tick seen
        assertTrue(GapSide.setDownIn(WALL, new Vec3(120, 70, 40), inHole));
        assertTrue(GapSide.setDownIn(WALL, null, inHole));
        // she walked in from in front of it, a step a tick
        assertFalse(GapSide.setDownIn(WALL, new Vec3(0, 65.2, 0.15), inHole));
        // not in the hole at all
        assertFalse(GapSide.setDownIn(WALL, new Vec3(120, 70, 40), new Vec3(0, 65.2, 0.5)));
    }
}
