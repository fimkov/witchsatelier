package com.fimkov.witchsatelier.platform;

import net.minecraft.world.item.ItemStack;

/** What lies in an item only its own mod can open. */
public interface ItemBox {
    int size();

    ItemStack get(int slot);

    /** Puts {@code stack} in place of what is there; false, and nothing changed, when the box will not take it. */
    boolean swap(int slot, ItemStack stack);
}
