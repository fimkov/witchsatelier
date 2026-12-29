package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chests and the like of a labyrinth that comes down are gone with the houses they stood in. */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityFallMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$falls(BlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        if (LabyrinthFall.hides()) ci.cancel();
    }
}
