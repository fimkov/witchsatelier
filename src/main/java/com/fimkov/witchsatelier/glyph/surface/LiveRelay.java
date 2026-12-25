package com.fimkov.witchsatelier.glyph.surface;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.StrokeWidth;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Passes a stroke on to the players nearby while it is still being drawn, so they watch the ink go down
 * instead of seeing the line pop in at once. Nothing here is kept as ink: the finished stroke still comes
 * whole and is checked and inscribed by {@link GlyphService#handleDraw}, after which the preview is ended.
 * A batch is relayed only from a player who could draw it (pen, ink, reach), in visible ink, and within
 * a points-per-second budget.
 */
public final class LiveRelay {
    /** How far off players still get the preview. */
    static final double RANGE = 64;
    /** Live points a player may have relayed per second; a hand at full speed stays far below it. */
    static final int POINTS_PER_SECOND = 1200;

    private record Open(ResourceKey<Level> dim, Vec3 at) {}

    private static final Map<UUID, Open> OPEN = new HashMap<>();
    private static final Map<UUID, long[]> BUDGET = new HashMap<>();

    private LiveRelay() {}

    public static void handle(ServerPlayer player, Payloads.StrokeLive p) {
        ServerLevel level = player.serverLevel();
        UUID id = player.getUUID();
        Open open = OPEN.get(id);
        if (p.rel().length == 0) {
            if (open != null && open.dim() == level.dimension()) {
                Net.toNear(level, open.at(), RANGE, player, new Payloads.InkLive(player.getId(), p.plane(), p.au(), p.av(), p.rel(), 0, false, StrokeWidth.FULL));
            }
            return;
        }
        InkSupply supply = InkSupply.of(player);
        if (supply == null || supply.ink.invisible || supply.available() <= 0 || player.isSpectator() || !player.mayBuild()) return;
        if (!withinBudget(player, p.rel().length / 2)) return;
        double u0 = p.au() + (double) p.rel()[0], v0 = p.av() + (double) p.rel()[1];
        if (!Double.isFinite(u0) || !Double.isFinite(v0)) return;
        Vec3 eye = GlyphService.eyeFor(level, p.plane(), u0, v0, player);
        for (int i = 0; i + 1 < p.rel().length; i += 2) {
            double u = p.au() + (double) p.rel()[i], v = p.av() + (double) p.rel()[i + 1];
            if (!Double.isFinite(u) || !Double.isFinite(v) || p.plane().toWorld(u, v, 0).distanceTo(eye) > GlyphService.REACH + 1) return;
        }
        Vec3 at = p.plane().toWorld(u0, v0, 0);
        int end = p.rel().length - 2;
        com.fimkov.witchsatelier.entity.InkScent.drawn(player, p.plane().toWorld(p.au() + (double) p.rel()[end], p.av() + (double) p.rel()[end + 1], 0),
                com.fimkov.witchsatelier.entity.BrushbuddyEntity.tailColor(supply.ink));
        boolean fresh = p.fresh() || open == null || open.dim() != level.dimension();
        OPEN.put(id, new Open(level.dimension(), at));
        Net.toNear(level, at, RANGE, player,
                new Payloads.InkLive(player.getId(), p.plane(), p.au(), p.av(), p.rel(), supply.ink.color, fresh, StrokeWidth.clamp(p.width())));
    }

    /** Ends the player's preview, if one is showing: after the whole stroke was handled, or when it was abandoned. */
    public static void end(ServerPlayer player) {
        Open open = OPEN.remove(player.getUUID());
        if (open == null) return;
        ServerLevel level = player.server.getLevel(open.dim());
        if (level != null) Net.toNear(level, open.at(), RANGE, player, new Payloads.InkLiveEnd(player.getId()));
    }

    public static void forget(UUID who) {
        OPEN.remove(who);
        BUDGET.remove(who);
    }

    private static boolean withinBudget(ServerPlayer player, int points) {
        long now = player.serverLevel().getGameTime();
        long[] b = BUDGET.computeIfAbsent(player.getUUID(), k -> new long[]{now, 0});
        if (now - b[0] >= 20 || now < b[0]) { b[0] = now; b[1] = 0; }
        if (b[1] + points > POINTS_PER_SECOND) return false;
        b[1] += points;
        return true;
    }
}
