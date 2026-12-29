package com.fimkov.witchsatelier.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.spongepowered.asm.mixin.Mixin;

/** The game brews only potion from potion and item from item: the mod's own brews come before. */
@Mixin(PotionBrewing.class)
abstract class PotionBrewingMixin {
    @WrapMethod(method = "isIngredient")
    private boolean witchsatelier$ingredient(ItemStack stack, Operation<Boolean> game) {
        return com.fimkov.witchsatelier.fabric.Brews.ingredient(stack) || game.call(stack);
    }

    @WrapMethod(method = "hasMix")
    private boolean witchsatelier$has(ItemStack bottle, ItemStack added, Operation<Boolean> game) {
        return com.fimkov.witchsatelier.fabric.Brews.of(bottle, added) != null || game.call(bottle, added);
    }

    @WrapMethod(method = "mix")
    private ItemStack witchsatelier$mix(ItemStack added, ItemStack bottle, Operation<ItemStack> game) {
        ItemStack ours = com.fimkov.witchsatelier.fabric.Brews.of(bottle, added);
        return ours != null ? ours : game.call(added, bottle);
    }
}
