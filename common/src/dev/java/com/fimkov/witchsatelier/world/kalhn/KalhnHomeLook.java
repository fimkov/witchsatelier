package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.TownWays;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.TrapDoorBlock;

import java.util.ArrayList;
import java.util.List;

/** Where to look into the houses of the town from, for the pictures: the eye and what it looks at, from the middle of the town. */
public final class KalhnHomeLook {
    private KalhnHomeLook() {}

    /**
     * Kinds 0 to 2 are families, old people and scholars, 3 to 8 the traders in their order, 9 the living room of a teacher.
     * Views 0 and 1 are below, 2 is upstairs, 3 the box of toys, 4 and 5 the floors above that.
     */
    public static double[] at(KalhnPlan plan, int kind, int view) {
        KalhnTown t = plan.town;
        KalhnTown.H best = null;
        int size = 0;
        for (KalhnRooms r : t.rooms) {
            if (kind > 8 || r.stair < 0 || r.kind == null || r.kind.ordinal() != Math.min(3, kind) || kind >= 3 && r.shop != kind - 2) continue;
            if (view == 3) { double[] q = toys(t, r.h); if (q != null) return q; }
            if (view > 3 && r.flights < view - 2) continue;
            if (r.wide * r.deep > size) { best = r.h; size = r.wide * r.deep; }
        }
        if (kind == 9) for (var a : t.ateliers) if (best == null || a.h().top - a.h().floor > best.top - best.floor) best = a.h();
        if (best == null || view == 3) return null;
        int y = best.floor + 1 + KalhnTown.STOREY * (view > 3 ? view - 2 : view == 2 || kind == 9 ? 1 : 0);
        if (y > best.top) return null;
        double[] eye = widest(t, best, y, -9);
        // the second time another way
        if (view == 1) eye = widest(t, best, y, eye[2]);
        WitchsAtelier.LOGGER.info("[visualcheck] home {} view {}: {} by {}, eye {} {} {}", kind, view, best.x1 - best.x0 - 1, best.z1 - best.z0 - 1, eye[0], y, eye[1]);
        return inside(eye, y, 0.65);
    }

    private static double[] inside(double[] eye, int y, double low) {
        double dx = Math.cos(eye[2]), dz = Math.sin(eye[2]);
        return look(eye[0] + 0.5 - dx * 0.12, y + 1.66, eye[1] + 0.5 - dz * 0.12, eye[0] + 0.5 + 4 * dx, y + low, eye[1] + 0.5 + 4 * dz);
    }

