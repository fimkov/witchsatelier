package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Before a chunk is made the game looks through a thousand stored ones about it for land of older versions to blend it with, and
 * that reading waits for all the saving there is: many seconds on a busy disk, while somebody runs towards it in the mist. There
 * was no labyrinth in older versions.
 */
@Mixin(WorldGenRegion.class)
public abstract class NothingOldMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "isOldChunkAround", at = @At("HEAD"), cancellable = true, require = 0)
    private void witchsatelier$nothingOld(CallbackInfoReturnable<Boolean> cir) {
        if (level.dimension() == LabyrinthDragonEntity.LABYRINTH) cir.setReturnValue(false);
    }
}
