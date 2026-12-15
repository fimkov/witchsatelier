package com.fimkov.witchsatelier.windowway;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Where someone coming out of a far window is set down. A window never sets a traveller down inside stone, in water or
 * in fire, and never down in its own hole: she comes out where the crossing leads, lifted onto the floor there when
 * that spot would have her feet in it, else a little and a block or two further out in front of the window; and if
 * none of them is free it does not open at all.
 *
 * <p>Two things used to drop her a block. Out of a floor window the crossing set her middle on the window's plane, so
 * her feet were most of a block down in the hole (whose stand-in blocks do not collide); she landed on the block under
 * it, behind the window. And where the far window is drawn lower over its floor than the near one, the mapped feet
 * were a little inside the floor: the server lifted her a whole block or not at all, a plain pair not even that, and the
 * client, stepping through ahead, set her down in the floor block, which does not hold up whoever is already inside
 * it, so she fell to the one below.</p>
 */
public final class ExitCheck {
    private ExitCheck() {}

    /** The most a traveller is lifted onto the floor in front of her: a slab, a stair, a floor laid a little higher. */
    public static final double MAX_LIFT = 1.0;

    /**
     * Where a traveller's feet come out of {@code to}, by geometry alone: her middle {@code mid} carried across, and
     * then, on a floor or a ceiling window, all of her out of the far hole (see {@link #upright}).
     */
    public static Vec3 arrival(PortalFrame from, PortalFrame to, Vec3 mid, double height) {
        Vec3 feet = PortalFrame.mapPoint(from, to, mid).subtract(0, height / 2, 0);
        return upright(to, feet, height);
    }

    /**
     * Out of a floor window her feet are set no lower than the face it is drawn on (a window's plane is that face), out
     * of a ceiling window her head no higher; out of a wall window she is where the crossing leads, as she went in.
     */
    public static Vec3 upright(PortalFrame to, Vec3 feet, double height) {
        Vec3 n = to.n();
        if (n.y > 0.5) {
            double surface = to.center().y;
            if (feet.y < surface) return new Vec3(feet.x, surface, feet.z);
        } else if (n.y < -0.5) {
            double surface = to.center().y;
            if (feet.y + height > surface) return new Vec3(feet.x, surface - height, feet.z);
        }
        return feet;
    }

    /**
     * The lowest height, from {@code body.minY} up to {@code maxLift} above it, at which {@code body} touches none of
     * {@code boxes}: the floor she stands on when her feet were a little inside it. NaN when no such height is free
     * (a ceiling, or a floor more than {@code maxLift} above her feet).
     */
    public static double settle(List<AABB> boxes, AABB body, double maxLift) {
        double lowest = body.minY;
        List<Double> tops = new ArrayList<>();
        tops.add(lowest);
        for (AABB b : boxes) if (b.maxY > lowest && b.maxY <= lowest + maxLift + 1e-7) tops.add(b.maxY);
        tops.sort(Double::compare);
        for (double y : tops) {
            AABB moved = body.move(0, y - lowest, 0);
            boolean hit = false;
            for (AABB b : boxes) if (b.intersects(moved)) { hit = true; break; }
            if (!hit) return y;
        }
        return Double.NaN;
    }

    /**
     * The feet position to set the traveller down at, or null when there is nowhere free. {@code feet} is where the
     * crossing leads ({@link #arrival}), {@code n} the far window's front.
     */
    public static Vec3 find(Level level, Entity who, Vec3 feet, Vec3 n) {
        Vec3 out = n.normalize();
        // out of a floor or a ceiling window, a step "in front" is up or down, which upright() already took care of
        Vec3[] tries = Math.abs(out.y) > 0.5 ? new Vec3[]{feet}
                : new Vec3[]{feet, feet.add(out.scale(0.4)), feet.add(out), feet.add(out.scale(2))};
        for (Vec3 at : tries) {
            Vec3 stood = onFloor(level, who, at);
            if (stood != null && free(level, who, stood)) return stood;
        }
        return null;
    }

    /**
     * {@code feet}, lifted onto the floor under it when her feet would be inside it; null when that is more than a lift.
     * A window's opened blocks are judged by where she is tried, not by where she still stands ({@link GapSide#centerOf}).
     */
    public static Vec3 onFloor(Level level, Entity who, Vec3 feet) {
        EntityDimensions d = who.getDimensions(who.getPose());
        AABB body = d.makeBoundingBox(feet);
        AABB around = body.expandTowards(0, MAX_LIFT, 0);
        List<AABB> boxes = new ArrayList<>();
        GapSide.triedAt(who, body.getCenter(), () -> {
            for (VoxelShape s : level.getBlockCollisions(who, around)) boxes.addAll(s.toAabbs());
            return null;
        });
        double y = settle(boxes, body, MAX_LIFT);
        return Double.isNaN(y) ? null : new Vec3(feet.x, y, feet.z);
    }

    public static boolean free(Level level, Entity who, Vec3 feet) {
        AABB box = who.getDimensions(who.getPose()).makeBoundingBox(feet);
        if (!GapSide.triedAt(who, box.getCenter(), () -> level.noCollision(who, box)) || level.containsAnyLiquid(box)) return false;
        return level.getBlockStates(box.deflate(1e-3)).noneMatch(ExitCheck::burns);
    }

    private static boolean burns(BlockState s) {
        return s.is(BlockTags.FIRE) || (s.is(BlockTags.CAMPFIRES) && s.hasProperty(CampfireBlock.LIT) && s.getValue(CampfireBlock.LIT));
    }
}
