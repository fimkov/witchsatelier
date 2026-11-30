package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.windowway.FarSnapshotCodec;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The far-view snapshots this client was sent, by the window they are the far side of. */
final class FarSnapshots {
    private FarSnapshots() {}

    private static final Map<Long, SnapshotLevel> BY_WINDOW = new HashMap<>();
    private static final boolean TIMING = System.getProperty("witchsatelier.visualcheck") != null;

    static void accept(Payloads.FarViewData p) {
        FarSnapshotCodec.Snapshot part;
        long started = System.nanoTime();
        try {
            part = FarSnapshotCodec.decode(p.data());
        } catch (RuntimeException e) {
            WitchsAtelier.LOGGER.warn("[windowway] a far view part could not be read", e);
            return;
        }
        SnapshotLevel s = BY_WINDOW.get(p.window());
        if (s == null || p.reset() || s.generation != p.generation() || s.farFrame != p.farFrame()) {
            if (s != null) FarSide.forget(s);
            s = new SnapshotLevel(p.window(), p.farFrame(), p.generation());
            BY_WINDOW.put(p.window(), s);
        }
        long[] keys = s.accept(part);
        s.receivedAt = System.currentTimeMillis();
        s.bytes += p.data().length;
        FarSide.snapshotChanged(s, keys);
        if (TIMING) WitchsAtelier.LOGGER.info("[visualcheck] far view part for window {}: {} sections, {} bytes, read in {} ms ({} sections, {} bytes so far)",
                p.window(), keys.length, p.data().length, String.format("%.2f", (System.nanoTime() - started) / 1e6), s.sectionCount(), s.bytes);
    }

    static void drop(long window) {
        SnapshotLevel s = BY_WINDOW.remove(window);
        if (s != null) FarSide.forget(s);
    }

    /** Keeps only the snapshots of windows this client still knows. */
    static void retain(Set<Long> windows) {
        BY_WINDOW.entrySet().removeIf(e -> {
            if (windows.contains(e.getKey())) return false;
            FarSide.forget(e.getValue());
            return true;
        });
    }

    static void clear() {
        for (SnapshotLevel s : BY_WINDOW.values()) FarSide.forget(s);
        BY_WINDOW.clear();
    }

    /** The snapshot of the far side of {@code window}, if it shows the window {@code farFrame}, else null. */
    static SnapshotLevel get(long window, long farFrame) {
        SnapshotLevel s = BY_WINDOW.get(window);
        return s != null && s.farFrame == farFrame ? s : null;
    }
}
