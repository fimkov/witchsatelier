package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.windowway.ReachThrough;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A blow struck through an opened Windowway comes from where the striker stands as seen through the pair, her place
 * carried out of the far window: the one struck is knocked back away from there (and a shield is raised against it
 * there), not toward or away from her place in the world (see {@link ReachThrough#carried}).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityBlowMixin {
    @WrapOperation(method = {"hurt", "isDamageSourceBlocked"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/DamageSource;getSourcePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 witchsatelier$blowThroughWindows(DamageSource source, Operation<Vec3> op) {
        return ReachThrough.carried(source.getEntity(), op.call(source));
    }
}
