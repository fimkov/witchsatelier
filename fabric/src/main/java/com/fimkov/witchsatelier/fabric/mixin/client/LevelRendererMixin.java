package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.hook.Stages;
import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.RenderHighlightEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells of each part of the world as it has been drawn, where NeoForge would. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Shadow private ClientLevel level;
    @Shadow private int ticks;


    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V", shift = At.Shift.AFTER))
    private void witchsatelier$sky(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_SKY, modelView, projection, delta, camera);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=blockentities"))
    private void witchsatelier$entities(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_ENTITIES, modelView, projection, delta, camera);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=destroyProgress"))
    private void witchsatelier$blockEntities(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES, modelView, projection, delta, camera);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleEngine;render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;F)V", shift = At.Shift.AFTER))
    private void witchsatelier$particles(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_PARTICLES, modelView, projection, delta, camera);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/LightTexture;FDDD)V", shift = At.Shift.AFTER))
    private void witchsatelier$weather(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_WEATHER, modelView, projection, delta, camera);
    }

    @Inject(method = "renderSectionLayer", at = @At("TAIL"))
    private void witchsatelier$layer(RenderType type, double x, double y, double z, Matrix4f modelView, Matrix4f projection, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (type == RenderType.translucent()) Stages.tell(RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS, modelView, projection, mc.getTimer(), mc.gameRenderer.getMainCamera());
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void witchsatelier$highlight(LevelRenderer me, PoseStack pose, VertexConsumer out, Entity eye, double x, double y, double z, BlockPos pos, BlockState state, Operation<Void> game) {
        if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit && FabricEvents.tell(new RenderHighlightEvent.Block(hit)).isCanceled()) return;
        game.call(me, pose, out, eye, x, y, z, pos, state);
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$rain(LightTexture light, float partial, double x, double y, double z, CallbackInfo ci) {
        if (level.effects().renderSnowAndRain(level, ticks, partial, light, x, y, z)) ci.cancel();
    }

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$splash(Camera camera, CallbackInfo ci) {
        if (level.effects().tickRain(level, ticks, camera)) ci.cancel();
    }
}
