package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    /** Turned in the world, where the game would take another place of the hotbar. */
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"), cancellable = true)
    private void witchsatelier$scroll(long window, double x, double y, CallbackInfo ci) {
        var o = Minecraft.getInstance().options;
        double k = o.mouseWheelSensitivity().get();
        boolean whole = o.discreteMouseScroll().get();
        if (FabricEvents.tell(new InputEvent.MouseScrollingEvent((whole ? Math.signum(x) : x) * k, (whole ? Math.signum(y) : y) * k)).isCanceled()) ci.cancel();
    }
}
