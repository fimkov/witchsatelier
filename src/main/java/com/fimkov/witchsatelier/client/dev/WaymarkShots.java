package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayNetwork;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Shots of marked Windowways: the tinted rim beside a plain window, the fog of a far Sill, the iris of a window
 * held toward another mark, and the flicker of a window that turns its traveller away.
 */
final class WaymarkShots {
    private WaymarkShots() {}

    /** The witch who owns the blood Sill of the refusal film: nobody who plays. */
    private static final UUID STRANGER = UUID.fromString("5a1f0000-0000-4000-8000-0000000be11e");

    private static final SignType[] WAYMARK = {SignType.EYE, SignType.BIRD, SignType.BIRD};
    private static final SignType[] EYES = {SignType.EYE, SignType.EYE};
    private static final SignType[] COLUMNS = {SignType.COLUMN, SignType.COLUMN};
    private static final SignType[] RADIALS = {SignType.RADIAL, SignType.RADIAL};
    private static final SignType[] LIFTS = {SignType.LEVITATION, SignType.LEVITATION};
    private static final SignType[] MIXED = {SignType.COLUMN, SignType.RADIAL};
    private static final SignType[] DIAMONDS = {SignType.EYE, SignType.LEVITATION};

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final BlockPos FAR72 = BASE.offset(72, 0, 0);
    private static final BlockPos FAR1200 = BASE.offset(1200, 0, 0);

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("waymark_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        // a Sill and its Kin, with a plain pair beside them
        out.add(new VisualCheck.Shot("waymark_tint", 60, WaymarkShots::hall, new Vec3(1.5, 223.2, 0.5), 90, 3, false));
        out.add(new VisualCheck.Shot("waymark_tint_near", 30, l -> {}, new Vec3(-1.6, 223.0, -1.6), 106, 4, false));
        out.add(new VisualCheck.Shot("waymark_tint_far", 30, l -> {}, new Vec3(4.4, 225.6, 0.5), 90, 14, false));
        out.add(new VisualCheck.Shot("waymark_tint_kin", 30, l -> {}, new Vec3(-1.5, 223.2, 0.5), -90, 3, false));
        // a Kin whose Sill is 1200 blocks off, beside a plain window paired as far; then a Kin whose Sill is in the Nether
        out.add(new VisualCheck.Shot("waymark_fog", 60, WaymarkShots::farFog, new Vec3(1.5, 223.2, 0.5), 90, 3, false));
        out.add(new VisualCheck.Shot("waymark_fog_near", 30, l -> {}, new Vec3(-2.2, 222.9, -2.2), 106, 4, false));
        out.add(new VisualCheck.Shot("waymark_fog_nether", 60, WaymarkShots::netherFog, new Vec3(-1.0, 223.0, 0.5), 90, 3, false));
        // a Sill with a Kin, held toward another Sill by a page and let go again
        out.add(new VisualCheck.Shot("waymark_iris", 60, WaymarkShots::irisStage, new Vec3(-1.7, 223.2, 0.5), 90, 0, false, 140, WaymarkShots::irisDuring));
        // a witch walks into a stranger's blood Sill, and into a window whose far side is walled up
        out.add(new VisualCheck.Shot("waymark_refuse", 60, WaymarkShots::refuseStage, new Vec3(-0.5, 223.2, 0.5), 90, 5, false, 120, WaymarkShots::refuseDuring));
        out.add(new VisualCheck.Shot("waymark_refuse_live", 60, WaymarkShots::blockedStage, new Vec3(-0.5, 223.2, 0.5), 90, 5, false, 120, WaymarkShots::blockedDuring));
        // far views: the far side of a Kin whose Sill is 1200 blocks off, and of one whose Sill is in the Nether, sent
        // as snapshots (they showed fog before); looked at from three and a half blocks out
        out.add(new VisualCheck.Shot("waymark_farview_far", 120, WaymarkShots::crossFarStage, new Vec3(-1.5, 223.2, 0.5), 90, 3, false));
        out.add(new VisualCheck.Shot("waymark_farview_nether", 120, WaymarkShots::crossNetherStage, new Vec3(-1.5, 223.2, 0.5), 90, 3, false));
        // the crosshair through an opened window: the near side's wall behind the disc must not be picked or outlined
        out.add(new VisualCheck.Shot("waymark_pick", 120, WaymarkShots::pickStage, new Vec3(-1.5, 223.2, 0.5), 90, 3, true));
        // walking through, first person, filmed frame by frame: a Sill 72 blocks off (stepped through on this side),
        // 1200 blocks off and in the Nether (held at the disc, set down by the server, the snapshot standing in round
        // her until the place is built). No frame should show the wall's inside, a dark disc, a loading screen or sky.
        out.add(new VisualCheck.Shot("waymark_cross_near", 60, WaymarkShots::crossNearStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 120, WaymarkShots::report));
        // the same, and straight back: turned round four ticks after coming out, she walks into the window she came out
        // of while it is still turning back toward where she came from (no frame may show the street behind its wall)
        out.add(new VisualCheck.Shot("waymark_cross_back", 60, WaymarkShots::crossNearStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 120, WaymarkShots::report));
        out.add(new VisualCheck.Shot("waymark_cross_far", 120, WaymarkShots::crossFarStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 140, WaymarkShots::report));
        out.add(new VisualCheck.Shot("waymark_cross_nether", 120, WaymarkShots::crossNetherStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 160, WaymarkShots::report));
        // a plain pair on facing walls, the far one drawn lower over its floor and half a block along: stepping through
        // lifts her onto the far floor, and walking on across the room takes her through again. Walked, then run; every
        // frame's eye is logged carried back through the pair, so a snap, a pop or a set-back shows as a number
        out.add(new VisualCheck.Shot("waymark_cross_plain", 60, WaymarkShots::crossPlainStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 150, WaymarkShots::report));
        out.add(new VisualCheck.Shot("waymark_cross_plain_sprint", 60, WaymarkShots::crossPlainStage, new Vec3(1.5, 222.62, 0.5), 90, 0, true, 150, WaymarkShots::report));
        // the floor seam: two pairs onto a room 72 blocks east, both rooms standing on solid ground with a cave under
        // the far floor, and every disc running below its floor; the far window of the second pair sits half a block
        // lower, so its floor cuts across the near disc. Looked at standing, slightly down at the bottom of each disc,
        // from 6 and from 16 blocks (and the first from 29); the band just above the near floor inside the disc is
        // counted for fog and missing-texture pixels. Then a walk up to and through the first pair, its frame times logged.
        out.add(new VisualCheck.Shot("waymark_floor_seam", 140, WaymarkShots::floorSeamStage, new Vec3(1.0, 222.62, -3.5), 90, seamPitch(6), false));
        out.add(new VisualCheck.Shot("waymark_floor_seam_far", 40, l -> {}, new Vec3(11.0, 222.62, -3.5), 90, seamPitch(16), false));
        out.add(new VisualCheck.Shot("waymark_floor_seam_low", 40, l -> {}, new Vec3(1.0, 222.62, 4.5), 90, seamPitch(6), false));
        out.add(new VisualCheck.Shot("waymark_floor_seam_low_far", 40, l -> {}, new Vec3(11.0, 222.62, 4.5), 90, seamPitch(16), false));
        // from 29 blocks, where the depth buffer is coarse: the wall's stand-in blocks must not show through the disc
        out.add(new VisualCheck.Shot("waymark_floor_seam_range", 40, l -> {}, new Vec3(24.0, 222.62, -3.5), 90, seamPitch(29), false));
        out.add(new VisualCheck.Shot("waymark_cross_seam", 140, WaymarkShots::floorSeamStage, new Vec3(9.5, 222.62, -3.5), 90, 0, true, 150, WaymarkShots::report));
        return out;
    }

