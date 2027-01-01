package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.platform.event.ProjectileImpactEvent;
import com.fimkov.witchsatelier.compat.Ships;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * What is shot or thrown into an open window flies on through it. A thing in flight would strike what lies behind
 * the hole (the wall past the opened blocks, someone in the room behind) within its own move, before any window could
 * carry it; such a strike is let pass, the thing flies on into the hole, and the window carries it across at the end
 * of the tick ({@link WindowwayService}, and ahead of the server on a client). Both sides do this, so a client's arrow
 * does not stick in the wall while the server's flies on.
 */
public final class ThrownThrough {
    private ThrownThrough() {}

    /** The windows a client knows of in its own level; set by the client. */
    public static volatile Function<Level, Collection<PortalFrame>> clientFrames = level -> List.of();

    public static void onImpact(ProjectileImpactEvent e) {
        Projectile p = e.getProjectile();
        HitResult hit = e.getRayTraceResult();
        if (hit == null || hit.getType() == HitResult.Type.MISS) return;
        Level level = p.level();
        Collection<PortalFrame> frames = level instanceof ServerLevel sl ? WindowwayService.frames(sl) : clientFrames.apply(level);
        if (frames.isEmpty()) return;
        // on a ship under way the flight is told by the window, which moved in the same tick
        Vec3 to = Ships.seen(level, hit.getLocation());
        for (PortalFrame f : frames) if (intoWindow(List.of(f), Ships.along(level, f, p.position()), to)) e.setCanceled(true);
    }

    /** Whether a flight from {@code from} to {@code to} goes in at the front of a joined window's opening on the way. */
    public static boolean intoWindow(Collection<PortalFrame> frames, Vec3 from, Vec3 to) {
        for (PortalFrame f : frames) if (f.link() >= 0 && WindowwayService.crossed(f, from, to)) return true;
        return false;
    }

    /**
     * Which way a thing in flight faces moving along {@code vel}, as yaw and pitch the way projectiles keep them
     * (unlike a creature's look: yaw from +z toward +x, pitch up positive).
     */
    public static float[] flightRot(Vec3 vel) {
        double h = vel.horizontalDistance();
        return new float[]{(float) Math.toDegrees(Math.atan2(vel.x, vel.z)), (float) Math.toDegrees(Math.atan2(vel.y, h))};
    }
}
