package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.DrawnBolts;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fire bolt seen in the Drawn style is its own drawing: no vanilla burning overlay round it. */
@Mixin(Entity.class)
public abstract class BoltFireMixin {
    @Inject(method = "displayFireAnimation", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$noFireOverlay(CallbackInfoReturnable<Boolean> cir) {
        if (DrawnBolts.drawnBolt((Entity) (Object) this)) cir.setReturnValue(false);
    }
}
