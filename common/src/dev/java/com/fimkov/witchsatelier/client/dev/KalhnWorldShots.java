package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlan;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** Kalhn where the world itself has made it, with the shore its ferry goes to. */
final class KalhnWorldShots {
    private KalhnWorldShots() {}

    private static boolean made;

    static void add(List<VisualCheck.Shot> out) {
        // where the eye is and what it looks at
        shot(out, "kalhn_x0_shore", 1500, 26, 100, s -> new Vec3[]{new Vec3(s.pier().getX() + 11, s.floor() + 9, s.land() + 13), new Vec3(s.cx(), 92, s.cz())});
        shot(out, "kalhn_x1_pier", 3000, 26, 60, s -> new Vec3[]{new Vec3(s.pier().getX() + 13, 70, s.land() - 9), new Vec3(s.pier().getX() - 4, 65, s.land() + 3)});
        shot(out, "kalhn_x2_air", 6000, 26, 60, s -> new Vec3[]{new Vec3(s.cx() - 135, 172, s.cz() + 160), new Vec3(s.cx(), 92, s.cz() + 10)});
        shot(out, "kalhn_x3_market", 3000, 12, 200, s -> new Vec3[]{new Vec3(s.cx() + 2, 76, s.cz() + 64), new Vec3(s.cx() + 2, 69, s.cz() + 84)});
        shot(out, "kalhn_x4_landing", 3000, 26, 60, s -> new Vec3[]{new Vec3(s.cx() + 26, 69, s.cz() + 134), new Vec3(s.cx() + 2, 68, s.cz() + 100)});
        shot(out, "kalhn_x5_high", 6000, 32, 60, s -> new Vec3[]{new Vec3(s.cx() + 190, 230, s.cz() + s.run() + 250), new Vec3(s.cx(), 70, s.cz() + 60)});
        shot(out, "kalhn_x6_ferry", 3000, 26, 1000, s -> new Vec3[]{new Vec3(s.pier().getX() - 7, 69.5, s.pier().getZ() + 5), new Vec3(s.pier().getX() + 6, 64, s.pier().getZ() - 14)});
    }

    private static void shot(List<VisualCheck.Shot> out, String name, int time, int far, int film, Function<KalhnPlace.Site, Vec3[]> look) {
        out.add(new VisualCheck.Shot(name, far > 20 ? 900 : 460, l -> {
            KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
            if (s == null) { WitchsAtelier.LOGGER.info("[visualcheck] kalhn: no place in this world"); return; }
            var p = VisualCheck.player(l.getServer());
            p.setGameMode(GameType.SPECTATOR);
            if (!made) {
                made = true;
                long t0 = System.nanoTime();
                for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) l.getChunk((s.cx() >> 4) + x, (s.cz() >> 4) + z);
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} made in {} ms", s, (System.nanoTime() - t0) / 1_000_000);
            }
            p.teleportTo(l, s.cx(), 90, s.cz() + 90, 0, 0);
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(far); mc.options.fov().set(62); });
            VisualCheck.later(l, 60, () -> aim(l, look.apply(s)));
            VisualCheck.later(l, far > 20 ? 885 : 445, () -> {
                AABB all = AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8, 0, 300);
                var folk = l.getEntitiesOfClass(TownWitchEntity.class, all);
                var boats = l.getEntitiesOfClass(FerryEntity.class, all);
                WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} people ({} on their feet), {} ferry at {}", folk.size(), folk.stream().filter(e -> !e.isSleeping()).count(), boats.size(), boats.isEmpty() ? "-" : boats.get(0).position() + " away " + boats.get(0).away() + " rowed by " + boats.get(0).ferryman());
                if (name.contains("x6") && !boats.isEmpty() && !boats.get(0).away() && !boats.get(0).underway()) boats.get(0).castOff();
                aim(l, look.apply(s));
            });
        }, new Vec3(0, 200, 0), 0, 0, false, film, null));
    }

    private static void aim(ServerLevel l, Vec3[] look) {
        var p = VisualCheck.player(l.getServer());
        Vec3 d = look[1].subtract(look[0]);
        p.getInventory().clearContent();
        p.teleportTo(l, look[0].x, look[0].y - p.getEyeHeight(), look[0].z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }
}
