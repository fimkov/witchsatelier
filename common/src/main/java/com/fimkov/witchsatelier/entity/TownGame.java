package com.fimkov.witchsatelier.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.fimkov.witchsatelier.entity.TownWitchEntity.*;

/**
 * What the children on one green play together: a ball thrown round, a rope that two turn and a third jumps, a round
 * dance, hide and seek, tag. The server puts them in their places and says when it began; from that clock everyone,
 * the painter included, knows where the ball, the rope and the dancers are.
 */
public final class TownGame {
    public static final int BALL = 1, ROPE = 2, RING = 3, HIDE = 4, TAG = 5;
    /** Ticks from one throw of the ball to the next, and how long it stays in the hands. */
    public static final float THROW = 34, LEAVE = 15;
    /** Ticks for one turn of the rope, how far from the middle its ends stand and how high they are held. */
    public static final float TURN = 22, SPAN = 2.3f, GRASP = 0.92f;

    private static final Map<Level, Map<BlockPos, TownGame>> ALL = new WeakHashMap<>();

    private final BlockPos at;
    private final List<TownWitchEntity> in = new ArrayList<>();
    private int kind, turn, phase;
    private long ticked = -1, began = -1, since, until;
    private final Map<TownWitchEntity, BlockPos> spots = new HashMap<>();
    private TownWitchEntity it, sought;

    private TownGame(BlockPos at) { this.at = at; turn = Math.floorMod(at.hashCode(), 5); }

    /** One child who has come to play; called every tick they are there. */
    static void join(TownWitchEntity e, BlockPos at) {
        TownGame g = ALL.computeIfAbsent(e.level(), k -> new HashMap<>()).computeIfAbsent(at.immutable(), TownGame::new);
        if (!g.in.contains(e)) { g.in.add(e); g.end(); }
        long now = e.level().getGameTime();
        if (g.ticked == now) return;
        g.ticked = now;
        g.tick(e.level(), now);
    }

    /** Which game comes next on this green, for the films. */
    public static void next(Level l, BlockPos at, int kind) {
        TownGame g = ALL.computeIfAbsent(l, k -> new HashMap<>()).computeIfAbsent(at.immutable(), TownGame::new);
        g.end();
        g.asked = kind;
    }

    private int asked;

    /** Everyone lets go; the next tick begins another. */
    private void end() {
        for (TownWitchEntity e : in) { e.play(0, 0, 0, Vec3.ZERO, -1); if (e.posture() == KNEEL) e.posture(STAND); }
        kind = 0;
        spots.clear();
        it = sought = null;
    }

    private void begin(Level l, long now) {
        int n = in.size();
        for (int i = 0; i < 5; i++) {
            kind = asked > 0 ? asked : 1 + turn++ % 5;
            if (kind == BALL || n >= 2 && kind == TAG || n >= 3) break;
        }
        // another one is first this time
        in.add(in.remove(0));
        until = now + (kind == HIDE ? 2600 : kind == ROPE ? 700 : 900);
        since = now;
        began = -1;
        phase = 0;
        it = in.get(0);
        tell();
    }

