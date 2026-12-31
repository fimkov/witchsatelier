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
        int[][] town = {{205, 225, 68, 88, 11750, 60}, {200, 235, 70, 85, 11700, 62}, {160, 225, 62, 88, 11800, 62}, {340, 230, 62, 88, 900, 62}};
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
        // which labyrinth, where the eye is in it, what it looks at, how far before her the dragon glides, how much aside and lower, and how it is turned
        double[][] city = {{0, 250, 118, 40, 130, 44, 150, 27, -13, -4, -40}, {0, 250, 112, 40, 130, 50, 150, 26, -11, 0, 30}, {0, 250, 118, 40, 130, 44, 150, 26, 11, -5, 140}, {0, 250, 104, 40, 130, 52, 150, 24, -10, -2, -120},
                {2, 250, 118, 40, 130, 44, 150, 26, -11, -3, 40}, {0, 250, 118, 40, 130, 44, 150, 27, -13, -4, -40}};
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
                mc.execute(() -> mc.options.gamma().set(1.0));
                LabyrinthShots.place(l, lab, eye, at);
                // the last as somebody sees it whose game shows no more than that
                VisualCheck.later(l, 20, () -> mc.execute(() -> mc.options.renderDistance().set(VisualCheck.now().name().endsWith("city_5") ? 8 : 24)));
                LabyrinthShots.clear(lab);
                VisualCheck.later(l, 340, () -> {
                    LabyrinthShots.wake(lab, plan, corner);
                    LabyrinthDragonEntity d = LabyrinthShots.dragon;
                    Vec3 p = eye.add(on.scale(q[7])).add(side.scale(q[8])).add(0, q[9], 0);
                    float yaw = (float) (Math.toDegrees(Math.atan2(on.x, -on.z)) + q[10]);
                    d.setNoGravity(true);
                    d.moveTo(p.x, p.y, p.z, yaw, 0);
                    d.setYBodyRot(yaw);
                    d.setYHeadRot(yaw);
                    d.setOnGround(false);
                    d.mood(LabyrinthDragonEntity.Mood.HUNTING);
                    d.gaze(eye.add(side.scale(q[8] * 2)));
                    d.act(LabyrinthDragonEntity.Act.GLIDE);
                });
            }, Vec3.ZERO, 0, 0, false));
        }
    }
}
