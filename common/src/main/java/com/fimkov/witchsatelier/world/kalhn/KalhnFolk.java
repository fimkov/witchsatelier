package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWays;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.entity.TownWitchEntity.Stop;
import com.fimkov.witchsatelier.registry.ModEntities;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.fimkov.witchsatelier.entity.TownWitchEntity.*;

/**
 * Who lives in Kalhn: families, ateliers of a teacher and pupils under one roof, traders, old people, lamplighters,
 * and Nolnoa with Tartah in the Starry Sword. Everyone gets a bed that can be walked to, a day, and places to go that are
 * near their home, so that no street of the town is empty and nobody has to cross all of it.
 * All of it is worked out on the plan of the town, the middle of which is at 0 0 there.
 */
public final class KalhnFolk {
    /**
     * The register of the town, a letter for every house: a family, old people, a scholar, a teacher, or the number of the trade
     * ({@link com.fimkov.witchsatelier.entity.TownTrades}) of a shop.
     */
    private static final String REGISTER = "S4FTFE4FFEESES3F4521EE31EEFEFFFFFFSF1FETTSSEFFFFF3ESFEFESEFTTESFEEFFE34FEEFSSFFESFS4FFFEE6SS2F5ESFEE5F5F6F11FFF";
    /** How far, as {@link #far}, a child goes to school; and how many children play in one place. */
    private static final int SCHOOL = 75, PLAYMATES = 7;

    private static final class Home {
        final List<BlockPos> beds = new ArrayList<>();
        /** Behind the counter of its shop, and the places before it. */
        Stop counter;
        KalhnTown.Atelier atelier;
        KalhnRooms rooms;
        BlockPos step;
        float out;
        int used;
    }

    /** One of the people, before they are in a world. */
    static final class Person {
        final int seed, kin, atelier;
        int shop;
        List<Stop> day = List.of(), haunts = List.of();
        Person leader;
        boolean byHand;
        /** Whom it became, once in the world. */
        TownWitchEntity is;

        Person(int seed, int kin, int atelier) { this.seed = seed; this.kin = kin; this.atelier = atelier; }

        void live(List<Stop> day, List<Stop> haunts) { this.day = day; this.haunts = haunts; }

        void follow(Person who, boolean hand) { leader = who; byHand = hand; }
    }

    /** The people in a world, and where some of their places are there. */
    public record Settled(List<TownWitchEntity> all, List<Stop> lessons, List<Stop> greens, List<Stop> sellers) {}

    final List<Person> all = new ArrayList<>();

    /** How many people live in the town. */
    public int size() { return all.size(); }

    final List<Stop> lessons = new ArrayList<>(), paving = new ArrayList<>(), greens = new ArrayList<>(), benches = new ArrayList<>(), browse = new ArrayList<>(), sellers = new ArrayList<>(), corners = new ArrayList<>(), lamps = new ArrayList<>(), views = new ArrayList<>(), busy = new ArrayList<>(), rounds = new ArrayList<>();
    private final KalhnPlan l;
    private final KalhnTown town;
    private final Random r = new Random(11);
    private LongOpenHashSet reach;
    private int seeds = 1;
    private final Map<BlockPos, Integer> kinds = new HashMap<>();
    private final List<Stop> free = new ArrayList<>();

    KalhnFolk(KalhnPlan l) {
        this.l = l;
        town = l.town;
        places();
        List<Home> homes = homes();
        furnish(homes);
        // the seats of a class and the places at a counter stand only now
        reach = TownWays.flood(l, start(), REACH);
        for (Home h : homes) if (h.rooms.shop > 0) counter(h);
        people(homes);
        steps.clear();
    }

    private static List<Stop> moved(List<Stop> of, int cx, int cz) { return of.stream().map(s -> new Stop(s.from(), s.what(), s.at().offset(cx, 0, cz), s.yaw())).toList(); }

    /** Whether somebody is to go to this place in the grid of the plan. */
    boolean goes(int x, int y, int z) {
        BlockPos p = at(x, y, z);
        return all.stream().anyMatch(q -> q.day.stream().anyMatch(s -> s.at().equals(p)) || q.haunts.stream().anyMatch(s -> s.at().equals(p)));
    }

