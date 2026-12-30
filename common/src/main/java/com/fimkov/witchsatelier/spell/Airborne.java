package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.mixin.ServerGamePacketListenerAccess;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Airborne {
    private static final Map<UUID, Long> HELD_UNTIL = new HashMap<>();

    private Airborne() {}

    /** The squared distance a player held aloft may move between two server ticks before the server sets them back, as for an elytra. */
    public static final float MOVE_ROOM = 300.0F;

    /** Whether a glyph is holding this player aloft right now. */
    public static boolean held(ServerPlayer p) {
        Long until = HELD_UNTIL.get(p.getUUID());
        return until != null && p.serverLevel().getGameTime() <= until;
    }

    public static void hold(ServerPlayer p) {
        HELD_UNTIL.put(p.getUUID(), p.serverLevel().getGameTime() + 40);
    }

    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.connection == null) return;
        Long until = HELD_UNTIL.get(p.getUUID());
        if (until == null) return;
        if (p.serverLevel().getGameTime() > until) {
            HELD_UNTIL.remove(p.getUUID());
            return;
        }
        ((ServerGamePacketListenerAccess) p.connection).witchsatelier$setAboveGroundTickCount(0);
    }
}
