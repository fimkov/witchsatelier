package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.MistClient;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In the thick of the mist the world is heard from far away. */
@Mixin(SoundEngine.class)
public abstract class MuffledMixin {
    @ModifyReturnValue(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", at = @At("RETURN"))
    private float witchsatelier$muffled(float volume, float asked, SoundSource source) {
        return volume * MistClient.heard(source);
    }
}
