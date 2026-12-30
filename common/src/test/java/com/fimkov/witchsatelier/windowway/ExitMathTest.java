package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Where a traveller comes out of a Windowway, by geometry and the collision boxes round the far window: always standing
 * on the far floor or at the height she went in at, never inside a block and never down in the far window's hole.
 */
class ExitMathTest {
    private static final double H = 1.8, W = 0.6;

    /** A window drawn on a block face as the game opens it: its plane is the face. */
    private static PortalFrame window(long id, Vec3 face, Vec3 n, Vec3 up, double r) {
        return PortalFrame.of(id, face, up, n, r, -1);
    }

    private static AABB body(Vec3 feet) {
        return new AABB(feet.x - W / 2, feet.y, feet.z - W / 2, feet.x + W / 2, feet.y + H, feet.z + W / 2);
    }

    /**
     * The ground round a far window: full blocks with tops at {@code floorTop} in a 9x9 square round {@code at}, all but
     * the blocks a floor window opened (they have no collision), plus a wall of blocks behind a wall window.
     */
    private static List<AABB> ground(PortalFrame far, int floorTop) {
        List<int[]> blocks = new ArrayList<>();
        Vec3 c = far.center(), n = far.n();
        int cx = (int) Math.floor(c.x), cz = (int) Math.floor(c.z);
        for (int x = cx - 4; x <= cx + 4; x++) for (int z = cz - 4; z <= cz + 4; z++) {
            blocks.add(new int[]{x, floorTop - 1, z});
            blocks.add(new int[]{x, floorTop - 2, z});
        }
        if (Math.abs(n.y) < 0.5) {
            // the wall the window is drawn on: the layer of blocks just behind its face
            for (int k = -4; k <= 4; k++) for (int y = floorTop; y <= floorTop + 4; y++) {
                if (n.x != 0) blocks.add(new int[]{(int) Math.round(c.x) - (n.x > 0 ? 1 : 0), y, cz + k});
                else blocks.add(new int[]{cx + k, y, (int) Math.round(c.z) - (n.z > 0 ? 1 : 0)});
            }
        }
        List<AABB> out = new ArrayList<>();
        for (int[] b : blocks) {
            // the blocks a window opened stand in for the wall but stop no one
            if (far.opens(new Vec3(b[0] + 0.5, b[1] + 0.5, b[2] + 0.5).add(n.scale(0.5)))) continue;
            out.add(new AABB(b[0], b[1], b[2], b[0] + 1, b[1] + 1, b[2] + 1));
        }
        return out;
    }

    /** What ExitCheck.find does at the spot the crossing leads to, without a level: lifted onto the floor, if need be. */
    private static Vec3 land(List<AABB> boxes, Vec3 arrival) {
        double y = ExitCheck.settle(boxes, body(arrival), ExitCheck.MAX_LIFT);
        return Double.isNaN(y) ? null : new Vec3(arrival.x, y, arrival.z);
    }

    private static void assertClear(List<AABB> boxes, Vec3 feet, String what) {
        AABB b = body(feet);
        for (AABB box : boxes) assertFalse(box.intersects(b), what + ": inside a block at " + feet + " (" + box + ")");
    }

