package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.fimkov.witchsatelier.client.fx.WaterDragonSky;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** The labyrinth's dragon and the one of water are drawn even where the ground under them is not. */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean witchsatelier$farSeen(LevelRenderer self, BlockPos pos, Operation<Boolean> original, @Local Entity entity) {
        return entity instanceof WaterDragonEntity || entity instanceof LabyrinthDragonEntity d && d.farSeen() || original.call(self, pos);
    }

    /** A Water Dragon's hole in the clouds is cut before they are drawn. */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"), require = 0)
    private void witchsatelier$openClouds(LevelRenderer self, PoseStack pose, Matrix4f view, Matrix4f projection, float partial, double x, double y, double z, Operation<Void> original) {
        WaterDragonSky.cut(view, projection, self.getCloudsTarget(), x, y, z);
        original.call(self, pose, view, projection, partial, x, y, z);
    }

    /** While the labyrinth comes down its pieces are drawn in the place of the city as it was. */
    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$falls(RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        if (LabyrinthFall.section(type, x, y, z, view, projection)) ci.cancel();
    }

    @Inject(method = "addRecentlyCompiledSection", at = @At("HEAD"))
    private void witchsatelier$tellMainView(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
        var main = WindowwayClient.mainGraphDuringPass();
        if (main != null) main.onSectionCompiled(section);
    }
}
