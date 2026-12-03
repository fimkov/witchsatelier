package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Someone else going through a window, as a client that watches her sees it. The server sets her down at once where
 * she comes out, and a watching client, told only of her new place, would slide her there in a straight line over
 * the next few frames, through whatever lies between the two windows. So it is told of the crossing first: it carries
 * her across the pair as she stands on its screen, a step or two short of the window, and her steps go on from there,
 * out of the far window, to where the server has her.
 */
public final class WatchedCrossing {
    private WatchedCrossing() {}

    /** How far from a window's plane a watcher may still have her and carry her: her place on its screen lags a few steps. */
    static final double LAG = 3;

    /**
     * Tells those who may see {@code e} go through {@code from} and out of {@code to}, both in {@code level}, before
     * its new place reaches them (that goes out later in the tick, with every other move). Those near either window.
     */
    public static void tell(ServerLevel level, Entity e, PortalFrame from, PortalFrame to) {
        Payloads.WindowwayCarried p = new Payloads.WindowwayCarried(e.getId(), from.id(), to.id());
        double range = (Math.min(e.getType().clientTrackingRange(), level.getServer().getPlayerList().getViewDistance()) + 1) * 16.0;
        double r2 = range * range;
        for (ServerPlayer w : level.players()) {
            if (w == e) continue;
            if (w.position().distanceToSqr(from.center()) <= r2 || w.position().distanceToSqr(to.center()) <= r2) Net.toPlayer(w, p);
        }
    }

    /** Where feet {@code feet} of someone {@code height} tall come out of {@code to}: her middle carried across, as a crossing carries it. */
    public static Vec3 feet(PortalFrame from, PortalFrame to, Vec3 feet, double height) {
        double h = height / 2;
        return PortalFrame.mapPoint(from, to, feet.add(0, h, 0)).subtract(0, h, 0);
    }

    /** Yaw and pitch carried across: what {@code yaw}, {@code pitch} become out of {@code to}. */
    public static float[] look(PortalFrame from, PortalFrame to, float yaw, float pitch) {
        return PortalFrame.look(from, to, Vec3.directionFromRotation(pitch, yaw));
    }

    /** How far a yaw turns going through: added to every yaw she keeps (body, head, the last tick's), it turns them all alike. */
    public static float turn(PortalFrame from, PortalFrame to, float yaw, float pitch) {
        return Mth.wrapDegrees(look(from, to, yaw, pitch)[0] - yaw);
    }

    /**
     * Whether a watcher still has her where the crossing starts, her middle at {@code mid}: by the window's opening,
     * within a few steps of its plane. Elsewhere (seen nowhere near it, or already carried by the watcher itself, as
     * thrown things are) she is left to the server's word.
     */
    public static boolean atWindow(PortalFrame from, Vec3 mid) {
        return Math.abs(from.side(mid)) <= LAG && from.inPlane(mid) <= from.radius() + 1.5;
    }
}
