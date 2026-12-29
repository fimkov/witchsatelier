package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow public LocalPlayer player;
    @Shadow @Final private DeltaTracker.Timer timer;
    @Shadow public Screen screen;

    @Inject(method = "startAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/HitResult;getType()Lnet/minecraft/world/phys/HitResult$Type;", ordinal = 0), cancellable = true)
    private void witchsatelier$attack(CallbackInfoReturnable<Boolean> cir) {
        var e = FabricEvents.tell(new InputEvent.InteractionKeyMappingTriggered(true, false, false, InteractionHand.MAIN_HAND, true));
        if (!e.isCanceled()) return;
        if (e.shouldSwingHand()) player.swing(InteractionHand.MAIN_HAND);
        cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/BlockHitResult;getDirection()Lnet/minecraft/core/Direction;"), cancellable = true)
    private void witchsatelier$mine(boolean held, CallbackInfo ci) {
        var e = FabricEvents.tell(new InputEvent.InteractionKeyMappingTriggered(true, false, false, InteractionHand.MAIN_HAND, true));
        if (!e.isCanceled()) return;
        if (e.shouldSwingHand()) player.swing(InteractionHand.MAIN_HAND);
        ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"), cancellable = true)
    private void witchsatelier$use(CallbackInfo ci, @Local InteractionHand hand) {
        var e = FabricEvents.tell(new InputEvent.InteractionKeyMappingTriggered(false, true, false, hand, true));
        if (!e.isCanceled()) return;
        if (e.shouldSwingHand()) player.swing(hand);
        ci.cancel();
    }

    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$pick(CallbackInfo ci) {
        HitResult hit = ((Minecraft) (Object) this).hitResult;
        if (hit != null && hit.getType() != HitResult.Type.MISS
                && FabricEvents.tell(new InputEvent.InteractionKeyMappingTriggered(false, false, true, InteractionHand.MAIN_HAND, true)).isCanceled()) ci.cancel();
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
    private void witchsatelier$frame(GameRenderer renderer, DeltaTracker delta, boolean level, Operation<Void> game) {
        FabricEvents.tell(new RenderFrameEvent.Pre(delta));
        game.call(renderer, delta, level);
        FabricEvents.tell(new RenderFrameEvent.Post(delta));
    }

    @WrapMethod(method = "setScreen")
    private void witchsatelier$open(@Nullable Screen next, Operation<Void> game) {
        if (next != null) {
            var e = FabricEvents.tell(new ScreenEvent.Opening(screen, next));
            if (e.isCanceled()) return;
            next = e.getNewScreen();
        }
        game.call(next);
    }
}