    /** Whoever cannot walk from their bed to one of their places, or not back again; for the checks. */
    public List<String> astray() {
        List<String> out = new ArrayList<>();
        for (Person p : all) {
            BlockPos head = p.day.get(0).at(), up = rise(head, head.relative(l.getBlockState(head).getValue(BedBlock.FACING).getOpposite()));
            List<Stop> to = new ArrayList<>(p.haunts);
            for (Stop s : p.day) if (s.what() != BED && s.what() != FOLLOW) to.add(s);
            to.stream().map(Stop::at).distinct().filter(q -> TownWays.route(l, up, q, 0.3).isEmpty() || TownWays.route(l, q, head, 1.6).isEmpty()).forEach(q -> out.add("from the bed at " + head.toShortString() + " to " + q.toShortString()));
        }
        return out;
    }

    /** Puts them all into the town whose middle is there, each where they are to be at this hour. */
    public Settled settle(ServerLevel w, int cx, int cz) {
        int[] q = town.landing(), t = town.lantern();
        BlockPos tower = at(t[0], t[1], t[2]).offset(cx, 0, cz), landing = at(q[0], q[1], q[2]).offset(cx, 0, cz);
        List<TownWitchEntity> out = new ArrayList<>();
        for (Person p : all) {
            TownWitchEntity e = p.is = ModEntities.TOWN_WITCH.get().create(w);
            e.setLook(p.seed, p.kin, p.atelier);
            if (p.shop != 0) e.shop(p.shop);
            e.live(moved(p.day, cx, cz), moved(p.haunts, cx, cz));
            e.town(tower, landing);
            e.moveTo(cx, 100, cz);
            out.add(e);
        }
        for (Person p : all) if (p.leader != null) p.is.follow(p.leader.is, p.byHand);
        for (TownWitchEntity e : out) w.addFreshEntity(e);
        for (TownWitchEntity e : out) e.settle();
        for (Person p : all) p.is = null;
        return new Settled(out, moved(lessons, cx, cz), moved(greens, cx, cz), moved(sellers, cx, cz));
    }

    /** Puts the ferry on the water before the gate; {@code farBell} is the bell on the pier it goes to, {@code run} blocks to the south. */
    public FerryEntity launch(ServerLevel w, int cx, int cz, int run, BlockPos farBell) {
        int[] b = town.bell(), f = town.ferry(), q = town.landing(), t = town.lantern();
        return FerryEntity.launch(w, at(f[0], f[1], f[2]).offset(cx, 0, cz), Direction.SOUTH, run, at(b[0], b[1], b[2]).offset(cx, 0, cz), farBell,
                at(t[0], t[1], t[2]).offset(cx, 0, cz), at(q[0], q[1], q[2]).offset(cx, 0, cz));
    }

    /** From the grid of the plan to the world. */
    private BlockPos at(int x, int y, int z) { return new BlockPos(x - KalhnTown.C, 62 + y, z - KalhnTown.C); }

    private boolean in(BlockPos p) { return reach.contains(p.asLong()); }

    /** The cell in this column one can get to from the market, near this height. */
    private BlockPos foot(BlockPos p, int about) {
        for (int dy : new int[]{0, 1, -1, 2, -2}) if (Math.abs(dy) <= about && in(p.above(dy))) return p.above(dy);
        return null;
    }

    /** How far the ground is level and open all round, up to {@code most} cells each way. */
    private int room(BlockPos p, int most) {
        for (int q = 1; q <= most; q++) for (int i = -q; i <= q; i++) for (int j = -q; j <= q; j++)
            if (Math.max(Math.abs(i), Math.abs(j)) == q && (!in(p.offset(i, 0, j)) || TownWays.floor(l, p.offset(i, 0, j)) != p.getY())) return q - 1;
        return most;
    }

    private static float yaw(Direction d) { return d.toYRot(); }

    private double middle(BlockPos p) { return Math.hypot(p.getX(), p.getZ()); }

    private static boolean apart(BlockPos p, List<Stop> from, double d) {
        for (Stop s : from) if (s.at().distSqr(p) < d * d) return false;
        return true;
    }

    /** From inside the gate all of the town is no further off than this. */
    private static final int REACH = 200;

    private BlockPos start() { return TownWays.settle(l, new BlockPos(1, 69, 84)); }

