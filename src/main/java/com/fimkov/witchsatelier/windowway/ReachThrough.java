package com.fimkov.witchsatelier.windowway;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Reaching through an opened Windowway. A witch in front of a window strikes, breaks, places and uses things on its
 * far side as if the far side stood right behind the disc: her reach counts the whole way, from her eye to the disc and
 * on from the far disc to the thing. Her client picks out what she looks at that way (WindowwayClient) and asks for it
 * with the game's own packets; the server's reach checks ({@code Player.canInteractWithBlock} and
 * {@code canInteractWithEntity}, see the PlayerReachMixin) let a request through when this says the thing is in reach
 * that way. Only a far side in her own dimension can be reached: the game's packets name a block or an entity of her
 * own level.
 */
public final class ReachThrough {
    private ReachThrough() {}

    /**
     * How far outside a disc the line to a thing may pass and still count: a look through the very edge of the disc,
     * taken a tick late on the server, may cross the plane a little off.
     */
    static final double DISC_SLACK = 0.5;
    /** How much farther than the reach a window's middle may lie from the eye: its disc reaches out from its middle. */
    private static final double WINDOW_SLACK = 8;

    /**
     * Whether something in {@code box} on the far side of {@code far} lies within {@code range} of an eye in front of
     * {@code near}, by a straight look through the disc: that is, whether the eye, carried through to stand behind the
     * far window as the view through the disc is drawn from, sees it through the far disc within {@code range}.
     */
    public static boolean through(PortalFrame near, PortalFrame far, Vec3 eye, AABB box, double range) {
        if (near.side(eye) <= 0) return false;
        Vec3 seen = PortalFrame.mapPoint(near, far, eye);
        if (box.distanceToSqr(seen) >= range * range) return false;
        for (Vec3 q : samples(box, seen, far.center())) if (crossesDisc(far, seen, q)) return true;
        return false;
    }

    /** Points of a box a look at it may be aimed at: its middle, its corners, and its points nearest the eye and the disc. */
    private static Vec3[] samples(AABB b, Vec3 eye, Vec3 disc) {
        return new Vec3[]{b.getCenter(), nearest(b, eye), nearest(b, disc),
                new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.maxX, b.minY, b.minZ), new Vec3(b.minX, b.maxY, b.minZ), new Vec3(b.maxX, b.maxY, b.minZ),
                new Vec3(b.minX, b.minY, b.maxZ), new Vec3(b.maxX, b.minY, b.maxZ), new Vec3(b.minX, b.maxY, b.maxZ), new Vec3(b.maxX, b.maxY, b.maxZ)};
    }

    private static Vec3 nearest(AABB b, Vec3 p) {
        return new Vec3(Math.clamp(p.x, b.minX, b.maxX), Math.clamp(p.y, b.minY, b.maxY), Math.clamp(p.z, b.minZ, b.maxZ));
    }

    /** Whether the line from {@code from}, behind {@code f}, to {@code to}, in front of it, passes through its disc. */
    private static boolean crossesDisc(PortalFrame f, Vec3 from, Vec3 to) {
        double a = f.side(from), b = f.side(to);
        if (a >= 0 || b <= 1e-6) return false;
        Vec3 at = from.add(to.subtract(from).scale(-a / (b - a)));
        return f.inPlane(at) <= f.discRadius() + DISC_SLACK;
    }

    /**
     * Whether a player reaches something in {@code box} of her own level within {@code range} through one of the
     * windows near her that she may see through, its far side loaded.
     */
    public static boolean reaches(ServerPlayer p, AABB box, double range) {
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(BlockPos.containing(box.getCenter()))) return false;
        Vec3 eye = p.getEyePosition();
        for (WindowwayService.Seeing s : WindowwayService.seenBy(p, range + WINDOW_SLACK)) {
            if (s.dest().level() != level) continue;
            if (through(s.frame(), s.dest().frame(), eye, box, range)) return true;
        }
        return false;
    }
}
