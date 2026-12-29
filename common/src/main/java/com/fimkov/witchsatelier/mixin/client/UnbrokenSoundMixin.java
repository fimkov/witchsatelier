package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.MistClient;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Another world cuts off every sound at once; running on in the mist into one, she would hear it. */
@Mixin(Minecraft.class)
public abstract class UnbrokenSoundMixin {
    @WrapWithCondition(method = "updateScreenAndTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundManager;stop()V"))
    private boolean witchsatelier$goesOn(SoundManager sounds) {
        return !MistClient.crossing();
    }
}