    private void places() {
        reach = TownWays.flood(l, start(), REACH);
        for (KalhnTown.Stall s : town.stalls) {
            BlockPos p = at(s.x(), s.g() + 1, s.z());
            if (!in(p)) continue;
            float face = s.s() > 0 ? 90 : -90;
            sellers.add(new Stop(0, SELL, p, face));
            kinds.put(p, s.kind());
            for (int dz = -1; dz <= 1; dz++) if (in(p.offset(-2 * s.s(), 0, dz))) browse.add(new Stop(0, BROWSE, p.offset(-2 * s.s(), 0, dz), -face));
        }
        BlockPos pav = at(town.pavilion[0], 7, town.pavilion[1]);
        if (in(pav)) {
            pav = in(pav.south()) ? pav.south() : pav;
            sellers.add(new Stop(0, SELL, pav, 0));
            kinds.put(pav, com.fimkov.witchsatelier.entity.TownTrades.CONTRAPTIONS);
            BlockPos front = at(town.pavilion[0], 7, town.pavilion[1] + 3);
            for (int i = -1; i <= 1; i++) if (in(front.offset(i, 0, 0))) browse.add(new Stop(0, BROWSE, front.offset(i, 0, 0), 180));
        }
        List<BlockPos> cells = new ArrayList<>();
        for (long k : reach.toLongArray()) {
            BlockPos p = BlockPos.of(k);
            if (town.walk(p.getX(), p.getZ()) && Math.abs(p.getY() - 63 - town.street(p.getX(), p.getZ())) < 1.3) cells.add(p);
        }
        cells.sort(Comparator.comparingLong(BlockPos::asLong));
        Collections.shuffle(cells, r);
        // one of the places to play is on the square
        for (BlockPos p : cells) if (greens.isEmpty() && middle(p) > 17 && middle(p) < 24 && room(p, 3) >= 3) greens.add(new Stop(0, PLAY, p, 0));
        for (BlockPos p : cells) {
            if (greens.size() < 9 && room(p, 3) >= (p.getZ() > 66 ? 3 : 2) && apart(p, greens, 22)) { greens.add(new Stop(0, PLAY, p, 0)); continue; }
            if (paving.size() < 26 && room(p, 1) >= 1 && l.open(p) && apart(p, greens, 7) && apart(p, paving, 10)) { paving.add(new Stop(0, SKETCH, p, 90 * r.nextInt(4))); continue; }
            Direction wall = null;
            for (Direction d : Direction.Plane.HORIZONTAL) if (TownWays.solid(l, p.relative(d)) && TownWays.solid(l, p.relative(d).above()) && in(p.relative(d.getOpposite())) && in(p.relative(d.getOpposite(), 2))) wall = d;
            if (benches.size() < 40 && wall != null && apart(p, benches, 9) && p.getY() == TownWays.floor(l, p) && BlockPos.betweenClosedStream(p.offset(-2, 0, -2), p.offset(2, 1, 2)).noneMatch(b -> l.getBlockState(b).getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) {
                BlockPos q = p.relative(wall.getClockWise());
                if (in(q) && q.getY() == TownWays.floor(l, q) && TownWays.solid(l, q.relative(wall)) && in(q.relative(wall.getOpposite())) && l.getBlockState(p.above(2)).isAir() && l.getBlockState(q.above(2)).isAir()) {
                    for (BlockPos b : new BlockPos[]{p, q}) {
                        l.set(b, Blocks.SPRUCE_SLAB.defaultBlockState());
                        benches.add(new Stop(0, BENCH, b, yaw(wall.getOpposite())));
                    }
                    continue;
                }
            }
            if (lamps.size() < 48 && apart(p, lamps, 8)) {
                BlockPos lamp = null;
                for (Direction d : Direction.Plane.HORIZONTAL) for (int y = 2; y <= 4; y++) if (l.getBlockState(p.relative(d).above(y)).is(Blocks.LANTERN)) lamp = p.relative(d);
                if (lamp != null) { lamps.add(new Stop(0, LAMPS, p, yaw(Direction.getNearest(lamp.getX() - p.getX(), 0, lamp.getZ() - p.getZ())))); continue; }
            }
            if (corners.size() < 90 && apart(p, corners, 9)) corners.add(new Stop(0, ABOUT, p, r.nextInt(360)));
            if (views.size() < 8 && middle(p) < 34 && apart(p, views, 10)) views.add(new Stop(0, LOOKOUT, p, (float) Math.toDegrees(Math.atan2(-p.getX(), p.getZ()))));
        }
        // where the town meets: the square round the tower and the main street down to the market, and the benches under the trees up there
        for (BlockPos p : cells) {
            double m = middle(p);
            if (!(m > 14 && m < 27 || p.getZ() > 26 && p.getZ() < 72 && Math.abs(p.getX() - KalhnTown.main(p.getZ())) < 3.2)) continue;
            if (l.getBlockState(p).is(Blocks.SPRUCE_SLAB) && m < 27) { if (apart(p, rounds, 1.9)) rounds.add(new Stop(0, BENCH, p, fromTree(p))); continue; }
            if (busy.size() < 44 && room(p, 1) >= 1 && apart(p, busy, 5)) busy.add(new Stop(0, ABOUT, p, r.nextInt(360)));
        }
        // a bench may have cut off a corner nobody had thought of
        reach = TownWays.flood(l, start(), REACH);
        for (List<Stop> all : List.of(corners, views, lamps, paving, greens, benches, busy, rounds)) all.removeIf(q -> !in(q.at()));
        WitchsAtelier.LOGGER.debug("Kalhn: {} cells on foot, {} sellers, {} at the stalls, {} lessons, {} greens, {} to draw at, {} benches, {} corners, {} lamps, {} views",
                reach.size(), sellers.size(), browse.size(), lessons.size(), greens.size(), paving.size(), benches.size(), corners.size(), lamps.size(), views.size());
    }

    /** With the back to the tree the bench goes round. */
    private static float fromTree(BlockPos p) {
        int[] t = p.getX() > 0 ? KalhnCourts.TREES[0] : KalhnCourts.TREES[1];
        return yaw(Direction.getNearest(p.getX() - t[0], 0, p.getZ() - t[1]));
    }

    private List<Home> homes() {
        List<Home> out = new ArrayList<>();
        int shut = 0;
        for (KalhnTown.H h : town.houses()) {
            if (h.beds.isEmpty()) continue;
            Home home = new Home();
            for (KalhnRooms q : town.rooms) if (q.h == h) home.rooms = q;
            for (KalhnTown.Atelier a : town.ateliers) if (a.h() == h) home.atelier = a;
            for (int[] b : h.beds) {
                BlockPos head = at(b[0], h.floor + 1 + (b.length > 4 ? b[4] : 0), b[1]), foot = head.offset(b[2], 0, b[3]);
                if (in(rise(head, foot)) && l.getBlockState(head).getBlock() instanceof BedBlock) home.beds.add(head);
            }
            if (home.beds.isEmpty()) { shut++; continue; }
            Direction out1 = new Direction[]{Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH}[h.side];
            home.step = foot(at(h.doorX, h.floor + 1, h.doorZ).relative(out1), 2);
            if (home.step == null) { shut++; continue; }
            home.out = yaw(out1);
            out.add(home);
        }
        Collections.shuffle(out, r);
        WitchsAtelier.LOGGER.debug("Kalhn: {} homes one can walk to, {} not", out.size(), shut);
        return out;
    }

    /** Where one gets up from a bed, as {@link TownWitchEntity} does it: from there they must be able to walk on. */
    private BlockPos rise(BlockPos head, BlockPos foot) {
        for (BlockPos p : new BlockPos[]{head, foot}) for (Direction d : Direction.Plane.HORIZONTAL) if (Math.abs(TownWays.floor(l, p.relative(d)) - head.getY()) <= 0.2) return p.relative(d);
        return head;
    }

    private Person person(int seed, int kin, int atelier) {
        Person e = new Person(seed, kin, atelier);
        all.add(e);
        return e;
    }

    /** The house of this trade with a bed left that is nearest to a stall, or null. */
    private Home merchant(List<Home> of, int trade, BlockPos stall) {
        Home best = null;
        for (Home h : of) if (h.rooms.shop == trade && h.used < h.beds.size() && (best == null || far(h.step, stall) < far(best.step, stall))) best = h;
        return best;
    }

    /** Further than this nobody goes but for their work, and how many steps it is to every place nearer by, for each house. */
    private static final int WALK = 130;
    private final Map<BlockPos, Long2IntOpenHashMap> steps = new HashMap<>();

    /** How many steps it is from a home to a place, which may be next door as the crow flies and yet round the whole hill. */
    private double far(BlockPos home, BlockPos to) {
        Long2IntOpenHashMap near = steps.computeIfAbsent(home, k -> {
            Long2IntOpenHashMap out = new Long2IntOpenHashMap();
            out.defaultReturnValue(-1);
            LongArrayFIFOQueue open = new LongArrayFIFOQueue();
            out.put(k.asLong(), 0);
            open.enqueue(k.asLong());
            while (!open.isEmpty()) {
                long at = open.dequeueLong();
                int n = out.get(at) + 1;
                if (n <= WALK) for (Direction d : Direction.Plane.HORIZONTAL) for (int dy = -1; dy <= 1; dy++) {
                    long q = BlockPos.offset(at, d.getStepX(), dy, d.getStepZ());
                    if (reach.contains(q) && out.putIfAbsent(q, n) == -1) open.enqueue(q);
                }
            }
            return out;
        });
        int n = near.get(to.asLong());
        return n >= 0 ? n : WALK + Math.sqrt(home.distSqr(to));
    }

    private Stop bed(Home h, int n, int from) { return new Stop(from, BED, h.beds.get(n), 0); }

    private static Stop from(int t, Stop s) { return new Stop(t, s.what(), s.at(), s.yaw()); }

    /** A few places not far from home for one to go round, each their own. */
    private List<Stop> haunts(BlockPos home, int stalls, int seats) {
        List<Stop> out = new ArrayList<>();
        for (int i = 0; i < stalls; i++) out.add(close(browse, home, 9));
        for (int i = 0; i < seats; i++) out.add(close(benches, home, 6));
        for (int i = 0; i < 4; i++) out.add(close(corners, home, 8));
        // and always some way toward the square or the main street, where the others are
        for (int i = 0; i < 2 && !busy.isEmpty(); i++) out.add(close(busy, home, 10));
        if (!rounds.isEmpty() && middle(home) < 50) out.add(close(rounds, home, 8));
        if (home.getY() > 80) out.add(close(views, home, 4));
        return out;
    }

    /** The nearest dozen lanterns belong to this one's round. */
    private List<Stop> withLamps(List<Stop> to, BlockPos home) {
        List<Stop> s = new ArrayList<>(lamps);
        s.sort(Comparator.comparingDouble(q -> far(home, q.at())));
        to.addAll(s.subList(0, Math.min(12, s.size())));
        return to;
    }

    /** One of the few nearest. */
    private Stop close(List<Stop> of, BlockPos by, int among) {
        List<Stop> s = new ArrayList<>(of);
        s.sort(Comparator.comparingDouble(q -> far(by, q.at())));
        return s.get(r.nextInt(Math.min(among, s.size())));
    }

    /** The nearest place to play that is not full yet. */
    private Stop green(BlockPos home) {
        Stop best = null;
        for (Stop s : greens) if (players.getOrDefault(s, 0) < PLAYMATES && (best == null || far(home, s.at()) < far(home, best.at()))) best = s;
        if (best == null) best = close(greens, home, 1);
        players.merge(best, 1, Integer::sum);
        return best;
    }

    private final Map<Stop, Integer> players = new HashMap<>();

    /** A grown one who looks as old as those who live in such a house. */
    private Person grown(boolean old) {
        int seed;
        do seed = seeds++ * 17 + 6; while (TownLook.of(seed, TownLook.GROWN, 0).old() != old);
        return person(seed, TownLook.GROWN, 0);
    }

    /**
     * Where children wait in the street for the one they go out with, each a step or two from the door. Were they still in the house
     * when the walk begins, they would try to get through its wall. The top of a lantern is no place for it.
     */
    private Stop wait(Home h, int from, int nth) {
        List<BlockPos> by = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(h.step.offset(-4, -2, -4), h.step.offset(4, 2, 4)))
            if (!p.equals(h.step) && in(p) && l.getBlockState(p).isAir() && town.walk(p.getX(), p.getZ()) && Math.abs(p.getY() - 63 - town.street(p.getX(), p.getZ())) < 1.3 && far(h.step, p) > 1) by.add(p.immutable());
        by.sort(Comparator.comparingDouble(p -> far(h.step, p)));
        return new Stop(from, ABOUT, by.isEmpty() ? h.step : by.get(Math.min(nth * 2, by.size() - 1)), h.out);
    }

