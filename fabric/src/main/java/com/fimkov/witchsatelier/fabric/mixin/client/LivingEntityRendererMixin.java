package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.RenderLivingEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void witchsatelier$render(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> game) {
        LivingEntityRenderer<?, ?> me = (LivingEntityRenderer<?, ?>) (Object) this;
        if (FabricEvents.tell(new RenderLivingEvent.Pre(entity, me, partial, pose, buffers, light)).isCanceled()) return;
        game.call(entity, yaw, partial, pose, buffers, light);
        FabricEvents.tell(new RenderLivingEvent.Post(entity, me, partial, pose, buffers, light));
    }
}
