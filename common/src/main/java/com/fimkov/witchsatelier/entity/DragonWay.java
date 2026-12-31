package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The dragon's legs and wings: it is told where to be and how fast, finds the way with {@link DragonSearch} a little each
 * tick, walks it with turns as wide as its body needs, leaps where the way leaps, and notices when it gets nowhere.
 */
final class DragonWay {
    private static final long SEARCH_NANOS = 500_000;
    private static final double GRAVITY = 0.05;
    private static final long SPOTS_NANOS = 700_000;
    /** Water over its feet when it swims: a little less than what the search counts with, so that a bank as high as its step still is one. */
    private static final double DRAUGHT = DragonGround.DRAUGHT - 0.15;

    private final LabyrinthDragonEntity dragon;
    final DragonWings wings;
    final DragonBarge barge;
    private final DragonGround ground = new DragonGround();
    private DragonGround scout, field;
    private Spots spots;

    private Vec3 goal;
    private double near, up, down, pace;
    private boolean keen;
    private DragonSearch search;
    private List<DragonSearch.Step> steps = List.of();
    private int next, sinceSearch = 1000;
    private boolean reaches = true;
    private float length;
    private Vec3 pathGoal;
    /** Where nothing led when it last looked to the end, and when that was: it still knows while it looks again. */
    private Vec3 nowhere;
    private int nowhereAt;

    /** What it turns to when it does not walk. */
    private Vec3 face;
    private double speed, fall;
    /** The highest it was since it last stood. */
    private double fellFrom = Double.NaN;
    private Leap leap;
    private DragonSearch.Step gathering;
    /** What it keeps before it while it leaps aside, or null when it looks where it leaps. */
    private Vec3 facing;
    /** Whether this leap is meant for whoever is under it. */
    private boolean stamping;
    /** Gathering to leap at someone in the air; where to is only settled as it leaves the ground. */
    private boolean vaulting;
    /** Whether the goal lies past its border, so that it only goes as far as that. */
    private boolean fenced;

    private Vec3 mark = Vec3.ZERO;
    private float markYaw;
    private int still, stuck, stuckFor;
    private boolean penned;
    /** Ticks it has been told to go and has not moved, whatever the reason; and where. */
    private int idle;
    private Vec3 idleAt = Vec3.ZERO;
    /** Places where it got nowhere, kept off for a while. */
    private final List<Vec3> shut = new ArrayList<>();

    DragonWay(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
        wings = new DragonWings(dragon);
        barge = new DragonBarge(dragon);
    }

    /** One leap: up until it clears {@code over}, across, and down. */
    private static final class Leap {
        final Vec3 from, to;
        final double rise, vy, whole, start, stop;
        /** The top of a leap at someone in the air, and where they are to be then; null for any other. */
        final Vec3 top, mark;
        int t;

        /** Up to a place in the air and down again beyond it, in one bow. */
        Leap(Vec3 from, Vec3 top, Vec3 to, Vec3 mark) {
            this.from = from;
            this.to = to;
            this.top = top;
            this.mark = mark;
            rise = top.y - from.y;
            vy = Math.sqrt(2 * GRAVITY * rise);
            whole = vy / GRAVITY + Math.sqrt(2 * (top.y - to.y) / GRAVITY);
            start = 0;
            stop = whole;
        }

        double peak() {
            return vy / GRAVITY;
        }

        Leap(Vec3 from, Vec3 to, double over) {
            this.from = from;
            this.to = to;
            top = mark = null;
            double flat = Math.hypot(to.x - from.x, to.z - from.z);
            double high = Math.max(over, Math.max(from.y, to.y)) + 1.4 + flat * 0.13;
            rise = high - from.y;
            vy = Math.sqrt(2 * GRAVITY * rise);
            double peak = vy / GRAVITY;
            whole = peak + Math.sqrt(2 * (high - to.y) / GRAVITY);
            // it goes across only while it is over what is in its way
            double clear = Math.sqrt(2 * (high - Math.max(over, to.y) - 0.15) / GRAVITY);
            start = over > from.y + 0.5 ? Math.max(0, peak - Math.sqrt(2 * (high - over - 0.15) / GRAVITY)) : 0;
            stop = Math.min(whole, peak + clear);
        }

