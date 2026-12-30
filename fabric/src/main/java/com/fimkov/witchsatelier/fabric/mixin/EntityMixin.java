package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.hook.Drops;
import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.fabric.extra.EntityExtra;
import com.fimkov.witchsatelier.platform.event.EntityTickEvent;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin implements EntityExtra {
    @Unique private static final String SAVED = "WitchsAtelierData";
    @Shadow public Optional<BlockPos> mainSupportingBlockPos;
    @Unique private CompoundTag witchsatelier$data;

    @Shadow public abstract Level level();

    @Shadow public abstract BlockPos getOnPosLegacy();

    @Override
    public CompoundTag getPersistentData() {
        if (witchsatelier$data == null) witchsatelier$data = new CompoundTag();
        return witchsatelier$data;
    }

    @Inject(method = "saveWithoutId", at = @At("HEAD"))
    private void witchsatelier$save(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (witchsatelier$data != null && !witchsatelier$data.isEmpty()) tag.put(SAVED, witchsatelier$data.copy());
    }

    @Inject(method = "load", at = @At("HEAD"))
    private void witchsatelier$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains(SAVED, Tag.TAG_COMPOUND)) witchsatelier$data = tag.getCompound(SAVED).copy();
    }

    @WrapOperation(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void witchsatelier$tick(Entity entity, Operation<Void> game) {
        if (FabricEvents.tell(new EntityTickEvent.Pre(entity)).isCanceled()) return;
        game.call(entity);
        FabricEvents.tell(new EntityTickEvent.Post(entity));
    }

    @Inject(method = "spawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$run(CallbackInfo ci) {
        BlockPos under = getOnPosLegacy();
        var state = level().getBlockState(under);
        if (state.getBlock().addRunningEffects(state, level(), under, (Entity) (Object) this)) ci.cancel();
    }

    @ModifyReturnValue(method = "getOnPos(F)Lnet/minecraft/core/BlockPos;", at = @At("RETURN"))
    private BlockPos witchsatelier$heldUp(BlockPos on, float below) {
        if (below <= 1e-5f || below > 0.5f || mainSupportingBlockPos.isEmpty()) return on;
        BlockPos held = mainSupportingBlockPos.get();
        var state = level().getBlockState(held);
        return state.getBlock().collisionExtendsVertically(state, level(), held, (Entity) (Object) this) ? held : on;
    }

    @WrapOperation(method = "spawnAtLocation(Lnet/minecraft/world/item/ItemStack;F)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean witchsatelier$drop(Level level, Entity item, Operation<Boolean> game) {
        return Drops.hold(this, item) || game.call(level, item);
    }
}
