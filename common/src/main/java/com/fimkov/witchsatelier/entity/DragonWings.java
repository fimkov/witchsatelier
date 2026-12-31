package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The dragon's flights: a short while in the air after someone no leap can reach. It rises by heavy beats, flies on with turns
 * as wide as its weight asks for, dives at whoever keeps their course, and comes down when its breath is spent or nobody is
 * up there any more. It is never held in one place. Whatever takes its will from it lets it fall, for flying is something it
 * does and not a state it is in: nothing of it is kept but how long it must rest.
 */
final class DragonWings {
    /** Ticks its breath lasts in the air; then it looks for a place to come down, and must have one within so many more. */
    static final int BREATH = 300, LAST = 110;
    private static final long SEARCH_NANOS = 400_000;
    /** Degrees it turns in a tick at most, and how fast it can change that. */
    private static final float TURN = 4.4f, LEAN = 0.45f;
    private static final double CRUISE = 0.72, SLOW = 0.42, RISE = 0.42, SINK = 0.44;
    /** How far in a tick it can still move the end of a dive: half of what plain shoes go. */
    private static final double AMEND = 0.09;
    /** Ticks a dive is seen coming at the least: time to notice it, and to be somewhere else. */
    private static final int SEEN = 28;
    /** Shut in, it all but stands on one wing: so much sharper it turns then, and loses its speed by it. */
    private static final double HARD = 1.9;
    private static final double[] TURNS = {0, 0.3, -0.3, 0.65, -0.65, 1, -1, HARD, -HARD}, CLIMBS = {0, 0.2, -0.22, RISE, -0.48};

    private enum Stage { NONE, GATHER, LIFT, ALOFT, DIVE, DOWN, SINK }

    private final LabyrinthDragonEntity dragon;
    private final DragonGround ground = new DragonGround();
    private DragonGround spare = new DragonGround();
    private Vec3 opened;
    private long openedAt;
    private Stage stage = Stage.NONE;
    private float turn;
    private double speed, climb, wantTurn, wantClimb;
    private int aloft, since, bumps;
    private long winded;
    private Vec3 from = Vec3.ZERO;

    private DragonAir search;
    private List<Vec3> way = List.of();
    private int next, searched;
    /** Past its prey, and on until it has room to turn round. */
    private int out;
    private long diveAt;
    private Curve curve;
    /** Where whoever it dives at will be, as it holds for now, and how far the body stays from there. */
    private Vec3 mark, off;
    private Vec3 site;
    private double worth;
    private Curve descent;
    private int seeking;
    /** For measuring and for the tests. */
    int longest, dives;