        Vec3 at(double t) {
            double y = from.y + vy * t - GRAVITY * t * t / 2;
            // coming down it goes no deeper than that; on its way up to a higher place it passes everything below
            if (t > vy / GRAVITY) y = Math.max(y, to.y - 1);
            if (top != null) {
                // at a steady pace to under the top, then at the pace that is left, the one going over into the other
                double p = peak(), s = Mth.clamp(t, 0, whole), k = s < p ? s / p : 1 + (s - p) / (whole - p);
                Vec3 a = from.lerp(top, Math.min(k, 1)), b = top.lerp(to, Math.max(0, k - 1));
                double bend = Math.max(0, 1 - Math.abs(k - 1) / 0.5);
                Vec3 in = top.subtract(from), out = to.subtract(top);
                Vec3 flat = (k < 1 ? a : b).add(out.subtract(in).scale(0.125 * bend * bend));
                return new Vec3(flat.x, y, flat.z);
            }
            double k = Mth.clamp((t - start) / (stop - start), 0, 1);
            k = k * k * (3 - 2 * k) * 0.4 + k * 0.6;
            return new Vec3(Mth.lerp(k, from.x, to.x), y, Mth.lerp(k, from.z, to.z));
        }
    }

    // ------------------------------------------------------------------------------------------------ being told

    /**
     * Go there, to within {@code near} on the flat and with the goal at most {@code up} over and {@code down} under its feet.
     * Told the same again it only goes on. Past its border it never goes: then it comes as near as it may.
     *
     * @param pace share of its full speed; {@code keen}: leaps come easier to it
     */
    void go(Vec3 goal, double near, double up, double down, double pace, boolean keen) {
        boolean fresh = this.goal == null || pathGoal == null;
        Vec3 may = dragon.inside(goal);
        fenced = may != goal;
        if (fenced) near = Math.max(1, near - may.distanceTo(goal));
        goal = may;
        this.goal = goal;
        this.near = near;
        this.up = up;
        this.down = down;
        this.pace = pace;
        this.keen = keen;
        face = null;
        if (search != null || leap != null || gathering != null) return;
        double moved = fresh ? 99 : pathGoal.distanceTo(goal), far = dragon.position().distanceTo(goal);
        boolean ran = next >= steps.size() && !arrived();
        if (fresh && sinceSearch > 4 || moved > Math.max(1.5, far * 0.15) && sinceSearch > 12 || ran && sinceSearch > 30 || sinceSearch > 160) look();
    }

    private void look() {
        sinceSearch = 0;
        pathGoal = goal;
        search = new DragonSearch((ServerLevel) dragon.level(), ground, dragon.position(), goal, near, up, down, keen, this::shy);
    }

    private double shy(Vec3 at) {
        double cost = dragon.mind.dread(at) + (dragon.within(at) ? 0 : 30);
        for (Vec3 s : shut) if (s.distanceToSqr(at) < 6) cost += 14;
        return cost;
    }

    /** Stand, and turn to {@code face} if there is one. */
    void hold(Vec3 face) {
        goal = null;
        pathGoal = null;
        search = null;
        gathering = null;
        steps = List.of();
        next = 0;
        still = 0;
        idle = 0;
        fenced = false;
        this.face = face;
    }

    boolean arrived() {
        if (goal == null) return true;
        Vec3 p = dragon.position();
        double dy = goal.y - p.y;
        // the way there is walked to its end: the search and the feet need not agree to the last half block
        if (reaches && search == null && pathGoal != null && pathGoal.distanceToSqr(goal) < 1 && next > 0 && next >= steps.size() && !leaping()) return true;
        return Math.hypot(goal.x - p.x, goal.z - p.z) <= near + 0.8 && dy <= up + 0.5 && -dy <= down + 0.5;
    }

    /** Whether a finished search found that nothing leads all the way there. */
    boolean hopeless() {
        return goal != null && search == null && !reaches && pathGoal != null;
    }

    /** Whether nothing led there when it last looked, however often it looks again meanwhile. */
    boolean noWayTo(Vec3 at) {
        return nowhere != null && dragon.tickCount - nowhereAt < 200 && nowhere.distanceToSqr(at) < 16;
    }

    /** As near as it may come to someone past its border. */
    boolean fenced() {
        return fenced && arrived();
    }

    /** Hopeless, and as near as it can come; or it simply does not get on, whatever holds it. */
    boolean spent() {
        return goal != null && idle > 90 || hopeless() && next >= steps.size() && leap == null && gathering == null;
    }

    boolean flying() {
        return leap != null || wings.flying();
    }

