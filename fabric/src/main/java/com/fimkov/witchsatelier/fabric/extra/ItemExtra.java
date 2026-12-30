package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;

/** What NeoForge has every item answer besides. */
public interface ItemExtra {
    /** Whether a block is still used by one who sneaks with this in hand. */
    default boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) { return false; }

    /** Whether the hand goes down and up again for the change. */
    default boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) { return !oldStack.equals(newStack); }

    /** Every tick it lies on the ground; true for the game to do nothing more with it. */
    default boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) { return false; }

    /** Ticks it burns in a furnace, -1 for what the game says. */
    default int getBurnTime(ItemStack stack, @Nullable RecipeType<?> recipeType) { return -1; }

    /** The picture it is worn with, null for its material's. */
    default @Nullable ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) { return null; }
}
