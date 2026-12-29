package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyboardHandler.class)
abstract class ScreenTypedMixin {
    /** A letter no part of the screen took. */
    @WrapOperation(method = {"method_1458", "method_1473"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/events/GuiEventListener;charTyped(CI)Z"))
    private static boolean witchsatelier$typed(net.minecraft.client.gui.components.events.GuiEventListener screen, char c, int modifiers, Operation<Boolean> game) {
        boolean took = game.call(screen, c, modifiers);
        if (!took && screen instanceof Screen s) FabricEvents.tell(new ScreenEvent.Typed(s));
        return took;
    }
}
