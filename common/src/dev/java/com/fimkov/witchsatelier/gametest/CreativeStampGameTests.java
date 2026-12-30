package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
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

    /** A glyph wholly in invisible ink is known as hidden, so its circle and motes stay out of sight; any other is not. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void aGlyphInInvisibleInkIsHidden(GameTestHelper h) {
        for (InkType ink : new InkType[]{InkType.INVISIBLE, InkType.CONJURING}) {
            int y = ink == InkType.INVISIBLE ? 2 : 4;
            for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) h.setBlock(x, y, z, Blocks.STONE);
            ServerPlayer player = witch(h, GameType.CREATIVE);
            InkPenItem.setLoaded(player.getMainHandItem(), ink, InkPenItem.NIB_CAPACITY);
            SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(5, y, 5)), Direction.UP);
            Pt c = plane.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, y, 5))).add(0, 0.5, 0));
            if (!GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, "floatglow_lamp", 100)) h.fail("the stamp should go down");
            List<ActiveSpell> cast = mine(h, player);
            if (cast.isEmpty()) h.fail("the glyph should be cast in " + ink.id + " ink");
            if (cast.get(0).hiddenInk(h.getLevel()) != ink.invisible) h.fail(ink.id + " ink: hidden should be " + ink.invisible);
            if (!InkPenItem.showsHiddenInk(player)) h.fail("a pen in hand should show hidden ink");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (InkPenItem.showsHiddenInk(player)) h.fail("an empty hand should not show hidden ink");
            GlyphService.stop(h.getLevel(), cast.get(0));
        }
        h.succeed();
    }

    /** Beast Repellent keeps beasts off from above as well as along the ground. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aRepellentReachesUpwards(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.CREATIVE);
        SurfacePlane plane = top(h);
        Pt c = middle(h, plane);
        if (!GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, "beast_repellent", 100)) h.fail("the stamp should go down");
        ActiveSpell spell = mine(h, player).get(0);
        Vec3 glyph = spell.program.origin();
        // over the glyph on a floor of its own, higher than the four blocks the old ring reached
        BlockPos high = BlockPos.containing(glyph).above(5);
        for (BlockPos p : BlockPos.betweenClosed(high.offset(-4, -1, -4), high.offset(4, -1, 4))) h.getLevel().setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        var pig = net.minecraft.world.entity.EntityType.PIG.create(h.getLevel());
        pig.moveTo(high.getX() + 0.5, high.getY(), high.getZ() + 0.5, 0, 0);
        pig.setNoAi(false);
        h.getLevel().addFreshEntity(pig);
        h.runAfterDelay(60, () -> {
            double off = Math.hypot(pig.getX() - glyph.x, pig.getZ() - glyph.z);
            pig.discard();
            GlyphService.stop(h.getLevel(), spell);
            for (BlockPos p : BlockPos.betweenClosed(high.offset(-4, -1, -4), high.offset(4, -1, 4))) h.getLevel().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            if (off < 2.5) h.fail("the pig over the glyph should be driven off, is " + off + " away");
            h.succeed();
        });
    }

    /** No spell shoves a player in creative flight; the same player on foot is shoved. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void creativeFlightIsNotPushed(GameTestHelper h) {
        ServerPlayer player = witch(h, GameType.CREATIVE);
        Vec3 push = new Vec3(0.3, 0, 0);
        player.getAbilities().flying = false;
        if (com.fimkov.witchsatelier.spell.SpellHits.shove(player, push).lengthSqr() < 0.01) h.fail("on foot the push should be felt");
        player.getAbilities().flying = true;
        if (com.fimkov.witchsatelier.spell.SpellHits.shove(player, push).lengthSqr() > 0) h.fail("in creative flight it should not");
        h.succeed();
    }

    /** An open stamp lies inert until one stroke over its gap closes the ring; then it is read and cast. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void anOpenStampWaitsForTheRingToBeClosed(GameTestHelper h) {
        floor(h);
        ServerPlayer player = witch(h, GameType.CREATIVE);
        // a raised block of its own, so no neighbouring test's ink lies on the same plane
        for (int x = 2; x <= 8; x++) for (int z = 2; z <= 8; z++) h.setBlock(x, 3, z, Blocks.STONE);
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(new BlockPos(5, 3, 5)), Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(h.absolutePos(new BlockPos(5, 3, 5))).add(0, 0.5, 0));
        float scale = 1.5f;
        if (!GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), scale, "lantern", 100, true))
            h.fail("an open stamp should go down");
        if (!mine(h, player).isEmpty()) h.fail("an open stamp must not cast before its ring is closed");
        double rr = GlyphLibrary.OUTER_RADIUS * scale;
        java.util.List<double[]> close = new java.util.ArrayList<>();
        double[] arc = new double[2 * 25];
        for (int i = 0; i < 25; i++) {
            double a = Math.toRadians(GlyphStamp.OPEN_GAP_AT_DEG - 34 + i * 68 / 24.0);
            arc[i * 2] = c.x() + Math.cos(a) * rr;
            arc[i * 2 + 1] = c.y() + Math.sin(a) * rr;
        }
        close.add(arc);
        GlyphService.handleStamp(player, plane, close, 100, GlyphService.REACH + 1 + rr);
        if (mine(h, player).isEmpty()) h.fail("closing the ring should cast the glyph");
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
        // tests next door may have ink on the same plane
        var before = GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 3);
        if (GlyphStamp.stampBlock(player, plane, c.x(), c.y(), (float) (Math.PI / 2), 1.5f, "lantern", 100))
            h.fail("a survival player's stamp must be refused");
        if (!GlyphLevelData.get(h.getLevel()).near(plane, c.x(), c.y(), 3).equals(before)) h.fail("a refused stamp must leave no ink");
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
