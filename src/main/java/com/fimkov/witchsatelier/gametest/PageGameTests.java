package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Loose pages and a palm quire's open page hold the spell of their glyph while it is whole: in the hand while held, on the ground where loose pages lie. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class PageGameTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static Page drawn(String recipe) {
        return GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
    }

    private static ItemStack paper(Page page) {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
        return paper;
    }

    private static ItemStack quire(Page... pages) {
        ItemStack quire = new ItemStack(ModItems.PALM_QUIRE.get());
        quire.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(pages), 0));
        return quire;
    }

    private static GlyphPages quirePages(ServerPlayer player) {
        ItemStack q = player.getOffhandItem();
        if (!q.is(ModItems.PALM_QUIRE.get())) return null;
        return q.get(ModComponents.GLYPH_PAGES.get());
    }

    private static List<ActiveSpell> mine(GameTestHelper h, ServerPlayer player) {
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> player.getUUID().equals(s.caster)).toList();
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 0);
        player.setDeltaMovement(Vec3.ZERO);
        return player;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void paperHoldsItsSpellWhileItIsHeld(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Page lantern = drawn("lantern");
        List<GlyphPages.PageStroke> first = new ArrayList<>(lantern.strokes());
        var last = first.remove(first.size() - 1);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(new Page(List.copyOf(first))));
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        ItemStack[] sheet = new ItemStack[1];

        h.startSequence()
                .thenExecute(() -> PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, last.pts()))
                .thenExecuteAfter(1, () -> {
                    var spells = mine(h, player);
                    if (spells.size() != 1) h.fail("closing the ring should cast one spell, got " + spells.size());
                    ActiveSpell s = spells.get(0);
                    if (!s.handheld || s.heldPage == null) h.fail("a lantern should be held by its page");
                    if (s.ticksLeft <= PageService.HELD_TICKS) h.fail("a held page's spell should last while its glyph is whole, not " + s.ticksLeft);
                    sheet[0] = player.getOffhandItem();
                    if (!sheet[0].is(Items.PAPER) || sheet[0].get(ModComponents.GLYPH_PAGES.get()) == null) h.fail("the paper should stay, glyph and all");
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("closing a page that already holds its spell must not cast it twice");
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("put away, the page should let its spell go");
                    player.setItemInHand(InteractionHand.OFF_HAND, sheet[0]);
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("taken up again and closed, the page should wake its spell");
                    PageService.handleErase(player, InteractionHand.OFF_HAND, 0, last.pts()[0], last.pts()[1]);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("rubbed out, the glyph should let its spell go");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void boltsFromPaperGoOffOnceAndSpendIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("fire_bolts")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenExecuteAfter(1, () -> {
                    if (!player.getOffhandItem().isEmpty()) h.fail("a volley should spend its page");
                    for (ActiveSpell s : mine(h, player)) if (s.heldPage != null) h.fail("a volley cannot be held by a page");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aDroppedPageHoldsItsSpellWhereItLies(GameTestHelper h) {
        floor(h);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1.2, 5.5));
        ItemEntity item = new ItemEntity(h.getLevel(), at.x, at.y, at.z, paper(drawn("lantern")));
        item.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(item);
        ActiveSpell[] held = new ActiveSpell[1];
        h.startSequence()
                .thenWaitUntil(() -> {
                    held[0] = GlyphService.activeSpells(h.getLevel()).stream()
                            .filter(s -> s.fromPage && s.program.origin().distanceTo(item.position()) < 0.5).findFirst().orElse(null);
                    if (held[0] == null) h.fail("a lantern page lying on the ground should shine");
                })
                .thenExecute(() -> {
                    if (held[0].handheld || held[0].program.form() != SpellProgram.Form.MANIFEST) h.fail("cast " + held[0].program.summary());
                })
                .thenExecuteAfter(40, () -> {
                    if (held[0].stopped()) h.fail("the page should keep its spell while it lies there");
                    item.discard();
                })
                .thenExecuteAfter(1, () -> {
                    if (!held[0].stopped()) h.fail("picked up or gone, the page should let its spell go");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aPullFromTheHandSparesItsWitch(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("gathering_wind")));
        Pig pig = h.spawn(EntityType.PIG, new Vec3(6.5, 1, 5.5));
        double[] start = new double[1];
        h.startSequence()
                .thenExecute(() -> {
                    start[0] = pig.distanceTo(player);
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    var spells = mine(h, player);
                    if (spells.size() != 1 || spells.get(0).program.form() != SpellProgram.Form.PULL)
                        h.fail("expected a pull from the hand, got " + spells.stream().map(s -> s.program.summary()).toList());
                    player.setDeltaMovement(Vec3.ZERO);
                })
                .thenExecuteAfter(20, () -> {
                    if (player.getDeltaMovement().length() > 0.01) h.fail("the pull should not drag its own witch: " + player.getDeltaMovement());
                    if (pig.distanceTo(player) > start[0] - 0.5) h.fail("the pull should draw the pig in: " + start[0] + " -> " + pig.distanceTo(player));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aQuireHoldsItsSpellWhileOpenAtThePage(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Page lantern = drawn("lantern");
        List<GlyphPages.PageStroke> first = new ArrayList<>(lantern.strokes());
        var last = first.remove(first.size() - 1);
        player.setItemInHand(InteractionHand.OFF_HAND, quire(new Page(List.copyOf(first)), Page.EMPTY, Page.EMPTY));
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        ItemStack[] book = new ItemStack[1];

        h.startSequence()
                .thenExecute(() -> PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, last.pts()))
                .thenExecuteAfter(1, () -> {
                    var spells = mine(h, player);
                    if (spells.size() != 1) h.fail("closing the ring should cast one spell, got " + spells.size());
                    ActiveSpell s = spells.get(0);
                    if (!s.handheld || s.heldPage == null) h.fail("a lantern should be held by the quire's page");
                    if (s.ticksLeft <= PageService.HELD_TICKS) h.fail("a held page's spell should last while its glyph is whole, not " + s.ticksLeft);
                    GlyphPages gp = quirePages(player);
                    if (gp == null || gp.current() != 0 || gp.page(0).isEmpty()) h.fail("the quire should stay open at its page, glyph and all: " + gp);
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("closing a page that already holds its spell must not cast it twice");
                    PageService.handleTurn(player, InteractionHand.OFF_HAND, 1);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("turned to another page, the quire should let its spell go");
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("a blank page casts nothing");
                    PageService.handleTurn(player, InteractionHand.OFF_HAND, 0);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("turning back alone should not wake the spell");
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("turned back and closed, the page should wake its spell");
                    book[0] = player.getOffhandItem();
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("put away, the quire should let its spell go");
                    player.setItemInHand(InteractionHand.OFF_HAND, book[0]);
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("taken up again and closed, the page should wake its spell");
                    PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, new float[]{0.9f, 0.9f, 0.95f, 0.95f});
                })
                .thenExecuteAfter(2, () -> {
                    if (mine(h, player).stream().anyMatch(s -> lantern.equals(s.heldPage)))
                        h.fail("a changed glyph should let the old spell go");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void boltsFromAQuireGoOffOnceWipeThePageAndTurn(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, quire(drawn("fire_bolts"), Page.EMPTY));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenExecuteAfter(1, () -> {
                    GlyphPages gp = quirePages(player);
                    if (gp == null) h.fail("the quire itself should stay in the hand");
                    if (!gp.page(0).isEmpty()) h.fail("a volley should wipe its quire page");
                    if (gp.current() != 1) h.fail("the quire should turn to the next page, at " + gp.current());
                    if (mine(h, player).isEmpty()) h.fail("the volley should have gone off");
                    for (ActiveSpell s : mine(h, player)) if (s.heldPage != null) h.fail("a volley cannot be held by a page");
                })
                .thenSucceed();
    }
}
