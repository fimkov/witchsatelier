package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.compat.SableFilm;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * A little boat drawn on while it still lies on the slip, built into a Sable ship, sailed, and taken apart again turned
 * a quarter: the ink on its side, its stern and its deck goes along. Named {@code shipink_...}.
 */
final class ShipInkShots {
    private ShipInkShots() {}

    private static final BlockPos B = VisualCheck.BASE;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!ModList.get().isLoaded("sable")) return out;
        out.add(sail("shipink_day", false));
        out.add(sail("shipink_night", true));
        return out;
    }

    private static final int BUILD = 40, RISE = 60, SAIL = 80, SINK = 150, STOP = 170, LAND = 180;

    private static VisualCheck.Shot sail(String name, boolean night) {
        BlockPos[] from = new BlockPos[1];
        Consumer<ServerLevel> setup = l -> {
            SpellFilms.stage(l, night);
            for (int x = -8; x <= -2; x++) for (int z = -1; z <= 1; z++) for (int y = 2; y <= 3; y++)
                l.setBlock(B.offset(x, y, z), (y == 2 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.BIRCH_PLANKS).defaultBlockState(), 3);
            for (int x = -9; x <= -1; x += 8) for (int y = 2; y <= 4; y++) l.setBlock(B.offset(x, y, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
            // a lit glyph across two rows of the side, an emblem never lit beside it, and a lamp on the deck
            ink(l, "lantern", B.offset(-6, 3, 1), Direction.SOUTH, new Vec3(-5.5, 3.0, 2), 0.85, new Vec3(0, 1, 0), true);
            ink(l, "birds_of_light", B.offset(-3, 3, 1), Direction.SOUTH, new Vec3(-3.0, 3.0, 2), 0.85, new Vec3(0, 1, 0), false);
            ink(l, "floatglow_lamp", B.offset(-5, 3, 0), Direction.UP, new Vec3(-4.5, 4, 0.5), 1.3, new Vec3(0, 0, -1), true);
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            if (t == BUILD - 1 || t == SAIL + 20 || t == LAND + 20) SpellFilms.report(l, name + " " + t);
            if (t == BUILD) {
                var toPlot = SableFilm.assemble(l, B.offset(-9, 2, -1), B.offset(-1, 5, 1));
                if (toPlot != null) from[0] = BlockPos.containing(toPlot.apply(Vec3.atCenterOf(B.offset(-5, 3, 0))));
            }
            if (t >= BUILD && t < LAND) SableFilm.drift(l, t < RISE || t >= STOP ? Vec3.ZERO : t < SAIL ? new Vec3(0, 0.7, 0) : t < SINK ? new Vec3(2.2, 0, 0) : new Vec3(0, -0.6, 0));
            if (t == LAND && from[0] != null) SableFilm.land(l, from[0], B.offset(3, 3, 0), Rotation.CLOCKWISE_90);
        };
        return new VisualCheck.Shot(name, 10, setup, new Vec3(-6, 225.6, 7.5), 208, 18, false, 250, during);
    }

    private static void ink(ServerLevel l, String recipe, BlockPos on, Direction face, Vec3 at, double radius, Vec3 up, boolean lit) {
        SurfacePlane plane = SurfacePlane.of(on, face);
        var g = SpellFilms.page(GlyphLibrary.byName(recipe), plane, plane.toUV(at.add(Vec3.atLowerCornerOf(B))), radius, up);
        if (lit) {
            GlyphService.inscribe(l, plane, g.open(), null);
            GlyphService.inscribe(l, plane, g.closer(), null);
        } else GlyphService.inkWithoutReading(l, plane, g.open(), InkType.CONJURING, new java.util.UUID(0, 0));
    }
}
