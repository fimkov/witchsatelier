package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.fabric.hook.Drops;
import com.fimkov.witchsatelier.platform.event.ItemTossEvent;
import com.fimkov.witchsatelier.platform.event.LivingDeathEvent;
import com.fimkov.witchsatelier.platform.event.PlayerSetSpawnEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    /** Hers does not go through the game's {@code LivingEntity.die}. */
    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$die(DamageSource source, CallbackInfo ci) {
        if (FabricEvents.tell(new LivingDeathEvent((ServerPlayer) (Object) this, source)).isCanceled()) ci.cancel();
    }

    @ModifyExpressionValue(method = "drop(Z)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private ItemEntity witchsatelier$tossed(ItemEntity item) {
        if (item != null) FabricEvents.tell(new ItemTossEvent(item, (ServerPlayer) (Object) this));
        return item;
    }

    @WrapMethod(method = "setRespawnPosition")
    private void witchsatelier$spawn(ResourceKey<Level> level, BlockPos pos, float angle, boolean forced, boolean said, Operation<Void> game) {
        if (!FabricEvents.tell(new PlayerSetSpawnEvent((ServerPlayer) (Object) this, level, pos, forced)).isCanceled()) game.call(level, pos, angle, forced, said);
    }

    /** What she drops as she dies is held back until the mod has had its say. */
    @WrapOperation(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean witchsatelier$drop(Level level, Entity item, Operation<Boolean> game) {
        return Drops.hold(this, item) || game.call(level, item);
    }
}