    @Test
    void outOfAFloorWindowHerFeetAreOnItsFaceNotDownInTheHole() {
        // walking into a wall window, out of a floor window: her middle comes out on its plane
        PortalFrame wall = window(1, new Vec3(10, 65.5, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame floor = window(2, new Vec3(100.5, 70, 5.5), new Vec3(0, 1, 0), new Vec3(0, 0, -1), 1.8);
        for (double dy = -0.6; dy <= 0.6; dy += 0.3) {
            Vec3 mid = new Vec3(9.95, 65.5 + dy, 5.5 + dy / 2);
            Vec3 feet = ExitCheck.arrival(wall, floor, mid, H);
            assertTrue(feet.y >= 70 - 1e-9, "feet left in the hole: " + feet);
            assertTrue(floor.side(feet) >= -1e-9);
        }
    }

    @Test
    void outOfACeilingWindowHerHeadIsUnderItsFace() {
        PortalFrame wall = window(1, new Vec3(10, 65.5, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame ceiling = window(2, new Vec3(100.5, 80, 5.5), new Vec3(0, -1, 0), new Vec3(0, 0, 1), 1.8);
        Vec3 feet = ExitCheck.arrival(wall, ceiling, new Vec3(9.95, 65.5, 5.5), H);
        assertTrue(feet.y + H <= 80 + 1e-9, "head left in the ceiling: " + feet);
    }

    @Test
    void wallToLowerWallLandsOnTheFloorNotInIt() {
        // near window drawn 1.5 over its floor, far one (a door) only 1.0 over: the mapped feet are half a block in the far floor
        PortalFrame near = window(1, new Vec3(10, 65.5, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame door = window(2, new Vec3(200, 71.0, 5.5), new Vec3(1, 0, 0), new Vec3(0, 1, 0), 1.8);
        List<AABB> boxes = ground(door, 70);
        Vec3 mid = new Vec3(9.9, 64 + 0.9, 5.5); // she stands on her floor (top 64)
        Vec3 arrival = ExitCheck.arrival(near, door, mid, H);
        assertTrue(arrival.y < 70, "the far floor really is above the mapped feet here");
        Vec3 feet = land(boxes, arrival);
        assertNotNull(feet);
        assertEquals(70, feet.y, 1e-9, "she stands on the far floor");
        assertClear(boxes, feet, "door");
    }

    @Test
    void wallToHigherWallKeepsHerHeight() {
        PortalFrame near = window(1, new Vec3(10, 65.0, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame far = window(2, new Vec3(200, 71.5, 5.5), new Vec3(1, 0, 0), new Vec3(0, 1, 0), 1.8);
        List<AABB> boxes = ground(far, 70);
        Vec3 arrival = ExitCheck.arrival(near, far, new Vec3(9.9, 64.9, 5.5), H);
        Vec3 feet = land(boxes, arrival);
        assertNotNull(feet);
        assertEquals(arrival.y, feet.y, 1e-9, "a little above the far floor she keeps the height she went in at");
        assertTrue(feet.y >= 70);
    }

    @Test
    void settleLiftsOntoSlabsAndRefusesCeilingsAndCliffs() {
        List<AABB> floor = List.of(new AABB(0, 63, 0, 1, 64, 1), new AABB(1, 63, 0, 2, 64.5, 1));
        assertEquals(64.5, ExitCheck.settle(floor, body(new Vec3(1.2, 64.2, 0.5)), 1.0), 1e-9, "onto the slab-high block");
        assertEquals(64.0, ExitCheck.settle(floor, body(new Vec3(0.4, 63.7, 0.5)).move(-0.2, 0, 0), 1.0), 1e-9);
        assertEquals(65.0, ExitCheck.settle(floor, body(new Vec3(5, 65, 5)), 1.0), 1e-9, "a free spot stays as it is");
        List<AABB> low = List.of(new AABB(0, 63, 0, 1, 64, 1), new AABB(0, 65.5, 0, 1, 66.5, 1));
        assertTrue(Double.isNaN(ExitCheck.settle(low, body(new Vec3(0.5, 63.8, 0.5)), 1.0)), "no room under a low ceiling");
        List<AABB> cliff = List.of(new AABB(0, 63, 0, 1, 65.5, 1));
        assertTrue(Double.isNaN(ExitCheck.settle(cliff, body(new Vec3(0.5, 64.2, 0.5)), 1.0)), "more than a lift is no floor");
    }

    /**
     * Every way in, through every part of the disc: wall to wall at other heights, floor to wall, wall to floor, door to
     * wall. Wherever she comes out she is clear of every block and not below the far floor.
     */
    @Test
    void nowhereInTheDiscDropsHerABlock() {
        PortalFrame wallA = window(1, new Vec3(10, 65.5, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame doorA = window(2, new Vec3(30, 65.0, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.4);
        PortalFrame floorA = window(3, new Vec3(50.5, 64, 5.5), new Vec3(0, 1, 0), new Vec3(0, 0, -1), 1.8);
        PortalFrame wallB = window(4, new Vec3(200, 70.8, 5.5), new Vec3(1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame floorB = window(5, new Vec3(300.5, 70, 5.5), new Vec3(0, 1, 0), new Vec3(1, 0, 0), 1.8);
        PortalFrame[][] pairs = {{wallA, wallB}, {doorA, wallB}, {floorA, wallB}, {wallA, floorB}, {doorA, floorB}, {floorA, floorB}};
        int tried = 0, landed = 0;
        for (PortalFrame[] pair : pairs) {
            PortalFrame from = pair[0], to = pair[1];
            List<AABB> boxes = ground(to, 70);
            for (double a = -1.5; a <= 1.5; a += 0.25) for (double b = -1.5; b <= 1.5; b += 0.25) {
                Vec3 onPlane = from.center().add(from.u().scale(a)).add(from.v().scale(b));
                if (from.inPlane(onPlane) > from.discRadius()) continue;
                // her middle just through the plane, as a crossing sees her
                Vec3 mid = onPlane.subtract(from.n().scale(0.05));
                Vec3 arrival = ExitCheck.arrival(from, to, mid, H);
                Vec3 feet = land(boxes, arrival);
                tried++;
                if (feet == null) continue; // the server would try further out, or turn her away: never drop her
                landed++;
                String what = from.id() + "->" + to.id() + " at " + a + "," + b;
                assertClear(boxes, feet, what);
                if (to.n().y > 0.5) assertTrue(feet.y >= 70 - 1e-9, what + ": down in the floor window's hole at " + feet);
                else assertTrue(feet.y >= 70 - 1e-9, what + ": below the far floor at " + feet);
            }
        }
        assertTrue(landed > tried / 2, "most crossings should land: " + landed + " of " + tried);
    }

    @Test
    void lookingStraightUpAfterACrossingKeepsTheTopOfTheView() {
        PortalFrame wall = window(1, new Vec3(10, 65.5, 5.5), new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.8);
        PortalFrame floor = window(2, new Vec3(100.5, 70, 5.5), new Vec3(0, 1, 0), new Vec3(0, 0, -1), 1.8);
        // looking straight into the wall (east): out of the floor she looks up, the top of her view along the floor's up
        float[] yp = PortalFrame.look(wall, floor, new Vec3(1, 0, 0));
        assertEquals(-90, yp[1], 1e-3);
        Vec3 up = PortalFrame.mapDir(wall, floor, new Vec3(0, 1, 0));
        assertEquals(PortalFrame.yawPitch(up)[0], yp[0], 1e-3);
        // and a wall to a wall keeps a level look level
        PortalFrame wall2 = window(3, new Vec3(200, 70.5, 5.5), new Vec3(0, 0, 1), new Vec3(0, 1, 0), 1.8);
        assertEquals(0, PortalFrame.look(wall, wall2, new Vec3(1, 0, 0))[1], 1e-3);
    }
}
