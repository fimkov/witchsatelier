package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.block.PlantedRaincleaverBlock;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.SpellProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Plates and a planted Raincleaver stay put in water; a Beast Repellent plate on a wall keeps the ground below clear. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class WaterSafetyGameTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    private static Page drawn(String recipe) {
        return GlyphLibrary.draw(GlyphLibrary.byName(recipe), RandomSource.create(5), false, InkType.CONJURING);
    }

    private static GlyphPlateBlockEntity plate(GameTestHelper h, BlockPos rel, AttachFace face, Direction facing, Page page) {
        BlockState st = ModBlocks.GLYPH_PLATE.get().defaultBlockState()
                .setValue(GlyphPlateBlock.FACE, face).setValue(GlyphPlateBlock.FACING, facing);
        h.setBlock(rel, st);
        if (!(h.getBlockEntity(rel) instanceof GlyphPlateBlockEntity be)) throw new IllegalStateException("no plate entity");
        be.setPage(page);
        return be;
    }

    private static boolean loose(GameTestHelper h) {
        return !h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(12)).isEmpty();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void flowingWaterDoesNotWashAPlateOff(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(5, 1, 5);
        plate(h, rel, AttachFace.FLOOR, Direction.NORTH, drawn("lantern"));
        h.setBlock(new BlockPos(4, 1, 5), Blocks.WATER);
        h.runAfterDelay(60, () -> {
            BlockState st = h.getBlockState(rel);
            if (!st.is(ModBlocks.GLYPH_PLATE.get())) h.fail("water washed the plate away: " + st);
            if (loose(h)) h.fail("nothing should drop");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void waterDoesNotPushAPlantedRaincleaverOut(GameTestHelper h) {
        floor(h);
        BlockPos rel = new BlockPos(5, 1, 5);
        // a pool round the sword, one deep
        for (int x = 1; x <= 9; x++) for (int z = 1; z <= 9; z++) h.setBlock(x, 1, z, Blocks.WATER);
        if (!PlantedRaincleaverBlock.plant(h.getLevel(), h.absolutePos(rel), new ItemStack(ModItems.RAINCLEAVER.get())))
            h.fail("the sword should stand in water");
        int[] dry = {0}, seen = {0};
        BlockPos near = new BlockPos(7, 1, 5);
        h.onEachTick(() -> {
            if (h.getTick() < 40) return;
            seen[0]++;
            if (h.getBlockState(near).isAir()) dry[0]++;
        });
        h.runAfterDelay(100, () -> {
            if (!h.getBlockState(rel).is(ModBlocks.PLANTED_RAINCLEAVER.get())) h.fail("the water threw the sword out: " + h.getBlockState(rel));
            if (loose(h)) h.fail("the sword should not drop as an item");
            if (dry[0] < seen[0] * 0.9) h.fail("two blocks off the sword should stay dry: dry " + dry[0] + " of " + seen[0] + " ticks");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aRepellentPlateHighOnAWallKeepsTheGroundClear(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 4; y++) for (int x = 3; x <= 7; x++) h.setBlock(x, y, 2, Blocks.STONE);
        BlockPos rel = new BlockPos(5, 3, 3);
        GlyphPlateBlockEntity be = plate(h, rel, AttachFace.WALL, Direction.SOUTH, drawn("beast_repellent"));
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(5, 1, 6));
        Vec3 start = pig.position();
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (be.spell() == null) h.fail("the plate should wake its spell");
                    if (!be.spell().program.has(SpellProgram.REPEL)) h.fail("Light lunes should keep beasts off: " + be.spell().program.summary());
                })
                .thenExecuteAfter(60, () -> {
                    double was = start.distanceTo(h.absoluteVec(new Vec3(5.5, 1, 3.5)));
                    double now = pig.position().distanceTo(h.absoluteVec(new Vec3(5.5, 1, 3.5)));
                    if (now < was + 1.5) h.fail("the pig should be driven off the ground below the plate: " + was + " -> " + now);
                })
                .thenSucceed();
    }
}