    boolean leaping() {
        return leap != null || gathering != null || wings.active() || barge.active();
    }

    /** On its way down with nothing under it: it minds nothing else until it stands. */
    boolean falling() {
        return !dragon.onGround() && fellFrom - dragon.getY() > 2.5;
    }

    boolean going() {
        return goal != null;
    }

    /** What the way it is on costs from its beginning. */
    float length() {
        return length;
    }

    /** Whether the way it is on goes over something higher than itself by a leap before long. */
    boolean hops() {
        for (int i = next; i < Math.min(steps.size(), next + 14); i++) if (steps.get(i).leap() && steps.get(i).over() > dragon.getY() + 2.5) return true;
        return false;
    }

    /** How many times in a row it got nowhere. */
    int stuck() {
        return stuck;
    }

    /** Whether it has been told to go for a while and has not got off the spot. */
    boolean wedged() {
        return idle > 40;
    }

    /** Whether there has been no room for the leap its way needed, nor for any other near by. Told once. */
    boolean penned() {
        boolean was = penned;
        penned = false;
        return was;
    }

    /** Whether anything solid is right before it, higher than it steps. */
    boolean blocked() {
        Vec3 on = DragonBody.turned(new Vec3(0, DragonBody.STEP, 2.5), dragon.getYRot());
        return !dragon.level().noCollision(dragon, dragon.getBoundingBox().contract(0, DragonBody.STEP, 0).move(on));
    }

    /** What stood in its way is broken: it looks again. */
    void freed() {
        nowhere = null;
        stuck = 0;
        shut.clear();
        pathGoal = null;
        sinceSearch = 100;
    }

    /** The nearest place in that column it could stand on, or null. */
    Vec3 standing(Vec3 at, int up, int down) {
        if (scout == null) scout = new DragonGround();
        scout.open((ServerLevel) dragon.level(), at.x, at.y, at.z);
        int x = scout.cellX(at.x), z = scout.cellZ(at.z), y = scout.standNear(x, z, scout.cellY(at.y), up, down);
        return y < 0 ? null : scout.at(x, y, z);
    }

    /** A look round for places to stand, spread over some ticks: reading that much of the city at once would be felt. */
    private static final class Spots {
        final Vec3 about;
        final double close, far;
        final List<Vec3> found = new ArrayList<>();
        int left, asked;

        Spots(Vec3 about, double close, double far, int tries) {
            this.about = about;
            this.close = close;
            this.far = far;
            left = tries;
        }
    }

    /** Places it could stand on within {@code far} of {@code about}, as they come: some of them low, some of them roofs, none in water. Null while it still looks: ask again next tick. */
    List<Vec3> spots(Vec3 about, double close, double far, int tries) {
        if (field == null) field = new DragonGround();
        int now = dragon.tickCount;
        if (spots == null || now - spots.asked > 3 || spots.close != close || spots.far != far || spots.about.distanceToSqr(about) > 16) {
            field.open((ServerLevel) dragon.level(), about.x, about.y, about.z);
            spots = new Spots(about, close, far, tries);
        }
        Spots s = spots;
        s.asked = now;
        look(field, s, System.nanoTime() + SPOTS_NANOS);
        if (s.left > 0) return null;
        spots = null;
        return s.found;
    }

    private void look(DragonGround in, Spots s, long until) {
        RandomSource r = dragon.getRandom();
        while (s.left > 0) {
            s.left--;
            double a = r.nextDouble() * Math.PI * 2, d = Mth.lerp(Math.sqrt(r.nextDouble()), s.close, s.far);
            int x = in.cellX(s.about.x + Math.cos(a) * d), z = in.cellZ(s.about.z + Math.sin(a) * d);
            int y = in.standNear(x, z, in.cellY(s.about.y), DragonSearch.LEAP_UP + 6, 24);
            if (y >= 0 && !in.hot(x, z) && !in.afloat(x, z, y)) s.found.add(in.at(x, y, z));
            if (System.nanoTime() > until) return;
        }
    }


    // ------------------------------------------------------------------------------------------------ each tick

