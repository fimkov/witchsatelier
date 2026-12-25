package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The labyrinth's dragon is told to everyone in its world, past their view distance. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin {
    @Shadow @Final Entity entity;

    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"), require = 0)
    private int witchsatelier$anyDistance(int range, int view, Operation<Integer> original) {
        return entity instanceof LabyrinthDragonEntity d && d.farSeen() ? 100000 : original.call(range, view);
    }

    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"), require = 0)
    private boolean witchsatelier$anyChunk(ChunkMap map, ServerPlayer player, int x, int z, Operation<Boolean> original) {
        return entity instanceof LabyrinthDragonEntity d && d.farSeen() || original.call(map, player, x, z);
    }
}
