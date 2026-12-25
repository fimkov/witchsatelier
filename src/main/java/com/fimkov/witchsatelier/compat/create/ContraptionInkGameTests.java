package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ink on blocks a Create contraption carries, run by runGameTestCreate (see {@link GlyphPressGameTests}). */
@PrefixGameTestTemplate(false)
public final class ContraptionInkGameTests {
    private static final UUID MARKER = new UUID(3, 14);

    private static Block create(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(CreateCompat.MODID, id));
        if (b == Blocks.AIR) throw new IllegalStateException("no create:" + id);
        return b;
    }

    /** A bearing facing {@code facing} on a motor, and glued before it a sheet of planks {@code half} blocks each way from its middle. */
    private static BlockPos rig(GameTestHelper h, Direction facing, int half) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos hub = new BlockPos(5, 5, 5);
        BlockPos a = null, b = null;
        for (int i = -half; i <= half; i++) for (int k = -half; k <= half; k++) {
            BlockPos p = facing.getAxis() == Direction.Axis.Y ? hub.offset(i, 0, k) : hub.offset(0, i, k);
            h.setBlock(p, Blocks.OAK_PLANKS);
            if (a == null) a = p;
            b = p;
        }
        h.getLevel().addFreshEntity(new SuperGlueEntity(h.getLevel(), AABB.encapsulatingFullBlocks(h.absolutePos(a), h.absolutePos(b))));
        h.setBlock(hub.relative(facing.getOpposite()), create("mechanical_bearing").defaultBlockState().setValue(BlockStateProperties.FACING, facing));
        return hub;
    }

    private static void start(GameTestHelper h, BlockPos hub, Direction facing) {
        h.setBlock(hub.relative(facing.getOpposite(), 2), create("creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, facing));
    }

    /** Sets the sheet down for good: with the motor still turning the bearing would take it up again. */
    private static void land(GameTestHelper h, BlockPos hub, Direction facing, MechanicalBearingBlockEntity bearing) {
        h.setBlock(hub.relative(facing.getOpposite(), 2), Blocks.AIR);
        bearing.disassemble();
    }

    private static MechanicalBearingBlockEntity bearing(GameTestHelper h, BlockPos hub, Direction facing) {
        if (h.getBlockEntity(hub.relative(facing.getOpposite())) instanceof MechanicalBearingBlockEntity b) return b;
        throw new IllegalStateException("no bearing entity");
    }

    private static List<InkStroke> marker(GameTestHelper h) {
        GlyphLevelData d = GlyphLevelData.get(h.getLevel());
        List<InkStroke> out = new ArrayList<>();
        for (long id : d.ids()) if (d.get(id).author().equals(MARKER)
                && d.planeOf(id).toWorld(d.get(id).u(0), d.get(id).v(0), 0).distanceTo(h.absoluteVec(new Vec3(5.5, 5.5, 5.5))) < 6) out.add(d.get(id));
        return out;
    }

    private static List<ActiveSpell> spells(GameTestHelper h) {
        Vec3 c = h.absoluteVec(new Vec3(5.5, 5.5, 5.5));
        return GlyphService.activeSpells(h.getLevel()).stream().filter(s -> s.program.origin().distanceTo(c) < 6).toList();
    }

    private static int count(GameTestHelper h, Block block) {
        int n = 0;
        for (int x = 0; x <= 10; x++) for (int y = 1; y <= 9; y++) for (int z = 0; z <= 10; z++) if (h.getBlockState(new BlockPos(x, y, z)).is(block)) n++;
        return n;
    }

    private static void ride(GameTestHelper h, Direction facing) {
        BlockPos hub = rig(h, facing, 2);
        // a gold corner tells where the bearing turned the sheet; a line on its outer edge must go with it
        boolean flat = facing.getAxis() == Direction.Axis.Y;
        BlockPos corner = flat ? hub.offset(2, 0, 2) : hub.offset(0, 2, 2);
        Direction edge = flat ? Direction.SOUTH : Direction.UP;
        h.setBlock(corner, Blocks.GOLD_BLOCK);
        SurfacePlane side = SurfacePlane.of(h.absolutePos(corner), edge), face = SurfacePlane.of(h.absolutePos(hub), facing);
        Pt m = side.toUV(Vec3.atCenterOf(h.absolutePos(corner)));
        GlyphService.inkWithoutReading(h.getLevel(), side, List.of(new double[]{m.x() - 0.3, m.y() + 0.2, m.x() + 0.3, m.y() - 0.1}), InkType.INVISIBLE, MARKER);
        Pt c = face.toUV(Vec3.atCenterOf(h.absolutePos(hub)));
        List<double[]> lines = new ArrayList<>();
        for (float[] f : GlyphStamp.placed(GlyphLibrary.byName("lantern"), 0, 0, 1.5, Math.PI / 2, false)) {
            double[] d = new double[f.length];
            for (int i = 0; i + 1 < f.length; i += 2) {
                d[i] = c.x() + f[i];
                d[i + 1] = c.y() + f[i + 1];
            }
            lines.add(d);
        }
        GlyphService.inscribe(h.getLevel(), face, lines, null);
        MechanicalBearingBlockEntity bearing = bearing(h, hub, facing);
        int[] left = new int[1], drawn = new int[1];
        GlyphLevelData data = GlyphLevelData.get(h.getLevel());
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (spells(h).size() != 1) h.fail("the lantern should be lit first");
                })
                .thenExecuteAfter(20, () -> {
                    left[0] = spells(h).get(0).ticksLeft;
                    drawn[0] = spells(h).get(0).strokes.size();
                    start(h, hub, facing);
                })
                .thenWaitUntil(() -> {
                    if (bearing.getMovedContraption() == null) h.fail("the bearing should assemble");
                    double a = Math.abs(bearing.getInterpolatedAngle(1)) % 360;
                    if (a < 75 || a > 105) h.fail("not turned a quarter yet: " + a);
                })
                .thenExecute(() -> {
                    if (!spells(h).isEmpty()) h.fail("the glyph should sleep on the way");
                    if (!marker(h).isEmpty()) h.fail("no ink should be left in the air");
                    if (count(h, Blocks.LIGHT) != 0) h.fail("no light should be left behind");
                    // it is saved with the contraption, and clients are not sent it
                    Contraption moved = bearing.getMovedContraption().getContraption();
                    var reg = h.getLevel().registryAccess();
                    CompoundTag saved = moved.writeNBT(reg, false);
                    int n = saved.getList("WitchsAtelierInk", 10).size();
                    if (n != drawn[0] + 1) h.fail("the contraption should keep " + (drawn[0] + 1) + " lines, keeps " + n);
                    CompoundTag again = Contraption.fromNBT(h.getLevel(), saved, false).writeNBT(reg, false);
                    if (!again.get("WitchsAtelierInk").equals(saved.get("WitchsAtelierInk"))) h.fail("the ink should load as it was saved");
                    if (moved.writeNBT(reg, true).contains("WitchsAtelierInk")) h.fail("clients need not be told");
                    land(h, hub, facing, bearing);
                    var back = marker(h);
                    if (back.size() != 1) h.fail("the line on the edge should be back, " + back.size() + " are");
                    InkStroke s = back.get(0);
                    SurfacePlane now = data.planeOf(s.id());
                    if (now.face() == edge) h.fail("the sheet was turned a quarter, the line's face should be too");
                    for (int i = 0; i < s.size(); i++)
                        if (!h.getLevel().getBlockState(now.blockAt(s.u(i), s.v(i))).is(Blocks.GOLD_BLOCK)) h.fail("the line should still be on the gold corner");
                    BlockPos gold = now.blockAt(s.u(0), s.v(0));
                    if (!h.getLevel().getBlockState(gold.relative(now.face())).isAir()) h.fail("the line should be on the outer edge");
                    if (s.ink() != InkType.INVISIBLE) h.fail("the ink should be the same, is " + s.ink());
                })
                .thenWaitUntil(() -> {
                    if (spells(h).size() != 1) h.fail("set down, the lantern should be lit again");
                })
                .thenExecuteAfter(2, () -> {
                    ActiveSpell s = spells(h).get(0);
                    if (s.program.element() != com.fimkov.witchsatelier.glyph.model.Sigil.LIGHT || ActiveSpell.lanternLight(s.program) == 0) h.fail("cast " + s.program.summary());
                    if (s.ticksLeft > left[0]) h.fail("the lantern should not gain time by riding: had " + left[0] + ", has " + s.ticksLeft);
                    if (s.strokes.size() != drawn[0]) h.fail("drawn with " + drawn[0] + " lines, lit with " + s.strokes.size());
                    GlyphService.stop(h.getLevel(), s);
                    GlyphService.eraseArea(h.getLevel(), s.program.origin(), 8);
                })
                .thenSucceed();
    }

    /** A lit glyph on a sheet a bearing turns: asleep on the way, back on its blocks and lit when they are set down. */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 300, batch = "ink1")
    public static void inkRidesATurningBearing(GameTestHelper h) {
        ride(h, Direction.UP);
    }

    /** The same turned head over heels: ink on the top ends up on a side. */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 300, batch = "ink2")
    public static void inkRidesABearingOnItsSide(GameTestHelper h) {
        ride(h, Direction.EAST);
    }

    /** A block that finds its place taken breaks, and its ink with it; the ink on the others stays. */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 200, batch = "ink3")
    public static void inkOnABlockThatBreaksOnLandingIsGone(GameTestHelper h) {
        BlockPos hub = rig(h, Direction.UP, 1);
        SurfacePlane top = SurfacePlane.of(h.absolutePos(hub), Direction.UP);
        Pt c = top.toUV(Vec3.atCenterOf(h.absolutePos(hub)));
        // from the west block to the east one, a point every tenth of a block
        double[] line = new double[56];
        for (int i = 0; i < 28; i++) {
            line[i * 2] = c.x() - 1.35 + i * 0.1;
            line[i * 2 + 1] = c.y();
        }
        GlyphService.inkWithoutReading(h.getLevel(), top, List.of(line), InkType.LASTING, MARKER);
        MechanicalBearingBlockEntity bearing = bearing(h, hub, Direction.UP);
        h.runAfterDelay(2, () -> start(h, hub, Direction.UP));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (bearing.getMovedContraption() == null) h.fail("the bearing should assemble");
                    if (!h.getBlockState(hub.east()).isAir()) h.fail("the sheet should be off");
                })
                .thenExecute(() -> {
                    h.setBlock(hub.east(), Blocks.BEDROCK);
                    land(h, hub, Direction.UP, bearing);
                    var left = marker(h);
                    if (left.size() != 1) h.fail("one stretch of the line should be left, not " + left.size());
                    for (int i = 0; i < left.get(0).size(); i++) if (left.get(0).u(i) >= c.x() + 0.5) h.fail("ink on the bedrock");
                    if (left.get(0).size() < 17) h.fail("the rest of the line should be there, " + left.get(0).size() + " points are");
                    GlyphService.eraseArea(h.getLevel(), h.absoluteVec(Vec3.atCenterOf(hub)), 6);
                })
                .thenSucceed();
    }

    /** A page with a plain Window on it, as an arrow or a hand casts onto a wall. */
    static com.fimkov.witchsatelier.glyph.page.GlyphPages.Page windowPage() {
        var g = new com.fimkov.witchsatelier.gametest.GlyphSketch(new Pt(0, 0), 1.0).ring(0, 362).centerSign(com.fimkov.witchsatelier.glyph.model.SignType.WINDOW, 0.55);
        List<com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke> strokes = new ArrayList<>();
        for (double[] d : g.strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            strokes.add(new com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke(f, InkType.CONJURING));
        }
        return new com.fimkov.witchsatelier.glyph.page.GlyphPages.Page(List.copyOf(strokes));
    }

    /** A window cast from a page has no ink on the wall, but hollows it all the same: the wall must not be lost. */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 150, batch = "ink5")
    public static void aPagedWindowLeavesTheWallWhole(GameTestHelper h) {
        BlockPos hub = rig(h, Direction.UP, 1);
        UUID who = UUID.randomUUID();
        for (BlockPos on : List.of(hub, new BlockPos(1, 0, 1))) {
            SurfacePlane p = SurfacePlane.of(h.absolutePos(on), Direction.UP);
            var s = com.fimkov.witchsatelier.glyph.page.PageService.castOnSurface(h.getLevel(), windowPage(), p, Vec3.atCenterOf(h.absolutePos(on)).add(0, 0.5, 0), who);
            if (s == null || s.program.centerSign() != SignType.WINDOW) h.fail("the page should cast a window");
        }
        MechanicalBearingBlockEntity bearing = bearing(h, hub, Direction.UP);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!h.getBlockState(hub).is(ModBlocks.WINDOWWAY_GAP.get())) h.fail("the sheet should be hollowed first");
                })
                .thenExecute(() -> start(h, hub, Direction.UP))
                .thenWaitUntil(() -> {
                    if (bearing.getMovedContraption() == null) h.fail("the bearing should assemble");
                })
                .thenExecute(() -> {
                    int n = bearing.getMovedContraption().getContraption().getBlocks().size();
                    if (n != 9) h.fail("the sheet should go whole, " + n + " of 9 blocks do");
                    land(h, hub, Direction.UP, bearing);
                    if (count(h, Blocks.OAK_PLANKS) != 9) h.fail("the sheet should be set down whole, " + count(h, Blocks.OAK_PLANKS) + " planks are");
                    for (ActiveSpell s : GlyphService.activeSpells(h.getLevel())) if (who.equals(s.caster)) GlyphService.stop(h.getLevel(), s);
                })
                .thenSucceed();
    }

    /** A wall an open Windowway hollows is carried whole, the window shuts, and it opens again where the wall is set down. */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 300, batch = "ink4")
    public static void aWindowShutsOnAContraption(GameTestHelper h) {
        BlockPos hub = rig(h, Direction.UP, 2);
        UUID who = UUID.randomUUID();
        SurfacePlane top = SurfacePlane.of(h.absolutePos(hub), Direction.UP), floor = SurfacePlane.of(h.absolutePos(new BlockPos(5, 0, 5)), Direction.UP);
        for (SurfacePlane p : List.of(top, floor)) {
            var g = new GlyphSketch(p.toUV(Vec3.atCenterOf(h.absolutePos(hub))), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1);
            var ink = GlyphService.inkWithoutReading(h.getLevel(), p, g.strokes, InkType.CONJURING, who);
            for (InkStroke s : ink) GlyphLevelData.get(h.getLevel()).setState(s.id(), com.fimkov.witchsatelier.glyph.surface.StrokeState.ACTIVE, 0xFFFFFF);
        }
        GlyphService.rescanLitGlyphs(h.getLevel());
        MechanicalBearingBlockEntity bearing = bearing(h, hub, Direction.UP);
        Block gap = ModBlocks.WINDOWWAY_GAP.get();
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (count(h, gap) == 0) h.fail("the sheet should be hollowed first");
                })
                .thenExecute(() -> start(h, hub, Direction.UP))
                .thenWaitUntil(() -> {
                    if (bearing.getMovedContraption() == null) h.fail("the bearing should assemble");
                })
                .thenExecute(() -> {
                    var blocks = bearing.getMovedContraption().getContraption().getBlocks().values();
                    long planks = blocks.stream().filter(b -> b.state().is(Blocks.OAK_PLANKS)).count();
                    if (planks != 25 || blocks.size() != 25) h.fail("the sheet should go whole: " + planks + " planks of " + blocks.size() + " blocks");
                    if (count(h, gap) != 0) h.fail("no gap should be left in the air");
                    for (ActiveSpell s : spells(h)) if (top.equals(s.plane)) h.fail("the window should be shut");
                    land(h, hub, Direction.UP, bearing);
                    if (count(h, Blocks.OAK_PLANKS) != 25) h.fail("the sheet should be set down whole");
                })
                .thenWaitUntil(() -> {
                    ActiveSpell s = spells(h).stream().filter(x -> top.equals(x.plane)).findFirst().orElse(null);
                    if (s == null || WindowwayService.frameOf(s) == null || WindowwayService.frameOf(s).link() < 0) h.fail("the window should open again");
                })
                .thenExecute(() -> GlyphService.eraseArea(h.getLevel(), h.absoluteVec(Vec3.atCenterOf(hub)), 9))
                .thenSucceed();
    }
}
