package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.fx.LabyrinthFall;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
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

    /** While the labyrinth comes down its pieces are drawn in the place of the city as it was. */
    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$falls(RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        if (LabyrinthFall.section(type, x, y, z, view, projection)) ci.cancel();
    }

    @Inject(method = "addRecentlyCompiledSection", at = @At("HEAD"))
    private void witchsatelier$tellMainView(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
        var main = WindowwayClient.mainGraphDuringPass();
        if (main != null) main.onSectionCompiled(section);
    }
}
