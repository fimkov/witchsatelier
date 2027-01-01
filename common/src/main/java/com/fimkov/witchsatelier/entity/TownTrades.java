package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.block.StallBlock;
import com.fimkov.witchsatelier.block.Tailoring;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.attire.Sewn;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.TradePayloads;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;

/**
 * What the traders of Kalhn have on their counters. Every kind of stall sells six things for emeralds and takes one thing for
 * them; what lies on the counter ({@link StallBlock}) is what can be bought, and it grows less as it is.
 */
public final class TownTrades {
    private TownTrades() {}

    public static final int NONE = 0, STATIONER = 1, INKS = 2, HATTER = 3, BAKER = 4, HERBS = 5, CONTRAPTIONS = 6, NOLNOA = 7, KINDS = 8;
    /** How many things a stall sells; the offer after them is what it buys. */
    public static final int GOODS = 6;

    /** One thing on the counter: what, how many for how many emeralds, and how often a day. */
    public record Ware(ItemStack what, int price, int stock) {}

    private static Ware w(ItemLike i, int count, int price, int stock) { return new Ware(new ItemStack(i, count), price, stock); }

    /** What is worn in the town, in dyes: the cloth, the second and the third part. */
    private static final DyeColor[][] WORN = {{DyeColor.CYAN, DyeColor.GREEN, DyeColor.YELLOW}, {DyeColor.BLUE, DyeColor.LIGHT_GRAY, DyeColor.WHITE}, {DyeColor.PURPLE, DyeColor.MAGENTA, DyeColor.PINK}, {DyeColor.GREEN, DyeColor.BROWN, DyeColor.WHITE},
            {DyeColor.RED, DyeColor.BROWN, DyeColor.YELLOW}, {DyeColor.GRAY, DyeColor.BLACK, DyeColor.LIGHT_GRAY}, {DyeColor.WHITE, DyeColor.BROWN, DyeColor.ORANGE}, {DyeColor.PINK, DyeColor.PURPLE, DyeColor.WHITE},
            {DyeColor.BROWN, DyeColor.GREEN, DyeColor.WHITE}, {DyeColor.ORANGE, DyeColor.BROWN, DyeColor.WHITE}, {DyeColor.LIGHT_BLUE, DyeColor.BLUE, DyeColor.WHITE}};

    /** The hatters' piece of the day, the same in the whole town: a hat and a cloak by turns, cut as somebody of the town has it. */
    public static Sewn piece(long day) {
        TownLook l = TownLook.of((int) Math.floorMod(day * 37 + 5, 9973L), TownLook.GROWN, 0);
        DyeColor[] d = WORN[(int) Math.floorMod(day * 4, (long) WORN.length)];
        return day % 2 == 0 ? new Sewn(l.hat(), l.hatPattern(), l.hatTip(), d[0], d[2], d[2], 0) : new Sewn(l.cloak(), l.cloakPattern(), "none", d[0], d[1], d[2], 0);
    }

    public static List<Ware> wares(int kind, long day) {
        return switch (kind) {
            case STATIONER -> List.of(w(ModItems.INK_PEN.get(), 1, 3, 4), w(ModItems.PALM_QUIRE.get(), 1, 4, 4), w(ModItems.DRAWING_SHEET.get(), 4, 1, 8),
                    w(ModItems.WITCH_GRIMOIRE.get(), 1, 9, 2), new Ware(GlyphLibrary.volumeBook(GlyphLibrary.PRIMER, RandomSource.create(1)), 6, 3), new Ware(volume(day), 14, 2));
            case INKS -> List.of(w(ModItems.CONJURING_INK.get(), 1, 2, 8), w(ModItems.WATERPROOF_INK.get(), 1, 4, 5), w(ModItems.LASTING_INK.get(), 1, 5, 4),
                    w(ModItems.INVISIBLE_INK.get(), 1, 6, 3), w(ModItems.INKWELL.get(), 1, 3, 4), w(ModItems.INK_VIAL.get(), 1, 2, 6));
            case HATTER -> List.of(w(ModItems.APPRENTICE_HAT.get(), 1, 8, 3), w(ModItems.WITCH_HAT.get(), 1, 14, 2), w(Items.BLUE_WOOL, 2, 1, 8),
                    new Ware(Tailoring.piece(piece(day)), day % 2 == 0 ? 10 : 14, 2), w(Items.WHITE_WOOL, 2, 1, 8), w(Items.STRING, 6, 1, 8));
            case BAKER -> List.of(w(Items.BREAD, 4, 1, 12), w(Items.COOKIE, 10, 1, 8), w(Items.PUMPKIN_PIE, 3, 1, 8),
                    w(Items.APPLE, 5, 1, 8), w(Items.HONEY_BOTTLE, 2, 2, 5), w(Items.CAKE, 1, 3, 2));
            case HERBS -> List.of(w(Items.SWEET_BERRIES, 8, 1, 8), w(Items.GLOW_BERRIES, 5, 1, 8), w(Items.RED_MUSHROOM, 4, 1, 6),
                    w(Items.BLUE_ORCHID, 3, 1, 6), w(ModItems.SILVERWOOD_SAPLING.get(), 1, 6, 3), w(ModItems.WOODCRUOR.get(), 3, 2, 6));
            case CONTRAPTIONS -> List.of(w(ModItems.SNUGSTONE.get(), 1, 10, 3), w(ModItems.VAPOR_BUBBLE.get(), 1, 14, 2), w(ModItems.LIGHT_TRACER_BANGLE.get(), 2, 18, 2),
                    w(ModItems.GLOWSTONE_PATH.get(), 4, 3, 8), w(ModItems.GUIDANCE_ORB.get(), 1, 24, 1), w(ModItems.WASHING_BARREL.get(), 1, 16, 1));
            case NOLNOA -> List.of(w(ModItems.INK_PEN.get(), 1, 3, 4), w(ModItems.CONJURING_INK.get(), 1, 2, 10), w(ModItems.LASTING_INK.get(), 1, 5, 4),
                    w(ModItems.WATERPROOF_INK.get(), 1, 4, 5), w(ModItems.INKWELL.get(), 1, 3, 4), w(Items.BLUE_ORCHID, 3, 1, 6));
            default -> List.of();
        };
    }

