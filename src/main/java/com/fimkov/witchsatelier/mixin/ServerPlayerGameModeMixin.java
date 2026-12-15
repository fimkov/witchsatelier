package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.windowway.ReachThrough;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Using an item on a block a witch picked through an opened Windowway (setting a block down, most often) goes the way
 * she looks through the pair: stairs, pistons, signs and the like face her look carried out of the far
 * window, not the way she faces in the world (see {@link ReachThrough#turned}).
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @WrapMethod(method = "useItemOn")
    private InteractionResult witchsatelier$turnedThroughWindows(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                                                BlockHitResult hit, Operation<InteractionResult> op) {
        ReachThrough.Turn turn = ReachThrough.turnFor(player, hit.getLocation(), player.blockInteractionRange() + 1.0);
        if (turn == null) return op.call(player, level, stack, hand, hit);
        return ReachThrough.turned(player, turn, () -> op.call(player, level, stack, hand, hit));
    }
}
