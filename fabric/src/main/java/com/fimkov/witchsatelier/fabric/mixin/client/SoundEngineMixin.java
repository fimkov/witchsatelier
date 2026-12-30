package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.PlaySoundEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @WrapMethod(method = "play")
    private void witchsatelier$play(SoundInstance sound, Operation<Void> game) {
        SoundInstance now = FabricEvents.tell(new PlaySoundEvent(sound)).getSound();
        if (now != null) game.call(now);
    }
}