    // ---- scenes -------------------------------------------------------------------------------------------------

    private static void hall(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        fresh(server, "BIRD*2+EYE");
        VisualCheck.platform(l, BASE, 16);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        window(l, BASE.offset(-6, 2, -3), Direction.EAST, me, InkType.CONJURING, WAYMARK);
        plain(l, BASE.offset(-6, 2, 3), Direction.EAST);
        later(10, () -> {
            window(l, BASE.offset(6, 2, -3), Direction.WEST, me, InkType.CONJURING, WAYMARK);
            plain(l, BASE.offset(6, 2, 3), Direction.WEST);
        });
        later(30, () -> report(l, 0));
    }

    private static void farFog(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.clear(l, FAR1200, 8);
        fresh(server, "EYE*2");
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR1200, 8);
        walls(l, Blocks.STONE_BRICKS, null);
        props(l);
        for (int y = 1; y <= 5; y++) for (int z = -6; z <= 6; z++) l.setBlock(FAR1200.offset(-6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        // the Sill first, far away, so the window at home is its Kin; its chunk is held loaded so that it lights at
        // all, and is still too far off for the client to be sent
        force(l, FAR1200, true);
        window(l, FAR1200.offset(-6, 2, -3), Direction.EAST, me, InkType.CONJURING, EYES);
        plain(l, FAR1200.offset(-6, 2, 3), Direction.EAST);
        later(10, () -> {
            window(l, BASE.offset(-6, 2, -3), Direction.EAST, me, InkType.CONJURING, EYES);
            plain(l, BASE.offset(-6, 2, 3), Direction.EAST);
        });
        later(30, () -> report(l, 0));
    }

    private static void netherFog(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        ServerLevel nether = server.getLevel(Level.NETHER);
        VisualCheck.clear(l, BASE, 18);
        fresh(server, "COLUMN*2");
        VisualCheck.platform(l, BASE, 16);
        walls(l, Blocks.STONE_BRICKS, null);
        props(l);
        if (nether == null) {
            WitchsAtelier.LOGGER.warn("[visualcheck] no Nether to draw a Sill in");
            return;
        }
        VisualCheck.clear(nether, BASE, 6);
        VisualCheck.platform(nether, BASE, 5);
        for (int y = 1; y <= 5; y++) for (int z = -4; z <= 4; z++) nether.setBlock(BASE.offset(-4, y, z), Blocks.NETHER_BRICKS.defaultBlockState(), 3);
        force(l, FAR1200, false);
        force(nether, BASE, true);
        window(nether, BASE.offset(-4, 2, 0), Direction.EAST, me, InkType.CONJURING, COLUMNS);
        later(10, () -> window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, COLUMNS));
        later(30, () -> report(l, 0));
    }

