package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.ElementHorse;
import com.fimkov.witchsatelier.entity.HorseKind;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The horses of the elements (made only when asked for by name, {@code horses_...}): {@code horses_<kind>_0..3} each
 * standing, turned; {@code horses_lineup} and {@code horses_lineup_night} all five side by side;
 * {@code film_horses_run_<kind>} each walking, galloping and jumping round the camera with a rider on its back;
 * {@code film_horses_ride_<kind>} ridden by the player, seen from behind and from the front;
 * {@code film_horses_ring_<kind>} drawn, stepping out of its ring, and falling apart as the ring is broken;
 * {@code film_horses_lava} the Fire Horse crossing a lake of lava.
 */
final class HorseShots {
    private HorseShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double RING = 4.4;
    private static ElementHorse horse;
    private static SpellFilms.Glyph glyph;
    private static Vec3 last;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("horses_") || s.name().startsWith("film_horses_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        double y = B.getY();
        for (HorseKind k : HorseKind.values()) {
            String n = k.name().toLowerCase(Locale.ROOT);
            for (int i = 0; i < 4; i++) {
                int yaw = new int[]{125, 90, 0, 235}[i];
                out.add(new VisualCheck.Shot("horses_" + n + "_" + i, 45, l -> { ModelShots.meadow(l, 6000); spawn(l, k, 0.5, 0.5, yaw, false); },
                        new Vec3(0.5, y + 2.5, 3.7), 180, 15, false));
            }
            for (int night = 0; night < 2; night++) {
                long time = night == 0 ? 5000 : 18000;
                out.add(new VisualCheck.Shot("film_horses_run_" + n + (night == 0 ? "" : "_night"), 35, l -> running(l, k, time), new Vec3(0.5, y + 2.9, 0.5), 180, 14, false, 250, HorseShots::run));
            }
            out.add(new VisualCheck.Shot("film_horses_ride_" + n, 35, l -> { ModelShots.meadow(l, 6000); spawn(l, k, 8, 0, 180, true); },
                    new Vec3(8, y + 2.62, 0), 180, 10, false, 240, (l, t) -> {
                // the harness moves the player after the stage is set, which unseats it
                var p = VisualCheck.player(l.getServer());
                if (t == 1 && p != null && horse != null) p.startRiding(horse, true);
            }));
            out.add(new VisualCheck.Shot("film_horses_ring_" + n, 30, l -> ring(l, k), new Vec3(3.9, y + 3.1, 4.3), 138, 22, false, 190, HorseShots::ringFilm));
        }
        for (int night = 0; night < 2; night++) {
            long time = night == 0 ? 5000 : 18000;
            out.add(new VisualCheck.Shot("horses_lineup" + (night == 0 ? "" : "_night"), 60, l -> lineup(l, time), new Vec3(0.5, y + 2.7, 6.9), 180, 9, false));
        }
        out.add(new VisualCheck.Shot("film_horses_lava", 35, HorseShots::lava, new Vec3(0.5, y + 3.4, 4.6), 180, 20, false, 160, HorseShots::crossing));
        return out;
    }

    private static ElementHorse spawn(ServerLevel l, HorseKind kind, double x, double z, float yaw, boolean ai) {
        ElementHorse h = kind.type().create(l);
        h.moveTo(x, B.getY() + 1, z, yaw, 0);
        h.setYBodyRot(yaw);
        h.setYHeadRot(yaw);
        h.conjure(VisualCheck.player(l.getServer()));
        h.setNoAi(!ai);
        l.addFreshEntity(h);
        return horse = h;
    }

    private static void lineup(ServerLevel l, long time) {
        ModelShots.meadow(l, time);
        HorseKind[] order = {HorseKind.EARTH, HorseKind.FIRE, HorseKind.WATER, HorseKind.LIGHT, HorseKind.WIND};
        for (int i = 0; i < 5; i++) spawn(l, order[i], 0.5 + (i - 2) * 2.7, 0.5 + Math.abs(i - 2) * 0.5, 118 - i * 4, false);
    }

    private static void running(ServerLevel l, HorseKind k, long time) {
        ModelShots.meadow(l, time);
        spawn(l, k, 0.5 + RING, 0.5, 0, true);
        Mob rider = ModEntities.TOWN_WITCH.get().create(l);
        rider.moveTo(horse.position());
        rider.setNoAi(true);
        l.addFreshEntity(rider);
        rider.startRiding(horse, true);
        last = null;
    }