    /** Looks for the way and watches that it gets on. Before the act of this tick is chosen. */
    void think() {
        sinceSearch++;
        if (search != null) {
            search.run(SEARCH_NANOS);
            if (search.done) {
                steps = search.way();
                reaches = search.reached;
                nowhere = reaches ? null : pathGoal;
                nowhereAt = dragon.tickCount;
                length = search.length();
                // from the place the search began at, which may be a step aside of where it is; or it has walked on meanwhile
                next = 0;
                while (next + 1 < steps.size() && !steps.get(next + 1).leap()
                        && steps.get(next + 1).at().distanceToSqr(dragon.position()) < steps.get(next).at().distanceToSqr(dragon.position())) next++;
                search = null;
            }
        }
        if (stuckFor > 0 && --stuckFor == 0) {
            stuck = 0;
            shut.clear();
        }
        if (goal == null || leaping() || dragon.busy() || arrived() || dragon.position().distanceToSqr(idleAt) > 0.25) {
            idle = 0;
            idleAt = dragon.position();
        } else idle++;
        boolean wants = goal != null && next < steps.size() && leap == null && gathering == null && !dragon.busy() && slowed() > 0.05;
        if (!wants) { still = 0; mark = dragon.position(); markYaw = dragon.getYRot(); return; }
        if (++still < 25) return;
        still = 0;
        Vec3 p = dragon.position();
        // so large a body needs its time to turn on the spot: that is no obstacle
        boolean turned = Math.abs(Mth.wrapDegrees(dragon.getYRot() - markYaw)) > 25;
        markYaw = dragon.getYRot();
        if (!turned && p.distanceToSqr(mark) < 0.8) balked(steps.get(next).at());
        mark = p;
    }

    /** It does not get to there: it looks for another way. */
    private void balked(Vec3 at) {
        stuck++;
        stuckFor = 300;
        shut.add(at);
        // a search still on its way began here too: begun anew each time it would never come to its end
        if (search == null) look();
        // the search shuns the place; and should that not do, it leaps to wherever it can
        if (stuck != 2 && stuck != 4) return;
        Vec3 p = dragon.position();
        if (scout == null) scout = new DragonGround();
        scout.open((ServerLevel) dragon.level(), p.x, p.y, p.z);
        Spots round = new Spots(p, 5, 13, 12);
        look(scout, round, Long.MAX_VALUE);
        for (Vec3 s : round.found) if (pounce(s, null)) { stuck = 1; break; }
    }

    private boolean clearLeap(Vec3 from, Vec3 to) {
        if (to.y > from.y + DragonSearch.LEAP_UP) return false;
        return clear(new Leap(from, to, Math.max(from.y, to.y)));
    }

    /** A leap borne by its wings, farther and higher than those a way is made of. */
    boolean soar(Vec3 to) {
        if (leaping() || !dragon.onGround() || to.y > dragon.getY() + SOAR || !clear(new Leap(dragon.position(), to, Math.max(dragon.getY(), to.y)))) return false;
        gather(new DragonSearch.Step(to, Math.max(dragon.getY(), to.y)));
        return true;
    }

    private boolean clear(Leap l) {
        ServerLevel level = (ServerLevel) dragon.level();
        for (double t = 2; t < l.whole - 1; t += 2)
            if (!level.noCollision(dragon, dragon.getDimensions(dragon.getPose()).makeBoundingBox(l.at(t)).deflate(0.05))) return false;
        return true;
    }

    /** Leaps there at once if the air is free, keeping {@code facing} before it if that is given; what is under it then feels it land. */
    boolean pounce(Vec3 to, Vec3 facing) {
        if (leaping() || !dragon.onGround() || !clearLeap(dragon.position(), to)) return false;
        gather(new DragonSearch.Step(to, Math.max(dragon.getY(), to.y)));
        this.facing = facing;
        return true;
    }

    /** Leaps up where it stands, to come down with its whole weight on whoever stays under it. */
    boolean stamp() {
        if (leaping() || !dragon.onGround() || !dragon.level().noCollision(dragon, dragon.getBoundingBox().deflate(0.05).expandTowards(0, 5, 0))) return false;
        gather(new DragonSearch.Step(dragon.position(), dragon.getY() + 3));
        stamping = true;
        return true;
    }

    /** The most it rises in a leap at someone in the air, and the least, for it needs the time to draw its neck back. */
    private static final double SOAR = 26, VAULT = 17, VAULT_LEAST = 5;

    /** Gathers to leap at someone in the air, if as they fly now it could have them. */
    boolean vault(DragonSenses.Quarry q) {
        if (leaping() || !dragon.onGround() || bow(q, Act.CROUCH.ticks) == null) return false;
        gather(new DragonSearch.Step(q.at, q.at.y));
        vaulting = true;
        return true;
    }

