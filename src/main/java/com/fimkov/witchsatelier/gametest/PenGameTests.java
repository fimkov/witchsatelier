package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A page is drawn on with a pen that is only carried: the off hand's first, then the main hand, the hotbar, the rest. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class PenGameTests {
    private static final float[] LINE = {-0.3f, 0f, 0f, 0f, 0.3f, 0f};

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        player.moveTo(at.x, at.y, at.z, -90, 0);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        return player;
    }

    private static ItemStack pen(InkType ink) {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, ink, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    private static int nib(ItemStack pen) {
        LoadedInk l = InkPenItem.loaded(pen);
        return l == null ? 0 : l.amount();
    }

    private static GlyphPages.PageStroke lastStroke(GameTestHelper h, ItemStack page) {
        GlyphPages gp = page.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.page(0).strokes().isEmpty()) h.fail("the stroke should be drawn on the page");
        var strokes = gp.page(0).strokes();
        return strokes.get(strokes.size() - 1);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aPenCappedWithItsInkCannotDraw(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack capped = InkPenItem.withInkAttached();
        // with ink to hand, and in either hand, the capped pen still draws nothing
        player.getInventory().setItem(5, new ItemStack(ModItems.INKWELL.get()));
        player.setItemInHand(InteractionHand.MAIN_HAND, capped);
        if (InkSupply.of(player) != null) h.fail("a capped pen should give no ink to draw on the world");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
        if (InkPenItem.pagePenSlot(player) >= 0) h.fail("a capped pen should not be the page's pen");
        if (InkSupply.forPage(player) != null) h.fail("a capped pen should give no ink to draw on a page");
        PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, LINE);
        GlyphPages gp = player.getOffhandItem().get(ModComponents.GLYPH_PAGES.get());
        if (gp != null && !gp.page(0).strokes().isEmpty()) h.fail("a capped pen should draw no stroke on a page");
        var hit = new net.minecraft.world.phys.BlockHitResult(h.absoluteVec(new Vec3(2.5, 1, 2.5)), net.minecraft.core.Direction.UP,
                h.absolutePos(new net.minecraft.core.BlockPos(2, 0, 2)), false);
        var result = capped.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        if (result != net.minecraft.world.InteractionResult.FAIL || player.isUsingItem()) h.fail("a capped pen should refuse to draw on a surface");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void pullingTheInkOffGivesThePenAndOneInk(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack capped = InkPenItem.withInkAttached();
        player.setItemInHand(InteractionHand.MAIN_HAND, capped);
        var use = capped.use(h.getLevel(), player, InteractionHand.MAIN_HAND);
        if (!use.getResult().consumesAction() || !player.isUsingItem()) h.fail("using a capped pen in the air should start pulling the ink off");
        if (capped.getUseDuration(player) != InkPenItem.DETACH_TICKS) h.fail("the pull should take " + InkPenItem.DETACH_TICKS + " ticks");
        ItemStack left = capped.finishUsingItem(h.getLevel(), player);
        player.stopUsingItem();
        if (InkPenItem.inkAttached(left) || InkPenItem.inkAttached(player.getMainHandItem())) h.fail("the pen should be plain once the ink is off");
        if (!(player.getMainHandItem().getItem() instanceof InkPenItem)) h.fail("the pen should stay in the hand");
        ItemStack vial = player.getOffhandItem();
        if (!vial.is(ModItems.INK_VIAL.get()) || vial.getCount() != 1) h.fail("the vial should come into the free hand, got " + vial);
        int vials = player.getInventory().countItem(ModItems.INK_VIAL.get());
        if (vials != 1) h.fail("exactly one vial should come off, got " + vials);
        LoadedInk held = InkwellItem.contents(vial);
        if (held == null || held.type() != InkType.CONJURING || held.amount() != InkVialBlock.CAPACITY || InkwellItem.fillLevel(vial) != 3)
            h.fail("the vial should come off full of conjuring ink, got " + held);
        // the pen draws at once out of the vial, on the world and on a page
        InkSupply supply = InkSupply.of(player);
        if (supply == null || supply.available() != InkVialBlock.CAPACITY) h.fail("the plain pen should draw from the vial");
        else supply.consume(8);
        if (InkwellItem.contents(vial).amount() != InkVialBlock.CAPACITY - 8 - InkPenItem.NIB_CAPACITY) h.fail("drawing should dip into the vial, left " + InkwellItem.contents(vial));
        // with the other hand full, the vial goes into the inventory
        ItemStack again = InkPenItem.withInkAttached();
        player.setItemInHand(InteractionHand.MAIN_HAND, again);
        InkPenItem.detach(player, again);
        if (!again.has(ModComponents.PEN_LOOK.get())) h.fail("the pen should stay the Stranger's own under the ball");
        if (player.getInventory().countItem(ModItems.INK_VIAL.get()) != 2) h.fail("a second vial should go into the inventory");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aCarriedPenDrawsTheOffHandsFirst(GameTestHelper h) {
        ServerPlayer player = witch(h);
        Inventory inv = player.getInventory();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        ItemStack deep = pen(InkType.LASTING), hotbar = pen(InkType.WATERPROOF), off = pen(InkType.CONJURING);

        inv.setItem(20, deep);
        if (InkPenItem.pagePenSlot(player) != 20) h.fail("a pen deep in the inventory should be found, got slot " + InkPenItem.pagePenSlot(player));
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 0, LINE);
        if (lastStroke(h, player.getMainHandItem()).ink() != InkType.LASTING) h.fail("the carried pen's ink should be drawn");
        if (nib(deep) >= InkPenItem.NIB_CAPACITY) h.fail("the carried pen should spend its ink");

        inv.setItem(3, hotbar);
        if (InkPenItem.pagePenSlot(player) != 3) h.fail("a pen on the hotbar should come before one deeper in");
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 0, LINE);
        if (lastStroke(h, player.getMainHandItem()).ink() != InkType.WATERPROOF) h.fail("the hotbar pen should draw");

        player.setItemInHand(InteractionHand.OFF_HAND, off);
        if (InkPenItem.pagePenSlot(player) != Inventory.SLOT_OFFHAND) h.fail("the off hand's pen should come first");
        int deepLeft = nib(deep), hotbarLeft = nib(hotbar);
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 0, LINE);
        if (lastStroke(h, player.getMainHandItem()).ink() != InkType.CONJURING) h.fail("the off hand's pen should draw");
        if (nib(off) >= InkPenItem.NIB_CAPACITY) h.fail("the off hand's pen should spend its ink");
        if (nib(deep) != deepLeft || nib(hotbar) != hotbarLeft) h.fail("only the pen that drew should spend ink");
        if (InkSupply.forPage(player).penHand != InteractionHand.OFF_HAND) h.fail("the page pen should be the off hand's");

        // the page in the off hand: the main hand's pen comes before the hotbar's
        ItemStack page = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, page);
        inv.selected = 5;
        ItemStack main = pen(InkType.INVISIBLE);
        inv.setItem(5, main);
        if (InkPenItem.pagePenSlot(player) != 5) h.fail("the main hand's pen should come before the hotbar's, got " + InkPenItem.pagePenSlot(player));
        PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, LINE);
        if (lastStroke(h, player.getOffhandItem()).ink() != InkType.INVISIBLE) h.fail("the main hand's pen should draw on the off hand's page");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void noPenAnywhereDrawsNothing(GameTestHelper h) {
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        player.getInventory().setItem(12, new ItemStack(ModItems.INKWELL.get()));
        if (InkPenItem.pagePenSlot(player) != -1 || InkSupply.forPage(player) != null) h.fail("there is no pen to find");
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 0, LINE);
        if (player.getMainHandItem().has(ModComponents.GLYPH_PAGES.get())) h.fail("without a pen nothing should be drawn");
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.OPEN);
        if (DrawingPoses.state(player) != null) h.fail("without a pen no one should be seen drawing");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void theDrawingPoseEndsWhenThePenIsPutAway(GameTestHelper h) {
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        player.getInventory().setItem(30, pen(InkType.CONJURING));
        h.startSequence()
                .thenExecute(() -> {
                    DrawingPoses.handle(player, InteractionHand.OFF_HAND, DrawingPoses.STROKING);
                    Byte s = DrawingPoses.state(player);
                    if (s == null || s != DrawingPoses.STROKING) h.fail("a player drawing with a carried pen should be seen drawing");
                    player.getInventory().setItem(30, ItemStack.EMPTY);
                    DrawingPoses.check(player);
                })
                .thenExecuteAfter(1, () -> {
                    if (DrawingPoses.state(player) != null) h.fail("with the pen put away the pose should end");
                    player.getInventory().setItem(8, pen(InkType.CONJURING));
                    DrawingPoses.handle(player, InteractionHand.OFF_HAND, DrawingPoses.OPEN);
                    DrawingPoses.handle(player, InteractionHand.OFF_HAND, DrawingPoses.NONE);
                    if (DrawingPoses.state(player) != null) h.fail("closing the screen should end the pose");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aBookReadIsSeenReadAndAPageNotABook(GameTestHelper h) {
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WRITTEN_BOOK));
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.READING);
        Byte s = DrawingPoses.state(player);
        if (s == null || s != DrawingPoses.READING) h.fail("a player reading a written book should be seen reading");
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.TURN_ON);
        if (DrawingPoses.state(player) != DrawingPoses.READING) h.fail("a page turned should leave the reading as it was");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        DrawingPoses.check(player);
        if (DrawingPoses.state(player) != null) h.fail("with the book put away the reading should end");
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.READING);
        if (DrawingPoses.state(player) != null) h.fail("a sheet of paper is not read like a book");
        h.succeed();
    }
    /**
     * An old grimoire is only read: a stroke or a rub sent from its screen with a pen carried lays and takes no ink, and
     * the pen is not raised over it; holding it open is reading.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void anOldGrimoireIsReadNotDrawnIn(GameTestHelper h) {
        ServerPlayer player = witch(h);
        ItemStack book = com.fimkov.witchsatelier.glyph.page.GlyphLibrary.grimoireBook(net.minecraft.util.RandomSource.create(5), 3, "lantern");
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        ItemStack pen = pen(InkType.CONJURING);
        player.setItemInHand(InteractionHand.OFF_HAND, pen);
        GlyphPages before = player.getMainHandItem().get(ModComponents.GLYPH_PAGES.get());
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 0, LINE);
        PageService.handleStroke(player, InteractionHand.MAIN_HAND, 1, LINE);
        PageService.handleRub(player, InteractionHand.MAIN_HAND, 0, LINE, PageService.RUB_RADIUS);
        if (!java.util.Objects.equals(before, player.getMainHandItem().get(ModComponents.GLYPH_PAGES.get())))
            h.fail("a click or a rub on an old grimoire's page should change nothing on it");
        if (nib(player.getOffhandItem()) != InkPenItem.NIB_CAPACITY) h.fail("the pen should spend no ink on an old grimoire");
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.STROKING);
        Byte s = DrawingPoses.state(player);
        if (s != null) h.fail("no one should be seen drawing in an old grimoire, got " + s);
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.READING);
        s = DrawingPoses.state(player);
        if (s == null || s != DrawingPoses.READING) h.fail("an old grimoire held open should be read");
        DrawingPoses.handle(player, InteractionHand.MAIN_HAND, DrawingPoses.NONE);
        h.succeed();
    }
}
