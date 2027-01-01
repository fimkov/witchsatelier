package com.fimkov.witchsatelier.windowway;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The part of the world round the far end of a Windowway that its far side is drawn from: the sections the client
 * meshes, and, inside them, the blocks a far-view snapshot carries. The server and the client work it out alike, so a
 * snapshot holds exactly the sections the client draws.
 */
public final class FarRegion {
    private FarRegion() {}

    /** How far beyond the far disc the far side is drawn, in blocks. */
    public static final int RADIUS = 30;

    /** A section of the region: its section coordinates, and how far its middle is from the far disc (nearest first). */
    public record Sec(int sx, int sy, int sz, double order) {
        public long key() {
            return FarSnapshotCodec.asLong(sx, sy, sz);
        }
    }

    /** The sections drawn round {@code far}, between the world's {@code minY} and {@code maxY} (exclusive), nearest first. */
    public static List<Sec> sections(PortalFrame far, int minY, int maxY) {
        Vec3 c = far.center();
        int r = RADIUS + 8;
        List<Sec> list = new ArrayList<>();
        for (int sx = floor16(c.x - r); sx <= floor16(c.x + r); sx++)
            for (int sy = floor16(c.y - r); sy <= floor16(c.y + r); sy++)
                for (int sz = floor16(c.z - r); sz <= floor16(c.z + r); sz++) {
                    if (sy * 16 + 15 < minY || sy * 16 >= maxY) continue;
                    Vec3 mid = new Vec3(sx * 16 + 8, sy * 16 + 8, sz * 16 + 8);
                    double d = mid.distanceTo(c);
                    if (d > RADIUS + 14 || far.side(mid) < -14) continue;
                    list.add(new Sec(sx, sy, sz, d));
                }
        list.sort((a, b) -> Double.compare(a.order(), b.order()));
        return list;
    }

    /**
     * Where the sections round a window on a ship under way are reckoned from: a grid point near its middle, so that
     * they are the same for some blocks of the ship's way, and the same on the server and the client.
     */
    public static Vec3 station(Vec3 at) {
        return new Vec3(Math.round(at.x / 8) * 8.0, Math.round(at.y / 8) * 8.0, Math.round(at.z / 8) * 8.0);
    }

    /** The sections of the world a ship passes by, round the {@link #station} of a window on it, nearest first. */
    public static List<Sec> passing(Vec3 station, int minY, int maxY) {
        int r = RADIUS + 8;
        List<Sec> list = new ArrayList<>();
        for (int sx = floor16(station.x - r); sx <= floor16(station.x + r); sx++)
            for (int sy = floor16(station.y - r); sy <= floor16(station.y + r); sy++)
                for (int sz = floor16(station.z - r); sz <= floor16(station.z + r); sz++) {
                    if (sy * 16 + 15 < minY || sy * 16 >= maxY) continue;
                    double d = new Vec3(sx * 16 + 8, sy * 16 + 8, sz * 16 + 8).distanceTo(station);
                    if (d <= RADIUS + 14) list.add(new Sec(sx, sy, sz, d));
                }
        list.sort((a, b) -> Double.compare(a.order(), b.order()));
        return list;
    }

    /** All sections, whatever the world's height: what the client draws from its own level, which knows its height. */
    public static List<Sec> sections(PortalFrame far) {
        return sections(far, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2);
    }

    /**
     * Whether a block is carried in a snapshot: everything the far side draws (within {@link #RADIUS} of the far disc,
     * in front of it) and a margin round it, so faces at the edge are culled and lit as they are in the world.
     * With no window ({@code far} null), what a ship passes by is carried whole: the plane moves through it.
     */
    public static boolean kept(PortalFrame far, int x, int y, int z) {
        if (far == null) return true;
        Vec3 c = far.center();
        double dx = x + 0.5 - c.x, dy = y + 0.5 - c.y, dz = z + 0.5 - c.z;
        if (dx * dx + dy * dy + dz * dz > (RADIUS + 2.0) * (RADIUS + 2.0)) return false;
        Vec3 n = far.n();
        return dx * n.x + dy * n.y + dz * n.z >= -1.5;
    }

    private static int floor16(double v) {
        return Math.floorDiv((int) Math.floor(v), 16);
    }
}
