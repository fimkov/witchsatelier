package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.world.labyrinth.CityBlocks;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Over the labyrinth's city on winged shoes, and the dragon left to its own wits ({@code film_dragonfly_*}): once she turns
 * off as it leaps, comes down and hides, once she stays where she is. She flies by her keys, the camera is another's.
 */
final class FlyShots {
    private FlyShots() {}

    private enum Stage { STAND, OFF, OVER, WAIT, SWERVE, DOWN, WALK, IN, FELL }

    private static LabyrinthPlan plan;
    private static Vec3 home = Vec3.ZERO, start = Vec3.ZERO, over = Vec3.ZERO, eye, aim;
    private static List<Vec3> way = List.of();
    private static List<Vec3> route = List.of();
    private static double cruise, walked;
    private static Stage stage = Stage.STAND;
    private static int since, cutUntil;
    private static boolean roared, hurried;
    private static Vec3 fixed;
    private static ArmorStand cam;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_dragonfly_");
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(
                new VisualCheck.Shot("film_dragonfly_escape", 500, l -> city(l, 2), Vec3.ZERO, 0, 0, false, 1500, FlyShots::during),
                new VisualCheck.Shot("film_dragonfly_caught", 500, l -> city(l, 2), Vec3.ZERO, 0, 0, false, 900, FlyShots::during));
    }

    /** The highest thing in a column of the city, in its own numbers. */
    private static int top(double x, double z, int about) {
        int best = 0;
        for (int dx = -about; dx <= about; dx++) for (int dz = -about; dz <= about; dz++) {
            // the towers go up into the rock over the city, and that is no roof
            int y = 104;
            while (y > 0 && plan.at(Mth.floor(x) + dx, y, Mth.floor(z) + dz) == CityBlocks.AIR) y--;
            best = Math.max(best, y);
        }
        return best;
    }

    private static void city(ServerLevel l, int cell) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(cell, 0);
        plan = Labyrinths.plan(lab, c);
        home = Vec3.atLowerCornerOf(c.corner());
        l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
        // struck down in the film before, or in the last run
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null || !mc.player.isDeadOrDying()) return;
            mc.player.respawn();
            mc.setScreen(null);
        });
        LabyrinthShots.clear(lab);
        LabyrinthShots.whole(lab, c);
        Vec3 bed = LabyrinthShots.at(plan.bed);
        // a house to hide in, some way from its bed, and the last place under the open sky before its door
        way = List.of();
        double best = 1e9;
        Spot from = new Spot(plan.bed.x() + 8, plan.bed.y(), plan.bed.z() + 8);
        for (Spot s : plan.homes) {
            double far = LabyrinthShots.at(s).distanceTo(bed);
            if (far < 45 || far > 110) continue;
            List<Vec3> one = LabyrinthShots.onFoot(plan, from, s);
            int i = one.size() - 1;
            while (i > 0 && top(one.get(i).x, one.get(i).z, 1) >= one.get(i).y) i--;
            int in = one.size() - i;
            if (i <= 0 || in < 7 || in > 26 || LabyrinthShots.sees(plan, one.get(i).add(0, 2, 0), one.getLast().add(0, 1.2, 0), 0.3)) continue;
            // deep enough in that nobody looks in upon her from the door
            double how = Math.abs(far - 70) * 0.3 - in;
            if (how > best) continue;
            best = how;
            way = one.subList(i, one.size());
        }
        Vec3 down = way.isEmpty() ? bed : way.get(0);
        Vec3 mid = bed.lerp(down, 0.55);
        over = new Vec3(mid.x, top(mid.x, mid.z, 5) + 12, mid.z);
        route(bed);
        WitchsAtelier.LOGGER.info("[visualcheck] fly: from {} over {} at {} down to {}, {} blocks in; the bed {} is {} off", start, over, cruise, down, way.size(), bed, Math.round(start.distanceTo(bed)));
        LabyrinthShots.wake(lab, plan, home);
        LabyrinthShots.dragon.moveTo(home.x + bed.x - 9, bed.y, home.z + bed.z - 9, yaw(bed.subtract(start)), 0);
        LabyrinthShots.dragon.setYBodyRot(yaw(bed.subtract(start)));
        Labyrinths.settle(LabyrinthShots.dragon, plan, c);
        Vec3 at = home.add(start);
        LabyrinthShots.place(l, lab, at.add(0, 1.62, 0), home.add(over));
        stage = Stage.STAND;
        since = cutUntil = 0;
        roared = hurried = false;
        eye = aim = fixed = null;
        walked = 0;
    }

    /** From a street far off to there at one height, between the towers and as low as that goes. */
    private static void route(Vec3 bed) {
        int n = LabyrinthPlan.SIZE / 3;
        int[] tops = new int[n * n];
        for (int i = 0; i < tops.length; i++) tops[i] = top(i % n * 3 + 1.5, i / n * 3 + 1.5, 3);
        int end = (int) (over.z / 3) * n + (int) (over.x / 3);
        double most = 0;
        for (int high = (int) over.y; high < 100 && most < 95; high += 3) {
            int[] on = new int[n * n];
            java.util.Arrays.fill(on, -1);
            java.util.ArrayDeque<Integer> next = new java.util.ArrayDeque<>(List.of(end));
            on[end] = end;
            while (!next.isEmpty()) {
                int c = next.poll(), x = c % n, z = c / n;
                for (int q = 0; q < 9 && tops[c] < 70; q++) {
                    int sx = x * 3 + q % 3, sz = z * 3 + q / 3, y = top(sx, sz, 1) + 1;
                    Vec3 v = new Vec3(sx + 0.5, y, sz + 0.5);
                    double far = v.subtract(bed).horizontalDistance();
                    if (far < most + 3 || far > 125 || !plan.walked(new Spot(sx, y, sz))) continue;
                    most = far;
                    start = v;
                    cruise = high;
                    route = new java.util.ArrayList<>();
                    for (int k = c; ; k = on[k]) {
                        route.add(new Vec3(k % n * 3 + 1.5, high, k / n * 3 + 1.5));
                        if (k == end) break;
                    }
                }
                for (int k = 0; k < 8; k++) {
                    int a = x + new int[]{1, -1, 0, 0, 1, 1, -1, -1}[k], b = z + new int[]{0, 0, 1, -1, 1, -1, 1, -1}[k], c2 = b * n + a;
                    if (a < 4 || b < 4 || a >= n - 4 || b >= n - 4 || on[c2] >= 0 || tops[c2] + 5 > high) continue;
                    on[c2] = c;
                    next.add(c2);
                }
            }
            WitchsAtelier.LOGGER.info("[visualcheck] fly: at {} it goes {} far", high, Math.round(most));
        }
    }

    /** The farthest point of the way on that nothing stands before. */
    private static Vec3 ahead(Vec3 at) {
        int near = 0;
        for (int i = 0; i < route.size(); i++) if (route.get(i).distanceToSqr(at) < route.get(near).distanceToSqr(at)) near = i;
        int far = near;
        for (int i = near + 1; i < route.size() && i < near + 16; i++) {
            boolean free = true;
            for (double s = 0; s <= 1 && free; s += 0.04) {
                Vec3 v = at.lerp(route.get(i), s);
                free = top(v.x, v.z, 1) + 2 < v.y;
            }
            if (free) far = i;
        }
        return route.get(Math.min(route.size() - 1, Math.max(far, near + 1)));
    }

    private static void during(ServerLevel l, int t) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        LabyrinthDragonEntity d = LabyrinthShots.dragon;
        if (p == null || d == null) return;
        if (t == 1) {
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setHealth(20);
            p.getInventory().clearContent();
            SpellFilms.flightShoes(p);
            d.puppet = false;
        }
        if (t == 34) PageService.handleBootsJoin(p);
        if (t % 20 == 0) WitchsAtelier.LOGGER.info("[visualcheck] fly {}: {} | {} {} {} at {} | she {} up {} {} off, health {}, aloft {}, seen {}", t, stage, DragonProbe.plan(d), d.mood(), d.act(), d.position().subtract(home),
                p.position().subtract(home), Math.round(p.getY() - d.getY()), Math.round(Math.hypot(p.getX() - d.getX(), p.getZ() - d.getZ())), Math.round(p.getHealth()), DragonProbe.aloft(d, p), DragonProbe.sees(d, p));
    }

    private static float yaw(Vec3 d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    private static void to(Stage s) {
        stage = s;
        since = 0;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        LocalPlayer p = mc.player;
        if (p == null || t < 0 || plan == null || LabyrinthShots.dragon == null || p.level().dimension() != LabyrinthDragonEntity.LABYRINTH) return;
        LabyrinthDragonEntity d = LabyrinthShots.dragon;
        if (t >= now.film() - 2) {
            keys(mc, false, false, false, false, false);
            mc.setCameraEntity(p);
            return;
        }
        if (t < 2) return;
        since++;
        steer(mc, p, d, now.name().endsWith("escape"));
        // with the eyes elsewhere the game does not say where she is
        if (mc.getConnection() != null) mc.getConnection().send(new ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
        film(mc, p, d, t);
    }

    // ------------------------------------------------------------------------------------------------ on her keys

    private static void keys(Minecraft mc, boolean ahead, boolean back, boolean up, boolean down, boolean push) {
        mc.options.keyUp.setDown(ahead);
        mc.options.keyDown.setDown(back);
        mc.options.keyJump.setDown(up);
        mc.options.keyShift.setDown(down);
        mc.options.keySprint.setDown(push);
    }

    private static void turn(LocalPlayer p, Vec3 to, float soft) {
        Vec3 v = to.subtract(p.getEyePosition());
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(v) - p.getYRot()) * soft);
        p.setXRot(p.getXRot() + (Mth.clamp((float) -Math.toDegrees(Math.atan2(v.y, v.horizontalDistance())), -70, 60) - p.getXRot()) * soft);
    }

    private static void steer(Minecraft mc, LocalPlayer p, LabyrinthDragonEntity d, boolean escape) {
        Vec3 goal = home.add(over), at = p.position();
        double fast = p.getDeltaMovement().horizontalDistance();
        if (p.hurtTime > 5 && stage.ordinal() < Stage.DOWN.ordinal()) to(Stage.FELL);
        switch (stage) {
            case STAND -> {
                turn(p, goal, 0.1f);
                keys(mc, false, false, false, false, false);
                if (since > 36 && !p.onGround()) to(Stage.OFF);
            }
            case OFF -> {
                // straight up between the houses, by a push or two
                turn(p, goal, 0.12f);
                boolean high = at.y > cruise - 3;
                keys(mc, false, false, !high, false, false);
                if (high && since > 60) to(Stage.OVER);
            }
            case OVER -> {
                Vec3 high = home.add(ahead(at.subtract(home)));
                double off = goal.subtract(at).horizontalDistance();
                turn(p, high, 0.15f);
                keys(mc, off > 5, off < 9 + fast * 7 && fast > 0.4, at.y < high.y - 2, false, off > 40 && fast < 0.3 && since % 20 == 12);
                if (off < 7 && fast < 0.4) to(Stage.WAIT);
            }
            case WAIT -> {
                turn(p, d.position().add(0, 5, 0), 0.12f);
                keys(mc, false, false, at.y < goal.y - 1, at.y > goal.y + 1, false);
                if (escape && d.act() == Act.LEAP) {
                    Vec3 off = at.subtract(d.position()).multiply(1, 0, 1).normalize(), left = off.yRot(Mth.HALF_PI), land = home.add(way.get(0)).subtract(at);
                    fixed = at.add(left.scale(left.dot(land) > 0 ? 30 : -30));
                    to(Stage.SWERVE);
                }
                if (escape && since > 520) to(Stage.DOWN);
            }
            case SWERVE -> {
                // off to one side with a push, while it is on its way up
                turn(p, fixed, 0.5f);
                keys(mc, true, since > 13, false, false, since == 5);
                if (since > 34) to(Stage.DOWN);
            }
            case DOWN -> {
                Vec3 land = home.add(way.get(0));
                double off = land.subtract(at).horizontalDistance();
                turn(p, land.add(0, off > 14 ? Math.max(4, at.y - land.y) : 2, 0), 0.2f);
                keys(mc, off > 0.8, off < 5 + fast * 7 && fast > 0.35, false, off < 2.2, off > 30 && fast < 0.5 && since % 24 == 14);
                if (off < 1.4) p.setDeltaMovement(land.subtract(at).x * 0.2, p.getDeltaMovement().y, land.subtract(at).z * 0.2);
                if (p.onGround() && at.y < land.y + 1.2) to(Stage.WALK);
            }
            case WALK, IN -> {
                keys(mc, false, false, false, false, false);
                walked = Math.min(way.size() - 1.01, walked + (stage == Stage.IN ? 0 : hurried ? 0.27 : 0.2));
                Vec3 next = home.add(LabyrinthShots.along(way, walked)), v = next.subtract(at);
                turn(p, stage == Stage.IN ? home.add(way.get(0)).add(0, 1.6, 0) : home.add(LabyrinthShots.along(way, walked + 1.5)).add(0, 1.4, 0), stage == Stage.IN ? 0.08f : 0.25f);
                Vec3 by = v.multiply(1, 0, 1).scale(0.5);
                p.setDeltaMovement(by.x, v.y > 0.4 && p.onGround() ? 0.42 : p.getDeltaMovement().y, by.z);
                p.setShiftKeyDown(!hurried);
                if (stage == Stage.WALK && walked >= way.size() - 1.02) to(Stage.IN);
            }
            case FELL -> {
                keys(mc, false, false, false, false, false);
                if (since > 24 && since % 10 == 0 && p.onGround() && p.isAlive()) {
                    // up again, and into the nearest house there is
                    Spot from = new Spot(Mth.floor(at.x - home.x), Mth.floor(at.y - home.y + 0.1), Mth.floor(at.z - home.z));
                    List<Vec3> best = List.of();
                    for (Spot s : plan.homes) {
                        if (LabyrinthShots.at(s).distanceTo(LabyrinthShots.at(from)) > 60) continue;
                        List<Vec3> one = LabyrinthShots.onFoot(plan, from, s);
                        if (one.size() > 3 && (best.isEmpty() || one.size() < best.size())) best = one;
                    }
                    WitchsAtelier.LOGGER.info("[visualcheck] fly: she runs {} blocks", best.size());
                    if (best.isEmpty()) return;
                    way = best;
                    walked = 0;
                    hurried = true;
                    to(Stage.WALK);
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the camera

    private static boolean open(Vec3 v) {
        Vec3 q = v.subtract(home);
        for (double x = -0.5; x <= 0.5; x += 0.5) for (double y = -0.5; y <= 0.5; y += 0.5) for (double z = -0.5; z <= 0.5; z += 0.5)
            if (plan.at(Mth.floor(q.x + x), Mth.floor(q.y + y), Mth.floor(q.z + z)) != CityBlocks.AIR) return false;
        return true;
    }

    private static boolean sees(Vec3 from, Vec3 to, double shy) {
        return LabyrinthShots.sees(plan, from.subtract(home), to.subtract(home), shy);
    }

    private static void film(Minecraft mc, LocalPlayer p, LabyrinthDragonEntity d, int t) {
        Vec3 she = p.position().add(0, 1.1, 0), beast = d.position().add(0, 5, 0);
        if (!roared && d.act() == Act.ROAR) {
            roared = true;
            cutUntil = t + 84;
            eye = null;
        }
        Vec3 want = null, to;
        double least = 1e9;
        if (t < cutUntil) {
            // the beast alone, seen from before it as its head comes round
            to = beast.add(Vec3.directionFromRotation(0, d.yBodyRot).scale(5)).add(0, 1.5, 0);
            if (eye == null) {
                Vec3 on = she.subtract(beast).multiply(1, 0, 1).normalize();
                for (int turn = -6; turn <= 6; turn++) for (int far = 16; far <= 25; far += 3) for (int up = -2; up <= 10; up += 3) {
                    Vec3 one = beast.add(on.yRot(turn * 0.3f).scale(far)).add(0, up, 0);
                    double how = Math.abs(Math.abs(turn) - 2) * 1.5 + Math.abs(far - 20) * 0.4 + Math.abs(up - 1) * 0.6;
                    if (how < least && open(one) && sees(one, beast, 4)) { least = how; want = one; }
                }
            } else want = eye;
        } else {
            boolean in = stage == Stage.IN || stage == Stage.WALK, alone = !roared || t < 40;
            Vec3 who = stage == Stage.IN ? home.add(way.get(0)).add(0, 2, 0) : she;
            Vec3 off = alone ? start.subtract(over).multiply(1, 0, 1) : who.subtract(beast).multiply(1, 0, 1);
            double apart = alone ? 0 : off.length();
            off = off.length() < 2 ? new Vec3(0, 0, -1) : off.normalize();
            // both in one picture: from behind her, and the more from the side the nearer they are to each other
            double back = alone ? 5.5 : Mth.clamp(20 - apart * 0.25, 8, 16);
            to = alone ? she : who.lerp(beast, apart > 60 ? 0.2 : in ? 0.4 : 0.45);
            for (int up = in ? 3 : -4; up <= 26; up += 2) for (int turn = -6; turn <= 6; turn++) {
                Vec3 one = who.add(off.yRot(turn * 0.35f).scale(back)).add(0, up, 0);
                double how = Math.abs(up - (alone ? 1 : 3)) * 0.8 + Math.abs(Math.abs(turn) - (apart < 25 && !alone ? 3 : 1)) * 0.8 + (eye == null ? 0 : one.distanceTo(eye) * 0.7);
                if (how < least && open(one) && sees(one, who, 0.6) && (alone || apart > 90 || sees(one, beast, 4))) { least = how; want = one; }
            }
            if (want == null) want = eye != null ? eye : who.add(off.scale(back)).add(0, 20, 0);
        }
        if (want == null) want = beast.add(0, 22, 14);
        float soft = p.getDeltaMovement().horizontalDistance() > 0.7 ? 0.16f : 0.08f;
        boolean first = eye == null || !open(eye.lerp(want, soft)) || eye.distanceTo(want) > 45;
        eye = first ? want : eye.lerp(want, soft);
        aim = first ? to : aim.lerp(to, 0.16);
        if (t == cutUntil - 1) eye = null;
        Vec3 v = aim.subtract(first ? want : eye == null ? want : eye), stand = eye == null ? want : eye;
        float yaw = yaw(v), pitch = (float) -Math.toDegrees(Math.atan2(v.y, v.horizontalDistance()));
        if (cam == null || cam.level() != mc.level) {
            cam = new ArmorStand(mc.level, stand.x, stand.y, stand.z);
            cam.setInvisible(true);
            first = true;
        }
        cam.setOldPosAndRot();
        cam.yHeadRotO = cam.yHeadRot;
        cam.setPos(stand.x, stand.y - cam.getEyeHeight(), stand.z);
        cam.setYRot(cam.yRotO + Mth.wrapDegrees(yaw - cam.yRotO));
        cam.setXRot(pitch);
        cam.yHeadRot = cam.getYRot();
        if (first) {
            cam.setOldPosAndRot();
            cam.yHeadRotO = cam.yHeadRot;
        }
        if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
    }
}
