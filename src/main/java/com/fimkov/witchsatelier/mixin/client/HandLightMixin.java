package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Stepping through a Windowway, the light on her hands goes over into the new place's. */
@Mixin(ItemInHandRenderer.class)
public abstract class HandLightMixin {
    @ModifyVariable(method = "renderHandsWithItems", at = @At("HEAD"), argsOnly = true)
    private int witchsatelier$handLight(int light) {
        return WindowwayClient.handLight(light);
    }
}
