package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.PenBenchBlockEntity;
import com.fimkov.witchsatelier.block.PenMaking;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

/**
 * The pen-maker's table: a log goes into the vise as a blank, whittling only ever takes wood off, and the parts put
 * together give an ink pen with that look, made from the items carried, which draws as any ink pen does.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class PenBenchGameTests {
    private static final BlockPos TABLE = new BlockPos(3, 1, 3);

    @SuppressWarnings("removal")
    private static ServerPlayer maker(GameTestHelper h, GameType mode) {
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(TABLE, ModBlocks.PEN_BENCH.get());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(mode);
        Vec3 at = h.absoluteVec(new Vec3(3.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 30);
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        return p;
    }

    private static PenBenchBlockEntity table(GameTestHelper h) {
        return (PenBenchBlockEntity) h.getBlockEntity(TABLE);
    }

    private static byte[] profile(int nib, int grip) {
        byte[] b = new byte[PenLook.SAMPLES];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (i < 4 ? nib : grip);
        return PenLook.round(b);
    }

    /** A survival maker spends a log on the blank and a nugget, a band and a feather on the parts, and gets the pen made. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aPenIsMadeFromTheItemsCarriedWithTheShapeWhittled(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        BlockPos at = h.absolutePos(TABLE);
        p.getInventory().add(new ItemStack(Items.CHERRY_LOG, 2));
        p.getInventory().add(new ItemStack(Items.GOLD_NUGGET, 2));
        p.getInventory().add(new ItemStack(Items.FEATHER, 1));
        h.assertTrue(PenMaking.blank(p, at, "cherry"), "a cherry log sets a blank");
        h.assertTrue(p.getInventory().countItem(Items.CHERRY_LOG) == 1, "the log is taken");
        h.assertTrue(PenMaking.whittle(p, at, profile(80, 200)), "the blank is whittled");
        h.assertTrue(!PenMaking.assemble(p, at, "gold", "leather", "feather"), "no leather: refused");
        h.assertTrue(PenMaking.assemble(p, at, "gold", "gold", "feather"), "made");
        h.assertTrue(p.getInventory().countItem(Items.GOLD_NUGGET) == 0 && p.getInventory().countItem(Items.FEATHER) == 0, "parts are taken");
        ItemStack pen = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModItems.INK_PEN.get())) pen = p.getInventory().getItem(i);
        PenLook look = pen.get(ModComponents.PEN_LOOK.get());
        h.assertTrue(pen.is(ModItems.INK_PEN.get()) && look != null, "an ink pen with a look");
        h.assertTrue(look.wood().equals("cherry") && look.nib().equals("gold") && look.band().equals("gold") && look.end().equals("feather"), "its parts");
        h.assertTrue(Byte.toUnsignedInt(look.profile()[0]) == 80 && Byte.toUnsignedInt(look.profile()[10]) == 200, "its whittled shape");
        h.assertTrue(!table(h).hasBlank(), "the blank has left the vise");
        h.succeed();
    }

    /**
     * The blank is shaped both ways: whittled down and built back up, face by face, but never thinner than a pen can be
     * nor fuller than the blank was; only wood taken off falls to the pile.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void shapingStaysWithinTheBlank(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.CREATIVE);
        BlockPos at = h.absolutePos(TABLE);
        h.assertTrue(PenMaking.blank(p, at, "oak"), "blank");
        h.assertTrue(PenMaking.whittle(p, at, profile(120, 180)), "whittled down");
        int pile = table(h).shavings();
        h.assertTrue(pile > 0, "shavings piled up");
        h.assertTrue(PenMaking.whittle(p, at, profile(200, 250)), "built back up");
        h.assertTrue(table(h).shavings() == pile, "building up makes no shavings");
        byte[] flat = profile(0, 100);
        flat[PenLook.SAMPLES * 2 + 10] = (byte) 255;
        PenMaking.whittle(p, at, flat);
        byte[] now = table(h).profile();
        h.assertTrue(Byte.toUnsignedInt(now[0]) == PenLook.MIN_RADIUS && Byte.toUnsignedInt(now[8]) == 100, "thinned to the least: " + Arrays.toString(now));
        h.assertTrue(Byte.toUnsignedInt(now[PenLook.SAMPLES * 2 + 10]) == 255 && Byte.toUnsignedInt(now[10]) == 100, "each face is its own");
        h.assertTrue(!PenMaking.whittle(p, at, new byte[PenLook.SAMPLES]), "a profile of the wrong length is refused");
        h.succeed();
    }

    /** A dye on the cord is fitted only from a dye carried, kept on the pen, and paid for when it is made; a fresh blank is already turned to the ink pen's shape. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aTasselIsDyed(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        BlockPos at = h.absolutePos(TABLE);
        p.getInventory().add(new ItemStack(Items.CHERRY_LOG));
        p.getInventory().add(new ItemStack(Items.STRING));
        p.getInventory().add(new ItemStack(Items.GOLD_NUGGET));
        h.assertTrue(PenMaking.blank(p, at, "cherry"), "blank");
        h.assertTrue(table(h).untouched() && Arrays.equals(table(h).profile(), PenLook.blank()), "the blank comes turned");
        h.assertTrue(Byte.toUnsignedInt(PenLook.blank()[2]) > Byte.toUnsignedInt(PenLook.blank()[PenLook.SAMPLES - 2]), "a full grip and a slim shaft");
        h.assertTrue(!PenMaking.part(p, at, 3, "blue", 0), "no blue dye, no blue cord");
        p.getInventory().add(new ItemStack(Items.BLUE_DYE));
        h.assertTrue(PenMaking.part(p, at, 3, "blue", 0), "a blue cord");
        h.assertTrue(!PenMaking.part(p, at, 3, "not_a_dye", 0), "an unknown dye is refused");
        h.assertTrue(PenMaking.part(p, at, 2, "tassel", 0) && PenMaking.part(p, at, 0, "gold", 0), "tassel and nib");
        h.assertTrue(PenMaking.assemble(p, at), "made");
        ItemStack pen = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModItems.INK_PEN.get())) pen = p.getInventory().getItem(i);
        PenLook look = pen.get(ModComponents.PEN_LOOK.get());
        h.assertTrue(look != null && look.dye().equals("blue") && look.end().equals("tassel"), "the pen keeps its blue cord");
        h.assertTrue(p.getInventory().countItem(Items.BLUE_DYE) == 0, "the dye is paid for");
        h.succeed();
    }

    /** A natural branch: its twigs snap off one by one, carving takes its bark off, nothing grows back past it, and the pen keeps all that. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aBranchKeepsItsBarkAndTwigs(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        BlockPos at = h.absolutePos(TABLE);
        p.getInventory().add(new ItemStack(Items.OAK_LOG));
        p.getInventory().add(new ItemStack(Items.IRON_NUGGET));
        h.assertTrue(PenMaking.blank(p, at, PenMaking.BRANCH + "oak"), "a branch");
        PenBenchBlockEntity be = table(h);
        int all = PenLook.allTwigs("oak"), n = PenLook.twigsOf("oak").size();
        h.assertTrue(be.branch() && be.untouched() && be.twigs() == all && n >= 2 && n <= 4, "two to four twigs, all on");
        h.assertTrue(PenMaking.part(p, at, 4, "", 0), "the first twig snaps off");
        h.assertTrue(!PenMaking.part(p, at, 4, "", 0), "and only once");
        h.assertTrue(be.twigs() == (all & ~1) && !be.untouched(), "the rest stay");
        byte[] cut = be.profile();
        cut[3] = (byte) PenLook.MIN_RADIUS;
        cut[PenLook.SAMPLES + 3] = (byte) 255;
        h.assertTrue(PenMaking.whittle(p, at, cut), "carved");
        h.assertTrue(Byte.toUnsignedInt(be.profile()[PenLook.SAMPLES + 3]) == Byte.toUnsignedInt(PenLook.branchBlank("oak")[PenLook.SAMPLES + 3]), "nothing builds past the bark");
        PenLook look = be.look();
        h.assertTrue(!look.barkAt(3) && look.barkAt(4) && look.barkAt(PenLook.SAMPLES + 3), "bark off only where it was cut");
        h.assertTrue(PenMaking.part(p, at, 0, "iron", 0) && PenMaking.assemble(p, at), "made");
        ItemStack pen = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModItems.INK_PEN.get())) pen = p.getInventory().getItem(i);
        PenLook made = pen.get(ModComponents.PEN_LOOK.get());
        h.assertTrue(made != null && made.branch() && made.twigs() == (all & ~1) && !made.barkAt(3) && made.barkAt(4), "the pen is the branch as it was left");
        h.succeed();
    }

    /** A band fitted at a place along the body keeps it, and a part the maker does not carry is refused. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aBandSitsWhereItIsSlid(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        BlockPos at = h.absolutePos(TABLE);
        p.getInventory().add(new ItemStack(Items.BIRCH_LOG));
        p.getInventory().add(new ItemStack(Items.COPPER_INGOT));
        p.getInventory().add(new ItemStack(Items.IRON_NUGGET));
        h.assertTrue(PenMaking.blank(p, at, "birch"), "blank");
        h.assertTrue(!PenMaking.part(p, at, 1, "gold", 0.3f), "no gold, no gold band");
        h.assertTrue(PenMaking.part(p, at, 1, "copper", 0.42f), "a copper band");
        h.assertTrue(PenMaking.part(p, at, 0, "iron", 0), "an iron nib");
        h.assertTrue(PenMaking.assemble(p, at), "made");
        ItemStack pen = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModItems.INK_PEN.get())) pen = p.getInventory().getItem(i);
        PenLook look = pen.get(ModComponents.PEN_LOOK.get());
        h.assertTrue(look != null && look.band().equals("copper") && Math.abs(look.bandAt() - 0.42f) < 1e-4, "the band where it was slid");
        h.assertTrue(p.getInventory().countItem(Items.COPPER_INGOT) == 0, "the band is paid for");
        h.succeed();
    }

    /** Away from the table, or naming a part there is not, nothing happens; a player without the log cannot set a blank. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aTableOutOfReachOrAnUnknownPartIsRefused(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        BlockPos at = h.absolutePos(TABLE);
        h.assertTrue(!PenMaking.blank(p, at, "oak"), "no log, no blank");
        p.getInventory().add(new ItemStack(Items.OAK_LOG));
        h.assertTrue(!PenMaking.blank(p, at, "obsidian"), "no such wood");
        h.assertTrue(PenMaking.blank(p, at, "oak"), "the log sets it");
        h.assertTrue(!PenMaking.assemble(p, at, "diamond", "none", "plain"), "no such nib");
        Vec3 far = h.absoluteVec(new Vec3(3.5, 1, 30));
        p.moveTo(far.x, far.y, far.z);
        p.getInventory().add(new ItemStack(Items.IRON_NUGGET));
        h.assertTrue(!PenMaking.assemble(p, at, "iron", "none", "plain"), "out of reach");
        h.succeed();
    }

    /** A made pen is an ink pen: it is a drawing pen, it fills from an inkwell's ink and it draws on the floor. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void aMadePenDrawsAsAnyInkPen(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.SURVIVAL);
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.set(ModComponents.PEN_LOOK.get(), new PenLook("birch", profile(90, 220), "copper", "leather", "tassel"));
        h.assertTrue(InkPenItem.drawingPen(pen), "a drawing pen");
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        p.setItemInHand(InteractionHand.MAIN_HAND, pen);
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(3, 0, 2)), Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 0, 2))).add(0, 0.5, 0));
        double[] line = {c.x(), c.y(), c.x() + 0.3, c.y(), c.x() + 0.3, c.y() + 0.3};
        h.assertTrue(GlyphService.handleDraw(p, plane, line), "it draws");
        h.assertTrue(InkPenItem.loaded(p.getMainHandItem()).amount() < InkPenItem.NIB_CAPACITY, "its ink is spent");
        h.assertTrue(p.getMainHandItem().has(ModComponents.PEN_LOOK.get()), "and keeps its look");
        h.succeed();
    }
}
