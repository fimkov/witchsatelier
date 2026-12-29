package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Whoever dies in a labyrinth comes to again inside it. Asked before the game looks for her bed: an event after it would come too
 * late, when a respawn anchor has already given a charge and a missing bed has been told of and forgotten.
 */
@Mixin(ServerPlayer.class)
public abstract class LabyrinthWakeMixin {
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$inTheLabyrinth(boolean keepInventory, DimensionTransition.PostDimensionTransition post, CallbackInfoReturnable<DimensionTransition> cir) {
        ServerPlayer me = (ServerPlayer) (Object) this;
        if (keepInventory || !me.isDeadOrDying()) return;
        DimensionTransition to = LabyrinthLives.wakes(me);
        if (to != null) cir.setReturnValue(to);
    }
}
