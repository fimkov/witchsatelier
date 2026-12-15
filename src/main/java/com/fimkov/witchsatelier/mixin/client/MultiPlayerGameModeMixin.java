package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.windowway.ReachThrough;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The client's own go at using an item on a block picked through an opened Windowway (the block it sets down at once,
 * before the server answers) goes the way she looks through the pair, as the server's does (see
 * {@code ServerPlayerGameModeMixin}): otherwise the block would show turned her own way until the server's comes.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @WrapMethod(method = "useItemOn")
    private InteractionResult witchsatelier$turnedThroughWindows(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                                                Operation<InteractionResult> op) {
        ReachThrough.Turn turn = WindowwayClient.pickedThrough(hit);
        if (turn == null) return op.call(player, hand, hit);
        return ReachThrough.turned(player, turn, () -> op.call(player, hand, hit));
    }
}
