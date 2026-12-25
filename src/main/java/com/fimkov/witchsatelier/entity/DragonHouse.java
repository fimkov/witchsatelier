package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the dragon makes of a house someone may be hiding in: whether a place is shut in by walls under a roof, and where its
 * openings are. It feels its way through the room in thought, a few blocks each tick.
 */
final class DragonHouse {
    /** A window or a door: the middle of it, just outside it, and where to stand to put an eye to it. */
    record Opening(Vec3 hole, Vec3 outside, Vec3 stand) {}

    private static final int CELLS = 140, ROOF = 10, WIDE = 3;
    /** It does not know to the block where someone is: the place itself first, then round about it. */
    private static final List<Vec3> ABOUT = new ArrayList<>(List.of(Vec3.ZERO));
    static {
        for (int far : new int[]{3, 6}) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            if (x != 0 || z != 0) ABOUT.add(new Vec3(x * far, 0, z * far));
    }

    private final LabyrinthDragonEntity dragon;
    private final DragonWay way;
    /** The place inside, once one was found. */
    Vec3 den;
    final List<Opening> openings = new ArrayList<>();

    private Vec3 asked;
    private boolean about;
    private int place, lastAsked;
    private BlockPos from;
    /** The room felt through so far, and all of the places before it that were no room. */
    private final Set<BlockPos> room = new HashSet<>(), outside = new HashSet<>();
    private final Deque<BlockPos> open = new ArrayDeque<>();

    DragonHouse(LabyrinthDragonEntity dragon, DragonWay way) {
        this.dragon = dragon;
        this.way = way;
    }

    /**
     * Whether there is a house at that place (or {@code about} it), its {@link #openings} found; null while it still thinks:
     * ask again next tick.
     */
    Boolean find(Vec3 at, boolean about) {
        int now = dragon.tickCount;
        if (asked == null || asked.distanceToSqr(at) > 9 || this.about != about || now - lastAsked > 3) {
            asked = at;
            this.about = about;
            place = 0;
            from = null;
            outside.clear();
        }
        lastAsked = now;
        int left = CELLS;
        while (left > 0) {
            if (from == null) {
                if (place >= (about ? ABOUT.size() : 1)) {
                    den = asked;
                    asked = null;
                    openings.clear();
                    return false;
                }
                den = asked.add(ABOUT.get(place++));
                left -= 6;
                enter();
                continue;
            }
            BlockPos p = open.poll();
            if (p == null) {
                asked = null;
                return true;
            }
            left--;
            if (room.size() > 900 || p.distManhattan(from) > 26 || !feel(p)) {
                outside.addAll(room);
                from = null;
            }
        }
        return null;
    }

    private void enter() {
        BlockPos p = BlockPos.containing(den.x, den.y + 0.2, den.z);
        if (!passes(p)) p = p.above();
        if (!passes(p) || outside.contains(p)) return;
        // no house without a roof: most places are done with here
        int k = 1;
        while (k <= ROOF && passes(p.above(k))) k++;
        if (k > ROOF) return;
        openings.clear();
        room.clear();
        open.clear();
        from = p;
        room.add(p);
        open.add(p);
    }

    /** On from one block of the room to those beside it. False when that leads to where it was no room. */
    private boolean feel(BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (room.contains(n) || !passes(n)) continue;
            room.add(n);
            if (d != Direction.DOWN && gap(n, d) && free(n, d)) {
                Vec3 hole = Vec3.atCenterOf(n), out = Vec3.atLowerCornerOf(d.getNormal());
                if (openings.stream().noneMatch(o -> o.hole.distanceTo(hole) < 1.6))
                    openings.add(new Opening(hole, hole.add(out.scale(0.9)), before(new Vec3(hole.x, den.y, hole.z), out)));
            } else if (outside.contains(n)) return false;
            else open.add(n);
        }
        return true;
    }

    /** The opening nearest to where it stands, taken from the list; or null. */
    Opening next() {
        Opening o = openings.stream().min(Comparator.comparingDouble(k -> k.stand.distanceToSqr(dragon.position()))).orElse(null);
        openings.remove(o);
        return o;
    }

    /** Where to stand to put its head to an opening: a neck's length off, nearer where the street is narrow. */
    private Vec3 before(Vec3 foot, Vec3 out) {
        for (double d : new double[]{7, 6, 5.5, 5, 4.5, 4}) {
            Vec3 at = way.standing(foot.add(out.x * d, 0, out.z * d), 3, 3);
            if (at != null) return at;
        }
        return foot.add(out.x * 7, 0, out.z * 7);
    }

    private boolean passes(BlockPos p) {
        ServerLevel level = (ServerLevel) dragon.level();
        return !level.isLoaded(p) || level.getBlockState(p).getVisualShape(level, p, CollisionContext.empty()).isEmpty();
    }

    /** A gap of up to three blocks each way: something shuts that block in on both sides across the way, and over or under it. */
    private boolean gap(BlockPos p, Direction way) {
        int held = 0;
        for (Direction.Axis a : Direction.Axis.values()) {
            if (a == way.getAxis()) continue;
            Direction one = Direction.get(Direction.AxisDirection.POSITIVE, a), two = one.getOpposite();
            int near = 1, far = 1;
            while (near <= WIDE && passes(p.relative(one, near))) near++;
            while (far <= WIDE && passes(p.relative(two, far))) far++;
            if (near + far - 1 <= WIDE) held++;
        }
        return held == 2;
    }

    private boolean free(BlockPos p, Direction way) {
        // an alley may be no wider than two
        for (int k = 1; k <= 2; k++) if (!passes(p.relative(way, k))) return false;
        // a corridor goes on between its walls; outside they end
        return !gap(p.relative(way, 2), way);
    }
}
