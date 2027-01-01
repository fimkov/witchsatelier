package com.fimkov.witchsatelier.windowway;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Monsters see players through a Windowway, as players see them: a monster before a window that has a player in
 * view through it (nothing in the way on either side) makes for the window, goes through, and takes her as its target
 * on the other side, where its own senses take over.
 */
public final class MobsSeeThrough {
    /** How often each player's windows are looked through, in ticks. */
    private static final int EVERY = 10;
    /** How long a monster keeps making for a window after it last saw her through it. */
    private static final int KEEP = 100;
    /** How far a player may stand from a window she is seen through. */
    private static final double NEAR_SIDE = 24;
    /** Ink and the window's own wall lie in the plane: the sight lines are traced from this far off it. */
    private static final double OFF_PLANE = 0.35;

    private record Lure(ServerLevel level, long window, UUID player, long until) {}

    private static final Map<UUID, Lure> LURED = new HashMap<>();

    private MobsSeeThrough() {}

    public static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (now % EVERY == 0) look(server, now);
        if (LURED.isEmpty()) return;
        Iterator<Map.Entry<UUID, Lure>> it = LURED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Lure> e = it.next();
            Lure l = e.getValue();
            if (now > l.until() || !(l.level().getEntity(e.getKey()) instanceof Mob mob) || !mob.isAlive()) {
                it.remove();
                continue;
            }
            ServerPlayer p = server.getPlayerList().getPlayer(l.player());
            if (p == null || !p.isAlive() || !prey(p)) {
                it.remove();
                continue;
            }
            // gone through: she is in its own world now, and its own senses take her from here
            if (mob.level() == p.level() && mob.distanceTo(p) <= followRange(mob)) {
                mob.setTarget(p);
                it.remove();
                continue;
            }
            if (mob.level() != l.level()) {
                it.remove();
                continue;
            }
            PortalFrame w = WindowwayService.frame(l.level(), l.window());
            if (w == null) {
                it.remove();
                continue;
            }
            if (mob.getNavigation().isDone() || now % EVERY == 1) {
                Vec3 to = into(l.level(), w);
                mob.getNavigation().moveTo(to.x, to.y, to.z, 1.1);
            }
            // at the foot of a window set in a wall above its head: it leaps up into the hole, as a player would
            Vec3 n = w.n().normalize();
            if (Math.abs(n.y) < 0.5 && mob.onGround()) {
                Vec3 rel = mob.position().subtract(w.center());
                double ahead = rel.dot(n), across = rel.subtract(n.scale(ahead)).horizontalDistance();
                double below = w.center().y - w.discRadius() - mob.getY();
                if (ahead > 0 && ahead < 1.6 && across < w.discRadius() && below > 0.4 && below < 1.6) {
                    mob.getJumpControl().jump();
                    mob.setDeltaMovement(mob.getDeltaMovement().add(n.scale(-0.12)));
                }
            }
        }
    }

    /** Each player's windows, and the monsters before the far ones that can see her through them. */
    private static void look(MinecraftServer server, long now) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!prey(p)) continue;
            Vec3 eye = p.getEyePosition();
            for (WindowwayService.Seeing s : WindowwayService.seenBy(p, NEAR_SIDE)) {
                PortalFrame near = s.frame();
                WindowwayService.Dest d = s.dest();
                if (!d.live() || near.side(eye) <= 0.05) continue;
                PortalFrame far = d.frame();
                ServerLevel there = d.level();
                if (far.has(PortalFrame.SHUT) || !WindowwayService.valid(d, null, p.serverLevel())) continue;
                // where she seems to stand to an eye on the far side
                Vec3 seen = PortalFrame.mapPoint(near, far, eye);
                AABB box = new AABB(far.center(), far.center()).inflate(40);
                for (Mob mob : there.getEntitiesOfClass(Mob.class, box, m -> m instanceof Enemy && m.isAlive() && !m.isNoAi())) {
                    if (mob.getType().is(WindowwayService.BLOCKED)) continue;
                    if (mob.getTarget() != null && mob.getTarget().isAlive() && mob.getTarget() != p) continue;
                    if (!mob.canAttack(p)) continue;
                    Vec3 from = mob.getEyePosition();
                    if (far.side(from) <= 0.05 || from.distanceTo(seen) > followRange(mob)) continue;
                    if (!sees(there, p.serverLevel(), far, near, from, seen, eye, mob)) continue;
                    mob.getLookControl().setLookAt(seen.x, seen.y, seen.z);
                    LURED.put(mob.getUUID(), new Lure(there, far.id(), p.getUUID(), now + KEEP));
                }
            }
        }
    }

    /** Whether nothing stands between the monster's eye and her: on its side up to the window, and on hers after it. */
    static boolean sees(ServerLevel there, ServerLevel here, PortalFrame far, PortalFrame near, Vec3 from, Vec3 seen, Vec3 eye, Mob mob) {
        Vec3 at = far.crossing(from, seen, 0.9);
        if (at == null) return false;
        Vec3 off = far.n().normalize().scale(OFF_PLANE);
        if (clear(there, from, at.add(off), mob)) {
            Vec3 out = PortalFrame.mapPoint(far, near, at);
            return clear(here, out.add(near.n().normalize().scale(OFF_PLANE)), eye, mob);
        }
        return false;
    }

    private static boolean clear(ServerLevel level, Vec3 a, Vec3 b, Mob mob) {
        if (a.distanceToSqr(b) < 1e-4) return true;
        return level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
    }

    /** A spot on the floor just inside the window's hole, so a monster sent there walks through it. */
    private static Vec3 into(ServerLevel level, PortalFrame window) {
        PortalFrame f = window.kept();
        Vec3 n = f.n().normalize();
        Vec3 p = f.center().subtract(n.scale(0.6));
        // a wall window: down to the floor of the hole; a floor or ceiling window is made for at its middle
        if (Math.abs(n.y) < 0.5) {
            BlockPos b = BlockPos.containing(p);
            for (int i = 0; i < 4 && level.getBlockState(b.below()).getCollisionShape(level, b.below()).isEmpty(); i++) b = b.below();
            p = new Vec3(p.x, b.getY(), p.z);
        }
        return PortalFrame.moved(f, window, p);
    }

    private static boolean prey(ServerPlayer p) {
        return !p.isSpectator() && !p.isCreative() && !p.isInvisible();
    }

    private static double followRange(Mob mob) {
        var a = mob.getAttribute(Attributes.FOLLOW_RANGE);
        return a == null ? 16 : a.getValue();
    }

    /** For the tests: the monsters making for a window now. */
    public static boolean lured(Mob mob) {
        return LURED.containsKey(mob.getUUID());
    }
}
