package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.ItemStack;

/** Adds brews: whatever goes into the bottles, what goes in on top, and what comes of it. */
@FunctionalInterface
public interface RegisterBrewingRecipesEvent {
    void addRecipe(ItemStack bottle, Ingredient added, ItemStack brew);
}
