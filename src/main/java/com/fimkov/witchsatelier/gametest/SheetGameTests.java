package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.DrawingSheetBlock;
import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.page.SheetService;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Drawing Sheet: laid on a block, drawn on where it lies with a pen carried anywhere, never cast, copied out. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class SheetGameTests {
    private static final BlockPos DESK = new BlockPos(5, 1, 5), SHEET = DESK.above();

    /** A floor, a desk block on it, and a witch standing south of the desk looking north at it. */
    @SuppressWarnings("removal")
    private static ServerPlayer atDesk(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(DESK, Blocks.OAK_PLANKS);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 1, 6.6));
        p.moveTo(at.x, at.y, at.z, 180, 30);
        return p;
    }

    private static Page drawn(String recipe) {
        return GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
    }

    /** A loaded pen in a back pocket of the inventory, not in either hand. */
    private static void pocketPen(ServerPlayer p) {
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
        p.getInventory().setItem(20, pen);
    }

    private static int ink(ServerPlayer p) {
        InkSupply s = InkSupply.forPage(p);
        return s == null ? -1 : s.available();
    }

    private static void use(GameTestHelper h, ServerPlayer p, BlockPos rel, Direction face) {
        BlockPos abs = h.absolutePos(rel);
        Vec3 hit = Vec3.atCenterOf(abs).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, abs, false));
    }

    private static DrawingSheetBlockEntity sheet(GameTestHelper h) {
        if (!(h.getBlockEntity(SHEET) instanceof DrawingSheetBlockEntity be)) throw new IllegalStateException("no sheet on the desk");
        return be;
    }

    private static DrawingSheetBlockEntity laid(GameTestHelper h, Page page) {
        h.setBlock(SHEET, ModBlocks.DRAWING_SHEET.get().defaultBlockState().setValue(DrawingSheetBlock.FACING, Direction.NORTH));
        var be = sheet(h);
        be.setPage(page);
        return be;
    }

    private static double inkLength(Page page) {
        double d = 0;
        for (GlyphPages.PageStroke s : page.strokes()) d += s.length();
        return d;
    }

    private static Page pageOf(ItemStack st) {
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        return gp == null ? Page.EMPTY : gp.page(0);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aSheetLiesOnTopOfABlockAndIsTakenUpWithItsDrawing(GameTestHelper h) {
        ServerPlayer p = atDesk(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAWING_SHEET.get(), 2));
        use(h, p, DESK, Direction.UP);
        var st = h.getBlockState(SHEET);
        if (!st.is(ModBlocks.DRAWING_SHEET.get())) h.fail("the sheet should lie on the desk: " + st);
        if (st.getValue(DrawingSheetBlock.FACING) != Direction.NORTH) h.fail("the drawing's top should point away from her: " + st);
        if (p.getMainHandItem().getCount() != 1) h.fail("laying it down should take one sheet");

        // nothing under it to lie on: the side of a block hanging in the air
        h.setBlock(new BlockPos(2, 4, 5), Blocks.STONE);
        use(h, p, new BlockPos(2, 4, 5), Direction.NORTH);
        if (!h.getBlockState(new BlockPos(2, 4, 4)).isAir()) h.fail("a sheet needs something under it");

        Page lantern = drawn("lantern");
        sheet(h).setPage(lantern);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        pocketPen(p);
        p.setItemInHand(InteractionHand.OFF_HAND, p.getInventory().getItem(20).copy());
        p.getInventory().setItem(20, ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        use(h, p, SHEET, Direction.UP);
        p.setShiftKeyDown(false);
        if (!h.getBlockState(SHEET).isAir()) h.fail("sneak-using it with an empty hand (the pen in the other) should take it up");
        ItemStack took = p.getMainHandItem();
        if (!took.is(ModItems.DRAWING_SHEET.get()) || !pageOf(took).equals(lantern)) h.fail("the sheet should come back with its drawing: " + took);

        use(h, p, DESK, Direction.UP);
        if (!sheet(h).page().equals(lantern)) h.fail("laid down again, it should keep its drawing");
        if (sheet(h).glow() == 0) h.fail("a lantern drawn on it should read");

        h.getLevel().destroyBlock(h.absolutePos(SHEET), true);
        Vec3 c = h.absoluteVec(new Vec3(5.5, 2.5, 5.5));
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(2), e -> e.getItem().is(ModItems.DRAWING_SHEET.get()));
        if (drops.size() != 1 || !pageOf(drops.get(0).getItem()).equals(lantern)) h.fail("broken, it should drop with its drawing: " + drops);
        drops.forEach(ItemEntity::discard);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aSheetIsDrawnWhereItLiesAndNeverCasts(GameTestHelper h) {
        ServerPlayer p = atDesk(h);
        pocketPen(p);
        var be = laid(h, Page.EMPTY);
        BlockPos at = h.absolutePos(SHEET);
        Page lantern = drawn("lantern");
        int before = ink(p);
        for (GlyphPages.PageStroke s : lantern.strokes()) {
            if (!SheetService.handleStroke(p, at, s.pts())) h.fail("every stroke should go on the sheet");
        }
        if (be.page().strokes().size() != lantern.strokes().size()) h.fail("the sheet should keep every stroke: " + be.page().strokes().size());
        if (ink(p) >= before) h.fail("drawing on the sheet should spend the carried pen's ink");
        if (!be.reading().closed() || be.glow() == 0) h.fail("a lantern on the sheet should read: " + be.reading());
        if (GlyphService.activeSpells(h.getLevel()).stream().anyMatch(s -> p.getUUID().equals(s.caster)))
            h.fail("a glyph on a sheet must never cast");
        if (!h.getBlockState(SHEET).is(ModBlocks.DRAWING_SHEET.get())) h.fail("the sheet is never used up");

        float[] ring = lantern.strokes().get(0).pts();
        double inked = inkLength(be.page());
        if (!SheetService.handleRub(p, at, new float[]{ring[0], ring[1]}, PageService.RUB_RADIUS)) h.fail("a rub on the ring should take ink off");
        double left = inkLength(be.page());
        if (left >= inked) h.fail("a rub should take ink off the sheet");
        if (left < inked - 4 * PageService.RUB_RADIUS) h.fail("a rub should take off only the ink under the brush: " + inked + " -> " + left);

        Vec3 far = h.absoluteVec(new Vec3(5.5, 1, 5.5)).add(0, 0, 12);
        p.moveTo(far.x, far.y, far.z);
        if (SheetService.handleStroke(p, at, lantern.strokes().get(0).pts())) h.fail("a sheet out of reach cannot be drawn on");
        Vec3 near = h.absoluteVec(new Vec3(5.5, 1, 6.6));
        p.moveTo(near.x, near.y, near.z);
        p.getInventory().setItem(20, ItemStack.EMPTY);
        if (SheetService.handleStroke(p, at, lantern.strokes().get(0).pts())) h.fail("without a pen nothing is drawn");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void aDrawingIsCopiedOffTheSheet(GameTestHelper h) {
        ServerPlayer p = atDesk(h);
        pocketPen(p);
        Page lantern = drawn("lantern");
        var be = laid(h, lantern);

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER, 3));
        int before = ink(p);
        use(h, p, SHEET, Direction.UP);
        if (p.getMainHandItem().getCount() != 2 || !pageOf(p.getMainHandItem()).isEmpty()) h.fail("one blank page should go: " + p.getMainHandItem());
        ItemStack copy = ItemStack.EMPTY;
        for (ItemStack st : p.getInventory().items) if (st.is(Items.PAPER) && !pageOf(st).isEmpty()) copy = st;
        if (!pageOf(copy).equals(lantern)) h.fail("the page should take the sheet's drawing");
        if (ink(p) != before - SheetService.COPY_INK) h.fail("a copy should cost " + SheetService.COPY_INK + " ink: " + before + " -> " + ink(p));
        if (!be.page().equals(lantern)) h.fail("the sheet keeps its drawing");

        ItemStack drawnPage = copy.copy();
        p.setItemInHand(InteractionHand.MAIN_HAND, drawnPage);
        copy.setCount(0);
        int ink = ink(p);
        use(h, p, SHEET, Direction.UP);
        if (ink(p) != ink || p.getMainHandItem().getCount() != 1) h.fail("a page already drawn on takes no copy");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.GLYPH_PLATE.get()));
        use(h, p, SHEET, Direction.UP);
        if (!p.getMainHandItem().is(ModItems.GLYPH_PLATE.get()) || !pageOf(p.getMainHandItem()).equals(lantern))
            h.fail("a Glyph Plate should take the sheet's drawing: " + p.getMainHandItem());
        if (!h.getBlockState(SHEET).is(ModBlocks.DRAWING_SHEET.get())) h.fail("the plate is not set down over the sheet");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WITCH_GRIMOIRE.get()));
        use(h, p, SHEET, Direction.UP);
        GlyphPages book = p.getMainHandItem().get(ModComponents.GLYPH_PAGES.get());
        if (book == null || !book.page(book.current()).equals(lantern)) h.fail("a Witch Grimoire should copy the sheet onto a blank page");

        be.setPage(Page.EMPTY);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        use(h, p, SHEET, Direction.UP);
        if (!pageOf(p.getMainHandItem()).isEmpty() || p.getMainHandItem().getCount() != 1) h.fail("a blank sheet gives no copy");
        h.succeed();
    }
}
