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

    /** The prefix on a blank's wood that asks for a natural branch of it rather than a turned blank. */
    public static final String BRANCH = "branch/";

    /**
     * Puts a blank of that wood in the vise, for a log: turned, or a natural branch when the wood is asked for as
     * {@code "branch/<wood>"}. An untouched blank already there goes back as its log.
     */
    public static boolean blank(ServerPlayer player, BlockPos pos, String wood) {
        PenBenchBlockEntity be = reachable(player, pos);
        boolean branch = wood != null && wood.startsWith(BRANCH);
        if (branch) wood = wood.substring(BRANCH.length());
        PenLook.Part part = PenLook.find(PenLook.WOODS, wood);
        if (be == null || part == null || !has(player, part)) return false;
        if (be.hasBlank() && be.wood().equals(wood) && be.branch() == branch && be.untouched()) return true;
        if (be.hasBlank() && be.untouched() && !player.getAbilities().instabuild) {
            PenLook.Part old = PenLook.find(PenLook.WOODS, be.wood());
            if (old != null && old.item() != null) give(player, new ItemStack(old.item()));
        }
        take(player, part);
        be.setBlank(wood, branch);
        player.serverLevel().playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 1.1f);
        return true;
    }

    /** The blank shaped to that profile, down or back up (see PenBenchBlockEntity#whittle). */
    public static boolean whittle(ServerPlayer player, BlockPos pos, byte[] profile) {
        PenBenchBlockEntity be = reachable(player, pos);
        if (be == null || profile == null || profile.length != PenLook.VALUES) return false;
        return be.whittle(profile);
    }

    /** A part fitted to the blank on the table (0 nib, 1 band, 2 end, 3 a dye), or taken off with an empty id; it is paid for when the pen is put together. */
    public static boolean part(ServerPlayer player, BlockPos pos, int slot, String id, float at) {
        PenBenchBlockEntity be = reachable(player, pos);
        if (be == null || !be.hasBlank() || slot < 0 || slot > 4 || id == null) return false;
        if (slot == 4) {
            // a twig snapped off a branch, numbered by {@code at}
            if (!be.snapTwig(Math.round(at))) return false;
            player.serverLevel().playSound(null, pos, SoundEvents.BAMBOO_BREAK, SoundSource.BLOCKS, 0.5f, 1.7f);
            return true;
        }
        if (!id.isEmpty()) {
            PenLook.Part p = PenLook.find(slot == 0 ? PenLook.NIBS : slot == 1 ? PenLook.BANDS : slot == 2 ? PenLook.ENDS : PenLook.DYES, id);
            if (p == null || !has(player, p)) return false;
        }
        be.setPart(slot, id, at);
        player.serverLevel().playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.4f, 1.8f);
        return true;
    }

    /** The blank put together with the parts fitted on the table; it needs a nib. */
    public static boolean assemble(ServerPlayer player, BlockPos pos) {
        PenBenchBlockEntity be = reachable(player, pos);
        if (be == null || be.nib().isEmpty()) return false;
        return assemble(player, pos, be.nib(), be.band(), be.end(), be.dye());
    }

    public static boolean assemble(ServerPlayer player, BlockPos pos, String nib, String band, String end) {
        return assemble(player, pos, nib, band, end, "");
    }

    /** The blank and the parts put together into a pen with their look; the blank leaves the vise. */
    /** The blank and the parts put together into a pen with their look, a dye ("" none) on its cord, plume or leather; the blank leaves the vise. */
    public static boolean assemble(ServerPlayer player, BlockPos pos, String nib, String band, String end, String dye) {
        PenBenchBlockEntity be = reachable(player, pos);
        PenLook.Part n = PenLook.find(PenLook.NIBS, nib), b = PenLook.find(PenLook.BANDS, band), e = PenLook.find(PenLook.ENDS, end);
        PenLook.Part d = dye == null || dye.isEmpty() ? null : PenLook.find(PenLook.DYES, dye);
        if (be == null || !be.hasBlank() || n == null || b == null || e == null || (dye != null && !dye.isEmpty() && d == null)) return false;
        List<PenLook.Part> parts = d == null ? List.of(n, b, e) : List.of(n, b, e, d);
        for (PenLook.Part p : parts) if (!has(player, p)) return false;
        for (PenLook.Part p : parts) take(player, p);
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.set(ModComponents.PEN_LOOK.get(), be.look().branch()
                ? new PenLook(be.wood(), be.profile(), nib, band, end, be.bandAt(), d == null ? "" : dye, true, be.twigs(), be.bark())
                : new PenLook(be.wood(), be.profile(), nib, band, end, be.bandAt(), d == null ? "" : dye));
        be.setBlank("");
        be.sweep();
        give(player, pen);
        player.serverLevel().playSound(null, pos, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.BLOCKS, 0.7f, 1.3f);
        return true;
    }
}
