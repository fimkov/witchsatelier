package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.hook.Drops;
import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.LivingDamageEvent;
import com.fimkov.witchsatelier.platform.event.LivingDeathEvent;
import com.fimkov.witchsatelier.platform.event.LivingEntityUseItemEvent;
import com.fimkov.witchsatelier.platform.event.LivingExperienceDropEvent;
import com.fimkov.witchsatelier.platform.event.LivingFallEvent;
import com.fimkov.witchsatelier.platform.event.LivingHealEvent;
import com.fimkov.witchsatelier.platform.event.LivingIncomingDamageEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What befalls a living entity: blows, falls, healing, death, what it uses. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z", ordinal = 0), cancellable = true)
    private void witchsatelier$incoming(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (FabricEvents.tell(new LivingIncomingDamageEvent((LivingEntity) (Object) this, source, amount)).isCanceled()) cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float witchsatelier$damage(float amount, DamageSource source) {
        return FabricEvents.tell(new LivingDamageEvent.Pre((LivingEntity) (Object) this, source, amount)).getNewDamage();
    }

    @Inject(method = "actuallyHurt", at = @At("TAIL"))
    private void witchsatelier$damaged(DamageSource source, float amount, CallbackInfo ci) {
        FabricEvents.tell(new LivingDamageEvent.Post((LivingEntity) (Object) this, source, amount));
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$die(DamageSource source, CallbackInfo ci) {
        if (FabricEvents.tell(new LivingDeathEvent((LivingEntity) (Object) this, source)).isCanceled()) ci.cancel();
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int witchsatelier$experience(int amount) {
        var e = FabricEvents.tell(new LivingExperienceDropEvent((LivingEntity) (Object) this, amount));
        return e.isCanceled() ? 0 : e.getDroppedExperience();
    }

    @WrapMethod(method = "causeFallDamage")
    private boolean witchsatelier$fall(float distance, float multiplier, DamageSource source, Operation<Boolean> game) {
        var e = FabricEvents.tell(new LivingFallEvent((LivingEntity) (Object) this, distance));
        return !e.isCanceled() && game.call(e.getDistance(), multiplier, source);
    }

    @WrapMethod(method = "heal")
    private void witchsatelier$heal(float amount, Operation<Void> game) {
        if (!FabricEvents.tell(new LivingHealEvent((LivingEntity) (Object) this, amount)).isCanceled()) game.call(amount);
    }

    @WrapMethod(method = "startUsingItem")
    private void witchsatelier$use(InteractionHand hand, Operation<Void> game) {
        LivingEntity me = (LivingEntity) (Object) this;
        ItemStack stack = me.getItemInHand(hand);
        if (!stack.isEmpty() && !me.isUsingItem() && FabricEvents.tell(new LivingEntityUseItemEvent.Start(me, stack)).isCanceled()) return;
        game.call(hand);
    }

    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack witchsatelier$used(ItemStack stack, Level level, LivingEntity who, Operation<ItemStack> game) {
        ItemStack was = stack.copy(), now = game.call(stack, level, who);
        FabricEvents.tell(new LivingEntityUseItemEvent.Finish(who, was));
        return now;
    }

    @WrapMethod(method = "dropAllDeathLoot")
    private void witchsatelier$drops(ServerLevel level, DamageSource source, Operation<Void> game) {
        Drops.of((LivingEntity) (Object) this, source, () -> game.call(level, source));
    }

    @WrapOperation(method = "checkFallDamage", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int witchsatelier$land(ServerLevel level, ParticleOptions dust, double x, double y, double z, int count, double dx, double dy, double dz, double speed, Operation<Integer> game,
                                   double fallen, boolean onGround, BlockState state, BlockPos pos) {
        return state.getBlock().addLandingEffects(state, level, pos, state, (LivingEntity) (Object) this, count) ? 0 : game.call(level, dust, x, y, z, count, dx, dy, dz, speed);
    }
}
