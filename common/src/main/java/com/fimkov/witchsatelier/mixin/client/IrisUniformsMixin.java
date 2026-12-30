package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.LabyrinthAir;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Under a roof a shader pack knows no light from above: what falls into the labyrinth is told it as sight in the dark, which every pack has. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class IrisUniformsMixin {
    @Inject(method = "getNightVision", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void witchsatelier$paleLight(CallbackInfoReturnable<Float> ci) {
        float light = LabyrinthAir.packLight();
        if (light > ci.getReturnValueF()) ci.setReturnValue(light);
    }
}
