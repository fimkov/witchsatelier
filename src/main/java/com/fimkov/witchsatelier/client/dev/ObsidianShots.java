package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Windowways drawn on obsidian: a 4x4 obsidian wall joined to a crying obsidian one, a big ring over a wide obsidian
 * wall, and Twilight Forest's giant obsidian (one 4x4x4 block made of 64), which a window used to pull down all but the
 * one block it opened. The giant shots need Twilight Forest in the run's mods folder.
 */
final class ObsidianShots {
    private ObsidianShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        // the giant lies on the grid of four: x -8..-5, y 220..223, z 0..3; its east face is the plane x = -4
        out.add(new VisualCheck.Shot("obsidian_giant", 60, ObsidianShots::giant, new Vec3(0.5, 222.2, 2.0), 90, 4, false));
        out.add(new VisualCheck.Shot("obsidian_giant_wide", 30, l -> {}, new Vec3(1.5, 224.5, 8.5), 125, 18, false));
        out.add(new VisualCheck.Shot("obsidian_wall", 60, ObsidianShots::walls, new Vec3(-0.5, 223.0, 0.0), 90, 4, false));
        out.add(new VisualCheck.Shot("obsidian_wall_crying", 30, l -> {}, new Vec3(0.5, 223.0, 0.0), -90, 4, false));
        out.add(new VisualCheck.Shot("obsidian_big", 60, ObsidianShots::big, new Vec3(1.5, 224.5, 0.0), 90, 4, false));
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 16);
    }

    private static void ring(ServerLevel l, BlockPos block, Direction face, Vec3 centre, double radius) {
        SurfacePlane plane = SurfacePlane.of(block, face);
        GlyphService.inscribe(l, plane, new GlyphSketch(plane.toUV(centre), radius).ring(0, 362).centerSign(SignType.WINDOW, radius * 0.55).strokes, null);
    }

    /** Somewhere to look out at: a gold pillar and a lamp post beyond the far window. */
    private static void farMarks(ServerLevel l, int x, int z) {
        for (int y = 1; y <= 3; y++) l.setBlock(BASE.offset(x, y, z), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        l.setBlock(BASE.offset(x, 1, z + 3), Blocks.RED_WOOL.defaultBlockState(), 3);
    }

    private static void giant(ServerLevel l) {
        stage(l);
        Block giant = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("twilightforest", "giant_obsidian"));
        if (giant == Blocks.AIR) {
            WitchsAtelier.LOGGER.warn("[visualcheck] obsidian_giant: Twilight Forest is not loaded, no giant obsidian to draw on");
            return;
        }
        for (int x = -8; x <= -5; x++) for (int y = 0; y <= 3; y++) for (int z = 0; z <= 3; z++)
            l.setBlock(new BlockPos(x, BASE.getY() + y, z), giant.defaultBlockState(), 2);
        for (int y = 1; y <= 5; y++) for (int z = -1; z <= 5; z++) l.setBlock(BASE.offset(6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        farMarks(l, 9, 1);
        ring(l, BASE.offset(-5, 2, 2), Direction.EAST, new Vec3(-4, BASE.getY() + 2, 2), 1.4);
        ring(l, BASE.offset(6, 2, 2), Direction.EAST, new Vec3(7, BASE.getY() + 2.5, 2), 1.4);
    }

    private static void walls(ServerLevel l) {
        stage(l);
        for (int y = 1; y <= 4; y++) for (int z = -2; z <= 1; z++) {
            l.setBlock(BASE.offset(-6, y, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
            l.setBlock(BASE.offset(6, y, z), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
        }
        farMarks(l, 10, -1);
        farMarks(l, -10, -1);
        ring(l, BASE.offset(-6, 2, 0), Direction.EAST, new Vec3(-5, BASE.getY() + 3, 0), 1.5);
        ring(l, BASE.offset(6, 2, 0), Direction.WEST, new Vec3(6, BASE.getY() + 3, 0), 1.5);
    }

    private static void big(ServerLevel l) {
        stage(l);
        for (int y = 1; y <= 9; y++) for (int z = -5; z <= 5; z++) {
            l.setBlock(BASE.offset(-6, y, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
            l.setBlock(BASE.offset(9, y, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
        }
        farMarks(l, 13, -1);
        ring(l, BASE.offset(-6, 5, 0), Direction.EAST, new Vec3(-5, BASE.getY() + 5, 0.5), 3.2);
        ring(l, BASE.offset(9, 5, 0), Direction.EAST, new Vec3(10, BASE.getY() + 5, 0.5), 3.2);
    }
}
