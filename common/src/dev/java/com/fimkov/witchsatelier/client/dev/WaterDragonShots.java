package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Qifrey's Water Dragon ({@code film_waterdragon_*}): over a plain on an overcast day from afar and from near by, from the
 * eyes of who calls it, by night, and in the labyrinth on the blue dragon. Each film begins with a call from a ring.
 */
final class WaterDragonShots {
    private WaterDragonShots() {}

    private static final int CALL = 12, LONG = 400;
    /** The plain it is filmed on. */
    private static BlockPos field;
    private static Vec3 ring = Vec3.ZERO;
    private static float yaw, pitch;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_waterdragon_") || s.name().startsWith("film_rain_ends");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(plain("far", 6000, true, new Vec3(104, 34, 20), new Vec3(0, 62, 0)));
        out.add(plain("near", 7500, true, new Vec3(30, 3, 26), new Vec3(0, 17, 0)));
        out.add(plain("crowd", 7500, true, new Vec3(17, 11, 15), new Vec3(-1, 2, -1)));
        out.add(plain("close", 7500, true, new Vec3(22, 15, 20), new Vec3(-4, 20, 0)));
        out.add(plain("clear", 4500, false, new Vec3(-60, 12, 46), new Vec3(0, 34, 0)));
        out.add(plain("night", 17000, true, new Vec3(44, 8, 40), new Vec3(0, 30, 0)));
        out.add(new VisualCheck.Shot("film_waterdragon_caster", 260, l -> {
            stage(l, 6500, true);
            LabyrinthShots.place(l, l, Vec3.atLowerCornerOf(field).add(0.5, 1.62, 34), Vec3.atLowerCornerOf(field).add(0.5, 1, 0));
            ServerPlayer p = VisualCheck.player(l.getServer());
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, page());
        }, Vec3.ZERO, 0, 0, true, LONG, (l, t) -> {
            if (t == CALL) PageService.handleQuickClose(VisualCheck.player(l.getServer()));
        }));
        // the same look up as the rain ends, with no dragon: what a shader pack does with its clouds by itself
        out.add(new VisualCheck.Shot("film_rain_ends_caster", 260, l -> {
            stage(l, 6500, true);
            LabyrinthShots.place(l, l, Vec3.atLowerCornerOf(field).add(0.5, 1.62, 34), Vec3.atLowerCornerOf(field).add(0.5, 1, 0));
        }, Vec3.ZERO, 0, 0, true, 300, (l, t) -> {
            if (t == CALL) l.setWeatherParameters(12000, 0, false, false);
        }));
        out.add(new VisualCheck.Shot("film_waterdragon_labyrinth", 600, l -> labyrinth(l, 0), Vec3.ZERO, 0, 0, false, LONG, WaterDragonShots::during));
        return out;
    }

    private static ItemStack page() {
        ItemStack page = new ItemStack(ModItems.TORN_PAGE.get());
        page.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(GlyphLibrary.fresh(GlyphLibrary.byName("water_dragon"))), 0));
        return page;
    }

    private static VisualCheck.Shot plain(String name, int time, boolean rain, Vec3 eye, Vec3 at) {
        return new VisualCheck.Shot("film_waterdragon_" + name, 260, l -> {
            stage(l, time, rain);
            Vec3 mid = Vec3.atLowerCornerOf(field);
            LabyrinthShots.place(l, l, mid.add(eye), mid.add(at));
        }, Vec3.ZERO, 0, 0, false, LONG, WaterDragonShots::during);
    }

    private static void stage(ServerLevel l, int time, boolean rain) {
        if (field == null) {
            var found = l.findClosestBiome3d(b -> b.is(Biomes.PLAINS), new BlockPos(900, 70, 900), 6400, 64, 64);
            BlockPos near = found == null ? new BlockPos(900, 70, 900) : found.getFirst();
            field = ground(l, near);
            WitchsAtelier.LOGGER.info("[visualcheck] water dragon over {}", field);
        }
        gone(l);
        l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, l.getServer());
        l.setDayTime(time);
        l.setWeatherParameters(rain ? 0 : 100000, rain ? 100000 : 0, rain, false);
        l.setRainLevel(rain ? 1 : 0);
        ring = Vec3.atBottomCenterOf(ground(l, field.offset(0, 0, 14)));
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7, r = 1 + i * 1.1;
            var m = EntityType.HUSK.spawn(l, ground(l, field.offset(Mth.floor(Math.cos(a) * r), 0, Mth.floor(Math.sin(a) * r))), MobSpawnType.COMMAND);
            if (m != null) {
                m.setTarget(null);
                m.setPersistenceRequired();
            }
        }
    }

    private static BlockPos ground(ServerLevel l, BlockPos at) {
        // a chunk that is not there yet has no height
        l.getChunk(at);
        return l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    private static void gone(ServerLevel l) {
        List<net.minecraft.world.entity.Entity> gone = new ArrayList<>();
        for (var e : l.getAllEntities()) if (e instanceof WaterDragonEntity || e.getType() == EntityType.HUSK) gone.add(e);
        gone.forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static void labyrinth(ServerLevel l, int cell) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(cell, 0);
        LabyrinthPlan p = Labyrinths.plan(lab, c);
        LabyrinthShots.clear(lab);
        gone(lab);
        Vec3 home = Vec3.atLowerCornerOf(c.corner()), bed = LabyrinthShots.at(p.bed);
        var v = LabyrinthShots.seenFrom(p, bed.add(0, 12, 0), 26, 40);
        LabyrinthShots.place(l, lab, home.add(v.eye()).add(0, 4, 0), home.add(bed).add(0, 13, 0));
        LabyrinthShots.wake(lab, p, home);
        LabyrinthShots.dragon.puppet = false;
        LabyrinthShots.dragon.setHealth(LabyrinthShots.dragon.getMaxHealth());
        ring = home.add(bed);
    }

    private static void during(ServerLevel l, int t) {
        if (t == CALL || t == 300) {
            int up = 0;
            for (var e : l.getAllEntities()) if (e.getType() == EntityType.HUSK && e.isAlive()) {
                up++;
                if (t == 300) WitchsAtelier.LOGGER.info("[visualcheck] left: {} from the middle, {} of health", e.position().subtract(Vec3.atLowerCornerOf(field)), ((net.minecraft.world.entity.LivingEntity) e).getHealth());
            }
            WitchsAtelier.LOGGER.info("[visualcheck] husks on their feet at {}: {}", t, up);
        }
        if (t != CALL) return;
        ServerLevel in = (ServerLevel) VisualCheck.player(l.getServer()).level();
        var recipe = GlyphLibrary.byName("water_dragon");
        Vec3 at = ring;
        if (in != l) {
            // the ring sends it fourteen blocks and a little off: so that it strikes the dragon
            at = LabyrinthShots.dragon.position().add(0, 0, 15.3);
        }
        PageService.castOnSurface(in, GlyphLibrary.fresh(recipe), SurfacePlane.of(BlockPos.containing(at).below(), Direction.UP), at, null);
        WitchsAtelier.LOGGER.info("[visualcheck] called from {}, spells {}", at, GlyphService.activeSpells(in).size());
    }

    /** Who called it looks up after it, and down with it. */
    static void clientTick(Minecraft mc, VisualCheck.Shot s, int film) {
        if (!s.name().endsWith("caster") || mc.player == null) return;
        if (film < 0) { yaw = mc.player.getYRot(); pitch = mc.player.getXRot(); return; }
        WaterDragonEntity d = null;
        for (var e : mc.level.entitiesForRendering()) if (e instanceof WaterDragonEntity w) d = w;
        float toYaw = yaw, toPitch = 3;
        if (d != null && d.path() != null && film < CALL + 230) {
            Vec3 to = d.age(1) < d.path().strike ? d.head() : d.position().add(0, 3, 0);
            to = to.subtract(mc.player.getEyePosition());
            toYaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            toPitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())), -72, 30);
        }
        if (s.name().startsWith("film_rain") && film > CALL && film < CALL + 90) toPitch = -72;
        yaw += Mth.wrapDegrees(toYaw - yaw) * 0.12f;
        pitch += (toPitch - pitch) * 0.12f;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
    }
}
