package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.DragonSenses.Guess;
import com.fimkov.witchsatelier.entity.DragonSenses.Quarry;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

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
        /** Someone in the air: under them wherever they fly, and up at them when they are low enough. */
        SKY,
        /** Someone out of reach: under them, to bring their perch down. */
        PERCH,
        /** Out of the sight of someone it cannot reach. */
        COVER,
        /** Away from someone it has tried in vain to get at. */
        LEAVE,
        SEARCH,
        /** Badly hurt: up to a high place to breathe. */
        WITHDRAW,
        TO_BED
    }

    /** The narrowest cloud it lies down on: as wide as its body curled up, with the head and the tail hanging over. */
    static final double BED = 3.4;
    private static final double ROUNDS = 30;
    /** The longest leg of its rounds through a city, well within what it finds a way over; and after how many it turns home. */
    private static final int LEG = 46, HOMEWARD = 14;
    private static final Act[] BLOWS = {Act.SNAP, Act.CLAW, Act.TAIL, Act.SMASH};
    /** How often it breaks off from someone before it leaves them alone. */
    private static final int TRIES = 4;

    private final LabyrinthDragonEntity dragon;
    final DragonSenses senses;
    final DragonWay way;
    final DragonBlows blows;
    private final DragonHouse house;

    private Plan plan = Plan.REST;
    private int since, wait = 40, stage;
    private Vec3 to;
    private Quarry prey;
    private Act lastBlow = Act.NONE;
    private long roared = -10000, hurtAt = -10000, uneasyUntil, shunUntil;
    private Quarry shunned;
    private boolean careful;
    private int withdrawn, sinceGuard, idle;
    /** How often it has been to each place of its rounds. */
    private int[] visits = {};
    /** Ticks it has stood before someone it sees and cannot touch. */
    private int barred;
    /** Ticks someone has kept under its body or at its flank, too near for its jaws. */
    private int crowded;
    private boolean stamps;
    /** Its prey is dead: one more look at them, then it goes its way. */
    private boolean closing;

    /** When it last had someone in the air before it, when it may leap at them again, and when it last cried out at one. */
    private long skyAt = -10000, vaultAt, cried = -10000;
    /** Since when that one has been up there, how many leaps at them it has made, and when it next thinks of flying. */
    private long upSince;
    private int vaults;
    private long soarAt;
    /** Flies rather than leaps, for the tests. */
    boolean eager;
    /** Where it looks for a place to wait for them; and until when it keeps to the one it has. */
    private Vec3 scan;
    private long keepUntil;
    /** How often it has set out for them in vain, and where from. */
    private int lost;
    private Vec3 from = Vec3.ZERO;

    private DragonHouse.Opening opening;
    private int roofs, claws;
    private boolean feigned;
    private final Deque<Vec3> trail = new ArrayDeque<>();
    private Vec3 lookRound;

    private record Dread(Vec3 at, long until) {}
    private final List<Dread> dreads = new ArrayList<>();

    private CloudBed bed;
    private double drowsy;
    private int woken, bedless;
    /** Until when it lies senseless, 0 when it is not, and until when nothing at all wakes it. */
    private long outUntil, deepUntil;
    static final int DEEP = 400;
    private long wakefulUntil;
    /** Nanoseconds thought and ticks thought in, for measuring. */
    long nanos, nanosMost;
    String dearest = "";
    int ticks;

    DragonMind(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
        senses = new DragonSenses(dragon);
        way = new DragonWay(dragon);
        blows = new DragonBlows(dragon);
        house = new DragonHouse(dragon, way);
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
        Plan was = plan;
        senses.tick();
        if (!dozing()) {
            blows.tick();
            way.think();
            drowse();
            if (dragon.tickCount % 5 == 0 && !dragon.asleep()) choose();
            // it comes round to them while it still roars
            if (dragon.act() == Act.ROAR && prey != null && prey.aloft) way.turn(prey.at, 3.5f);
            since++;
            if (!way.leaping() && !way.falling() && !blows.striking() && !dragon.busy() && !dragon.asleep()) carryOn();
        }
        took(System.nanoTime() - began, was);
        ticks++;
    }

    /** So long it has thought in this tick, or flown. */
    void took(long took, Plan was) {
        nanos += took;
        if (took > nanosMost) {
            nanosMost = took;
            dearest = was + (plan == was ? " " : ">" + plan + " ") + dragon.act();
        }
    }

    void flew(long took) {
        took(took, plan);
    }

    private void become(Plan p) {
        if (dragon.act() == Act.PEER) dragon.act(Act.NONE);
        senses.eyeAt = null;
        plan = p;
        since = 0;
        stage = 0;
        to = null;
        opening = null;
        idle = barred = 0;
        lookRound = scan = null;
        keepUntil = lost = 0;
        from = Vec3.ZERO;
        way.hold(null);
    }

    private void rest(int ticks) {
        become(Plan.REST);
        wait = ticks;
        closing = false;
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
        if (prey != null && prey.dead) slain();
        // they are down, or out of its sight for a moment: from here on it hunts them as anyone else
        if (plan == Plan.SKY && (prey == null || !prey.aloft)) {
            if (prey == null) rest(40);
            else become(Plan.HUNT);
        }
        Quarry best = null, near = null;
        double most = 0;
        for (Quarry q : senses.quarries.values()) {
            if (!q.seen && q != prey) continue;
            boolean handy = handy(q);
            if (q == shunned && now < shunUntil && !handy && !q.aloft) continue;
            if (handy && (near == null || worth(q) > worth(near))) near = q;
            double s = worth(q);
            if (best == null || s > most) { best = q; most = s; }
        }
        // on its way out of someone's sight it still turns on whoever is before it
        boolean off = plan == Plan.COVER || plan == Plan.LEAVE || plan == Plan.PERCH;
        if (off && near != null) best = near;
        if (best != null && best.aloft) {
            skyward(best);
            return;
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
            }
            // whoever wakes its anger hears of it, even one who struck before being seen
            if ((first || plan == Plan.HUNT) && now - roared > 1600 && prey.at.distanceTo(dragon.position()) > 9 && !dragon.busy() && !way.leaping()) {
                roared = now;
                become(Plan.HUNT);
                dragon.gaze(prey.at);
                dragon.act(Act.ROAR);
                dragon.voice.say(DragonVoice.Call.ROAR, 1);
                return;
            }
            boolean inDen = plan == Plan.PEEK && house.den != null && house.den.distanceTo(prey.at) < 5;
            if (first || off && prey == near || plan == Plan.LEAVE || plan == Plan.SEARCH || plan == Plan.FEIGN || plan == Plan.LOOK || plan == Plan.REST || plan == Plan.PATROL || plan == Plan.TO_BED || plan == Plan.PEEK && !inDen)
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
        if (prey == null && dragon.mood() != Mood.CALM && plan != Plan.LOOK && plan != Plan.PEEK && plan != Plan.SEARCH && plan != Plan.COVER && plan != Plan.LEAVE) {
            if (uneasyUntil == 0) uneasyUntil = now + 260;
            else if (now > uneasyUntil) { dragon.mood(Mood.CALM); uneasyUntil = 0; }
        } else uneasyUntil = 0;
        if (prey == null && (plan == Plan.REST || plan == Plan.PATROL) && now > wakefulUntil && now - hurtAt > 200) {
            CloudBed cloud = CloudBed.nearest(level(), dragon.position(), 30, BED);
            if (cloud != null && cloud.risen() && dragon.within(cloud.centre()) && cloud.restingPlace(dragon.getDimensions(dragon.getPose())) != null
                    && (cloud.centre().distanceTo(dragon.position()) < 11 || senses.sees(senses.eye(), cloud.centre().add(0, 2, 0)))) {
                bed = cloud;
                become(Plan.TO_BED);
            }
        }
        LivingEntity body = prey != null && prey.seen ? senses.body(prey) : null;
        dragon.aimAt(body);
    }

    /** Whom it turns to among several: whoever hurts it, whoever is near and can be got at. */
    private double worth(Quarry q) {
        // the grudge weighs less against someone it has tried to get at in vain
        return q.anger / (q.balked > 0 ? 24 : 8) + (q.seen ? 2 : 0) + Math.max(0, 2.5 - q.at.distanceTo(dragon.position()) / 14) - (q.beyond > 20 ? 2.5 : 0) - q.balked + (q == prey ? 0.8 : 0) + (q.aloft ? 1.5 : 0) + 10;
    }

    /** Whom it was after is dead. It has no more business there than a sniff at the place, unless there is someone else. */
    private void slain() {
        Vec3 at = prey.at;
        prey = null;
        senses.drop();
        if (dragon.mood() != Mood.HURT) dragon.mood(Mood.WARY);
        rest(110);
        closing = true;
        dragon.gaze(at);
    }

    private void carryOn() {
        if ((plan == Plan.HUNT || plan == Plan.PERCH || plan == Plan.SEARCH || plan == Plan.SKY) && breaksOut()) return;
        switch (plan) {
            case REST -> resting();
            case PATROL -> patrol();
            case LOOK -> look();
            case PEEK -> peek();
            case FEIGN -> feign();
            case HUNT -> hunt();
            case SKY -> sky();
            case PERCH -> perch();
            case COVER -> cover();
            case LEAVE -> leave();
            case SEARCH -> search();
            case WITHDRAW -> withdraw();
            case TO_BED -> toBed();
        }
        // what will not let it by it breaks, where it may
        if (way.stuck() >= 2 && !blows.striking() && !way.leaping() && !dragon.busy() && way.going() && DragonBreak.allowed(level(), dragon)) {
            // nobody up there comes down for a broken house; only where it is wedged in itself it makes itself room
            if (way.blocked() && (plan != Plan.SKY || way.wedged())) blows.begin(Act.SMASH, false, null, dragon.position().add(DragonBody.turned(new Vec3(0, 2, 4), dragon.getYRot())));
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
        if (closing && since > 12) {
            closing = false;
            sniff();
            return;
        }
        if (!closing) glance();
        if (since == 30 && random().nextInt(3) == 0) sniff();
        if (since < wait) return;
        become(Plan.PATROL);
    }

    private void patrol() {
        if (to == null) {
            Vec3 guard = dragon.guard();
            if (!dragon.rounds().isEmpty()) { onRound(guard); return; }
            boolean home = (sinceGuard >= 3 || dragon.position().distanceTo(guard) > ROUNDS + 14) && !watched(guard);
            if (home) { sinceGuard = 0; to = guard; stage = 0; }
            else {
                List<Vec3> spots = way.spots(guard, 5, ROUNDS, 14);
                if (spots == null) return;
                sinceGuard++;
                spots.removeIf(s -> s.distanceTo(dragon.position()) < 9 || dread(s) > 0 || !dragon.within(s) || watched(s));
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

    /**
     * The next place on its rounds: one not far off that it has not been to for longest, so that in time it passes everywhere;
     * after a dozen of them back to the place it guards, by the same ways.
     */
    private void onRound(Vec3 guard) {
        List<Vec3> all = dragon.rounds();
        if (visits.length != all.size()) visits = new int[all.size()];
        Vec3 here = dragon.position();
        if (sinceGuard >= HOMEWARD && here.distanceTo(guard) < LEG) {
            sinceGuard = 0;
            stage = 1;
            to = guard;
            return;
        }
        int best = -1;
        double most = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < all.size(); i++) {
            Vec3 s = all.get(i);
            double far = s.distanceTo(here);
            if (far < 12 || far > LEG || dread(s) > 0 || !dragon.within(s) || watched(s)) continue;
            double how = random().nextDouble() * 12 - visits[i] * 40 - (sinceGuard >= HOMEWARD ? s.distanceTo(guard) : 0);
            if (how > most) { most = how; best = i; }
        }
        sinceGuard++;
        // no round leads on from here: straight back, as far as that goes
        if (best < 0) { to = guard; stage = 0; return; }
        visits[best]++;
        to = all.get(best);
        // now and then it stays and looks about
        stage = random().nextInt(5) == 0 ? 1 : 0;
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
            Boolean in = house.find(to, true);
            if (in == null) return;
            if (in) { feigned = true; peekIn(); return; }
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

    /** It has gone through the wall of this house. */
    private boolean barged;

    private void peekIn() {
        roofs = claws = 0;
        barged = false;
        become(Plan.PEEK);
    }

    private void peek() {
        if (stage == 0) {
            opening = house.next();
            since = 0;
            stage = opening == null ? 3 : 1;
            return;
        }
        if (stage == 1) {
            way.go(opening.stand(), 1.2, 12, 12, 0.75, true);
            dragon.gaze(opening.hole());
            if (!way.arrived() && !way.spent() && since < 200) return;
            Vec3 neck = dragon.position().add(DragonBody.neckBase(dragon.getYRot()));
            way.hold(opening.hole());
            if (neck.distanceTo(opening.hole()) > DragonBody.REACH + 3.5) { stage = 0; return; }
            if (way.turn(opening.hole(), 6) > 25) return;
            dragon.act(Act.PEER);
            stage = 2;
            since = 0;
            wait = 55 + random().nextInt(40);
            return;
        }
        if (stage == 2) {
            way.hold(opening.hole());
            dragon.act(Act.PEER);
            dragon.gaze(opening.hole());
            if (since > 12) senses.eyeAt = opening.outside();
            boolean seen = prey != null && prey.seen;
            if (seen && since > 34 && blows.rest <= 0) {
                // it has looked at them long enough: a claw through the opening, or the roof off
                senses.eyeAt = null;
                Vec3 in = opening.hole().add(opening.hole().subtract(opening.outside()).normalize().scale(1.3));
                if (claws < 3 && prey.at.add(0, 0.9, 0).distanceTo(in) < 2.6 && prey.dodged(Act.CLAW) < 2.5) {
                    claws++;
                    lastBlow = Act.CLAW;
                    blows.clawInto(prey, in, opening.outside());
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
        Vec3 in = prey != null && prey.at.distanceTo(house.den) < 6 ? prey.at : house.den;
        boolean sure = prey != null && now() - Math.max(prey.seenAt, prey.feltAt) < 700;
        if (sure && DragonBreak.allowed(level(), dragon) && roofs < 5 && (roofs == 0 || blows.broke > 0 || !barged)) {
            Vec3 top = roofOver(in);
            // a roof out of its reach, or one that would not give: then the wall
            if (!barged && (top == null || top.y - dragon.getY() > 10 || roofs > 0 && blows.broke == 0) && way.barge.begin(in)) { barged = true; return; }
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
            }
            // no roof there: whoever it was has run on from under it. It hunts them when it sees them, not from here, or the
            // hunt would lead back to this very house
        }
        if (!feigned && prey != null) { feigned = true; become(Plan.FEIGN); return; }
        if (prey == null) { to = house.den; nothing(); }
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
            Vec3 den = house.den;
            List<Vec3> spots = way.spots(den, 11, 20, 18);
            if (spots == null) return;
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
        way.hold(house.den);
        dragon.gaze(house.den.add(0, 2, 0));
        if (since < wait) return;
        // nobody came out: one more look in
        Boolean in = house.find(house.den, false);
        if (in == null) return;
        if (in) peekIn();
        else startSearch();
    }

    // ------------------------------------------------------------------------------------------------ the hunt

    private void hunt() {
        Quarry q = prey;
        if (q == null) { rest(40); return; }
        long lost = now() - Math.max(q.seenAt, q.feltAt);
        if (charge(q)) return;
        Vec3 pos = dragon.position();
        if (!q.seen && lost > 12) {
            // on to where they were last, and the way they went
            Vec3 last = q.at.add(q.speed.scale(Math.min(lost, 30)));
            way.go(q.at, 4, 7, 4, 1.05, true);
            dragon.gaze(last.add(0, 1.2, 0));
            if (!way.arrived() && !way.spent() && since < 400) return;
            // it is up there, only not to be seen from here
            if (way.spent() && q.at.y - pos.y > 8 && lost < 130) { become(Plan.PERCH); return; }
            Boolean in = house.find(q.at, true);
            if (in == null) return;
            if (in) peekIn();
            else startSearch();
            return;
        }
        since = 0;
        dragon.gaze(q.at.add(0, q.tall * 0.6, 0));
        double flat = Math.hypot(q.at.x - pos.x, q.at.z - pos.z), up = q.at.y - pos.y, gap = q.at.distanceTo(pos);
        // blow after blow at what stands between them, and it holds: another way in, or none
        if (q.vain >= 3) {
            Boolean in = q.balked > 0 ? Boolean.FALSE : house.find(q.at, false);
            if (in == null) return;
            q.vain = 2;
            if (in) { ++q.balked; peekIn(); }
            else balk(q);
            return;
        }
        crowded = flat < 4.2 && Math.abs(up) < 3 ? crowded + (flat < 2.2 ? 2 : 1) : Math.max(0, crowded - 2);
        if (crowded > 30 && blows.rest <= 4 && dragon.onGround()) {
            // they keep under it and go round with it: it comes down on them, or springs back and has them before it
            if (stamps) {
                stamps = false;
                if (way.stamp()) { crowded = 10; return; }
            }
            List<Vec3> spots = way.spots(pos, 8, 13, 30);
            if (spots == null) return;
            crowded = 15;
            stamps = random().nextInt(3) > 0;
            spots.removeIf(s -> !dragon.within(s) || Math.abs(s.y - pos.y) > 6 || !senses.sees(s.add(0, 5.5, 0), q.at.add(0, 1.2, 0)));
            for (Vec3 s : spots) if (way.pounce(s, q.at)) { crowded = 0; blows.rest = 0; return; }
        }
        if (blows.rest <= 0 && dragon.onGround() && choseBlow(q)) return;

        boolean near = flat < 9 && up > -4 && up < 9.5;
        if (near && dragon.tickCount % 5 == 0) {
            LivingEntity body = senses.body(q);
            barred = body == null || clear(body) ? 0 : barred + 5;
            // no blow is worth another try and nothing else has come of it
            if (barred > 160) { q.vain = 3; return; }
        }
        q.beyond = (way.spent() || way.fenced()) && !near ? q.beyond + 1 : Math.max(0, q.beyond - 1);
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
            List<Vec3> spots = way.spots(q.at, 5.5, 10, 14);
            if (spots == null) return;
            idle = 0;
            spots.removeIf(s -> !dragon.within(s) || !senses.sees(s.add(0, 5.5, 0), q.at.add(0, 1.2, 0)));
            if (!spots.isEmpty()) { to = spots.getFirst(); return; }
        }
        if (flat < reach && up > -3 && up < 8) way.hold(q.at);
        else way.go(goal, goal == q.at ? reach - 0.5 : 4, 7.5, 3, q.at.distanceTo(pos) > 14 ? 1.2 : 1.05, true);
    }

    /** Where a roof has given way under it, and when it next tries to break out of there. */
    private Vec3 holed;
    private long breakAt;

    void fellIn() {
        holed = dragon.position();
        breakAt = now() + 90;
    }

    /** Come down through a roof, and nowhere to go from there: it does not wait for a way out, it makes one. */
    private boolean breaksOut() {
        if (holed == null) return false;
        Vec3 pos = dragon.position();
        if (flat(pos, holed) > 8 || pos.y > holed.y + 2) { holed = null; return false; }
        if (!dragon.onGround() || blows.rest > 0 || now() < breakAt) return false;
        breakAt = now() + 15;
        boolean out = prey != null && way.barge.begin(prey.at);
        double first = random().nextDouble() * Math.PI * 2;
        for (int k = 0; k < 8 && !out; k++) out = way.barge.begin(pos.add(Math.cos(first + k * Math.PI / 4) * 14, 0, Math.sin(first + k * Math.PI / 4) * 14));
        if (out) { holed = null; return true; }
        // too high up for that: what is left of the roof comes down, until it can leap
        if (prey == null || !DragonBreak.allowed(level(), dragon)) return false;
        Vec3 to = prey.at.subtract(pos).multiply(1, 0, 1);
        breakAt = now() + 50;
        blows.smashAt(prey, pos.add(to.lengthSqr() < 0.1 ? new Vec3(5, 6, 0) : to.normalize().scale(5).add(0, 6, 0)), true);
        way.freed();
        return true;
    }

    /** For how long now a wall has been all that keeps it from someone, and when it may go through one again. */
    private int walled;
    private long chargeAt;

    /** Hot after them it goes straight through a house, when the way round is much the longer or there is none, or instead of a leap over it. */
    private boolean charge(Quarry q) {
        // behind a wall it goes by their steps
        boolean hears = !q.seen && q.heardAt > q.seenAt && now() - q.heardAt < 25;
        // shut in they are still there, and it is not to be fooled by a moment's quiet
        boolean none = way.hopeless() || way.noWayTo(hears ? q.heard : q.at);
        if (!hears && now() - Math.max(q.seenAt, q.feltAt) > (none ? 220 : 80)) return false;
        Vec3 at = hears ? q.heard : q.at;
        double flat = flat(at, dragon.position());
        boolean hop = way.hops(), round = flat > 5 && flat < 27 && Math.abs(at.y - dragon.getY()) < 3.4 && dragon.onGround()
                && (none || hop || hears || way.going() && way.length() > flat + 9);
        walled = round ? walled + 1 : Math.max(0, walled - 2);
        // a gap too narrow for it is a shelter, for a few breaths
        if (walled < (hop || hears ? 6 : none ? 60 : 14) || now() < chargeAt || blows.rest > 12) return false;
        // not every wall, nor every time; but there is no other way to whoever shuts themselves in
        if (!none && random().nextInt(5) < (hop ? 2 : 1)) { chargeAt = now() + 60; return false; }
        chargeAt = now() + 12;
        if (!way.barge.begin(at)) return false;
        walled = 0;
        chargeAt = now() + 150 + random().nextInt(80);
        return true;
    }

    /** The blow that suits where they stand, less gladly one they keep stepping out of. */
    private boolean choseBlow(Quarry q) {
        LivingEntity body = senses.body(q);
        if (!q.seen || body == null) return false;
        Vec3 pos = dragon.position(), back = pos.add(DragonBody.turned(new Vec3(0, 1.2, DragonBody.HIP_Z - 1), dragon.getYRot()));
        boolean clear = clear(body);
        Act best = null;
        Vec3 aim = null;
        double most = 0.12;
        for (Act a : BLOWS) {
            // where they will be when it falls, and how far off its line that still is once it has turned as far as it can by then
            Vec3 soon = q.ahead(pos, a.hit * 0.9), own = DragonBody.own(soon.subtract(pos), dragon.getYRot());
            double flat = Math.hypot(own.x, own.z), turn = Math.abs(Math.atan2(own.x, own.z)) * Mth.RAD_TO_DEG;
            double fit = switch (a) {
                case SNAP -> clear && turn < 45 + 45 && flat > 2.5 && Math.hypot(flat - 2.9, own.y - 4.6) < DragonBody.REACH + 0.6 ? flat > 5.5 ? 1.2 : 0.8 : 0;
                case CLAW -> clear && turn < 40 + 62 && flat < 6.8 && own.y > -4 && own.y < 4 ? 1.1 : 0;
                case TAIL -> turn > 80 && own.y > -1 && own.y < 1.5 && swept(own) && blows.clear(level(), back, body) ? 1.4 : 0;
                case SMASH -> turn < 60 + 30 && flat > 1.5 && flat < 7.8 && own.y > -2.5 && own.y < 4 ? clear ? 0.7 : 1 : 0;
                default -> 0;
            };
            if (fit == 0) continue;
            fit *= Math.pow(0.5, q.dodged(a)) * (a == lastBlow ? 0.6 : 1) * (0.75 + random().nextDouble() * 0.5);
            if (fit > most) { most = fit; best = a; aim = soon; }
        }
        double flat = Math.hypot(q.at.x - pos.x, q.at.z - pos.z), up = q.at.y - pos.y;
        if (best == null && flat < 3.5 && up < -1 && up > -8 && !clear && DragonBreak.allowed(level(), dragon) && (lastBlow != Act.SMASH || blows.broke > 0)) {
            // right under its feet, with a roof between
            lastBlow = Act.SMASH;
            way.hold(null);
            blows.smashAt(q, new Vec3(q.at.x, pos.y - 0.5, q.at.z), true);
            return true;
        }
        if (best == null) {
            // all of it was stepped out of too often: it moves, and by and by dares again
            if (flat < 9 && dragon.tickCount % 20 == 0) for (Act a : BLOWS) if (q.dodged(a) > 1.5 && (a != Act.SMASH || clear) && random().nextInt(5) == 0) q.felt(a, true);
            return false;
        }
        lastBlow = best;
        way.hold(null);
        blows.begin(best, best == Act.CLAW ? DragonBody.own(aim.subtract(pos), dragon.getYRot()).x > 0 : random().nextBoolean(), q, aim.add(0, best == Act.SMASH ? 0.2 : q.tall * 0.5, 0));
        return true;
    }

    /** Whether someone is where its blows can get at them now, with nothing between that has turned them aside before. */
    private boolean handy(Quarry q) {
        if (!q.seen || Math.hypot(q.at.x - dragon.getX(), q.at.z - dragon.getZ()) > 10 || Math.abs(q.at.y - dragon.getY()) > 6 || dragon.inside(q.at).distanceTo(q.at) > 6) return false;
        LivingEntity body = senses.body(q);
        return q.vain < 2 || body != null && clear(body);
    }

    private boolean clear(LivingEntity body) {
        return blows.clear(level(), dragon.position().add(DragonBody.neckBase(dragon.getYRot())), body);
    }

    /** Whether the tail's swing passes there. */
    private static boolean swept(Vec3 own) {
        double z = DragonBody.HIP_Z - 1 - own.z, far = Math.hypot(own.x, z);
        return far > 1 && far < DragonBody.TAIL - 1.5 && Math.abs(Math.atan2(own.x, z)) * Mth.RAD_TO_DEG < DragonBody.SWEEP - 8;
    }

    // ------------------------------------------------------------------------------------------------ someone in the air

    /** Nobody flies over its city: whatever it was at, it turns to them. */
    private void skyward(Quarry q) {
        long now = now();
        if (q != prey) blows.rest = Math.max(blows.rest, 6);
        prey = q;
        if (q == shunned) shunned = null;
        q.balked = q.beyond = q.vain = 0;
        senses.drop();
        if (dragon.mood() != Mood.HURT) dragon.mood(Mood.HUNTING);
        uneasyUntil = 0;
        feigned = closing = false;
        dragon.aimAt(senses.body(q));
        if (plan == Plan.PERCH || plan == Plan.PEEK || dragon.act() == Act.SNIFF || dragon.act() == Act.PEER) dragon.act(Act.NONE);
        if (blows.striking() || way.leaping() || dragon.busy()) return;
        dragon.gaze(q.at);
        if (plan != Plan.SKY) become(Plan.SKY);
        boolean fresh = now - skyAt > 160;
        if (fresh) { upSince = now; vaults = 0; }
        skyAt = now;
        if (!fresh || now - cried < 200 || q.at.distanceTo(dragon.position()) < 9) return;
        // it stands and roars; soon after one roar it cries out as it runs
        cried = now;
        dragon.voice.say(DragonVoice.Call.ROAR, 1);
        if (now - roared < 600) return;
        roared = now;
        way.hold(null);
        dragon.act(Act.ROAR);
    }

    /** Leaves the ground at someone in the air: whether they are still there to be leapt at. */
    boolean sprung() {
        return prey != null && prey.aloft;
    }

    /** Gathered to fly, and nothing came of it: it goes on foot for a while, or it would only ever gather after someone who is now up, now down. */
    void staysDown() {
        soarAt = now() + 140;
    }

    private void sky() {
        Quarry q = prey;
        long now = now();
        Vec3 pos = dragon.position();
        skyAt = now;
        dragon.gaze(q.at.add(0, q.tall * 0.6, 0));
        double flat = flat(q.at, pos), up = q.at.y - pos.y;
        if (blows.rest <= 0 && dragon.onGround()) {
            if (flat < 10 && up < 9.5 && choseBlow(q)) return;
            if (!eager && now >= vaultAt && way.vault(q)) {
                vaultAt = now + 90 + random().nextInt(50);
                vaults++;
                dragon.voice.say(DragonVoice.Call.GROWL, 1);
                dragon.sound(ModSounds.DRAGON_WINGS, 3, 0.75f);
                return;
            }
        }
        if (now >= soarAt && dragon.onGround()) {
            soarAt = now + 12;
            // on foot and by leaps first: it is heavy, and flies only after whom it cannot have so
            boolean past = flat > 40 || up > 26, vain = vaults > 2 || lost > 1 || way.spent();
            if (now - upSince > (past || eager ? 60 : vain ? 110 : 280) && way.wings.launch(q.at)) { vaults = 0; to = null; scan = null; return; }
        }
        // where they are flying to, as far on as it takes to get there; and across the city one leg at a time
        Vec3 run = q.speed.multiply(1, 0, 1).scale(Math.min(70, flat / 0.4)), ahead = q.at.add(run.length() > 60 ? run.normalize().scale(60) : run);
        ahead = dragon.inside(ahead);
        double far = flat(ahead, pos);
        boolean leg = far > LEG;
        // nothing leads there, and it cannot even take the few steps that way
        boolean penned = scan == null && way.penned(), vainly = penned || way.spent() || way.hopeless() && way.wedged();
        // no use in trying that again: off it at once
        if (penned) { from = pos; lost = Math.max(lost, 1); }
        if (scan == null && (to == null || now > keepUntil || vainly || !leg && flat(ahead, to) > 13)) {
            // a leg that came to nothing is tried again to one side, then farther round, until it gets on
            if (!penned && (flat(pos, from) > 8 || !leg && !vainly)) { lost = 0; from = pos; }
            else lost = lost >= 9 ? 0 : lost + 1;
            Vec3 way = ahead.subtract(pos).multiply(1, 0, 1);
            if (leg) way = way.normalize().scale(lost > 5 ? LEG / 2 : LEG - 8).yRot(lost == 0 ? 0 : (lost % 2 == 0 ? 1 : -1) * 0.45f * ((lost + 1) / 2));
            Vec3 about = dragon.inside(pos.add(way));
            double ground = ground(new Vec3(about.x, Math.max(q.at.y, pos.y) + 1, about.z));
            scan = new Vec3(about.x, leg ? ground : Mth.clamp(q.at.y - 11, ground, ground + 16), about.z);
        }
        if (scan != null) {
            List<Vec3> spots = way.spots(scan, 0, leg ? 12 : 14, 22);
            if (spots != null) {
                Vec3 round = scan;
                scan = null;
                keepUntil = now + (leg ? lost > 0 ? 70 : 130 : 60 + random().nextInt(40));
                spots.removeIf(s -> !dragon.within(s));
                // under them rather than over them; on the way across the city either will do, and so it will where all is higher
                if (!leg && spots.stream().anyMatch(s -> s.y <= q.at.y - 1)) spots.removeIf(s -> s.y > q.at.y - 1);
                // on a height or in a yard that no way leads out of: it has wings
                if (lost > 1 && dragon.onGround()) {
                    spots.sort(Comparator.comparingDouble(s -> flat(s, round)));
                    for (Vec3 s : spots) if ((lost > 3 || s.y < pos.y - 6) && flat(s, pos) > 9 && way.soar(s)) { to = s; lost = 0; return; }
                    // what bars the way to them may be the very tower it is on: then off it by another side
                    Vec3 off = aside(lost > 3);
                    if (off != null) { to = off; lost = 0; return; }
                }
                // high enough to have them in one leap, and near where they will be
                Vec3 best = leg ? spots.stream().min(Comparator.comparingDouble(s -> flat(s, round) + 0.5 * Math.abs(s.y - pos.y))).orElse(null)
                        : spots.stream().min(Comparator.comparingDouble(s -> flat(s, round) + 1.1 * Math.max(0, q.at.y - s.y - 16) + Math.max(0, 6 - q.at.y + s.y) + 0.25 * flat(s, pos))).orElse(null);
                if (best != null) to = best;
                else if (to == null) to = new Vec3(round.x, ground(round.add(0, 1, 0)), round.z);
            }
        }
        if (to == null) { way.hold(q.at); return; }
        way.go(to, 2.5, 3, 3, 1.55, true);
        if (way.arrived()) {
            way.hold(q.at);
            if (leg) keepUntil = 0;
        }
    }

    /** Off to some place round it from which it may get on, whichever side that is: down, or if {@code any} wherever there is room. Where to, or null if none turns up. */
    private Vec3 aside(boolean any) {
        Vec3 pos = dragon.position();
        for (int i = 0; i < 8; i++) {
            double a = random().nextDouble() * Math.PI * 2, d = 9 + random().nextDouble() * 15;
            Vec3 at = new Vec3(pos.x + Math.cos(a) * d, pos.y + (any ? 24 : 1), pos.z + Math.sin(a) * d);
            Vec3 s = way.standing(new Vec3(at.x, ground(at), at.z), 3, 3);
            if (s != null && dragon.within(s) && (any || s.y < pos.y - 6) && way.soar(s)) return s;
        }
        return null;
    }

    /** The height of what lies under a place. */
    private double ground(Vec3 at) {
        var hit = level().clip(new net.minecraft.world.level.ClipContext(at, at.add(0, -110, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, dragon));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? dragon.getY() : hit.getLocation().y;
    }

    private void perch() {
        Quarry q = prey;
        if (q == null || !q.seen && now() - Math.max(q.seenAt, q.feltAt) > 140) { become(Plan.HUNT); return; }
        Vec3 pos = dragon.position(), at = q.at;
        double flat = Math.hypot(at.x - pos.x, at.z - pos.z), up = at.y - pos.y;
        dragon.gaze(at);
        if (flat < 8 && up < 8 && up > -4) { q.beyond = 0; become(Plan.HUNT); return; }
        if (up <= -4) { rim(q, flat); return; }
        boolean may = DragonBreak.allowed(level(), dragon) && stage < 2 && (q.firm == null || q.firm.distanceTo(at) > 4);
        if (!may || since > 220) { balk(q); return; }
        way.go(new Vec3(at.x, pos.y, at.z), 5.5, 50, 50, 1.1, true);
        if (!way.arrived() && !way.spent()) return;
        if (flat > 8.6) { balk(q); return; }
        if (since > 4 && lastBlow == Act.SMASH && blows.broke > 0) {
            // something gave: perhaps there is a way now
            lastBlow = Act.NONE;
            way.freed();
            if (q.at.y - pos.y < 8) { q.beyond = 0; become(Plan.HUNT); return; }
        } else if (lastBlow == Act.SMASH && since > 4 && blows.rest > 0 && blows.broke == 0) {
            if (++stage >= 2) q.firm = at;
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

    /** Someone is down where it cannot follow: it looks in over the rim for a while, then waits for them out of sight. */
    private void rim(Quarry q, double flat) {
        if (stage == 0) {
            way.go(q.at, 5.5, 50, 50, 1, true);
            if (!way.arrived() && !way.spent() && since < 220) return;
            stage = 1;
            since = 0;
            return;
        }
        way.hold(q.at);
        if (flat < 10) dragon.act(Act.PEER);
        if (since < 90) return;
        q.beyond = 0;
        if (++q.balked >= TRIES) { giveUp(q); return; }
        house.den = q.at;
        become(Plan.FEIGN);
    }

    /** One more try at someone came to nothing: out of their sight, or, when it has been often enough, away from there. */
    private void balk(Quarry q) {
        q.beyond = 0;
        if (++q.balked >= TRIES) giveUp(q);
        else become(Plan.COVER);
    }

    /** It leaves them where they are, and for a good while does not mind them while they keep off. Later it may try once more. */
    private void giveUp(Quarry q) {
        q.balked = TRIES - 1;
        q.beyond = 0;
        q.anger = 0.6;
        shunned = q;
        shunUntil = now() + 900;
        if (prey == q) prey = null;
        if (dragon.mood() != Mood.HURT) dragon.mood(Mood.WARY);
        become(Plan.LEAVE);
    }

    /** Whether whoever it has left alone would see it there. */
    private boolean watched(Vec3 at) {
        return shunned != null && now() < shunUntil && senses.sees(shunned.at.add(0, 1.6, 0), at.add(0, 5, 0));
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private void leave() {
        if (shunned == null) { rest(60); return; }
        if (to == null) {
            Vec3 pos = dragon.position();
            List<Vec3> spots = way.spots(pos, 6, 40, 48);
            if (spots == null) return;
            // out of sight at best; else away from them or along, but not back past them, nor to the foot of where they stand
            spots.removeIf(s -> !dragon.within(s) || flat(s, shunned.at) < 14 && flat(s, shunned.at) < flat(pos, shunned.at) + 4
                    || watched(s) && s.distanceTo(shunned.at) < pos.distanceTo(shunned.at) - 3);
            if (spots.isEmpty()) spots.add(pos);
            double[] worth = spots.stream().mapToDouble(s -> s.distanceTo(shunned.at) + (watched(s) ? 0 : 30)).toArray();
            int best = 0;
            for (int i = 1; i < worth.length; i++) if (worth[i] > worth[best]) best = i;
            to = spots.get(best);
            wait = 160 + random().nextInt(160);
        }
        if (stage == 0) {
            way.go(to, 2, 4, 4, 1.1, true);
            dragon.gaze(null);
            if (way.arrived() || way.spent() || since > 400) { stage = 1; since = 0; }
            return;
        }
        way.hold(shunned.at);
        glance();
        if (since > wait) become(Plan.PATROL);
    }

    private void cover() {
        Quarry q = prey;
        if (q == null) { rest(60); return; }
        if (to == null) {
            Vec3 eye = q.at.add(0, 1.6, 0), pos = dragon.position();
            List<Vec3> spots = way.spots(pos, 5, 30, 48);
            if (spots == null) return;
            spots.removeIf(s -> !dragon.within(s));
            List<Vec3> hidden = new ArrayList<>(spots);
            // right under someone up there is no cover: they need only lean out
            hidden.removeIf(s -> eye.y > pos.y + 6 && flat(s, eye) < 9 || senses.sees(eye, s.add(0, 5, 0)) || senses.sees(eye, s.add(0, 2, 0)));
            // near at hand, but round another side of them each time
            Vec3 from = pos.subtract(q.at).multiply(1, 0, 1).normalize();
            to = hidden.stream().min(Comparator.comparingDouble(s -> s.distanceTo(pos) + 6 * s.subtract(q.at).multiply(1, 0, 1).normalize().dot(from)))
                    // nowhere to hide: as far from them as it can get
                    .orElseGet(() -> spots.stream().max(Comparator.comparingDouble(s -> s.distanceTo(q.at))).orElse(pos));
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
        if (since < wait) return;
        q.beyond = 0;
        become(Plan.HUNT);
    }

    private void startSearch() {
        startSearch(prey != null ? prey.at : to != null ? to : dragon.position());
    }

    /** Outward from a place, first the way they went when that is known. */
    private void startSearch(Vec3 about) {
        become(Plan.SEARCH);
        trail.clear();
        lookRound = about;
        wait = 900;
    }

    /** Where to search, once it has looked about: nearest first, rather on the side they went to. Whether that is settled. */
    private boolean trailed() {
        if (lookRound == null) return true;
        Vec3 last = lookRound, run = prey == null ? Vec3.ZERO : prey.speed.multiply(1, 0, 1);
        List<Vec3> spots = way.spots(last, 5, 26, 20);
        if (spots == null) return false;
        lookRound = null;
        spots.removeIf(s -> !dragon.within(s));
        Vec3 head = run.length() > 0.05 ? run.normalize() : Vec3.ZERO;
        spots.sort(Comparator.comparingDouble(s -> s.distanceTo(last) - 14 * s.subtract(last).normalize().dot(head)));
        Vec3 before = last;
        for (Vec3 s : spots) {
            if (trail.size() >= 6 || s.distanceTo(before) < 6) continue;
            trail.add(s);
            before = s;
        }
        return true;
    }

    private void search() {
        if (!trailed()) return;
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
            List<Vec3> spots = way.spots(pos, 12, 34, 60);
            if (spots == null) return;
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
        if (outUntil > 0) {
            way.hold(null);
            if (now() >= outUntil) wake(null);
            else if (a == Act.SLEEP && dragon.tickCount % 110 == 0) dragon.sound(ModSounds.DRAGON_BREATH, 1.4f, 0.7f);
            else if (!dragon.asleep() && a != Act.STAGGER) dragon.act(dragon.onGround() ? Act.SETTLE : Act.STAGGER);
            return true;
        }
        if (a != Act.SETTLE && a != Act.SLEEP && a != Act.WAKE) return false;
        way.hold(null);
        Vec3 flier = senses.flier();
        if (a == Act.WAKE) {
            // up on its feet, and somebody is still in the air: that is no time to stretch
            if (flier == null || dragon.actTick() < 54) return true;
            dragon.act(Act.NONE);
            return false;
        }
        // in its own bed it feels whoever takes off; on a cloud of theirs it sleeps on
        if (flier != null && a == Act.SLEEP && bed == null && CloudBed.nearest(level(), dragon.position(), 6, BED) == null) {
            wake(null);
            senses.roused(flier);
            return true;
        }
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

    void knockOut(int ticks) {
        outUntil = now() + ticks;
        deepUntil = now() + Math.min(DEEP, ticks);
        if (dragon.asleep()) return;
        become(Plan.REST);
        dragon.gaze(null);
        dragon.aimAt(null);
        dragon.act(Act.STAGGER, random().nextBoolean());
        prey = null;
        senses.drop();
        dragon.mood(Mood.CALM);
    }

    void wake(Vec3 by) {
        outUntil = 0;
        if (!dragon.asleep()) return;
        if (bed != null) bed.farewell(dragon);
        bed = null;
        bedless = 0;
        woken++;
        wakefulUntil = now() + 1200L * woken;
        senses.stirred = 0;
        dragon.act(Act.WAKE);
        dragon.mood(Mood.WARY);
        dragon.voice.say(DragonVoice.Call.GROWL, 1);
        rest(20);
        if (by != null) senses.noise(by, 60, null);
    }

    // ------------------------------------------------------------------------------------------------ told by the body

    void hurt(DamageSource source, float amount) {
        hurtAt = now();
        drowsy = 0;
        if (now() < deepUntil && outUntil > 0) return;
        Vec3 from = source.getSourcePosition();
        LivingEntity who = source.getEntity() instanceof LivingEntity e && e != dragon ? e : null;
        boolean slept = dragon.asleep();
        if (slept) wake(null);
        Quarry q = senses.struck(who, source.getDirectEntity(), from, amount);
        if (q == null) {
            // what hurt it where it stood, with nobody by, it keeps away from
            Vec3 at = who == null && from != null ? from : dragon.position();
            if (dreads.stream().noneMatch(d -> d.at.distanceTo(at) < 3)) dreads.add(new Dread(at, now() + 6000));
            if (dreads.size() > 24) dreads.removeFirst();
            if (prey == null && !slept && (plan == Plan.REST || plan == Plan.PATROL && who != null || plan == Plan.LOOK && who != null)) {
                // it does not lie there and wonder: off that spot, and to see who it was
                if (dragon.mood() == Mood.CALM) dragon.mood(Mood.WARY);
                startSearch(at);
                senses.drop();
            }
            if (plan == Plan.COVER && prey != null) foiled(prey);
            return;
        }
        boolean touch = who.distanceTo(dragon) < 7;
        if (plan == Plan.WITHDRAW) { if (prey == null) prey = q; return; }
        // someone at its flank while it is after, or on its way from, another
        if (touch && q != prey && (prey == null || !handy(prey)) || touch && (plan == Plan.COVER || plan == Plan.LEAVE)) {
            prey = q;
            q.beyond = 0;
            if (dragon.mood() != Mood.HURT) dragon.mood(Mood.HUNTING);
            if (plan != Plan.HUNT) become(Plan.HUNT);
        }
        else if (q == shunned && now() < shunUntil) {
            // still in their sight: it goes on, it does not come back for more
            if (prey == null && (plan != Plan.LEAVE || stage == 1)) become(Plan.LEAVE);
        }
        else if (prey == null) {
            prey = q;
            q.beyond = 0;
            if (dragon.mood() != Mood.HURT) dragon.mood(Mood.HUNTING);
            become(Plan.HUNT);
        }
        else if (q == prey && (plan == Plan.SEARCH || plan == Plan.FEIGN)) become(Plan.HUNT);
        // shot at while it waits or while they are out of reach: it does not stand there
        else if (plan == Plan.COVER) foiled(prey);
        else if (q == prey && q.beyond > 8 && plan == Plan.HUNT) become(Plan.PERCH);
    }

    /** Struck where it meant to be safe, or long on the way there. */
    private void foiled(Quarry q) {
        if (stage == 1 || since > 100) balk(q);
    }

    void show(LivingEntity e) {
        prey = senses.quarries.computeIfAbsent(e.getUUID(), Quarry::new);
        prey.at = e.position();
        prey.feltAt = now();
        dragon.mood(Mood.HUNTING);
        become(Plan.HUNT);
    }

    /** All it was after is gone from its mind. */
    void forget() {
        senses.quarries.clear();
        senses.drop();
        prey = shunned = null;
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
        way.wings.save(tag);
    }

    void load(CompoundTag tag) {
        careful = tag.getBoolean("Careful");
        withdrawn = tag.getInt("Withdrawn");
        woken = tag.getInt("Woken");
        way.wings.load(tag);
    }
}
