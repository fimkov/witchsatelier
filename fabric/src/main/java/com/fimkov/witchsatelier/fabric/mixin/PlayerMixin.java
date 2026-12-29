package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.ItemTossEvent;
import com.fimkov.witchsatelier.platform.event.LivingDamageEvent;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    /** Told of here and not by Fabric's callback, which only knows of clicks that came from the player's own client. */
    @Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$interact(Entity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        Player me = (Player) (Object) this;
        if (me.isSpectator()) return;
        var e = FabricEvents.tell(new PlayerInteractEvent.EntityInteract(me, hand, target));
        if (e.isCanceled()) cir.setReturnValue(e.getCancellationResult());
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$attack(Entity target, CallbackInfo ci) {
        if (FabricEvents.tell(new AttackEntityEvent((Player) (Object) this, target)).isCanceled()) ci.cancel();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void witchsatelier$ticked(CallbackInfo ci) {
        FabricEvents.tell(new PlayerTickEvent.Post((Player) (Object) this));
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float witchsatelier$damage(float amount, DamageSource source) {
        return FabricEvents.tell(new LivingDamageEvent.Pre((Player) (Object) this, source, amount)).getNewDamage();
    }

    @Inject(method = "actuallyHurt", at = @At("TAIL"))
    private void witchsatelier$damaged(DamageSource source, float amount, CallbackInfo ci) {
        FabricEvents.tell(new LivingDamageEvent.Post((Player) (Object) this, source, amount));
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("RETURN"))
    private void witchsatelier$tossed(ItemStack stack, boolean named, CallbackInfoReturnable<ItemEntity> cir) {
        if (cir.getReturnValue() != null) FabricEvents.tell(new ItemTossEvent(cir.getReturnValue(), (Player) (Object) this));
    }
}
