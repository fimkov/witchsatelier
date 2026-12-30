package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.ShaderKeep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A shader pack that does not know the labyrinth would give it the open sky of the overworld (see {@link ShaderKeep#roofed}). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
public abstract class IrisDimensionMixin {
    @Inject(method = "getCurrentDimension", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void witchsatelier$roofed(CallbackInfoReturnable<Object> ci) {
        Object as = ShaderKeep.roofed(ci.getReturnValue());
        if (as != null) ci.setReturnValue(as);
    }
}
