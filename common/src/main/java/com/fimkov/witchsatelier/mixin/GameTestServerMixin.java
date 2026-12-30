package com.fimkov.witchsatelier.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game's own test server knows only the three vanilla dimensions; ours is tested as the data describes it, so it is let in as on any server. */
@Mixin(GameTestServer.class)
public abstract class GameTestServerMixin {
    /** Its world is thrown away: waiting for the disk after every chunk only kept the tests' end back by minutes. */
    public boolean forceSynchronousWrites() {
        return false;
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"), require = 0)
    private static WorldDimensions.Complete witchsatelier$withDataDimensions(WorldDimensions preset, Registry<LevelStem> none, Operation<WorldDimensions.Complete> bake,
                                                                             @Local(argsOnly = true) WorldLoader.DataLoadContext context) {
        return bake.call(preset, context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM));
    }
}
