package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.DSL;
import com.mojang.datafixers.types.Type;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game looks for how older versions kept a creature and writes an error for each it has never heard of. */
@Mixin(EntityType.Builder.class)
abstract class EntityTypeBuilderMixin {
    @WrapOperation(method = "build", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;fetchChoiceType(Lcom/mojang/datafixers/DSL$TypeReference;Ljava/lang/String;)Lcom/mojang/datafixers/types/Type;"))
    private Type<?> witchsatelier$noFixer(DSL.TypeReference kind, String name, Operation<Type<?>> game) {
        return name != null && name.startsWith(WitchsAtelier.MODID + ":") ? null : game.call(kind, name);
    }
}
