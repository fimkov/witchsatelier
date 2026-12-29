package com.fimkov.witchsatelier.trade;

import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.event.WandererTradesEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.List;
import java.util.function.Supplier;

/**
 * The Wandering Trader's ink stall: the common conjuring ink among the everyday offers,
 * the rarer inks among the rare ones.
 */
public final class WandererInkTrades {
    /** One emerald-for-ink offer. Emerald prices are per single bottle. */
    public record Offer(Supplier<? extends Item> ink, int emeralds, int maxUses, int xp) {}

    public static final List<Offer> GENERIC = List.of(
            new Offer(ModItems.CONJURING_INK, 3, 8, 1));

    public static final List<Offer> RARE = List.of(
            new Offer(ModItems.WATERPROOF_INK, 6, 4, 5),
            new Offer(ModItems.INVISIBLE_INK, 8, 3, 5),
            new Offer(ModItems.LASTING_INK, 8, 3, 5),
            new Offer(ModItems.BLOOD_INK, 12, 2, 10));

    private WandererInkTrades() {}

    public static void onTrades(WandererTradesEvent e) {
        for (Offer o : GENERIC) e.getGenericTrades().add(listing(o));
        for (Offer o : RARE) e.getRareTrades().add(listing(o));
    }

    private static VillagerTrades.ItemListing listing(Offer o) {
        return (trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, o.emeralds()), new ItemStack(o.ink().get()), o.maxUses(), o.xp(), 0.05f);
    }
}
