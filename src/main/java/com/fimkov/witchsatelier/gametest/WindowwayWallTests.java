package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Windowways drawn on walls other than stone: obsidian and crying obsidian, a big ring over many blocks, and walls whose
 * blocks answer being removed (a lever, Twilight Forest's giant obsidian). A window only hollows the blocks under its
 * ring while it is open: every other block of the wall stays, and all of them come back as they were when it shuts.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class WindowwayWallTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** Draws a window ring of {@code radius} round {@code centre} (relative) on the face of the wall looking {@code dir}. */
    private static SurfacePlane window(GameTestHelper h, BlockPos wall, Direction dir, Vec3 centre, double radius) {
        SurfacePlane plane = SurfacePlane.of(h.absolutePos(wall), dir);
        Pt c = plane.toUV(h.absoluteVec(centre));
        GlyphService.inscribe(h.getLevel(), plane, new GlyphSketch(c, radius).ring(0, 362).centerSign(SignType.WINDOW, radius * 0.55).strokes, null);
        return plane;
    }

    private static void shut(GameTestHelper h, SurfacePlane... planes) {
        for (var sp : GlyphService.activeSpells(h.getLevel())) {
            for (SurfacePlane p : planes) if (p.equals(sp.plane)) GlyphService.stop(h.getLevel(), sp);
        }
    }

    private static PortalFrame frameNear(GameTestHelper h, Vec3 rel) {
        Vec3 at = h.absoluteVec(rel);
        return WindowwayService.frames(h.getLevel()).stream().filter(f -> f.center().distanceTo(at) < 1.5).findFirst().orElse(null);
    }

    private static int count(GameTestHelper h, Block block, int x, int y0, int y1, int z0, int z1) {
        int n = 0;
        for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (h.getBlockState(new BlockPos(x, y, z)).is(block)) n++;
        return n;
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "windowway_walls_obsidian")
    public static void windowwaysOpenObsidianAndCryingObsidianLikeStone(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 4; y++) for (int z = 3; z <= 6; z++) {
            h.setBlock(1, y, z, Blocks.OBSIDIAN);
            h.setBlock(9, y, z, Blocks.CRYING_OBSIDIAN);
        }
        SurfacePlane pa = window(h, new BlockPos(1, 2, 5), Direction.EAST, new Vec3(2, 2.5, 5.5), 1.3);
        SurfacePlane pb = window(h, new BlockPos(9, 2, 5), Direction.WEST, new Vec3(9, 2.5, 5.5), 1.3);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame a = frameNear(h, new Vec3(2, 2.5, 5.5));
                    if (a == null || a.link() < 0) h.fail("the windows on obsidian and crying obsidian should open and join");
                    var gap = ModBlocks.WINDOWWAY_GAP.get();
                    for (int[] q : new int[][]{{2, 5}, {1, 5}, {3, 5}, {2, 4}, {2, 6}}) {
                        h.assertBlockPresent(gap, new BlockPos(1, q[0], q[1]));
                        h.assertBlockPresent(gap, new BlockPos(9, q[0], q[1]));
                    }
                    int left = count(h, Blocks.OBSIDIAN, 1, 1, 4, 3, 6), crying = count(h, Blocks.CRYING_OBSIDIAN, 9, 1, 4, 3, 6);
                    if (left != 11 || crying != 11) h.fail("the rest of each wall should stand: " + left + " obsidian, " + crying + " crying");
                    shut(h, pa, pb);
                })
                .thenExecuteAfter(2, () -> {
                    if (count(h, Blocks.OBSIDIAN, 1, 1, 4, 3, 6) != 16) h.fail("the obsidian wall should come back whole");
                    if (count(h, Blocks.CRYING_OBSIDIAN, 9, 1, 4, 3, 6) != 16) h.fail("the crying obsidian wall should come back whole");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "windowway_walls_big")
    public static void aBigWindowwayOnObsidianOpensItsWholeRing(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 8; y++) for (int z = 1; z <= 9; z++) {
            h.setBlock(1, y, z, Blocks.OBSIDIAN);
            h.setBlock(9, y, z, Blocks.OBSIDIAN);
        }
        SurfacePlane pa = window(h, new BlockPos(1, 4, 5), Direction.EAST, new Vec3(2, 4.5, 5.5), 3.0);
        SurfacePlane pb = window(h, new BlockPos(9, 4, 5), Direction.WEST, new Vec3(9, 4.5, 5.5), 3.0);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame a = frameNear(h, new Vec3(2, 4.5, 5.5));
                    if (a == null || a.link() < 0) h.fail("the big windows on obsidian should open and join");
                    var gap = ModBlocks.WINDOWWAY_GAP.get();
                    int gaps = count(h, gap, 1, 1, 8, 1, 9);
                    // a ring of radius three hollows the blocks whose centres lie inside it: about its area, never one block
                    if (gaps < 20) h.fail("the big window should open across its whole ring, it opened " + gaps + " blocks");
                    for (int[] q : new int[][]{{4, 5}, {2, 5}, {6, 5}, {4, 3}, {4, 7}}) h.assertBlockPresent(gap, new BlockPos(1, q[0], q[1]));
                    if (count(h, Blocks.OBSIDIAN, 1, 1, 8, 1, 9) + gaps != 72) h.fail("no block of the wall outside the ring should go");
                    shut(h, pa, pb);
                })
                .thenExecuteAfter(2, () -> {
                    if (count(h, Blocks.OBSIDIAN, 1, 1, 8, 1, 9) != 72) h.fail("the wall should come back whole");
                })
                .thenSucceed();
    }

    /**
     * A block a window hollows is not told it is being removed. A powered lever told so wakes its neighbours to its
     * going, and a lamp beside it goes out; hollowed it is still there, so the lamp stays lit.
     */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "windowway_walls_quiet")
    public static void aHollowedBlockIsNotToldItIsRemoved(GameTestHelper h) {
        floor(h);
        for (int y = 1; y <= 4; y++) for (int z = 2; z <= 8; z++) {
            h.setBlock(1, y, z, Blocks.STONE);
            h.setBlock(9, y, z, Blocks.STONE);
        }
        // a lever on the floor, in the wall where the ring will hollow it, powering a lamp beside it in the wall
        h.setBlock(1, 1, 5, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, true));
        h.setBlock(1, 1, 4, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, true));
        SurfacePlane pa = window(h, new BlockPos(1, 2, 5), Direction.EAST, new Vec3(2, 2.5, 5.5), 1.3);
        SurfacePlane pb = window(h, new BlockPos(9, 2, 5), Direction.WEST, new Vec3(9, 2.5, 5.5), 1.3);
        h.startSequence()
                .thenExecuteAfter(3, () -> h.assertBlockPresent(ModBlocks.WINDOWWAY_GAP.get(), new BlockPos(1, 1, 5)))
                .thenExecuteAfter(8, () -> {
                    if (!h.getBlockState(new BlockPos(1, 1, 4)).getValue(RedstoneLampBlock.LIT))
                        h.fail("the lamp went out: the hollowed lever was told it was removed");
                    shut(h, pa, pb);
                })
                .thenExecuteAfter(2, () -> h.assertBlockPresent(Blocks.LEVER, new BlockPos(1, 1, 5)))
                .thenSucceed();
    }

    /**
     * Twilight Forest's giant obsidian is 64 blocks making one 4x4x4 block, and takes all of them away when one goes. A
     * window drawn on it opened one block and the rest of the giant vanished, leaving that block hanging in the air.
     * Only run where Twilight Forest is loaded (the pack has it).
     */
    @GameTest(template = "empty", timeoutTicks = 60, batch = "windowway_walls_giant")
    public static void aWindowwayOnGiantObsidianLeavesTheGiantWhole(GameTestHelper h) {
        Block giant = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("twilightforest", "giant_obsidian"));
        if (giant == Blocks.AIR) {
            h.succeed();
            return;
        }
        floor(h);
        // the giant lies on the grid of four, so find where it fits in the test's room
        int rx = 1, ry = 1, rz = 2;
        while ((h.absolutePos(new BlockPos(rx, 0, 0)).getX() & 3) != 0) rx++;
        while ((h.absolutePos(new BlockPos(0, ry, 0)).getY() & 3) != 0) ry++;
        while ((h.absolutePos(new BlockPos(0, 0, rz)).getZ() & 3) != 0) rz++;
        final int gx = rx, gy = ry, gz = rz;
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) h.setBlock(gx + x, gy + y, gz + z, giant);
        for (int y = 1; y <= 8; y++) for (int z = 1; z <= 9; z++) h.setBlock(9, y, z, Blocks.STONE);
        int face = gx + 3;
        Vec3 c = new Vec3(face + 1, gy + 2, gz + 2);
        SurfacePlane pa = window(h, new BlockPos(face, gy + 1, gz + 1), Direction.EAST, c, 1.3);
        SurfacePlane pb = window(h, new BlockPos(9, gy + 1, gz + 1), Direction.WEST, new Vec3(9, gy + 2, gz + 2), 1.3);
        int[] gaps = {0};
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame a = frameNear(h, c);
                    if (a == null || a.link() < 0) h.fail("the window on giant obsidian should open and join");
                    int whole = 0;
                    for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) {
                        var st = h.getBlockState(new BlockPos(gx + x, gy + y, gz + z));
                        if (st.is(ModBlocks.WINDOWWAY_GAP.get())) gaps[0]++;
                        else if (st.is(giant)) whole++;
                    }
                    if (gaps[0] < 4) h.fail("the window should open across its ring on the giant, it opened " + gaps[0]);
                    if (whole + gaps[0] != 64) h.fail("the giant fell apart: " + whole + " blocks of it and " + gaps[0] + " gaps left of 64");
                    shut(h, pa, pb);
                })
                .thenExecuteAfter(2, () -> {
                    int whole = 0;
                    for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++)
                        if (h.getBlockState(new BlockPos(gx + x, gy + y, gz + z)).is(giant)) whole++;
                    if (whole != 64) h.fail("the giant should come back whole, " + whole + " of 64");
                })
                .thenSucceed();
    }
}
