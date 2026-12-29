package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.SneakUse;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"))
    private boolean witchsatelier$sneak(ServerPlayer player, Operation<Boolean> game, @Local(argsOnly = true) BlockHitResult hit) {
        return game.call(player) && !(SneakUse.through(player.getMainHandItem(), player, hit) && SneakUse.through(player.getOffhandItem(), player, hit));
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean witchsatelier$harvest(ServerPlayer player, BlockState state, Operation<Boolean> game, @Local(argsOnly = true) BlockPos pos) {
        return state.canHarvestBlock(player.level(), pos, player);
    }
}
