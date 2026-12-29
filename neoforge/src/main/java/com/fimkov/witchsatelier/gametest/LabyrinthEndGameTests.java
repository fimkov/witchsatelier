package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.glyph.ink.BloodInk;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.item.InkBottleItem;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.fimkov.witchsatelier.world.labyrinth.Faint;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;

import static com.fimkov.witchsatelier.gametest.LabyrinthWayGameTests.*;

/** How the labyrinth ends: the ink that takes his blood, whom he comes to, who comes home when and how, and waking there. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class LabyrinthEndGameTests {
    private LabyrinthEndGameTests() {}

    /** A few at a time: each keeps a labyrinth of its own loaded. */
    private static final String BATCH = "labyrinth_end";

    // ------------------------------------------------------------------------------------------------ the ink

    private static ItemStack bottle(InkType ink, int n) {
        return new ItemStack(ModItems.bottleFor(ink), n);
    }

    private static ItemStack box(ItemStack... in) {
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(in)));
        return s;
    }

    private static int blood(ServerPlayer p) {
        return p.getInventory().countItem(ModItems.BLOOD_INK.get());
    }

    @GameTest(template = TOWN, batch = "labyrinth_end_ink", timeoutTicks = 200)
    public static void hisBloodTurnsAllInkSheCarries(GameTestHelper h) {
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(5, 1, 5)));
        Inventory inv = p.getInventory();
        ItemStack named = bottle(InkType.LASTING, 7);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("night"));
        inv.setItem(3, named);
        ItemStack well = new ItemStack(ModItems.INKWELL.get());
        InkwellItem.setContents(well, new LoadedInk(InkType.WATERPROOF, 777));
        inv.setItem(12, well);
        inv.setItem(13, new ItemStack(ModItems.INKWELL.get()));
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.enchant(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 2);
        InkPenItem.setLoaded(pen, InkType.INVISIBLE, 93);
        p.setItemSlot(EquipmentSlot.OFFHAND, pen);
        inv.setItem(14, InkPenItem.withInkAttached());
        // carried on the head, as nobody would, and nowhere else is it kept
        inv.setItem(39, ModItems.INK_VIAL.get().full(InkType.CONJURING));
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(bottle(InkType.INVISIBLE, 2), new ItemStack(Items.STICK, 3))));
        inv.setItem(20, box(ItemStack.EMPTY, bottle(InkType.CONJURING, 16), bundle, ModItems.INK_VIAL.get().full(InkType.LASTING)));
        ItemStack page = new ItemStack(ModItems.TORN_PAGE.get());
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(GlyphLibrary.draw(LabyrinthLives.SPELL, RandomSource.create(3), true, InkType.LASTING)), 0));
        inv.setItem(21, page.copy());
        ItemStack plain = box(new ItemStack(Items.STONE, 5));
        inv.setItem(22, plain.copy());
        p.getEnderChestInventory().setItem(0, bottle(InkType.CONJURING, 1));

        if (!BloodInk.drop(p)) h.fail("she had ink");
        String first = all(p);
        BloodInk.drop(p);
        String second = all(p);

        ItemStack was = inv.getItem(3);
        if (!was.is(ModItems.BLOOD_INK.get()) || was.getCount() != 7 || !was.getHoverName().getString().equals("night")) h.fail("the bottles: " + was + " " + was.getHoverName().getString());
        if (!new LoadedInk(InkType.BLOOD, 777).equals(InkwellItem.contents(inv.getItem(12)))) h.fail("the inkwell: " + InkwellItem.contents(inv.getItem(12)));
        if (InkwellItem.contents(inv.getItem(13)) != null) h.fail("an empty inkwell was filled");
        ItemStack off = p.getOffhandItem();
        if (!new LoadedInk(InkType.BLOOD, 93).equals(InkPenItem.loaded(off)) || off.getEnchantments().isEmpty()) h.fail("the pen: " + InkPenItem.loaded(off) + " " + off.getEnchantments());
        if (InkwellItem.contents(inv.getItem(39)).type() != InkType.BLOOD) h.fail("what she wears");
        List<ItemStack> in = inv.getItem(20).get(DataComponents.CONTAINER).stream().toList();
        if (!in.get(0).isEmpty() || !in.get(1).is(ModItems.BLOOD_INK.get()) || in.get(1).getCount() != 16 || InkwellItem.contents(in.get(3)).type() != InkType.BLOOD) h.fail("in the box: " + in);
        List<ItemStack> deep = in.get(2).get(DataComponents.BUNDLE_CONTENTS).itemCopyStream().toList();
        if (!deep.get(0).is(ModItems.BLOOD_INK.get()) || deep.get(0).getCount() != 2 || !deep.get(1).is(Items.STICK)) h.fail("in the bundle in the box: " + deep);
        if (!ItemStack.matches(inv.getItem(21), page)) h.fail("a drawn page was changed");
        if (!ItemStack.matches(inv.getItem(22), plain)) h.fail("a box with no ink in it was changed");
        if (!p.getEnderChestInventory().getItem(0).is(ModItems.CONJURING_INK.get())) h.fail("the ender chest is not carried");
        if (!first.equals(second)) h.fail("a second time changed something more");

        ItemStack capped = inv.getItem(14);
        inv.setItem(14, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, capped);
        InkPenItem.detach(p, capped);
        LoadedInk vial = InkwellItem.contents(p.getOffhandItem());
        if (vial == null || vial.type() != InkType.BLOOD || InkwellItem.contents(capped) != null) h.fail("the vial that capped the pen: " + vial);
        out(h, p);
        h.succeed();
    }

    private static String all(ServerPlayer p) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) out.append(p.getInventory().getItem(i).saveOptional(p.registryAccess()));
        return out.toString();
    }

    /** Boxes only their own mod can open, through what they offer to everybody: one that lets things be set, one that only takes and gives. */
    @GameTest(template = TOWN, batch = "labyrinth_end_ink", timeoutTicks = 200)
    public static void hisBloodGetsIntoForeignBoxes(GameTestHelper h) {
        ItemStackHandler open = new ItemStackHandler(3), shut = new ItemStackHandler(3);
        for (ItemStackHandler b : new ItemStackHandler[]{open, shut}) {
            b.setStackInSlot(0, bottle(InkType.CONJURING, 5));
            b.setStackInSlot(2, box(bottle(InkType.LASTING, 1)));
        }
        var only = new net.neoforged.neoforge.items.IItemHandler() {
            @Override public int getSlots() { return shut.getSlots(); }
            @Override public ItemStack getStackInSlot(int i) { return shut.getStackInSlot(i); }
            @Override public ItemStack insertItem(int i, ItemStack s, boolean only) { return shut.insertItem(i, s, only); }
            @Override public ItemStack extractItem(int i, int n, boolean only) { return shut.extractItem(i, n, only); }
            @Override public int getSlotLimit(int i) { return shut.getSlotLimit(i); }
            @Override public boolean isItemValid(int i, ItemStack s) { return true; }
        };
        BloodInk.inside(new com.fimkov.witchsatelier.neoforge.NeoPlatform.Box(open), 0);
        BloodInk.inside(new com.fimkov.witchsatelier.neoforge.NeoPlatform.Box(only), 0);
        for (ItemStackHandler b : new ItemStackHandler[]{open, shut}) {
            if (!b.getStackInSlot(0).is(ModItems.BLOOD_INK.get()) || b.getStackInSlot(0).getCount() != 5) h.fail("not turned: " + b.getStackInSlot(0));
            if (!b.getStackInSlot(2).get(DataComponents.CONTAINER).copyOne().is(ModItems.BLOOD_INK.get())) h.fail("not turned inside the box in it");
        }
        h.succeed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_end_ink", timeoutTicks = 200)
    public static void withoutInkHeLeavesHisVial(GameTestHelper h) {
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(5, 1, 5)));
        p.getInventory().add(new ItemStack(ModItems.INK_PEN.get()));
        if (BloodInk.drop(p)) h.fail("she had none");
        int vials = vials(p);
        BloodInk.drop(p);
        int again = vials(p);
        out(h, p);
        if (vials != 1 || again != 1) h.fail("he should leave one vial of his, once: " + vials + " " + again);
        h.succeed();
    }

    /** Nothing may tell her: no advancement comes of it, whether she had ink or gets his vial; a vial of other ink still counts. */
    @GameTest(template = TOWN, batch = "labyrinth_end_ink", timeoutTicks = 200)
    public static void nothingTellsHerOfHisBlood(GameTestHelper h) {
        ServerPlayer without = player(h, h.absoluteVec(new Vec3(5, 1, 5))), with = player(h, h.absoluteVec(new Vec3(7, 1, 5))), first = player(h, h.absoluteVec(new Vec3(9, 1, 5)));
        ItemStack well = new ItemStack(ModItems.INKWELL.get());
        InkwellItem.setContents(well, new LoadedInk(InkType.LASTING, 64));
        with.getInventory().add(well);
        first.getInventory().add(ModItems.INK_VIAL.get().full(InkType.CONJURING));
        for (ServerPlayer p : List.of(without, with, first)) p.inventoryMenu.broadcastChanges();
        java.util.Set<String> before = earned(h, with), none = earned(h, without);
        BloodInk.drop(without);
        BloodInk.drop(with);
        h.runAfterDelay(5, () -> {
            for (ServerPlayer p : List.of(without, with)) p.inventoryMenu.broadcastChanges();
            java.util.Set<String> now = earned(h, without), then = earned(h, with), other = earned(h, first);
            int vials = vials(without);
            for (ServerPlayer p : List.of(without, with, first)) out(h, p);
            if (vials != 1) h.fail("she should have his vial");
            if (!now.equals(none) || !then.equals(before)) h.fail("his blood was announced: " + now + " " + then);
            if (!other.contains("witchsatelier:witch/conjuring_ink")) h.fail("a vial of conjuring ink should still count: " + other);
            h.succeed();
        });
    }

    /** The game's own recipe advancements are left out: everybody gets the crafting table's on her first tick, whenever that is. */
    private static java.util.Set<String> earned(GameTestHelper h, ServerPlayer p) {
        java.util.Set<String> all = new java.util.TreeSet<>();
        for (var a : h.getLevel().getServer().getAdvancements().getAllAdvancements()) if (!a.id().toString().startsWith("minecraft:recipes/") && p.getAdvancements().getOrStartProgress(a).isDone()) all.add(a.id().toString());
        return all;
    }

    private static int vials(ServerPlayer p) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is((Item) ModItems.INK_VIAL.get()) && InkwellItem.contents(s) instanceof LoadedInk l && l.type() == InkType.BLOOD) n++;
        for (ItemStack s : p.getInventory().offhand) if (s.is((Item) ModItems.INK_VIAL.get())) n++;
        return n;
    }

    // ------------------------------------------------------------------------------------------------ the end

    /** So many are in a labyrinth, each with an ink bottle, and its spell burns. */
    private static final class Ended {
        final GameTestHelper h;
        final Visit v;

        Ended(GameTestHelper h, int n) {
            this.h = h;
            v = new Visit(h, n);
            for (ServerPlayer p : v.people) p.getInventory().add(bottle(InkType.CONJURING, 3));
        }

        ServerPlayer p(int i) {
            return now(h, v.people.get(i));
        }

        GameTestSequence in() {
            return h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> {
                boolean all = true;
                for (ServerPlayer p : v.people) if (!inside(p)) { v.walk(p); all = false; break; }
                if (!all) h.fail("not all are in yet");
            }).thenWaitUntil(() -> {
                // it was put there with the first of them, and is let go of again after a while
                if (v.life().beast() != null) LabyrinthLives.hold(lab(h), v.life().beast(), 2);
                if (!v.life().drawn() || v.life().dragon() == null || lab(h).getEntity(v.life().dragon()) == null) h.fail("not all there yet"); });
        }

        GameTestSequence broken() {
            return in().thenExecute(() -> {
                for (ServerPlayer p : v.people) awake(p);
                lives(h).end(v.life(), LabyrinthLives.Cause.SPELL_GONE);
            });
        }

        int time() {
            return v.life() == null || v.life().show() == null ? -1 : v.life().show().time();
        }

        Runnable at(int t) {
            return () -> { if (time() < t) h.fail("it is only " + time() + " in it, not " + t); };
        }

        void isHome(int i) {
            ServerPlayer p = p(i);
            if (p == null || inside(p) || p.level() != h.getLevel()) h.fail("number " + i + " is not home");
            double off = p.position().subtract(v.from.get(p.getUUID())).horizontalDistance();
            if (off > 13) h.fail("number " + i + " came home " + off + " off");
            if (LabyrinthEnd.aloft(p) || p.getGravity() < 0.001) h.fail("number " + i + " still has no weight");
        }

        void ink(int i, boolean turned) {
            ServerPlayer p = p(i);
            int b = blood(p), c = p.getInventory().countItem(ModItems.CONJURING_INK.get());
            if (b != (turned ? 3 : 0) || c != (turned ? 0 : 3) || vials(p) > 0) h.fail("number " + i + " has " + b + " bottles of blood ink, " + c + " of the other, " + vials(p) + " of his vials");
        }

        void done() {
            v.done();
        }

        /** What is kept is written and read again, as when the server stops here. */
        void restart() {
            lives(h).debugReread(v.ready.cell, v.people.get(0).getUUID(), server(h).registryAccess());
        }
    }

    @GameTest(template = TOWN, batch = BATCH + "_a", timeoutTicks = 24000, skyAccess = true)
    public static void aloneSheGetsTheDropAndWakesAtHome(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        float[] life = {0};
        double[] high = {0};
        e.broken().thenExecute(() -> life[0] = e.p(0).getHealth()).thenWaitUntil(e.at(LabyrinthEnd.LIFT_LAST + 2)).thenExecute(() -> {
            ServerPlayer p = e.p(0);
            if (!LabyrinthEnd.aloft(p)) h.fail("she should float by now");
            p.hurt(lab(h).damageSources().generic(), 5);
            if (p.getHealth() < life[0]) h.fail("she was hurt while it came down");
            if (lab(h).getEntity(e.v.life().dragon()) instanceof LabyrinthDragonEntity d) high[0] = d.getY();
        }).thenWaitUntil(e.at(LabyrinthEnd.DROP + 5)).thenExecute(() -> {
            Entity beast = lab(h).getEntity(e.v.life().dragon());
            if (!(beast instanceof LabyrinthDragonEntity d) || d.getY() < 130) h.fail("the dragon should have flown out of it: " + beast + " at first " + high[0]);
            e.ink(0, false);
        }).thenWaitUntil(e.at(LabyrinthEnd.MEETS + 1)).thenExecute(() -> e.ink(0, true)).thenWaitUntil(() -> e.isHome(0)).thenExecute(() -> {
            e.ink(0, true);
            if (!Faint.asleep(e.p(0))) h.fail("she should lie there senseless");
            awake(e.p(0));
            e.p(0).hurt(h.getLevel().damageSources().generic(), 5);
            if (e.p(0).getHealth() < life[0]) h.fail("she was hurt lying there");
        }).thenIdle(Faint.ALONE + 5).thenExecute(() -> { if (Faint.asleep(e.p(0))) h.fail("with nobody there she should wake by herself"); })
                .thenIdle(Faint.RISE + 2).thenExecute(() -> {
            if (Faint.held(e.p(0))) h.fail("she should be on her feet");
            if (!Faint.safe(e.p(0))) h.fail("she should be safe a moment longer");
        }).thenIdle(Faint.SAFE + 5).thenExecute(() -> { if (Faint.safe(e.p(0))) h.fail("she is safe for ever"); }).thenExecute(e::done).thenSucceed();
    }

    /** He comes to the first who ran after him; if she leaves the game before, to the next; if after, it stays her. */
    @GameTest(template = TOWN, batch = BATCH + "_a", timeoutTicks = 24000, skyAccess = true)
    public static void heComesToTheFirstOfThoseWhoAreThere(GameTestHelper h) {
        Ended e = new Ended(h, 3);
        e.broken().thenWaitUntil(e.at(5)).thenExecute(() -> {
            if (!e.v.people.get(0).getUUID().equals(e.v.life().chosen())) h.fail("it should be the first");
        }).thenWaitUntil(e.at(100)).thenExecute(() -> out(h, e.p(0))).thenWaitUntil(e.at(103)).thenExecute(() -> {
            if (!e.v.people.get(1).getUUID().equals(e.v.life().chosen())) h.fail("it should be the second now");
            // back at once: it is over for her
            join(server(h), lab(h), e.v.people.get(0).getUUID());
        }).thenWaitUntil(() -> e.isHome(0)).thenExecute(() -> {
            e.ink(0, false);
            if (e.time() < 0 || e.time() > LabyrinthEnd.DROP) h.fail("the others' end was cut short");
        }).thenWaitUntil(e.at(LabyrinthEnd.DROP + 20)).thenExecute(() -> out(h, e.p(1))).thenIdle(10).thenExecute(() -> {
            if (!e.v.people.get(1).getUUID().equals(e.v.life().chosen()) || e.v.life().dropped()) h.fail("once he has come to her it stays her");
        }).thenWaitUntil(() -> e.isHome(2)).thenExecute(() -> {
            e.ink(2, false);
            if (Faint.asleep(e.p(2))) h.fail("the third should stand");
            join(server(h), lab(h), e.v.people.get(1).getUUID());
        }).thenWaitUntil(() -> e.isHome(1)).thenIdle(5).thenExecute(() -> {
            e.ink(1, true);
            if (Faint.held(e.p(1))) h.fail("back in the game she is awake");
            if (lives(h).awaited(e.v.people.get(1).getUUID())) h.fail("she is still awaited");
        }).thenExecute(e::done).thenSucceed();
    }

    /** Her client, which there is none of, would say that it has come to the other world: until then nothing can hurt her anyway. */
    private static void awake(ServerPlayer p) {
        p.setInvulnerable(false);
        p.hasChangedDimension();
    }

    private interface Finding { void go(ServerPlayer finder, ServerPlayer lies); }

    private static void found(GameTestHelper h, Finding how, int from, int to) {
        Ended e = new Ended(h, 2);
        int[] lay = {0};
        e.broken().thenWaitUntil(() -> { e.isHome(0); e.isHome(1); }).thenExecute(() -> {
            if (!Faint.asleep(e.p(0)) || Faint.asleep(e.p(1))) h.fail("the first should lie there and nobody else");
            if (e.p(1).distanceTo(e.p(0)) < Faint.NEAR + 1) h.fail("the other should come down some steps away");
            // she keeps where she is until she goes and looks
            e.p(1).setPos(h.absoluteVec(new Vec3(30, 1, 30)));
        }).thenIdle(Faint.LEAST + 30).thenExecute(() -> {
            if (!Faint.asleep(e.p(0))) h.fail("she woke though nobody has found her");
            how.go(e.p(1), e.p(0));
            lay[0] = 0;
        }).thenWaitUntil(() -> { lay[0]++; if (Faint.asleep(e.p(0))) h.fail("she is not awake"); }).thenExecute(() -> {
            if (lay[0] < from || lay[0] > to) h.fail("she woke after " + lay[0]);
            e.ink(0, true);
            e.ink(1, false);
        }).thenExecute(e::done).thenSucceed();
    }

    @GameTest(template = TOWN, batch = BATCH + "_a", timeoutTicks = 24000, skyAccess = true)
    public static void sheWakesWhenSomebodyComesClose(GameTestHelper h) {
        found(h, (finder, lies) -> finder.setPos(lies.position().add(2, 0, 0)), 0, 5);
    }

    @GameTest(template = TOWN, batch = BATCH + "_a", timeoutTicks = 24000, skyAccess = true)
    public static void sheWakesWhenSomebodyTouchesHer(GameTestHelper h) {
        found(h, (finder, lies) -> finder.interactOn(lies, InteractionHand.MAIN_HAND), 0, 5);
    }

    @GameTest(template = TOWN, batch = BATCH + "_b", timeoutTicks = 24000, skyAccess = true)
    public static void sheWakesAfterAMinute(GameTestHelper h) {
        found(h, (finder, lies) -> {}, Faint.MOST - Faint.LEAST - 40, Faint.MOST);
    }

    /** The server stops at that moment: after it she is at home, awake, and her ink is turned, once. */
    private static void stops(GameTestHelper h, int when) {
        Ended e = new Ended(h, 1);
        e.broken().thenWaitUntil(e.at(when)).thenExecute(() -> {
            // everybody is gone with the server, and then the world is read again
            out(h, e.p(0));
            e.restart();
            join(server(h), lab(h), e.v.people.get(0).getUUID());
        }).thenWaitUntil(() -> e.isHome(0)).thenIdle(5).thenExecute(() -> {
            e.ink(0, true);
            if (Faint.held(e.p(0))) h.fail("she should be awake");
            if (e.v.life() != null) h.fail("the labyrinth is still kept");
            e.restart();
        }).thenIdle(20).thenExecute(() -> { e.isHome(0); e.ink(0, true); }).thenExecute(e::done).thenSucceed();
    }

    @GameTest(template = TOWN, batch = BATCH + "_b", timeoutTicks = 24000, skyAccess = true)
    public static void theServerStopsWhileItFalls(GameTestHelper h) {
        stops(h, 90);
    }

    @GameTest(template = TOWN, batch = BATCH + "_b", timeoutTicks = 24000, skyAccess = true)
    public static void theServerStopsWhileSheFloats(GameTestHelper h) {
        stops(h, LabyrinthEnd.LIFT_LAST + 60);
    }

    @GameTest(template = TOWN, batch = BATCH + "_b", timeoutTicks = 24000, skyAccess = true)
    public static void theServerStopsBeforeTheDropFalls(GameTestHelper h) {
        stops(h, LabyrinthEnd.DROP + 40);
    }

    @GameTest(template = TOWN, batch = BATCH + "_c", timeoutTicks = 24000, skyAccess = true)
    public static void theServerStopsAfterTheDropFell(GameTestHelper h) {
        stops(h, LabyrinthEnd.MEETS + 10);
    }

    /** The server stops while she lies there; and she quits lying there: both times she is simply awake. */
    @GameTest(template = TOWN, batch = BATCH + "_c", timeoutTicks = 24000, skyAccess = true)
    public static void sheQuitsWhileSheLiesThere(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        e.broken().thenWaitUntil(() -> e.isHome(0)).thenIdle(10).thenExecute(() -> {
            if (!Faint.asleep(e.p(0))) h.fail("she should lie there");
            out(h, e.p(0));
            e.restart();
            join(server(h), h.getLevel(), e.v.people.get(0).getUUID());
        }).thenIdle(20).thenExecute(() -> {
            e.isHome(0);
            e.ink(0, true);
            if (Faint.held(e.p(0))) h.fail("she should be awake");
        }).thenExecute(e::done).thenSucceed();
    }

    /** She dies in the middle of it, by a command: he comes to the next, and she comes to at home with what she had. */
    @GameTest(template = TOWN, batch = BATCH + "_c", timeoutTicks = 24000, skyAccess = true)
    public static void whoDiesInTheMiddleComesToAtHome(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        e.broken().thenWaitUntil(e.at(150)).thenExecute(() -> {
            ServerPlayer p = e.p(0);
            p.hurt(lab(h).damageSources().genericKill(), Float.MAX_VALUE);
            if (p.isAlive()) h.fail("a command still kills her");
        }).thenIdle(5).thenExecute(() -> {
            if (!e.v.people.get(1).getUUID().equals(e.v.life().chosen())) h.fail("he should come to the other");
            if (inside(server(h).getPlayerList().respawn(e.p(0), false, Entity.RemovalReason.KILLED))) h.fail("she came to in there");
        }).thenWaitUntil(() -> { e.isHome(0); e.isHome(1); }).thenIdle(20).thenExecute(() -> {
            e.ink(1, true);
            e.ink(0, false);
        }).thenExecute(e::done).thenSucceed();
    }

    /** Asleep on a cloud it sleeps on, and goes up with it; one that was killed lies where it fell, and nothing waits for it. */
    @GameTest(template = TOWN, batch = BATCH + "_c", timeoutTicks = 24000, skyAccess = true)
    public static void theSleeperIsCarriedOff(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        double[] lay = {0};
        e.in().thenExecute(() -> {
            LabyrinthDragonEntity d = (LabyrinthDragonEntity) lab(h).getEntity(e.v.life().dragon());
            CloudBed.grow(lab(h), d.position(), new Vec3(0, 1, 0), 3.2, null, true);
            d.setPos(d.position().add(0, 1.6, 0));
        }).thenIdle(30).thenExecute(() -> {
            LabyrinthDragonEntity d = (LabyrinthDragonEntity) lab(h).getEntity(e.v.life().dragon());
            if (!d.asleep()) h.fail("it woke on its cloud");
            lay[0] = d.getY();
            lives(h).end(e.v.life(), LabyrinthLives.Cause.SPELL_GONE);
        }).thenWaitUntil(e.at(LabyrinthEnd.DROP + 5)).thenExecute(() -> {
            if (!(lab(h).getEntity(e.v.life().dragon()) instanceof LabyrinthDragonEntity d) || !d.asleep() || d.getY() < lay[0] + 60) h.fail("the cloud should have carried it up, asleep: " + lab(h).getEntity(e.v.life().dragon()) + " from " + lay[0]);
        }).thenWaitUntil(() -> e.isHome(0)).thenExecute(e::done).thenSucceed();
    }

    @GameTest(template = TOWN, batch = BATCH + "_d", timeoutTicks = 24000, skyAccess = true)
    public static void theKilledOneStaysWhereItLies(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        Vec3[] lay = {null};
        e.in().thenExecute(() -> {
            LabyrinthDragonEntity d = (LabyrinthDragonEntity) lab(h).getEntity(e.v.life().dragon());
            lay[0] = d.position();
            d.kill();
            lives(h).end(e.v.life(), LabyrinthLives.Cause.SPELL_GONE);
        }).thenWaitUntil(e.at(LabyrinthEnd.DROP + 5)).thenExecute(() -> {
            if (lab(h).getEntity(e.v.life().dragon()) instanceof LabyrinthDragonEntity d && (d.isAlive() || d.position().distanceTo(lay[0]) > 6)) h.fail("the dead one went off: " + d);
        }).thenWaitUntil(() -> e.isHome(0)).thenExecute(() -> e.ink(0, true)).thenExecute(e::done).thenSucceed();
    }

    /** Ended by a command, at once and in the middle of it: home in a moment, on her feet, and no ink is touched. */
    @GameTest(template = TOWN, batch = BATCH + "_d", timeoutTicks = 24000, skyAccess = true)
    public static void aCommandBringsThemHomeWithoutAShow(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        e.in().thenExecute(() -> lives(h).end(e.v.life(), LabyrinthLives.Cause.COMMAND)).thenWaitUntil(() -> {
            if (e.time() >= 0) h.fail("a show began");
            e.isHome(0);
            e.isHome(1);
        }).thenExecute(() -> { e.ink(0, false); e.ink(1, false); if (Faint.held(e.p(0))) h.fail("she lies there"); }).thenExecute(e::done).thenSucceed();
    }

    /** What she was promised before the command still comes to her: he had chosen her already. */
    @GameTest(template = TOWN, batch = BATCH + "_d", timeoutTicks = 24000, skyAccess = true)
    public static void aCommandBreaksItOff(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        int[] ago = {0};
        e.broken().thenWaitUntil(e.at(200)).thenExecute(() -> lives(h).end(e.v.life(), LabyrinthLives.Cause.COMMAND)).thenWaitUntil(() -> { ago[0]++; e.isHome(0); e.isHome(1); }).thenExecute(() -> {
            if (ago[0] > 420) h.fail("that took " + ago[0]);
            e.ink(0, true);
            e.ink(1, false);
            if (Faint.held(e.p(0)) || LabyrinthEnd.aloft(e.p(1))) h.fail("they should simply stand there");
        }).thenExecute(e::done).thenSucceed();
    }

    /** Led home out of the middle of it, she is out of it: he comes to the other, and she keeps her weight. */
    @GameTest(template = TOWN, batch = BATCH + "_f", timeoutTicks = 24000, skyAccess = true)
    public static void whoIsLedHomeIsOutOfIt(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        e.broken().thenWaitUntil(e.at(100)).thenExecute(() -> {
            if (!e.p(0).getUUID().equals(e.v.life().chosen())) h.fail("the first should be chosen");
            lives(h).leave(e.p(0));
            e.isHome(0);
        }).thenIdle(3).thenExecute(() -> {
            if (e.v.life().show().sees(e.p(0).getUUID())) h.fail("she is still in it");
            if (!e.p(1).getUUID().equals(e.v.life().chosen())) h.fail("he should come to the other");
        }).thenWaitUntil(e.at(LabyrinthEnd.LIFT_LAST + 5)).thenExecute(() -> {
            e.isHome(0);
            if (!LabyrinthEnd.aloft(e.p(1))) h.fail("the other should float");
        }).thenWaitUntil(() -> e.isHome(1)).thenIdle(20).thenExecute(() -> {
            e.ink(1, true);
            e.ink(0, false);
        }).thenExecute(e::done).thenSucceed();
    }

    /** Broken off while they hang over the rock: they do not fall on it in the seconds until they are home. */
    @GameTest(template = TOWN, batch = BATCH + "_f", timeoutTicks = 24000, skyAccess = true)
    public static void brokenOffInTheSkyNobodyFalls(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        int[] hung = {0};
        String[] fell = {null};
        e.broken().thenWaitUntil(e.at(LabyrinthEnd.LIFT_LAST + 5)).thenExecute(() -> {
            e.p(0).setPos(e.p(0).getX(), LabyrinthEnd.SKY, e.p(0).getZ());
            lives(h).end(e.v.life(), LabyrinthLives.Cause.COMMAND);
        }).thenWaitUntil(() -> {
            if (!inside(e.p(0))) return;
            hung[0]++;
            float had = e.p(0).getHealth();
            e.p(0).hurt(lab(h).damageSources().fall(), 30);
            if (!LabyrinthEnd.aloft(e.p(0)) || e.p(0).getHealth() < had) fell[0] = "she falls, with " + e.p(0).getHealth() + " of " + had;
            h.fail("not home yet");
        }).thenExecute(() -> {
            if (fell[0] != null) h.fail(fell[0]);
            if (hung[0] < 5) h.fail("she was home at once, so this has shown nothing");
            e.isHome(0);
            e.ink(0, true);
        }).thenExecute(e::done).thenSucceed();
    }

    /** What she threw down in the city and what she let fall out of the sky are hers, though she went home before the end of it. */
    @GameTest(template = TOWN, batch = BATCH + "_f", timeoutTicks = 24000, skyAccess = true)
    public static void whatSheThrewDownComesAfterHer(GameTestHelper h) {
        Ended e = new Ended(h, 1);
        e.in().thenExecute(() -> e.p(0).drop(new ItemStack(Items.DIAMOND, 3), false, true)).thenExecute(() -> {
            awake(e.p(0));
            lives(h).end(e.v.life(), LabyrinthLives.Cause.SPELL_GONE);
        }).thenWaitUntil(e.at(LabyrinthEnd.HURRY)).thenExecute(() -> {
            var fell = e.p(0).drop(new ItemStack(Items.EMERALD, 2), false, true);
            fell.setPos(fell.getX(), 160, fell.getZ());
            fell.setNoGravity(true);
            fell.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }).thenIdle(2).thenExecute(() -> {
            LabyrinthEnd.hurry(e.p(0));
            e.isHome(0);
        }).thenWaitUntil(() -> {
            int d = e.p(0).getInventory().countItem(Items.DIAMOND), g = e.p(0).getInventory().countItem(Items.EMERALD);
            if (d != 3 || g != 2) h.fail("she has " + d + " of 3 and " + g + " of 2");
        }).thenExecute(e::done).thenSucceed();
    }

    /** She cuts it short: her ink is turned and she is home; the other stays in the sky for her time and finds her then. */
    @GameTest(template = TOWN, batch = BATCH + "_d", timeoutTicks = 24000, skyAccess = true)
    public static void sheMayCutItShort(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        e.broken().thenWaitUntil(e.at(LabyrinthEnd.DROP + 150)).thenExecute(() -> {
            LabyrinthEnd.hurry(e.p(0));
            LabyrinthEnd.hurry(e.p(1));
            if (!inside(e.p(0)) || !inside(e.p(1))) h.fail("not before she has seen him");
        }).thenWaitUntil(e.at(LabyrinthEnd.HURRY + 2)).thenExecute(() -> {
            LabyrinthEnd.hurry(e.p(1));
            LabyrinthEnd.hurry(e.p(0));
            e.isHome(0);
            e.ink(0, true);
            if (!inside(e.p(1))) h.fail("the other cannot cut it short");
        }).thenWaitUntil(() -> { if (!Faint.asleep(e.p(0)) && e.time() >= 0) h.fail("she should lie there until she is found"); e.isHome(1); }).thenExecute(() -> {
            e.ink(0, true);
            e.ink(1, false);
        }).thenExecute(e::done).thenSucceed();
    }

    /** Somebody who only looks on is neither lifted nor chosen, and comes home with the others; a stranger to it who comes in is let be. */
    @GameTest(template = TOWN, batch = BATCH + "_e", timeoutTicks = 24000, skyAccess = true)
    public static void whoOnlyLooksOnIsNotChosen(GameTestHelper h) {
        Ended e = new Ended(h, 2);
        ServerPlayer[] late = {null};
        e.in().thenExecute(() -> {
            e.p(0).setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            e.p(1).setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            lives(h).end(e.v.life(), LabyrinthLives.Cause.SPELL_GONE);
        }).thenWaitUntil(e.at(LabyrinthEnd.LIFT_LAST + 5)).thenExecute(() -> {
            if (!e.v.people.get(1).getUUID().equals(e.v.life().chosen())) h.fail("he came to one who only looks on");
            if (LabyrinthEnd.aloft(e.p(0)) || !LabyrinthEnd.aloft(e.p(1))) h.fail("lifted wrongly");
            late[0] = player(h, h.absoluteVec(new Vec3(5, 1, 5)));
            BlockPos to = e.p(1).blockPosition();
            late[0].teleportTo(lab(h), to.getX(), to.getY(), to.getZ(), 0, 0);
        }).thenWaitUntil(() -> { e.isHome(0); e.isHome(1); }).thenExecute(() -> {
            e.ink(1, true);
            e.ink(0, false);
            if (LabyrinthEnd.aloft(late[0])) h.fail("she who was never in it was lifted");
            lives(h).leave(late[0]);
            if (inside(late[0])) h.fail("she cannot be brought out");
            out(h, late[0]);
        }).thenExecute(e::done).thenSucceed();
    }
}
