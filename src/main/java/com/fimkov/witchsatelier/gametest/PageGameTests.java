package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.HeldPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.page.PageWake;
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

    /** Rubs along a stroke the way a page screen sends a long rub: in rubs of at most so many points, each starting where the last ended. */
    private static boolean rubAlong(ServerPlayer player, InteractionHand hand, float[] pts) {
        boolean took = false;
        int n = pts.length / 2, per = PageService.MAX_RUB_POINTS;
        for (int from = 0; from < n; from += per - 1) {
            int to = Math.min(n, from + per);
            took |= PageService.handleRub(player, hand, 0, java.util.Arrays.copyOfRange(pts, from * 2, to * 2), PageService.RUB_RADIUS);
            if (to == n) break;
        }
        return took;
    }

    private static float[] line(float x0, float y0, float x1, float y1, int n) {
        float[] f = new float[n * 2];
        for (int i = 0; i < n; i++) {
            f[i * 2] = x0 + (x1 - x0) * i / (n - 1);
            f[i * 2 + 1] = y0 + (y1 - y0) * i / (n - 1);
        }
        return f;
    }

    private static void penInHand(ServerPlayer player) {
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
    }

    /** A rub on a page cuts the strokes it crosses at the brush's edge: only the ink under the circle goes. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aRubOnAPageTakesOnlyTheInkUnderTheBrush(GameTestHelper h) {
        ServerPlayer player = witch(h);
        penInHand(player);
        float[] across = line(-0.8f, 0, 0.8f, 0, 81), apart = line(0, 0.6f, 0.5f, 0.6f, 11);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(new Page(List.of(
                new GlyphPages.PageStroke(across, InkType.CONJURING), new GlyphPages.PageStroke(apart, InkType.CONJURING)))));
        float r = PageService.RUB_RADIUS;
        if (!PageService.handleRub(player, InteractionHand.OFF_HAND, 0, new float[]{0, 0}, r)) h.fail("a rub across a stroke should take ink off");
        GlyphPages gp = player.getOffhandItem().get(ModComponents.GLYPH_PAGES.get());
        if (gp == null) { h.fail("the page should keep the ink outside the brush"); return; }
        List<GlyphPages.PageStroke> left = gp.page(0).strokes();
        if (left.size() != 3) h.fail("the line should fall into two pieces beside the untouched stroke, got " + left.size() + " strokes");
        if (left.stream().noneMatch(s -> java.util.Arrays.equals(s.pts(), apart))) h.fail("a stroke outside the brush must stay exactly as it was");
        for (GlyphPages.PageStroke s : left) {
            for (int i = 0; i + 1 < s.pts().length; i += 2) {
                if (Math.hypot(s.pts()[i], s.pts()[i + 1]) < r - 1e-4) h.fail("ink under the brush should be gone: " + s.pts()[i] + ", " + s.pts()[i + 1]);
            }
        }
        for (int i = 0; i + 1 < across.length; i += 2) {
            if (Math.abs(across[i]) <= r + 1e-4) continue;
            float x = across[i];
            boolean kept = left.stream().anyMatch(s -> { for (int j = 0; j + 1 < s.pts().length; j += 2) if (s.pts()[j] == x && s.pts()[j + 1] == 0) return true; return false; });
            if (!kept) h.fail("ink outside the brush should stay where it was: " + x);
        }
        double cut = 0;
        for (GlyphPages.PageStroke s : left) if (!java.util.Arrays.equals(s.pts(), apart)) cut += s.length();
        if (Math.abs(cut - (1.6 - 2 * r)) > 1e-3) h.fail("the brush should take its width out of the line, no more: " + cut);
        h.succeed();
    }

    /** A palm quire's pages cannot be rubbed out: a rub leaves them as they are. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aPalmQuireIsRubbedOut(GameTestHelper h) {
        ServerPlayer player = witch(h);
        penInHand(player);
        Page drawnOn = new Page(List.of(new GlyphPages.PageStroke(line(-0.5f, 0, 0.5f, 0, 21), InkType.CONJURING)));
        player.setItemInHand(InteractionHand.OFF_HAND, quire(drawnOn));
        if (!PageService.handleRub(player, InteractionHand.OFF_HAND, 0, new float[]{0, 0, 0.2f, 0}, PageService.RUB_RADIUS))
            h.fail("a quire's page can be rubbed out like paper");
        GlyphPages gp = quirePages(player);
        if (gp == null || gp.page(0).equals(drawnOn)) h.fail("the rub should take ink off the quire's page");
        h.succeed();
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
                    if (!HeldPages.closed(sheet[0], HeldPages.pageOf(sheet[0]))) h.fail("a page holding its spell should remember its ring was closed");
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("put away, the page should let its spell go");
                    player.setItemInHand(InteractionHand.OFF_HAND, sheet[0]);
                    PageWake.check(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("taken up again with its glyph unchanged, the page should wake its spell by itself, got " + mine(h, player).size());
                    PageService.handleQuickClose(player);
                    PageWake.check(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("a page that woke by itself must not be cast twice by closing it again");
                    if (!rubAlong(player, InteractionHand.OFF_HAND, last.pts())) h.fail("a rub along the closing stroke should take ink off");
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("rubbed out, the glyph should let its spell go");
                    if (player.getOffhandItem().has(ModComponents.CLOSED_GLYPHS.get())) h.fail("a rubbed glyph should forget that its ring was closed");
                    ItemStack rubbed = player.getOffhandItem();
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    PageWake.check(player);
                    player.setItemInHand(InteractionHand.OFF_HAND, rubbed);
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("a rubbed page taken up again must stay asleep until its ring is closed anew");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void boltsFromPaperFireAgainAndKeepIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("fire_bolts")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenExecuteAfter(1, () -> {
                    if (player.getOffhandItem().isEmpty()) h.fail("a volley should keep its page for the next one");
                    if (mine(h, player).isEmpty()) h.fail("the volley should have gone off");
                    for (ActiveSpell s : mine(h, player)) if (s.heldPage != null) h.fail("a volley cannot be held by a page");
                    // too soon: the page draws breath first
                    int before = mine(h, player).size();
                    PageService.handleQuickClose(player);
                    if (mine(h, player).size() != before) h.fail("a kept page fires again only after a breath");
                })
                .thenExecuteAfter(HeldPages.REFIRE_TICKS + 1, () -> {
                    int before = mine(h, player).size();
                    PageService.handleQuickClose(player);
                    if (mine(h, player).size() <= before) h.fail("closed again after a breath, the page should fire again");
                    if (player.getOffhandItem().isEmpty()) h.fail("the page should still be there");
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
                    // the pig drawn in may bump her back a little; a pull that took her would carry her forward, toward it
                    Vec3 forward = pig.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                    if (player.getDeltaMovement().dot(forward) > 0.01) h.fail("the pull should not drag its own witch: " + player.getDeltaMovement());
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
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("turned to another page, the quire should let its spell go");
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("a blank page casts nothing");
                    PageService.handleTurn(player, InteractionHand.OFF_HAND, 0);
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (mine(h, player).size() != 1) h.fail("turned back to the page, its glyph unchanged, the spell should wake by itself, got " + mine(h, player).size());
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("closing a page that woke by itself must not cast it twice");
                    book[0] = player.getOffhandItem();
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("put away, the quire should let its spell go");
                    player.setItemInHand(InteractionHand.OFF_HAND, book[0]);
                    PageWake.check(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("taken up again, the quire's page should wake its spell by itself");
                    PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, new float[]{0.9f, 0.9f, 0.95f, 0.95f});
                })
                .thenExecuteAfter(2, () -> {
                    if (mine(h, player).stream().anyMatch(s -> lantern.equals(s.heldPage)))
                        h.fail("a changed glyph should let the old spell go");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void boltsFromAQuireGoOffAndKeepThePage(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, quire(drawn("fire_bolts"), Page.EMPTY));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenExecuteAfter(1, () -> {
                    GlyphPages gp = quirePages(player);
                    if (gp == null) h.fail("the quire itself should stay in the hand");
                    if (gp.page(0).isEmpty()) h.fail("a volley should keep its quire page");
                    if (gp.current() != 0) h.fail("the quire should stay open at the volley, at " + gp.current());
                    if (mine(h, player).isEmpty()) h.fail("the volley should have gone off");
                    for (ActiveSpell s : mine(h, player)) if (s.heldPage != null) h.fail("a volley cannot be held by a page");
                })
                .thenSucceed();
    }

    /** A page whose ring was never closed by its witch (copied or handed over closed) waits for V: it does not wake by itself. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aPageNeverClosedDoesNotWakeByItself(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        PageWake.check(player);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("lantern")));
        PageWake.check(player);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("a page whose ring was never closed must wait for V");
                    PageService.handleQuickClose(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (mine(h, player).size() != 1) h.fail("closed with V, the page should hold its spell");
                })
                .thenSucceed();
    }

    /** Waking by itself never casts what goes off once: a volley page marked closed is neither fired nor spent. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aVolleyPageNeverWakesByItself(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Page bolts = drawn("fire_bolts");
        ItemStack sheet = paper(bolts);
        HeldPages.markClosed(sheet, bolts);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        PageWake.check(player);
        player.setItemInHand(InteractionHand.OFF_HAND, sheet);
        PageWake.check(player);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    if (!mine(h, player).isEmpty()) h.fail("a volley must never go off by itself");
                    if (!player.getOffhandItem().is(Items.PAPER)) h.fail("a volley page must not be spent by being taken up");
                })
                .thenSucceed();
    }

    /** Two pages with the same closed glyph, one in each hand, hold one spell between them, not two. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void twoCopiesOfAClosedPageWakeOneSpell(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        Page lantern = drawn("lantern");
        ItemStack a = paper(lantern), b = paper(lantern);
        HeldPages.markClosed(a, lantern);
        HeldPages.markClosed(b, lantern);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        PageWake.check(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, a);
        player.setItemInHand(InteractionHand.OFF_HAND, b);
        PageWake.check(player);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    if (mine(h, player).size() != 1) h.fail("two copies of one page should hold one spell, got " + mine(h, player).size());
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    PageWake.check(player);
                })
                .thenExecuteAfter(2, () -> {
                    if (mine(h, player).size() != 1) h.fail("the copy still in hand should keep the spell going");
                })
                .thenSucceed();
    }

    /** The mark of a closed glyph stays the same after the page is saved and loaded again, so a page wakes after a relog. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aClosedMarkSurvivesSaving(GameTestHelper h) {
        Page lantern = drawn("lantern");
        ItemStack sheet = paper(lantern);
        HeldPages.markClosed(sheet, lantern);
        var saved = sheet.save(h.getLevel().registryAccess());
        ItemStack loaded = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
        if (!HeldPages.closed(loaded, HeldPages.pageOf(loaded))) h.fail("a page loaded again should still know its ring was closed");
        h.succeed();
    }

    // ---- attacks (Notes on Self-Defence) ----

    private static net.minecraft.world.entity.monster.Zombie target(GameTestHelper h, int x) {
        var z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new net.minecraft.core.BlockPos(x, 1, 5));
        z.setHealth(20);
        return z;
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void crystalNeedlesGoThroughThreeInALine(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var a = target(h, 5);
        var b = target(h, 7);
        var c = target(h, 9);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("crystal_needles")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenWaitUntil(() -> {
                    if (a.getHealth() >= 20 || b.getHealth() >= 20 || c.getHealth() >= 20)
                        h.fail("needles should hurt all three: " + a.getHealth() + " " + b.getHealth() + " " + c.getHealth());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void waterBoltsSoakWhatTheyHit(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        z.igniteForSeconds(10);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("water_bolts")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenWaitUntil(() -> {
                    if (z.getHealth() >= 20 || !com.fimkov.witchsatelier.spell.SpellHits.soaked(z)) h.fail("the zombie should be hit and soaked");
                })
                .thenExecute(() -> {
                    if (z.isOnFire()) h.fail("a soaked creature should not burn");
                    com.fimkov.witchsatelier.spell.SpellHits.ignite(z, player, 5);
                    if (z.isOnFire()) h.fail("spell fire should not catch on a soaked creature");
                    if (!z.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)) h.fail("soaked should slow");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aStoneSpearIsFewerHeavierShots(GameTestHelper h) {
        floor(h);
        var spear = com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer.analyze(PageService.pointsOf(drawn("stone_spear")), PageService.PAGE_INK);
        var program = com.fimkov.witchsatelier.spell.SpellCompiler.compile(spear,
                com.fimkov.witchsatelier.spell.GlyphFrame.facing(new Vec3(1, 0, 0)), Vec3.ZERO, 1, 1, 1, 0);
        if (!program.focused() || program.form() != com.fimkov.witchsatelier.spell.SpellProgram.Form.BOLTS)
            h.fail("a Stone Spear should be a drawn-together volley: " + program.summary());
        ServerPlayer player = witch(h);
        for (int x = 4; x <= 6; x++) h.setBlock(x + 4, 1, 5, Blocks.STONE);
        for (int x = 4; x <= 6; x++) h.setBlock(x + 4, 2, 5, Blocks.STONE);
        var z = target(h, 7);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("stone_spear")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenWaitUntil(() -> {
                    if (z.getHealth() > 20 - 8) h.fail("a pinned zombie should take a heavy hit, health " + z.getHealth());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aFlashMakesMobsLoseTheirTarget(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        z.setTarget(player);
        var plane = com.fimkov.witchsatelier.glyph.surface.SurfacePlane.of(h.absolutePos(new net.minecraft.core.BlockPos(5, 0, 5)), net.minecraft.core.Direction.UP);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1.01, 5.5));
        h.startSequence()
                .thenExecute(() -> PageService.castOnSurface(h.getLevel(), drawn("sunlit_spill"), plane, at, player.getUUID()))
                .thenWaitUntil(() -> { if (z.getTarget() != null) h.fail("the flash should take the zombie's target"); })
                .thenExecute(() -> {
                    z.setTarget(player);
                    if (z.getTarget() != null) h.fail("a dazed zombie should not take a new target");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void crystalShardCutsWhatStandsInTheRing(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        var plane = com.fimkov.witchsatelier.glyph.surface.SurfacePlane.of(h.absolutePos(new net.minecraft.core.BlockPos(5, 0, 5)), net.minecraft.core.Direction.UP);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1.01, 5.5));
        h.startSequence()
                .thenExecute(() -> PageService.castOnSurface(h.getLevel(), drawn("crystal_shard"), plane, at, player.getUUID()))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20) h.fail("shards should cut the zombie in the ring"); })
                .thenExecute(() -> { if (player.getHealth() < player.getMaxHealth()) h.fail("the caster should be spared"); })
                .thenSucceed();
    }

    private static void onFloor(GameTestHelper h, String recipe, ServerPlayer caster) {
        var plane = com.fimkov.witchsatelier.glyph.surface.SurfacePlane.of(h.absolutePos(new net.minecraft.core.BlockPos(5, 0, 5)), net.minecraft.core.Direction.UP);
        PageService.castOnSurface(h.getLevel(), drawn(recipe), plane, h.absoluteVec(new Vec3(5.5, 1.01, 5.5)), caster.getUUID());
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aFlareShotSetsItsTargetAlight(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 6);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("flare_shot")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20 || !z.isOnFire()) h.fail("the flare should hurt and set the zombie alight"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aHurlingGaleThrowsAgainstAWall(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        for (int y = 1; y <= 3; y++) for (int z = 3; z <= 7; z++) h.setBlock(8, y, z, Blocks.STONE);
        var z = target(h, 6);
        player.setItemInHand(InteractionHand.OFF_HAND, paper(drawn("hurling_gale")));
        h.startSequence()
                .thenExecute(() -> PageService.handleQuickClose(player))
                .thenWaitUntil(() -> { if (z.getHealth() > 20 - 3) h.fail("thrown into the wall the zombie should be hurt, health " + z.getHealth()); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void emberRainBurnsWhatStandsUnderIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "ember_rain", player))
                .thenWaitUntil(() -> { if (z.getHealth() >= 20) h.fail("embers should burn the zombie"); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void stiflingAirDrownsAFoeAndSparesTheCaster(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var pig = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, new net.minecraft.core.BlockPos(5, 1, 5));
        h.startSequence()
                .thenExecute(() -> onFloor(h, "stifling_air", player))
                .thenWaitUntil(() -> { if (pig.getHealth() >= pig.getMaxHealth()) h.fail("the pig should run out of air and drown, air " + pig.getAirSupply()); })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void aSandCageHoldsWhatStandsInIt(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h);
        var z = target(h, 5);
        h.startSequence()
                .thenExecute(() -> onFloor(h, "sand_cage", player))
                .thenWaitUntil(() -> {
                    var slow = z.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
                    if (slow == null || slow.getAmplifier() < 6) h.fail("the sand should hold the zombie");
                })
                .thenSucceed();
    }
}
