package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The pen-maker's table on the server: a log of the chosen wood goes into the vise as a blank, the player's whittling
 * is kept on the table, and the parts are put together into an ink pen with that look. A part's item is taken from the
 * inventory when it is used (nothing in creative mode).
 */
public final class PenMaking {
    private PenMaking() {}

    static PenBenchBlockEntity reachable(ServerPlayer player, BlockPos pos) {
        if (pos == null || !player.serverLevel().isLoaded(pos) || !player.canInteractWithBlock(pos, 1.0)) return null;
        return player.serverLevel().getBlockEntity(pos) instanceof PenBenchBlockEntity be ? be : null;
    }

    /** Whether the player has the part's item, or needs none. */
    public static boolean has(ServerPlayer player, PenLook.Part part) {
        Item item = part == null ? null : part.item();
        return item == null || player.getAbilities().instabuild || player.getInventory().countItem(item) > 0;
    }

    private static void take(ServerPlayer player, PenLook.Part part) {
        Item item = part.item();
        if (item == null || player.getAbilities().instabuild) return;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) {
                st.shrink(1);
                return;
            }
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** Puts a blank of that wood in the vise, for a log; an untouched blank already there goes back as its log. */
    public static boolean blank(ServerPlayer player, BlockPos pos, String wood) {
        PenBenchBlockEntity be = reachable(player, pos);
        PenLook.Part part = PenLook.find(PenLook.WOODS, wood);
        if (be == null || part == null || !has(player, part)) return false;
        if (be.hasBlank() && be.wood().equals(wood) && be.untouched()) return true;
        if (be.hasBlank() && be.untouched() && !player.getAbilities().instabuild) {
            PenLook.Part old = PenLook.find(PenLook.WOODS, be.wood());
            if (old != null && old.item() != null) give(player, new ItemStack(old.item()));
        }
        take(player, part);
        be.setBlank(wood);
        player.serverLevel().playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 1.1f);
        return true;
    }

    /** The blank whittled to that shape. */
    public static boolean whittle(ServerPlayer player, BlockPos pos, byte[] profile) {
        PenBenchBlockEntity be = reachable(player, pos);
        if (be == null || profile == null || profile.length != PenLook.SAMPLES) return false;
        return be.whittle(profile);
    }

    /** The blank and the parts put together into a pen with their look; the blank leaves the vise. */
    public static boolean assemble(ServerPlayer player, BlockPos pos, String nib, String band, String end) {
        PenBenchBlockEntity be = reachable(player, pos);
        PenLook.Part n = PenLook.find(PenLook.NIBS, nib), b = PenLook.find(PenLook.BANDS, band), e = PenLook.find(PenLook.ENDS, end);
        if (be == null || !be.hasBlank() || n == null || b == null || e == null) return false;
        for (PenLook.Part p : List.of(n, b, e)) if (!has(player, p)) return false;
        for (PenLook.Part p : List.of(n, b, e)) take(player, p);
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.set(ModComponents.PEN_LOOK.get(), new PenLook(be.wood(), be.profile(), nib, band, end));
        be.setBlank("");
        be.sweep();
        give(player, pen);
        player.serverLevel().playSound(null, pos, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.BLOCKS, 0.7f, 1.3f);
        return true;
    }
}
