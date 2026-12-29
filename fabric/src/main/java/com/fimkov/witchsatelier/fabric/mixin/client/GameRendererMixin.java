package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.hook.Stages;
import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void witchsatelier$level(LevelRenderer renderer, DeltaTracker delta, boolean outline, Camera camera, GameRenderer me, LightTexture light, Matrix4f modelView, Matrix4f projection, Operation<Void> game) {
        game.call(renderer, delta, outline, camera, me, light, modelView, projection);
        Stages.tell(RenderLevelStageEvent.Stage.AFTER_LEVEL, modelView, projection, delta, camera);
    }

    /** The roll a listener asked for goes in before the camera's own turn. */
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;"))
    private Matrix4f witchsatelier$roll(Matrix4f view) {
        float roll = com.fimkov.witchsatelier.fabric.CameraRoll.degrees;
        return roll == 0 ? view : new Matrix4f().rotationZ((float) Math.toRadians(roll)).mul(view);
    }

    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private double witchsatelier$fov(double fov, Camera camera, float partial, boolean settings) {
        return FabricEvents.tell(new ViewportEvent.ComputeFov(camera, partial, fov)).getFOV();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;renderWithTooltip(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void witchsatelier$screen(Screen screen, GuiGraphics g, int x, int y, float partial, Operation<Void> game) {
        if (!FabricEvents.tell(new ScreenEvent.Rendering(screen)).isCanceled()) game.call(screen, g, x, y, partial);
    }
}
