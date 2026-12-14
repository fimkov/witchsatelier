package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The state a composite render type was built from, so a faded copy can be drawn with the same texture. */
@Mixin(targets = "net.minecraft.client.renderer.RenderType$CompositeRenderType")
public interface RenderTypeStateAccess {
    @Invoker("state")
    RenderType.CompositeState witchsatelier$state();
}