    private void people(List<Home> homes) {
        // the ateliers: a teacher and three pupils in one house, two lessons a day and a walk through the town between them
        int a = 0;
        for (Home h : homes) {
            if (h.atelier == null) continue;
            BlockPos desk = at(h.atelier.stand()[0], h.atelier.h().floor + 1, h.atelier.stand()[1]);
            List<Stop> seats = new ArrayList<>();
            for (int[] s : h.atelier.seats()) { BlockPos p = at(s[0], h.atelier.h().floor + 1, s[1]); if (in(p)) seats.add(new Stop(0, STUDY, p, s[2])); }
            if (!in(desk) || h.beds.size() < 2 || seats.size() < 3) { WitchsAtelier.LOGGER.debug("Kalhn: an atelier will not do: {} beds, {} seats, desk {}", h.beds.size(), seats.size(), in(desk)); continue; }
            h.used = h.beds.size();
            Stop one = new Stop(0, LESSON, desk, h.atelier.yaw());
            lessons.add(one);
            Person teacher = person(seeds++ * 13 + 5, TownLook.GROWN, 0);
            teacher.live(List.of(bed(h, 0, 0), new Stop(700 + a * 90, DOORSTEP, h.step, h.out), from(1500, one), new Stop(5300, ABOUT, h.step, 0), from(8200, one), new Stop(11000, ABOUT, h.step, 0), bed(h, 0, 12700)), haunts(h.step, 2, 0));
            Person before = teacher;
            for (int k = 0; k < h.beds.size() - 1; k++) {
                Person p = person(seeds++, TownLook.CHILD, a % 4 + 1);
                // the far seats first, so that no one climbs over another
                Stop study = seats.remove(seats.size() - 1), later = k > 0 ? green(h.step) : close(paving, h.step, 4);
                Stop door = wait(h, 4950 + k * 40, k);
                p.live(List.of(bed(h, k + 1, 0), from(1200 + k * 60, study), door, new Stop(5450, FOLLOW, study.at(), 0), from(8100 + k * 40, study), from(10900, later), bed(h, k + 1, 12100 + k * 120)), List.of(door));
                p.follow(before, false);
                before = p;
            }
            // the other seats are for children of the town who come in the morning
            free.addAll(seats);
            a++;
        }
        // the traders: one keeps the shop at home, and of the houses nearest to the market another one stands at the stall
        for (Home h : homes) {
            if (h.rooms.shop == 0) continue;
            int t = 900 + r.nextInt(600);
            Person keeper = person(seeds++ * 7 + 3, TownLook.GROWN, 0);
            // without a counter to stand at they only work for the stalls, and go about by day
            if (h.counter != null) keeper.shop = h.rooms.shop;
            Stop work = h.counter != null ? from(t + 700, h.counter) : new Stop(t + 700, ABOUT, h.step, 0);
            keeper.live(List.of(bed(h, h.used, 0), new Stop(t, DOORSTEP, h.step, h.out), work, new Stop(10900 + r.nextInt(600), ABOUT, h.step, 0), bed(h, h.used++, 12600 + r.nextInt(700))), haunts(h.step, 0, 2));
        }
        for (Stop s : sellers) {
            Home h = merchant(homes, kinds.getOrDefault(s.at(), 0), s.at());
            if (h == null) continue;
            Person trader = person(seeds++ * 7 + 3, TownLook.GROWN, 0);
            trader.shop = h.rooms.shop;
            trader.live(List.of(bed(h, h.used, 0), from(900 + r.nextInt(500), s), bed(h, h.used++, 12400 + r.nextInt(500))), List.of());
        }
        // families: one parent goes about with the child by the hand, the other has a day of their own
        List<Home> families = of(homes, KalhnRooms.Kind.FAMILY);
        int[] heads = {4, 2, 0, 3, 2, 0};
        for (int n = 0; n < families.size(); n++) {
            // every third is out in the world, all round the town
            if (heads[n % 6] == 0) continue;
            Home h = families.get(n);
            int size = h.used = Math.min(h.beds.size(), heads[n % 6]), t = 1000 + r.nextInt(900);
            Person parent = grown(false);
            parent.live(List.of(bed(h, 0, 0), new Stop(t - 400, DOORSTEP, h.step, h.out), new Stop(t + 600, ABOUT, h.step, 0), bed(h, 0, 12500 + r.nextInt(600))), haunts(h.step, 2, 1));
            // the child lets go of the hand now and then: two who lost each other at a corner are not stuck there for half the day
            Stop door = wait(h, t, 0);
            for (int k = 0; k < Math.max(1, size - 2); k++) {
                Stop play = close(paving, h.step, 4), later = green(h.step);
                Person c = person(seeds++ * 3 + 2, TownLook.CHILD, 0);
                if (k == 0) c.live(List.of(bed(h, 1, 0), door, new Stop(t + 700, FOLLOW, h.step, 0), from(t + 2700, play), new Stop(t + 3600, FOLLOW, h.step, 0), from(6600 + r.nextInt(300), later), from(8900 + r.nextInt(300), play), new Stop(10300, FOLLOW, h.step, 0), bed(h, 1, 12000 + r.nextInt(400))), List.of(door));
                else c.live(List.of(bed(h, 2, 0), from(t + 200, school(h.step, play)), from(5300, play), from(6600, later), from(9200, play), from(10900, later), bed(h, 2, 12000 + r.nextInt(400))), List.of());
                c.follow(parent, true);
            }
            if (size > 2) grown(false).live(List.of(bed(h, size - 1, 0), new Stop(t + 200, ABOUT, h.step, 0), bed(h, size - 1, 12700 + r.nextInt(700))), haunts(h.step, 2, 2));
        }
        // the old and the scholars live alone, a few of the old by twos; one in each quarter of the town lights its lamps
        List<Home> quiet = of(homes, KalhnRooms.Kind.ELDER);
        quiet.addAll(of(homes, KalhnRooms.Kind.SCHOLAR));
        boolean[] lit = new boolean[4];
        for (int n = 0; n < quiet.size(); n++) {
            Home h = quiet.get(n);
            boolean old = h.rooms.kind == KalhnRooms.Kind.ELDER;
            h.used = old && n % 5 == 0 ? 2 : 1;
            int quarter = (h.step.getX() > 0 ? 1 : 0) + (h.step.getZ() > 0 ? 2 : 0);
            for (int k = 0; k < h.used; k++) {
                int t = 800 + r.nextInt(1500);
                boolean lamps = !old && !lit[quarter] && !this.lamps.isEmpty();
                List<Stop> day = new ArrayList<>(List.of(bed(h, k, 0), new Stop(t, DOORSTEP, h.step, h.out), new Stop(t + 700, ABOUT, h.step, 0)));
                if (lamps) { lit[quarter] = true; day.add(new Stop(11600, LAMPS, h.step, 0)); }
                day.add(bed(h, k, lamps ? 14200 : 12600 + r.nextInt(900)));
                if (k > 0) day.remove(1);
                grown(old).live(day, lamps ? withLamps(haunts(h.step, 2, 3), h.step) : haunts(h.step, 2, 3));
            }
        }
        shop();
        long kids = all.stream().filter(p -> p.kin == TownLook.CHILD).count();
        WitchsAtelier.LOGGER.debug("Kalhn: {} people, {} of them children", all.size(), kids);
    }