    /** The place in a storey with the widest view, and the way to look from there; not the way {@code first}, if there is one. */
    private static double[] widest(KalhnTown t, KalhnTown.H h, int y, double first) {
        double[] out = null;
        double most = -1;
        for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
            if (!t.get(x, y + 1, z).isAir() || t.get(x, y, z).isSolid() || t.get(x, y - 1, z).isAir()) continue;
            double[] far = new double[32];
            for (int k = 0; k < 32; k++) for (double d = 0.3; d < 12; d += 0.3) {
                int a = (int) Math.round(x + d * Math.cos(k * Math.PI / 16)), b = (int) Math.round(z + d * Math.sin(k * Math.PI / 16));
                if (a <= h.x0 || a >= h.x1 || b <= h.z0 || b >= h.z1 || !t.get(a, y + 1, b).isAir()) break;
                far[k] = d;
            }
            for (int k = 0; k < 32; k++) {
                double sum = 0, a = k * Math.PI / 16;
                for (int m = -5; m <= 5; m++) sum += Math.sqrt(far[k + m & 31]);
                if (first > -9 && Math.cos(a - first) > -0.3) continue;
                if (sum > most) { most = sum; out = new double[]{x, z, a}; }
            }
        }
        return out;
    }

    /** How many houses there are to look at, and how many pictures of one: the front and each storey. */
    public static int houses(KalhnPlan plan) { return plan.town.houses().size(); }

    public static int views(KalhnPlan plan, int n) { KalhnTown.H h = plan.town.houses().get(n); return 1 + (h.top - h.floor) / KalhnTown.STOREY; }

    /** The view of a front along its street. */
    public static final int ALONG = 9;

    /** Whether less than half of the front of this house is to be seen from anywhere before it, so that a second look at it is worth while. */
    public static boolean hidden(KalhnPlan plan, int n) { return front(plan.town, plan.town.houses().get(n), false).seen < 10; }

    private record Front(double[] eye, int seen) {}

    /** House {@code n}: view 0 is its front from the street, the others one storey each from below up. */
    public static double[] audit(KalhnPlan plan, int n, int view) {
        KalhnTown t = plan.town;
        KalhnTown.H h = t.houses().get(n);
        if (view == 0) WitchsAtelier.LOGGER.info("[visualcheck] kalhn: house {}", t.sizes().stream().filter(s -> s.startsWith(n + " ")).findFirst().orElse("?"));
        int y = h.floor + 1 + KalhnTown.STOREY * (view - 1);
        // a shop as one sees it who comes in at the door
        if (view == 1) for (KalhnRooms r : t.rooms) if (r.h == h && r.shop > 0) {
            Direction in = new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH}[h.side];
            double ex = h.doorX + 0.5 + 0.75 * in.getStepX(), ez = h.doorZ + 0.5 + 0.75 * in.getStepZ(), cx = (h.x0 + h.x1 + 1) / 2.0, cz = (h.z0 + h.z1 + 1) / 2.0;
            return look(ex, y + 1.75, ez, cx + in.getStepX(), y + 0.6, cz + in.getStepZ());
        }
        return view == 0 ? front(t, h, false).eye : view == ALONG ? front(t, h, true).eye : inside(widest(t, h, y, -9), y, 0.5);
    }

    /** From a free place out of doors, as far off and as straight before the front as the street lets one, on foot or up in the air. */
    private static Front front(KalhnTown t, KalhnTown.H h, boolean along) {
        Direction out = new Direction[]{Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH}[h.side];
        int high = Math.min(h.top + 3, h.floor + 14) - h.floor;
        double tx = out.getStepX() != 0 ? h.doorX + 0.5 : (h.x0 + h.x1 + 1) / 2.0, tz = out.getStepZ() != 0 ? h.doorZ + 0.5 : (h.z0 + h.z1 + 1) / 2.0, ty = h.floor + high * 0.45, most = -1e9;
        double[] eye = null;
        int best = 0;
        for (int a = along ? 1 : 2; a <= 16; a++) for (int b = -12; b <= 12; b++) for (int up = 0; up <= 14; up += up < 3 ? 1 : 3) {
            if (along && (Math.abs(b) < 2 * a || Math.abs(b) < 6)) continue;
            double x = tx + a * out.getStepX() + b * Math.abs(out.getStepZ()), z = tz + a * out.getStepZ() + b * Math.abs(out.getStepX()), y = (up == 0 ? Math.max(t.street(x - KalhnTown.C, z - KalhnTown.C) + 1.9, h.floor - 3) : h.floor + up) + 0.7;
            boolean free = true;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) free &= t.open((int) Math.floor(x + i * 0.9), (int) Math.floor(y), (int) Math.floor(z + j * 0.9));
            if (!free) continue;
            // how much of the front is seen from there
            int seen = 0;
            for (int p = -2; p <= 2; p++) for (int q = 0; q < 4; q++) {
                double wide = (out.getStepX() != 0 ? h.z1 - h.z0 : h.x1 - h.x0) / 2.0;
                double gx = (out.getStepX() != 0 ? tx : (h.x0 + h.x1 + 1) / 2.0 + p * wide / 2) + 0.7 * out.getStepX(), gz = (out.getStepZ() != 0 ? tz : (h.z0 + h.z1 + 1) / 2.0 + p * wide / 2) + 0.7 * out.getStepZ(), gy = h.floor + 1.5 + q * (high - 3) / 3.0;
                boolean clear = true;
                for (int s = 1; s < 40 && clear; s++) clear = t.open((int) Math.floor(x + (gx - x) * s / 40), (int) Math.floor(y + (gy - y) * s / 40), (int) Math.floor(z + (gz - z) * s / 40));
                if (clear) seen++;
            }
            // before all the door itself, both halves of it
            int door = 0;
            for (double q = 1.4; q < 3; q += 1.1) {
                double gx = h.doorX + 0.5 + 0.55 * out.getStepX(), gz = h.doorZ + 0.5 + 0.55 * out.getStepZ(), gy = h.floor + q;
                boolean clear = true;
                for (int s = 1; s < 60 && clear; s++) clear = t.open((int) Math.floor(x + (gx - x) * s / 60), (int) Math.floor(y + (gy - y) * s / 60), (int) Math.floor(z + (gz - z) * s / 60));
                if (clear) door++;
            }
            double d = Math.hypot(a, b), v = 9 * door + 3 * seen - Math.abs(d - 11) * 0.8 - Math.abs(Math.abs(b) - a * 0.4) * 0.4 - up * 0.7 - 14 * Math.max(0, Math.abs(ty - y) / d - 0.45);
            if (v > most) { most = v; eye = new double[]{x, y, z}; best = seen; }
        }
        if (eye == null) return new Front(null, 20);
        return new Front(look(eye[0], eye[1], eye[2], out.getStepX() != 0 ? tx : (h.x0 + h.x1 + 1) / 2.0, ty, out.getStepZ() != 0 ? tz : (h.z0 + h.z1 + 1) / 2.0), best);
    }

    /** The upper floors nobody can walk to from the door of their house, and how many there are at all. */
    public static List<String> shut(KalhnPlan plan) {
        List<String> out = new ArrayList<>();
        int all = 0;
        for (KalhnRooms r : plan.town.rooms) for (int k = 1; k <= r.flights; k++) {
            all++;
            Direction in = new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH}[r.h.side];
            BlockPos from = new BlockPos(r.h.doorX - KalhnTown.C, KalhnPlan.SEA + r.h.floor + 1, r.h.doorZ - KalhnTown.C).relative(in), to = at(r, r.stair, r.first + KalhnTown.STOREY, k);
            if (TownWays.route(plan, from, to, 0.5).isEmpty() || TownWays.route(plan, to, from, 0.5).isEmpty()) out.add("storey " + k + " of the house at " + from.toShortString());
        }
        WitchsAtelier.LOGGER.info("Kalhn: {} upper floors, {} of them shut", all, out.size());
        return out;
    }

    /** Of every hatter's shop how many tailor's tables one finds in it who comes in from the street. */
    public static List<Integer> tailors(KalhnPlan plan) {
        List<Integer> out = new ArrayList<>();
        for (KalhnRooms r : plan.town.rooms) if (r.shop == com.fimkov.witchsatelier.entity.TownTrades.HATTER) {
            r.storey(0);
            int n = 0;
            for (int i = 0; i < r.wide; i++) for (int j = 0; j < r.deep; j++) if (r.get(i, 0, j) != null && r.get(i, 0, j).is(com.fimkov.witchsatelier.registry.ModBlocks.TAILOR_TABLE.get())) {
                boolean free = false;
                for (int[] d : KalhnRooms.STEPS) free |= r.room(i + d[0], j + d[1]) && r.clear(i + d[0], j + d[1]);
                if (free) { n++; WitchsAtelier.LOGGER.info("Kalhn: a tailor's table at {}", at(r, i, j, 0)); }
            }
            out.add(n);
        }
        return out;
    }

    /** What is wrong with the houses as they are built and furnished: rooms without a window, blank fronts, holes in a ceiling, no room for a hat on the stairs, beds over a stairwell, herbs that hang on nothing. */
    public static List<String> flaws(KalhnPlan plan) {
        KalhnTown t = plan.town;
        KalhnHouse house = new KalhnHouse(t);
        List<String> out = new ArrayList<>();
        for (KalhnRooms r : t.rooms) {
            KalhnTown.H h = r.h;
            String at = " of house " + t.houses().indexOf(h) + " at " + (h.x0 - KalhnTown.C) + " " + (h.z0 - KalhnTown.C);
            for (int k = 0; k <= r.flights; k++) {
                int f = h.floor + k * KalhnTown.STOREY, all = 0;
                for (int side = 0; side < 4; side++) all += house.panes(h, side, f);
                // light over the door is light too
                if (k == 0 && house.pane(h.doorX, f + 3, h.doorZ)) all++;
                if (all == 0) out.add("no window in storey " + k + at);
                if (house.panes(h, h.side, f) == 0 && !shutters(t, h, f)) out.add("blank front, storey " + k + at);
                r.storey(k);
                for (int[] c : r.cells()) if (r.get(c[0], 0, c[1]).getBlock() instanceof BedBlock && !r.get(c[0], -1, c[1]).isSolid()) out.add("a bed over nothing, storey " + k + at);
                if (k == r.flights) continue;
                // three free over each step, over the foot of the stair and over the landing
                for (int n = -1; n <= KalhnTown.STOREY; n++) for (int y = 0; y < 3; y++) {
                    int i = n < 0 ? r.side() : r.stair, j = r.first + Math.max(0, n), foot = n < 0 ? 0 : Math.min(n + 1, KalhnTown.STOREY);
                    if (!r.free(i, foot + y, j) && !(y == 0 && r.bare(i, j))) out.add("low over step " + n + ", storey " + k + at + ": " + r.get(i, foot + y, j));
                }
            }
            for (int side = 0; side < 4; side++) windows(t, house, h, side, at, out);
            r.storey(0);
            for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) if (!t.get(x, h.top, z).is(Blocks.SPRUCE_PLANKS)) out.add("a hole in the ceiling" + at + ": " + t.get(x, h.top, z));
        }
        BlockPos.betweenClosedStream(KalhnPlan.bounds(0, 0)).forEach(p -> {
            if (plan.getBlockState(p).is(ModBlocks.HERB_BUNDLE.get()) && !plan.getBlockState(p.above()).isFaceSturdy(plan, p.above(), Direction.DOWN)) out.add("herbs in the air at " + p.toShortString() + " under " + plan.getBlockState(p.above()));
        });
        return out;
    }

    /** What is wrong with the windows in one wall: a stair across the glass, a view of nothing but a wall, glass behind a sill, one shutter alone; and on the front wide pieces with nothing in them. */
    private static void windows(KalhnTown t, KalhnHouse house, KalhnTown.H h, int side, String at, List<String> out) {
        Direction o = KalhnTown.WAYS[side];
        int from = side < 2 ? h.z0 : h.x0, to = side < 2 ? h.z1 : h.x1;
        for (int f = h.base; f + KalhnTown.STOREY <= h.top; f += KalhnTown.STOREY) {
            int bare = 0;
            for (int k = from + 1; k <= to; k++) {
                int x = KalhnHouse.wallX(h, side, k), z = KalhnHouse.wallZ(h, side, k), ox = x + o.getStepX(), oz = z + o.getStepZ();
                String here = o + " window at " + (x - KalhnTown.C) + " " + (f + 2) + " " + (z - KalhnTown.C) + at;
                boolean pane = k < to && house.pane(x, f + 2, z);
                if (pane) {
                    if (house.crossed(x, f + 2, f + 3, z, o)) out.add("a stair across the " + here);
                    if (house.wall(2 * x - ox, f + 2, 2 * z - oz) && house.wall(2 * x - ox, f + 3, 2 * z - oz)) out.add("something as high as the glass inside the " + here + ": " + t.get(2 * x - ox, f + 3, 2 * z - oz));
                    if (house.dead(h, x, f + 2, f + 3, z, o)) out.add("a wall before the " + here);
                    if (house.pane(x, f + 1, z) && !t.open(ox, f + 1, oz)) out.add("a sill before the glass of the " + here + ": " + t.get(ox, f + 1, oz));
                    if (f >= h.floor && hung(t, ox, f, oz, side, -1) != hung(t, ox, f, oz, side, 1)) out.add("one shutter alone at the " + here);
                }
                boolean plain = k < to && side == h.side && f >= h.floor && !pane && !house.timber(x, f + 2, z) && !t.get(x, f + 2, z).is(KalhnHouse.dressed(h));
                for (int y = 1; y < 4; y++) plain &= t.open(ox, f + y, oz);
                bare = plain ? bare + 1 : 0;
                if (bare == 5) out.add("a blank field of the front, storey " + (f - h.floor) / KalhnTown.STOREY + ", up to " + (x - KalhnTown.C) + " " + (z - KalhnTown.C) + at);
            }
        }
    }

    private static boolean hung(KalhnTown t, int x, int f, int z, int side, int s) {
        var q = t.get(x + (side < 2 ? 0 : s), f + 2, z + (side < 2 ? s : 0));
        return q != null && q.getBlock() instanceof TrapDoorBlock && q.getValue(TrapDoorBlock.OPEN);
    }

    /** Whether there are closed shutters on the front of this storey, or no place for as much as those: the wall of a neighbour or the earth before it. */
    private static boolean shutters(KalhnTown t, KalhnTown.H h, int f) {
        Direction o = KalhnTown.WAYS[h.side];
        int bare = 0;
        for (int k = h.side < 2 ? h.z0 + 1 : h.x0 + 1; k < (h.side < 2 ? h.z1 : h.x1); k++) {
            int x = (h.side == 0 ? h.x1 : h.side == 1 ? h.x0 : k) + o.getStepX(), z = (h.side == 2 ? h.z1 : h.side == 3 ? h.z0 : k) + o.getStepZ();
            if (t.get(x, f + 2, z) != null && t.get(x, f + 2, z).getBlock() instanceof TrapDoorBlock) return true;
            if (t.open(x, f + 2, z) && t.open(x, f + 3, z) && (f > h.floor || Math.abs(k - h.door) > 2)) bare++;
        }
        return bare < 2;
    }

    private static BlockPos at(KalhnRooms r, int i, int j, int k) { return new BlockPos(r.x(i, j) - KalhnTown.C, KalhnPlan.SEA + r.h.floor + 1 + KalhnTown.STOREY * k, r.z(i, j) - KalhnTown.C); }

    private static double[] toys(KalhnTown t, KalhnTown.H h) {
        for (int y = h.floor + 1; y < h.top; y += KalhnTown.STOREY) for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
            var s = t.get(x, y, z);
            if (!s.is(ModBlocks.TOY_BOX.get())) continue;
            Direction d = s.getValue(HorizontalDirectionalBlock.FACING);
            int ex = x + 2 * d.getStepX(), ez = z + 2 * d.getStepZ();
            if (t.get(ex, y + 1, ez).isAir() && t.get(x + d.getStepX(), y + 1, z + d.getStepZ()).isAir()) return look(ex + 0.5, y + 1.5, ez + 0.5, x + 0.5, y + 0.4, z + 0.5);
        }
        return null;
    }

    private static double[] look(double x, double y, double z, double tx, double ty, double tz) {
        return new double[]{x - KalhnTown.C, y + KalhnPlan.SEA, z - KalhnTown.C, tx - KalhnTown.C, ty + KalhnPlan.SEA, tz - KalhnTown.C};
    }
}
