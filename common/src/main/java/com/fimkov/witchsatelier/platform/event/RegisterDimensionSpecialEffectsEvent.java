package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;

@FunctionalInterface
public interface RegisterDimensionSpecialEffectsEvent {
    void register(ResourceLocation id, DimensionSpecialEffects effects);
}
