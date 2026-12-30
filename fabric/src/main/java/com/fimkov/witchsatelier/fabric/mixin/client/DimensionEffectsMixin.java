package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.extra.DimensionEffectsExtra;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(DimensionSpecialEffects.class)
abstract class DimensionEffectsMixin implements DimensionEffectsExtra {}
