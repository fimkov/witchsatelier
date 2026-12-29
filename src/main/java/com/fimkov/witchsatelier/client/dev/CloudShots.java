package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.CloudBlock;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.spell.CloudBed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Tetia's Cloud: small and large at rest, one swelling up from its ring, someone falling onto it, someone asleep on it, one
 * thinning away under two pigs and a sleeper, a bedroom at dusk, the rag brushing it aside, and the player's own eyes
 * falling on it and going to sleep.
 */
final class CloudShots {
    private CloudShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final BlockPos ROOM = B.offset(0, 0, -2);
    private static RemotePlayer standIn;
    private static double fallY, fallV;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("cloud_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(shot("cloud_small", 70, l -> { meadow(l); glyph(l, B, 1.0, true); }, 4.2, 4.0, 4.2, 0, 1.3, 0));
        out.add(shot("cloud_wide", 90, l -> { meadow(l); glyph(l, B, 2.2, true); }, 6.4, 5.4, 6.4, 0, 1.4, 0));
        out.add(shot("cloud_great", 100, l -> { meadow(l); glyph(l, B, 4.2, true); }, 10.2, 7.4, 10.2, 0, 1.4, 0));
        out.add(shot("cloud_grass", 80, l -> {
            meadow(l);
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++)
                l.setBlock(B.offset(x, 1, z), (Math.floorMod(x * 5 + z * 3, 7) == 0 ? Blocks.OXEYE_DAISY : Blocks.SHORT_GRASS).defaultBlockState(), 2);
            glyph(l, B, 1.6, true);
        }, 4.4, 4.2, 4.4, 0, 1.3, 0));
        out.add(shot("cloud_near", 70, l -> { meadow(l); glyph(l, B, 1.4, true); }, 3.0, 2.3, 3.0, 0, 1.5, 0));
        out.add(shot("cloud_above", 70, l -> { meadow(l); glyph(l, B, 1.4, true); }, 0.4, 5.6, 1.6, 0, 1.4, 0));
        out.add(shot("cloud_night", 70, l -> { meadow(l); l.setDayTime(15000); glyph(l, B, 1.6, true); }, 4.4, 3.7, 4.4, 0, 1.3, 0));
        out.add(shot("cloud_lying", 80, l -> { meadow(l); glyph(l, B, 1.5, true); }, 3.0, 3.9, 3.0, 0, 1.6, 0));
        out.add(shot("cloud_bedroom", 90, CloudShots::bedroom, 2.3, 4.2, 2.6, -0.9, 1.3, -3.0));
        out.add(shot("cloud_rag", 80, l -> {
            meadow(l);
            glyph(l, B, 1.4, true);
            var p = VisualCheck.player(l.getServer());
            if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.RAG.get()));
        }, 1.4, 2.6, 2.6, 0, 1.0, 0.3));

        out.add(shot("cloud_village", 600, l -> {
            meadow(l);
            for (int x = -15; x <= 15; x += 6) for (int z = -15; z <= 15; z += 6) glyph(l, B.offset(x, 0, z), 1.0, true);
        }, 24, 13, 24, 0, 1, 0));
        out.add(film("cloud_film_swell", l -> { meadow(l); glyph(l, B, 1.6, false); }, 5.0, 4.2, 5.0, 0, 1.3, 0, 130, (l, t) -> {
            if (t == 14) close(l, B, 1.6);
        }));
        out.add(film("cloud_film_fall", l -> { meadow(l); glyph(l, B, 1.6, true); }, 5.2, 3.9, 5.2, 0, 2.1, 0, 170, null));
        out.add(film("cloud_film_sleep", l -> { meadow(l); l.setDayTime(13200); glyph(l, B, 1.5, true); }, 3.4, 4.0, 3.4, 0, 1.5, 0, 200, null));
        out.add(film("cloud_film_disperse", l -> {
            meadow(l);
            glyph(l, B, 1.9, true);
        }, 5.3, 4.4, 5.3, 0, 1.3, 0, 125, (l, t) -> {
            if (t == 1) { pig(l, B.offset(-1, 3, 0)); pig(l, B.offset(1, 3, 1)); }
            if (t == 45) for (var s : GlyphService.activeSpells(l)) GlyphService.stop(l, s);
        }));
        out.add(film("cloud_film_bedroom", CloudShots::bedroom, 2.3, 4.2, 2.6, -0.9, 1.3, -3.0, 220, null));
        out.add(new VisualCheck.Shot("cloud_fp_fall", 40, l -> {
            meadow(l);
            glyph(l, B, 2.0, true);
        }, new Vec3(0.5, B.getY() + 9.5, 0.5), 180, 40, true, 170, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 5) { com.fimkov.witchsatelier.WitchsAtelier.LOGGER.info("[cloudshots] before the fall: health {}", p.getHealth()); p.setHealth(20); p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); }
            if (t == 169) com.fimkov.witchsatelier.WitchsAtelier.LOGGER.info("[cloudshots] after the fall: health {}, y {}", p.getHealth(), p.getY());
        }));
        out.add(new VisualCheck.Shot("cloud_fp_sleep", 40, l -> {
            meadow(l);
            l.setDayTime(13500);
            glyph(l, B, 1.6, true);
        }, new Vec3(0.5, B.getY() + 3.2, 1.2), 180, 30, true, 90, (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null) return;
            if (t == 2) { p.setGameMode(GameType.SURVIVAL); p.getAbilities().flying = false; p.onUpdateAbilities(); }
            if (t == 30) {
                CloudBed bed = CloudBed.nearest(l, p.position(), 8, 1);
                if (bed != null) bed.lieDown(p, p.position());
                com.fimkov.witchsatelier.WitchsAtelier.LOGGER.info("[cloudshots] sleeping: {} spawn {}", p.isSleeping(), p.getRespawnPosition());
            }
            if (t == 86 && p.isSleeping()) p.stopSleepInBed(true, true);
        }));
        return out;
    }

    private static VisualCheck.Shot shot(String name, int delay, java.util.function.Consumer<ServerLevel> setup, double x, double y, double z, double tx, double ty, double tz) {
        return new VisualCheck.Shot(name, delay, setup, eye(x, y, z), yaw(x, z, tx, tz), pitch(x, y, z, tx, ty, tz), false);
    }

    private static VisualCheck.Shot film(String name, java.util.function.Consumer<ServerLevel> setup, double x, double y, double z, double tx, double ty, double tz,
                                         int length, java.util.function.BiConsumer<ServerLevel, Integer> during) {
        return new VisualCheck.Shot(name, 60, setup, eye(x, y, z), yaw(x, z, tx, tz), pitch(x, y, z, tx, ty, tz), false, length, during);
    }

    private static Vec3 eye(double x, double y, double z) {
        return new Vec3(B.getX() + 0.5 + x, B.getY() + y, B.getZ() + 0.5 + z);
    }

    private static float yaw(double x, double z, double tx, double tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z));
    }

    private static float pitch(double x, double y, double z, double tx, double ty, double tz) {
        return (float) -Math.toDegrees(Math.atan2(ty - y, Math.hypot(tx - x, tz - z)));
    }

    // ---- scenes --------------------------------------------------------------------------------------------------------

    private static void meadow(ServerLevel l) {
        VisualCheck.clear(l, B, 18);
        for (int x = -18; x <= 18; x++) for (int z = -18; z <= 18; z++) {
            l.setBlock(B.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            int k = Math.floorMod(x * 7349 + z * 9151 + x * z * 31, 23);
            if (Math.hypot(x, z) < 5.6) continue;
            BlockState s = k < 6 ? Blocks.SHORT_GRASS.defaultBlockState() : k == 7 ? Blocks.OXEYE_DAISY.defaultBlockState()
                    : k == 9 ? Blocks.AZURE_BLUET.defaultBlockState() : k == 11 ? Blocks.DANDELION.defaultBlockState() : null;
            if (s != null) l.setBlock(B.offset(x, 1, z), s, 2);
        }
        l.setDayTime(5000);
        l.setWeatherParameters(12000, 0, false, false);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        if (p.isSleeping()) p.stopSleepInBed(true, true);
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    /** A small panelled room, its near side open to the camera, a cloud in the corner for a bed. */
    private static void bedroom(ServerLevel l) {
        meadow(l);
        l.setDayTime(12650);
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), beam = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), wall = Blocks.WHITE_TERRACOTTA.defaultBlockState();
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 3; z++) {
            l.setBlock(B.offset(x, 0, z), plank, 2);
            l.setBlock(B.offset(x, 5, z), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 2);
            for (int y = 1; y <= 4; y++) {
                boolean side = x == -4 || x == 4 || z == -5;
                l.setBlock(B.offset(x, y, z), !side ? Blocks.AIR.defaultBlockState() : y == 1 ? plank : (x == -4 || x == 4) && z == -5 ? beam : wall, 2);
            }
        }
        // a wide window to the evening over the bed, another to the west
        for (int x = -2; x <= 0; x++) for (int y = 2; y <= 3; y++) l.setBlock(B.offset(x, y, -5), Block.updateFromNeighbourShapes(Blocks.GLASS_PANE.defaultBlockState(), l, B.offset(x, y, -5)), 3);
        for (int z = -3; z <= -1; z++) for (int y = 2; y <= 3; y++) l.setBlock(B.offset(-4, y, z), Block.updateFromNeighbourShapes(Blocks.GLASS_PANE.defaultBlockState(), l, B.offset(-4, y, z)), 3);
        for (int y = 1; y <= 3; y++) l.setBlock(B.offset(3, y, -4), Blocks.BOOKSHELF.defaultBlockState(), 3);
        l.setBlock(B.offset(2, 1, -4), Blocks.BOOKSHELF.defaultBlockState(), 3);
        l.setBlock(B.offset(2, 2, -4), Blocks.POTTED_AZURE_BLUET.defaultBlockState(), 3);
        l.setBlock(B.offset(3, 1, -2), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST), 3);
        l.setBlock(B.offset(1, 4, -3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
        l.setBlock(B.offset(3, 1, 0), Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true), 3);
        for (int x = 0; x <= 2; x++) for (int z = 0; z <= 1; z++) l.setBlock(B.offset(x, 1, z), Blocks.LIGHT_BLUE_CARPET.defaultBlockState(), 3);
        glyph(l, B.offset(-1, 0, -3), 1.1, true);
    }

    private static void pig(ServerLevel l, BlockPos at) {
        VisualCheck.spawn(l, EntityType.PIG, at);
        for (var pig : l.getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, new net.minecraft.world.phys.AABB(at).inflate(1))) pig.setNoAi(false);
    }

    private static void glyph(ServerLevel l, BlockPos at, double radius, boolean closed) {
        SurfacePlane plane = SurfacePlane.of(at, Direction.UP);
        Pt c = plane.toUV(Vec3.atCenterOf(at).add(0, 0.5, 0));
        GlyphService.inscribe(l, plane, new GlyphSketch(c, radius).ring(0, closed ? 362 : 325)
                .centerSign(SignType.BILLOWING, 0.5).signs(SignType.COLLECTION, 4, Orientation.OUTWARD, 0.28, 0).strokes, null);
    }

    private static void close(ServerLevel l, BlockPos at, double radius) {
        SurfacePlane plane = SurfacePlane.of(at, Direction.UP);
        GlyphService.inscribe(l, plane, new GlyphSketch(plane.toUV(Vec3.atCenterOf(at).add(0, 0.5, 0)), radius).ring(320, 364).strokes, null);
    }

    // ---- the client's part: a stand-in who falls and sleeps -------------------------------------------------------------

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int film) {
        if (mc.level == null) return;
        String n = now.name();
        mc.options.fov().set(n.startsWith("cloud_fp") || n.equals("cloud_rag") ? 70 : n.endsWith("bedroom") ? 60 : 48);
        if (n.equals("cloud_film_fall")) {
            RemotePlayer s = standIn(mc, 0.5, film < 0 ? B.getY() + 9 : fallY, 0.5);
            if (film < 12) { fallY = B.getY() + 9; fallV = 0; }
            else {
                // as the player's own body moves: gravity, drag, and the cloud's bounce
                double floor = B.getY() + 1 + 9 / 16.0;
                double to = fallY + fallV;
                if (to <= floor && fallV < 0) {
                    fallY = floor;
                    fallV = -fallV > CloudBlock.BOUNCE_FROM ? Math.min(CloudBlock.BOUNCE_MOST, -fallV * CloudBlock.BOUNCE) : 0;
                } else fallY = to;
                fallV = fallY == floor && fallV <= 0 ? 0 : (fallV - 0.08) * 0.98;
            }
            s.yo = s.getY(); s.yOld = s.getY();
            s.setPos(0.5, fallY, 0.5);
            s.setOnGround(fallY <= B.getY() + 1 + 9 / 16.0 + 1e-6);
            return;
        }
        boolean room = n.endsWith("bedroom");
        if (n.equals("cloud_lying") || room || n.equals("cloud_film_sleep")) {
            BlockPos head = room ? B.offset(-1, 1, -4) : B.offset(0, 1, -1);
            RemotePlayer s = standIn(mc, head.getX() + 0.5, head.getY() + 1, head.getZ() + 0.5);
            boolean asleep = !n.equals("cloud_film_sleep") || film >= 30 && film < 165;
            if (asleep && mc.level.getBlockState(head).getBlock() instanceof CloudBlock) {
                if (!s.isSleeping()) {
                    s.setSleepingPos(head);
                    s.setPose(Pose.SLEEPING);
                }
                s.setPos(head.getX() + 0.5, head.getY() + 0.6875, head.getZ() + 0.5);
            } else {
                s.clearSleepingPos();
                s.setPose(Pose.STANDING);
                s.setPos(0.5, B.getY() + 1 + 9 / 16.0, 0.9);
                s.setOnGround(true);
            }
            s.xo = s.xOld = s.getX(); s.yo = s.yOld = s.getY(); s.zo = s.zOld = s.getZ();
            return;
        }
        drop();
    }

    static void finish() {
        if (standIn != null) Minecraft.getInstance().options.fov().set(70);
        drop();
    }

    private static void drop() {
        if (standIn != null) standIn.discard();
        standIn = null;
    }

    private static RemotePlayer standIn(Minecraft mc, double x, double y, double z) {
        if (standIn == null || standIn.isRemoved()) {
            standIn = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("cloudsleeper".getBytes()), "Sleeper"));
            standIn.setId(Integer.MAX_VALUE - 94);
            standIn.setPos(x, y, z);
            mc.level.addEntity(standIn);
        }
        return standIn;
    }
}
