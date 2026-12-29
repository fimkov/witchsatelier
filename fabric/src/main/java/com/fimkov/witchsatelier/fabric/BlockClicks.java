package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.platform.TriState;
import com.fimkov.witchsatelier.platform.event.PlayerInteractEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/** What was said of the block being clicked, which Fabric's own callback has no words for: that the block is used after all, or the item is not. */
public final class BlockClicks {
    private BlockClicks() {}

    /** The click each thread, the server's and the client's, is at. */
    private static final ThreadLocal<PlayerInteractEvent.RightClickBlock> NOW = new ThreadLocal<>();

    static void now(PlayerInteractEvent.RightClickBlock e) { NOW.set(e); }

    /** Has {@code e} say what was said of the same click through Fabric's callback. */
    static void said(PlayerInteractEvent.RightClickBlock e, BlockHitResult hit) {
        var was = now(e.getEntity(), hit);
        if (was == null) return;
        e.setUseBlock(was.getUseBlock());
        e.setUseItem(was.getUseItem());
    }

    private static PlayerInteractEvent.RightClickBlock now(Player player, BlockHitResult hit) {
        var e = NOW.get();
        return e != null && e.getEntity() == player && e.getPos().equals(hit.getBlockPos()) ? e : null;
    }

    /** Whether sneaking keeps the block from being used: not when both hands let it through, nor when it was said to be used. */
    public static boolean sneaksPast(Player player, BlockHitResult hit) {
        var e = now(player, hit);
        return (e == null || e.getUseBlock() != TriState.TRUE) && !(through(player.getMainHandItem(), player, hit) && through(player.getOffhandItem(), player, hit));
    }

    public static boolean itemUsed(Player player, BlockHitResult hit) {
        var e = now(player, hit);
        return e == null || e.getUseItem() != TriState.FALSE;
    }

    private static boolean through(ItemStack held, Player player, BlockHitResult hit) {
        return held.isEmpty() || held.getItem().doesSneakBypassUse(held, player.level(), hit.getBlockPos(), player);
    }
}
