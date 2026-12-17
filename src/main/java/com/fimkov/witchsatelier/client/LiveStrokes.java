package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.surface.LivePreview;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.Util;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Strokes other players are drawing right now, keyed by the drawer's entity id, as the server relays them. */
public final class LiveStrokes {
    private static final Map<Integer, LivePreview> LIVE = new HashMap<>();

    private LiveStrokes() {}

    static void accept(Payloads.InkLive p) {
        long now = Util.getMillis();
        LivePreview live = LIVE.get(p.drawer());
        if (p.rel().length == 0) {
            if (live != null) live.append(p.au(), p.av(), p.rel(), now);
            return;
        }
        if (p.fresh() || live == null || !live.continues(p.plane(), p.color(), p.width())) {
            live = new LivePreview(p.plane(), p.color(), p.width(), now);
            LIVE.put(p.drawer(), live);
        }
        live.append(p.au(), p.av(), p.rel(), now);
    }

    /** The stroke that player is drawing now, or null. */
    static LivePreview of(int drawer) {
        return LIVE.get(drawer);
    }

    static void end(int drawer) {
        LIVE.remove(drawer);
    }

    static void clear() {
        LIVE.clear();
    }

    /** The previews still showing; ones that went quiet (the drawer left, or the end never came) are dropped. */
    static Collection<LivePreview> all() {
        if (LIVE.isEmpty()) return LIVE.values();
        long now = Util.getMillis();
        LIVE.values().removeIf(l -> l.stale(now));
        return LIVE.values();
    }
}
