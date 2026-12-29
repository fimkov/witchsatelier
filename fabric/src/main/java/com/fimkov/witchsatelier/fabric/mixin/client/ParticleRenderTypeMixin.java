package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.extra.ParticleRenderTypeExtra;
import net.minecraft.client.particle.ParticleRenderType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ParticleRenderType.class)
interface ParticleRenderTypeMixin extends ParticleRenderTypeExtra {}
