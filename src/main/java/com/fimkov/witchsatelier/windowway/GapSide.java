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

    /** How deep a window's hole is behind its plane: the one block of wall it opened. */
    public static final double HOLE = 1.0;

    /**
     * Whether {@code eye} lies in the hole a window {@code f} opened: behind its plane, no deeper than the opened block,
     * within its disc. No one stands there but one half way out of the window: from behind, the wall holds anyone off
     * past its back face, so an eye behind the wall is always deeper than that.
     */
    public static boolean inHole(PortalFrame f, Vec3 eye) {
        double side = f.side(eye);
        return side <= 0.01 && side > -HOLE && f.inPlane(eye) < f.discRadius();
    }

    /**
     * Whether an eye now at {@code eye} in a window's hole was set down there (a crossing came out of it a step short of
     * out) rather than stepped in from {@code last}, where it was a tick ago: one who walks into a hole from the front
     * is going in, not coming out, and was never more than a step away.
     */
    public static boolean setDownIn(PortalFrame f, Vec3 last, Vec3 eye) {
        return inHole(f, eye) && (last == null || last.distanceToSqr(eye) > 1);
    }
}