    /** The leap that brings its jaws to someone in the air if they keep their course, begun in so many ticks; null when there is none. */
    private Leap bow(DragonSenses.Quarry q, int wait) {
        Vec3 from = dragon.position(), mark = null, top = null;
        double t = 16;
        for (int i = 0; i < 4; i++) {
            mark = q.at.add(q.speed.scale(wait + t)).add(0, q.tall * 0.5, 0);
            Vec3 way = mark.subtract(from).multiply(1, 0, 1);
            double flat = way.length(), far = Math.max(0, flat - 5.5);
            // the neck does the rest, up and forward
            top = from.add(flat < 0.1 ? Vec3.ZERO : way.scale(far / flat)).multiply(1, 0, 1).add(0, Mth.clamp(mark.y - 9, from.y + VAULT_LEAST, from.y + VAULT), 0);
            t = Math.sqrt(2 * (top.y - from.y) / GRAVITY);
        }
        Vec3 on = top.subtract(from).multiply(1, 0, 1), neck = new Vec3(top.x, top.y + 5.6, top.z);
        if (on.length() > t * 0.9 || neck.distanceTo(mark) > DragonBody.REACH + 1 || mark.y < top.y + 1) return null;
        for (double beyond : new double[]{0.8, 0.45, 0.15, 0, -0.5, -1}) {
            Vec3 land = standing(new Vec3(top.x + on.x * beyond, Math.min(from.y, top.y), top.z + on.z * beyond), DragonSearch.LEAP_UP, DragonSearch.LEAP_DOWN);
            if (land == null || land.y > top.y - 1.5 || !dragon.within(land)) continue;
            Leap l = new Leap(from, top, land, mark);
            if (clear(l)) return l;
        }
        return null;
    }

    private void gather(DragonSearch.Step to) {
        gathering = to;
        vaulting = false;
        facing = null;
        stamping = false;
        speed = 0;
        dragon.act(Act.CROUCH);
    }

    double slowed() {
        // bonds and cold slow it, but never hold the whole of it
        double now = dragon.getAttributeValue(Attributes.MOVEMENT_SPEED), own = dragon.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        return own <= 0 ? 0 : Math.max(0.3, now / own);
    }

    /** How much still water stands over its feet, by most of its body; 0 on dry land. */
    private double draught() {
        if (!dragon.isInWater()) return 0;
        double[] deep = new double[5];
        net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
        int feet = Mth.floor(dragon.getY() + 0.1);
        for (int i = 0; i < 5; i++) {
            double x = dragon.getX() + (i == 1 ? 1.8 : i == 2 ? -1.8 : 0), z = dragon.getZ() + (i == 3 ? 1.8 : i == 4 ? -1.8 : 0);
            int y = feet;
            while (y < feet + 48 && DragonGround.still(dragon.level().getBlockState(p.set(x, y, z)))) y++;
            if (y > feet) deep[i] = y - 0.11 - dragon.getY();
        }
        java.util.Arrays.sort(deep);
        return deep[2];
    }

