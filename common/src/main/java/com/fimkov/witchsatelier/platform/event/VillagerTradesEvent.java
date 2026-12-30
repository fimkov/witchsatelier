package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;

import java.util.List;
import java.util.function.IntFunction;

/** What villagers of a profession may offer; {@code at} gives the list of a level, 1 to 5. */
public record VillagerTradesEvent(VillagerProfession profession, IntFunction<List<VillagerTrades.ItemListing>> at) {}
