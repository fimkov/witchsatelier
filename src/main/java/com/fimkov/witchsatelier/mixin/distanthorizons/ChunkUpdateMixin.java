package com.fimkov.witchsatelier.mixin.distanthorizons;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What is never drawn need not be kept either: Distant Horizons would otherwise build and save its far view of every labyrinth, on servers too. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.api.internal.SharedApi", remap = false)
public abstract class ChunkUpdateMixin {
    @Inject(method = "applyChunkUpdate", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$notOfTheLabyrinth(@Coerce Object chunk, @Coerce Object level, boolean neighbours, CallbackInfo ci) {
        if (level != null && level.toString().contains("witchsatelier:labyrinth")) ci.cancel();
    }
}