    /** The body's own movement, instead of what vanilla makes of a mob's. */
    void travel() {
        if (dragon.isDeadOrDying()) { leap = null; gathering = null; }
        if (leap != null) { fly(); return; }
        if (barge.active()) { fellFrom = Double.NaN; barge.tick(); return; }
        if (wings.active()) {
            long began = System.nanoTime();
            wings.tick();
            dragon.mind.flew(System.nanoTime() - began);
            return;
        }
        if (gathering != null && dragon.act() != Act.CROUCH) {
            // the crouch ran its length; anything else has thrown it off
            DragonSearch.Step to = gathering;
            gathering = null;
            boolean at = vaulting, ready = dragon.act() == Act.NONE && dragon.onGround();
            vaulting = false;
            Leap up = at && ready && dragon.mind.sprung() ? bow(dragon.mind.prey(), 0) : null;
            // have they turned off meanwhile, it only straightens up again
            if (ready && (!at || up != null)) {
                leap = up != null ? up : new Leap(dragon.position(), to.at(), Double.isNaN(to.over()) ? to.at().y : to.over());
                dragon.act(Act.LEAP);
                dragon.sound(com.fimkov.witchsatelier.registry.ModSounds.DRAGON_WINGS, 2.5f, 1);
                fly();
                return;
            }
        }
        Vec3 dir = Vec3.ZERO;
        double want = 0;
        boolean free = !dragon.busy() && !dragon.asleep() && !dragon.stiff() && !dragon.isDeadOrDying();
        double deep = draught();
        // where it is too deep to wade it swims, and swimming it stands as well as on ground: it bites, climbs out and leaps from there
        boolean afloat = deep > DRAUGHT + 0.2 || deep > DRAUGHT - 1 && !dragon.verticalCollisionBelow;
        if (afloat) dragon.setOnGround(true);
        if (gathering != null) turn(vaulting && dragon.mind.prey() != null ? dragon.mind.prey().at : facing != null ? facing : gathering.at(), 7);
        else if (free && goal != null && next < steps.size() && !arrived()) {
            Vec3 p = dragon.position();
            DragonSearch.Step s = steps.get(next);
            // on to the next as soon as this one is under it, exactly only where it must leap
            while (true) {
                double off = Math.hypot(s.at().x - p.x, s.at().z - p.z);
                boolean leapNext = next + 1 < steps.size() && steps.get(next + 1).leap();
                if (s.leap() || off > (leapNext || next + 1 == steps.size() ? 0.35 : 0.9) || Math.abs(s.at().y - p.y) > 1.2) break;
                if (++next >= steps.size()) break;
                s = steps.get(next);
            }
            if (next < steps.size()) {
                if (s.leap()) {
                    if (dragon.onGround()) {
                        // from the very place the way leaps from there is room, beside it perhaps not
                        Vec3 from = steps.get(Math.max(0, next - 1)).at();
                        dir = new Vec3(from.x - p.x, 0, from.z - p.z);
                        double left = dir.length();
                        if (clear(new Leap(p, s.at(), s.over()))) gather(s);
                        else if (left > 0.06) {
                            dir = dir.scale(1 / left);
                            want = Math.min(0.12, left);
                        } else {
                            steps = List.of();
                            next = 0;
                            // the next leap planned from here would hardly fare better: off to wherever there is room
                            stuck = 1;
                            balked(s.at());
                            penned = gathering == null;
                        }
                    }
                } else {
                    Vec3 ahead = steps.get(Math.min(next + 2, steps.size() - 1)).at();
                    if (steps.get(Math.min(next + 1, steps.size() - 1)).leap()) ahead = s.at();
                    double off = turn(ahead.distanceToSqr(p) < 2 ? s.at() : ahead, dragon.mood() == LabyrinthDragonEntity.Mood.CALM ? 4 : 8);
                    double steer = Math.max(0, Math.cos(Math.min(90, off) * Mth.DEG_TO_RAD));
                    dir = new Vec3(s.at().x - p.x, 0, s.at().z - p.z);
                    double left = dir.length();
                    dir = left < 1e-3 ? Vec3.ZERO : dir.scale(1 / left);
                    want = Math.min(pace * slowed() * dragon.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * (0.12 + 0.88 * steer * steer) * (afloat ? 0.6 : 1), Math.max(0.12, left));
                }
            }
        } else if (free && face != null) turn(face, 5);
        else if (free && goal != null && arrived()) turn(goal, 5);
        speed = Mth.lerp(0.22, speed, want);
        if (want == 0 && speed < 0.02) speed = 0;

        if (dragon.onGround() || Double.isNaN(fellFrom)) { fall = 0; fellFrom = dragon.getY(); }
        fellFrom = Math.max(fellFrom, dragon.getY());
        fall = afloat ? Mth.lerp(0.3, fall, Mth.clamp((deep - DRAUGHT) * 0.25, -0.2, 0.3)) : Math.max(dragon.act() == Act.GLIDE ? -0.42 : dragon.stiff() ? -1.6 : -1, fall - 0.08);
        dragon.setDeltaMovement(dir.x * speed, fall, dir.z * speed);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
        if (afloat) dragon.setOnGround(true);
        double fell = fellFrom - dragon.getY();
        if (dragon.onGround()) {
            if (fell > 2.5 && free) { dragon.act(Act.LAND); landed(null); }
            else if (fell > 6 && (dragon.stiff() || dragon.asleep() || dragon.act() == Act.STAGGER || dragon.isDeadOrDying())) crashed(fell);
            else if (dragon.act() == Act.GLIDE || dragon.act() == Act.LEAP) dragon.act(Act.NONE);
            dragon.setDeltaMovement(dragon.getDeltaMovement().multiply(1, 0, 1));
        } else if (fell > 3.5 && free) dragon.act(Act.GLIDE);
    }

