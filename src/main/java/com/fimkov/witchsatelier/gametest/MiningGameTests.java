package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.page.ToolGlyphs;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.Mining;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.util.TimedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** The earthworks (see {@link Mining}): what each one breaks, packs or stretches, its drops, and what it must not touch. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class MiningGameTests {
    private MiningGameTests() {}

    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) h.setBlock(p, b);
    }

    /** The middle of a block's north face as a plane and its uv point. */
    private static Object[] north(GameTestHelper h, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        SurfacePlane plane = SurfacePlane.of(abs, Direction.NORTH);
        return new Object[]{plane, plane.toUV(Vec3.atCenterOf(abs).add(0, 0, -0.5))};
    }

    private static Object[] top(GameTestHelper h, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        SurfacePlane plane = SurfacePlane.of(abs, Direction.UP);
        return new Object[]{plane, plane.toUV(Vec3.atCenterOf(abs).add(0, 0.5, 0))};
    }

    static GlyphSketch wallBreaker(Pt c, double r) {
        return new GlyphSketch(c, r).ring(0, 362).sigil(Sigil.EARTH, r * 0.6)
                .signs(SignType.COLUMN, 2, Orientation.OUTWARD, r * 0.34, 0)
                .signs(SignType.CRUSH, 2, Orientation.OUTWARD, r * 0.34, 90);
    }

    /** The ground these tests work on (an 11 by 11 floor and what stands on it), with a margin: not a neighbouring test's. */
    private static AABB area(GameTestHelper h) {
        return new AABB(Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)), Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(11, 7, 11)))).inflate(2);
    }

    private static int count(GameTestHelper h, Item item) {
        AABB box = area(h);
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, box)) if (e.getItem().is(item)) n += e.getItem().getCount();
        return n;
    }

    private static void clearItems(GameTestHelper h) {
        AABB box = area(h);
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, box)) e.discard();
    }

    @GameTest(template = "empty")
    public static void earthworkGlyphsReadAsThemselves(GameTestHelper h) {
        Map<String, Form> want = Map.of("wall_breaker", Form.BORE, "breakers_stair", Form.STAIR, "vein_unravelling", Form.VEIN,
                "shoring_seal", Form.SHORE, "boulder_stretch_rope", Form.ROPE, "stone_breaker", Form.CRUSH, "sand_cage", Form.MANIFEST,
                "pitfall", Form.CRUSH, "wall_bend", Form.PULL, "quickening_soil", Form.MANIFEST);
        List<GlyphLibrary.Recipe> all = new java.util.ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        for (var e : want.entrySet()) {
            var recipe = GlyphLibrary.byName(e.getKey());
            for (int seed = 1; seed <= 3; seed++) {
                var page = GlyphLibrary.draw(recipe, RandomSource.create(seed), false, InkType.CONJURING);
                var r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK);
                if (!GlyphLibrary.readsAs(recipe, r)) h.fail(e.getKey() + " should read as itself (seed " + seed + "): " + r.describe());
                for (var other : all) if (other != recipe && GlyphLibrary.readsAs(other, r)) h.fail(e.getKey() + " also reads as " + other.name());
                var program = SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(0, 0, 1)), Vec3.ZERO, 1, 1, 1, 0);
                if (program.form() != e.getValue()) h.fail(e.getKey() + " should work as " + e.getValue() + ": " + program.summary());
            }
        }
        if (GlyphLibrary.VOLUMES.stream().noneMatch(v -> v.id().equals("earthworks") && v.entries().contains("wall_breaker")))
            h.fail("the Earthworks volume should teach the Wall Breaker");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void wallBreakerBoresAndDropsAsAPlainPick(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 0, 10, Blocks.STONE);
        fill(h, 2, 1, 2, 8, 5, 10, Blocks.STONE);
        h.setBlock(5, 2, 5, Blocks.IRON_ORE);
        h.setBlock(5, 1, 4, Blocks.OBSIDIAN);
        clearItems(h);
        Object[] w = north(h, new BlockPos(5, 2, 2));
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) w[0], wallBreaker((Pt) w[1], 1.0).strokes, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 9)))
                .thenExecuteAfter(5, () -> {
                    for (int z = 2; z <= 9; z++) h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, z));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 2, 10));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 1, 2));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 1, 3));
                    // two Crush signs do not break obsidian, and the line behind it stays
                    h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(5, 1, 4));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 1, 5));
                    // a walkway: nothing beside or above it
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 2, 4));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 3, 4));
                    if (count(h, Items.RAW_IRON) != 1) h.fail("the ore should drop one raw iron, as a plain pick takes it: " + count(h, Items.RAW_IRON));
                    if (count(h, Items.COBBLESTONE) != 9) h.fail("stone should drop as cobblestone: " + count(h, Items.COBBLESTONE));
                    if (count(h, Items.STONE) != 0 || count(h, Items.IRON_ORE) != 0) h.fail("no silk touch");
                })
                .thenExecute(() -> {
                    // mined stone is taken, not dust: Integration has nothing to put back
                    Object[] t = top(h, new BlockPos(5, 0, 1));
                    var integration = new GlyphSketch((Pt) t[1], 1.2).ring(0, 362).sigil(Sigil.EARTH, 0.8)
                            .signs(SignType.CRUSH, 4, Orientation.INWARD, 0.45, 45);
                    GlyphService.inscribe(h.getLevel(), (SurfacePlane) t[0], integration.strokes, null);
                })
                .thenExecuteAfter(5, () -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 4)))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void boreLeavesBlockEntitiesAndUnbreakables(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 0, 10, Blocks.STONE);
        fill(h, 2, 1, 2, 8, 5, 10, Blocks.STONE);
        h.setBlock(5, 2, 4, Blocks.CHEST);
        h.setBlock(5, 1, 3, Blocks.BEDROCK);
        Object[] w = north(h, new BlockPos(5, 2, 2));
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) w[0], wallBreaker((Pt) w[1], 1.0).strokes, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 3)))
                .thenExecuteAfter(20, () -> {
                    h.assertBlockPresent(Blocks.CHEST, new BlockPos(5, 2, 4));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 2, 5));
                    h.assertBlockPresent(Blocks.BEDROCK, new BlockPos(5, 1, 3));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 1, 4));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 1, 2));
                })
                .thenSucceed();
    }

    /** A stand-in claim mod for tests: refuses break events inside {@link #CLAIMED} (null: no claim). */
    private static volatile AABB CLAIMED;
    private static final java.util.concurrent.atomic.AtomicBoolean CLAIM_MOD = new java.util.concurrent.atomic.AtomicBoolean();

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void boreAsksClaimMods(GameTestHelper h) {
        if (CLAIM_MOD.compareAndSet(false, true)) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) -> {
                var box = CLAIMED;
                if (box != null && box.contains(Vec3.atCenterOf(e.getPos()))) e.setCanceled(true);
            });
        }
        fill(h, 0, 0, 0, 10, 0, 10, Blocks.STONE);
        fill(h, 2, 1, 2, 8, 5, 10, Blocks.STONE);
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(h.absoluteVec(new Vec3(5.5, 1, 0.5)));
        // the back half of the bore lies in someone else's claim
        BlockPos from = h.absolutePos(new BlockPos(0, 0, 6));
        CLAIMED = new AABB(from.getX(), from.getY(), from.getZ(), from.getX() + 11, from.getY() + 8, from.getZ() + 5);
        Object[] w = north(h, new BlockPos(5, 3, 2));
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) w[0], wallBreaker((Pt) w[1], 1.0).strokes, player);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 3, 5)))
                .thenExecuteAfter(20, () -> {
                    CLAIMED = null;
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 3, 6));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 2, 7));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void breakersStairStepsDown(GameTestHelper h) {
        fill(h, 2, 0, 2, 8, 7, 10, Blocks.STONE);
        Object[] w = north(h, new BlockPos(5, 5, 2));
        var stair = new GlyphSketch((Pt) w[1], 1.0).ring(0, 362).sigil(Sigil.EARTH, 0.6)
                .signs(SignType.CRUSH, 2, Orientation.OUTWARD, 0.34, 0)
                .signs(SignType.COLUMN, 1, Orientation.OUTWARD, 0.34, 90)
                .signs(SignType.DIRECTION, 1, Orientation.OUTWARD, 0.34, 270);
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) w[0], stair.strokes, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 1, 5)))
                .thenExecuteAfter(10, () -> {
                    // step k: in k, down k, from the block below the glyph, three high
                    for (int k = 0; k <= 3; k++) for (int y = 0; y < 3; y++) h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 4 - k + y, 2 + k));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 0, 5));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 4, 5));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 3, 3));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void veinUnravelsOnlyItsSeam(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 1, 10, Blocks.STONE);
        h.setBlock(5, 1, 5, Blocks.IRON_ORE);
        h.setBlock(6, 1, 5, Blocks.IRON_ORE);
        h.setBlock(7, 2, 6, Blocks.IRON_ORE);
        h.setBlock(7, 3, 6, Blocks.IRON_ORE);
        h.setBlock(2, 1, 2, Blocks.IRON_ORE);
        clearItems(h);
        Object[] t = top(h, new BlockPos(5, 1, 5));
        var vein = new GlyphSketch((Pt) t[1], 1.0).ring(0, 362).sigil(Sigil.EARTH, 0.6)
                .signs(SignType.BEND, 2, Orientation.OUTWARD, 0.34, 0)
                .signs(SignType.CRUSH, 2, Orientation.OUTWARD, 0.34, 90);
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) t[0], vein.strokes, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(7, 3, 6)))
                .thenExecuteAfter(5, () -> {
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 1, 5));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(6, 1, 5));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(7, 2, 6));
                    h.assertBlockPresent(Blocks.IRON_ORE, new BlockPos(2, 1, 2));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 1, 5));
                    if (count(h, Items.RAW_IRON) != 4) h.fail("four ores, four raw iron: " + count(h, Items.RAW_IRON));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void deepslateOresNeedAThirdCrush(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 1, 10, Blocks.STONE);
        h.setBlock(5, 1, 5, Blocks.DEEPSLATE_IRON_ORE);
        h.setBlock(6, 1, 5, Blocks.DEEPSLATE_IRON_ORE);
        Object[] t = top(h, new BlockPos(5, 1, 5));
        var vein = new GlyphSketch((Pt) t[1], 1.0).ring(0, 362).sigil(Sigil.EARTH, 0.6)
                .signs(SignType.BEND, 2, Orientation.OUTWARD, 0.34, 0)
                .signs(SignType.CRUSH, 2, Orientation.OUTWARD, 0.34, 90);
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) t[0], vein.strokes, null);
        h.startSequence()
                .thenExecuteAfter(20, () -> {
                    h.assertBlockPresent(Blocks.DEEPSLATE_IRON_ORE, new BlockPos(5, 1, 5));
                    h.assertBlockPresent(Blocks.DEEPSLATE_IRON_ORE, new BlockPos(6, 1, 5));
                    h.assertTrue(Mining.maxHardness(2) < 4.5f && Mining.maxHardness(3) >= 4.5f, "deepslate ores are the third Crush's");
                    h.assertTrue(Mining.maxHardness(4) >= 50f && Mining.maxHardness(3) < 50f, "obsidian is the fourth Crush's");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void shoringSealPacksLooseGround(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 0, 10, Blocks.STONE);
        h.setBlock(2, 1, 5, Blocks.GRAVEL);
        h.setBlock(8, 1, 5, Blocks.SAND);
        h.setBlock(5, 1, 8, Blocks.RED_SAND);
        h.setBlock(5, 1, 2, Blocks.WHITE_CONCRETE_POWDER);
        h.setBlock(7, 1, 7, Blocks.SUSPICIOUS_SAND);
        Object[] t = top(h, new BlockPos(5, 0, 5));
        var shoring = new GlyphSketch((Pt) t[1], 1.0).ring(0, 362).sigil(Sigil.EARTH, 0.6)
                .signs(SignType.CONVERGENCE, 4, Orientation.OUTWARD, 0.34, 45);
        GlyphService.inscribe(h.getLevel(), (SurfacePlane) t[0], shoring.strokes, null);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.SANDSTONE, new BlockPos(8, 1, 5)))
                .thenExecuteAfter(10, () -> {
                    h.assertBlockPresent(Blocks.COBBLESTONE, new BlockPos(2, 1, 5));
                    h.assertBlockPresent(Blocks.RED_SANDSTONE, new BlockPos(5, 1, 8));
                    h.assertBlockPresent(Blocks.WHITE_CONCRETE, new BlockPos(5, 1, 2));
                    // its find is inside: a block entity is never touched
                    h.assertBlockPresent(Blocks.SUSPICIOUS_SAND, new BlockPos(7, 1, 7));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void stretchRopeBridgesAGapForAWhile(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 0, 3, Blocks.STONE);
        h.setBlock(5, 0, 10, Blocks.STONE);
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.moveTo(h.absoluteVec(new Vec3(5.5, 1, 1.5)), 0, 0);
        player.setYRot(0);
        player.setXRot(0);
        Object[] t = top(h, new BlockPos(5, 0, 2));
        var rope = new GlyphSketch((Pt) t[1], 0.8).ring(0, 362).sigil(Sigil.EARTH, 0.5)
                .signs(SignType.WEAVE, 1, Orientation.OUTWARD, 0.3, 90);
        // a single sign is lopsided and misfires now and then (as the canon's lone Weave may): draw it again if so
        Runnable[] draw = new Runnable[1];
        int[] tries = {0};
        draw[0] = () -> {
            GlyphService.eraseArea(h.getLevel(), h.absoluteVec(new Vec3(5.5, 1, 2.5)), 1.5);
            GlyphService.inscribe(h.getLevel(), (SurfacePlane) t[0], rope.strokes, player);
            h.runAfterDelay(12, () -> {
                if (h.getBlockState(new BlockPos(5, 0, 4)).isAir() && ++tries[0] < 5) draw[0].run();
            });
        };
        draw[0].run();
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 0, 9)))
                .thenExecuteAfter(5, () -> {
                    for (int z = 4; z <= 9; z++) {
                        h.assertBlockPresent(Blocks.STONE, new BlockPos(5, 0, z));
                        h.assertTrue(TimedBlocks.isTemporary(h.getLevel(), h.absolutePos(new BlockPos(5, 0, z)), Blocks.STONE.defaultBlockState()),
                                "the ribbon is conjured stone, gone in a while");
                    }
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(4, 0, 6));
                })
                .thenSucceed();
    }

    private static ItemStack toolWith(Item item, String recipe) {
        ItemStack tool = new ItemStack(item);
        var page = GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(3), false, InkType.CONJURING);
        tool.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(page), 0));
        return tool;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void pickaxeGlyphFiresAndWearsOff(GameTestHelper h) {
        fill(h, 0, 0, 0, 10, 0, 10, Blocks.STONE);
        fill(h, 1, 1, 3, 9, 6, 10, Blocks.STONE);
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(h.absoluteVec(new Vec3(5.5, 1, 1.5)));
        ItemStack pick = toolWith(Items.IRON_PICKAXE, "wall_breaker");
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        if (PageKind.of(pick) != PageKind.TOOL || !ToolGlyphs.carries(pick)) h.fail("a pickaxe head is a canvas for earthworks");
        BlockPos face = h.absolutePos(new BlockPos(5, 3, 3));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(face).add(0, 0, -0.5), Direction.NORTH, face, false);
        if (!ToolGlyphs.fire(player, InteractionHand.MAIN_HAND, hit)) h.fail("the glyph on the pick should fire");
        if (ToolGlyphs.wearOf(pick) != 1) h.fail("one cast, one step of wear");
        if (ToolGlyphs.fire(player, InteractionHand.MAIN_HAND, hit)) h.fail("the pick should cool down between casts");
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 3, 6)))
                .thenExecuteAfter(10, () -> {
                    // a full head is a big ring: a passage three across
                    for (int x = 4; x <= 6; x++) for (int y = 2; y <= 4; y++) h.assertBlockPresent(Blocks.AIR, new BlockPos(x, y, 3));
                    h.assertBlockPresent(Blocks.STONE, new BlockPos(3, 3, 3));
                    player.getCooldowns().removeCooldown(pick.getItem());
                    pick.set(ModComponents.TOOL_WEAR.get(), ToolGlyphs.MAX - 1);
                    BlockPos other = h.absolutePos(new BlockPos(2, 5, 3));
                    ToolGlyphs.fire(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(other).add(0, 0, -0.5), Direction.NORTH, other, false));
                    if (ToolGlyphs.carries(pick)) h.fail("the glyph should wear off the head at the last cast");
                    // a glyph that is not an earthwork does nothing from a tool
                    ItemStack lamp = toolWith(Items.IRON_SHOVEL, "lantern");
                    player.setItemInHand(InteractionHand.MAIN_HAND, lamp);
                    if (ToolGlyphs.fire(player, InteractionHand.MAIN_HAND, hit)) h.fail("a lantern on a shovel should fizzle");
                    if (ToolGlyphs.wearOf(lamp) != 0) h.fail("a fizzle does not wear the glyph");
                })
                .thenSucceed();
    }
}
