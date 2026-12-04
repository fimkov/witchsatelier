package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A page whose ring was closed and held its spell wakes it again by itself when it comes back into the hand with its
 * glyph unchanged: taken up again, the hotbar turned back to it, the hands swapped, put back from the inventory, a
 * quire turned back to that page, or after rejoining the world. Only the moment the page is shown again counts, so a
 * spell that ended while its page stayed in the hand is not raised over and over. The waking itself is
 * {@link PageService#resume}: the same as closing the ring again (V), and never a spell that goes off once.
 */
public final class PageWake {
    /** What each hand of a player showed when last looked at. */
    private record Shown(Page main, Page off) {
        boolean has(Page p) {
            return p == main || p == off || p.equals(main) || p.equals(off);
        }
    }

    private static final Map<UUID, Shown> LAST = new HashMap<>();

    private PageWake() {}

    public static void register(IEventBus bus) {
        bus.addListener((PlayerTickEvent.Post e) -> { if (e.getEntity() instanceof ServerPlayer p) check(p); });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> LAST.remove(e.getEntity().getUUID()));
        // a spell left behind in another world or in death ends there; the page still in hand wakes it here
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> LAST.remove(e.getEntity().getUUID()));
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> LAST.remove(e.getEntity().getUUID()));
    }

    /** Looks at what the player's hands show and wakes the spell of a closed page that has just come into one. */
    public static void check(ServerPlayer player) {
        Page main = HeldPages.shownOf(player.getMainHandItem()), off = HeldPages.shownOf(player.getOffhandItem());
        Shown was = LAST.get(player.getUUID());
        if (was != null && was.main == main && was.off == off) return;
        LAST.put(player.getUUID(), new Shown(main, off));
        if (!player.isAlive() || player.isSpectator()) return;
        if (off != null && (was == null || !was.has(off))) PageService.resume(player, InteractionHand.OFF_HAND);
        if (main != null && (was == null || !was.has(main))) PageService.resume(player, InteractionHand.MAIN_HAND);
    }

    /** Forgets every player; used when the server stops. */
    public static void clear() {
        LAST.clear();
    }
}
