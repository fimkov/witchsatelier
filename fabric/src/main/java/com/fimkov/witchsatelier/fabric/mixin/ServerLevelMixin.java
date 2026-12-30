package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.hook.DragonBoxes;
import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.EntityTickEvent;
import com.fimkov.witchsatelier.platform.event.PlayLevelSoundEvent;
import com.fimkov.witchsatelier.platform.event.VanillaGameEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void witchsatelier$tick(Entity entity, Operation<Void> game) {
        if (FabricEvents.tell(new EntityTickEvent.Pre(entity)).isCanceled()) return;
        game.call(entity);
        FabricEvents.tell(new EntityTickEvent.Post(entity));
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$soundAt(@Nullable Player but, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
        if (FabricEvents.tell(new PlayLevelSoundEvent.AtPosition((Level) (Object) this, new Vec3(x, y, z), sound, source, volume, pitch)).isCanceled()) ci.cancel();
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$soundOf(@Nullable Player but, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
        if (FabricEvents.tell(new PlayLevelSoundEvent.AtEntity((Level) (Object) this, entity, sound, source, volume, pitch)).isCanceled()) ci.cancel();
    }

    @Inject(method = "gameEvent", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$gameEvent(Holder<GameEvent> event, Vec3 pos, GameEvent.Context context, CallbackInfo ci) {
        if (FabricEvents.tell(new VanillaGameEvent((ServerLevel) (Object) this, event, pos, context)).isCanceled()) ci.cancel();
    }

    /** A box of a bigger entity, struck by its number. */
    @ModifyReturnValue(method = "getEntityOrPart", at = @At("RETURN"))
    private @Nullable Entity witchsatelier$part(@Nullable Entity found, int id) {
        return found != null ? found : DragonBoxes.byId(((ServerLevel) (Object) this).getEntities(com.fimkov.witchsatelier.registry.ModEntities.LABYRINTH_DRAGON.get(), d -> true), id);
    }
}