    /** Turns its body that way by at most {@code most} degrees; what is still wanting. */
    double turn(Vec3 to, float most) {
        double dx = to.x - dragon.getX(), dz = to.z - dragon.getZ();
        if (dx * dx + dz * dz < 0.04) return 0;
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90, off = Mth.wrapDegrees(want - dragon.getYRot());
        float by = Mth.clamp(off * 0.3f, -most, most);
        dragon.setYRot(Mth.wrapDegrees(dragon.getYRot() + (Math.abs(off) < 0.5f ? off : by)));
        dragon.yBodyRot = dragon.getYRot();
        return Math.abs(Mth.wrapDegrees(off - by));
    }

    private void fly() {
        Leap l = leap;
        l.t++;
        turn(facing != null ? facing : l.mark != null && l.t < l.peak() + 6 ? l.mark : l.to, 9);
        if (l.mark != null && l.t == (int) l.peak() - Act.SNATCH.hit) dragon.mind.blows.begin(Act.SNATCH, dragon.getRandom().nextBoolean(), dragon.mind.prey(), l.mark);
        else if (dragon.act() == Act.NONE) dragon.act(Act.GLIDE);
        Vec3 now = dragon.position(), want = l.at(l.t);
        Vec3 by = want.subtract(now);
        if (by.length() > 2.6) by = by.normalize().scale(2.6);
        dragon.setDeltaMovement(by);
        dragon.move(MoverType.SELF, by);
        dragon.resetFallDistance();
        boolean sinking = l.t > l.vy / GRAVITY;
        // a long way down it spreads its wings
        if (sinking && dragon.act() == Act.LEAP && dragon.getY() - l.to.y > 6) dragon.act(Act.GLIDE);
        boolean off = dragon.horizontalCollision && Math.hypot(want.x - dragon.getX(), want.z - dragon.getZ()) > 1.6;
        if (sinking && !dragon.onGround() && draught() > DRAUGHT - 0.8) dragon.setOnGround(true);
        if (sinking && dragon.onGround() || l.t > l.whole + 6 || off) {
            leap = null;
            penned = false;
            fall = Math.min(0, by.y);
            fellFrom = dragon.getY();
            if (off) {
                pathGoal = null;
                // thrown back to where it leapt from: not the same leap over and over
                if (l.top == null && l.from.distanceToSqr(dragon.position()) < 9) {
                    shut.add(l.to);
                    stuckFor = 300;
                }
            }
            // what was looked for meanwhile began on the other side
            if (search != null) { search = null; sinceSearch = 1000; }
            if (next < steps.size() && steps.get(next).at().distanceToSqr(dragon.position()) < 4) next++;
            else {
                // the way it had does not go on from here
                steps = List.of();
                next = 0;
                pathGoal = null;
                sinceSearch = 1000;
            }
            if (dragon.onGround()) {
                Act was = dragon.act();
                // sprung back from someone it is on its feet at once, to bite as they come after it
                if (was == Act.LEAP || was == Act.GLIDE || was == Act.SNATCH) dragon.act(facing != null ? Act.NONE : Act.LAND);
                landed(l.from, l.from.y + l.rise - dragon.getY());
            }
            dragon.setDeltaMovement(Vec3.ZERO);
        }
    }

    /** Stone, asleep or dead it cannot break its fall. */
    private void crashed(double fell) {
        landed(dragon.position().add(0, fell, 0), fell);
        if (dragon.isAlive()) dragon.hurt(dragon.damageSources().fall(), (float) Math.min(30, fell));
    }

    /** Back on its feet from a flight begun there. */
    void down(Vec3 from) {
        fall = 0;
        fellFrom = dragon.getY();
        sinceSearch = 1000;
        landed(from, 20);
    }

    private void landed(Vec3 from) {
        landed(from, 0);
    }

    /** {@code fell}: from how high it came down. */
    private void landed(Vec3 from, double fell) {
        speed = 0;
        dragon.sound(com.fimkov.witchsatelier.registry.ModSounds.DRAGON_STEP, 3, 0.7f);
        dragon.mind.blows.landing(from != null && (stamping || from.distanceTo(dragon.position()) > 5), from == null ? 0 : fell);
        stamping = false;
    }
}
