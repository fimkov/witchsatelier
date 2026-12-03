package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ReachThrough#through}: whether something on a window's far side is within reach of an eye in front of it, the
 * way to the disc and on from the far disc counted together, and only by a look that passes through the disc.
 */
class ReachThroughTest {
    /** A wall window at x 0 facing +x (the eye stands at x > 0), disc radius 1.38. */
    private static final PortalFrame NEAR = PortalFrame.of(1, new Vec3(0, 65, 0.5), new Vec3(0, 1, 0), new Vec3(1, 0, 0), 1.5, 2);
    /** Its pair 100 blocks off, facing north (-z): the view through comes out of it going north. */
    private static final PortalFrame FAR = PortalFrame.of(2, new Vec3(100.5, 65, 50), new Vec3(0, 1, 0), new Vec3(0, 0, -1), 1.5, 1);
    private static final double REACH = 4.5 + 1;

    private static AABB block(int x, int y, int z) {
        return new AABB(x, y, z, x + 1, y + 1, z + 1);
    }

    @Test
    void aBlockJustOutsideTheFarWindowIsInReach() {
        // the eye 1.5 in front of the disc, the block 2 out from the far disc: 3.5 the whole way, 100 blocks off in the world
        Vec3 eye = new Vec3(1.5, 65, 0.5);
        assertTrue(ReachThrough.through(NEAR, FAR, eye, block(100, 64, 47), REACH));
    }

    @Test
    void theWholeWayCounts() {
        // 1.5 to the disc and 5 on from the far one: each alone is in reach, together they are not
        Vec3 eye = new Vec3(1.5, 65, 0.5);
        assertFalse(ReachThrough.through(NEAR, FAR, eye, block(100, 64, 44), 5.5));
        assertTrue(ReachThrough.through(NEAR, FAR, eye, block(100, 64, 44), 7));
        // and from farther back the same block goes out of reach
        assertFalse(ReachThrough.through(NEAR, FAR, new Vec3(3.5, 65, 0.5), block(100, 64, 47), 4));
    }

    @Test
    void onlyThroughTheDisc() {
        // close to the far window, but along its wall off to the side: no straight look through the disc meets it
        Vec3 eye = new Vec3(0.6, 65, 0.5);
        assertFalse(ReachThrough.through(NEAR, FAR, eye, block(94, 64, 49), 7));
        // nearer the window the same look, slanting through the disc, does
        assertTrue(ReachThrough.through(NEAR, FAR, eye, block(97, 64, 49), 7));
        // and nothing behind the far window's wall
        assertFalse(ReachThrough.through(NEAR, FAR, eye, block(100, 64, 51), REACH));
    }

    @Test
    void notFromBehindTheNearWindow() {
        assertFalse(ReachThrough.through(NEAR, FAR, new Vec3(-1.5, 65, 0.5), block(100, 64, 48), REACH));
    }

    @Test
    void aCreatureSeenSlantingThroughTheDisc() {
        // a creature off to the side of the far window, seen slanting through the disc
        Vec3 eye = new Vec3(0.8, 65.3, -0.3);
        AABB pig = new AABB(102.5, 64, 47, 103.4, 64.9, 47.9);
        assertTrue(ReachThrough.through(NEAR, FAR, eye, pig, 3 + 1));
    }
}
