package com.fimkov.witchsatelier.fabric.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
    /** An opened window's wall has no shape with no one in it, on which the game fails: it makes no cracks. */
    @Inject(method = "crack", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$crack(BlockPos pos, Direction side, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockState(pos).is(com.fimkov.witchsatelier.registry.ModBlocks.WINDOWWAY_GAP.get()) && level.getBlockState(pos).getShape(level, pos).isEmpty()) ci.cancel();
    }
}
