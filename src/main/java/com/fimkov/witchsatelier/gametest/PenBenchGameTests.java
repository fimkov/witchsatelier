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
        return b;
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

    /** A knife only takes wood off: a fuller shape leaves the blank as it is, and no place goes thinner than a pen can be. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void whittlingOnlyTakesWoodOff(GameTestHelper h) {
        ServerPlayer p = maker(h, GameType.CREATIVE);
        BlockPos at = h.absolutePos(TABLE);
        h.assertTrue(PenMaking.blank(p, at, "oak"), "blank");
        PenMaking.whittle(p, at, profile(120, 180));
        h.assertTrue(!PenMaking.whittle(p, at, profile(200, 250)), "a fuller shape takes nothing");
        PenMaking.whittle(p, at, profile(0, 100));
        byte[] now = table(h).profile();
        h.assertTrue(Byte.toUnsignedInt(now[0]) == PenLook.MIN_RADIUS && Byte.toUnsignedInt(now[8]) == 100, "thinned to the least: " + Arrays.toString(now));
        h.assertTrue(table(h).shavings() > 0, "shavings piled up");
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
