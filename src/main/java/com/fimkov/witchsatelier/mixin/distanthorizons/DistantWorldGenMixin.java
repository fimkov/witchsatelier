package com.fimkov.witchsatelier.mixin.distanthorizons;

import com.fimkov.witchsatelier.WitchsAtelier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nor does Distant Horizons generate the rock round a labyrinth, some thousands of chunks of it, for a view that is never drawn. */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.core.level.AbstractDhServerLevel", "com.seibel.distanthorizons.core.level.DhServerLevel"}, remap = false)
public abstract class DistantWorldGenMixin {
    @Unique private Boolean witchsatelier$labyrinth;

    @Inject(method = "shouldDoWorldGen", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$notInTheLabyrinth(CallbackInfoReturnable<Boolean> cir) {
        if (witchsatelier$labyrinth == null) {
            witchsatelier$labyrinth = toString().contains("witchsatelier:labyrinth");
            if (witchsatelier$labyrinth) WitchsAtelier.LOGGER.info("Distant Horizons generates nothing in the labyrinth");
        }
        if (witchsatelier$labyrinth) cir.setReturnValue(false);
    }
}
