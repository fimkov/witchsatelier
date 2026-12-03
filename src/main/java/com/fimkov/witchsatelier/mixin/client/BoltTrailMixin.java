package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.DrawnBolts;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fire bolt seen in the Drawn style trails ink flame tongues, streaks and smoke curls instead of vanilla smoke. */
@Mixin(AbstractHurtingProjectile.class)
public abstract class BoltTrailMixin {
    @Inject(method = "getTrailParticle", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$drawnTrail(CallbackInfoReturnable<ParticleOptions> cir) {
        if (DrawnBolts.trail((AbstractHurtingProjectile) (Object) this)) cir.setReturnValue(null);
    }
}
