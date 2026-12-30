package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.platform.event.RegisterBrewingRecipesEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;

public final class ModBrewing {
    private ModBrewing() {}

    public static void register(RegisterBrewingRecipesEvent e) {
        ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        e.addRecipe(water, Ingredient.of(ModItems.BLACKENED_TWIG.get()), new ItemStack(ModItems.WOODCRUOR.get()));
        e.addRecipe(new ItemStack(ModItems.WOODCRUOR.get()), Ingredient.of(Items.GLOWSTONE_DUST), new ItemStack(ModItems.CONJURING_INK.get()));
        ItemStack conjuring = new ItemStack(ModItems.CONJURING_INK.get());
        e.addRecipe(conjuring, Ingredient.of(Items.PRISMARINE_SHARD), new ItemStack(ModItems.WATERPROOF_INK.get()));
        e.addRecipe(conjuring, Ingredient.of(Items.PHANTOM_MEMBRANE), new ItemStack(ModItems.INVISIBLE_INK.get()));
        e.addRecipe(conjuring, Ingredient.of(Items.HONEYCOMB), new ItemStack(ModItems.LASTING_INK.get()));
    }
}