    private static void irisStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.wipeFar(l, FAR72);
        VisualCheck.clear(l, FAR72, 8);
        fresh(server, "RADIAL*2", "LEVITATION*2");
        force(l, FAR1200, false);
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether != null) force(nether, BASE, false);
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR72, 6);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        farGarden(l);
        window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, RADIALS);
        window(l, BASE.offset(6, 2, 0), Direction.WEST, me, InkType.CONJURING, RADIALS);
        window(l, FAR72.offset(0, 2, 0), Direction.EAST, me, InkType.CONJURING, LIFTS);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        report(l, 0);
    }

    private static void irisDuring(ServerLevel l, int t) {
        ServerPlayer me = VisualCheck.player(l.getServer());
        if (me == null) return;
        if (t == 25) me.setItemInHand(InteractionHand.MAIN_HAND, page(LIFTS));
        if (t == 80) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        report(l, t);
    }

    private static void refuseStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        VisualCheck.clear(l, BASE, 18);
        fresh(server, "COLUMN+RADIAL");
        VisualCheck.platform(l, BASE, 16);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        ServerPlayer me = VisualCheck.player(server);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        // a stranger's Sill in blood, lit the way a world finds it on waking
        quietWindow(l, BASE.offset(6, 2, 0), Direction.WEST, STRANGER, InkType.BLOOD, MIXED);
    }

    private static void refuseDuring(ServerLevel l, int t) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        if (me == null) return;
        if (t == 1) {
            WindowwayNetwork.Station sill = WindowwayNetwork.get(server).sill("COLUMN+RADIAL");
            if (sill == null) WitchsAtelier.LOGGER.warn("[visualcheck] the blood Sill did not light");
            else WindowwayService.discover(server, me.getUUID(), sill.wid());
            window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, MIXED);
        }
        report(l, t);
    }

    private static void blockedStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.wipeFar(l, FAR72);
        VisualCheck.clear(l, FAR72, 8);
        fresh(server, "EYE+LEVITATION");
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR72, 6);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        farGarden(l);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        window(l, FAR72.offset(0, 2, 0), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        report(l, 0);
    }

    /** Once the windows are open, the far side is walled up with glass: nowhere to step out. */
    private static void blockedDuring(ServerLevel l, int t) {
        if (t == 2) {
            for (int z = -1; z <= 1; z++) for (int x = 1; x <= 3; x++) for (int y = 1; y <= 4; y++)
                l.setBlock(FAR72.offset(x, y, z), Blocks.GLASS.defaultBlockState(), 3);
        }
        report(l, t);
    }

    /** A Kin on the west wall, straight ahead of the camera, onto a Sill 72 blocks east: both in this client's level. */
    private static void crossNearStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.wipeFar(l, FAR72);
        VisualCheck.clear(l, FAR72, 8);
        fresh(server, "EYE+LEVITATION");
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR72, 6);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        farGarden(l);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        window(l, FAR72.offset(0, 2, 0), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        report(l, 0);
    }

    /** The same, onto a Sill 1200 blocks off: further than this client is sent chunks, so its far side is a snapshot. */
    /** The far-view scene with a block right behind the near window's wall, inside the crosshair's reach. */
    private static void pickStage(ServerLevel l) {
        crossNearStage(l);
        for (int y = 2; y <= 3; y++) l.setBlock(BASE.offset(-7, y, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
    }

    private static void crossFarStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.clear(l, FAR1200, 8);
        fresh(server, "EYE*2");
        VisualCheck.platform(l, BASE, 16);
        VisualCheck.platform(l, FAR1200, 8);
        walls(l, Blocks.STONE_BRICKS, null);
        props(l);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (int y = 1; y <= 5; y++) for (int z = -6; z <= 6; z++) l.setBlock(FAR1200.offset(-6, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        for (int k = -2; k <= 2; k++) l.setBlock(FAR1200.offset(-1, 1, k), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        l.setBlock(FAR1200.offset(-2, 1, 2), Blocks.TORCH.defaultBlockState(), 3);
        l.setBlock(FAR1200.offset(-3, 1, -2), Blocks.WATER.defaultBlockState(), 3);
        l.setBlock(FAR1200.offset(0, 1, 3), Blocks.OAK_LOG.defaultBlockState(), 3);
        l.setBlock(FAR1200.offset(0, 2, 3), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        force(l, FAR1200, true);
        // written once the forced chunk ticks: ink on a chunk that is only loaded is never read
        later(5, () -> window(l, FAR1200.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, EYES));
        later(15, () -> window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, EYES));
        later(30, () -> report(l, 0));
    }

    /** Standing eye height over the near floor, looking at the floor line on the near wall from {@code d} blocks out. */
    private static float seamPitch(double d) {
        return (float) Math.toDegrees(Math.atan((222.62 - 221.25) / d));
    }

    /** The near windows of the floor seam scene, as the server opened them, for the pixel count. */
    private static volatile List<PortalFrame> seamFrames = List.of();

    private static void floorSeamStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.wipeFar(l, FAR72);
        fresh(server, "EYE+LEVITATION", "RADIAL*2");
        force(l, FAR1200, false);
        // both rooms stand on ground: dirt under the floor, stone below that
        for (int x = -12; x <= 12; x++) for (int z = -10; z <= 10; z++) for (int y = -5; y <= 0; y++) {
            BlockPos at = BASE.offset(x, y, z);
            l.setBlock(at, y == 0 ? floorAt(x, z) : y == -1 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState(), 3);
            BlockPos far = FAR72.offset(x - 2, y, z);
            l.setBlock(far, y == 0 ? floorAt(x, z) : y == -1 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState(), 3);
        }
        // a cave under the far floor, just in front of the far wall
        for (int x = 1; x <= 4; x++) for (int z = -6; z <= 6; z++) for (int y = -3; y <= -2; y++) l.setBlock(FAR72.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        // past the far room, rolling ground with leafy clumps out to the edge of what the far side draws, so it has
        // as many faces to cut as a real place
        for (int x = 11; x <= 30; x++) for (int z = -28; z <= 28; z++) {
            int top = (int) Math.round(1.6 * Math.sin(x * 0.45) + 1.6 * Math.cos(z * 0.37));
            for (int y = -5; y <= top; y++) l.setBlock(FAR72.offset(x, y, z), y == top ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), 2);
            if (Math.floorMod(x * 7 + z * 13, 11) == 0)
                for (int dy = 1; dy <= 3; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                    l.setBlock(FAR72.offset(x + dx, top + dy, z + dz), dx == 0 && dz == 0 && dy < 3 ? Blocks.OAK_LOG.defaultBlockState() : Blocks.OAK_LEAVES.defaultBlockState(), 2);
        }
        walls(l, Blocks.STONE_BRICKS, null);
        for (int y = 1; y <= 5; y++) for (int z = -8; z <= 8; z++) l.setBlock(FAR72.offset(0, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        // under the lower far window the wall stands on bedrock, which a window does not open: the far floor runs up
        // against solid ground there, as it does all round the rim of any window
        for (int y = -2; y <= 0; y++) for (int z = 1; z <= 8; z++) l.setBlock(FAR72.offset(0, y, z), Blocks.BEDROCK.defaultBlockState(), 3);
        for (int k = -2; k <= 2; k++) l.setBlock(FAR72.offset(5, 1, k - 4), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        for (int k = -2; k <= 2; k++) l.setBlock(FAR72.offset(5, 1, k + 4), Blocks.LAPIS_BLOCK.defaultBlockState(), 3);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        window(l, FAR72.offset(0, 2, -4), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        windowAt(l, FAR72.offset(0, 2, 4), Direction.EAST, -0.5, me, InkType.CONJURING, RADIALS);
        window(l, BASE.offset(-6, 2, -4), Direction.EAST, me, InkType.CONJURING, DIAMONDS);
        window(l, BASE.offset(-6, 2, 4), Direction.EAST, me, InkType.CONJURING, RADIALS);
        report(l, 0);
        later(20, () -> seamFrames(l));
        later(100, () -> seamFrames(l));
    }

    private static void seamFrames(ServerLevel l) {
        List<PortalFrame> near = new ArrayList<>();
        for (ActiveSpell s : GlyphService.activeSpells(l)) {
            PortalFrame f = WindowwayService.frameOf(s);
            if (f == null) continue;
            WitchsAtelier.LOGGER.info("[visualcheck] seam window at {} radius {} disc {}", f.center(), String.format("%.3f", f.radius()),
                    String.format("%.3f", f.discRadius()));
            if (f.center().x < 0) near.add(f);
        }
        seamFrames = List.copyOf(near);
    }

    private static net.minecraft.world.level.block.state.BlockState floorAt(int x, int z) {
        return ((x + z) & 1) == 0 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState();
    }

    /** The camera of the last frame drawn, camera-relative, for the pixel counts. */
    private static Matrix4f lastViewProj;
    private static Vec3 lastCam;

    /** Keeps the matrices the level was drawn with (not a picture pass nor a shadow pass). */
    static void onRenderLevel(net.neoforged.neoforge.client.event.RenderLevelStageEvent e) {
        if (e.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        if (com.fimkov.witchsatelier.client.portal.WindowwayClient.inPortalPass()) return;
        lastViewProj = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        lastCam = e.getCamera().getPosition();
    }

    /**
     * Before a floor seam shot is saved: reads the frame back and counts, inside the disc the camera looks at and in
     * the band from the near floor to half a block above it, the pixels that are fog or sky (bluish) and those
     * of the missing texture (magenta, or black). A crop of the band, four times enlarged, is saved beside the shot.
     */
    static void beforeGrab(Minecraft mc, VisualCheck.Shot s) {
        if (!s.name().startsWith("waymark_floor_seam") || lastViewProj == null || lastCam == null) return;
        PortalFrame f = null;
        for (PortalFrame p : seamFrames) if (f == null || Math.abs(p.center().z - s.eye().z) < Math.abs(f.center().z - s.eye().z)) f = p;
        if (f == null) {
            WitchsAtelier.LOGGER.warn("[visualcheck] seam {}: no window to count", s.name());
            return;
        }
        Matrix4f inv = new Matrix4f(lastViewProj).invert();
        double floor = 221.0;
        try (com.mojang.blaze3d.platform.NativeImage img = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = img.getWidth(), h = img.getHeight();
            int band = 0, fog = 0, magenta = 0, black = 0;
            int x0 = w, y0 = h, x1 = -1, y1 = -1;
            org.joml.Vector4f a = new org.joml.Vector4f();
            Vec3 c = f.center().subtract(lastCam);
            for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) {
                float nx = (px + 0.5f) / w * 2 - 1, ny = 1 - (py + 0.5f) / h * 2;
                inv.transform(a.set(nx, ny, 1, 1));
                Vec3 d = new Vec3(a.x / a.w, a.y / a.w, a.z / a.w);
                double dn = d.dot(f.n());
                if (Math.abs(dn) < 1e-9) continue;
                double t = c.dot(f.n()) / dn;
                if (t <= 0) continue;
                Vec3 hit = lastCam.add(d.scale(t));
                if (hit.y < floor || hit.y > floor + 0.5 || f.inPlane(hit) > f.discRadius() * 0.96) continue;
                band++;
                x0 = Math.min(x0, px); x1 = Math.max(x1, px); y0 = Math.min(y0, py); y1 = Math.max(y1, py);
                int v = img.getPixelRGBA(px, py);
                int r = v & 255, g = (v >> 8) & 255, b = (v >> 16) & 255;
                int hi = Math.max(r, Math.max(g, b));
                if (r > 140 && b > 140 && g < 0.45 * Math.min(r, b)) magenta++;
                else if (hi < 10) black++;
                else if (b >= 140 && b - r >= 25) fog++;
            }
            WitchsAtelier.LOGGER.info("[visualcheck] seam {}: band {} px, fog {}, magenta {}, black {} (window at {})", s.name(), band, fog, magenta, black, f.center());
            if (x1 < 0) return;
            x0 = Math.max(0, x0 - 20); y0 = Math.max(0, y0 - 30); x1 = Math.min(w - 1, x1 + 20); y1 = Math.min(h - 1, y1 + 30);
            int k = 4, cw = x1 - x0 + 1, ch = y1 - y0 + 1;
            if (cw * k > 4096) k = Math.max(1, 4096 / cw);
            try (com.mojang.blaze3d.platform.NativeImage crop = new com.mojang.blaze3d.platform.NativeImage(cw * k, ch * k, false)) {
                for (int y = 0; y < ch * k; y++) for (int x = 0; x < cw * k; x++) crop.setPixelRGBA(x, y, img.getPixelRGBA(x0 + x / k, y0 + y / k));
                java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
                dir.mkdirs();
                crop.writeToFile(new java.io.File(dir, "witchsatelier_" + s.name() + "_band.png"));
            }
        } catch (Exception ex) {
            WitchsAtelier.LOGGER.warn("[visualcheck] seam {}: count failed", s.name(), ex);
        }
    }

    /** The same, onto a Sill in the Nether. */
    private static void crossNetherStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        ServerLevel nether = server.getLevel(Level.NETHER);
        VisualCheck.clear(l, BASE, 18);
        fresh(server, "COLUMN*2");
        VisualCheck.platform(l, BASE, 16);
        walls(l, Blocks.STONE_BRICKS, null);
        props(l);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (nether == null) {
            WitchsAtelier.LOGGER.warn("[visualcheck] no Nether to draw a Sill in");
            return;
        }
        VisualCheck.clear(nether, BASE, 8);
        VisualCheck.platform(nether, BASE, 7);
        for (int y = 1; y <= 5; y++) for (int z = -4; z <= 4; z++) nether.setBlock(BASE.offset(-4, y, z), Blocks.NETHER_BRICKS.defaultBlockState(), 3);
        for (int k = -2; k <= 2; k++) nether.setBlock(BASE.offset(2, 1, k), Blocks.GLOWSTONE.defaultBlockState(), 3);
        nether.setBlock(BASE.offset(1, 1, 2), Blocks.MAGMA_BLOCK.defaultBlockState(), 3);
        force(l, FAR1200, false);
        force(nether, BASE, true);
        window(nether, BASE.offset(-4, 2, 0), Direction.EAST, me, InkType.CONJURING, COLUMNS);
        later(10, () -> window(l, BASE.offset(-6, 2, 0), Direction.EAST, me, InkType.CONJURING, COLUMNS));
        later(30, () -> report(l, 0));
    }

    /** The near window of the plain crossing films, its middle 1.5 over the floor, and the far one, 1.2 over its floor. */
    private static final Vec3 PLAIN_NEAR = new Vec3(-5, 222.5, 0.5), PLAIN_FAR = new Vec3(6, 222.2, 1.0);
    private static volatile PortalFrame plainNear, plainFar;

    private static void crossPlainStage(ServerLevel l) {
        MinecraftServer server = l.getServer();
        ServerPlayer me = VisualCheck.player(server);
        plainNear = plainFar = null;
        VisualCheck.clear(l, BASE, 18);
        VisualCheck.platform(l, BASE, 16);
        walls(l, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        props(l);
        if (me != null) me.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        plainAt(l, BASE.offset(-6, 2, 0), Direction.EAST, PLAIN_NEAR);
        plainAt(l, BASE.offset(6, 2, 0), Direction.WEST, PLAIN_FAR);
        later(2, () -> {
            // she walks on the floor for these films, not flies over it
            ServerPlayer p = VisualCheck.player(server);
            if (p != null) {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            }
        });
        later(40, () -> {
            for (ActiveSpell s : GlyphService.activeSpells(l)) {
                PortalFrame f = WindowwayService.frameOf(s);
                if (f == null) continue;
                if (f.center().distanceTo(PLAIN_NEAR) < 0.6) plainNear = f;
                if (f.center().distanceTo(PLAIN_FAR) < 0.6) plainFar = f;
            }
            if (plainNear == null || plainFar == null || plainNear.link() != plainFar.id())
                WitchsAtelier.LOGGER.warn("[visualcheck] cross_plain: the plain pair did not open ({} / {})", plainNear, plainFar);
            else WitchsAtelier.LOGGER.info("[visualcheck] cross_plain: near at {} far at {}", plainNear.center(), plainFar.center());
        });
    }

    // ---- client side ------------------------------------------------------------------------------------------

    /**
     * Each client tick of a waymark shot. The refusal films watch from behind the witch and walk her into the window:
     * the crossing must be seen by her own client, the way a player makes it.
     */
    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) runDue(server);
        if (now.name().equals("waymark_pick") && mc.player != null && mc.level != null && mc.level.getGameTime() % 20 == 0) {
            var raw = mc.player.pick(mc.player.blockInteractionRange(), 1.0F, false);
            var hit = mc.hitResult;
            WitchsAtelier.LOGGER.info("[visualcheck] pick: raw {} at {}{}, crosshair {} at {}", raw.getType(), raw.getLocation(),
                    raw instanceof net.minecraft.world.phys.BlockHitResult b && raw.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                            ? " block " + b.getBlockPos() + " " + mc.level.getBlockState(b.getBlockPos()).getBlock() : "",
                    hit == null ? "null" : hit.getType(), hit == null ? "-" : hit.getLocation());
        }
        if (now.name().startsWith("waymark_cross_plain") && mc.player != null) {
            plainTick(mc, filmTick, now.film(), now.name().endsWith("_sprint") ? 0.28 : 0.22);
            return;
        }
        if (now.name().equals("waymark_cross_back") && mc.player != null) {
            crossBackTick(mc, filmTick);
            return;
        }
        if (now.name().startsWith("waymark_cross") && mc.player != null) {
            crossTick(mc, filmTick);
            return;
        }
        if (!now.name().startsWith("waymark_refuse") || mc.player == null) return;
        if (filmTick < 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            return;
        }
        // a steady walk in from 4.5 blocks out, just through the plane of the window; once she is set back out she
        // stands still, as someone would who has been turned away
        if (filmTick == 20 || filmTick == 70) walkingIn = true;
        double x = mc.player.getX();
        if (x > lastX + 0.2) walkingIn = false;
        lastX = x;
        if (walkingIn && filmTick < 110 && x > -5.4) mc.player.setDeltaMovement(-0.28, 0, 0);
        if ((filmTick >= 30 && filmTick <= 60) || (filmTick >= 78 && filmTick <= 100))
            WitchsAtelier.LOGGER.info("[visualcheck] client t={} at {} yaw {} walking {}", filmTick,
                    String.format("%.2f %.2f %.2f", x, mc.player.getY(), mc.player.getZ()), String.format("%.1f", mc.player.getYRot()), walkingIn);
    }

    /** Server work a scene leaves for later, with the server tick it is due on. */
    private static final List<Object[]> LATER = new ArrayList<>();

    private static void later(int ticks, Runnable r) {
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return;
        synchronized (LATER) {
            LATER.add(new Object[]{server.getTickCount() + ticks, r});
        }
    }

    /** Runs, on the server, the work that has come due; called each client tick of a waymark shot. */
    private static void runDue(MinecraftServer server) {
        server.execute(() -> {
            List<Runnable> due = new ArrayList<>();
            synchronized (LATER) {
                LATER.removeIf(e -> {
                    if ((int) e[0] > server.getTickCount()) return false;
                    due.add((Runnable) e[1]);
                    return true;
                });
            }
            for (Runnable r : due) {
                try {
                    r.run();
                } catch (Throwable t) {
                    WitchsAtelier.LOGGER.warn("[visualcheck] waymark step failed", t);
                }
            }
        });
    }

    private static void force(ServerLevel l, BlockPos at, boolean on) {
        l.setChunkForced(at.getX() >> 4, at.getZ() >> 4, on);
    }

    private static boolean walkingIn;
    private static double lastX;
    private static int crossedAt = -1, crossedBackAt = -1;

    /** A walk through, a turn round, and a walk straight back through the window she came out of. */
    private static void crossBackTick(Minecraft mc, int filmTick) {
        var p = mc.player;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (filmTick < 0) {
            crossedAt = crossedBackAt = -1;
            lastX = p.getX();
            return;
        }
        double x = p.getX();
        if (Math.abs(x - lastX) > 2) {
            if (crossedAt < 0) crossedAt = filmTick;
            else if (crossedBackAt < 0) crossedBackAt = filmTick;
        }
        lastX = x;
        if (crossedAt >= 0 && filmTick == crossedAt + 4) {
            float yaw = p.getYRot() + 180;
            p.setYRot(yaw);
            p.yRotO = yaw;
            p.setYHeadRot(yaw);
        }
        boolean walking = filmTick >= 20 && (crossedAt < 0 || filmTick >= crossedAt + 5) && (crossedBackAt < 0 || filmTick - crossedBackAt < 15);
        if (walking) {
            Vec3 look = p.getLookAngle();
            double h = Math.hypot(look.x, look.z);
            if (h > 1e-3) p.setDeltaMovement(look.x / h * 0.22, p.getDeltaMovement().y, look.z / h * 0.22);
        }
        if (filmTick >= 20 && (crossedBackAt < 0 || filmTick - crossedBackAt < 12))
            WitchsAtelier.LOGGER.info("[visualcheck] cross t={} eye {} yaw {}{}{}", filmTick, String.format("%.3f %.3f %.3f", p.getX(), p.getEyeY(), p.getZ()),
                    String.format("%.1f", p.getYRot()), crossedAt == filmTick ? " CROSSED" : "", crossedBackAt == filmTick ? " CROSSED BACK" : "");
    }

    /**
     * A crossing film: a steady walk west into the window from 6.5 blocks out, first person, and on out of the far
     * window the way she then faces, for a second. Logs where the eye is each tick round the crossing, against the
     * window she went in by and the one she came out of, so a frame from the old side or a snap can be told from the log.
     */
    private static void crossTick(Minecraft mc, int filmTick) {
        var p = mc.player;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (filmTick < 0) {
            crossedAt = -1;
            lastX = p.getX();
            return;
        }
        double x = p.getX();
        if (crossedAt < 0 && Math.abs(x - lastX) > 2) crossedAt = filmTick;
        boolean far = mc.level != null && mc.level.dimension() != Level.OVERWORLD;
        lastX = x;
        if (filmTick >= 20 && (crossedAt < 0 || filmTick - crossedAt < 20)) {
            Vec3 look = p.getLookAngle();
            double h = Math.hypot(look.x, look.z);
            if (h > 1e-3) p.setDeltaMovement(look.x / h * 0.22, p.getDeltaMovement().y, look.z / h * 0.22);
        }
        if (crossedAt < 0 ? filmTick >= 20 : filmTick - crossedAt < 12)
            WitchsAtelier.LOGGER.info("[visualcheck] cross t={} eye {} yaw {} pitch {} {}{}", filmTick,
                    String.format("%.3f %.3f %.3f", p.getX(), p.getEyeY(), p.getZ()), String.format("%.1f", p.getYRot()),
                    String.format("%.1f", p.getXRot()), far ? "other dimension" : "overworld", crossedAt == filmTick ? " CROSSED" : "");
    }

    /** The film tick of the plain crossing film running now, or -1; its speed, and every frame's eye carried back. */
    private static volatile int plainClock = -1;
    private static double plainSpeed;
    private static final List<double[]> PLAIN_FRAMES = new ArrayList<>(), PLAIN_TICKS = new ArrayList<>();
    private static Vec3 plainCam, lastEnd;
    /** How many times she has gone through since the film began, as the drawn frames and the tick samples see it. */
    private static int through, segThrough;

    /**
     * The plain crossing films: a steady walk (or run) west on the floor into the near window from 6.5 blocks out, on
     * out of the far one and across the room into the near one again, as long as the film lasts. Each frame's eye is
     * noted ({@link #plainFrame}), and the eye of each tick ({@link #plainSegment}).
     */
    private static void plainTick(Minecraft mc, int filmTick, int film, double speed) {
        var p = mc.player;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (filmTick < 0) {
            plainClock = -1;
            return;
        }
        plainSpeed = speed;
        if (filmTick >= 20 && filmTick < film - 8) {
            Vec3 look = p.getLookAngle();
            double h = Math.hypot(look.x, look.z);
            if (h > 1e-3) p.setDeltaMovement(look.x / h * speed, p.getDeltaMovement().y, look.z / h * speed);
        }
        plainClock = filmTick >= 22 && filmTick < film - 10 ? filmTick : -1;
        if (filmTick == film - 10) plainSummary();
    }

    /** {@code at} carried back through the pair as many times as she has gone through: where it is on one straight walk. */
    private static Vec3 back(PortalFrame near, PortalFrame far, Vec3 at, int times) {
        for (int i = 0; i < times; i++) at = PortalFrame.mapPoint(far, near, at);
        return at;
    }

    /**
     * Each frame drawn: where the eye is, carried back through the pair once she is through, against the film's clock.
     * A crossing that cannot be told from walking on keeps the eye going west at her speed, neither rising nor dropping
     * by more than the lift onto the far floor, spread over a tick.
     */
    static void plainFrame(Minecraft mc) {
        int clock = plainClock;
        PortalFrame near = plainNear, far = plainFar;
        if (clock < 0 || near == null || far == null) {
            plainCam = null;
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (plainCam == null) through = 0;
        else if (cam.distanceTo(plainCam) > 3) through++;
        plainCam = cam;
        Vec3 back = back(near, far, cam, through);
        double t = clock + mc.getTimer().getGameTimeDeltaPartialTick(true);
        PLAIN_FRAMES.add(new double[]{t, back.x, back.y, back.z, through});
    }

    /**
     * At the start of each client tick: the stretch the frames drawn since the last tick were taken from, her eye from
     * where she was to where she is, carried back through the pair once she is through. Sampled a quarter tick apart, it
     * is what frames drawn at those moments showed, however few frames this machine draws.
     */
    static void plainSegment(Minecraft mc) {
        int clock = plainClock;
        PortalFrame near = plainNear, far = plainFar;
        var p = mc.player;
        if (clock < 0 || near == null || far == null || p == null) {
            lastEnd = null;
            return;
        }
        double eye = p.getEyeHeight();
        Vec3 start = new Vec3(p.xo, p.yo + eye, p.zo), end = new Vec3(p.getX(), p.getY() + eye, p.getZ());
        if (lastEnd == null) segThrough = 0;
        else if (start.distanceTo(lastEnd) > 3) segThrough++;
        lastEnd = end;
        for (int q = 0; q < 4; q++) {
            Vec3 back = back(near, far, start.lerp(end, q / 4.0), segThrough);
            PLAIN_TICKS.add(new double[]{clock + q / 4.0, back.x, back.y, back.z, segThrough});
        }
    }

    private static void plainSummary() {
        plainSummary("frame", PLAIN_FRAMES);
        plainSummary("tick", PLAIN_TICKS);
    }

    /**
     * Logs the eye round each crossing of a plain crossing film, as drawn frames or as quarter-tick samples
     * ({@code what}), and how far any step strays from a steady walk.
     */
    private static void plainSummary(String what, List<double[]> frames) {
        if (frames.size() < 2) {
            frames.clear();
            return;
        }
        List<Double> crossings = new ArrayList<>();
        for (int i = 1; i < frames.size(); i++) if (frames.get(i)[4] != frames.get(i - 1)[4]) crossings.add(frames.get(i)[0]);
        double worst = 0, worstAt = 0, rise = 0, riseAt = 0, backStep = 0;
        for (int i = 1; i < frames.size(); i++) {
            double[] a = frames.get(i - 1), b = frames.get(i);
            double dt = b[0] - a[0];
            if (dt <= 0) continue;
            double dx = b[1] - a[1], dy = b[2] - a[2], dz = b[3] - a[3];
            // the walk is west, at her speed; the most a frame strays from that, and the most it rises or drops
            double stray = Math.sqrt(Math.pow(dx + plainSpeed * dt, 2) + dy * dy + dz * dz);
            if (stray > worst) { worst = stray; worstAt = b[0]; }
            if (Math.abs(dy) > Math.abs(rise)) { rise = dy; riseAt = b[0]; }
            if (dx > backStep) backStep = dx;
            boolean near = false;
            for (double c : crossings) near |= b[0] > c - 2 && b[0] < c + 4;
            if (near) WitchsAtelier.LOGGER.info("[visualcheck] cross_plain {} t={} eye(back) {} step {} through {}", what, String.format("%.3f", b[0]),
                    String.format("%.3f %.3f %.3f", b[1], b[2], b[3]), String.format("%+.3f %+.3f %+.3f", dx, dy, dz), (int) b[4]);
        }
        WitchsAtelier.LOGGER.info("[visualcheck] cross_plain {} summary: speed {} samples {} crossings {} at {}; worst stray {} at t={}, biggest rise {} at t={}, biggest step back {}",
                what, plainSpeed, frames.size(), crossings.size(), crossings, String.format("%.3f", worst), String.format("%.2f", worstAt),
                String.format("%+.3f", rise), String.format("%.2f", riseAt), String.format("%.3f", backStep));
        frames.clear();
    }

    static void finish(Minecraft mc) {
        plainClock = -1;
        plainSummary();
        plainCam = lastEnd = null;
        walkingIn = false;
        crossedAt = -1;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    /** Forgets the stations a scene draws with, so marks left by an earlier run do not claim them first. */
    private static void fresh(MinecraftServer server, String... marks) {
        Set<String> these = Set.of(marks);
        for (ServerLevel lv : server.getAllLevels()) {
            for (ActiveSpell s : GlyphService.activeSpells(lv)) if (these.contains(s.windowMark)) GlyphService.stop(lv, s);
        }
        WindowwayNetwork net = WindowwayNetwork.get(server);
        for (String m : marks) for (WindowwayNetwork.Station st : List.copyOf(net.withMark(m))) net.forget(st.wid());
    }

    private static void walls(ServerLevel l, Block west, Block east) {
        for (int y = 1; y <= 5; y++) for (int z = -8; z <= 8; z++) {
            if (west != null) l.setBlock(BASE.offset(-6, y, z), west.defaultBlockState(), 3);
            if (east != null) l.setBlock(BASE.offset(6, y, z), east.defaultBlockState(), 3);
        }
    }

    /** A few things in the hall, out of the way, so each picture shows where it looks. */
    private static void props(ServerLevel l) {
        l.setBlock(BASE.offset(-3, 1, -7), Blocks.RED_WOOL.defaultBlockState(), 3);
        l.setBlock(BASE.offset(-3, 1, 7), Blocks.BLUE_WOOL.defaultBlockState(), 3);
        l.setBlock(BASE.offset(3, 1, -7), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        l.setBlock(BASE.offset(3, 2, -7), Blocks.LANTERN.defaultBlockState(), 3);
        l.setBlock(BASE.offset(3, 1, 7), Blocks.OAK_LOG.defaultBlockState(), 3);
        l.setBlock(BASE.offset(3, 2, 7), Blocks.OAK_LEAVES.defaultBlockState(), 3);
    }

    /** The far place of the iris and walled-up films: gold, a chest, a little tree and a pig. */
    private static void farGarden(ServerLevel l) {
        for (int y = 1; y <= 5; y++) for (int z = -3; z <= 3; z++) l.setBlock(FAR72.offset(0, y, z), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        for (int k = -2; k <= 2; k++) l.setBlock(FAR72.offset(5, 1, k), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        l.setBlock(FAR72.offset(4, 1, 2), Blocks.CHEST.defaultBlockState(), 3);
        l.setBlock(FAR72.offset(4, 2, -1), Blocks.TORCH.defaultBlockState(), 3);
        l.setBlock(FAR72.offset(6, 1, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
        l.setBlock(FAR72.offset(6, 2, 0), Blocks.OAK_LOG.defaultBlockState(), 3);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) l.setBlock(FAR72.offset(6 + dx, 3, dz), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        var pig = net.minecraft.world.entity.EntityType.PIG.create(l);
        if (pig != null) {
            pig.moveTo(FAR72.getX() + 3.5, FAR72.getY() + 1, FAR72.getZ() - 1.5, 120, 0);
            pig.setNoAi(true);
            l.addFreshEntity(pig);
        }
    }

    private static GlyphSketch sketch(Pt c, double radius, double window, double sign, SignType... signs) {
        GlyphSketch g = new GlyphSketch(c, radius).ring(0, 362).centerSign(SignType.WINDOW, window);
        for (int k = 0; k < signs.length; k++) g.signs(signs[k], 1, Orientation.OUTWARD, sign, 90 + k * 360.0 / signs.length);
        return g;
    }

    private static SurfacePlane plane(BlockPos block, Direction face) {
        return SurfacePlane.of(block, face);
    }

    private static Pt uv(BlockPos block, Direction face) {
        Vec3 c = Vec3.atCenterOf(block).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        return plane(block, face).toUV(c);
    }

    private static List<InkStroke> window(ServerLevel l, BlockPos block, Direction face, ServerPlayer who, InkType ink, SignType... signs) {
        return GlyphService.inscribe(l, plane(block, face), sketch(uv(block, face), 2.0, 1.1, 0.4, signs).strokes, ink, who);
    }

    /** A plain window drawn on {@code block}'s {@code face}, its middle at {@code center}. */
    private static void plainAt(ServerLevel l, BlockPos block, Direction face, Vec3 center) {
        GlyphService.inscribe(l, plane(block, face), new GlyphSketch(plane(block, face).toUV(center), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
    }

    /** A window as {@link #window} draws it, its middle moved {@code dy} blocks up the face. */
    private static List<InkStroke> windowAt(ServerLevel l, BlockPos block, Direction face, double dy, ServerPlayer who, InkType ink, SignType... signs) {
        Vec3 c = Vec3.atCenterOf(block).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)).add(0, dy, 0);
        return GlyphService.inscribe(l, plane(block, face), sketch(plane(block, face).toUV(c), 2.0, 1.1, 0.4, signs).strokes, ink, who);
    }

    private static void plain(ServerLevel l, BlockPos block, Direction face) {
        GlyphService.inscribe(l, plane(block, face), new GlyphSketch(uv(block, face), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, null);
    }

    /** Ink laid down and lit the way a world finds it on waking, read quietly, so blood ink never misfires. */
    private static void quietWindow(ServerLevel l, BlockPos block, Direction face, UUID author, InkType ink, SignType... signs) {
        List<InkStroke> ink2 = GlyphService.inkWithoutReading(l, plane(block, face), sketch(uv(block, face), 2.0, 1.1, 0.4, signs).strokes, ink, author);
        var data = GlyphLevelData.get(l);
        for (InkStroke st : ink2) data.setState(st.id(), StrokeState.ACTIVE, 0xFFFFFF);
        GlyphService.rescanLitGlyphs(l);
    }

    private static ItemStack page(SignType... signs) {
        GlyphSketch g = sketch(new Pt(0, 0), 0.85, 0.5, 0.28, signs);
        var strokes = new ArrayList<GlyphPages.PageStroke>();
        for (double[] d : g.strokes) {
            float[] f = new float[d.length];
            for (int i = 0; i < d.length; i++) f[i] = (float) d[i];
            strokes.add(new GlyphPages.PageStroke(f, InkType.CONJURING));
        }
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(new GlyphPages.Page(List.copyOf(strokes))), 0));
        return paper;
    }

    /** Logs every window that is open and where it looks, now and then through a film. */
    private static void report(ServerLevel l, int t) {
        if (t != 0 && t != 1 && t % 10 != 0) return;
        for (ServerLevel lv : l.getServer().getAllLevels()) {
            for (ActiveSpell s : GlyphService.activeSpells(lv)) {
                PortalFrame f = WindowwayService.frameOf(s);
                if (f == null) continue;
                var st = WindowwayService.stationOf(lv, s);
                WitchsAtelier.LOGGER.info("[visualcheck] t={} {} window mark='{}' role={} id={} link={} at {}", t, lv.dimension().location(),
                        s.windowMark, st == null ? "-" : st.role(), f.id(), f.link(), BlockPos.containing(f.center()));
            }
        }
    }
}
