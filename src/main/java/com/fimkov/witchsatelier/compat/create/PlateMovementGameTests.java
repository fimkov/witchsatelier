package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Glyph Plates riding Create contraptions. Registered by {@link CreateCompat} only when Create is loaded, in the
 * Glyph Press tests' namespace so that runGameTestCreate runs them (see {@link GlyphPressGameTests}).
 */
@PrefixGameTestTemplate(false)
public final class PlateMovementGameTests {
    private static final BlockPos MOTOR = new BlockPos(5, 1, 5), BEARING = new BlockPos(5, 2, 5), HUB = new BlockPos(5, 3, 5),
            PLATE = new BlockPos(6, 3, 5);

    private static Block create(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(CreateCompat.MODID, id));
        if (b == Blocks.AIR) throw new IllegalStateException("no create:" + id);
        return b;
    }

    /** The spell the contraption's plate keeps going, or null. */
    private static ActiveSpell ridingSpell(MechanicalBearingBlockEntity bearing) {
        ControlledContraptionEntity moved = bearing.getMovedContraption();
        if (moved == null || moved.getContraption() == null) return null;
        for (var pair : moved.getContraption().getActors()) {
            if (!pair.getLeft().state().is(ModBlocks.GLYPH_PLATE.get()) || pair.getRight() == null) continue;
            return PlateMovement.spellOf(pair.getRight());
        }
        return null;
    }

    /** Light blocks anywhere around the bearing's sweep. */
    private static int lights(GameTestHelper h) {
        int n = 0;
        for (int x = 2; x <= 8; x++) for (int y = 1; y <= 5; y++) for (int z = 2; z <= 8; z++)
            if (h.getBlockState(new BlockPos(x, y, z)).is(Blocks.LIGHT)) n++;
        return n;
    }

    /** The plate set down again, wherever the bearing left it. */
    private static GlyphPlateBlockEntity placedPlate(GameTestHelper h) {
        for (int x = 3; x <= 7; x++) for (int z = 3; z <= 7; z++)
            // the level, not the helper: the helper throws on an empty cell instead of letting the search go on
            if (h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(x, 3, z))) instanceof GlyphPlateBlockEntity be) return be;
        return null;
    }

    /**
     * A lit Lantern plate on the side of a block a bearing turns: its light spell keeps running and turns with it, its
     * light goes along, and when the bearing sets the block down the spell stops, no light is left behind and the
     * placed plate shines again on its own.
     */
    @GameTest(template = "empty", templateNamespace = GlyphPressGameTests.NAMESPACE, timeoutTicks = 400)
    public static void aLanternPlateKeepsShiningOnATurningBearing(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        h.setBlock(HUB, Blocks.OAK_PLANKS);
        h.setBlock(PLATE, ModBlocks.GLYPH_PLATE.get().defaultBlockState()
                .setValue(GlyphPlateBlock.FACE, AttachFace.WALL).setValue(GlyphPlateBlock.FACING, Direction.EAST));
        if (!(h.getBlockEntity(PLATE) instanceof GlyphPlateBlockEntity plate)) throw new IllegalStateException("no plate entity");
        plate.setPage(GlyphLibrary.draw(GlyphLibrary.byName("lantern"), RandomSource.create(5), false, InkType.CONJURING));
        h.setBlock(BEARING, create("mechanical_bearing").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        h.setBlock(MOTOR, create("creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        if (!(h.getBlockEntity(BEARING) instanceof MechanicalBearingBlockEntity bearing)) throw new IllegalStateException("no bearing entity");

        ActiveSpell[] riding = new ActiveSpell[1];
        Vec3[] first = new Vec3[2];
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!bearing.isRunning()) h.fail("the bearing should assemble");
                    ActiveSpell s = ridingSpell(bearing);
                    if (s == null || s.stopped() || !GlyphService.activeSpells(h.getLevel()).contains(s)) h.fail("the riding plate should wake its spell");
                    if (s.program.element() != Sigil.LIGHT || ActiveSpell.lanternLight(s.program) == 0) h.fail("cast " + s.program.summary());
                    riding[0] = s;
                    first[0] = s.program.origin();
                    first[1] = s.program.normal();
                })
                .thenWaitUntil(() -> {
                    ActiveSpell s = ridingSpell(bearing);
                    if (s != riding[0]) h.fail("the plate should keep one spell while it turns");
                    if (s.program.origin().distanceTo(first[0]) < 0.3 || s.program.normal().dot(first[1]) > 0.95)
                        h.fail("the spell should turn with the plate: " + s.program.origin() + " from " + first[0]);
                    if (lights(h) != 1) h.fail("the turning lantern should light exactly one cell, lights " + lights(h));
                })
                .thenExecute(bearing::disassemble)
                .thenExecuteAfter(1, () -> {
                    if (!riding[0].stopped() || GlyphService.activeSpells(h.getLevel()).contains(riding[0]))
                        h.fail("set down, the riding spell should stop");
                    if (bearing.getMovedContraption() != null) h.fail("the bearing should have set its blocks down");
                })
                .thenWaitUntil(() -> {
                    GlyphPlateBlockEntity placed = placedPlate(h);
                    if (placed == null) h.fail("the plate should be set down with its block");
                    if (placed.page().isEmpty() || placed.spent()) h.fail("the plate set down should keep its glyph, unspent");
                    if (placed.spell() == null || !GlyphService.activeSpells(h.getLevel()).contains(placed.spell()))
                        h.fail("the plate set down should shine on its own again");
                    if (lights(h) != 0) h.fail("no light block should be left behind, found " + lights(h));
                })
                .thenSucceed();
    }
}
