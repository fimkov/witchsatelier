package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.windowway.ReachThrough;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The server's reach checks for breaking, placing, using and striking (and for keeping a menu open) also count reach
 * through an opened Windowway, near side and far side together: a witch's client picks things on a window's far side
 * and asks for them with the game's own packets (see {@link ReachThrough}).
 */
@Mixin(Player.class)
public abstract class PlayerReachMixin {
    @Inject(method = "canInteractWithBlock(Lnet/minecraft/core/BlockPos;D)Z", at = @At("RETURN"), cancellable = true)
    private void witchsatelier$blockThroughWindows(BlockPos pos, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !((Object) this instanceof ServerPlayer p)) return;
        if (ReachThrough.reaches(p, new AABB(pos), p.blockInteractionRange() + distance)) cir.setReturnValue(true);
    }

    @Inject(method = "canInteractWithEntity(Lnet/minecraft/world/phys/AABB;D)Z", at = @At("RETURN"), cancellable = true)
    private void witchsatelier$entityThroughWindows(AABB box, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !((Object) this instanceof ServerPlayer p)) return;
        if (ReachThrough.reaches(p, box, p.entityInteractionRange() + distance)) cir.setReturnValue(true);
    }
}
