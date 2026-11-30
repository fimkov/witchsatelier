package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Bad Apple shows playing on surfaces, so they can be wiped away like ink: a rag or pen erasing anywhere inside a
 * show's ring, or the block under its middle breaking, ends it for everyone nearby, music and all. A show is forgotten
 * once its film has run out.
 */
public final class AppleShows {
    private AppleShows() {}

    /** The film plus its fade-out, with room to spare. */
    static final long LIFE_TICKS = 20 * 240;

    private record Show(SurfacePlane plane, double u, double v, double radius, long until) {}

    private static final Map<ResourceKey<Level>, List<Show>> SHOWS = new HashMap<>();

    static void started(ServerLevel level, SurfacePlane plane, double u, double v, double radius) {
        List<Show> l = live(level);
        l.removeIf(s -> s.plane.equals(plane) && Math.hypot(s.u - u, s.v - v) < 1e-3);
        l.add(new Show(plane, u, v, radius, level.getGameTime() + LIFE_TICKS));
    }

    /** Erasing at (u, v) with an eraser of radius {@code r}: ends every show whose ring it touches. */
    static void wiped(ServerLevel level, SurfacePlane plane, double u, double v, double r) {
        List<Show> l = live(level);
        for (Show s : new ArrayList<>(l)) {
            if (s.plane.equals(plane) && Math.hypot(s.u - u, s.v - v) <= s.radius + r) stop(level, l, s);
        }
    }

    /** Blocks broken: a show whose middle stood on one of them ends. */
    static void blocksGone(ServerLevel level, Collection<BlockPos> positions) {
        List<Show> l = live(level);
        if (l.isEmpty()) return;
        for (Show s : new ArrayList<>(l)) {
            if (positions.contains(s.plane.blockAt(s.u, s.v))) stop(level, l, s);
        }
    }

    private static void stop(ServerLevel level, List<Show> l, Show s) {
        l.remove(s);
        Net.toNear(level, s.plane.toWorld(s.u, s.v, 0.05), 96, new Payloads.BadAppleStop(s.plane, s.u, s.v));
    }

    private static List<Show> live(ServerLevel level) {
        List<Show> l = SHOWS.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        long now = level.getGameTime();
        l.removeIf(s -> s.until < now);
        return l;
    }
}
