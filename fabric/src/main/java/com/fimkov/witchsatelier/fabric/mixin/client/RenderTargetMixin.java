package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.extra.RenderTargetExtra;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RenderTarget.class)
abstract class RenderTargetMixin implements RenderTargetExtra {}
