package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Passes a witch's shoe puffs (takeoff, lift-off, landing; drawn on her own client) to the witches watching her, at
 * the place the server has her, so they see the same puff of air. At most one a player every {@link #GAP} ticks.
 */
public final class FlightPuffs {
    private FlightPuffs() {}

    private static final int GAP = 8;
    private static final double RANGE = 64;
    private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();

    public static void relay(ServerPlayer p, byte kind) {
        if (kind < 0 || kind > 2 || !(p.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        Long last = LAST.get(p);
        if (last != null && now - last < GAP && now >= last) return;
        LAST.put(p, now);
        Net.toNear(level, p.position(), RANGE, p, new Payloads.FlightPuffFx(p.getId(), kind, p.getX(), p.getY(), p.getZ()));
    }
}
