package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.compat.Ships;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/**
 * Reaching through an opened Windowway. A witch in front of a window strikes, breaks, places and uses things on its
 * far side as if the far side stood right behind the disc: her reach counts the whole way, from her eye to the disc and
 * on from the far disc to the thing. Her client picks out what she looks at that way (WindowwayClient) and asks for it
 * with the game's own packets; the server's reach checks ({@code Player.canInteractWithBlock} and
 * {@code canInteractWithEntity}, see the PlayerReachMixin) let a request through when this says the thing is in reach
 * that way. Only a far side her client has as blocks of its own level is reached so: the game's packets name a block
 * or an entity of her own level. A far side her client has only as a snapshot (another dimension, or a place it is not
 * sent) is reached with payloads of our own instead ({@link FarHands}).
 * <p>
 * What she does there goes the way she looks through the pair, not the way she faces in the world: a block she sets
 * down faces her turned look, and a creature she strikes is knocked away from where her eye stands behind the far
 * window, as if she stood there ({@link #turned}). The server finds the pair a request came through by her look
 * ({@link #turnFor}); her client knows it from its pick.
 */
public final class ReachThrough {
    private ReachThrough() {}

    /**
     * How far outside a disc the line to a thing may pass and still count: a look through the very edge of the disc,
     * taken a tick late on the server, may cross the plane a little off.
     */
    static final double DISC_SLACK = 0.5;
    /** How much farther than the reach a window's middle may lie from the eye: its disc reaches out from its middle. */
    static final double WINDOW_SLACK = 8;

    /**
     * Whether something in {@code box} on the far side of {@code far} lies within {@code range} of an eye in front of
     * {@code near}, by a straight look through the disc: that is, whether the eye, carried through to stand behind the
     * far window as the view through the disc is drawn from, sees it through the far disc within {@code range}. A block of
     * the ship {@code out} is on is looked for where the ship's blocks are kept.
     */
    public static boolean through(PortalFrame near, PortalFrame out, Vec3 eye, AABB box, double range) {
        if (near.side(eye) <= 0) return false;
        PortalFrame far = out.by(box.getCenter());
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

    /** A pair of windows a look goes through: in at {@code near}, out of {@code far}. */
    public record Turn(PortalFrame near, PortalFrame far) {}

    /** The pair a player's look is turned through while something she does through it runs, on this thread. */
    private record Turning(Entity who, Turn turn) {}

    private static final ThreadLocal<Turning> TURNING = new ThreadLocal<>();

    /**
     * The pair of windows a player's look at {@code at} (a point of her own level) went through, when her client
     * picked it through one: a window near her, its far side within {@code range}, whose far disc the line from her
     * carried eye to it crosses, and whose turned look points at it more nearly than her own look points at it in the
     * world. Null when her own look finds it.
     */
    public static Turn turnFor(ServerPlayer p, Vec3 at, double range) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 straight = Ships.seen(level, at).subtract(eye);
        double best = straight.lengthSqr() < 1e-9 ? 1 : look.dot(straight.normalize());
        Turn out = null;
        for (WindowwayService.Seeing s : WindowwayService.seenBy(p, range + WINDOW_SLACK)) {
            if (s.dest().level() != level) continue;
            PortalFrame near = s.frame(), far = s.dest().frame();
            if (near.side(eye) <= 0) continue;
            PortalFrame by = far.by(at);
            Vec3 seen = PortalFrame.mapPoint(near, by, eye);
            Vec3 way = at.subtract(seen);
            if (way.lengthSqr() >= range * range || way.lengthSqr() < 1e-9) continue;
            // a face lying in the far window's own plane is still in front of it
            if (!crossesDisc(by, seen, at.add(by.n().scale(0.01)))) continue;
            double cos = PortalFrame.mapDir(near, by, look).dot(way.normalize());
            if (cos > best) {
                best = cos;
                out = new Turn(near, far);
            }
        }
        return out;
    }

    /**
     * Runs {@code action} with {@code p}'s look turned through {@code turn}: her yaw and pitch (and her head) are those
     * of her look carried out of the far window, and a blow she deals comes from her place carried there too (see
     * {@link #carried}). Her own look is back when it returns.
     */
    public static <T> T turned(Player p, Turn turn, Supplier<T> action) {
        float yRot = p.getYRot(), xRot = p.getXRot(), head = p.getYHeadRot();
        float[] yp = PortalFrame.look(turn.near(), turn.far(), p.getLookAngle());
        Turning before = TURNING.get();
        TURNING.set(new Turning(p, turn));
        p.setYRot(yp[0]);
        p.setXRot(yp[1]);
        p.setYHeadRot(yp[0]);
        try {
            return action.get();
        } finally {
            p.setYRot(yRot);
            p.setXRot(xRot);
            p.setYHeadRot(head);
            if (before == null) TURNING.remove();
            else TURNING.set(before);
        }
    }

    /**
     * Where a blow by {@code who} comes from, given her place {@code from} in the world: while she strikes through a
     * pair of windows, her place carried out of the far window, as the one struck sees her there.
     */
    public static Vec3 carried(Entity who, Vec3 from) {
        Turning t = TURNING.get();
        if (from == null || t == null || t.who() != who) return from;
        return PortalFrame.mapPoint(t.turn().near(), t.turn().far(), from);
    }
}
