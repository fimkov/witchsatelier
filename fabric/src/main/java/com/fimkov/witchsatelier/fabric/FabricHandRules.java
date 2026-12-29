package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.windowway.HandRules;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class FabricHandRules implements HandRules {
    @Override
    public boolean strike(ServerPlayer player, BlockPos pos, Direction face, boolean begins) {
        return !begins || AttackBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, pos, face) == InteractionResult.PASS;
    }

    @Override
    public boolean breaks(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        if (!player.getMainHandItem().getItem().canAttackBlock(state, level, pos, player)) return false;
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, level.getBlockEntity(pos));
    }

    @Override
    public boolean harvests(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) { return player.hasCorrectToolForDrops(state); }

    @Override
    public boolean remove(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, boolean harvest) { return level.removeBlock(pos, false); }

    @Override
    public void toolBroke(ServerPlayer player, ItemStack was) {}

    @Override
    public PlayerInteractEvent.RightClickBlock click(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        var e = new PlayerInteractEvent.RightClickBlock(player, hand, hit);
        InteractionResult r = UseBlockCallback.EVENT.invoker().interact(player, player.level(), hand, hit);
        if (r != InteractionResult.PASS) {
            e.setCancellationResult(r);
            e.setCanceled(true);
        }
        BlockClicks.said(e, hit);
        return e;
    }

    @Override
    public InteractionResult useFirst(ItemStack stack, UseOnContext context) { return InteractionResult.PASS; }

    @Override
    public boolean sneakBypassed(ItemStack stack, ServerPlayer player, ServerLevel level, BlockPos pos) { return stack.isEmpty() || stack.getItem().doesSneakBypassUse(stack, level, pos, player); }
}
