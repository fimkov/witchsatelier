package com.fimkov.witchsatelier.platform;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** How an item is drawn, held and worn where the game's own way is not enough. */
public interface ItemLook {
    /** Draws the item where its model asks for a renderer; null for none of its own. */
    default @Nullable BlockEntityWithoutLevelRenderer getCustomRenderer() { return null; }

    default @Nullable HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) { return null; }

    /** The model it is worn as; {@code original} is the game's own. */
    default HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        return original;
    }

    /** Moves the worn model after the body has been posed. */
    default void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model, float limbSwing, float limbSwingAmount,
                                      float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {}
}
