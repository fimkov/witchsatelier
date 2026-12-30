package com.fimkov.witchsatelier.fabric;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The mod's own brews, which the brewing stand asks for before the game's. */
public final class Brews {
    private record Brew(ItemStack bottle, Ingredient added, ItemStack made) {}

    private static final List<Brew> ALL = new ArrayList<>();

    private Brews() {}

    static void add(ItemStack bottle, Ingredient added, ItemStack made) { ALL.add(new Brew(bottle, added, made)); }

    public static boolean ingredient(ItemStack stack) {
        for (Brew b : ALL) if (b.added.test(stack)) return true;
        return false;
    }

    /** What comes of them, or null for nothing of ours. A bottle given with components has to have the same ones. */
    public static @Nullable ItemStack of(ItemStack bottle, ItemStack added) {
        for (Brew b : ALL) {
            boolean same = b.bottle.getComponentsPatch().isEmpty() ? bottle.is(b.bottle.getItem()) : ItemStack.isSameItemSameComponents(bottle, b.bottle);
            if (same && b.added.test(added)) return b.made.copy();
        }
        return null;
    }
}