    /** The houses of such people, once round the tower. */
    private static List<Home> of(List<Home> homes, KalhnRooms.Kind kind) {
        List<Home> out = new ArrayList<>();
        for (Home h : homes) if (h.rooms.kind == kind) out.add(h);
        out.sort(Comparator.comparingDouble(h -> Math.atan2(h.step.getZ(), h.step.getX())));
        return out;
    }

    /** Every house for who lives in it, as the register has it. */
    private void furnish(List<Home> homes) {
        for (KalhnRooms q : town.rooms) {
            if (q.kind != null) continue;
            char who = REGISTER.charAt(town.houses().indexOf(q.h) % REGISTER.length());
            int trade = Character.isDigit(who) ? who - '0' : 0;
            KalhnRooms.Kind kind = trade > 0 ? KalhnRooms.Kind.TRADER : who == 'E' ? KalhnRooms.Kind.ELDER : who == 'S' ? KalhnRooms.Kind.SCHOLAR : KalhnRooms.Kind.FAMILY;
            Home h = null;
            for (Home o : homes) if (o.rooms == q) h = o;
            // where the walk to a bed turned out too narrow, once more in another way
            for (int n = 0; ; n++) {
                q.furnish(kind, trade);
                if (h == null || walks(h)) break;
                q.strip();
                if (n < 5) continue;
                WitchsAtelier.LOGGER.warn("Kalhn: no furniture would fit into the house at {}", h.step.toShortString());
                break;
            }
        }
    }

