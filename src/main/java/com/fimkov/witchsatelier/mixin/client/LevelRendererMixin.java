package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    /** The labyrinth's dragon is drawn even where the ground under it is not. */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean witchsatelier$farSeen(LevelRenderer self, BlockPos pos, Operation<Boolean> original, @Local Entity entity) {
        return entity instanceof LabyrinthDragonEntity d && d.farSeen() || original.call(self, pos);
    }

    @Inject(method = "addRecentlyCompiledSection", at = @At("HEAD"))
    private void witchsatelier$tellMainView(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
        var main = WindowwayClient.mainGraphDuringPass();
        if (main != null) main.onSectionCompiled(section);
    }
}
