package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** A palm quire holds up to 64 pages, each page may carry a name, and the quick spell menu casts a page by its number. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class QuireGameTests {
    private static Page drawn(String recipe) {
        return GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 0);
        return player;
    }

    private static boolean addPaper(ItemStack quire, ServerPlayer player) {
        ItemStack paper = new ItemStack(Items.PAPER);
        return quire.getItem().overrideOtherStackedOnMe(quire, paper, null, ClickAction.PRIMARY, player, SlotAccess.NULL);
    }

    @GameTest(template = "empty")
    public static void aQuireTakesSixtyFourPagesAndNoMore(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack quire = new ItemStack(ModItems.PALM_QUIRE.get());
        int start = PageService.pages(quire, PageKind.PALM_QUIRE).pages().size();
        if (start != 16) h.fail("a new quire should have 16 pages, has " + start);
        for (int i = start; i < 64; i++) if (!addPaper(quire, player)) h.fail("page " + (i + 1) + " should go in");
        if (PageService.pages(quire, PageKind.PALM_QUIRE).pages().size() != 64) h.fail("the quire should hold 64 pages");
        if (addPaper(quire, player)) h.fail("a 65th page should not go in");
        // and it survives saving with every page
        var saved = quire.save(h.getLevel().registryAccess());
        ItemStack loaded = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
        if (PageService.pages(loaded, PageKind.PALM_QUIRE).pages().size() != 64) h.fail("all 64 pages should be saved");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aQuiresPagesKeepTheirNames(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack quire = new ItemStack(ModItems.PALM_QUIRE.get());
        quire.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(drawn("lantern"), drawn("fire_bolts"), drawn("water_bolts")), 0));
        player.setItemInHand(InteractionHand.OFF_HAND, quire);
        PageService.handleNote(player, InteractionHand.OFF_HAND, 1, "Fire\u0007 bolts for the road, long name cut", "");
        ItemStack q = player.getOffhandItem();
        String name = PageService.quireName(q, 1);
        if (!name.startsWith("Fire bolts") || name.length() > PageService.QUIRE_NAME_MAX) h.fail("the name should be kept clean and short: '" + name + "'");
        if (!PageService.quireName(q, 0).isEmpty() || !PageService.quireName(q, 2).isEmpty()) h.fail("other pages stay unnamed");
        var saved = q.save(h.getLevel().registryAccess());
        ItemStack loaded = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
        if (!PageService.quireName(loaded, 1).equals(name)) h.fail("the name should survive saving");

        // torn out, the page takes its name with it; the pages after it keep theirs
        PageService.handleNote(player, InteractionHand.OFF_HAND, 2, "Water", "");
        PageService.handleTear(player, InteractionHand.OFF_HAND, 1);
        q = player.getOffhandItem();
        if (!PageService.quireName(q, 1).equals("Water")) h.fail("the page after the torn one should keep its name: " + PageService.quireNames(q));
        var torn = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(4)).stream()
                .map(net.minecraft.world.entity.item.ItemEntity::getItem).filter(s -> s.is(ModItems.TORN_PAGE.get())).findFirst().orElse(ItemStack.EMPTY);
        if (torn.isEmpty() || !List.of(name).equals(torn.get(ModComponents.PAGE_TITLES.get()))) h.fail("the torn page should carry its name");
        // put back, it is named again
        q.setCount(1);
        q.getItem().overrideOtherStackedOnMe(q, torn, null, ClickAction.PRIMARY, player, SlotAccess.NULL);
        List<String> names = PageService.quireNames(q);
        if (!names.contains(name) || !names.contains("Water")) h.fail("a page put back should keep its name: " + names);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void theQuickMenuTurnsToThePageAndCastsIt(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack quire = new ItemStack(ModItems.PALM_QUIRE.get());
        List<Page> pages = new ArrayList<>(List.of(Page.EMPTY, Page.EMPTY, drawn("lantern")));
        quire.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.copyOf(pages), 0));
        player.setItemInHand(InteractionHand.OFF_HAND, quire);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        PageService.handleQuireCast(player, 1);
        if (PageService.pages(player.getOffhandItem(), PageKind.PALM_QUIRE).current() != 0) h.fail("an empty page is not turned to");
        PageService.handleQuireCast(player, 2);
        if (PageService.pages(player.getOffhandItem(), PageKind.PALM_QUIRE).current() != 2) h.fail("the quire should turn to the chosen page");
        h.succeedWhen(() -> {
            boolean lit = GlyphService.activeSpells(h.getLevel()).stream().anyMatch(s -> player.getUUID().equals(s.caster));
            if (!lit) h.fail("the chosen page's spell should be cast");
        });
    }
}
