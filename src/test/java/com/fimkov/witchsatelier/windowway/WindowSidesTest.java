package com.fimkov.witchsatelier.windowway;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The two sides of an opened wall: a hole from in front, the wall it was from behind
 * ({@link GapSide}); and things in flight let through into an open window ({@link ThrownThrough}).
 */
class WindowSidesTest {
    /** A wall window at (0, 65, 0) facing +z, radius 1.5, joined to window 2: it opened the block at (0, 65, -1). */
    private static final PortalFrame WALL = PortalFrame.of(1, new Vec3(0, 65, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), 1.5, 2);
    private static final BlockPos OPENED = new BlockPos(0, 65, -1);

    @Test
    void inFrontOfTheWindowItIsAHole() {
        assertFalse(GapSide.behind(Direction.SOUTH, OPENED, new Vec3(0.5, 65.9, 0.3)));
        // halfway into the hole, before the window carries her
        assertFalse(GapSide.behind(Direction.SOUTH, OPENED, new Vec3(0.5, 65.9, -0.4)));
        assertTrue(GapSide.inFront(Direction.SOUTH, OPENED, new Vec3(0.5, 65.9, 0.3)));
        assertFalse(GapSide.inFront(Direction.SOUTH, OPENED, new Vec3(0.5, 65.9, -0.4)));
    }

    @Test
    void pastItsBackFaceItIsTheWall() {
        // the opened block spans z -1..0; a player of width 0.6 against its back has her middle at z = -1.3
        assertTrue(GapSide.behind(Direction.SOUTH, OPENED, new Vec3(0.5, 65.9, -1.3)));
    }

    @Test
    void aFloorWindowIsAWallToWhoeverIsUnderIt() {
        // a floor window looking up opened the block at y 64..65; someone standing under it has her middle at 63.1
        BlockPos floor = new BlockPos(0, 64, 0);
        assertTrue(GapSide.behind(Direction.UP, floor, new Vec3(0.5, 63.1, 0.5)));
        assertFalse(GapSide.behind(Direction.UP, floor, new Vec3(0.5, 65.9, 0.5)));
    }

    @Test
    void aShotIntoTheOpeningIsLetThroughToWhatLiesBehind() {
        // an arrow from 3 blocks out strikes the wall behind the opened block, at z = -1
        assertTrue(ThrownThrough.intoWindow(List.of(WALL), new Vec3(0.2, 65.2, 3), new Vec3(0.2, 65.2, -1)));
    }

    @Test
    void shotsBesideOrShortOfTheOpeningStrikeAsEver() {
        // beside the disc and the blocks it opened
        assertFalse(ThrownThrough.intoWindow(List.of(WALL), new Vec3(3, 65.2, 3), new Vec3(3, 65.2, -0.2)));
        // something standing in front of the window
        assertFalse(ThrownThrough.intoWindow(List.of(WALL), new Vec3(0.2, 65.2, 3), new Vec3(0.2, 65.2, 1)));
        // from behind the wall, at its back
        assertFalse(ThrownThrough.intoWindow(List.of(WALL), new Vec3(0.2, 65.2, -4), new Vec3(0.2, 65.2, -1)));
    }

    @Test
    void aWindowJoinedToNothingLetsNothingThrough() {
        PortalFrame alone = WALL.withLink(-1);
        assertFalse(ThrownThrough.intoWindow(List.of(alone), new Vec3(0.2, 65.2, 3), new Vec3(0.2, 65.2, -1)));
    }

    @Test
    void aThingInFlightFacesTheWayItFlies() {
        // projectiles keep yaw from +z toward +x and pitch up positive
        float[] east = ThrownThrough.flightRot(new Vec3(1, 0, 0));
        assertEquals(90, east[0], 1e-4);
        assertEquals(0, east[1], 1e-4);
        float[] up = ThrownThrough.flightRot(new Vec3(0, 1, 1));
        assertEquals(0, up[0], 1e-4);
        assertEquals(45, up[1], 1e-4);
    }
}
