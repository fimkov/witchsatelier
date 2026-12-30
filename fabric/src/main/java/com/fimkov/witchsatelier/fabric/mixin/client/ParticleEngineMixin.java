package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ParticleEngine.class)
abstract class ParticleEngineMixin {
    /**
     * The game draws only the sheets of its own list, NeoForge every sheet there is: without this none of the drawn
     * strokes shows on Fabric. Iris splits the list in two passes, and ours belong with the translucent ones.
     */
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/particle/ParticleEngine;RENDER_ORDER:Ljava/util/List;"))
    private List<ParticleRenderType> witchsatelier$sheets(List<ParticleRenderType> game) {
        if (!game.contains(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT)) return game;
        List<ParticleRenderType> all = new ArrayList<>(game);
        for (ParticleRenderType t : WitchRenderTypes.SHEETS) if (!all.contains(t)) all.add(t);
        return all;
    }

    /** An opened window's wall has no shape with no one in it, on which the game fails: it makes no cracks. */
    @Inject(method = "crack", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$crack(BlockPos pos, Direction side, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getBlockState(pos).is(com.fimkov.witchsatelier.registry.ModBlocks.WINDOWWAY_GAP.get()) && level.getBlockState(pos).getShape(level, pos).isEmpty()) ci.cancel();
    }
}