    /** The stationer's book of the day: a volume a day, all of them in turn, and the book of contraptions among them. */
    static ItemStack volume(long day) {
        int n = GlyphLibrary.VOLUMES.size() + 1, i = (int) Math.floorMod(day * 3, (long) n);
        return i == n - 1 ? GlyphLibrary.contraptionsBook() : GlyphLibrary.volumeBook(GlyphLibrary.VOLUMES.get(i), RandomSource.create(i));
    }

    private static ItemCost wanted(int kind) {
        return switch (kind) {
            case STATIONER -> new ItemCost(Items.PAPER, 24);
            case INKS, NOLNOA -> new ItemCost(ModItems.WOODCRUOR.get(), 6);
            case HATTER -> new ItemCost(Items.LEATHER, 6);
            case BAKER -> new ItemCost(Items.WHEAT, 20);
            case HERBS -> new ItemCost(Items.BONE_MEAL, 16);
            default -> new ItemCost(Items.AMETHYST_SHARD, 8);
        };
    }

    /** A day's offers: the goods, then what the stall takes. Two stationers are given different days, so that they have different books. */
    public static MerchantOffers offers(int kind, long day) {
        MerchantOffers all = new MerchantOffers();
        for (Ware w : wares(kind, day)) all.add(new MerchantOffer(new ItemCost(Items.EMERALD, w.price), w.what.copy(), w.stock, 0, 0));
        if (kind != NONE) all.add(new MerchantOffer(wanted(kind), new ItemStack(Items.EMERALD), 12, 0, 0));
        return all;
    }

    public static int count(Player p, MerchantOffer o) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (o.getItemCostA().test(p.getInventory().getItem(i))) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    public static boolean canPay(Player p, MerchantOffer o) { return p.getAbilities().instabuild || count(p, o) >= o.getCostA().getCount(); }

    public static void open(ServerPlayer p, TownWitchEntity e) {
        e.serve(p);
        Net.toPlayer(p, new TradePayloads.Open(e.getId(), e.shop(), e.offers()));
        e.act(TownWitchEntity.BECKON, 34);
        TownSpeech.say(e, e.kin() == TownLook.NOLNOA ? "nolnoa" : "trade");
    }

    /** A player buys offer {@code index} of the trader they stand before, once. */
    public static void buy(ServerPlayer p, int entity, int index) {
        if (!(p.level().getEntity(entity) instanceof TownWitchEntity e) || !e.trades() || TownAlarm.shuns(p) || e.distanceToSqr(p) > 64 || p.isSpectator()) return;
        MerchantOffers all = e.offers();
        if (index < 0 || index >= all.size()) return;
        MerchantOffer o = all.get(index);
        boolean ok = !o.isOutOfStock() && canPay(p, o);
        if (ok) {
            int left = p.getAbilities().instabuild ? 0 : o.getCostA().getCount();
            for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (!o.getItemCostA().test(s)) continue;
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
            p.getInventory().placeItemBackInInventory(o.assemble());
            o.increaseUses();
            p.containerMenu.broadcastChanges();
            e.level().playSound(null, e.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.NEUTRAL, 0.35f, 1.3f);
            if (index < GOODS) show(e);
        }
        e.act(ok ? index < GOODS ? TownWitchEntity.GIVE : TownWitchEntity.LAUGH : TownWitchEntity.SHRUG, 40);
        TownSpeech.say(e, ok ? "thanks" : o.isOutOfStock() ? "sold_out" : "poor");
        Net.toPlayer(p, new TradePayloads.Sold(entity, index, o.getUses(), ok, true));
        // others at the same counter see it go
        if (ok) for (Player q : e.level().players()) if (q != p && q instanceof ServerPlayer sp && e.distanceToSqr(q) < 100) Net.toPlayer(sp, new TradePayloads.Sold(entity, index, o.getUses(), true, false));
    }

    /** The counters by this trader show what is left. */
    static void show(TownWitchEntity e) {
        MerchantOffers all = e.offers();
        byte[] left = new byte[GOODS];
        for (int i = 0; i < GOODS && i < all.size(); i++) left[i] = (byte) (all.get(i).getMaxUses() - all.get(i).getUses());
        for (BlockPos q : BlockPos.betweenClosed(e.blockPosition().offset(-2, -1, -2), e.blockPosition().offset(2, 1, 2)))
            if (e.level().getBlockEntity(q) instanceof StallBlock.Entity s && s.getBlockState().getValue(StallBlock.KIND) == e.shop()) s.left(left);
    }
}
