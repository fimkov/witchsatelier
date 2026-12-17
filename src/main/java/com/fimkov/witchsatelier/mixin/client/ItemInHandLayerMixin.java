package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.PenMotion;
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
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Attaches the pen to the animated hand for block drawing, supplies the pen for held-page drawing (see
 * {@link PenPoses}), and defers to the Vapor Bubble's own layer while it is held in both hands.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$drawWithHeldPen(LivingEntity e, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                              PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (PenMotion.renderHeldPen(e, stack, arm, pose, buffers, light)) ci.cancel();
    }

    @ModifyArg(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/ItemInHandLayer;renderArmWithItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            index = 1)
    private ItemStack witchsatelier$pen(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
                                        PoseStack poseStack, MultiBufferSource buffer, int light) {
        if (PenMotion.hidesItem(entity, arm)) return ItemStack.EMPTY;
        ItemStack pen = PenPoses.penIn(entity, arm);
        ItemStack shown = pen != null ? pen : stack;
        if (com.fimkov.witchsatelier.client.VaporBubble.hides(entity, arm, shown)) return ItemStack.EMPTY;
        return com.fimkov.witchsatelier.client.BookPoses.hides(entity, arm, shown) ? ItemStack.EMPTY : shown;
    }
}
