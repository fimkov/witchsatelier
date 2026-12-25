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

    private final LabyrinthDragonEntity dragon;
    private final DragonGround ground = new DragonGround();
    private DragonGround scout;

    private Vec3 goal;
    private double near, up, down, pace;
    private boolean keen;
    private DragonSearch search;
    private List<DragonSearch.Step> steps = List.of();
    private int next, sinceSearch = 1000;
    private boolean reaches = true;
    private float length;
    private Vec3 pathGoal;

    /** What it turns to when it does not walk. */
    private Vec3 face;
    private double speed, fall;
    /** The highest it was since it last stood. */
    private double fellFrom = Double.NaN;
    private Leap leap;
    private DragonSearch.Step gathering;

    private Vec3 mark = Vec3.ZERO;
    private int still, stuck, stuckFor;
    /** Places where it got nowhere, kept off for a while. */
    private final List<Vec3> shut = new ArrayList<>();

    DragonWay(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    /** One flight: up until it clears {@code over}, across, and down. */
    private static final class Leap {
        final Vec3 from, to;
        final double rise, vy, whole, start, stop;
        int t;

        Leap(Vec3 from, Vec3 to, double over) {
            this.from = from;
            this.to = to;
            double flat = Math.hypot(to.x - from.x, to.z - from.z);
            double top = Math.max(over, Math.max(from.y, to.y)) + 1.4 + flat * 0.13;
            rise = top - from.y;
            vy = Math.sqrt(2 * GRAVITY * rise);
            double peak = vy / GRAVITY;
            whole = peak + Math.sqrt(2 * (top - to.y) / GRAVITY);
            // it goes across only while it is over what is in its way
            double clear = Math.sqrt(2 * (top - Math.max(over, to.y) - 0.15) / GRAVITY);
            start = over > from.y + 0.5 ? Math.max(0, peak - Math.sqrt(2 * (top - over - 0.15) / GRAVITY)) : 0;
            stop = Math.min(whole, peak + clear);
        }

        Vec3 at(double t) {
            double k = Mth.clamp((t - start) / (stop - start), 0, 1);
            k = k * k * (3 - 2 * k) * 0.4 + k * 0.6;
            return new Vec3(Mth.lerp(k, from.x, to.x), Math.max(from.y + vy * t - GRAVITY * t * t / 2, to.y - 1), Mth.lerp(k, from.z, to.z));
        }
    }

    // ------------------------------------------------------------------------------------------------ being told

    /**
     * Go there, to within {@code near} on the flat and with the goal at most {@code up} over and {@code down} under its feet.
     * Told the same again it only goes on.
     *
     * @param pace share of its full speed; {@code keen}: leaps come easier to it
     */
    void go(Vec3 goal, double near, double up, double down, double pace, boolean keen) {
        boolean fresh = this.goal == null || pathGoal == null;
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
        double cost = dragon.mind.dread(at);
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
        this.face = face;
    }

    boolean arrived() {
        if (goal == null) return true;
        Vec3 p = dragon.position();
        double dy = goal.y - p.y;
        return Math.hypot(goal.x - p.x, goal.z - p.z) <= near + 0.8 && dy <= up + 0.5 && -dy <= down + 0.5;
    }

    /** Whether a finished search found that nothing leads all the way there. */
    boolean hopeless() {
        return goal != null && search == null && !reaches && pathGoal != null;
    }

    /** Hopeless, and as near as it can come. */
    boolean spent() {
        return hopeless() && next >= steps.size() && leap == null && gathering == null;
    }

    boolean flying() {
        return leap != null;
    }

    boolean leaping() {
        return leap != null || gathering != null;
    }

    boolean going() {
        return goal != null;
    }

    /** What the way it is on costs from its beginning. */
    float length() {
        return length;
    }

    /** How many times in a row it got nowhere. */
    int stuck() {
        return stuck;
    }

    /** What stood in its way is broken: it looks again. */
    void freed() {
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

    /** Places it could stand on within {@code far} of {@code about}, as they come: some of them low, some of them roofs. */
    List<Vec3> spots(Vec3 about, double close, double far, int tries) {
        if (scout == null) scout = new DragonGround();
        scout.open((ServerLevel) dragon.level(), about.x, about.y, about.z);
        RandomSource r = dragon.getRandom();
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i < tries; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Mth.lerp(Math.sqrt(r.nextDouble()), close, far);
            int x = scout.cellX(about.x + Math.cos(a) * d), z = scout.cellZ(about.z + Math.sin(a) * d);
            int y = scout.standNear(x, z, scout.cellY(about.y), DragonSearch.LEAP_UP + 6, 24);
            if (y >= 0 && !scout.hot(x, z)) out.add(scout.at(x, y, z));
        }
        return out;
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
                length = search.length();
                next = steps.isEmpty() ? 0 : 1;
                search = null;
            }
        }
        if (stuckFor > 0 && --stuckFor == 0) {
            stuck = 0;
            shut.clear();
        }
        boolean wants = goal != null && next < steps.size() && leap == null && gathering == null && !dragon.busy() && slowed() > 0.05;
        if (!wants) { still = 0; mark = dragon.position(); return; }
        if (++still < 25) return;
        still = 0;
        Vec3 p = dragon.position();
        if (p.distanceToSqr(mark) < 0.8) {
            stuck++;
            stuckFor = 300;
            shut.add(steps.get(next).at());
            pathGoal = null;
            sinceSearch = 100;
            look();
            // the search shuns the place; and should that not do, it leaps to wherever it can
            if (stuck == 2 || stuck == 4) for (Vec3 s : spots(p, 5, 13, 16)) {
                if (!clearLeap(p, s)) continue;
                gather(new DragonSearch.Step(s, Math.max(p.y, s.y)));
                break;
            }
        }
        mark = p;
    }

    private boolean clearLeap(Vec3 from, Vec3 to) {
        if (to.y > from.y + DragonSearch.LEAP_UP) return false;
        ServerLevel level = (ServerLevel) dragon.level();
        Leap l = new Leap(from, to, Math.max(from.y, to.y));
        for (double t = 2; t < l.whole - 1; t += 2)
            if (!level.noCollision(dragon, dragon.getDimensions(dragon.getPose()).makeBoundingBox(l.at(t)).deflate(0.05))) return false;
        return true;
    }

    /** Leaps there at once if the air is free; what is under it then feels it land. */
    boolean pounce(Vec3 to) {
        if (leaping() || !dragon.onGround() || !clearLeap(dragon.position(), to)) return false;
        gather(new DragonSearch.Step(to, Math.max(dragon.getY(), to.y)));
        return true;
    }

    private void gather(DragonSearch.Step to) {
        gathering = to;
        speed = 0;
        dragon.act(Act.CROUCH);
    }

    private double slowed() {
        // bonds and cold slow it, but never hold the whole of it
        double now = dragon.getAttributeValue(Attributes.MOVEMENT_SPEED), own = dragon.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        return own <= 0 ? 0 : Math.max(0.3, now / own);
    }

    /** The body's own movement, instead of what vanilla makes of a mob's. */
    void travel() {
        if (dragon.isDeadOrDying()) { leap = null; gathering = null; }
        if (leap != null) { fly(); return; }
        if (gathering != null && dragon.act() != Act.CROUCH) {
            // the crouch ran its length; anything else has thrown it off
            DragonSearch.Step to = gathering;
            gathering = null;
            if (dragon.act() == Act.NONE && dragon.onGround()) {
                leap = new Leap(dragon.position(), to.at(), Double.isNaN(to.over()) ? to.at().y : to.over());
                dragon.act(Act.LEAP);
                dragon.sound(com.fimkov.witchsatelier.registry.ModSounds.DRAGON_WINGS, 2.5f, 1);
                fly();
                return;
            }
        }
        Vec3 dir = Vec3.ZERO;
        double want = 0;
        boolean free = !dragon.busy() && !dragon.asleep() && !dragon.stiff() && !dragon.isDeadOrDying();
        if (gathering != null) turn(gathering.at(), 7);
        else if (free && goal != null && next < steps.size() && !arrived()) {
            Vec3 p = dragon.position();
            DragonSearch.Step s = steps.get(next);
            // on to the next as soon as this one is under it, exactly only where it must leap
            while (true) {
                double off = Math.hypot(s.at().x - p.x, s.at().z - p.z);
                boolean leapNext = next + 1 < steps.size() && steps.get(next + 1).leap();
                if (s.leap() || off > (leapNext ? 0.35 : 0.9) || Math.abs(s.at().y - p.y) > 1.2) break;
                if (++next >= steps.size()) break;
                s = steps.get(next);
            }
            if (next < steps.size()) {
                if (s.leap()) {
                    if (dragon.onGround()) gather(s);
                } else {
                    Vec3 ahead = steps.get(Math.min(next + 2, steps.size() - 1)).at();
                    if (steps.get(Math.min(next + 1, steps.size() - 1)).leap()) ahead = s.at();
                    double off = turn(ahead.distanceToSqr(p) < 2 ? s.at() : ahead, dragon.mood() == LabyrinthDragonEntity.Mood.CALM ? 4 : 8);
                    double steer = Math.max(0, Math.cos(Math.min(90, off) * Mth.DEG_TO_RAD));
                    dir = new Vec3(s.at().x - p.x, 0, s.at().z - p.z);
                    double left = dir.length();
                    dir = left < 1e-3 ? Vec3.ZERO : dir.scale(1 / left);
                    want = Math.min(pace * slowed() * dragon.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * (0.12 + 0.88 * steer * steer), Math.max(0.12, left));
                }
            }
        } else if (free && face != null) turn(face, 5);
        else if (free && goal != null && arrived()) turn(goal, 5);
        speed = Mth.lerp(0.22, speed, want);
        if (want == 0 && speed < 0.02) speed = 0;

        boolean wet = dragon.isEyeInFluid(net.minecraft.tags.FluidTags.WATER);
        if (dragon.onGround() || Double.isNaN(fellFrom)) { fall = 0; fellFrom = dragon.getY(); }
        fellFrom = Math.max(fellFrom, dragon.getY());
        fall = wet ? 0.12 : Math.max(dragon.act() == Act.GLIDE ? -0.42 : -1, fall - 0.08);
        dragon.setDeltaMovement(dir.x * speed, fall, dir.z * speed);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
        double fell = fellFrom - dragon.getY();
        if (dragon.onGround()) {
            if (fell > 2.5 && free) { dragon.act(Act.LAND); landed(null); }
            else if (dragon.act() == Act.GLIDE) dragon.act(Act.NONE);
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
        turn(l.to, 9);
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
        if (sinking && dragon.onGround() || l.t > l.whole + 6 || off) {
            leap = null;
            fall = Math.min(0, by.y);
            fellFrom = dragon.getY();
            pathGoal = off ? null : pathGoal;
            if (next < steps.size() && steps.get(next).at().distanceToSqr(dragon.position()) < 4) next++;
            else sinceSearch = 1000;
            if (dragon.onGround()) {
                Act was = dragon.act();
                if (was == Act.LEAP || was == Act.GLIDE) dragon.act(Act.LAND);
                landed(l.from);
            }
            dragon.setDeltaMovement(Vec3.ZERO);
        }
    }

    private void landed(Vec3 from) {
        speed = 0;
        dragon.sound(com.fimkov.witchsatelier.registry.ModSounds.DRAGON_STEP, 3, 0.7f);
        dragon.mind.blows.landing(from);
    }
}