    /** Round the camera: at a walk, then at its full speed, with two jumps. */
    private static void run(ServerLevel l, int t) {
        if (horse == null || !horse.isAlive()) return;
        double ahead = Math.atan2(horse.getZ() - 0.5, horse.getX() - 0.5) + 0.45;
        horse.getNavigation().stop();
        horse.getMoveControl().setWantedPosition(0.5 + Math.cos(ahead) * RING, B.getY() + 1, 0.5 + Math.sin(ahead) * RING, t < 90 ? 0.45 : 1.15);
        if ((t == 150 || t == 205) && horse.onGround()) {
            Vec3 v = horse.getDeltaMovement();
            horse.setDeltaMovement(v.x * 1.5, 0.55, v.z * 1.5);
            horse.hasImpulse = true;
        }
        if (t == 249) for (var e : List.copyOf(horse.getPassengers())) e.discard();
    }

    private static void ring(ServerLevel l, HorseKind k) {
        ModelShots.meadow(l, 12300);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            if (Math.hypot(x, z) < 4.3) l.setBlock(B.offset(x, 0, z), ((x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState(), 2);
        var plane = SurfacePlane.of(B, Direction.UP);
        glyph = SpellFilms.page(GlyphLibrary.byName(k.name().toLowerCase(Locale.ROOT) + "_horse"), plane, plane.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), 2, new Vec3(0, 0, -1));
        GlyphService.inscribe(l, glyph.plane(), glyph.open(), null);
    }

    private static void ringFilm(ServerLevel l, int t) {
        if (t == 15) GlyphService.inscribe(l, glyph.plane(), glyph.closer(), null);
        for (var s : List.copyOf(GlyphService.activeSpells(l))) {
            if (!glyph.plane().equals(s.plane)) continue;
            // turned side-on to the camera as soon as it is there, so each film shows the same
            if (s.age() < 4) for (ElementHorse h : horses(l)) { h.setNoAi(true); h.moveTo(h.getX(), h.getY(), h.getZ(), 75, 0); h.setYBodyRot(75); h.setYHeadRot(75); }
            if (t == 110) GlyphService.eraseStrokes(l, List.copyOf(s.strokes));
        }
    }

    private static List<ElementHorse> horses(ServerLevel l) {
        return l.getEntitiesOfClass(ElementHorse.class, new net.minecraft.world.phys.AABB(B).inflate(20));
    }

    private static void lava(ServerLevel l) {
        ModelShots.meadow(l, 14000);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (Math.hypot(x, z) < 6.5) l.setBlock(B.offset(x, 0, z), Blocks.LAVA.defaultBlockState(), 2);
        spawn(l, HorseKind.FIRE, -5.5, -3.5, -90, true);
    }

    private static void crossing(ServerLevel l, int t) {
        horse.getNavigation().stop();
        if (t > 15) horse.getMoveControl().setWantedPosition(14, B.getY() + 1, -1, 0.9);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        if (mc.player == null) return;
        mc.gui.getChat().clearMessages(false);
        mc.getToasts().clear();
        if (now.name().startsWith("film_horses_run_")) {
            var h = mc.level.getEntitiesOfClass(ElementHorse.class, mc.player.getBoundingBox().inflate(20)).stream().findFirst().orElse(null);
            if (h == null) return;
            // a little ahead of it, eased, as a hand turns a camera
            Vec3 to = h.position().subtract(mc.player.position());
            double a = Math.atan2(to.z, to.x), was = last == null ? a : Math.atan2(last.z, last.x);
            double d = Math.IEEEremainder(a - was, Math.PI * 2), eased = last == null ? a : was + d * 0.35;
            last = new Vec3(Math.cos(eased), 0, Math.sin(eased));
            mc.player.setYRot((float) Math.toDegrees(eased) - 90);
            mc.player.setXRot(14);
        }
        if (now.name().startsWith("film_horses_ride_")) {
            if (filmTick < 0) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.keyUp.setDown(false);
                mc.options.keyJump.setDown(false);
                return;
            }
            boolean go = filmTick > 15 && filmTick < now.film() - 25;
            mc.options.keyUp.setDown(go);
            if (go) mc.player.setYRot(mc.player.getYRot() - 4.2f);
            mc.player.setXRot(16);
            // a jump held to the full and let go
            mc.options.keyJump.setDown(filmTick >= 60 && filmTick < 72 || filmTick >= 160 && filmTick < 172);
            if (filmTick == 120) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (filmTick >= now.film() - 2) mc.options.keyUp.setDown(false);
        }
    }
}
