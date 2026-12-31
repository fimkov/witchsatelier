package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.NothingFar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Distant Horizons is left out of the labyrinth, and a shader pack is to know it (see {@link NothingFar}). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.compat.dh.DHCompat", remap = false)
public abstract class IrisFarDepthMixin {
    @Inject(method = {"getDepthTex", "getDepthTexNoTranslucent"}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$nothingFar(CallbackInfoReturnable<Integer> ci) {
        int nothing = NothingFar.depth();
        if (nothing != 0) ci.setReturnValue(nothing);
    }
}
