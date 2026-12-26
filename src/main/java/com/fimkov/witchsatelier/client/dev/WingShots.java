package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.world.labyrinth.CityBlocks;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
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
 * The dragon on its wings over the city ({@code film_dragonwing_flight}): she flies round and round where no leap reaches
 * her, it is left to its own wits, and the camera keeps beside it.
 */
final class WingShots {
    private WingShots() {}

    private static LabyrinthPlan plan;
    private static Vec3 home = Vec3.ZERO, mid = Vec3.ZERO;
    private static double high, round, angle;
    private static int swerve, down;
    private static Vec3 aside = Vec3.ZERO;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_dragonwing_");
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(new VisualCheck.Shot("film_dragonwing_flight", 500, WingShots::city, Vec3.ZERO, 0, 0, false, 1300, WingShots::during));
    }

    private static int top(double x, double z, int about) {
        int best = 0;
        for (int dx = -about; dx <= about; dx++) for (int dz = -about; dz <= about; dz++) {
            int y = 104;
            while (y > 0 && plan.at(Mth.floor(x) + dx, y, Mth.floor(z) + dz) == CityBlocks.AIR) y--;
            best = Math.max(best, y);
        }
        return best;
    }

    private static Vec3 ring(double a) {
        return new Vec3(mid.x + Math.cos(a) * round, high, mid.z + Math.sin(a) * round);
    }

    private static void city(ServerLevel l) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        Cell c = new Cell(2, 0);
        plan = Labyrinths.plan(lab, c);
        home = Vec3.atLowerCornerOf(c.corner());
        l.getServer().overworld().setWeatherParameters(100000, 0, false, false);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null || !mc.player.isDeadOrDying()) return;
            mc.player.respawn();
            mc.setScreen(null);
        });
        LabyrinthShots.clear(lab);
        LabyrinthShots.whole(lab, c);
        Vec3 bed = LabyrinthShots.at(plan.bed);
        // the lowest ring over the roofs with nothing standing up into it
        double least = 1e9;
        for (int x = 60; x < LabyrinthPlan.SIZE - 60; x += 6) for (int z = 60; z < LabyrinthPlan.SIZE - 60; z += 6) for (int r = 26; r <= 38; r += 6) {
            double far = Math.hypot(x - bed.x, z - bed.z);
            if (far > 70) continue;
            int most = 0;
            for (int k = 0; k < 24; k++) most = Math.max(most, top(x + Math.cos(k * Mth.TWO_PI / 24) * r, z + Math.sin(k * Mth.TWO_PI / 24) * r, 3));
            double how = most + far * 0.1 - r * 0.2;
            if (most < 80 && how < least) { least = how; mid = new Vec3(x, 0, z); round = r; high = most + 12; }
        }
        angle = 0;
        swerve = down = 0;
        aside = Vec3.ZERO;
        WitchsAtelier.LOGGER.info("[visualcheck] wing: round {} by {} at {}, the bed {}", mid, round, high, bed);
        LabyrinthShots.wake(lab, plan, home);
        LabyrinthShots.dragon.moveTo(home.x + bed.x - 9, bed.y, home.z + bed.z - 9, 0, 0);
        Labyrinths.settle(LabyrinthShots.dragon, plan, c);
        Vec3 at = home.add(ring(0));
        LabyrinthShots.place(l, lab, at.add(0, 1.62, 0), home.add(ring(0.4)));
        cam = null;
        side = null;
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
        if (t == 12) PageService.handleBootsJoin(p);
        if (t % 20 == 0) WitchsAtelier.LOGGER.info("[visualcheck] wing {}: {} {} {} at {} speed {} aloft {} dives {} | she {} up {} {} off, health {}", t, DragonProbe.plan(d), d.mood(), d.act(), d.position().subtract(home),
                String.format("%.2f", d.getDeltaMovement().length()), DragonProbe.aloft(d), DragonProbe.dives(d), p.position().subtract(home), Math.round(p.getY() - d.getY()), Math.round(Math.hypot(p.getX() - d.getX(), p.getZ() - d.getZ())), Math.round(p.getHealth()));
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        LocalPlayer p = mc.player;
        if (p == null || t < 0 || plan == null || LabyrinthShots.dragon == null || p.level().dimension() != LabyrinthDragonEntity.LABYRINTH) return;
        if (!(mc.level.getEntity(LabyrinthShots.dragon.getId()) instanceof LabyrinthDragonEntity d)) return;
        if (t >= now.film() - 2) { mc.setCameraEntity(p); return; }
        if (t < 2) return;
        fly(p, d, t);
        if (mc.getConnection() != null) mc.getConnection().send(new ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
        film(mc, p, d);
    }

    /** What a client is told of its speed is rough; where it was and is, is not. */
    private static Vec3 moved(LabyrinthDragonEntity d) {
        return d.position().subtract(d.xo, d.yo, d.zo);
    }

    /** Round over the roofs at the pace of plain shoes; out of the way of the first dive, and not of the second. */
    private static void fly(LocalPlayer p, LabyrinthDragonEntity d, int t) {
        if (p.hurtTime > 5) down = Math.max(down, 1);
        if (down > 0) { down++; return; }
        Vec3 at = p.position().subtract(home);
        double near = Math.atan2(at.z - mid.z, at.x - mid.x);
        Vec3 by = ring(near + 8 / round).subtract(at).normalize().scale(0.4);
        if (swerve == 0 && d.act() == Act.DIVE) {
            swerve = 1;
            Vec3 on = moved(d).multiply(1, 0, 1).normalize();
            aside = new Vec3(-on.z, 0, on.x).scale(0.5);
            if (aside.dot(mid.subtract(at)) < 0) aside = aside.scale(-1);
        }
        if (swerve > 0 && swerve < 46 && swerve++ > 8) by = aside;
        p.setDeltaMovement(p.getDeltaMovement().lerp(t < 20 ? Vec3.ZERO : by, 0.15));
        p.yRotO = p.getYRot();
        p.setYRot(p.getYRot() + Mth.wrapDegrees(yaw(by) - p.getYRot()) * 0.2f);
        p.setXRot(8);
    }

    static float yaw(Vec3 d) {
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    // ------------------------------------------------------------------------------------------------ the camera

    private static ArmorStand cam;
    /** Where the camera keeps, seen from the beast; and the middle of the beast, smoothed. */
    private static Vec3 side, body, look;
    private static int cut;

    private static boolean open(Vec3 v) {
        Vec3 q = v.subtract(home);
        for (double x = -0.6; x <= 0.6; x += 0.6) for (double y = -0.6; y <= 0.6; y += 0.6) for (double z = -0.6; z <= 0.6; z += 0.6)
            if (plan.at(Mth.floor(q.x + x), Mth.floor(q.y + y), Mth.floor(q.z + z)) != CityBlocks.AIR) return false;
        return true;
    }

    private static boolean sees(Vec3 from, Vec3 to) {
        return LabyrinthShots.sees(plan, from.subtract(home), to.subtract(home), 4);
    }

    private static void film(Minecraft mc, LocalPlayer p, LabyrinthDragonEntity d) {
        Vec3 beast = d.position().add(0, 4, 0), she = p.position().add(0, 1, 0);
        boolean cutNow = side == null;
        if (cutNow) { body = beast; cut = 0; }
        body = body.add(moved(d).multiply(0.9, 0.9, 0.9)).lerp(beast, 0.25);
        cut++;
        Vec3 to = she.subtract(beast), flat = to.multiply(1, 0, 1).normalize();
        Vec3 want = null;
        double least = 1e9;
        for (int turn = -8; turn <= 8; turn++) for (int up = -4; up <= 14; up += 3) for (int far = 17; far <= 23; far += 3) {
            // from behind it to one side, so that whoever it is after stands beyond it
            Vec3 off = flat.scale(-1).yRot(turn * 0.32f).scale(far).add(0, up, 0);
            double how = Math.abs(Math.abs(turn) - 3) * 1.2 + Math.abs(up - 4) * 0.5 + (far - 17) * 0.25 + (side == null ? 0 : off.distanceTo(side) * 0.55);
            if (how >= least || !open(body.add(off)) || !sees(body.add(off), beast)) continue;
            least = how;
            want = off;
        }
        if (want == null) want = side != null ? side : new Vec3(0, 20, 12);
        boolean lost = side != null && (!open(body.add(side)) || !sees(body.add(side), beast));
        if (side != null && lost && cut > 30) cutNow = true;
        if (cutNow) { side = want; cut = 0; }
        else {
            Vec3 by = want.subtract(side).scale(0.05);
            side = side.add(by.length() > 0.45 ? by.normalize().scale(0.45) : by);
        }
        Vec3 aim = body.add(to.length() < 45 ? to.scale(0.2) : to.normalize().scale(6));
        look = cutNow || look == null ? aim : look.add(moved(d).scale(0.9)).lerp(aim, 0.15);
        Vec3 stand = body.add(side), v = look.subtract(stand);
        show(mc, stand, v, cutNow);
    }

    private static void show(Minecraft mc, Vec3 stand, Vec3 v, boolean first) {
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