    private Vec3 middle() { return new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); }

    private void tell() { for (int i = 0; i < in.size(); i++) in.get(i).play(kind, i, in.size(), middle(), began < 0 ? -1 : (int) began); }

    private void tick(Level l, long now) {
        if (in.removeIf(e -> !e.playsAt(at))) { end(); return; }
        if (kind == 0 || now > until && !(kind == HIDE && phase > 0)) { end(); begin(l, now); return; }
        switch (kind) {
            case HIDE -> hide(l, now);
            case TAG -> tag(now);
            default -> {
                float t = began < 0 ? 0 : now - began;
                boolean all = true;
                for (int i = 0; i < in.size(); i++) {
                    TownWitchEntity e = in.get(i);
                    Vec3 to = slot(kind, i, in.size(), t).add(middle());
                    double off = Math.hypot(to.x - e.getX(), to.z - e.getZ());
                    if (began >= 0) {
                        // they are drawn from the clock: here they only keep up with it
                        if (off > 1.2) e.getMoveControl().setWantedPosition(to.x, e.getY(), to.z, 1.1);
                        else e.setPos(Mth.lerp(0.5, e.getX(), to.x), e.getY(), Mth.lerp(0.5, e.getZ(), to.z));
                    } else if (off > 0.14) {
                        all = false;
                        if (off > 1.2 && !(e.getNavigation().isDone() && now % 8 != 0)) { if (now % 8 == 0) e.getNavigation().moveTo(to.x, to.y, to.z, 1.15); }
                        else { e.getNavigation().stop(); e.getMoveControl().setWantedPosition(to.x, e.getY(), to.z, off > 0.6 ? 1 : 0.7); }
                    }
                    if (off < 0.6) face(e, kind == ROPE && i > 2 ? middle() : kind == ROPE && i == 2 ? middle().add(0, 0, 4) : in.size() == 1 ? middle().add(0, 0, 9) : middle());
                }
                if (began < 0 && (all || now - since > 160)) { began = now + 6; tell(); }
            }
        }
    }

    private static void face(TownWitchEntity e, Vec3 to) {
        if (Math.hypot(to.x - e.getX(), to.z - e.getZ()) < 0.05) return;
        float yaw = (float) Math.toDegrees(Math.atan2(e.getX() - to.x, to.z - e.getZ()));
        e.setYRot(Mth.approachDegrees(e.getYRot(), yaw, 14));
        e.yBodyRot = e.yHeadRot = e.getYRot();
        e.getLookControl().setLookAt(to.x, e.getEyeY() - 0.1, to.z, 20, 20);
    }

    // ------------------------------------------------------------------------------------------------ places

    /** Where the one with this number stands at this time, from the middle of the green. */
    public static Vec3 slot(int kind, int i, int n, float t) {
        switch (kind) {
            case BALL -> {
                if (n == 1) return Vec3.ZERO;
                double r = n == 2 ? 1.5 : 1.75, a = Math.PI * 2 * i / n;
                return new Vec3(Math.sin(a) * r, 0, Math.cos(a) * r);
            }
            case ROPE -> {
                if (i < 2) return new Vec3(i == 0 ? -SPAN : SPAN, 0, 0);
                if (i == 2) return Vec3.ZERO;
                // to the right and to the left of the one who jumps, who sees them clap
                return new Vec3((i % 2 == 0 ? -1 : 1) * (1.05 + (i - 3) / 2 * 0.8), 0, 1.75);
            }
            default -> {
                // they go round one way and then the other, and now and then all run to the middle and out again
                double r = 0.62 / Math.sin(Math.PI / Math.max(3, n)) * (1 - 0.24 * lift(t)), a = Math.PI * 2 * i / n + round(t);
                return new Vec3(Math.sin(a) * r, 0, Math.cos(a) * r);
            }
        }
    }

    private static final float DANCE = 240;

    /** How far round the dance has gone: gently off, round, gently still, and back. */
    private static double round(float t) {
        float u = Math.max(0, t) % DANCE / DANCE;
        return 4.4 * (0.5 - 0.5 * Math.cos(u * Math.PI * 2));
    }

    /** At each turn of the dance they go in and lift their hands. */
    public static float lift(float t) {
        float u = (Math.max(0, t) + 26) % (DANCE / 2);
        return t < 30 || u > 52 ? 0 : Mth.sin(u / 52 * Mth.PI);
    }

    /** Who has the ball before throw {@code k}. */
    public static int holder(int k, int n) { return n < 2 ? 0 : Math.floorMod(k * (n == 5 ? 2 : 1), n); }

    /** Above 0 while the ball is in this one's hands or as good as there. */
    public static float near(int i, int n, float clock) {
        int k = (int) Math.floor(clock / THROW);
        float t = clock - k * THROW;
        if (holder(k, n) == i && t < LEAVE + 2) return 1;
        return holder(k + 1, n) == i && t > THROW - 7 ? 1 : 0;
    }

    /** How high the one in the rope is off the ground, from 0 to 1: up as the rope comes by below. */
    public static float jump(float clock) {
        float u = (clock / TURN + 0.5f) % 1 - 0.5f;
        return Math.abs(u) > 0.24f ? 0 : 1 - u * u / (0.24f * 0.24f);
    }

    // ------------------------------------------------------------------------------------------------ tag

    private void tag(long now) {
        if (began < 0) { began = now; tell(); }
        TownWitchEntity n = null;
        for (TownWitchEntity e : in) if (e != it && e.act() != LAUGH && (n == null || e.distanceToSqr(it) < n.distanceToSqr(it))) n = e;
        for (TownWitchEntity e : in) {
            if (e.act() == LAUGH || e.act() == CHEER || e.act() == TOUCH) { e.getNavigation().stop(); continue; }
            if (e == it) {
                if (n == null) continue;
                e.getLookControl().setLookAt(n, 30, 30);
                if (now % 5 == 0) e.getNavigation().moveTo(n, 1.4);
                if (e.distanceToSqr(n) < 1.1) {
                    e.act(TOUCH, 16);
                    n.act(LAUGH, 40);
                    it = n;
                    return;
                }
            } else {
                double d = e.distanceTo(it);
                boolean close = false;
                for (TownWitchEntity o : in) close |= o != e && o != it && o.distanceToSqr(e) < 5;
                if (d > 5.5 && !close) { e.getNavigation().stop(); face(e, it.position()); if (e.act() == IDLE && e.getRandom().nextInt(30) == 0) e.act(BECKON, 36); continue; }
                if (!e.getNavigation().isDone() && now % 25 != e.getId() % 25) continue;
                Vec3 best = null;
                double most = -99;
                for (int i = 0; i < 10; i++) {
                    double a = e.getRandom().nextDouble() * Math.PI * 2, r = 2 + e.getRandom().nextDouble() * 3.5;
                    BlockPos p = TownWays.settle(e.level(), BlockPos.containing(e.getX() + Math.cos(a) * r, e.getY(), e.getZ() + Math.sin(a) * r));
                    if (p == null || Math.abs(p.getY() - at.getY()) > 1 || p.distSqr(at) > 40) continue;
                    double s = Math.sqrt(p.distToCenterSqr(it.position())) - 0.25 * Math.sqrt(p.distSqr(at));
                    // each their own way, not in a heap
                    for (TownWitchEntity o : in) if (o != e && o != it) s -= 2.5 / Math.max(0.6, Math.sqrt(p.distToCenterSqr(o.position())));
                    if (s > most) { most = s; best = Vec3.atBottomCenterOf(p); }
                }
                if (best != null) e.getNavigation().moveTo(best.x, best.y, best.z, 1.32);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ hide and seek

    private void hide(Level l, long now) {
        if (began < 0) {
            // the seeker goes to a wall, the others will look for a corner out of sight of it
            BlockPos wall = at;
            for (BlockPos p : BlockPos.withinManhattan(at, 4, 0, 4)) for (Direction d : Direction.Plane.HORIZONTAL)
                if (wall == at && !Double.isNaN(TownWays.floor(l, p)) && TownWays.solid(l, p.relative(d)) && TownWays.solid(l, p.relative(d).above())) { wall = p.immutable(); toward = Vec3.atBottomCenterOf(p.relative(d)); }
            spots.put(it, wall);
            Vec3 eye = Vec3.atBottomCenterOf(wall).add(0, 1, 0);
            for (TownWitchEntity e : in) if (e != it) {
                BlockPos best = null;
                double most = -99;
                for (int i = 0; i < 60; i++) {
                    BlockPos p = TownWays.settle(l, at.offset(e.getRandom().nextInt(21) - 10, 0, e.getRandom().nextInt(21) - 10));
                    if (p == null || Math.abs(p.getY() - at.getY()) > 2 || spots.containsValue(p)) continue;
                    boolean seen = l.clip(new ClipContext(eye, Vec3.atBottomCenterOf(p).add(0, 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, it)).getType() == HitResult.Type.MISS;
                    int walls = 0;
                    for (Direction d : Direction.Plane.HORIZONTAL) if (!l.getBlockState(p.relative(d)).getCollisionShape(l, p.relative(d)).isEmpty()) walls++;
                    double s = (seen ? 0 : 8) + walls * 1.5 - Math.abs(Math.sqrt(p.distSqr(wall)) - 7) * 0.5;
                    if (s > most && !TownWays.route(l, e.blockPosition(), p, 0.5).isEmpty()) { most = s; best = p; }
                }
                spots.put(e, best == null ? at : best);
            }
            began = since = now;
            phase = 1;
            tell();
        }
        for (TownWitchEntity e : in) if (e != it) {
            BlockPos p = spots.get(e);
            if (e.act() == LAUGH || e.act() == CHEER) { e.getNavigation().stop(); continue; }
            if (phase == 1 && e.tickCount % 60 < 2 && e.distanceToSqr(it) < 9 && now - since < 20 && e.act() == IDLE) e.act(LAUGH, 14);
            if (go(e, p, phase == 1 ? 1.35 : 1.1, now)) {
                if (p.equals(at) || p.equals(spots.get(it))) { face(e, it.position()); if (e.act() == IDLE && e.getRandom().nextInt(50) == 0) e.act(POINT, 40); continue; }
                e.posture(KNEEL);
                face(e, it.position());
                if (e.act() == IDLE && e.getRandom().nextInt(60) == 0) e.act(HUSH, 60);
            } else e.posture(STAND);
        }
        if (phase == 1) {
            if (go(it, spots.get(it), 1, now)) {
                if (toward != null) face(it, toward);
                if (it.act() != COVER) it.act(COVER, 9999);
            }
            if (now - since < 170) return;
            phase = 2;
            since = now;
            it.act(CHEER, 24);
            return;
        }
        if (it.act() == CHEER || it.act() == POINT) { it.getNavigation().stop(); if (sought != null) face(it, sought.position()); return; }
        if (sought == null || !in.contains(sought)) {
            sought = null;
            for (TownWitchEntity e : in) if (e != it && !spots.get(e).equals(at) && (sought == null || spots.get(e).distSqr(it.blockPosition()) < spots.get(sought).distSqr(it.blockPosition()))) sought = e;
            since = now;
            if (sought == null) { for (TownWitchEntity e : in) e.act(CHEER, 50); phase = 0; until = now; }
            return;
        }
        // looks about with a hand over the eyes, and goes on
        long t = (now - since) % 110;
        if (t > 60 && it.distanceToSqr(sought) > 9) { it.getNavigation().stop(); if (t == 62) it.act(PEER, 40); it.setYRot(it.getYRot() + 3 * Mth.sin((t - 60) * 0.13f)); it.yBodyRot = it.getYRot(); return; }
        go(it, sought.blockPosition(), 0.95, now);
        if (it.distanceToSqr(sought) < 3.4 || now - since > 500) {
            it.act(POINT, 40);
            sought.posture(STAND);
            sought.act(LAUGH, 46);
            spots.put(sought, at);
            sought = null;
        }
    }

    private Vec3 toward;

    private static boolean go(TownWitchEntity e, BlockPos to, double pace, long now) {
        double d = Math.hypot(to.getX() + 0.5 - e.getX(), to.getZ() + 0.5 - e.getZ());
        if (d < 0.35) { e.getNavigation().stop(); return true; }
        if (d < 1) { e.getNavigation().stop(); e.getMoveControl().setWantedPosition(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.8); }
        else if ((now + e.getId()) % 10 == 0) e.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, pace);
        return false;
    }
}
