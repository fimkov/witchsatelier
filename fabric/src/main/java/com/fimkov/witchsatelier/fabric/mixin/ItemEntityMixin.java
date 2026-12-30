package com.fimkov.witchsatelier.fabric.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$tick(CallbackInfo ci) {
        ItemEntity me = (ItemEntity) (Object) this;
        if (me.getItem().getItem().onEntityItemUpdate(me.getItem(), me)) ci.cancel();
    }
}
