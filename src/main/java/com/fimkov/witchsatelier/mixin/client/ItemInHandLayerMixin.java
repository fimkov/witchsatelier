package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.PenPoses;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Shows the carried pen in the drawing hand of a player who draws on a held page (see {@link PenPoses}), and leaves the
 * hands to the Vapor Bubble's own layer while it is held in both.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @ModifyArg(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/ItemInHandLayer;renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            index = 1)
    private ItemStack witchsatelier$pen(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                        PoseStack poseStack, MultiBufferSource buffer, int light) {
        if (com.fimkov.witchsatelier.client.PenMotion.hidesItem(entity, arm)) return ItemStack.EMPTY;
        ItemStack pen = PenPoses.penIn(entity, arm);
        ItemStack shown = pen != null ? pen : stack;
        if (com.fimkov.witchsatelier.client.VaporBubble.hides(entity, arm, shown)) return ItemStack.EMPTY;
        return com.fimkov.witchsatelier.client.BookPoses.hides(entity, arm, shown) ? ItemStack.EMPTY : shown;
    }
}
