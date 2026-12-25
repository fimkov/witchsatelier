package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.ShaderKeep;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Going through a Windowway, Iris keeps what it built for the dimension left behind (see {@link ShaderKeep}). */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.PipelineManager", remap = false)
public abstract class IrisPipelineMixin {
    @Inject(method = "destroyPipeline", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void witchsatelier$keep(CallbackInfo ci) {
        if (ShaderKeep.keep(this)) ci.cancel();
    }

    @Inject(method = "preparePipeline", at = @At("RETURN"), require = 0, remap = false)
    private void witchsatelier$prepared(@Coerce Object dimension, CallbackInfoReturnable<?> ci) {
        ShaderKeep.prepared(dimension);
    }
}
