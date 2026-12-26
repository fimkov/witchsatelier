package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The dragon breaking its way through the real city, left to its own wits: {@code film_dragonbreak_wall}, she runs round a
 * house and it comes through that; {@code film_dragonbreak_roof}, she stands on a roof and it comes down on it.
 */
final class BreakShots {
    private BreakShots() {}

    private static LabyrinthPlan plan;
    private static Vec3 home = Vec3.ZERO, beast = Vec3.ZERO, wall = Vec3.ZERO;
    /** The way she runs, in the city's own numbers; how far on it she is. */
    private static List<Vec3> way = List.of();
    private static double walked;
    private static int burst;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("film_dragonbreak_");
    }

    static List<VisualCheck.Shot> shots() {
        return List.of(new VisualCheck.Shot("film_dragonbreak_wall", 500, l -> city(l, true), Vec3.ZERO, 0, 0, false, 640, BreakShots::during),
                new VisualCheck.Shot("film_dragonbreak_roof", 500, l -> city(l, false), Vec3.ZERO, 0, 0, false, 560, BreakShots::during));
    }

    // ------------------------------------------------------------------------------------------------ where

    private static short at(int x, int y, int z) {
        return plan.at(x, y, z);
    }

    private static boolean solid(int x, int y, int z) {
        CityBlocks.Kind k = CityBlocks.kind(at(x, y, z));
        return k == CityBlocks.Kind.SOLID || k == CityBlocks.Kind.HALF || k == CityBlocks.Kind.SMALL;
    }

    private static boolean firm(int x, int y, int z) {
        String s = CityBlocks.names().get(at(x, y, z));
        for (String no : new String[]{"labyrinth_", "chest", "barrel", "pot", "campfire", "bell", "lectern", "furnace", "smoker", "beehive", "calcite", "shelf"}) if (s.contains(no)) return true;
        return false;
    }

    /** Whether the beast has room to stand there. */
    private static boolean room(int x, int y, int z) {
        boolean stands = false;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            for (int k = 0; k < 7; k++) if (solid(x + a, y + k, z + b)) return false;
            stands |= solid(x + a, y - 1, z + b);
        }
        return stands;
    }

    /** How many blocks stand in the straight way between two places, or -1 when that is no way for it; the middle of them goes into {@code wall}. */
    private static int between(Vec3 a, Vec3 b) {
        Vec3 on = b.subtract(a).multiply(1, 0, 1), dir = on.normalize(), mid = Vec3.ZERO;
        int feet = (int) a.y, n = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int k = 0; k <= on.length() + 3; k++) {
            int x = Mth.floor(a.x + dir.x * k), z = Mth.floor(a.z + dir.z * k), here = 0;
            boolean held = false;
            for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) for (int y = 0; y < 7; y++) {
                if (!solid(x + i, feet + y, z + j) || !seen.add((long) (x + i) << 40 | (long) (feet + y) << 20 | z + j)) continue;
                if (firm(x + i, feet + y, z + j)) return -1;
                here++;
                mid = mid.add(x + i, feet + y, z + j);
            }
            for (int y = 1; y <= 4 && !held; y++) held = solid(x, feet - y, z);
            if (!held) return -1;
            // it needs a run, and she stands clear of the wall
            if (here > 4 && k < 3) return -1;
            n += here;
        }
        if (n > 0) wall = mid.scale(1.0 / n);
        return n;
    }

    /** {@code floor}: it must not see over it. */
    private static boolean overWall(int floor) {
        // too low to bother with, or so high that it is a tower
        int high = 0, x = Mth.floor(wall.x), z = Mth.floor(wall.z), y = Mth.floor(wall.y);
        for (int k = 0; k < 24; k++) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) if (solid(x + i, y + k, z + j)) high = Math.max(high, k);
        return high < 16 && Mth.floor(wall.y) + high > floor + 8;
    }

    /** Where it stands, where she runs to behind the house, and how good that is before her way there is looked at. */
    private record House(Vec3 from, Spot to, double how) {}

    /** From where on along her way it has lost sight of her. */
    private static int corner;

    private static void findWall() {
        List<House> houses = new ArrayList<>();
        for (Spot s : plan.rounds) {
            Vec3 a = LabyrinthShots.at(s);
            if (!room(s.x(), s.y(), s.z())) continue;
            for (int turn = 0; turn < 24; turn++) for (int far = 16; far <= 24; far += 2) for (int y = s.y() - 1; y <= s.y() + 1; y++) {
                int x = Mth.floor(a.x + Math.cos(turn * Mth.TWO_PI / 24) * far), z = Mth.floor(a.z + Math.sin(turn * Mth.TWO_PI / 24) * far);
                Spot t = new Spot(x, y, z);
                if (!plan.walked(t) || top(x, z) > y) continue;
                int n = between(a, LabyrinthShots.at(t));
                if (n < 60 || n > 200 || !overWall(s.y()) || LabyrinthShots.sees(plan, a.add(0, 6, 0), LabyrinthShots.at(t).add(0, 1, 0), 0.5)) continue;
                houses.add(new House(a, t, -Math.abs(n - 90)));
            }
        }
        houses.sort(java.util.Comparator.comparingDouble(h -> -h.how));
        List<Vec3> best = List.of();
        double most = 5;
        Vec3 through = Vec3.ZERO;
        for (House h : houses.subList(0, Math.min(150, houses.size()))) for (int k = 0; k < 8; k++) {
            // from before the beast, and round the house
            Spot from = new Spot(Mth.floor(h.from.x + Math.cos(k * Mth.HALF_PI / 2) * 14), Mth.floor(h.from.y), Mth.floor(h.from.z + Math.sin(k * Mth.HALF_PI / 2) * 14));
            if (!plan.walked(from) || !LabyrinthShots.sees(plan, h.from.add(0, 6, 0), LabyrinthShots.at(from).add(0, 1, 0), 0.5)) continue;
            List<Vec3> go = LabyrinthShots.onFoot(plan, from, h.to);
            if (go.size() < 14 || go.size() > 48) continue;
            int lost = go.size(), good = 0;
            while (lost > 0 && !LabyrinthShots.sees(plan, h.from.add(0, 6, 0), go.get(lost - 1).add(0, 1, 0), 0.5)) lost--;
            // wherever she is by then, it can come through at her
            Vec3 stone = Vec3.ZERO;
            for (int i = lost; i < go.size(); i++) {
                int n = Math.abs(go.get(i).y - h.from.y) < 3 ? between(h.from, go.get(i)) : -1;
                if (n < 12 || n > 200) continue;
                good++;
                stone = wall;
            }
            double how = good - Math.max(0, lost - 18);
            if (how <= most) continue;
            most = how;
            best = go;
            beast = h.from;
            through = stone;
            corner = lost;
        }
        WitchsAtelier.LOGGER.info("[visualcheck] break: {} places behind houses, the best good for {}", houses.size(), most);
        if (best.isEmpty()) { WitchsAtelier.LOGGER.info("[visualcheck] break: no such wall"); return; }
        wall = through;
        // and on from there, away from the house
        Vec3 end = best.getLast(), out = end.subtract(beast).multiply(1, 0, 1).normalize();
        Spot here = new Spot(Mth.floor(end.x), Mth.floor(end.y), Mth.floor(end.z));
        List<Vec3> on = List.of();
        for (int x = -30; x <= 30; x += 6) for (int z = -30; z <= 30; z += 6) for (int y = -1; y <= 1; y++) {
            Spot t = new Spot(here.x() + x, here.y() + y, here.z() + z);
            if (Math.hypot(x, z) < 18 || !plan.walked(t) || new Vec3(x, 0, z).normalize().dot(out) < 0) continue;
            List<Vec3> go = LabyrinthShots.onFoot(plan, here, t);
            if (go.size() > 20 && go.size() < 46 && go.size() > on.size()) on = go;
        }
        way = new ArrayList<>(best);
        if (!on.isEmpty()) way.addAll(on.subList(1, on.size()));
        WitchsAtelier.LOGGER.info("[visualcheck] break: the beast at {}, the wall about {}, she runs {} blocks to {}, out of its sight from {}, {} more after", beast, wall, best.size(), end, corner, on.size());
    }

    private static int top(int x, int z) {
        int y = 104;
        while (y > 0 && at(x, y, z) == CityBlocks.AIR) y--;
        return y;
    }

    /** A flat roof over hollow room, and higher up near by a place for the beast. */
    private static void findRoof() {
        double most = -1e9;
        Vec3 at = null, on = null;
        for (int x = 40; x < LabyrinthPlan.SIZE - 40; x++) for (int z = 40; z < LabyrinthPlan.SIZE - 40; z++) {
            int y = top(x, z);
            if (y < 44 || y > 70) continue;
            int flat = 0, hollow = 0;
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
                if (top(x + a, z + b) != y || firm(x + a, y, z + b)) continue;
                flat++;
                boolean all = true;
                for (int k = 3; k <= 5; k++) all &= !solid(x + a, y - k, z + b);
                if (all && (!solid(x + a, y - 1, z + b) || !solid(x + a, y - 2, z + b))) hollow++;
            }
            if (flat < 62 || hollow < 40) continue;
            Vec3 roof = new Vec3(x + 0.5, y + 1, z + 0.5);
            for (int k = 0; k < 16; k++) for (int far = 11; far <= 17; far += 2) {
                int bx = Mth.floor(x + Math.cos(k * Mth.TWO_PI / 16) * far), bz = Mth.floor(z + Math.sin(k * Mth.TWO_PI / 16) * far), by = 0;
                for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) by = Math.max(by, top(bx + a, bz + b) + 1);
                if (by < y + 11 || by > y + 17 || !room(bx, by, bz)) continue;
                double how = flat + hollow - Math.abs(by - y - 12);
                if (how <= most) continue;
                most = how;
                on = roof;
                at = new Vec3(bx + 0.5, by, bz + 0.5);
            }
        }
        if (at == null) { WitchsAtelier.LOGGER.info("[visualcheck] break: no such roof"); return; }
        beast = at;
        wall = on;
        Vec3 side = on.subtract(at).multiply(1, 0, 1).normalize();
        // she stands on the far side of it, and goes over to one edge
        way = List.of(on.add(side.scale(1)), on.add(side.scale(1)).add(new Vec3(-side.z, 0, side.x).scale(4)));
        WitchsAtelier.LOGGER.info("[visualcheck] break: the beast at {}, the roof {}", beast, on);
    }

    private static void city(ServerLevel l, boolean through) {
        ServerLevel lab = l.getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        // each in a city nothing has been broken in yet
        Cell c = new Cell(6 + (int) (System.currentTimeMillis() / 60000 % 60), through ? 0 : 1);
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
        way = List.of();
        if (through) findWall();
        else findRoof();
        if (way.isEmpty()) return;
        walked = 0;
        burst = 0;
        eye = aim = null;
        cut = 0;
        LabyrinthShots.wake(lab, plan, home);
        LabyrinthDragonEntity d = LabyrinthShots.dragon;
        Vec3 stand = home.add(beast);
        float yaw = WingShots.yaw(way.get(0).subtract(beast));
        d.moveTo(stand.x, stand.y, stand.z, yaw, 0);
        d.setYBodyRot(yaw);
        Labyrinths.settle(d, plan, c);
        LabyrinthShots.place(l, lab, home.add(way.get(0)).add(0, 1.62, 0), home.add(way.get(1)));
    }

    // ------------------------------------------------------------------------------------------------ what happens

    private static void during(ServerLevel l, int t) {
        ServerPlayer p = VisualCheck.player(l.getServer());
        LabyrinthDragonEntity d = LabyrinthShots.dragon;
        if (p == null || d == null) return;
        for (var other : d.level().getEntitiesOfClass(LabyrinthDragonEntity.class, d.getBoundingBox().inflate(300, 100, 300), o -> o != d)) other.discard();
        if (t == 1) {
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            d.puppet = false;
        }
        // it knows of her: these are films of what it does then
        if (t == 24) DragonProbe.show(d, p);
        // these are films of walls, and not of how she fares
        p.setHealth(20);
        if (t % 10 == 0) WitchsAtelier.LOGGER.info("[visualcheck] break {}: {} {} {} at {}, broke {} | she {} at {} of {}", t, DragonProbe.plan(d), d.mood(), d.act(), d.position().subtract(home), DragonProbe.barged(d)[0],
                p.position().subtract(home), (int) walked, way.size());
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        LocalPlayer p = mc.player;
        if (p == null || t < 0 || way.isEmpty() || LabyrinthShots.dragon == null || p.level().dimension() != LabyrinthDragonEntity.LABYRINTH) return;
        if (!(mc.level.getEntity(LabyrinthShots.dragon.getId()) instanceof LabyrinthDragonEntity d)) return;
        if (t >= now.film() - 2) { mc.setCameraEntity(p); return; }
        if (t < 2) return;
        boolean through = now.name().endsWith("wall");
        if (burst == 0 && (through ? d.act() == Act.BARGE : d.act() == Act.LEAP)) burst = 1;
        if (burst > 0) burst++;
        run(p, through, t);
        if (mc.getConnection() != null) mc.getConnection().send(new ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
        film(mc, p, d, through);
    }

    private static void run(LocalPlayer p, boolean through, int t) {
        boolean go = through ? t > 92 - corner / 0.27 : burst > 5;
        walked = Math.min(way.size() - 1.01, walked + (go ? through ? 0.27 : 0.05 : 0));
        if (p.hurtTime > 0 || !through && burst > 40) return;
        Vec3 to = home.add(LabyrinthShots.along(way, walked)).subtract(p.position()), by = to.multiply(1, 0, 1).scale(0.5);
        if (by.length() > 0.4) by = by.normalize().scale(0.4);
        p.setDeltaMovement(by.x, to.y > 0.4 && p.onGround() ? 0.42 : p.getDeltaMovement().y, by.z);
        p.yRotO = p.getYRot();
        Vec3 look = go && walked < way.size() - 2 ? home.add(LabyrinthShots.along(way, walked + 1.5)) : home.add(through ? wall : beast);
        p.setYRot(p.getYRot() + Mth.wrapDegrees(WingShots.yaw(look.subtract(p.position())) - p.getYRot()) * 0.25f);
        p.setXRot(0);
    }

    // ------------------------------------------------------------------------------------------------ the camera

    private static Vec3 eye, aim;
    private static Vec3 breach = Vec3.ZERO;
    private static int cut, kind;

    private static boolean open(Vec3 v) {
        Vec3 q = v.subtract(home);
        for (double x = -0.6; x <= 0.6; x += 0.6) for (double y = -0.6; y <= 0.6; y += 0.6) for (double z = -0.6; z <= 0.6; z += 0.6)
            if (at(Mth.floor(q.x + x), Mth.floor(q.y + y), Mth.floor(q.z + z)) != CityBlocks.AIR) return false;
        return true;
    }

    private static boolean sees(Vec3 from, Vec3 to, double shy) {
        return LabyrinthShots.sees(plan, from.subtract(home), to.subtract(home), shy);
    }

    /** From beside the two of them while it hunts her; as it sets itself, from the far side of the wall; and so it stays. */
    private static void film(Minecraft mc, LocalPlayer p, LabyrinthDragonEntity d, boolean through) {
        Vec3 she = p.position().add(0, 1, 0), it = d.position().add(0, 4, 0);
        // where it is about to come in
        if (through && d.act() == Act.BRACE && kind != 1) breach = it.lerp(p.position(), 0.45);
        Vec3 stone = through ? breach : home.add(wall);
        int want = through ? d.act() == Act.BRACE || burst > 0 && burst < 110 ? 1 : burst == 0 ? 0 : 2 : burst > 22 ? 3 : 1;
        cut++;
        boolean first = eye == null || want != kind || want != 1 && want != 3 && cut > 40 && (!sees(eye, it, 4) || eye.distanceTo(it) > 42);
        if (first) {
            kind = want;
            cut = 0;
            Vec3 mid = kind == 1 || kind == 3 ? stone.add(0, through ? 1 : 2, 0) : it.lerp(she, 0.3), best = null;
            // it is seen from the side as it goes in, or as it comes down
            Vec3 on = stone.subtract(kind == 1 && !through ? home.add(beast) : it).multiply(1, 0, 1).normalize();
            double least = 1e9;
            for (int turn = 0; turn < 32; turn++) for (int far = 13; far <= 34; far += 3) for (int up = 3; up <= 24; up += 3) {
                Vec3 off = new Vec3(Math.cos(turn * Mth.TWO_PI / 32), 0, Math.sin(turn * Mth.TWO_PI / 32)), one = mid.add(off.scale(far)).add(0, up, 0);
                if (!open(one)) continue;
                double how = Math.abs(far - (kind == 1 ? 21 : kind == 3 ? 15 : 27)) * (kind == 3 ? 0.9 : 0.3) + Math.abs(up - (kind == 1 ? through ? 12 : 17 : kind == 3 ? 12 : 10)) * 0.4 + (sees(one, mid, kind == 1 ? 5 : 3) ? 0 : 25) + (sees(one, she, 1) ? 0 : 5) + (sees(one, it, 4) ? 0 : 14);
                if (kind == 1) how += Math.abs(Math.acos(Mth.clamp(off.dot(on), -1, 1)) - (through ? 1.9 : 1.2)) * 7;
                if (how < least) { least = how; best = one; }
            }
            eye = best == null ? mid.add(0, 24, 10) : best;
        }
        Vec3 to = kind == 1 && through ? it.lerp(stone, 0.6) : kind == 1 ? it.lerp(stone, burst > 25 ? 0.5 : 0.45) : kind == 3 ? it.lerp(stone, 0.5) : it.lerp(she, 0.3);
        aim = first || aim == null ? to : aim.lerp(to, 0.08);
        WingShots.show(mc, eye, aim.subtract(eye), first);
    }
}
