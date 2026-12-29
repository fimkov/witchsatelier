package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
abstract class CameraRotationMixin {
    @WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0))
    private void witchsatelier$angles(Camera me, float yaw, float pitch, Operation<Void> game, @Local(argsOnly = true) float partial) {
        var e = FabricEvents.tell(new ViewportEvent.ComputeCameraAngles(me, partial, yaw, pitch, 0));
        com.fimkov.witchsatelier.fabric.CameraRoll.degrees = e.getRoll();
        game.call(me, e.getYaw(), e.getPitch());
    }
}
