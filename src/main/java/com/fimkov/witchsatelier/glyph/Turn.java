package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;

import java.util.function.UnaryOperator;

/**
 * How a set of blocks goes from one place to another: moved, and turned by quarter turns. Built from where a mod puts
 * a block and its neighbours, so it is exact however far the blocks go (a ship's are kept millions of blocks away) and
 * whatever rounding the mod's own turning of points has.
 */
public record Turn(BlockPos from, BlockPos to, Vec3i x, Vec3i y, Vec3i z) {
    /** The turn that puts each block where {@code way} does; {@code at} is one of the blocks. */
    public static Turn of(UnaryOperator<BlockPos> way, BlockPos at) {
        BlockPos o = way.apply(at);
        return new Turn(at.immutable(), o.immutable(), way.apply(at.east()).subtract(o), way.apply(at.above()).subtract(o), way.apply(at.south()).subtract(o));
    }

    public static Turn shift(Vec3i by) {
        return new Turn(BlockPos.ZERO, new BlockPos(by), new Vec3i(1, 0, 0), new Vec3i(0, 1, 0), new Vec3i(0, 0, 1));
    }

    /** A direction, turned. */
    public Vec3 turn(Vec3 v) {
        return new Vec3(x.getX() * v.x + y.getX() * v.y + z.getX() * v.z,
                x.getY() * v.x + y.getY() * v.y + z.getY() * v.z,
                x.getZ() * v.x + y.getZ() * v.y + z.getZ() * v.z);
    }

    public Direction turn(Direction d) {
        Vec3 v = turn(Vec3.atLowerCornerOf(d.getNormal()));
        return Direction.getNearest(v.x, v.y, v.z);
    }

    /** A point, moved and turned. */
    public Vec3 place(Vec3 p) {
        return Vec3.atCenterOf(to).add(turn(p.subtract(Vec3.atCenterOf(from))));
    }

    public BlockPos place(BlockPos p) {
        return BlockPos.containing(place(Vec3.atCenterOf(p)));
    }

    /** Where the face {@code plane} lies in on the block {@code on} goes. */
    public SurfacePlane plane(SurfacePlane plane, BlockPos on) {
        return SurfacePlane.of(place(on), turn(plane.face()));
    }
}
