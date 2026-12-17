package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.item.InkPenItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class PenAnimation implements IClientItemExtensions {
    private CustomPenRenderer renderer;

    /** A pen made at the pen-maker's table is drawn with its own look (its model hands over to this). */
    @Override
    public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (renderer == null) renderer = new CustomPenRenderer();
        return renderer;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (entity.isUsingItem() && entity.getUsedItemHand() == hand && InkPenItem.drawingPen(stack)) {
            return HumanoidModel.ArmPose.BRUSH;
        }
        return null;
    }
}