    DragonWings(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    /** A smooth way from one place and speed to another in so many ticks. */
    private static final class Curve {
        final Vec3 a, va, vb;
        Vec3 b;
        final int ticks;
        int t;

        Curve(Vec3 a, Vec3 va, Vec3 b, Vec3 vb, int ticks) {
            this.a = a;
            this.va = va;
            this.b = b;
            this.vb = vb;
            this.ticks = ticks;
        }

        Vec3 at(double t) {
            double u = Math.min(1, t / ticks), u2 = u * u, u3 = u2 * u;
            Vec3 p = a.scale(2 * u3 - 3 * u2 + 1).add(va.scale((u3 - 2 * u2 + u) * ticks)).add(b.scale(3 * u2 - 2 * u3)).add(vb.scale((u3 - u2) * ticks));
            return t > ticks ? p.add(vb.scale(t - ticks)) : p;
        }
    }

    boolean active() {
        return stage != Stage.NONE;
    }

    /** Off the ground by its own wings. */
    boolean flying() {
        return active() && stage != Stage.GATHER;
    }

    int aloft() {
        return aloft;
    }

    private long now() {
        return dragon.level().getGameTime();
    }

    boolean winded() {
        return now() < winded;
    }

    /** Lets it rest from flying for so long. */
    void tire(int ticks) {
        winded = now() + ticks;
    }

    void save(CompoundTag tag) {
        tag.putInt("Winded", (int) Math.max(aloft > 0 ? rest() : 0, Math.max(savedRest, winded - now())));
    }

    private int savedRest;

    void load(CompoundTag tag) {
        savedRest = tag.getInt("Winded");
    }

    /** The longer it was up, the longer it must go on foot. */
    private int rest() {
        return 160 + aloft * 3 / 2;
    }

    // ------------------------------------------------------------------------------------------------ off the ground

    /** Badly hurt, bound or out of breath it does not fly. */
    private boolean able() {
        if (savedRest > 0) { winded = now() + savedRest; savedRest = 0; }
        return !winded() && strong();
    }

    private boolean strong() {
        return dragon.mood() != Mood.HURT && dragon.way.slowed() > 0.65;
    }

    /** Gathers to rise after someone, if there is a way up from where it stands. */
    boolean launch(Vec3 toward) {
        if (active() || !dragon.onGround() || !able() || lift(toward) == null) return false;
        dragon.way.hold(null);
        stage = Stage.GATHER;
        site = toward;
        since = 0;
        dragon.act(Act.RISE);
        dragon.voice.say(DragonVoice.Call.GROWL, 1);
        return true;
    }

    /** Reads the city about it afresh, a little ahead of it and this much over the middle of its height. */
    private void look(double up) {
        ground.open((ServerLevel) dragon.level(), dragon.getX() + ahead().x * 24, dragon.getY() + up, dragon.getZ() + ahead().z * 24);
        opened = dragon.position();
        openedAt = now();
    }

    private Vec3 ahead() {
        return DragonBody.turned(new Vec3(0, 0, 1), dragon.getYRot());
    }

    /** Which way it can leave the ground: straight up until there is room before it. The way it then flies, or null when it is shut in. */
    private Vec3 lift(Vec3 toward) {
        look(20);
        Vec3 p = dragon.position(), to = toward.subtract(p).multiply(1, 0, 1).normalize();
        Vec3 best = null;
        double least = 1e9;
        for (int high = 3; high <= 34; high += 3) {
            if (!free(p.add(0, high, 0), false) || !free(p.add(0, high - 1.5, 0), false)) break;
            for (int k = 0; k < 12; k++) {
                Vec3 dir = to.yRot(k * Mth.TWO_PI / 12);
                double how = high + (1 - dir.dot(to)) * 7;
                if (how < least && room(p.add(0, high, 0), dir)) { least = how; best = dir; }
            }
        }
        return best;
    }

    private boolean room(Vec3 at, Vec3 dir) {
        for (int k = 2; k <= 14; k += 2) if (!free(at.add(dir.scale(k)), k > 4)) return false;
        return true;
    }

    /** Whether its body fits there, by the ground as it was last read; {@code wide}: with a block to spare. */
    private boolean free(Vec3 at, boolean wide) {
        int x = ground.cellX(at.x), z = ground.cellZ(at.z), y = Mth.floor(at.y) - ground.y0;
        return DragonGround.fits(wide ? ground.wide(x, z) : ground.under(x, z), y) && dragon.within(at);
    }

    // ------------------------------------------------------------------------------------------------ each tick

    /** Its own movement for this tick, instead of its legs'. */
    void tick() {
        if (dragon.isDeadOrDying() || dragon.stiff() || dragon.asleep() || dragon.act() == Act.STAGGER || dragon.act() == Act.WAKE) { drop(); return; }
        since++;
        if (stage == Stage.GATHER) { gather(); return; }
        aloft++;
        longest = Math.max(longest, aloft);
        dragon.resetFallDistance();
        if (dragon.act() == Act.NONE) dragon.act(Act.FLY);
        Vec3 p = dragon.position();
        if (opened == null || now() - openedAt > 50 || p.distanceTo(opened) > 26 || Math.abs(p.y - opened.y) > 12) look(stage == Stage.LIFT ? 12 : -8);
        switch (stage) {
            case LIFT -> rise(p);
            case ALOFT -> fly(p);
            case DIVE -> dive(p);
            case DOWN -> down(p);
            case SINK -> sink();
            default -> {}
        }
    }

    private void still() {
        dragon.setDeltaMovement(0, -0.08, 0);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
    }

    private void gather() {
        still();
        if (dragon.act() == Act.RISE) {
            if (dragon.mind.prey() != null) site = dragon.mind.prey().at;
            dragon.way.turn(site, 5);
            return;
        }
        Vec3 dir = dragon.act() == Act.NONE && dragon.mind.sprung() && dragon.onGround() ? lift(site) : null;
        if (dir == null) {
            stage = Stage.NONE;
            dragon.mind.staysDown();
            return;
        }
        stage = Stage.LIFT;
        since = aloft = bumps = out = seeking = 0;
        turn = 0;
        speed = wantTurn = wantClimb = 0;
        climb = 0.34;
        from = dragon.position();
        site = from.add(dir.scale(40));
        way = List.of();
        search = null;
        searched = 100;
        diveAt = now() + 40;
        dragon.act(Act.FLY);
        rise(from);
    }

    /** Straight up between the houses, heavily, until the air before it is free. */
    private void rise(Vec3 p) {
        // each beat throws it up a little more than it sinks after it
        climb = Mth.lerp(0.2, climb, RISE + 0.08 * Math.sin(since * 0.37));
        double left = dragon.way.turn(site, 5);
        boolean clear = since > 6 && left < 30 && room(p, ahead());
        speed = Mth.lerp(0.1, speed, clear ? CRUISE : 0);
        move(ahead().scale(speed).add(0, climb, 0));
        if (clear) { stage = Stage.ALOFT; since = 0; }
        else if (dragon.verticalCollision && dragon.getDeltaMovement().y >= 0 && since > 4 || since > 100) comeDown();
    }

    private void fly(Vec3 p) {
        DragonSenses.Quarry q = dragon.mind.prey();
        if (!dragon.mind.sprung() || aloft > BREATH || !strong()) { comeDown(); down(p); return; }
        Vec3 to = q.at.subtract(p).multiply(1, 0, 1);
        double flat = to.length(), off = flat < 0.1 ? 0 : Math.acos(Mth.clamp(to.scale(1 / flat).dot(ahead()), -1, 1)) * Mth.RAD_TO_DEG;
        if (out > 0 && (--out == 0 || flat > 24)) out = 0;
        else if (out == 0 && flat < 13) out = 34;
        // from over them, as a hunter of the air does, unless it cannot get up there for long
        boolean over = p.y > q.at.y - 4 || aloft > 110;
        if (now() >= diveAt && over && flat > 15 && flat < 40 && off < 50 && !dragon.mind.blows.striking() && stoop(q, p)) return;
        Vec3 goal;
        if (out > 0) goal = p.add(ahead().scale(26)).multiply(1, 0, 1).add(0, q.at.y + 7, 0);
        else {
            // on to where they are going, not to where they were
            Vec3 lead = q.speed.multiply(1, 0, 1).scale(Math.min(45, flat / CRUISE) * 0.8);
            goal = q.at.add(lead).add(0, 7, 0);
        }
        dragon.gaze(q.at.add(0, q.tall * 0.6, 0));
        steer(p, dragon.inside(goal), flat > 30 ? CRUISE + 0.08 : CRUISE - 0.06);
    }

    /** One tick on toward a place, by whichever turn and climb keeps it clear of everything for the next second. */
    private void steer(Vec3 p, Vec3 goal, double fast) {
        plan(p, goal);
        Vec3 to = goal;
        if (!way.isEmpty()) {
            while (next < way.size() - 1 && way.get(next).distanceToSqr(p) < 60) next++;
            to = way.get(Math.min(next, way.size() - 1));
            for (int i = Math.min(way.size() - 1, next + 6); i > next; i--) if (line(p, way.get(i))) { next = i; to = way.get(i); break; }
        }
        if (since % 2 == 0 || since < 3) choose(p, to);
        turn += Mth.clamp((float) wantTurn - turn, -LEAN, LEAN);
        climb += Mth.clamp(wantClimb - climb, -0.035, 0.03);
        // it loses speed as it climbs and turns, and gains it sinking
        if (Math.abs(turn) > TURN * 1.1) fast = SLOW;
        double pace = fast - Math.max(0, climb) * 0.45 - Math.min(0, climb) * 0.35 - Math.abs(turn) / TURN * 0.12;
        speed += Mth.clamp(Math.max(SLOW, pace) - speed, -0.035, 0.025);
        head(dragon.getYRot() + turn);
        move(ahead().scale(speed).add(0, climb, 0));
        if (bumps > 14) comeDown();
    }

    private void head(float yaw) {
        dragon.setYRot(Mth.wrapDegrees(yaw));
        dragon.yBodyRot = dragon.getYRot();
    }

    private void move(Vec3 by) {
        // along the border of its ground, and never over it
        Vec3 p = dragon.position();
        if (dragon.within(p) && !dragon.within(p.add(by))) by = new Vec3(dragon.within(p.add(by.x, 0, 0)) ? by.x : 0, by.y, dragon.within(p.add(0, 0, by.z)) ? by.z : 0);
        dragon.setDeltaMovement(by);
        dragon.move(MoverType.SELF, by);
        dragon.setOnGround(false);
        if (dragon.horizontalCollision) {
            // it scrabbles up along what it has run into, and does not hang there
            bumps += 2;
            speed *= 0.7;
            // and from under what juts out over it, down
            climb = dragon.verticalCollision ? by.y > 0 ? -0.3 : 0.25 : climb < -0.1 ? climb : Math.max(climb, 0.17);
        }
        else if (dragon.verticalCollision) { bumps++; climb = by.y < 0 ? 0.25 : -0.1; }
        else if (bumps > 0) bumps--;
    }

    /** Looks for the way there afresh now and then; meanwhile the last one serves. */
    private void plan(Vec3 p, Vec3 goal) {
        searched++;
        if (search != null) {
            search.run(SEARCH_NANOS);
            if (!search.done) return;
            way = search.way();
            next = Math.min(1, way.size() - 1);
            search = null;
        } else if (searched > 24) {
            searched = 0;
            if (line(p, goal)) { way = List.of(); return; }
            search = new DragonAir(dragon, spare, p, goal);
        }
    }

    private boolean line(Vec3 a, Vec3 b) {
        double far = a.distanceTo(b);
        if (far > 52) return false;
        for (double k = 2; k < far; k += 2.5) if (!free(a.lerp(b, k / far), true)) return false;
        return true;
    }

    private void choose(Vec3 p, Vec3 to) {
        double least = 1e9;
        double tightest = TURN;
        for (double a : TURNS) for (double c : CLIMBS) {
            float yaw = dragon.getYRot(), t = turn;
            double up = climb, x = p.x, y = p.y, z = p.z, how = Math.abs(a) > 1 ? 45 : 0, v = speed;
            for (int k = 1; k <= 27; k++) {
                t += Mth.clamp((float) (a * tightest) - t, -LEAN, LEAN);
                up += Mth.clamp(c - up, -0.035, 0.03);
                yaw += t;
                if (Math.abs(a) > 1) v = Math.max(SLOW, v - 0.03);
                double bx = -Mth.sin(yaw * Mth.DEG_TO_RAD) * v, bz = Mth.cos(yaw * Mth.DEG_TO_RAD) * v;
                x += bx;
                z += bz;
                y += up;
                if (k % 3 != 0) continue;
                Vec3 at = new Vec3(x, y, z);
                if (free(at, k > 6)) continue;
                if (free(at, false)) { how += 4; continue; }
                // it would scrape along there: the sooner and the longer the worse
                how += 150 - k * 3;
                x -= bx * 3;
                z -= bz * 3;
                y -= up * 3;
            }
            double dx = to.x - x, dz = to.z - z, dy = (to.y - y) * 1.5, flat = Math.hypot(dx, dz);
            double away = flat < 0.5 ? 0 : 1 - (dx * -Mth.sin(yaw * Mth.DEG_TO_RAD) + dz * Mth.cos(yaw * Mth.DEG_TO_RAD)) / flat;
            how += Math.sqrt(flat * flat + dy * dy) + away * 9 + Math.abs(a) * 0.8 + Math.abs(a * tightest - wantTurn) * 0.25 + Math.abs(c - wantClimb) * 2;
            if (how < least) { least = how; chosenTurn = a * tightest; chosenClimb = c; }
        }
        wantTurn = chosenTurn;
        wantClimb = chosenClimb;
        // shut in on all sides within a moment: up, if that is open
        if (least > 400) {
            bumps++;
            if (free(p.add(0, 4, 0), false)) wantClimb = 0.5;
        }
    }

    private double chosenTurn, chosenClimb;

    // ------------------------------------------------------------------------------------------------ the dive

    /** Begins to dive at someone, if the air is free to where they will be when it gets there. */
    private boolean stoop(DragonSenses.Quarry q, Vec3 p) {
        Vec3 v = ahead().scale(speed).add(0, climb, 0);
        for (double low : new double[]{6, 3.5, 1, -1.5}) {
            double t = SEEN;
            Vec3 at = q.at, body = p, dir = ahead();
            for (int i = 0; i < 4; i++) {
                at = q.at.add(q.speed.scale(t)).add(0, q.tall * 0.5, 0);
                dir = at.subtract(p).multiply(1, 0, 1).normalize();
                body = at.subtract(dir.scale(6.4)).add(0, -low, 0);
                t = Mth.clamp(body.distanceTo(p) / 0.8, SEEN, 50);
            }
            if (dir.dot(ahead()) < 0.6 || body.distanceTo(p) > 48) continue;
            Curve c = new Curve(p, v, body, dir.scale(0.98).add(0, 0.04, 0), (int) t);
            if (!clear(c, c.ticks + 14)) continue;
            curve = c;
            mark = at;
            off = body.subtract(at);
            stage = Stage.DIVE;
            since = 0;
            dives++;
            dragon.act(Act.DIVE);
            dragon.voice.say(DragonVoice.Call.GROWL, 1);
            return true;
        }
        return false;
    }

    private boolean clear(Curve c, int until) {
        for (int k = 2; k <= until; k += 2) if (!free(c.at(k), false)) return false;
        return true;
    }

    private void dive(Vec3 p) {
        Curve c = curve;
        c.t++;
        DragonSenses.Quarry q = dragon.mind.prey();
        int left = c.ticks - c.t;
        if (left > Act.SNATCH.hit && !dragon.mind.sprung()) { stage = Stage.ALOFT; since = 0; return; }
        if (left > Act.SNATCH.hit) {
            // so heavy a thing falling that fast corrects its course a little, and no more: whoever turns off is out of its way
            Vec3 want = q.at.add(q.speed.scale(left)).add(0, q.tall * 0.5, 0).subtract(mark);
            mark = mark.add(want.length() > AMEND ? want.normalize().scale(AMEND) : want);
            c.b = mark.add(off);
            dragon.gaze(mark);
        } else if (left == Act.SNATCH.hit && q != null) dragon.mind.blows.begin(Act.SNATCH, dragon.getRandom().nextBoolean(), q, mark);
        Vec3 by = c.at(c.t).subtract(p);
        if (by.length() > 1.7) by = by.normalize().scale(1.7);
        double flat = by.horizontalDistance();
        if (flat > 0.1) {
            float yaw = (float) (Mth.atan2(by.z, by.x) * Mth.RAD_TO_DEG) - 90;
            turn = Mth.lerp(0.4f, turn, Mth.clamp(Mth.wrapDegrees(yaw - dragon.getYRot()) * 0.4f, -TURN, TURN));
            head(dragon.getYRot() + turn);
        }
        move(by);
        speed = flat;
        climb = by.y;
        if (left > 0 && bumps < 4) return;
        stage = Stage.ALOFT;
        since = 0;
        out = 34;
        searched = 100;
        way = List.of();
        diveAt = now() + 40;
        speed = Math.min(speed, 1);
        climb = Mth.clamp(climb, -0.4, 0.3);
    }

    // ------------------------------------------------------------------------------------------------ down again

    /** Looks for a place to land, flying on the while. */
    void comeDown() {
        if (stage == Stage.DOWN || stage == Stage.SINK) return;
        stage = Stage.DOWN;
        since = seeking = 0;
        site = null;
        descent = null;
        way = List.of();
    }

    /** Where it would like to be on the ground: by whoever came down, or under whoever is still up. */
    private Vec3 about(Vec3 p) {
        DragonSenses.Quarry q = dragon.mind.prey();
        Vec3 at = q == null ? p.add(ahead().scale(16)) : q.at;
        Vec3 to = at.subtract(p).multiply(1, 0, 1);
        double far = to.length(), most = seeking > 40 ? 24 : 44;
        return dragon.inside(far > most ? p.add(to.scale(most / far)) : at);
    }

    private void down(Vec3 p) {
        if (descent != null) { descend(p); return; }
        Vec3 about = about(p);
        seeking++;
        boolean after = dragon.mind.prey() != null && !dragon.mind.sprung();
        RandomSource r = dragon.getRandom();
        for (int i = 0; i < 5; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = Mth.lerp(Math.sqrt(r.nextDouble()), after && seeking < 40 ? 6 : 0, 12 + seeking * 0.3);
            Vec3 s = stand(about.x + Math.cos(a) * d, about.z + Math.sin(a) * d, after ? about.y : p.y);
            if (s == null) continue;
            // rather a street or a court near them than a roof over them
            double how = d + (after ? Math.abs(s.y - about.y) * 1.2 : Math.max(0, s.y - p.y) + (sound(s) ? 0 : 14));
            if (descent == null || how < worth) {
                Curve c = approach(p, s);
                if (c != null) { descent = c; site = s; worth = how; }
            }
        }
        if (descent != null) { since = 0; descend(p); return; }
        if (seeking > LAST) { drop(); return; }
        steer(p, about.multiply(1, 0, 1).add(0, after ? about.y + 14 : p.y - 8, 0), CRUISE - 0.14);
    }

    /** The place its body would come to stand on from above in that column, the one nearest to a height; or null. */
    private Vec3 stand(double x, double z, double y) {
        int cx = ground.cellX(x), cz = ground.cellZ(z);
        long u = ground.under(cx, cz);
        int h = ground.standNear(cx, cz, Mth.clamp(ground.cellY(y), 1, DragonGround.HIGH - 1), 14, 40);
        if (h < 0 || ground.hot(cx, cz) || u == -1L) return null;
        Vec3 at = ground.at(cx, h, cz);
        return ground.afloat(cx, cz, h) || !dragon.within(at) ? null : at;
    }

    /** Whether most of it would stand on something thicker than a roof of one layer. */
    private boolean sound(Vec3 s) {
        int x = ground.cellX(s.x), y = ground.cellY(s.y), z = ground.cellZ(s.z), held = 0;
        if (y < 3) return true;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if ((ground.column(x + a, z + b) >>> (y - 3) & 7) == 7) held++;
        return held > 14;
    }

    /** The way to over a place, as low over it as the houses round it let it come. */
    private Curve approach(Vec3 p, Vec3 s) {
        Vec3 v = ahead().scale(speed).add(0, climb, 0);
        for (double high : new double[]{2.5, 5, 8, 12, 16, 20}) {
            Vec3 over = s.add(0, high, 0), to = over.subtract(p);
            if (!free(over, false)) return null;
            double far = to.length();
            Vec3 dir = to.horizontalDistance() < 1 ? ahead() : to.multiply(1, 0, 1).normalize();
            int t = (int) Mth.clamp(far / 0.56, 18, 90);
            if (Math.abs(to.y) / t > 0.75) return null;
            Curve c = new Curve(p, v, over, dir.scale(high < 4 ? 0.2 : 0.06).add(0, -0.34, 0), t);
            if (onward(c) && clear(c, t)) return c;
        }
        return null;
    }

    /**
     * Whether it gets on all along that way, from the flight it comes out of until it sinks at the end of it. To a place behind
     * it, or one right under it that it would first rise over, it would have to stop in the air and fly tail first.
     */
    private boolean onward(Curve c) {
        Vec3 on = ahead();
        for (int k = -14; k <= c.ticks; k += 2) {
            Vec3 at = k < 0 ? c.a.add(c.va.scale(k)) : c.at(k);
            if (k >= 0 && k < c.ticks && c.at(k + 2).subtract(at).dot(on) < -0.1) return false;
            if (c.at(k + 15).distanceToSqr(at) < 6) return false;
        }
        return true;
    }

    private void descend(Vec3 p) {
        Curve c = descent;
        c.t++;
        Vec3 by = c.at(c.t).subtract(p);
        if (by.length() > 1.5) by = by.normalize().scale(1.5);
        dragon.gaze(dragon.mind.prey() == null ? null : dragon.mind.prey().at);
        if (by.horizontalDistance() > 0.12) {
            float yaw = (float) (Mth.atan2(by.z, by.x) * Mth.RAD_TO_DEG) - 90;
            turn = Mth.lerp(0.3f, turn, Mth.clamp(Mth.wrapDegrees(yaw - dragon.getYRot()) * 0.35f, -TURN - 1, TURN + 1));
            head(dragon.getYRot() + turn);
        }
        // it goes on from the first tick on, only what it brushes against at once is no landing yet
        boolean over = footing(by) && c.t > 6;
        speed = by.horizontalDistance();
        climb = by.y;
        if (over) { touch(); return; }
        if (bumps > 6) { drop(); return; }
        if (c.t >= c.ticks) { stage = Stage.SINK; since = 0; }
    }

    private void sink() {
        climb = Mth.lerp(0.15, climb, -SINK - 0.07 * Math.sin(since * 0.37));
        speed *= 0.85;
        if (footing(new Vec3(ahead().x * speed, climb, ahead().z * speed))) touch();
        else if (since > 80) drop();
    }

    /** Goes on by that much; whether there is ground under its feet now. */
    private boolean footing(Vec3 by) {
        dragon.setDeltaMovement(by);
        dragon.move(MoverType.SELF, by);
        if (dragon.horizontalCollision) bumps++;
        return dragon.onGround();
    }

    private void done() {
        if (flying()) winded = now() + rest();
        stage = Stage.NONE;
        search = null;
        way = List.of();
        curve = descent = null;
        aloft = 0;
        dragon.setDeltaMovement(Vec3.ZERO);
    }

    private void touch() {
        done();
        dragon.gaze(null);
        dragon.act(Act.LAND);
        dragon.way.down(from);
    }

    /** No longer held up by anything: from here on it falls, or glides if it still has its wits. */
    void drop() {
        boolean up = flying();
        done();
        if (dragon.act() == Act.FLY || dragon.act() == Act.DIVE || dragon.act() == Act.RISE) dragon.act(up ? Act.GLIDE : Act.NONE);
    }
}
