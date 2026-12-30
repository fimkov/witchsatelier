package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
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

/** What a loader adds to the game's own breaking and using of blocks, asked by {@link FarHands} where the game itself would. */
public interface HandRules {
    HandRules INSTANCE = Platform.load(HandRules.class);

    /** Whether a blow at the block is let through; {@code begins} for the first, otherwise the last. */
    boolean strike(ServerPlayer player, BlockPos pos, Direction face, boolean begins);

    /** Whether the block may be broken now. */
    boolean breaks(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state);

    boolean harvests(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state);

    /** Takes the block away; false when it stays. */
    boolean remove(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, boolean harvest);

    /** The tool in her hand, {@code was}, broke. */
    void toolBroke(ServerPlayer player, ItemStack was);

    PlayerInteractEvent.RightClickBlock click(ServerPlayer player, InteractionHand hand, BlockHitResult hit);

    /** What the item does before the block hears of the click; {@code PASS} for nothing. */
    InteractionResult useFirst(ItemStack stack, UseOnContext context);

    /** Whether a sneaking player's click still goes to the block with that in hand. */
    boolean sneakBypassed(ItemStack stack, ServerPlayer player, ServerLevel level, BlockPos pos);
}
