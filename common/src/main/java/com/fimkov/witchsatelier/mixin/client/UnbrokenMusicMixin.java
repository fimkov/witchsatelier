package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.MistClient;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** And the music, if any is playing, plays on. */
@Mixin(ClientPacketListener.class)
public abstract class UnbrokenMusicMixin {
    @WrapWithCondition(method = "handleRespawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/MusicManager;stopPlaying()V"))
    private boolean witchsatelier$goesOn(MusicManager music) {
        return !MistClient.crossing();
    }
}