    /** Whether one gets from the door to every bed and back. */
    private boolean walks(Home h) { return h.beds.stream().noneMatch(b -> TownWays.route(l, h.step, b, 1.6).isEmpty() || TownWays.route(l, b, h.step, 1).isEmpty()); }

    /** Finds the place behind the counter of a shop, and those before it for the customers. */
    private void counter(Home h) {
        KalhnTown.H q = h.rooms.h;
        List<Stop> before = new ArrayList<>();
        for (int x = q.x0 + 1; x < q.x1; x++) for (int z = q.z0 + 1; z < q.z1; z++) {
            BlockPos p = at(x, q.floor + 1, z);
            BlockState s = l.getBlockState(p);
            if (!(s.getBlock() instanceof StallBlock)) continue;
            Direction to = s.getValue(StallBlock.FACING);
            BlockPos behind = p.relative(to.getOpposite());
            if (h.counter == null && s.getValue(StallBlock.PART) == 1 && in(behind)) h.counter = new Stop(0, SELL, behind, yaw(to));
            if (in(p.relative(to)) && !(l.getBlockState(p.relative(to)).getBlock() instanceof com.fimkov.witchsatelier.block.StoolBlock)) before.add(new Stop(0, BROWSE, p.relative(to), yaw(to.getOpposite())));
        }
        if (h.counter == null) WitchsAtelier.LOGGER.debug("Kalhn: nobody can stand behind the counter of the house at {}", h.step.toShortString());
        else browse.addAll(before);
    }

