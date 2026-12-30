package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.BlockClicks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"))
    private boolean witchsatelier$sneak(ServerPlayer player, Operation<Boolean> game, @Local(argsOnly = true) BlockHitResult hit) {
        return game.call(player) && BlockClicks.sneaksPast(player, hit);
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult witchsatelier$useOn(ItemStack stack, UseOnContext context, Operation<InteractionResult> game, @Local(argsOnly = true) BlockHitResult hit) {
        return BlockClicks.itemUsed(context.getPlayer(), hit) ? game.call(stack, context) : InteractionResult.PASS;
    }

    @WrapOperation(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;hasCorrectToolForDrops(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean witchsatelier$harvest(ServerPlayer player, BlockState state, Operation<Boolean> game, @Local(argsOnly = true) BlockPos pos) {
        return state.canHarvestBlock(player.level(), pos, player);
    }
}
