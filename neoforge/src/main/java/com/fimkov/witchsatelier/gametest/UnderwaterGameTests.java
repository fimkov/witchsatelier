package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Underwater;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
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

/** No one draws with their eyes under water, on a page or on a block, dry or not; up out of it, they draw again. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class UnderwaterGameTests {
    private static final float[] LINE = {-0.3f, 0f, 0f, 0f, 0.3f, 0f};

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        player.moveTo(at.x, at.y, at.z, -90, 40);
        player.getInventory().clearContent();
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        return player;
    }

    private static void flood(GameTestHelper h, boolean water) {
        for (int y = 1; y <= 2; y++) h.setBlock(new BlockPos(2, y, 2), water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aPageTakesNoInkUnderWater(GameTestHelper h) {
        ServerPlayer player = witch(h);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.PAPER));
        flood(h, true);
        if (!Underwater.eyesIn(player)) h.fail("the eyes should be under water");
        PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, LINE);
        if (player.getOffhandItem().has(ModComponents.GLYPH_PAGES.get())) h.fail("nothing should be drawn under water");
        flood(h, false);
        if (Underwater.eyesIn(player)) h.fail("out of the water the eyes are dry");
        PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, LINE);
        if (!player.getOffhandItem().has(ModComponents.GLYPH_PAGES.get())) h.fail("up out of the water the stroke should be drawn");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aDryFaceIsOutOfReachFromUnderWater(GameTestHelper h) {
        BlockPos stone = new BlockPos(3, 1, 2);
        h.setBlock(stone, Blocks.STONE);
        ServerPlayer player = witch(h);
        BlockPos abs = h.absolutePos(stone);
        SurfacePlane plane = SurfacePlane.of(abs, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(abs).add(0, 0.5, 0));
        double[] line = new double[22];
        for (int i = 0; i < 11; i++) { line[i * 2] = c.x() - 0.3 + i * 0.06; line[i * 2 + 1] = c.y(); }
        // what an earlier test left lying at this place is not what is asked about
        GlyphService.eraseArea(h.getLevel(), Vec3.atCenterOf(abs), 3);
        flood(h, true);
        // the face above the water line is dry, but the hand comes from under it
        GlyphService.handleDraw(player, plane, line);
        if (!GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 1).isEmpty()) h.fail("no ink should be laid from under water");
        flood(h, false);
        GlyphService.handleDraw(player, plane, line);
        if (GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 1).isEmpty()) h.fail("out of the water the line should be drawn");
        h.succeed();
    }
}
