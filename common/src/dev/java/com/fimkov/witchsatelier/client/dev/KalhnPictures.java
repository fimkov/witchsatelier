package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.world.kalhn.KalhnPlace;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The pictures of the whole town and of the stone city with its dragon, for a folder with shaders and Distant Horizons. */
final class KalhnPictures {
    private KalhnPictures() {}

    static void add(List<VisualCheck.Shot> out) {
        // which way from the town, how far, how high, what height is looked at, the hour, how wide the view
        int[][] town = {{205, 225, 68, 88, 11750, 60}, {200, 235, 70, 85, 11700, 62}, {160, 225, 62, 88, 11800, 62}, {340, 230, 62, 88, 900, 62},
                {120, 185, 45, 112, 900, 62}, {60, 185, 45, 112, 11750, 62}, {150, 190, 30, 112, 12100, 62}, {35, 190, 60, 112, 600, 62}, {92, 215, 12, 108, 11900, 60}, {115, 175, 80, 105, 12700, 62}, {205, 175, 60, 112, 11750, 62}, {250, 180, 50, 112, 11600, 62}};
        for (int i = 0; i < town.length; i++) {
            int[] q = town[i];
            out.add(new VisualCheck.Shot("kalhn_ptown_" + i, i == 0 ? 5000 : 420, l -> {
                KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
                double a = Math.toRadians(q[0]);
                Vec3 eye = new Vec3(s.cx() + Math.cos(a) * q[1], 62 + q[2], s.cz() + Math.sin(a) * q[1]), at = new Vec3(s.cx(), q[3], s.cz());
                VisualCheck.player(l.getServer()).setGameMode(GameType.SPECTATOR);
                l.setDayTime(q[4]);
                l.setWeatherParameters(100000, 0, false, false);
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> { mc.options.hideGui = true; mc.options.fov().set(q[5]); });
                VisualCheck.later(l, 5, () -> KalhnWorldShots.aim(l, new Vec3[]{eye, at}));
                VisualCheck.later(l, 80, () -> KalhnWorldShots.aim(l, new Vec3[]{eye, at}));
                VisualCheck.later(l, 330, () -> l.setDayTime(q[4]));
                VisualCheck.later(l, 4900, () -> { if (VisualCheck.now().name().endsWith("ptown_0")) l.setDayTime(q[4]); });
            }, new Vec3(0, 200, 0), 0, 0, false));
        }
        // which labyrinth, where the eye is in it, what it looks at; where before her the dragon is when the picture is taken
        // (how far, how much aside, how high), which way it flies there, how fast it climbs, how hard it turns, and how long it has flown
        double[][] city = {{0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 5}, {0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 7}, {0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 9},
                {0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 11}, {0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 13}, {0, 250, 118, 40, 130, 44, 150, 32, 4, -1, 50, 0.10, -1.8, 15},
                // the city alone, then with the dragon farther off
                {0, 250, 100, 40, 110, 66, 170, 0}, {0, 34, 92, 34, 160, 62, 160, 0}, {0, 260, 88, 250, 120, 60, 120, 0}, {0, 40, 84, 250, 170, 62, 110, 0},
                {0, 250, 100, 40, 110, 66, 170, 48, 12, 4, 50, 0.10, -1.8, 5}, {0, 34, 92, 34, 160, 62, 160, 48, -12, 4, -50, 0.10, 1.8, 5}, {0, 260, 88, 250, 120, 60, 120, 48, 10, 4, 130, 0.10, -1.8, 5}, {0, 40, 84, 250, 170, 62, 110, 48, -10, 6, 60, 0.10, -1.8, 5}};
        for (int i = 0; i < city.length; i++) {
            double[] q = city[i];
            out.add(new VisualCheck.Shot("kalhn_pcity_" + i, 460, l -> {
                ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
                l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
                Labyrinths.Cell c = new Labyrinths.Cell((int) q[0], 0);
                LabyrinthPlan plan = Labyrinths.plan(lab, c);
                Vec3 corner = Vec3.atLowerCornerOf(c.corner()), eye = corner.add(q[1], q[2], q[3]), at = corner.add(q[4], q[5], q[6]);
                Vec3 on = at.subtract(eye).normalize(), side = on.cross(new Vec3(0, 1, 0)).normalize();
                Minecraft mc = Minecraft.getInstance();
                LabyrinthShots.place(l, lab, eye, at);
                VisualCheck.later(l, 20, () -> mc.execute(() -> mc.options.renderDistance().set(24)));
                LabyrinthShots.clear(lab);
                if (q[7] == 0) return;
                int from = 395 - (int) q[13], till = 470;
                float yaw = (float) (Math.toDegrees(Math.atan2(on.x, -on.z)) + q[10]);
                Vec3 mid = eye.add(on.scale(q[7])).add(side.scale(q[8])).add(0, q[9], 0);
                // back along the curve from where it is to be when the picture is taken
                Vec3[] way = new Vec3[till - from + 1];
                float[] turned = new float[way.length];
                int now = 460 - from;
                way[now] = mid;
                turned[now] = yaw;
                for (int k = now; k > 0; k--) { turned[k - 1] = (float) (turned[k] - q[12]); way[k - 1] = way[k].subtract(step(turned[k], q[11])); }
                for (int k = now; k < way.length - 1; k++) { turned[k + 1] = (float) (turned[k] + q[12]); way[k + 1] = way[k].add(step(turned[k + 1], q[11])); }
                VisualCheck.later(l, from - 20, () -> LabyrinthShots.wake(lab, plan, corner));
                for (int k = 0; k < way.length; k++) {
                    int n = k;
                    VisualCheck.later(l, from + k, () -> {
                        LabyrinthDragonEntity d = LabyrinthShots.dragon;
                        if (d == null) return;
                        d.setNoGravity(true);
                        d.setPos(way[n]);
                        d.setDeltaMovement(step(turned[n], q[11]));
                        d.setYRot(turned[n]);
                        d.setYBodyRot(turned[n]);
                        d.setYHeadRot(turned[n]);
                        d.setOnGround(false);
                        d.mood(LabyrinthDragonEntity.Mood.HUNTING);
                        if (d.act() != LabyrinthDragonEntity.Act.FLY) d.act(LabyrinthDragonEntity.Act.FLY);
                    });
                }
            }, Vec3.ZERO, 0, 0, false));
        }
    }

    private static Vec3 step(float yaw, double climb) {
        return Vec3.directionFromRotation(0, yaw).scale(0.5).add(0, climb, 0);
    }
}
