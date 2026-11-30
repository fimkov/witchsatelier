package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The crosshair stops at an opened windowway: what lies behind its wall on the near side cannot be picked. */
@Mixin(GameRenderer.class)
public abstract class GameRendererPickMixin {
    @Shadow @Final Minecraft minecraft;

    @Inject(method = "pick(F)V", at = @At("TAIL"))
    private void witchsatelier$stopAtWindows(float partialTick, CallbackInfo ci) {
        Entity camera = minecraft.getCameraEntity();
        HitResult hit = minecraft.hitResult;
        if (camera == null || hit == null) return;
        HitResult stopped = WindowwayClient.stopAtWindows(camera.getEyePosition(partialTick), hit);
        if (stopped != hit) {
            minecraft.hitResult = stopped;
            minecraft.crosshairPickEntity = null;
        }
    }
}