    /** A free seat in the nearest atelier, or something else where there is none near. */
    private Stop school(BlockPos home, Stop or) {
        free.sort(Comparator.comparingDouble(q -> far(home, q.at())));
        return free.isEmpty() || far(home, free.get(0).at()) > SCHOOL ? or : free.remove(0);
    }

    /** Bare level floor somebody can get to. */
    private boolean flat(BlockPos p) { return in(p) && l.getBlockState(p).isAir() && TownWays.floor(l, p) == p.getY(); }

    /** Nolnoa and Tartah live over their shop. */
    private void shop() {
        int sx = KalhnShop.X0, sz = KalhnShop.Z0;
        BlockPos counter = foot(new BlockPos(sx + 4, 62 + KalhnShop.ONE + 1, sz + 18), 0), bench = foot(new BlockPos(sx + 20, 62 + KalhnShop.TWO + 1, sz + 2), 0);
        if (counter == null || bench == null) return;
        List<BlockPos> beds = new ArrayList<>();
        // with the head at a wall, and only where there is none left in the open
        for (boolean wall : new boolean[]{true, false}) for (int f : new int[]{KalhnShop.THREE, KalhnShop.TWO}) for (int x = 1; x < KalhnShop.WIDE - 1; x++) for (int z = 1; z < KalhnShop.DEEP - 1; z++) for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos head = new BlockPos(sx + x, 62 + f + 1, sz + z), foot = head.relative(d.getOpposite());
            if (beds.size() == 2 || !flat(head) || !flat(foot) || (wall ? !TownWays.solid(l, head.relative(d)) : in(head.relative(d))) || !in(head.relative(d.getClockWise())) && !in(head.relative(d.getCounterClockWise())) || !beds.isEmpty() && beds.get(0).closerThan(head, 2.5)) continue;
            BlockState b = Blocks.BROWN_BED.defaultBlockState().setValue(BedBlock.FACING, d);
            l.set(head, b.setValue(BedBlock.PART, BedPart.HEAD));
            l.set(foot, b);
            // one may get into a corner by a step down that is none up again, and nobody else's way may be shut
            if (TownWays.route(l, rise(head, foot), counter, 0.3).isEmpty() || TownWays.route(l, counter, bench, 0.3).isEmpty() || TownWays.route(l, bench, counter, 0.3).isEmpty()) { l.set(head, KalhnTown.AIR); l.set(foot, KalhnTown.AIR); continue; }
            beds.add(head);
        }
        WitchsAtelier.LOGGER.debug("Kalhn: beds in the shop {}, counter {}, bench {}", beds, counter, bench);
        if (beds.size() < 2) return;
        Person nolnoa = person(0, TownLook.NOLNOA, 0);
        nolnoa.shop = com.fimkov.witchsatelier.entity.TownTrades.NOLNOA;
        nolnoa.live(List.of(new Stop(0, BED, beds.get(0), 0), new Stop(900, COUNTER, counter, 175), new Stop(13000, BED, beds.get(0), 0)), List.of());
        person(0, TownLook.TARTAH, 0).live(List.of(new Stop(0, BED, beds.get(1), 0), new Stop(1100, WORKBENCH, bench, -90), from(6500, close(paving, counter, 1)), new Stop(9000, WORKBENCH, bench, -90), new Stop(12600, BED, beds.get(1), 0)), List.of());
    }
}
