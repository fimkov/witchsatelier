package com.fimkov.witchsatelier.block;

import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.item.attire.SewnItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The work at the tailor's table, on the server and, for its prices, on the client too. A new piece takes wool and string. One held in
 * the hand is altered: other patterns, trims and tips cost nothing, and a new cut, size or colour of the cloth half of a new piece.
 */
public final class Tailoring {
    private Tailoring() {}

    /** What a piece costs: wool of any colour, and string. */
    public record Cost(int wool, int string) {
        public static final Cost NONE = new Cost(0, 0);
    }

    /** {@code from} is the piece that is altered, or null for a new one. */
    public static Cost cost(Sewn to, @Nullable Sewn from) {
        if (from == null) return to.cloak() ? new Cost(4, 3) : new Cost(2, 2);
        return to.sameCloth(from) ? Cost.NONE : to.cloak() ? new Cost(2, 1) : new Cost(1, 1);
    }

    public static boolean pays(Player p, Cost c) {
        return p.getAbilities().instabuild || count(p, s -> s.is(ItemTags.WOOL)) >= c.wool && count(p, s -> s.is(Items.STRING)) >= c.string;
    }

    public static int count(Player p, Predicate<ItemStack> of) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (of.test(p.getInventory().getItem(i))) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    public static Item wool(DyeColor d) { return BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(d.getName() + "_wool")); }

    private static int take(Player p, Predicate<ItemStack> of, int n) {
        for (int i = 0; i < p.getInventory().getContainerSize() && n > 0; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!of.test(s)) continue;
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        return n;
    }

    /** The sewn piece in the player's hands, the main one first, or nothing. */
    public static ItemStack held(Player p) {
        for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).getItem() instanceof SewnItem) return p.getItemInHand(h);
        return ItemStack.EMPTY;
    }

    /** Sews a new piece, or alters the one in the hand; false, and nothing taken, if that may not be. */
    public static boolean sew(ServerPlayer p, BlockPos pos, @Nullable Sewn to, boolean alter) {
        if (to == null || p.gameMode.getGameModeForPlayer() == GameType.SPECTATOR || !p.isAlive() || !p.serverLevel().isLoaded(pos) || !p.canInteractWithBlock(pos, 1) || !p.serverLevel().getBlockState(pos).is(ModBlocks.TAILOR_TABLE.get())) return false;
        ItemStack held = held(p);
        Sewn from = alter && !held.isEmpty() ? SewnItem.of(held) : null;
        if (alter && (from == null || from.cloak() != to.cloak() || from.equals(to))) return false;
        Cost c = cost(to, from);
        if (!pays(p, c)) return false;
        if (!p.getAbilities().instabuild) {
            // wool of its own colour first, then white, then whatever there is
            int left = take(p, s -> s.is(wool(to.cloth())), c.wool);
            left = take(p, s -> s.is(Items.WHITE_WOOL), left);
            take(p, s -> s.is(ItemTags.WOOL), left);
            take(p, s -> s.is(Items.STRING), c.string);
        }
        if (alter) held.set(ModComponents.SEWN.get(), to);
        else {
            ItemStack made = piece(to);
            if (!p.getInventory().add(made)) p.drop(made, false);
        }
        p.containerMenu.broadcastChanges();
        p.serverLevel().playSound(null, pos, SoundEvents.UI_LOOM_TAKE_RESULT, SoundSource.BLOCKS, 0.7f, 1.1f);
        return true;
    }

    public static ItemStack piece(Sewn l) {
        ItemStack s = new ItemStack(l.cloak() ? ModItems.SEWN_CLOAK.get() : ModItems.SEWN_HAT.get());
        s.set(ModComponents.SEWN.get(), l);
        return s;
    }
}
