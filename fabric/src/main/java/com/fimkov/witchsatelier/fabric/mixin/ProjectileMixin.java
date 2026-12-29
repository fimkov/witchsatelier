package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ProjectileImpactEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Projectile.class)
abstract class ProjectileMixin {
    @WrapMethod(method = "hitTargetOrDeflectSelf")
    private ProjectileDeflection witchsatelier$hit(HitResult hit, Operation<ProjectileDeflection> game) {
        if (hit.getType() != HitResult.Type.MISS && FabricEvents.tell(new ProjectileImpactEvent((Projectile) (Object) this, hit)).isCanceled()) return ProjectileDeflection.NONE;
        return game.call(hit);
    }
}
