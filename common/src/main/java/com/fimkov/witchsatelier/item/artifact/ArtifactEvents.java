package com.fimkov.witchsatelier.item.artifact;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Server-side upkeep for the guidance orb. (Old worlds may hold the removed fluttergram mail data file and the removed doorknob pair data
 * file, witchsatelier_doorknobs; nothing reads either any more and the game drops them.)
 */
@EventBusSubscriber(modid = WitchsAtelier.MODID)
public final class ArtifactEvents {
    private ArtifactEvents() {}

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        GuidanceOrbItem.forget();
    }
}
