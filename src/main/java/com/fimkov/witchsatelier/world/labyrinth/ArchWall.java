package com.fimkov.witchsatelier.world.labyrinth;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A place for a passage: the block in front of a plain piece of wall, three wide and three high, and the way that wall faces. */
public record ArchWall(BlockPos floor, Direction face) {
    /** The middle of the passage's sill, on the wall. */
    public Vec3 foot() {
        return Vec3.atBottomCenterOf(floor).subtract(face.getStepX() * 0.5, 0, face.getStepZ() * 0.5);
    }

    /** In front of the wall, so many blocks off it. */
    public Vec3 before(double off) {
        return foot().add(face.getStepX() * off, 0, face.getStepZ() * off);
    }

    /** Whether a passage can be drawn there: nothing on the wall, and room to stand before it. Changes nothing, only looks. */
    public static boolean fits(BlockGetter level, BlockPos floor, Direction face) {
        Direction in = face.getOpposite(), side = face.getClockWise();
        if (!level.getBlockState(floor.below()).isFaceSturdy(level, floor.below(), Direction.UP)) return false;
        for (int a = -1; a <= 1; a++) for (int y = 0; y < 3; y++) {
            BlockPos at = floor.relative(side, a).above(y), wall = at.relative(in);
            BlockState w = level.getBlockState(wall), f = level.getBlockState(at);
            if (!w.isSolidRender(level, wall) || w.hasBlockEntity()) return false;
            if (a == 0 || y > 0 ? !f.isAir() : !f.getCollisionShape(level, at).isEmpty() || !f.getFluidState().isEmpty()) return false;
        }
        return true;
    }

    /** The nearest such place within {@code reach} of that one, or null. */
    public static ArchWall near(BlockGetter level, BlockPos at, int reach, int height) {
        ArchWall best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-reach, -height, -reach), at.offset(reach, height, reach))) {
            double d = p.distSqr(at);
            if (d >= least || !level.getBlockState(p).isAir()) continue;
            for (Direction face : Direction.Plane.HORIZONTAL) if (d < least && fits(level, p, face)) {
                least = d;
                best = new ArchWall(p.immutable(), face);
            }
        }
        return best;
    }
}
