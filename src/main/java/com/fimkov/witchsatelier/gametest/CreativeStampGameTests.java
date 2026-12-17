package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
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

import java.util.List;

/**
 * The creative glyph stamp lays a whole library glyph through the drawing path, so it is read and cast as a drawn one
 * is, and only for a player in creative mode.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class CreativeStampGameTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h, GameType mode) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.setGameMode(mode);
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 5.5));
        player.moveTo(at.x, at.y, at.z, -90, 30);
        player.setDeltaMovement(Vec3.ZERO);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        return player;
    }

    private static ItemStack blankPaper() {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1));
        return paper;
    }

    private static List<ActiveSpell> mine(GameTestHelper h, ServerPlayer player) {
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> player.getUUID().equals(s.caster)).toList();
    }

    private static SurfacePlane top(GameTestHelper h) {
        return SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
    }

    private static Pt middle(GameTestHelper h, SurfacePlane plane) {
        return plane.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 0, 5))).add(0, 0.5, 0));
    }

    /** A creative stamp on the floor goes down as ink and is read: its glyph starts its spell. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aCreativeStampOnTheFloorIsInkedAndCast(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.CREATIVE);
        SurfacePlane plane = top(h);
        Pt c = middle(h, plane);
        if (!GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, "lantern", 100))
            h.fail("a creative player's stamp should go down");
        int strokes = GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 3).size();
        if (strokes < 2) h.fail("the stamp should lay the glyph's strokes, got " + strokes);
        if (mine(h, player).isEmpty()) h.fail("the stamped glyph should be read and cast");
        h.succeed();
    }

    /** The server takes no stamp from a player out of creative mode, on the world or on a page. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aStampFromASurvivalPlayerIsRefused(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.SURVIVAL);
        // a raised block of its own, so no neighbouring test's ink lies on the same plane
        h.setBlock(5, 2, 5, Blocks.STONE);
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(5, 2, 5)), Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 2, 5))).add(0, 0.5, 0));
        if (GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, "lantern", 100))
            h.fail("a survival player's stamp must be refused");
        if (!GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 3).isEmpty()) h.fail("a refused stamp must leave no ink");
        player.setItemInHand(InteractionHand.OFF_HAND, blankPaper());
        if (GlyphStamp.stampPage(player, InteractionHand.OFF_HAND, 0, null, "lantern", 0, 0, 1, 100))
            h.fail("a survival player's page stamp must be refused");
        GlyphPages gp = player.getOffhandItem().get(ModComponents.GLYPH_PAGES.get());
        if (gp != null && !gp.page(0).isEmpty()) h.fail("a refused stamp must leave the page blank");
        if (InkPenItem.loaded(player.getMainHandItem()).amount() != InkPenItem.NIB_CAPACITY) h.fail("a refused stamp must cost no ink");
        h.succeed();
    }

    /** A stamp on a page in hand is read whole as a drawn glyph: the page's spell wakes. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aCreativeStampOnAPageIsReadAndCast(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.CREATIVE);
        player.setItemInHand(InteractionHand.OFF_HAND, blankPaper());
        if (!GlyphStamp.stampPage(player, InteractionHand.OFF_HAND, 0, null, "lantern", 0.05f, -0.05f, 0.9f, 100))
            h.fail("a creative player's page stamp should go down");
        if (mine(h, player).isEmpty()) h.fail("the stamped page should cast its glyph");
        h.succeed();
    }

    /** Unknown glyphs and sizes out of bounds are refused even in creative mode. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aStampOfNoGlyphOrNoSizeIsRefused(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.CREATIVE);
        player.setItemInHand(InteractionHand.OFF_HAND, blankPaper());
        if (GlyphStamp.stampPage(player, InteractionHand.OFF_HAND, 0, null, "no_such_glyph", 0, 0, 1, 100)) h.fail("an unknown glyph must be refused");
        if (GlyphStamp.stampPage(player, InteractionHand.OFF_HAND, 0, null, "lantern", 0, 0, 40, 100)) h.fail("a huge stamp must be refused");
        if (GlyphStamp.stampPage(player, InteractionHand.OFF_HAND, 0, null, "lantern", Float.NaN, 0, 1, 100)) h.fail("a stamp nowhere must be refused");
        h.succeed();
    }
}
