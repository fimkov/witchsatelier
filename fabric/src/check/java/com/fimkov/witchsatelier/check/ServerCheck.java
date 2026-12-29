package com.fimkov.witchsatelier.check;

import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** On a dedicated server: the mod is there, its spells come alive, its recipes and creatures load. */
public class ServerCheck implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void aSpellComesAlive(GameTestHelper h) {
        // a test server's ticks fly by faster than another thread reads
        GlyphService.readOffThread = false;
        BlockPos.betweenClosed(0, 0, 0, 7, 0, 7).forEach(p -> h.setBlock(p, Blocks.SMOOTH_STONE));
        SurfacePlane floor = SurfacePlane.of(h.absolutePos(new BlockPos(4, 0, 4)), Direction.UP);
        var at = floor.toUV(h.absoluteVec(new Vec3(4.5, 1, 4.5)));
        int before = GlyphService.activeSpells(h.getLevel()).size();
        GlyphService.inscribe(h.getLevel(), floor, new GlyphSketch(at, 1.4).ring(0, 362).sigil(Sigil.WATER, 0.6).signs(SignType.COLUMN, 4, Orientation.OUTWARD, 0.3, 45).strokes, null);
        h.succeedWhen(() -> h.assertTrue(GlyphService.activeSpells(h.getLevel()).size() > before, "no spell"));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void theWorldKnowsTheMod(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager().getRecipes().stream().filter(r -> r.id().getNamespace().equals("witchsatelier")).count();
        h.assertTrue(recipes > 10, "only " + recipes + " recipes");
        h.assertTrue(!new ItemStack(ModItems.INK_PEN.get()).isEmpty(), "no pen");
        h.setBlock(2, 1, 2, ModBlocks.INKWELL.get());
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(2, 1, 2))) != null, "an inkwell with nothing in it");
        h.spawn(ModEntities.BRIMHAT.get(), 4, 2, 4);
        h.spawn(ModEntities.BRUSHBUDDY.get(), 5, 2, 5);
        h.runAfterDelay(60, h::succeed);
    }
}
