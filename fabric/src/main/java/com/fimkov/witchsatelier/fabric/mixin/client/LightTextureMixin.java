package com.fimkov.witchsatelier.fabric.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    @Shadow @Final private Minecraft minecraft;

    /** Before the night vision is laid over it, as NeoForge asks. */
    @ModifyVariable(method = "updateLightTexture", at = @At(value = "LOAD", ordinal = 0), index = 8)
    private float witchsatelier$light(float nightVision, float partialTick, @Local(index = 3) float skyDarken, @Local(index = 16) float redFlicker, @Local(index = 15) float skyLight,
                                      @Local(index = 14) int block, @Local(index = 13) int sky, @Local(index = 12) Vector3f out) {
        minecraft.level.effects().adjustLightmapColors(minecraft.level, partialTick, skyDarken, redFlicker, skyLight, block, sky, out);
        return nightVision;
    }
}
