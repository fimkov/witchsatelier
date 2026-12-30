package com.fimkov.witchsatelier.item.artifact;

import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
import com.fimkov.witchsatelier.platform.Events;

/**
 * Server-side upkeep for the guidance orb. (Old worlds may hold the removed fluttergram mail data file and the removed doorknob pair data
 * file, witchsatelier_doorknobs; nothing reads either any more and the game drops them.)
 */
public final class ArtifactEvents {
    private ArtifactEvents() {}

    public static void register() {
        Events.on(ServerStoppedEvent.class, e -> GuidanceOrbItem.forget());
    }
}
