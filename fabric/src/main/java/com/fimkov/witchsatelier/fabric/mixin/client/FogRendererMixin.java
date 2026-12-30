package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void witchsatelier$color(Camera camera, float partial, ClientLevel level, int chunks, float boss, CallbackInfo ci) {
        var e = FabricEvents.tell(new ViewportEvent.ComputeFogColor(camera, partial, fogRed, fogGreen, fogBlue));
        fogRed = e.getRed();
        fogGreen = e.getGreen();
        fogBlue = e.getBlue();
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
    }

    /** What a listener changed counts only when it called the event off, as on NeoForge. */
    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void witchsatelier$fog(Camera camera, FogRenderer.FogMode mode, float far, boolean thick, float partial, CallbackInfo ci) {
        var e = FabricEvents.tell(new ViewportEvent.RenderFog(camera, partial, mode, camera.getFluidInCamera(), RenderSystem.getShaderFogShape(), RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd()));
        if (!e.isCanceled()) return;
        RenderSystem.setShaderFogStart(e.getNearPlaneDistance());
        RenderSystem.setShaderFogEnd(e.getFarPlaneDistance());
        RenderSystem.setShaderFogShape(e.getFogShape());
    }
}
