package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import com.fimkov.witchsatelier.windowway.HandRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;

public final class NeoHandRules implements HandRules {
    @Override
    public boolean strike(ServerPlayer player, BlockPos pos, Direction face, boolean begins) {
        return !CommonHooks.onLeftClickBlock(player, pos, face, begins ? ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
                : ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK).isCanceled();
    }

    @Override
    public boolean breaks(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        return !CommonHooks.fireBlockBreak(level, player.gameMode.getGameModeForPlayer(), player, pos, state).isCanceled();
    }

    @Override
    public boolean harvests(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        return state.canHarvestBlock(level, pos, player);
    }

    @Override
    public boolean remove(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, boolean harvest) {
        return state.onDestroyedByPlayer(level, pos, player, harvest, level.getFluidState(pos));
    }

    @Override
    public void toolBroke(ServerPlayer player, ItemStack was) {
        EventHooks.onPlayerDestroyItem(player, was, InteractionHand.MAIN_HAND);
    }

    @Override
    public PlayerInteractEvent.RightClickBlock click(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        var e = CommonHooks.onRightClickBlock(player, hand, hit.getBlockPos(), hit);
        var ours = new PlayerInteractEvent.RightClickBlock(player, hand, hit);
        ours.setUseBlock(CommonBindings.ours(e.getUseBlock()));
        ours.setUseItem(CommonBindings.ours(e.getUseItem()));
        ours.setCancellationResult(e.getCancellationResult());
        ours.setCanceled(e.isCanceled());
        return ours;
    }

    @Override
    public InteractionResult useFirst(ItemStack stack, UseOnContext context) { return stack.onItemUseFirst(context); }

    @Override
    public boolean sneakBypassed(ItemStack stack, ServerPlayer player, ServerLevel level, BlockPos pos) {
        return stack.doesSneakBypassUse(level, pos, player);
    }
}
