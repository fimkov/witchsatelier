package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.compat.Ships;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Where ink is going down right now, one spot per player, for the {@link BrushbuddyEntity Brushbuddies} to notice. It only
 * listens: nothing here touches a stroke. Server thread only.
 */
public final class InkScent {
    /** Ticks a stroke still smells fresh. */
    public static final int FRESH = 200;

    /** The pen's last spot, the ink's colour, who draws and when. */
    public record Spot(ResourceKey<Level> dim, Vec3 at, int color, UUID who, long time) {}

    private static final Map<UUID, Spot> SPOTS = new HashMap<>();

    private InkScent() {}

    /** The pen touched {@code at} (a spot on a ship is told in the world, where the ship is). */
    public static void drawn(ServerPlayer player, Vec3 at, int color) {
        ServerLevel level = player.serverLevel();
        var toWorld = Ships.toWorld(level, BlockPos.containing(at), 1f);
        Vec3 spot = toWorld == null ? at : toWorld.apply(at);
        SPOTS.put(player.getUUID(), new Spot(level.dimension(), spot, color, player.getUUID(), level.getGameTime()));
    }

    /** The nearest spot inked within {@code age} ticks and {@code range} blocks, or null. */
    public static Spot near(Level level, Vec3 from, double range, int age) {
        if (SPOTS.isEmpty()) return null;
        long now = level.getGameTime();
        Spot best = null;
        double bestD = range * range;
        for (Spot s : SPOTS.values()) {
            long past = now - s.time;
            if (s.dim != level.dimension() || past < 0 || past > age) continue;
            double d = s.at.distanceToSqr(from);
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }

    /** Whether that player drew within the last {@code age} ticks. */
    public static boolean drawing(Level level, UUID who, int age) {
        Spot s = SPOTS.get(who);
        long past = s == null ? -1 : level.getGameTime() - s.time;
        return s != null && s.dim == level.dimension() && past >= 0 && past <= age;
    }

    public static void forget(UUID who) {
        SPOTS.remove(who);
    }

    public static void clear() {
        SPOTS.clear();
    }
}
