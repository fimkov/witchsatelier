package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.LivingChangeTargetEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Mob.class)
abstract class MobMixin {
    @WrapMethod(method = "setTarget")
    private void witchsatelier$target(@Nullable LivingEntity target, Operation<Void> game) {
        if (!FabricEvents.tell(new LivingChangeTargetEvent((Mob) (Object) this, target)).isCanceled()) game.call(target);
    }
}
