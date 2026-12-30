package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.RenderPlayerEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    @WrapMethod(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void witchsatelier$render(AbstractClientPlayer entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> game) {
        PlayerRenderer me = (PlayerRenderer) (Object) this;
        if (FabricEvents.tell(new RenderPlayerEvent.Pre(entity, me, partial, pose, buffers, light)).isCanceled()) return;
        game.call(entity, yaw, partial, pose, buffers, light);
        FabricEvents.tell(new RenderPlayerEvent.Post(entity, me, partial, pose, buffers, light));
    }

    @Inject(method = "getArmPose", at = @At("HEAD"), cancellable = true)
    private static void witchsatelier$pose(AbstractClientPlayer player, InteractionHand hand, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        ItemStack stack = player.getItemInHand(hand);
        var look = com.fimkov.witchsatelier.fabric.ItemLooks.of(stack);
        HumanoidModel.ArmPose pose = look == null ? null : look.getArmPose(player, hand, stack);
        if (pose != null) cir.setReturnValue(pose);
    }
}
