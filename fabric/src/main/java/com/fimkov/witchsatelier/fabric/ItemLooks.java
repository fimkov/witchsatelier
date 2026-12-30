package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.ItemLook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

/** The {@link ItemLook}s the mod gave its items, for the mixins that ask for them. */
public final class ItemLooks {
    private static final Map<Item, ItemLook> ALL = new IdentityHashMap<>();

    private ItemLooks() {}

    static void add(ItemLook look, Item... items) { for (Item i : items) ALL.put(i, look); }

    public static @Nullable ItemLook of(ItemStack stack) { return ALL.get(stack.getItem()); }
}
