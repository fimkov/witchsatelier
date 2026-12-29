package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererBlurAccess {
    @Accessor("blurEffect")
    PostChain witchsatelier$blurEffect();
}
