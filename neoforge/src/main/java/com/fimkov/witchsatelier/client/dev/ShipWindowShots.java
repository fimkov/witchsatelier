package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.compat.SableFilm;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * A Windowway on the wall of a Sable ship under way, and its pair in a wall on land: seen from the shore, from aboard, from a
 * shore so far that the ship is only told of, and gone through both ways. Named {@code film_shipwindow_...}.
 */
final class ShipWindowShots {
    private ShipWindowShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final int BUILD = 40, SAIL = 60;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!ModList.get().isLoaded("sable")) return out;
        // the ship goes off behind the camera; through the window on land one looks along its deck at what it passes
        out.add(shot("shore", B.offset(0, 0, 24), new Vec3(4.5, 4.1, 24.5), 90, 2, false, 220, null));
        out.add(shot("outside", B.offset(0, 0, 24), new Vec3(2, 7, 12), 180 - 20, 14, false, 220, null));
        out.add(shot("distant", B.offset(0, 0, 700), new Vec3(4.5, 4.1, 700.5), 90, 2, false, 220, null));
        // on the deck, before the window: the land in it stands still while the ship goes
        out.add(shot("aboard", B.offset(0, 0, 24), new Vec3(-2.2, 3.7, 0.5), 90, 2, true, 220, (l, t) -> {
            walk(l, t, 1000, 1000);
        }));
        out.add(shot("through", B.offset(0, 0, 24), new Vec3(1.6, 3.7, 24.5), 90, 42, true, 260, (l, t) -> walk(l, t, 100, 145)));
        out.add(shot("out", B.offset(0, 0, 24), new Vec3(-2.2, 3.7, 0.5), 90, 2, true, 260, (l, t) -> walk(l, t, 68, 96)));
        return out;
    }

    /** She stands on her feet, and walks straight on for a while. */
    private static void walk(ServerLevel l, int t, int from, int to) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (t == SAIL - 5 && p != null) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (t >= from && t < to) Minecraft.getInstance().execute(() -> {
            var me = Minecraft.getInstance().player;
            if (me == null) return;
            double yaw = Math.toRadians(me.getYRot());
            me.setDeltaMovement(-Math.sin(yaw) * 0.2, me.getDeltaMovement().y, Math.cos(yaw) * 0.2);
        });
        if (t % 20 == 10 && t < from) Minecraft.getInstance().execute(() -> {
            var hit = Minecraft.getInstance().hitResult;
            if (hit != null) WitchsAtelier.LOGGER.info("[visualcheck] ship look t{} {} {} {}", t, hit.getType(), hit.getLocation(),
                    hit instanceof net.minecraft.world.phys.BlockHitResult b ? Minecraft.getInstance().level.getBlockState(b.getBlockPos()) : "");
        });
        if (t >= from - 2 && t < to + 10 && t % 3 == 0 && p != null) WitchsAtelier.LOGGER.info("[visualcheck] ship walk t{} {} at {}", t, p.onGround(), p.position());
    }

    private static VisualCheck.Shot shot(String name, BlockPos shore, Vec3 eye, float yaw, float pitch, boolean first, int film, BiConsumer<ServerLevel, Integer> also) {
        return new VisualCheck.Shot("film_shipwindow_" + name, 120, l -> stage(l, shore), eye.add(Vec3.atLowerCornerOf(B)), yaw, pitch, first, film, (l, t) -> {
            if (t == BUILD) SableFilm.assemble(l, B.offset(-12, 1, -5), B.offset(3, 9, 5));
            if (t >= BUILD) SableFilm.drift(l, t < SAIL ? Vec3.ZERO : t < SAIL + 30 ? new Vec3(0, 1.2, 0) : new Vec3(0.4, 0.5, -3.2), t < SAIL + 30 ? 0 : 0.16);
            if (also != null) also.accept(l, t);
            if (t == SAIL + 60) for (ActiveSpell s : GlyphService.activeSpells(l)) if (WindowwayService.frameOf(s) != null) WitchsAtelier.LOGGER.info("[visualcheck] ship window {}", WindowwayService.frameOf(s));
        });
    }

    private static void stage(ServerLevel l, BlockPos shore) {
        SableFilm.clearShips(l);
        SpellFilms.stage(l, false);
        for (ActiveSpell s : List.copyOf(GlyphService.activeSpells(l))) if (WindowwayService.frameOf(s) != null) GlyphService.eraseStrokes(l, List.copyOf(s.strokes));
        for (BlockPos p : BlockPos.betweenClosed(B.offset(-14, -1, -8), B.offset(8, 12, 30))) l.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        // the ship: a deck with a house on it at the left, its door of light looking along the deck
        for (int x = -11; x <= 2; x++) for (int z = -3; z <= 3; z++) {
            put(l, x, 1, z, Math.abs(z) == 3 || x == 2 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
            if ((Math.abs(z) == 3 || x == 2) && x > -7) put(l, x, 2, z, Blocks.SPRUCE_FENCE);
        }
        for (int x = -11; x <= -7; x++) for (int z = -3; z <= 3; z++) for (int y = 2; y <= 8; y++)
            if (x == -11 || x == -7 || Math.abs(z) == 3 || y == 8) put(l, x, y, z, y == 8 ? Blocks.DARK_OAK_PLANKS : Blocks.OAK_PLANKS);
        for (int y = 2; y <= 8; y++) put(l, -1, y, 0, Blocks.STRIPPED_SPRUCE_LOG);
        put(l, 1, 2, -2, Blocks.BARREL);
        put(l, 0, 2, -2, Blocks.BARREL);
        put(l, 1, 3, -2, Blocks.LANTERN);
        put(l, 1, 2, 2, Blocks.CHEST);
        l.setBlock(B.offset(-2, 3, 3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), 3);
        // the land: a lawn with a stone wall, flowers and a cow
        for (int x = -3; x <= 9; x++) for (int z = -5; z <= 5; z++) for (int y = -1; y <= 0; y++) l.setBlock(shore.offset(x, y, z), (y == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 3);
        for (int z = -4; z <= 4; z++) for (int y = 1; y <= 7; y++) l.setBlock(shore.offset(-1, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        for (int x = 0; x <= 5; x++) for (int z = -1; z <= 1; z++) l.setBlock(shore.offset(x, 1, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        int[][] flowers = {{3, -3}, {5, 3}, {7, -1}, {8, 2}, {4, 4}};
        for (int[] f : flowers) l.setBlock(shore.offset(f[0], 1, f[1]), (f[0] % 2 == 0 ? Blocks.POPPY : Blocks.CORNFLOWER).defaultBlockState(), 3);
        l.setBlock(shore.offset(8, 1, -3), Blocks.OAK_LOG.defaultBlockState(), 3);
        l.setBlock(shore.offset(8, 2, -3), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        var cow = EntityType.COW.spawn(l, shore.offset(6, 1, -2), MobSpawnType.COMMAND);
        if (cow != null) cow.setNoAi(true);
        // what the ship passes: a row of pillars and an island
        for (int n = 0; n < 9; n++) for (int y = -4; y <= 6 + n % 3 * 2; y++) l.setBlock(B.offset(13 + n % 2 * 4, y, -4 - n * 5), (n % 2 == 0 ? Blocks.QUARTZ_BRICKS : Blocks.TERRACOTTA).defaultBlockState(), 3);
        UUID who = new UUID(7, 7);
        window(l, SurfacePlane.of(B.offset(-7, 4, 0), Direction.EAST), Vec3.atLowerCornerOf(B).add(-6, 4, 0.5), who);
        window(l, SurfacePlane.of(shore.offset(-1, 3, 0), Direction.EAST), Vec3.atLowerCornerOf(shore).add(0, 4, 0.5), who);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p != null) p.getInventory().clearContent();
    }

    private static void put(ServerLevel l, int x, int y, int z, Block b) {
        l.setBlock(B.offset(x, y, z), b.defaultBlockState(), 3);
    }

    private static void window(ServerLevel l, SurfacePlane plane, Vec3 at, UUID who) {
        var g = new GlyphSketch(plane.toUV(at), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).signs(SignType.COLUMN, 2, Orientation.OUTWARD, 0.4, 90);
        var drawn = GlyphService.inkWithoutReading(l, plane, g.strokes, InkType.CONJURING, who);
        for (var s : drawn) GlyphLevelData.get(l).setState(s.id(), StrokeState.ACTIVE, 0xFFFFFF);
        GlyphService.rescanLitGlyphs(l);
    }
}
