package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.FarHandsClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The attack and use keys at a block on a window's far side that this client has only as a snapshot: the game sees a
 * miss at the disc there, and {@link FarHandsClient} breaks and uses the far block instead.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftFarHandsMixin {
    @Shadow protected int missTime;
    @Shadow private int rightClickDelay;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$attackFar(CallbackInfoReturnable<Boolean> cir) {
        if (missTime <= 0 && FarHandsClient.attack((Minecraft) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$keepAttackingFar(boolean leftClick, CallbackInfo ci) {
        if (!FarHandsClient.aiming() && !FarHandsClient.breaking()) return;
        if (!leftClick) missTime = 0;
        if (missTime > 0) return;
        if (FarHandsClient.keepAttacking((Minecraft) (Object) this, leftClick)) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$useFar(CallbackInfo ci) {
        if (!FarHandsClient.aiming()) return;
        rightClickDelay = 4;
        if (FarHandsClient.use((Minecraft) (Object) this)) ci.cancel();
    }
}
