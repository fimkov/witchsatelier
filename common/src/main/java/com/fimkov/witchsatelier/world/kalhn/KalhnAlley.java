package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.entity.TownWays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * One of the narrow stairs of Kalhn between two of its streets, gone through from one end: where one stands at its mouth, and the way
 * in from there, step by step.
 */
public record KalhnAlley(Vec3 mouth, List<Vec3> way) {
    /** How near the houses have to stand, and for how much of the way through the mist on both sides. */
    private static final int NEAR = 4;
    private static final double BETWEEN = 0.5;
    private static volatile List<KalhnAlley> all;

    public KalhnAlley moved(double x, double y, double z) {
        return new KalhnAlley(mouth.add(x, y, z), way.stream().map(v -> v.add(x, y, z)).toList());
    }

    public double length() {
        double out = 0;
        for (int i = 1; i < way.size(); i++) out += way.get(i).distanceTo(way.get(i - 1));
        return out;
    }

    /** The place {@code part} of the way in, 0 to 1. */
    public Vec3 at(double part) {
        double left = length() * part;
        for (int i = 1; i < way.size(); i++) {
            double d = way.get(i).distanceTo(way.get(i - 1));
            if (left <= d && d > 0) return way.get(i - 1).lerp(way.get(i), left / d);
            left -= d;
        }
        return way.get(way.size() - 1);
    }

    /** The way one goes in it, level. */
    public Vec3 axis() { return way.get(way.size() - 1).subtract(way.get(0)).multiply(1, 0, 1).normalize(); }

    /** How far in somebody is who is there, 0 to 1, or below 0 if they are not in it. */
    public double in(Vec3 p) {
        double best = 2.6, out = -1, gone = 0, all = length();
        for (int i = 1; i < way.size(); i++) {
            Vec3 a = way.get(i - 1), b = way.get(i), ab = b.subtract(a).multiply(1, 0, 1);
            double d = a.distanceTo(b), t = ab.lengthSqr() < 1e-6 ? 0 : Math.max(0, Math.min(1, p.subtract(a).multiply(1, 0, 1).dot(ab) / ab.lengthSqr()));
            Vec3 c = a.lerp(b, t);
            double off = c.subtract(p).horizontalDistance();
            if (off < best && Math.abs(c.y - p.y) < 3) { best = off; out = (gone + d * t) / all; }
            gone += d;
        }
        // before its mouth or past its end one is not in it
        return out <= 0 || out >= 1 ? -1 : out;
    }

    // ------------------------------------------------------------------------------------------------ those of the town

    /** The alleys of the town in this world, or null as long as they are not worked out. */
    public static List<KalhnAlley> of(ServerLevel l) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        if (s == null) return null;
        List<KalhnAlley> known = known();
        return known == null ? null : known.stream().map(a -> a.moved(s.cx(), 0, s.cz())).toList();
    }

    /** They as they lie about the middle of the town, or null as long as they are not worked out. */
    public static List<KalhnAlley> known() {
        List<KalhnAlley> known = all;
        if (known == null) {
            KalhnPlan p = KalhnPlan.ifReady();
            if (p == null) return null;
            all = known = in(p);
        }
        return known;
    }

    /** Whether that place is in the town of this world. */
    public static boolean town(ServerLevel l, Vec3 p) {
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        return s != null && Math.hypot(p.x - s.cx(), p.z - s.cz()) < 96;
    }

    static List<KalhnAlley> in(KalhnPlan l) {
        List<KalhnAlley> out = new ArrayList<>();
        for (List<double[]> line : l.town.alleys()) for (boolean back : new boolean[]{false, true}) {
            List<double[]> on = back ? line.reversed() : line;
            BlockPos from = foot(l, on.get(0)), to = foot(l, on.get(on.size() - 1));
            if (from == null || to == null) continue;
            List<BlockPos> steps = TownWays.route(l, from, to, 0.8);
            if (steps.size() < 10 || steps.size() > on.size() * 1.8) continue;
            // where the mist lies houses have to stand close on both sides
            int between = 0, open = 0, n = 0;
            for (int i = steps.size() * 2 / 5; i < steps.size() * 9 / 10; i++) {
                BlockPos p = steps.get(i), last = steps.get(Math.max(0, i - 3)), next = steps.get(Math.min(steps.size() - 1, i + 3));
                Vec3 aside = new Vec3(last.getZ() - next.getZ(), 0, next.getX() - last.getX()).normalize();
                int walls = (wall(l, p, aside) ? 1 : 0) + (wall(l, p, aside.scale(-1)) ? 1 : 0);
                n++;
                if (walls == 2) between++;
                if (walls == 0) open++;
            }
            if (between < n * BETWEEN || open > 0) continue;
            List<Vec3> way = steps.stream().map(p -> new Vec3(p.getX() + 0.5, TownWays.floor(l, p), p.getZ() + 0.5)).toList();
            out.add(new KalhnAlley(way.get(0), way));
        }
        return List.copyOf(out);
    }

    private static BlockPos foot(KalhnPlan l, double[] at) {
        BlockPos p = TownWays.settle(l, BlockPos.containing(at[0], KalhnPlan.SEA + 1 + l.town.street(at[0], at[1]), at[1]));
        return p != null && l.open(p.above()) ? p : null;
    }

    private static boolean wall(KalhnPlan l, BlockPos p, Vec3 to) {
        for (int k = 1; k <= NEAR; k++) {
            BlockPos q = BlockPos.containing(p.getX() + 0.5 + to.x * k, p.getY() + 1, p.getZ() + 0.5 + to.z * k);
            if (!l.getBlockState(q).getCollisionShape(l, q).isEmpty() && !l.getBlockState(q.above()).getCollisionShape(l, q.above()).isEmpty()) return true;
        }
        return false;
    }
}
