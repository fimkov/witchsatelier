package com.fimkov.witchsatelier.platform.event;

import java.util.List;
import net.minecraft.world.entity.npc.VillagerTrades;

/** What the wandering trader may have with it. */
public record WandererTradesEvent(List<VillagerTrades.ItemListing> genericTrades, List<VillagerTrades.ItemListing> rareTrades) {
    public List<VillagerTrades.ItemListing> getGenericTrades() { return genericTrades; }

    public List<VillagerTrades.ItemListing> getRareTrades() { return rareTrades; }
}
