package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class RegressionGameTests {
    private RegressionGameTests() {}

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static SurfacePlane plane(GameTestHelper h) {
        return SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
    }

    private static Pt centre(GameTestHelper h, SurfacePlane plane) {
        BlockPos abs = h.absolutePos(new BlockPos(5, 0, 5));
        return plane.toUV(Vec3.atCenterOf(abs).add(0, 0.5, 0));
    }

    private static List<ActiveSpell> spellsOn(GameTestHelper h, SurfacePlane plane) {
        Vec3 mid = h.absoluteVec(new Vec3(5.5, 1, 5.5));
        return GlyphService.activeSpells(h.getLevel()).stream()
                .filter(s -> plane.equals(s.plane) && s.program.origin().distanceTo(mid) < 4).toList();
    }

    private static List<double[]> risingEarth(Pt c) {
        return new GlyphSketch(c, 1.6).ring(0, 362).sigil(Sigil.EARTH, 0.9)
                .signs(SignType.LEVITATION, 4, Orientation.OUTWARD, 0.45, 45).strokes;
    }

    private static int risen(GameTestHelper h, net.minecraft.world.level.block.Block block) {
        int n = 0;
        for (int x = 2; x <= 8; x++) for (int y = 1; y <= 12; y++) for (int z = 2; z <= 8; z++) {
            var st = h.getBlockState(new BlockPos(x, y, z));
            if (st.is(block)) n++;
        }
        return n;
    }

    /** Bows and crossbows only take ammunition tagged as arrows; glyph arrows used to work from dispensers only. */
    @GameTest(template = "empty")
    public static void bowsAndCrossbowsTakeGlyphArrows(GameTestHelper h) {
        var arrows = new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.GLYPH_ARROW.get(), 8);
        h.assertTrue(arrows.is(net.minecraft.tags.ItemTags.ARROWS), "glyph arrows are not tagged as arrows");
        for (var weapon : List.of(net.minecraft.world.item.Items.BOW, net.minecraft.world.item.Items.CROSSBOW)) {
            var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().add(arrows.copy());
            var ammo = player.getProjectile(new net.minecraft.world.item.ItemStack(weapon));
            h.assertTrue(ammo.is(com.fimkov.witchsatelier.registry.ModItems.GLYPH_ARROW.get()),
                    "a " + weapon + " does not take glyph arrows, it took " + ammo);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void risingEarthDoesNotCopyPreciousBlocks(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 0, 5, Blocks.DIAMOND_BLOCK);
        SurfacePlane plane = plane(h);
        GlyphService.inscribe(h.getLevel(), plane, risingEarth(centre(h, plane)), null);
        h.startSequence()
                .thenWaitUntil(() -> { if (risen(h, Blocks.PACKED_MUD) < 3) h.fail("the earth should rise as plain earth"); })
                .thenExecute(() -> {
                    if (risen(h, Blocks.DIAMOND_BLOCK) > 0) h.fail("rising earth must not copy a diamond block");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void anExplosionThatBreaksNothingLeavesTheInk(GameTestHelper h) {
        floor(h);
        SurfacePlane plane = plane(h);
        GlyphService.inscribe(h.getLevel(), plane, new GlyphSketch(centre(h, plane), 1.6).ring(0, 362).sigil(Sigil.FIRE, 1.0)
                .signs(SignType.RADIAL, 4, Orientation.OUTWARD, 0.5, 45).strokes, null);
        h.startSequence()
                .thenExecute(() -> {
                    if (spellsOn(h, plane).size() != 1) h.fail("the glyph should wake");
                    Vec3 at = h.absoluteVec(new Vec3(5.5, 1.2, 5.5));
                    h.getLevel().explode(null, at.x, at.y, at.z, 2.5f, Level.ExplosionInteraction.NONE);
                })
                .thenExecuteAfter(2, () -> {
                    if (spellsOn(h, plane).size() != 1) h.fail("an explosion that breaks no blocks must not cut the ring");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void litInkIsSavedLit(GameTestHelper h) {
        InkStroke s = InkStroke.of(7, new double[]{0, 0, 1, 1}, InkType.CONJURING, null, StrokeState.ACTIVE, 0xFF8800);
        InkStroke back = InkStroke.load(s.save());
        if (back.state() != StrokeState.ACTIVE) h.fail("lit ink should load lit, so its glyph can wake again: " + back.state());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void thePactFollowsAPlayerPastDeath(GameTestHelper h) {
        var before = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var after = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Taboo.add(before, 50);
        before.getPersistentData().putBoolean(StrangerEntity.GIFT_TAG, true);
        Taboo.onClone(new com.fimkov.witchsatelier.platform.event.PlayerEvent.Clone(after, before, true));
        if (Taboo.of(after) != 50) h.fail("taboo should survive respawning, got " + Taboo.of(after));
        if (!after.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG)) h.fail("the Stranger's gift should be remembered");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aFullPageTakesNoMoreInk(GameTestHelper h) {
        List<GlyphPages.PageStroke> dots = new ArrayList<>();
        for (int i = 0; i < PageService.MAX_PAGE_STROKES; i++) dots.add(new GlyphPages.PageStroke(new float[]{0, 0}, InkType.CONJURING));
        if (!PageService.pageFull(new GlyphPages.Page(List.copyOf(dots)), 1)) h.fail("a page at the stroke limit should count as full");
        if (PageService.pageFull(GlyphPages.Page.EMPTY, 1)) h.fail("an empty page is not full");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "restart")
    public static void stoppingTheServerTakesTemporaryBlocksBackAndRelightsAfter(GameTestHelper h) {
        floor(h);
        SurfacePlane plane = plane(h);
        GlyphService.inscribe(h.getLevel(), plane, risingEarth(centre(h, plane)), null);
        h.startSequence()
                .thenWaitUntil(() -> { if (risen(h, Blocks.STONE) < 3) h.fail("the earth should rise"); })
                .thenExecute(() -> {
                    int before = spellsOn(h, plane).size(), all = GlyphService.activeSpells(h.getLevel()).size();
                    GlyphService.shutdown(h.getLevel());
                    if (risen(h, Blocks.STONE) > 0) h.fail("stopping must take the risen earth back before the world is saved, left " + risen(h, Blocks.STONE)
                            + " (spells here " + before + ", in level " + all + ", after " + GlyphService.activeSpells(h.getLevel()).size() + ")");
                    var data = GlyphLevelData.get(h.getLevel());
                    boolean lit = data.near(plane, centre(h, plane).x(), centre(h, plane).y(), 1).stream().anyMatch(s -> s.state() == StrokeState.ACTIVE);
                    if (!lit) h.fail("the ink should stay lit so the glyph wakes after a restart");
                    GlyphService.rescanLitGlyphs(h.getLevel());
                })
                .thenWaitUntil(() -> {
                    var s = spellsOn(h, plane);
                    if (s.size() != 1) h.fail("the lit glyph should wake again, got " + s.size());
                    if (!s.get(0).quiet) h.fail("a glyph woken after a restart should not misfire again");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 20000, batch = "async_reading")
    public static void glyphsAreReadOffTheServerThread(GameTestHelper h) {
        floor(h);
        SurfacePlane plane = plane(h);
        GlyphService.readOffThread = true;
        List<InkStroke> ink = GlyphService.inscribe(h.getLevel(), plane, new GlyphSketch(centre(h, plane), 1.6).ring(0, 362)
                .sigil(Sigil.FIRE, 1.0).signs(SignType.RADIAL, 4, Orientation.OUTWARD, 0.5, 45).strokes, null);
        long[] id = {-1}, probe = {-1};
        h.startSequence()
                .thenWaitUntil(() -> {
                    var s = spellsOn(h, plane);
                    if (s.size() != 1 || GlyphService.readsPending()) h.fail("the glyph should wake once it is read, spells: " + s.size());
                    id[0] = s.get(0).id;
                    var sign = ink.get(ink.size() - 1);
                    boolean[] cut = new boolean[sign.size()];
                    cut[sign.size() / 2] = true;
                    GlyphService.applyCuts(h.getLevel(), Map.of(sign.id(), cut));
                })
                .thenExecuteAfter(2, () -> {})
                .thenWaitUntil(() -> { if (GlyphService.readsPending()) h.fail("still reading"); })
                .thenExecute(() -> {
                    var s = spellsOn(h, plane);
                    if (s.size() != 1 || s.get(0).id != id[0]) h.fail("a nick in a sign should not stop the spell");
                    var ring = GlyphLevelData.get(h.getLevel()).get(ink.get(0).id());
                    if (ring == null) h.fail("the ring is gone");
                    boolean[] gap = new boolean[ring.size()];
                    for (int i = ring.size() / 3; i < ring.size() / 2; i++) gap[i] = true;
                    GlyphService.applyCuts(h.getLevel(), Map.of(ring.id(), gap));
                    probe[0] = spellsOn(h, plane).isEmpty() ? -1 : spellsOn(h, plane).get(0).strokes.stream().mapToLong(Long::longValue).max().orElse(-1);
                })
                .thenWaitUntil(() -> {
                    var left = spellsOn(h, plane);
                    if (!left.isEmpty()) h.fail("with its ring broken open the spell should stop: " + left.stream()
                            .map(x -> x.id + (x.id == id[0] ? "(same)" : "(new)") + " r=" + String.format("%.2f", x.ringRadius) + " " + x.program.summary()
                                    + " strokes=" + x.strokes + " pending=" + GlyphService.readsPending()
                                    + " reads as: " + GlyphService.describeAround(h.getLevel(), plane, probe[0])).toList());
                })
                .thenExecute(() -> GlyphService.readOffThread = false)
                .thenSucceed();
    }

    /** Temporary blocks are saved: after a crash (no clean stop) the next load puts them back. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "timed_blocks")
    public static void temporaryBlocksGoBackAfterACrash(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos timed = h.absolutePos(new BlockPos(1, 2, 1)), held = h.absolutePos(new BlockPos(3, 2, 1)),
                kept = h.absolutePos(new BlockPos(5, 2, 1));
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, timed, Blocks.STONE.defaultBlockState(), 5);
        level.setBlock(held, Blocks.GLASS.defaultBlockState(), 3);
        com.fimkov.witchsatelier.util.TimedBlocks.hold(level, held, Blocks.GLASS.defaultBlockState(), Blocks.AIR.defaultBlockState());
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, kept, Blocks.DIRT.defaultBlockState(), 40);
        h.assertTrue(com.fimkov.witchsatelier.util.TimedBlocks.isTemporary(level, kept, Blocks.DIRT.defaultBlockState()), "a timed block should count as temporary");
        com.fimkov.witchsatelier.util.TimedBlocks.reloadAsAfterCrash(level);
        h.startSequence()
                .thenExecuteAfter(10, () -> {
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(1, 2, 1));
                    h.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 1));
                    // a timed block keeps the rest of its time across the restart
                    h.assertBlockPresent(Blocks.DIRT, new BlockPos(5, 2, 1));
                    h.assertTrue(com.fimkov.witchsatelier.util.TimedBlocks.extend(level, kept, 5), "a timed block should still be extendable");
                })
                .thenExecuteAfter(40, () -> h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 1)))
                .thenSucceed();
    }

    /** Earth raised by a spell or the Tent Staff drops nothing when mined (the owner's rule, 1.9.0). */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void conjuredEarthDropsNothing(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), at = h.absolutePos(rel), plain = h.absolutePos(new BlockPos(4, 2, 2));
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, at, Blocks.CLAY.defaultBlockState(), 400);
        level.setBlock(plain, Blocks.CLAY.defaultBlockState(), 3);
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.gameMode.destroyBlock(at);
        player.gameMode.destroyBlock(plain);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    h.assertBlockPresent(Blocks.AIR, rel);
                    var near = new net.minecraft.world.phys.AABB(at).inflate(0.9);
                    h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, near).isEmpty(),
                            "conjured clay dropped items");
                    h.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(plain).inflate(0.9)).isEmpty(), "ordinary clay should still drop");
                })
                .thenSucceed();
    }

    /** An explosion builds its own loot, past BlockDropsEvent: conjured blocks blown up still drop nothing. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void conjuredEarthBlownUpDropsNothing(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), at = h.absolutePos(rel);
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, at, Blocks.CLAY.defaultBlockState(), 400);
        level.explode(null, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 1.5f, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    h.assertBlockPresent(Blocks.AIR, rel);
                    h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3)).stream()
                            .noneMatch(it -> it.getItem().is(net.minecraft.world.item.Items.CLAY_BALL) || it.getItem().is(net.minecraft.world.item.Items.CLAY)),
                            "blown-up conjured clay dropped items");
                })
                .thenSucceed();
    }

    /**
     * A conjured block pushed by a piston is still conjured where it lands (it drops nothing, and goes when its time is
     * up), and the place it left keeps no entry that would later undo whatever is put there.
     */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void pushedConjuredEarthStaysConjured(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos power = new BlockPos(1, 2, 2), piston = new BlockPos(2, 2, 2), from = new BlockPos(3, 2, 2), to = new BlockPos(4, 2, 2);
        h.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, net.minecraft.core.Direction.EAST));
        com.fimkov.witchsatelier.util.TimedBlocks.set(level, h.absolutePos(from), Blocks.CLAY.defaultBlockState(), 60);
        h.setBlock(power, Blocks.REDSTONE_BLOCK);
        h.startSequence()
                .thenExecuteAfter(6, () -> {
                    h.assertBlockPresent(Blocks.CLAY, to);
                    h.assertTrue(com.fimkov.witchsatelier.util.TimedBlocks.isTemporary(level, h.absolutePos(to), Blocks.CLAY.defaultBlockState()),
                            "the pushed clay should still be conjured where it landed");
                    h.setBlock(power, Blocks.AIR);
                })
                .thenExecuteAfter(6, () -> {
                    h.assertBlockPresent(Blocks.AIR, from);
                    // the same block, put there by hand: it is a block of the world now and must stay
                    h.setBlock(from, Blocks.CLAY);
                    h.assertFalse(com.fimkov.witchsatelier.util.TimedBlocks.isTemporary(level, h.absolutePos(from), Blocks.CLAY.defaultBlockState()),
                            "the place the clay left should keep no entry");
                })
                .thenExecuteAfter(60, () -> {
                    h.assertBlockPresent(Blocks.AIR, to);
                    h.assertBlockPresent(Blocks.CLAY, from);
                    h.assertFalse(com.fimkov.witchsatelier.util.TimedBlocks.isTemporary(level, h.absolutePos(to), Blocks.AIR.defaultBlockState()),
                            "the moved entry should be gone when its time is up");
                })
                .thenSucceed();
    }

    /**
     * Issue #9: with Sable, a ray that hits a ship reports where the ship's blocks are kept, millions of blocks away.
     * A hit point off the ray is never used as the end of a beam.
     */
    @GameTest(template = "empty")
    public static void aHitFarOffTheRayEndsTheBeamAtItsReach(GameTestHelper h) {
        Vec3 from = new Vec3(0, 64, 0), to = new Vec3(0, 64, 40);
        var far = new net.minecraft.world.phys.BlockHitResult(new Vec3(-149000, 1568248, -2.89e7), Direction.NORTH,
                BlockPos.containing(-149000, 1568248, -2.89e7), false);
        Vec3 end = com.fimkov.witchsatelier.compat.Ships.hitPoint(h.getLevel(), far, from, to);
        if (!end.equals(to)) h.fail("a hit far off the ray should give the ray's end, not " + end);
        var near = new net.minecraft.world.phys.BlockHitResult(new Vec3(0, 64, 12), Direction.NORTH, BlockPos.containing(0, 64, 12), false);
        if (com.fimkov.witchsatelier.compat.Ships.hitPoint(h.getLevel(), near, from, to).distanceTo(new Vec3(0, 64, 12)) > 1e-6)
            h.fail("a hit on the ray should stay where it is");
        h.succeed();
    }
}
