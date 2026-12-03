package com.fimkov.witchsatelier.windowway;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Which side of a block of wall opened by a window a point lies on. In front of the face toward the window it is the
 * hole the window looks through; past the back face it is the wall it was.
 */
public final class GapSide {
    private GapSide() {}

    /** How far {@code point} lies out from the middle of the block at {@code pos}, along {@code front}. */
    public static double along(Direction front, BlockPos pos, Vec3 point) {
        return (point.x - pos.getX() - 0.5) * front.getStepX() + (point.y - pos.getY() - 0.5) * front.getStepY()
                + (point.z - pos.getZ() - 0.5) * front.getStepZ();
    }

    /** Whether {@code point} lies past the back face of the opened block, where the wall stands as it was. */
    public static boolean behind(Direction front, BlockPos pos, Vec3 point) {
        return along(front, pos, point) < -0.5;
    }

    /** Whether {@code point} lies in front of the opened block's face toward the window. */
    public static boolean inFront(Direction front, BlockPos pos, Vec3 point) {
        return along(front, pos, point) > 0.5;
    }
}
