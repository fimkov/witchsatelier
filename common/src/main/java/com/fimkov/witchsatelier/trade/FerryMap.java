package com.fimkov.witchsatelier.trade;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import com.fimkov.witchsatelier.platform.event.VillagerTradesEvent;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.Optional;

/** The cartographer's map to the pier from which the ferry goes to Kalhn, a pointed hat on the spot. */
public final class FerryMap {
    public static final Registrar<MapDecorationType> MARKS = Registrar.of(Registries.MAP_DECORATION_TYPE);
    public static final Reg<MapDecorationType, MapDecorationType> HAT = MARKS.register("kalhn_ferry",
            () -> new MapDecorationType(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "kalhn_ferry"), true, 0x6B4FA0, true, false));

    /** Asked for like the map to an ocean monument, by a cartographer of the same level. */
    private static final int LEVEL = 2, EMERALDS = 13, USES = 12, XP = 10;

    private FerryMap() {}

    public static void onTrades(VillagerTradesEvent e) {
        if (e.profession() == VillagerProfession.CARTOGRAPHER) e.at().apply(LEVEL).add((trader, random) -> offer(trader));
    }

    private static MerchantOffer offer(Entity trader) {
        if (!(trader.level() instanceof ServerLevel l) || l.dimension() != Level.OVERWORLD) return null;
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        return s == null ? null : new MerchantOffer(new ItemCost(Items.EMERALD, EMERALDS), Optional.of(new ItemCost(Items.COMPASS)), to(l, s.pier()), USES, XP, 0.2f);
    }

    public static ItemStack to(ServerLevel l, BlockPos pier) {
        ItemStack map = MapItem.create(l, pier.getX(), pier.getZ(), (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(l, map);
        MapItemSavedData.addTargetDecoration(map, pier, "+", HAT.holder());
        map.set(DataComponents.ITEM_NAME, Component.translatable("filled_map.witchsatelier.kalhn_ferry"));
        return map;
    }
}
