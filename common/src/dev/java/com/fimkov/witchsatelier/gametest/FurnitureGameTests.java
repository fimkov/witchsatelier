package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.HatBlock;
import com.fimkov.witchsatelier.block.HerbBundleBlock;
import com.fimkov.witchsatelier.entity.SeatEntity;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The furniture of Kalhn: it can be taken home, made, copied and sat on. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class FurnitureGameTests {
    private FurnitureGameTests() {}

    @GameTest(template = "empty")
    public static void furnitureCanBeTakenAndMade(GameTestHelper h) {
        var l = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(1, 2, 1));
        List<BlockState> all = new ArrayList<>();
        for (var b : List.of(ModBlocks.HOUSE_TABLE, ModBlocks.ATELIER_TABLE, ModBlocks.STOOL, ModBlocks.SLATE_BOARD, ModBlocks.TOY_BOX, ModBlocks.STALL)) all.add(b.get().defaultBlockState());
        for (int k = 0; k < 3; k++) all.add(ModBlocks.HAT_BLOCK.get().defaultBlockState().setValue(HatBlock.KIND, k));
        for (int k = 0; k < 4; k++) all.add(ModBlocks.HERB_BUNDLE.get().defaultBlockState().setValue(HerbBundleBlock.KIND, k));
        for (BlockState s : all) {
            List<ItemStack> drops = Block.getDrops(s, l, p, null);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(s.getBlock().asItem()), s + " drops " + drops);
            ItemStack copy = s.getBlock().getCloneItemStack(l, p, s);
            h.assertTrue(copy.is(s.getBlock().asItem()), s + " is copied as " + copy);
            boolean made = false;
            for (var r : l.getRecipeManager().getRecipes()) made |= ItemStack.isSameItemSameComponents(r.value().getResultItem(l.registryAccess()), copy);
            h.assertTrue(made, "nothing makes " + s);
            var on = drops.get(0).getOrDefault(net.minecraft.core.component.DataComponents.BLOCK_STATE, net.minecraft.world.item.component.BlockItemStateProperties.EMPTY);
            h.assertTrue(on.apply(s.getBlock().defaultBlockState()).equals(s), s + " comes back as " + on.apply(s.getBlock().defaultBlockState()));
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void oneSitsOnAStool(GameTestHelper h) {
        BlockPos at = new BlockPos(1, 2, 1), p = h.absolutePos(at);
        h.setBlock(at, ModBlocks.STOOL.get());
        var who = h.makeMockPlayer(GameType.SURVIVAL);
        who.moveTo(p.getX() + 1.5, p.getY(), p.getZ() + 0.5);
        h.assertTrue(SeatEntity.sit(h.getLevel(), p, who) && who.getVehicle() instanceof SeatEntity, "one does not sit");
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertFalse(SeatEntity.sit(h.getLevel(), p, other), "two on one stool");
        var seat = who.getVehicle();
        h.runAfterDelay(5, () -> { h.assertTrue(who.getVehicle() == seat, "one slips off"); who.stopRiding(); });
        h.runAfterDelay(10, () -> { h.assertTrue(seat.isRemoved(), "the seat stays behind"); h.succeed(); });
    }

    /** The stationers of Kalhn: the primer every day, and all the other books in turn. */
    @GameTest(template = "empty")
    public static void theStationerHasAnotherBookEveryDay(GameTestHelper h) {
        java.util.Set<List<String>> books = new java.util.HashSet<>();
        int all = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.VOLUMES.size() + 1;
        for (int day = 40; day < 40 + all; day++) {
            var offers = com.fimkov.witchsatelier.entity.TownTrades.offers(com.fimkov.witchsatelier.entity.TownTrades.STATIONER, day);
            var primer = offers.get(4).getResult().get(com.fimkov.witchsatelier.registry.ModComponents.GRIMOIRE_ENTRIES.get());
            h.assertTrue(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.PRIMER.entries().equals(primer), "no primer on day " + day);
            var book = offers.get(5).getResult().get(com.fimkov.witchsatelier.registry.ModComponents.GRIMOIRE_ENTRIES.get());
            h.assertTrue(book != null && books.add(book), "the same book again on day " + day);
        }
        h.succeed();
    }

    /** Every page of the book of contraptions has its picture: the glyph that wakes the thing, or a sketch. */
    @GameTest(template = "empty")
    public static void theBookOfContraptionsHasItsPictures(GameTestHelper h) {
        var pages = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.contraptionsBook().get(com.fimkov.witchsatelier.registry.ModComponents.GLYPH_PAGES.get());
        var names = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.CONTRAPTIONS;
        for (int i = 0; i < names.size(); i++) h.assertFalse(pages.page(i).isEmpty(), "nothing is drawn for " + names.get(i));
        // turning its leaves keeps them: no book may have more than its kind allows
        List<ItemStack> books = new java.util.ArrayList<>(List.of(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.contraptionsBook()));
        for (var v : com.fimkov.witchsatelier.glyph.page.GlyphLibrary.VOLUMES) books.add(com.fimkov.witchsatelier.glyph.page.GlyphLibrary.volumeBook(v, h.getLevel().random));
        for (ItemStack b : books) h.assertTrue(com.fimkov.witchsatelier.glyph.page.PageService.pages(b, com.fimkov.witchsatelier.glyph.page.PageKind.GRIMOIRE) == b.get(com.fimkov.witchsatelier.registry.ModComponents.GLYPH_PAGES.get()), b.getHoverName().getString() + " loses its pages");
        // one that lost them in an older version gets them back
        ItemStack old = books.get(0).copy();
        old.set(com.fimkov.witchsatelier.registry.ModComponents.GLYPH_PAGES.get(), com.fimkov.witchsatelier.glyph.page.GlyphPages.blank(10));
        com.fimkov.witchsatelier.glyph.page.GlyphLibrary.restore(old, h.getLevel().random);
        for (int i = 0; i < names.size(); i++) h.assertFalse(old.get(com.fimkov.witchsatelier.registry.ModComponents.GLYPH_PAGES.get()).page(i).isEmpty(), "not drawn again: " + names.get(i));
        h.succeed();
    }
}
