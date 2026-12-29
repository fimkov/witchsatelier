package com.fimkov.witchsatelier.platform.event;

import com.fimkov.witchsatelier.platform.ItemLook;
import net.minecraft.world.item.Item;

/** Gives items a renderer, a hold or a worn model of their own. */
@FunctionalInterface
public interface RegisterItemLooksEvent {
    void registerItem(ItemLook look, Item... items);
}
