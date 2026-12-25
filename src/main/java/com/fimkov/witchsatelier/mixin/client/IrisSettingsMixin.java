package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.ShaderKeep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While Iris builds a pack for the far side of a Windowway, the chunks here are not thrown away for it. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings", remap = false)
public abstract class IrisSettingsMixin {
    @Inject(method = "isReloadRequired", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$notNow(CallbackInfoReturnable<Boolean> ci) {
        if (ShaderKeep.building()) ci.setReturnValue(false);
    }
}
