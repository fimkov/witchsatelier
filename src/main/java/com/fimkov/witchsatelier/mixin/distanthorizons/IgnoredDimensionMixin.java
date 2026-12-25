package com.fimkov.witchsatelier.mixin.distanthorizons;

import com.fimkov.witchsatelier.WitchsAtelier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The labyrinth is no place for Distant Horizons: it would show the next city through the rock and draw the dragon half see-through.
 * It counts as one of the dimensions the player told it to leave alone; their own list is not touched.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.config.eventHandlers.IgnoredDimensionCsvHandler", remap = false)
public abstract class IgnoredDimensionMixin {
    @Unique private static boolean witchsatelier$told;

    @Inject(method = "dimensionNameShouldBeIgnored", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$notInTheLabyrinth(String name, CallbackInfoReturnable<Boolean> cir) {
        if (name == null || !name.contains("witchsatelier:labyrinth")) return;
        if (!witchsatelier$told) WitchsAtelier.LOGGER.info("Distant Horizons is left out of the labyrinth");
        witchsatelier$told = true;
        cir.setReturnValue(true);
    }
}
