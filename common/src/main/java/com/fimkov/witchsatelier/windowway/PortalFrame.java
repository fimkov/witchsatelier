package com.fimkov.witchsatelier.windowway;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where a Windowway lies and where it looks. {@code tint} and {@code flags} are only what a client is told about it:
 * the colour its rim shows (-1 for a plain window, which shows its pair's colour) and what kind of window it is.
 *
 * <p>A window in a ship's wall lies in two places: its ink and its wall are kept in the ship's plot, far off, and it is
 * seen where the ship flies. Its frame is the one where it is seen, and {@code home} the same window where it is kept
 * (see {@link com.fimkov.witchsatelier.compat.Ships}); {@code home} is null for every other window.
 */
public record PortalFrame(long id, Vec3 center, Vec3 u, Vec3 v, Vec3 n, double radius, long link, int tint, byte flags, PortalFrame home) {
    /** A lasting window of the network: a Sill, a Kin, or a quiet one over its witch's count. */
    public static final int STATION = 1;
    /** A window that only visits its mark's Sill. */
    public static final int VISITOR = 2;
    /** It looks somewhere, but that place would take no one in now. */
    public static final int SHUT = 4;
    /** Held toward another Sill by a page. */
    public static final int TUNED = 8;
    /** Drawn in a labyrinth and looking out of it: it is full of mist, and whoever goes in comes out in the same city. Shut as well. */
    public static final int MIST = 16;

    public static final StreamCodec<ByteBuf, PortalFrame> CODEC = StreamCodec.of((buf, f) -> {
        buf.writeLong(f.id);
        Place.CODEC.encode(buf, f.kept().place());
        buf.writeFloat((float) f.radius);
        buf.writeLong(f.link);
        buf.writeInt(f.tint);
        buf.writeByte(f.flags);
        buf.writeBoolean(f.aboard());
        if (f.aboard()) Place.CODEC.encode(buf, f.place());
    }, buf -> {
        long id = buf.readLong();
        Place p = Place.CODEC.decode(buf);
        PortalFrame f = of(id, p.center, p.v, p.n, buf.readFloat(), buf.readLong()).withLook(buf.readInt(), buf.readByte());
        return buf.readBoolean() ? f.seenAt(Place.CODEC.decode(buf)) : f;
    });

    /** Where a window lies and which way it faces, and no more. */
    public record Place(Vec3 center, Vec3 v, Vec3 n) {
        public static final StreamCodec<ByteBuf, Place> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeDouble(p.center.x); buf.writeDouble(p.center.y); buf.writeDouble(p.center.z);
            buf.writeFloat((float) p.v.x); buf.writeFloat((float) p.v.y); buf.writeFloat((float) p.v.z);
            buf.writeFloat((float) p.n.x); buf.writeFloat((float) p.n.y); buf.writeFloat((float) p.n.z);
        }, buf -> new Place(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat())));
    }

    public Place place() {
        return new Place(center, v, n);
    }

    /** The same window, kept where it lies now and seen at {@code p}. */
    public PortalFrame seenAt(Place p) {
        PortalFrame at = of(id, p.center, p.v, p.n, radius, link);
        return new PortalFrame(id, at.center, at.u, at.v, at.n, radius, link, tint, flags, kept());
    }

    /** The window where its ink and its wall are: itself, but for one in a ship's wall. */
    public PortalFrame kept() {
        return home == null ? this : home;
    }

    /** Whether it is in a ship's wall. */
    public boolean aboard() {
        return home != null;
    }

    /** The window in whichever of its two places {@code p} is by: where a ship's blocks are kept, or where it is seen. */
    public PortalFrame by(Vec3 p) {
        return home != null && home.center.distanceToSqr(p) < center.distanceToSqr(p) ? home : this;
    }

    /** Whether the ship it is on flies more or less upright, so that up aboard is up in the world. */
    public boolean upright() {
        return home == null || movedDir(home, this, new Vec3(0, 1, 0)).y > 0.7;
    }

    /** Where a point by window {@code from} is by the same window at {@code to}: carried along with it, not through it. */
    public static Vec3 moved(PortalFrame from, PortalFrame to, Vec3 p) {
        return from == to ? p : to.center.add(movedDir(from, to, p.subtract(from.center)));
    }

    public static Vec3 movedDir(PortalFrame from, PortalFrame to, Vec3 d) {
        return from == to ? d : to.u.scale(d.dot(from.u)).add(to.v.scale(d.dot(from.v))).add(to.n.scale(d.dot(from.n)));
    }

    /** As {@link #moved}, for the feet of someone {@code height} tall, who stays upright whichever way the window turned. */
    public static Vec3 movedFeet(PortalFrame from, PortalFrame to, Vec3 feet, double height) {
        return from == to ? feet : moved(from, to, feet.add(0, height / 2, 0)).subtract(0, height / 2, 0);
    }

    public static PortalFrame of(long id, Vec3 center, Vec3 up, Vec3 n, double radius, long link) {
        Vec3 nn = n.normalize(), vv = up.normalize();
        return new PortalFrame(id, center, vv.cross(nn).normalize(), vv, nn, radius, link, -1, (byte) 0, null);
    }

    public PortalFrame withLink(long link) {
        return new PortalFrame(id, center, u, v, n, radius, link, tint, flags, home == null ? null : home.withLink(link));
    }

    public PortalFrame withLook(int tint, int flags) {
        return new PortalFrame(id, center, u, v, n, radius, link, tint, (byte) flags, home == null ? null : home.withLook(tint, flags));
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    /** Whether this is a window named by a mark, which shows its mark's colour and turns with an iris. */
    public boolean marked() {
        return tint >= 0;
    }

    /** The same window in the same place (on the same ship, wherever that has flown), whatever it looks at now. */
    public boolean samePlace(PortalFrame o) {
        if (o != null && (home != null || o.home != null)) return aboard() == o.aboard() && home.samePlace(o.home);
        return o != null && id == o.id && center.equals(o.center) && n.equals(o.n) && v.equals(o.v) && radius == o.radius;
    }

    public double side(Vec3 p) {
        return p.subtract(center).dot(n);
    }

    public double inPlane(Vec3 p) {
        Vec3 r = p.subtract(center);
        return r.subtract(n.scale(r.dot(n))).length();
    }

    public double discRadius() {
        return radius * 0.92;
    }

    public boolean opens(Vec3 face) {
        return Math.abs(side(face)) <= 0.02 && inPlane(face) <= discRadius() + 0.15;
    }

    /**
     * Where the straight line from {@code from} (in front of the window) to {@code to} (behind its plane) passes
     * through the window's disc, shrunk to {@code open} of its size (an iris part open); null where it does not.
     */
    public Vec3 crossing(Vec3 from, Vec3 to, double open) {
        double a = side(from), b = side(to);
        if (a <= 0 || b >= -0.01) return null;
        Vec3 at = from.add(to.subtract(from).scale(a / (a - b)));
        return inPlane(at) <= discRadius() * open ? at : null;
    }

    public boolean inOpening(Vec3 hit) {
        if (inPlane(hit) <= discRadius()) return true;
        if (home != null) return home.inOpening(moved(this, home, hit));
        BlockPos behind = BlockPos.containing(hit.subtract(n.scale(0.25)));
        return opens(Vec3.atCenterOf(behind).add(n.scale(0.5)));
    }

    public static Vec3 mapPoint(PortalFrame from, PortalFrame to, Vec3 p) {
        Vec3 r = p.subtract(from.center);
        return to.center.add(mapLocal(from, to, r));
    }

    public static Vec3 mapDir(PortalFrame from, PortalFrame to, Vec3 d) {
        return mapLocal(from, to, d);
    }

    private static Vec3 mapLocal(PortalFrame from, PortalFrame to, Vec3 r) {
        double a = r.dot(from.u), b = r.dot(from.v), c = r.dot(from.n);
        return to.u.scale(-a).add(to.v.scale(b)).add(to.n.scale(-c));
    }

    public static Quaternionf rotation(PortalFrame from, PortalFrame to) {
        Vec3 x = mapDir(from, to, new Vec3(1, 0, 0)), y = mapDir(from, to, new Vec3(0, 1, 0)), z = mapDir(from, to, new Vec3(0, 0, 1));
        Matrix3f m = new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z),
                new Vector3f((float) z.x, (float) z.y, (float) z.z));
        return m.getNormalizedRotation(new Quaternionf());
    }

    /**
     * Which way someone faces after going through, as yaw and pitch: her look carried across. Looking straight up or
     * down after the crossing (into a wall window, out of a floor one) the look alone gives no yaw; then the way her
     * head was up, carried across, says which way the top of her view points.
     */
    public static float[] look(PortalFrame from, PortalFrame to, Vec3 look) {
        Vec3 f = mapDir(from, to, look);
        float[] yp = yawPitch(f);
        if (f.x * f.x + f.z * f.z < 1e-6) {
            Vec3 up = mapDir(from, to, new Vec3(0, 1, 0));
            if (up.x * up.x + up.z * up.z > 1e-6) yp[0] = yawPitch(f.y > 0 ? up : up.scale(-1))[0];
        }
        return yp;
    }

    public static float[] yawPitch(Vec3 look) {
        double h = Math.sqrt(look.x * look.x + look.z * look.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(look.y, h));
        return new float[]{yaw, pitch};
    }
}
