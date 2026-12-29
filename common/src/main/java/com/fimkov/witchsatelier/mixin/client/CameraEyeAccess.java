package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Camera.class)
public interface CameraEyeAccess {
    @Accessor("eyeHeight")
    float witchsatelier$eyeHeight();

    @Accessor("eyeHeight")
    void witchsatelier$eyeHeight(float to);

    @Accessor("eyeHeightOld")
    float witchsatelier$eyeHeightOld();

    @Accessor("eyeHeightOld")
    void witchsatelier$eyeHeightOld(float to);
}
