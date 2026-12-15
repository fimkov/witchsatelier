package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class PlateGameTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static Page drawn(String recipe) {
        return GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
    }

    private static Page sketched(GlyphSketch g) {
        List<GlyphPages.PageStroke> strokes = new ArrayList<>();
        for (double[] d : g.strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            strokes.add(new GlyphPages.PageStroke(f, InkType.CONJURING));
        }
        return new Page(List.copyOf(strokes));
    }

    private static GlyphPlateBlockEntity plate(GameTestHelper h, BlockPos rel, AttachFace face, Direction facing, Page page) {
        BlockState st = ModBlocks.GLYPH_PLATE.get().defaultBlockState()
                .setValue(GlyphPlateBlock.FACE, face).setValue(GlyphPlateBlock.FACING, facing);
        h.setBlock(rel, st);
        if (!(h.getBlockEntity(rel) instanceof GlyphPlateBlockEntity be)) throw new IllegalStateException("no plate entity");
        be.setPage(page);
        return be;
    }

    private static BlockState at(GameTestHelper h, BlockPos rel) {
        return h.getBlockState(rel);
    }

    private static boolean running(GameTestHelper h, GlyphPlateBlockEntity be) {
        return be.spell() != null && GlyphService.activeSpells(h.getLevel()).contains(be.spell());
    }

    @SuppressWarnings("removal")
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aPlateIsDrawnWithInkAndShinesWherePlaced(GameTestHelper h) {
        floor(h);
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        player.getAbilities().instabuild = false;
        var pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, 256);
        player.setItemInHand(InteractionHand.MAIN_HAND, pen);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.GLYPH_PLATE.get()));
        Page lantern = drawn("lantern");
        int before = InkSupply.of(player).available();
        for (GlyphPages.PageStroke s : lantern.strokes()) PageService.handleStroke(player, InteractionHand.OFF_HAND, 0, s.pts());
        ItemStack held = player.getOffhandItem();
        GlyphPages gp = held.get(ModComponents.GLYPH_PAGES.get());
        if (!held.is(ModItems.GLYPH_PLATE.get()) || gp == null || gp.page(0).strokes().size() != lantern.strokes().size())
            h.fail("every stroke should be inked on the plate: " + gp);
        if (InkSupply.of(player).available() >= before) h.fail("drawing on a plate should spend ink");
        if (GlyphService.activeSpells(h.getLevel()).stream().anyMatch(s -> player.getUUID().equals(s.caster)))
            h.fail("a closed ring on a plate in the hand must not cast");
        if (PageKind.of(held) != PageKind.PLATE) h.fail("a plate should draw as a plate");

        BlockPos rel = new BlockPos(5, 1, 5);
        var be = plate(h, rel, AttachFace.FLOOR, Direction.NORTH, gp.page(0));
        be.setOwner(player.getUUID());
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("the placed plate should wake its spell");
                    if (at(h, rel).getValue(GlyphPlateBlock.LIGHT) < 8) h.fail("a lantern plate should give off light: " + at(h, rel));
                })
                .thenExecute(() -> {
                    ActiveSpell s = be.spell();
                    if (s.program.element() != Sigil.LIGHT || s.program.form() != SpellProgram.Form.MANIFEST) h.fail("cast " + s.program.summary());
                    if (s.handheld || s.plane == null) h.fail("a plate's spell sits on its block face");
                    if (s.program.normal().distanceTo(new Vec3(0, 1, 0)) > 1e-6) h.fail("a floor plate should face up: " + s.program.normal());
                    Vec3 face = h.absoluteVec(new Vec3(5.5, 1 + GlyphPlateBlock.THICKNESS, 5.5));
                    if (s.program.origin().distanceTo(face) > 0.3) h.fail("the spell should sit on the plate: " + s.program.origin() + " vs " + face);
                })
                .thenExecuteAfter(100, () -> {
                    if (!running(h, be) || !at(h, rel).getValue(GlyphPlateBlock.LIT)) h.fail("a lantern plate should keep shining");
                    be.toggle();
                })
                .thenExecuteAfter(2, () -> {
                    if (be.spell() != null || at(h, rel).getValue(GlyphPlateBlock.LIGHT) != 0) h.fail("switched off, the plate should go dark");
                    be.toggle();
                })
                .thenWaitUntil(() -> {
                    if (!running(h, be) || at(h, rel).getValue(GlyphPlateBlock.LIGHT) == 0) h.fail("switched on again, it should shine again");
                })
                .thenExecute(be::douse)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void platesOnWallsAndCeilingsFaceOutOfTheirBlock(GameTestHelper h) {
        floor(h);
        h.setBlock(new BlockPos(3, 1, 5), Blocks.STONE);
        h.setBlock(new BlockPos(7, 3, 5), Blocks.STONE);
        var wall = plate(h, new BlockPos(4, 1, 5), AttachFace.WALL, Direction.EAST, drawn("lantern"));
        var ceiling = plate(h, new BlockPos(7, 2, 5), AttachFace.CEILING, Direction.NORTH, drawn("lantern"));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, wall) || !running(h, ceiling)) h.fail("both plates should wake");
                })
                .thenExecute(() -> {
                    if (wall.spell().program.normal().distanceTo(new Vec3(1, 0, 0)) > 1e-6) h.fail("the wall plate should face east: " + wall.spell().program.normal());
                    if (ceiling.spell().program.normal().distanceTo(new Vec3(0, -1, 0)) > 1e-6) h.fail("the ceiling plate should face down");
                    var f = GlyphPlateBlock.frame(at(h, new BlockPos(4, 1, 5)));
                    if (f.up().distanceTo(new Vec3(0, 1, 0)) > 1e-6 || f.right().distanceTo(new Vec3(0, 0, -1)) > 1e-6)
                        h.fail("a wall plate's drawing should stand upright: up " + f.up() + " right " + f.right());
                    var c = GlyphPlateBlock.frame(at(h, new BlockPos(7, 2, 5)));
                    if (c.up().distanceTo(new Vec3(0, 0, 1)) > 1e-6 || c.right().distanceTo(new Vec3(1, 0, 0)) > 1e-6)
                        h.fail("a ceiling plate should read upright to whoever placed it, looking up: up " + c.up() + " right " + c.right());
                    wall.douse();
                    ceiling.douse();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void platesRefuseOneShotsAndForbiddenGlyphs(GameTestHelper h) {
        floor(h);
        var breaker = plate(h, new BlockPos(3, 1, 3), AttachFace.FLOOR, Direction.NORTH, drawn("stone_breaker"));
        var bolts = plate(h, new BlockPos(5, 1, 3), AttachFace.FLOOR, Direction.NORTH, drawn("fire_bolts"));
        var stone = plate(h, new BlockPos(7, 1, 3), AttachFace.FLOOR, Direction.NORTH,
                GlyphLibrary.draw(GlyphLibrary.byName("petrification"), RandomSource.create(5), false, InkType.BLOOD));
        var hearth = plate(h, new BlockPos(5, 1, 7), AttachFace.FLOOR, Direction.NORTH, drawn("warming_hearth"));
        h.startSequence()
                .thenExecuteAfter(30, () -> {
                    for (var be : List.of(breaker, bolts, stone)) {
                        if (be.spell() != null || !be.spent()) h.fail("a one-shot or forbidden glyph should fizzle on a plate at " + be.getBlockPos());
                    }
                    if (h.getBlockState(new BlockPos(3, 0, 3)).isAir()) h.fail("a Stone Breaker plate must not break the floor");
                    if (!running(h, hearth)) h.fail("a Warming Hearth fits on a plate");
                    hearth.douse();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aTreadLanternPlateShinesOnlyWhilePowered(GameTestHelper h) {
        floor(h);
        Page page = sketched(new GlyphSketch(new Pt(0, 0), 0.85).ring(20, 380).sigil(Sigil.LIGHT, 0.55)
                .signs(SignType.TREAD, 1, Orientation.OUTWARD, 0.3, 270));
        BlockPos rel = new BlockPos(5, 1, 5);
        var be = plate(h, rel, AttachFace.FLOOR, Direction.NORTH, page);
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("the plate should wake");
                })
                .thenExecuteAfter(10, () -> {
                    if (!be.spell().program.has(SpellProgram.TREAD)) h.fail("the glyph should read as a Tread lantern: " + be.spell().program.summary());
                    if (at(h, rel).getValue(GlyphPlateBlock.LIGHT) != 0) h.fail("an unpowered Tread lantern plate should stay dark");
                    h.setBlock(new BlockPos(6, 0, 5), Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> {
                    if (at(h, rel).getValue(GlyphPlateBlock.LIGHT) == 0) h.fail("powered, the lantern plate should shine");
                })
                .thenExecute(() -> h.setBlock(new BlockPos(6, 0, 5), Blocks.STONE))
                .thenWaitUntil(() -> {
                    if (at(h, rel).getValue(GlyphPlateBlock.LIGHT) != 0) h.fail("unpowered again, it should go dark");
                })
                .thenExecute(be::douse)
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aPlatePopsOffWithItsGlyphWhenItsBlockGoes(GameTestHelper h) {
        floor(h);
        BlockPos support = new BlockPos(4, 1, 5), rel = new BlockPos(5, 1, 5);
        h.setBlock(support, Blocks.OAK_PLANKS);
        var be = plate(h, rel, AttachFace.WALL, Direction.EAST, drawn("lantern"));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("the plate should wake");
                })
                .thenExecute(() -> {
                    var spell = be.spell();
                    h.setBlock(support, Blocks.AIR);
                    if (!h.getBlockState(rel).isAir()) h.fail("the plate should fall off with its block gone");
                    if (GlyphService.activeSpells(h.getLevel()).contains(spell)) h.fail("its spell should stop");
                })
                .thenExecuteAfter(2, () -> {
                    Vec3 c = h.absoluteVec(new Vec3(5.5, 1.5, 5.5));
                    var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(c, c).inflate(2),
                            e -> e.getItem().is(ModItems.GLYPH_PLATE.get()));
                    if (drops.size() != 1) h.fail("the plate should drop as an item: " + drops.size());
                    GlyphPages gp = drops.get(0).getItem().get(ModComponents.GLYPH_PAGES.get());
                    if (gp == null || gp.page(0).isEmpty()) h.fail("the dropped plate should keep its glyph");
                    drops.forEach(ItemEntity::discard);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void aPlateWakesQuietlyAfterItsChunkReloads(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(5, 1, 5);
        var be = plate(h, rel, AttachFace.FLOOR, Direction.NORTH, drawn("lantern"));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("the plate should wake");
                })
                .thenExecute(() -> {
                    if (be.spell().quiet) h.fail("the first waking is a real cast");
                    be.onChunkUnloaded();
                    if (be.spell() != null || be.spent()) h.fail("unloading should stop the spell without spending the plate");
                })
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("the plate should wake again");
                })
                .thenExecute(() -> {
                    if (!be.spell().quiet) h.fail("waking again should be quiet, without a misfire");
                    be.douse();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aFireBeamOnAPlateBurnsNoBlocks(GameTestHelper h) {
        floor(h);
        for (int x = 2; x <= 8; x++) for (int y = 1; y <= 4; y++) h.setBlock(x, y, 1, Blocks.STONE);
        h.setBlock(5, 1, 6, Blocks.STONE);
        var be = plate(h, new BlockPos(5, 1, 5), AttachFace.WALL, Direction.NORTH, drawn("pillar_of_flame"));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!running(h, be)) h.fail("a Pillar of Flame fits on a plate");
                })
                .thenExecute(() -> {
                    if (be.spell().program.form() != SpellProgram.Form.BEAM || be.spell().program.element() != Sigil.FIRE)
                        h.fail("the plate should hold a fire beam: " + be.spell().program.summary());
                    if (!be.spell().onPlate) h.fail("a plate's spell should know it is on a plate");
                })
                .thenExecuteAfter(70, () -> {
                    for (int x = 0; x <= 10; x++) for (int y = 1; y <= 5; y++) for (int z = 0; z <= 10; z++)
                        if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.FIRE)) h.fail("a plate's fire beam lit a block at " + x + " " + y + " " + z);
                    be.douse();
                })
                .thenSucceed();
    }
}
