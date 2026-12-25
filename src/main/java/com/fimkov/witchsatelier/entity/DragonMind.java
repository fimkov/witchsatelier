package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.DragonSenses.Guess;
import com.fimkov.witchsatelier.entity.DragonSenses.Quarry;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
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
 * How the labyrinth dragon thinks. It follows one {@link Plan} at a time; {@link #choose} drops it for a better one when the
 * {@link DragonSenses senses} tell something new, and each plan has one method that carries it on. What it learns stays for
 * a while: which blows someone steps out of, which noises were nothing, who cannot be reached, where it was hurt.
 */
final class DragonMind {
    enum Plan {
        /** At peace: a rest, a walk to another place of its rounds, a look out from a roof. */
        REST, PATROL,
        /** To a noise or a smell. */
        LOOK,
        /** Round a house someone may be in: an eye to each opening, then claws or the roof. */
        PEEK,
        /** Goes off out of sight of that house and waits. */
        FEIGN,
        HUNT,
        /** Someone out of reach: under them, to bring their perch down. */
        PERCH,
        /** Out of the sight of someone it cannot reach. */
        COVER,
        SEARCH,
        /** Badly hurt: up to a high place to breathe. */
        WITHDRAW,
        TO_BED
    }

    /** The narrowest cloud it lies down on: as wide as its body curled up, with the head and the tail hanging over. */
    static final double BED = 3.4;
    private static final double ROUNDS = 30;

    private final LabyrinthDragonEntity dragon;
    final DragonSenses senses;
    final DragonWay way;
    final DragonBlows blows;

    private Plan plan = Plan.REST;
    private int since, wait = 40, stage;
    private Vec3 to;
    private Quarry prey;
    private Act lastBlow = Act.NONE;
    private long roared = -10000, hurtAt = -10000, uneasyUntil, shunUntil;
    private Quarry shunned;
    private boolean careful;
    private int withdrawn, sinceGuard, idle;

    private record Opening(Vec3 hole, Vec3 outside, Vec3 stand) {}
    private Vec3 den;
    private final List<Opening> openings = new ArrayList<>();
    private Opening opening;
    private int roofs, claws;
    private boolean feigned;
    private final Deque<Vec3> trail = new ArrayDeque<>();

    private record Dread(Vec3 at, long until) {}
    private final List<Dread> dreads = new ArrayList<>();

    private CloudBed bed;
    private double drowsy;
    private int woken, bedless;
    private long wakefulUntil;
    /** Nanoseconds thought and ticks thought in, for measuring. */
    long nanos, nanosMost;
    int ticks;

    DragonMind(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
        senses = new DragonSenses(dragon);
        way = new DragonWay(dragon);
        blows = new DragonBlows(dragon);
    }

    private ServerLevel level() {
        return (ServerLevel) dragon.level();
    }

    private long now() {
        return dragon.level().getGameTime();
    }

    private RandomSource random() {
        return dragon.getRandom();
    }

    Plan plan() { return plan; }
    Quarry prey() { return prey; }
    boolean careful() { return careful; }

    void tick() {
        long began = System.nanoTime();
        senses.tick();
        if (!dozing()) {
            blows.tick();
            way.think();
            drowse();
            if (dragon.tickCount % 5 == 0 && !dragon.asleep()) choose();
            since++;
            if (!way.leaping() && !blows.striking() && !dragon.busy() && !dragon.asleep()) carryOn();
        }
        long took = System.nanoTime() - began;
        nanos += took;
        nanosMost = Math.max(nanosMost, took);
        ticks++;
    }

    private void become(Plan p) {
        if (dragon.act() == Act.PEER) dragon.act(Act.NONE);
        senses.eyeAt = null;
        plan = p;
        since = 0;
        stage = 0;
        to = null;
        opening = null;
        idle = 0;
        way.hold(null);
    }

    private void rest(int ticks) {
        become(Plan.REST);
        wait = ticks;
    }

    // ------------------------------------------------------------------------------------------------ choosing

    private void choose() {
        long now = now();
        Mood mood = dragon.mood();
        // blows stepped out of are forgotten in time
        if (dragon.tickCount % 200 == 0) dreads.removeIf(d -> now > d.until);
        float health = dragon.getHealth() / dragon.getMaxHealth();
        if (plan == Plan.WITHDRAW) return;
        if (withdrawn == 0 && health < 0.35f || withdrawn == 1 && health < 0.15f) {
            withdrawn++;
            careful = true;
            dragon.mood(Mood.HURT);
            become(Plan.WITHDRAW);
            return;
        }
        Quarry best = null;
        double most = 0;
        for (Quarry q : senses.quarries.values()) {
            if (!q.seen && q != prey) continue;
            if (q == shunned && now < shunUntil && q.at.distanceTo(dragon.position()) > 13) continue;
            double s = worth(q);
            if (best == null || s > most) { best = q; most = s; }
        }
        if (best != null && best.seen) {
            if (best != prey) blows.rest = Math.max(blows.rest, 6);
            prey = best;
            senses.someoneAt(prey.at);
            senses.drop();
            boolean first = mood == Mood.CALM || mood == Mood.WARY;
            if (first) {
                dragon.mood(health < 0.35f ? Mood.HURT : Mood.HUNTING);
                feigned = false;
                if (now - roared > 1600 && prey.at.distanceTo(dragon.position()) > 9 && !dragon.busy() && !way.leaping()) {
                    roared = now;
                    become(Plan.HUNT);
                    dragon.gaze(prey.at);
                    dragon.act(Act.ROAR);
                    dragon.sound(ModSounds.DRAGON_ROAR, 5, 1);
                    return;
                }
            }
            boolean inDen = plan == Plan.PEEK && den != null && den.distanceTo(prey.at) < 5;
            if (first || plan == Plan.SEARCH || plan == Plan.FEIGN || plan == Plan.LOOK || plan == Plan.REST || plan == Plan.PATROL || plan == Plan.TO_BED || plan == Plan.PEEK && !inDen)
                become(Plan.HUNT);
        } else if (prey != null && plan == Plan.REST) {
            prey = null;
        } else if (prey == null || plan == Plan.SEARCH || plan == Plan.FEIGN) {
            Guess g = senses.guess();
            if (g != null && g.now(now) > 0.12 && (plan == Plan.REST || plan == Plan.PATROL || plan == Plan.TO_BED && g.sure() > 0.5)) {
                if (mood == Mood.CALM) dragon.mood(Mood.WARY);
                become(Plan.LOOK);
            } else if (g != null && plan == Plan.SEARCH && g.kind() != DragonSenses.Kind.SMELL && g.now(now) > 0.35) {
                trail.addFirst(g.at());
                senses.drop();
                stage = 0;
                to = null;
            }
        }
        if (prey == null && dragon.mood() != Mood.CALM && plan != Plan.LOOK && plan != Plan.PEEK && plan != Plan.SEARCH && plan != Plan.COVER) {
            if (uneasyUntil == 0) uneasyUntil = now + 260;
            else if (now > uneasyUntil) { dragon.mood(Mood.CALM); uneasyUntil = 0; }
        } else uneasyUntil = 0;
        if (prey == null && (plan == Plan.REST || plan == Plan.PATROL) && now > wakefulUntil && now - hurtAt > 200) {
            CloudBed near = CloudBed.nearest(level(), dragon.position(), 30, BED);
            if (near != null && near.risen() && dragon.within(near.centre()) && near.restingPlace(dragon.getDimensions(dragon.getPose())) != null
                    && (near.centre().distanceTo(dragon.position()) < 11 || senses.sees(senses.eye(), near.centre().add(0, 2, 0)))) {
                bed = near;
                become(Plan.TO_BED);
            }
        }
        LivingEntity body = prey != null && prey.seen ? senses.body(prey) : null;
        dragon.aimAt(body);
    }

    /** Whom it turns to among several: whoever hurts it, whoever is near and can be got at. */
    private double worth(Quarry q) {
        return q.anger / 8 + (q.seen ? 2 : 0) + Math.max(0, 2.5 - q.at.distanceTo(dragon.position()) / 14) - (q.beyond > 20 ? 2.5 : 0) - q.balked + (q == prey ? 0.8 : 0) + 10;
    }

    private void carryOn() {
        switch (plan) {
            case REST -> resting();
            case PATROL -> patrol();
            case LOOK -> look();
            case PEEK -> peek();
            case FEIGN -> feign();
            case HUNT -> hunt();
            case PERCH -> perch();
            case COVER -> cover();
            case SEARCH -> search();
            case WITHDRAW -> withdraw();
            case TO_BED -> toBed();
        }
        // what will not let it by it breaks, where it may
        if (way.stuck() >= 2 && !blows.striking() && !way.leaping() && !dragon.busy() && way.going() && DragonBreak.allowed(level(), dragon)) {
            blows.begin(Act.SMASH, false, null, dragon.position().add(DragonBody.turned(new Vec3(0, 2, 4), dragon.getYRot())));
            way.freed();
        }
    }

    // ------------------------------------------------------------------------------------------------ at peace

    private void glance() {
        if (dragon.tickCount % 60 == 0 || dragon.gaze() == null)
            dragon.gaze(dragon.position().add(DragonBody.turned(new Vec3(random().nextGaussian() * 9, 4 + random().nextGaussian() * 2, 14), dragon.getYRot())));
    }

    private void resting() {
        way.hold(null);
        glance();
        if (since == 30 && random().nextInt(3) == 0) sniff();
        if (since < wait) return;
        become(Plan.PATROL);
    }

    private void patrol() {
        if (to == null) {
            Vec3 guard = dragon.guard();
            boolean home = ++sinceGuard >= 4 || dragon.position().distanceTo(guard) > ROUNDS + 14;
            if (home) { sinceGuard = 0; to = guard; stage = 0; }
            else {
                List<Vec3> spots = way.spots(guard, 5, ROUNDS, 14);
                spots.removeIf(s -> s.distanceTo(dragon.position()) < 9 || dread(s) > 0 || !dragon.within(s));
                // now and then the highest roof, else wherever
                boolean out = random().nextInt(3) == 0;
                if (out) spots.sort(Comparator.comparingDouble(s -> -s.y));
                if (spots.isEmpty()) { rest(60); return; }
                to = spots.getFirst();
                stage = out ? 1 : 0;
            }
        }
        way.go(to, 2.5, 6, 6, 0.5, false);
        glance();
        if (way.arrived() || way.spent() || since > 900) rest((stage == 1 ? 140 : 40) + random().nextInt(140));
    }

    private void sniff() {
        dragon.act(Act.SNIFF);
        dragon.sound(ModSounds.DRAGON_SNIFF, 1.6f, 1);
    }

    // ------------------------------------------------------------------------------------------------ wary

    private void look() {
        Guess g = senses.guess();
        if (stage == 0) {
            if (g == null) { rest(60); return; }
            to = g.at();
            dragon.gaze(to.add(0, 1, 0));
            way.hold(to);
            // it has gone there before for nothing: now it only looks, and looks about for who made it
            if (senses.fooledAt(to) >= 1.5) { if (since > 25) { stage = 3; since = 0; } return; }
            if (since > 14) { stage = 1; since = 0; }
            return;
        }
        if (stage == 1) {
            // a better guess on the way
            if (g != null && g.at().distanceTo(to) > 4 && g.now(now()) > 0.3 && senses.fooledAt(g.at()) < 1.5) { stage = 0; since = 5; return; }
            way.go(to, 4.5, 8, 5, 0.68, false);
            if (since % 40 == 0) dragon.gaze(to.add(0, 1, 0));
            if (!way.arrived() && !way.spent() && since < 500) return;
            if (houseNear(to)) { feigned = true; become(Plan.PEEK); return; }
            way.hold(to);
            sniff();
            stage = 2;
            since = 0;
            return;
        }
        if (stage == 3) {
            if (since % 22 == 1) dragon.gaze(dragon.position().add(DragonBody.turned(new Vec3(random().nextInt(30) - 15, 3, 12), dragon.getYRot())));
            if (since > 90) nothing();
            return;
        }
        glance();
        if (since > 40) nothing();
    }

    private void nothing() {
        if (to != null) senses.nothingAt(to);
        senses.drop();
        rest(50);
    }

    /** The house someone may be in who is about there: it does not know the place to the block. */
    private boolean houseNear(Vec3 at) {
        roofs = claws = 0;
        for (int far : new int[]{0, 3, 6}) for (int x = -far; x <= far; x += Math.max(1, far)) for (int z = -far; z <= far; z += Math.max(1, far)) {
            if (far > 0 && x == 0 && z == 0) continue;
            den = at.add(x, 0, z);
            BlockPos p = BlockPos.containing(den);
            // no house without a roof: most places are done with here
            if (level().isLoaded(p) && level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) > p.getY() + 1 && houseRound(den)) return true;
        }
        den = at;
        return false;
    }

    /**
     * Feels its way through the room about a place, in thought: whether it is shut in by walls, and where its openings are.
     * A window or a door is a gap one or two blocks wide with the open behind it; what is wider is no wall at all.
     */
    private boolean houseRound(Vec3 in) {
        openings.clear();
        BlockPos from = BlockPos.containing(in.x, in.y + 0.2, in.z);
        if (!passes(from)) from = from.above();
        if (!passes(from)) return false;
        Set<BlockPos> known = new HashSet<>(Set.of(from));
        Deque<BlockPos> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            if (known.size() > 900 || p.distManhattan(from) > 16) return false;
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (known.contains(n) || !passes(n)) continue;
                known.add(n);
                if (d != Direction.DOWN && gap(n, d) && free(n, d)) {
                    Vec3 hole = Vec3.atCenterOf(n), out = Vec3.atLowerCornerOf(d.getNormal());
                    if (openings.stream().noneMatch(o -> o.hole.distanceTo(hole) < 1.6))
                        openings.add(new Opening(hole, hole.add(out.scale(0.9)), before(new Vec3(hole.x, in.y, hole.z), out)));
                } else open.add(n);
            }
        }
        return true;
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
        return !level().isLoaded(p) || level().getBlockState(p).getVisualShape(level(), p, CollisionContext.empty()).isEmpty();
    }

    /** Whether something shuts that block in on both sides across the way, and over or under it. */
    private boolean gap(BlockPos p, Direction way) {
        int held = 0;
        for (Direction.Axis a : Direction.Axis.values()) {
            if (a == way.getAxis()) continue;
            Direction one = Direction.get(Direction.AxisDirection.POSITIVE, a), two = one.getOpposite();
            boolean near = !passes(p.relative(one)), far = !passes(p.relative(two));
            if (near && far || near && !passes(p.relative(two, 2)) || far && !passes(p.relative(one, 2))) held++;
        }
        return held == 2;
    }

    private boolean free(BlockPos p, Direction way) {
        for (int k = 1; k <= 4; k++) if (!passes(p.relative(way, k))) return false;
        // a corridor goes on between its walls; outside they end
        return !gap(p.relative(way, 2), way);
    }

    private void peek() {
        if (stage == 0) {
            opening = openings.stream().min(Comparator.comparingDouble(o -> o.stand.distanceToSqr(dragon.position()))).orElse(null);
            openings.remove(opening);
            since = 0;
            stage = opening == null ? 3 : 1;
            return;
        }
        if (stage == 1) {
            way.go(opening.stand, 1.2, 12, 12, 0.75, true);
            dragon.gaze(opening.hole);
            if (!way.arrived() && !way.spent() && since < 200) return;
            Vec3 neck = dragon.position().add(DragonBody.neckBase(dragon.getYRot()));
            way.hold(opening.hole);
            if (neck.distanceTo(opening.hole) > DragonBody.REACH + 3.5) { stage = 0; return; }
            if (way.turn(opening.hole, 6) > 25) return;
            dragon.act(Act.PEER);
            stage = 2;
            since = 0;
            wait = 55 + random().nextInt(40);
            return;
        }
        if (stage == 2) {
            way.hold(opening.hole);
            dragon.act(Act.PEER);
            dragon.gaze(opening.hole);
            if (since > 12) senses.eyeAt = opening.outside;
            boolean seen = prey != null && prey.seen;
            if (seen && since > 34 && blows.rest <= 0) {
                // it has looked at them long enough: a claw through the opening, or the roof off
                senses.eyeAt = null;
                Vec3 in = opening.hole.add(opening.hole.subtract(opening.outside).normalize().scale(1.3));
                if (claws < 3 && prey.at.add(0, 0.9, 0).distanceTo(in) < 2.6 && prey.dodged(Act.CLAW) < 2.5) {
                    claws++;
                    lastBlow = Act.CLAW;
                    blows.clawInto(prey, in, opening.outside);
                    since = 0;
                } else stage = 3;
                return;
            }
            if (since > wait) {
                dragon.act(Act.NONE);
                senses.eyeAt = null;
                stage = 0;
            }
            return;
        }
        // seen all it can see
        dragon.act(Act.NONE);
        senses.eyeAt = null;
        Vec3 in = prey != null && prey.at.distanceTo(den) < 6 ? prey.at : den;
        boolean sure = prey != null && now() - Math.max(prey.seenAt, prey.feltAt) < 700;
        if (sure && DragonBreak.allowed(level(), dragon) && roofs < 5 && (roofs == 0 || blows.broke > 0)) {
            Vec3 top = roofOver(in);
            if (top != null) {
                way.go(new Vec3(in.x, dragon.getY(), in.z), 7, 12, 12, 0.8, true);
                double flat = Math.hypot(in.x - dragon.getX(), in.z - dragon.getZ());
                dragon.gaze(top);
                if (flat > 8.2 && !way.spent() && since < 200) return;
                if (flat <= 8.6 && top.y - dragon.getY() < 10 && top.y > dragon.getY() - 6) {
                    way.hold(top);
                    if (way.turn(top, 6) > 20) return;
                    roofs++;
                    since = 0;
                    blows.smashAt(prey, top, true);
                    return;
                }
            } else { become(Plan.HUNT); return; }
        }
        if (!feigned && prey != null) { feigned = true; become(Plan.FEIGN); return; }
        if (prey == null) { to = den; nothing(); }
        else startSearch();
    }

    /** The top of what covers a place, or null when nothing does. */
    private Vec3 roofOver(Vec3 in) {
        for (int y = 9; y >= 2; y--) {
            BlockPos p = BlockPos.containing(in.x, in.y + y, in.z);
            if (level().isLoaded(p) && !level().getBlockState(p).getCollisionShape(level(), p).isEmpty()) return Vec3.atCenterOf(p);
        }
        return null;
    }

    private void feign() {
        if (to == null) {
            List<Vec3> spots = way.spots(den, 11, 20, 18);
            spots.removeIf(s -> !dragon.within(s) || senses.sees(den.add(0, 1.6, 0), s.add(0, 4, 0)));
            if (spots.isEmpty()) { startSearch(); return; }
            to = spots.get(random().nextInt(spots.size()));
            wait = 170 + random().nextInt(160);
        }
        if (stage == 0) {
            way.go(to, 2, 8, 8, 0.6, false);
            dragon.gaze(null);
            if (way.arrived() || way.spent() || since > 260) { stage = 1; since = 0; }
            return;
        }
        way.hold(den);
        dragon.gaze(den.add(0, 2, 0));
        if (since < wait) return;
        // nobody came out: one more look in
        if (houseRound(den)) { roofs = claws = 0; become(Plan.PEEK); }
        else startSearch();
    }

    // ------------------------------------------------------------------------------------------------ the hunt

    private void hunt() {
        Quarry q = prey;
        if (q == null) { rest(40); return; }
        long lost = now() - Math.max(q.seenAt, q.feltAt);
        Vec3 pos = dragon.position();
        if (!q.seen && lost > 12) {
            // on to where they were last, and the way they went
            Vec3 last = q.at.add(q.speed.scale(Math.min(lost, 30)));
            way.go(q.at, 4, 7, 4, 1.05, true);
            dragon.gaze(last.add(0, 1.2, 0));
            if (!way.arrived() && !way.spent() && since < 400) return;
            // it is up there, only not to be seen from here
            if (way.spent() && q.at.y - pos.y > 8 && lost < 130) { become(Plan.PERCH); return; }
            if (houseNear(q.at)) become(Plan.PEEK);
            else startSearch();
            return;
        }
        since = 0;
        dragon.gaze(q.at.add(0, q.tall * 0.6, 0));
        double flat = Math.hypot(q.at.x - pos.x, q.at.z - pos.z), up = q.at.y - pos.y, gap = q.at.distanceTo(pos);
        if (blows.rest <= 0 && dragon.onGround() && choseBlow(q)) return;

        boolean near = flat < 9 && up > -4 && up < 9.5;
        q.beyond = way.spent() && !near ? q.beyond + 1 : Math.max(0, q.beyond - 1);
        if (q.beyond > 16) { become(Plan.PERCH); return; }

        // someone running is cut off, not trailed after
        Vec3 goal = q.at;
        double run = q.speed.multiply(1, 0, 1).length();
        if (run > 0.09 && gap > 8) goal = goal.add(q.speed.multiply(1, 0, 1).scale(Math.min(36, gap / 0.34) * 0.85));
        if (careful && blows.rest > 10 && flat < 8) {
            // steps back out of reach between blows
            Vec3 away = pos.subtract(q.at).multiply(1, 0, 1);
            way.go(pos.add(away.lengthSqr() < 0.1 ? new Vec3(6, 0, 0) : away.normalize().scale(7)), 1.5, 6, 6, 0.8, false);
            return;
        }
        double reach = q.dodged(Act.SNAP) > 1.5 ? 3.6 : 6;
        // near, and yet no blow will do for a while: it tries them from another side
        if (to != null) {
            way.go(to, 1.5, 6, 6, 1, true);
            if (way.arrived() || way.spent() || ++idle > 160) { to = null; idle = 0; }
            return;
        }
        idle = flat < reach + 1 && blows.rest <= 0 ? idle + 1 : 0;
        if (idle > 45) {
            idle = 0;
            List<Vec3> spots = way.spots(q.at, 5.5, 10, 14);
            spots.removeIf(s -> !dragon.within(s) || !senses.sees(s.add(0, 5.5, 0), q.at.add(0, 1.2, 0)));
            if (!spots.isEmpty()) { to = spots.getFirst(); return; }
        }
        if (flat < reach && up > -3 && up < 8) way.hold(q.at);
        else way.go(goal, goal == q.at ? reach - 0.5 : 4, 7.5, 3, q.at.distanceTo(pos) > 14 ? 1.2 : 1.05, true);
    }

    /** The blow that suits where they stand, less gladly one they keep stepping out of. */
    private boolean choseBlow(Quarry q) {
        LivingEntity body = senses.body(q);
        if (!q.seen || body == null) return false;
        Vec3 pos = dragon.position(), soon = q.at.add(q.speed.scale(10)), own = DragonBody.own(soon.subtract(pos), dragon.getYRot());
        double flat = Math.hypot(own.x, own.z), turn = Math.abs(Math.atan2(own.x, own.z)) * Mth.RAD_TO_DEG;
        Vec3 neck = pos.add(DragonBody.neckBase(dragon.getYRot()));
        boolean clear = blows.clear(level(), neck, body);
        Act best = null;
        double most = 0.12;
        for (Act a : new Act[]{Act.SNAP, Act.CLAW, Act.TAIL, Act.SMASH}) {
            double fit = switch (a) {
                case SNAP -> clear && turn < 55 && flat > 2.5 && neck.distanceTo(soon.add(0, 1, 0)) < DragonBody.REACH + 0.6 ? flat > 5.5 ? 1.2 : 0.8 : 0;
                case CLAW -> clear && turn < 75 && flat < 6.8 && own.y > -4 && own.y < 4 ? 1.1 : 0;
                case TAIL -> turn > 100 && flat < 11 && own.y > -1 && own.y < 1.5 ? 1.4 : 0;
                case SMASH -> turn < 40 && flat > 1.5 && flat < 7.8 && own.y > -2.5 && own.y < 4 ? clear ? 0.7 : 1 : 0;
                default -> 0;
            };
            if (fit == 0) continue;
            fit *= Math.pow(0.5, q.dodged(a)) * (a == lastBlow ? 0.6 : 1) * (0.75 + random().nextDouble() * 0.5);
            if (fit > most) { most = fit; best = a; }
        }
        if (best == null && flat < 3.5 && own.y < -1 && !clear && DragonBreak.allowed(level(), dragon) && (lastBlow != Act.SMASH || blows.broke > 0)) {
            // right under its feet, with a roof between
            lastBlow = Act.SMASH;
            way.hold(null);
            blows.smashAt(q, new Vec3(q.at.x, pos.y - 0.5, q.at.z), true);
            return true;
        }
        if (best == null) {
            // all of it was stepped out of too often: it moves, and by and by dares again
            if (flat < 9 && dragon.tickCount % 20 == 0) for (Act a : new Act[]{Act.SNAP, Act.CLAW, Act.TAIL, Act.SMASH}) if (q.dodged(a) > 1.5 && random().nextInt(5) == 0) q.felt(a, true);
            return false;
        }
        lastBlow = best;
        way.hold(null);
        blows.begin(best, best == Act.CLAW ? own.x > 0 : random().nextBoolean(), q, soon.add(0, best == Act.SMASH ? 0.2 : q.tall * 0.5, 0));
        return true;
    }

    private void perch() {
        Quarry q = prey;
        if (q == null || !q.seen && now() - Math.max(q.seenAt, q.feltAt) > 140) { become(Plan.HUNT); return; }
        Vec3 pos = dragon.position(), at = q.at;
        double flat = Math.hypot(at.x - pos.x, at.z - pos.z), up = at.y - pos.y;
        dragon.gaze(at);
        if (flat < 8 && up < 8 && up > -3) { q.beyond = 0; become(Plan.HUNT); return; }
        boolean may = DragonBreak.allowed(level(), dragon) && stage < 2;
        if (!may || since > 220) { q.beyond = 0; become(Plan.COVER); return; }
        way.go(new Vec3(at.x, pos.y, at.z), 5.5, 50, 50, 1.1, true);
        if (!way.arrived() && !way.spent()) return;
        if (flat > 8.6) { q.beyond = 0; become(Plan.COVER); return; }
        if (since > 4 && lastBlow == Act.SMASH && blows.broke > 0) {
            // something gave: perhaps there is a way now
            lastBlow = Act.NONE;
            way.freed();
            if (q.at.y - pos.y < 8) { q.beyond = 0; become(Plan.HUNT); return; }
        } else if (lastBlow == Act.SMASH && since > 4 && blows.rest > 0 && blows.broke == 0) {
            stage++;
            lastBlow = Act.NONE;
        }
        Vec3 under = new Vec3(at.x, Math.min(at.y - 1, pos.y + 8), at.z);
        way.hold(under);
        if (blows.rest > 0 || way.turn(under, 6) > 20) return;
        lastBlow = Act.SMASH;
        blows.broke = 0;
        blows.smashAt(q, under, false);
        since = 5;
    }

    private void cover() {
        Quarry q = prey;
        if (q == null) { rest(60); return; }
        Vec3 eye = q.at.add(0, 1.6, 0);
        if (to == null) {
            List<Vec3> spots = way.spots(dragon.position(), 5, 28, 80);
            spots.removeIf(s -> !dragon.within(s) || senses.sees(eye, s.add(0, 5, 0)) || senses.sees(eye, s.add(0, 2, 0)));
            // near at hand, but round another side of them each time
            Vec3 from = dragon.position().subtract(q.at).multiply(1, 0, 1).normalize();
            spots.sort(Comparator.comparingDouble(s -> s.distanceTo(dragon.position()) + 6 * s.subtract(q.at).multiply(1, 0, 1).normalize().dot(from)));
            if (!spots.isEmpty()) to = spots.getFirst();
            else {
                // nowhere to hide: away from them, out of the reach of their arrows
                Vec3 far = dragon.position().add(from.scale(24));
                to = dragon.within(far) ? far : dragon.guard();
            }
            wait = 50 + random().nextInt(90);
        }
        if (stage == 0) {
            way.go(to, 1.5, 3, 3, 1.15, true);
            dragon.gaze(null);
            if (way.arrived() || way.spent() || since > 240) { stage = 1; since = 0; }
            return;
        }
        way.hold(q.at);
        dragon.gaze(q.at);
        if (now() - hurtAt < 5 && since > 5) { become(Plan.COVER); return; }
        boolean near = q.seen && q.at.distanceTo(dragon.position()) < 11 && Math.abs(q.at.y - dragon.getY()) < 8;
        if (since < wait && !near) return;
        q.beyond = 0;
        if (near || ++q.balked < 3) { become(Plan.HUNT); return; }
        // three times in vain: it leaves them there, and does not mind them while they keep off
        q.balked = 1;
        q.anger = 0;
        shunned = q;
        shunUntil = now() + 900;
        prey = null;
        dragon.mood(Mood.WARY);
        become(Plan.PATROL);
        to = dragon.guard();
    }

    private void startSearch() {
        trail.clear();
        Quarry q = prey;
        Vec3 last = q != null ? q.at : to != null ? to : dragon.position();
        Vec3 way = q != null ? q.speed.multiply(1, 0, 1) : Vec3.ZERO;
        become(Plan.SEARCH);
        // outward from where they were: first the way they went, then round about, nearest first
        List<Vec3> spots = this.way.spots(last, 5, 26, 20);
        spots.removeIf(s -> !dragon.within(s));
        Vec3 head = way.length() > 0.05 ? way.normalize() : Vec3.ZERO;
        spots.sort(Comparator.comparingDouble(s -> s.distanceTo(last) - 14 * s.subtract(last).normalize().dot(head)));
        Vec3 before = last;
        for (Vec3 s : spots) {
            if (trail.size() >= 6 || s.distanceTo(before) < 6) continue;
            trail.add(s);
            before = s;
        }
        wait = 900;
    }

    private void search() {
        if (since > wait || trail.isEmpty() && to == null) {
            // it lets them go, slowly
            prey = null;
            dragon.mood(Mood.WARY);
            rest(80);
            return;
        }
        if (to == null) { to = trail.poll(); stage = 0; }
        if (stage == 0) {
            way.go(to, 3, 8, 6, since < 300 ? 0.95 : 0.7, true);
            if (dragon.tickCount % 30 == 0) dragon.gaze(dragon.position().add(DragonBody.turned(new Vec3(random().nextInt(24) - 12, 2, 12), dragon.getYRot())));
            if (way.arrived() || way.spent()) {
                stage = 1;
                way.hold(null);
                if (random().nextInt(5) < 2) sniff();
            }
            return;
        }
        if (++stage > 25) to = null;
    }

    private void withdraw() {
        if (to == null) {
            Vec3 pos = dragon.position();
            List<Vec3> spots = way.spots(pos, 12, 34, 110);
            spots.removeIf(s -> !dragon.within(s));
            Vec3 foe = prey == null ? pos : prey.at;
            spots.sort(Comparator.comparingDouble(s -> -(s.y - pos.y) - 0.6 * Math.min(24, s.distanceTo(foe)) - (senses.sees(foe.add(0, 1.6, 0), s.add(0, 4, 0)) ? 0 : 9)));
            to = spots.isEmpty() ? pos : spots.getFirst();
            wait = 260 + random().nextInt(120);
        }
        if (stage == 0) {
            way.go(to, 2, 3, 3, 1.2, true);
            dragon.gaze(null);
            if (way.arrived() || way.spent() || since > 400) { stage = 1; since = 0; way.hold(null); }
            return;
        }
        way.hold(prey == null ? null : prey.at);
        glance();
        // it gets its breath back, never its strength
        if (dragon.getHealth() < dragon.getMaxHealth() * 0.45f && since % 10 == 0) dragon.heal(1);
        boolean found = now() - hurtAt < 5 || prey != null && prey.seen && prey.at.distanceTo(dragon.position()) < 13;
        if (since < wait && !found) return;
        dragon.mood(prey != null && prey.seen ? Mood.HUNTING : Mood.WARY);
        if (prey != null) become(Plan.HUNT);
        else rest(40);
    }

    // ------------------------------------------------------------------------------------------------ the cloud

    private void toBed() {
        Vec3 lie = bed == null || !bed.whole() ? null : bed.restingPlace(dragon.getDimensions(dragon.getPose()));
        if (lie == null || since > 700 || now() - hurtAt < 100) { bed = null; rest(60); return; }
        double flat = Math.hypot(lie.x - dragon.getX(), lie.z - dragon.getZ());
        if (stage == 0) {
            way.go(lie, bed.radius() + 3, 6, 6, 0.5, false);
            dragon.gaze(lie);
            if (way.arrived() || flat < bed.radius() + 3) {
                // nose to it first
                way.hold(lie);
                if (way.turn(lie, 4) > 20) return;
                sniff();
                stage = 1;
            } else if (way.spent()) { wakefulUntil = now() + 600; rest(60); }
            return;
        }
        way.go(lie, 0.4, 3, 3, 0.34, false);
        if (way.spent()) { wakefulUntil = now() + 600; rest(60); }
    }

    /** The cloud under its feet makes it heavy: at once when it is at peace, slowly in a rage, and less each time it was woken. */
    private void drowse() {
        CloudBed under = dragon.onGround() && dragon.tickCount % 5 == 0 ? CloudBed.nearest(level(), dragon.position(), 6, BED) : null;
        if (dragon.tickCount % 5 != 0) return;
        boolean on = under != null && under.risen() && Math.hypot(under.centre().x - dragon.getX(), under.centre().z - dragon.getZ()) < under.radius() - 1.2
                && dragon.getY() - under.centre().y > 0.3 && dragon.getY() - under.centre().y < 2.4;
        if (!on || now() - hurtAt < 60) { drowsy = Math.max(0, drowsy - 0.03); return; }
        Mood m = dragon.mood();
        drowsy += 5.0 / (m == Mood.CALM ? 25 : m == Mood.WARY ? 45 : 120) / (1 + woken * 0.6);
        if (drowsy < 1 || dragon.busy() || blows.striking() || way.leaping()) return;
        drowsy = 0;
        bed = under;
        become(Plan.REST);
        under.welcome(dragon);
        dragon.gaze(null);
        dragon.act(Act.SETTLE);
        dragon.sound(ModSounds.DRAGON_BREATH, 1.5f, 1);
        senses.stirred = 0;
        prey = null;
        senses.drop();
        dragon.mood(Mood.CALM);
        dragon.aimAt(null);
    }

    /** Whether it lies down, sleeps or wakes, and what may end that. */
    private boolean dozing() {
        Act a = dragon.act();
        if (a != Act.SETTLE && a != Act.SLEEP && a != Act.WAKE) return false;
        way.hold(null);
        if (a == Act.WAKE) return true;
        if (dragon.tickCount % 10 == 0) {
            if (bed == null) {
                // loaded asleep: its cloud swells again with its glyph
                bed = CloudBed.nearest(level(), dragon.position(), 6, BED);
                if (bed != null) bed.welcome(dragon);
            }
            bedless = bed != null && bed.whole() ? 0 : bedless + 10;
            if (bedless > 200) { wake(null); return true; }
        }
        if (senses.stirred >= 1) wake(senses.woken());
        else if (a == Act.SLEEP && dragon.tickCount % 110 == 0) dragon.sound(ModSounds.DRAGON_BREATH, 1.4f, 0.85f);
        return true;
    }

    void wake(Vec3 by) {
        if (!dragon.asleep()) return;
        if (bed != null) bed.farewell(dragon);
        bed = null;
        bedless = 0;
        woken++;
        wakefulUntil = now() + 1200L * woken;
        senses.stirred = 0;
        dragon.act(Act.WAKE);
        dragon.mood(Mood.WARY);
        dragon.sound(ModSounds.DRAGON_GROWL, 2.5f, 0.9f);
        rest(20);
        if (by != null) senses.noise(by, 60, null);
    }

    // ------------------------------------------------------------------------------------------------ told by the body

    void hurt(DamageSource source, float amount) {
        hurtAt = now();
        drowsy = 0;
        Entity by = source.getEntity();
        Vec3 from = source.getSourcePosition();
        // what hurt it where it stood, with nobody by, it keeps away from
        if (by == null || source.getDirectEntity() != by && by.distanceToSqr(dragon) > 100 && !(source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile)) {
            Vec3 at = from != null && by == null ? from : dragon.position();
            if (dreads.stream().noneMatch(d -> d.at.distanceTo(at) < 3)) dreads.add(new Dread(at, now() + 6000));
            if (dreads.size() > 24) dreads.removeFirst();
        }
        LivingEntity who = by instanceof LivingEntity e && e != dragon ? e : null;
        boolean slept = dragon.asleep();
        if (slept) wake(null);
        senses.struck(who, from, amount);
        if (who == null || !senses.minds(who)) return;
        Quarry q = senses.quarries.get(who.getUUID());
        if (q == null) return;
        if (prey == null) {
            prey = q;
            q.beyond = 0;
            if (dragon.mood() != Mood.HURT) dragon.mood(Mood.HUNTING);
            become(Plan.HUNT);
        }
        else if (q == prey && (plan == Plan.SEARCH || plan == Plan.FEIGN)) become(Plan.HUNT);
        // shot at while it waits or while they are out of reach: it does not stand there
        else if (plan == Plan.COVER && stage == 1) become(Plan.COVER);
        else if (q == prey && q.beyond > 8 && plan == Plan.HUNT) become(Plan.PERCH);
    }

    /** All it was after is gone from its mind. */
    void forget() {
        senses.quarries.clear();
        senses.drop();
        prey = null;
        if (dragon.asleep()) return;
        dragon.mood(Mood.CALM);
        rest(60);
    }

    /** How little it likes to go there: near what hurt it, or up to a light that keeps it off. In a rage it hardly minds. */
    double dread(Vec3 at) {
        if (dreads.isEmpty()) return 0;
        double most = 0;
        for (Dread d : dreads) if (d.at.distanceToSqr(at) < 30) most = dragon.mood() == Mood.HUNTING ? 2 : 16;
        return most;
    }

    void save(CompoundTag tag) {
        tag.putBoolean("Careful", careful);
        tag.putInt("Withdrawn", withdrawn);
        tag.putInt("Woken", woken);
    }

    void load(CompoundTag tag) {
        careful = tag.getBoolean("Careful");
        withdrawn = tag.getInt("Withdrawn");
        woken = tag.getInt("Woken");
    }
}
