package com.fimkov.witchsatelier.fabric;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** A block is used by one who sneaks when neither hand is in the way. */
public final class SneakUse {
    private SneakUse() {}

    public static boolean through(ItemStack held, Player player, BlockHitResult hit) {
        return held.isEmpty() || held.getItem().doesSneakBypassUse(held, player.level(), hit.getBlockPos(), player);
    }
}
