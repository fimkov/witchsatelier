package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No weather in the labyrinth: it lies under rock. Its light comes through the vault as skylight, and a level with skylight takes
 * part in the overworld's rain and thunder, which would darken the haze for people and the rooms for the dragon's eyes.
 */
@Mixin(ServerLevel.class)
public abstract class LabyrinthWeatherMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$noWeatherUnderRock(CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (level.dimension() != LabyrinthDragonEntity.LABYRINTH) return;
        // a level opened while it rains begins with rain
        level.setRainLevel(0);
        level.setThunderLevel(0);
        ci.cancel();
    }
}
