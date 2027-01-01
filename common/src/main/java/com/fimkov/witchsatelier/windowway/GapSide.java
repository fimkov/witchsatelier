package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.compat.Ships;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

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

    /** A body tried at a place it does not stand ({@link ExitCheck}), and the middle it is tried with. */
    private record Tried(Entity who, Vec3 center) {}

    private static final ThreadLocal<Tried> TRIED = new ThreadLocal<>();

    /**
     * The middle a window's stand-in blocks judge {@code e} by: where it stands, or where {@link #triedAt} tries it.
     * One about to come out of a far window is still at the near one; judged from there, she may be behind the far
     * window's wall, which then shuts its own hole on her. For a block at {@code pos} of a ship, that is her middle
     * among the ship's blocks where they are kept.
     */
    public static Vec3 centerOf(Entity e, BlockPos pos) {
        Tried t = TRIED.get();
        Vec3 c = t != null && t.who() == e ? t.center() : e.getBoundingBox().getCenter();
        return Ships.frames == null ? c : toBlocks(e.level(), pos, c, 1f);
    }

    /** A point of the world as the block at {@code pos} has it: for a block of a ship, where the ship's blocks are kept. */
    public static Vec3 toBlocks(Level level, BlockPos pos, Vec3 p, float partialTick) {
        if (p.distanceToSqr(Vec3.atCenterOf(pos)) < 64 * 64) return p;
        var kept = Ships.toPlot(level, pos, partialTick, false);
        return kept == null ? p : kept.apply(p);
    }

    /** Runs {@code check} with the stand-in blocks judging {@code who} as if her middle were at {@code center}. */
    public static <T> T triedAt(Entity who, Vec3 center, Supplier<T> check) {
        Tried was = TRIED.get();
        TRIED.set(new Tried(who, center));
        try {
            return check.get();
        } finally {
            if (was == null) TRIED.remove();
            else TRIED.set(was);
        }
    }
}
