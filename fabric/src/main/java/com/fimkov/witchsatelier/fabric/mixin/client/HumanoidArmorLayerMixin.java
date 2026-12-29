package com.fimkov.witchsatelier.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Worn models of the mod's own, posed as the body is and then moved. */
@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerMixin {
    @Unique private final float[] witchsatelier$motion = new float[6];

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"))
    private void witchsatelier$motion(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float swing, float swingAmount, float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        float[] m = witchsatelier$motion;
        m[0] = swing;
        m[1] = swingAmount;
        m[2] = partial;
        m[3] = age;
        m[4] = yaw;
        m[5] = pitch;
    }

    @ModifyVariable(method = "renderArmorPiece", at = @At("HEAD"), argsOnly = true)
    private HumanoidModel<?> witchsatelier$model(HumanoidModel<?> game, PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot) {
        ItemStack stack = entity.getItemBySlot(slot);
        var look = com.fimkov.witchsatelier.fabric.ItemLooks.of(stack);
        return look == null ? game : look.getHumanoidArmorModel(entity, stack, slot, game);
    }

    @WrapOperation(method = "renderArmorPiece", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ArmorMaterial$Layer;texture(Z)Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation witchsatelier$texture(ArmorMaterial.Layer layer, boolean inner, Operation<ResourceLocation> game, PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot) {
        ItemStack stack = entity.getItemBySlot(slot);
        ResourceLocation own = stack.getItem().getArmorTexture(stack, entity, slot, layer, inner);
        return own != null ? own : game.call(layer, inner);
    }

    @Inject(method = "renderArmorPiece", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;setPartVisibility(Lnet/minecraft/client/model/HumanoidModel;Lnet/minecraft/world/entity/EquipmentSlot;)V", shift = At.Shift.AFTER))
    private void witchsatelier$move(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
        ItemStack stack = entity.getItemBySlot(slot);
        var look = com.fimkov.witchsatelier.fabric.ItemLooks.of(stack);
        float[] m = witchsatelier$motion;
        if (look != null) look.setupModelAnimations(entity, stack, slot, model, m[0], m[1], m[2], m[3], m[4], m[5]);
    }
}
