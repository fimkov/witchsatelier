package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Under a cloak of cloth nobody wears the cape of their skin too: it would stick out through it. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$under(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing, float amount, float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        if (p.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof WitchAttireItem) ci.cancel();
    }
}
