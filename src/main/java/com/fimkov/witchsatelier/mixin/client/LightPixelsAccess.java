package com.fimkov.witchsatelier.mixin.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What every light looks like just now, to have the same on her hands in another world. */
@Mixin(LightTexture.class)
public interface LightPixelsAccess {
    @Accessor("lightPixels")
    NativeImage witchsatelier$lightPixels();
}
