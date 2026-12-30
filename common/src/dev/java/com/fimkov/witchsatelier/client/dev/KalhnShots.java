package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Pictures of the mock of Kalhn, set down in the open sea of the test world. */
final class KalhnShots {
    private KalhnShots() {}

    private static KalhnTown town;
    private static int cx, cz;
    private static boolean built;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("kalhn_")) return out;
        // where the eye is and what it looks at, from the tower's foot at the level of the sea
        double g = 92;
        view(out, "kalhn_00_air", 6000, -115, 105, 135, 0, 34, 0);
        view(out, "kalhn_01_ferry", 6000, 34, 8, 165, 0, 48, 0);
        view(out, "kalhn_02_side", 6000, 165, 40, -60, 0, 38, 0);
        view(out, "kalhn_03_roofs", 6000, -8, 34, 104, 2, 34, 0);
        view(out, "kalhn_04_market", 5000, 2, 8.7, 88, 0, 15, 50);
        view(out, "kalhn_05_stairs", 5000, KalhnTown.main(66), 16.2, 65, 0, 40, 20);
        view(out, "kalhn_06_down", 5000, KalhnTown.main(44), 17.2, 45, 1, 9, 88);
        view(out, "kalhn_07_back", 6000, 100, 70, -130, 0, 30, 0);
        view(out, "kalhn_08_tower", 6000, 24, 60, 40, 0, 88, 0);
        view(out, "kalhn_09_night", 13100, -90, 60, 130, 0, 36, 0);
        // its people: all of them in a row before and behind on a plain floor, then each close up
        for (int k = 0; k < 4; k++) {
            int half = k;
            people(out, "kalhn_p" + k + (k < 2 ? "_row" : "_back"), half % 2 * 5, 5, k >= 2);
        }
        view(out, "kalhn_r0_row", 6000, 4, 8.5, 86.6, 4, 8.1, 80);
        view(out, "kalhn_r1_row", 6000, 4, 8.5, 86.6, 4, 8.1, 80);
        view(out, "kalhn_r2_nolnoa", 6000, 4, 8.4, 83.3, 4, 7.9, 80);
        view(out, "kalhn_r3_tartah", 6000, 4, 8.1, 82.9, 4, 7.6, 80);
        view(out, "kalhn_q0_market", 6000, 1, 8.7, 87.5, 1, 9.4, 78);
        view(out, "kalhn_q1_talk", 6000, 2, 8.6, 85.6, 3.4, 8, 80.6);
        view(out, "kalhn_q2_street", 6000, KalhnTown.main(60), 16, 62, 0, 21, 40);
        shop(out, "kalhn_q3_nolnoa", 2.6, 9, 14.4, 5.2, 8.1, 18.2);
        shop(out, "kalhn_q4_tartah", 17.3, 15.4, 4.5, 20.3, 14.4, 2.2);
        view(out, "film_kalhn_market", 6000, 1, 8.7, 87, 1.4, 8.6, 78);
        for (int k = 0; k < 2; k++) people(out, "kalhn_p" + (4 + k) + "_near", k, 1, false);
        // inside the Starry Sword, from its own corner
        shop(out, "kalhn_s0_front", -14, 9.2, 16, 4, 14.5, 9.5);
        shop(out, "kalhn_s1_tree", 1.6, 9, 14.2, 11, 13.6, 9.5);
        shop(out, "kalhn_s2_hall", 19.5, 8.7, 5.5, 5, 11, 13);
        shop(out, "kalhn_s3_work", 20.3, 15.7, 14.5, 12, 15, 5);
        shop(out, "kalhn_s4_loft", 19.5, 21.7, 13.5, 10, 24, 8);
        shop(out, "kalhn_s5_well", 1.8, 18.6, 17.8, 13, 13.5, 8);
        shop(out, "kalhn_s6_dyes", 17, 21.6, 10.5, 21.5, 21, 14);
        shop(out, "kalhn_s7_stairs", 2, 12.4, 3.4, 13, 13.2, 12);
        return out;
    }

    private static void people(List<VisualCheck.Shot> out, String name, int from, int n, boolean back) {
        BlockPos b = VisualCheck.BASE;
        double y = b.getY() + 1;
        out.add(new VisualCheck.Shot(name, 60, l -> {
            VisualCheck.clear(l, b, 12);
            VisualCheck.platform(l, b, 12);
            l.setDayTime(5000);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.fov().set(n == 1 ? 38 : 50); });
            for (int i = 0; i < n; i++) person(l, from + i, b.getX() + 0.5 + (i - (n - 1) / 2.0) * -1.35, y, b.getZ() + 0.5, back ? 180 : n == 1 ? 25 : 12, false);
        }, new Vec3(b.getX() + 0.5, y + (n == 1 ? 1.5 : 1.45), b.getZ() + (n == 1 ? 4.4 : 6.4)), 180, n == 1 ? 6 : 4, false));
    }

    private static com.fimkov.witchsatelier.entity.TownWitchEntity person(ServerLevel l, int look, double x, double y, double z, float yaw, boolean ai) {
        com.fimkov.witchsatelier.entity.TownWitchEntity e = com.fimkov.witchsatelier.registry.ModEntities.TOWN_WITCH.get().create(l);
        e.moveTo(x, y, z, yaw, 0);
        e.setLook(look);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
        e.setNoAi(!ai);
        if (ai) e.restrictTo(BlockPos.containing(x, y, z), 9);
        l.addFreshEntity(e);
        return e;
    }

    private static void view(List<VisualCheck.Shot> out, String name, int time, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex, dy = ty - ey, dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        out.add(new VisualCheck.Shot(name, name.contains("00") ? 700 : 260, l -> {
            build(l);
            for (var e : ROW) e.discard();
            ROW.clear();
            if (name.contains("kalhn_r")) row(l, name.charAt(7) - '0'); else folk(l);
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(24); mc.options.fov().set(name.matches("kalhn_(s\\d|q[34]).*") ? 85 : name.contains("kalhn_r") ? 55 : 70); });
            double x = ex, y = ey, z = ez;
            if (!name.matches("kalhn_(s\\d|q[34]).*") && ey < 20 && Math.hypot(ex, ez) < 86) {
                // on foot: the nearest place in a street, at a grown witch's height
                search:
                for (int r = 0; r < 12; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (roomy(ex + i, ez + j)) { x = ex + i; z = ez + j; break search; }
                y = town.street(x, z) + 2.65;
            }
            VisualCheck.visitEye = new Vec3(cx + x, 62 + y, cz + z);
        }, new Vec3(ex, 62 + ey, ez), yaw, pitch, false, name.startsWith("film_") ? 260 : 0, name.startsWith("film_") ? KalhnShots::market : null));
    }

    private static final List<com.fimkov.witchsatelier.entity.TownWitchEntity> FOLK = new ArrayList<>();

    /** Puts the people about the town: a few on the market, two talking, Nolnoa at his counter, Tartah at the bench. */
    private static void folk(ServerLevel l) {
        if (!FOLK.isEmpty()) return;
        double[][] on = {{5, 3.3, 80.6, -90}, {4, 4.8, 80.6, 90}, {7, 1.1, 81.6, 0}, {9, 1.6, 72, 0}, {2, -0.8, 76, 90}, {8, -0.6, 82, -40}, {6, 7, 75, 60}, {3, 9, 84.4, 90}};
        for (double[] p : on) FOLK.add(person(l, (int) p[0], cx + p[1], 62 + town.street(p[1], p[2]) + 1.05, cz + p[2], (float) p[3], true));
        java.util.Random r = new java.util.Random(3);
        for (int n = 0; n < 34; ) {
            double a = r.nextDouble() * 2 * Math.PI, q = 30 + r.nextDouble() * 58, x = Math.cos(a) * q, z = n < 10 ? 32 + r.nextDouble() * 34 : Math.sin(a) * q;
            if (n < 10) x = KalhnTown.main(z) + r.nextDouble() * 4 - 2;
            if (!roomy(x, z)) continue;
            int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(cx + x), (int) Math.floor(cz + z));
            if (Math.abs(y - 63 - town.street(x, z)) > 1.6) continue;
            FOLK.add(person(l, 2 + r.nextInt(8), cx + x, y, cz + z, r.nextInt(360), true));
            n++;
        }
        double sx = cx + KalhnShop.X0, sz = cz + KalhnShop.Z0;
        person(l, 0, sx + 4.5, 62 + KalhnShop.ONE + 1, sz + 18.4, 175, false).act(2, 100000);
        person(l, 5, sx + 6.3, 62 + KalhnShop.ONE + 1, sz + 15.5, 40, false);
        person(l, 7, sx + 7.4, 62 + KalhnShop.ONE + 1, sz + 16.1, 58, false);
        person(l, 1, sx + 20.6, 62 + KalhnShop.TWO + 1, sz + 2.3, 95, false).act(3, 100000);
    }

    private static final List<com.fimkov.witchsatelier.entity.TownWitchEntity> ROW = new ArrayList<>();

    /** All of them on the market, five at a time, or Nolnoa or Tartah alone. */
    private static void row(ServerLevel l, int k) {
        int n = k < 2 ? 5 : 1;
        for (int i = 0; i < n; i++) {
            double x = 4 + (i - (n - 1) / 2.0) * 1.45;
            var e = person(l, k < 2 ? k * 5 + i : k - 2, cx + x, 62 + town.street(x, 80) + 1.05, cz + 80, n == 1 ? 22 : 8, false);
            if (k == 2) e.act(2, 9999);
            ROW.add(e);
        }
    }

    /** What they do in the film: cross the market, greet, talk. */
    private static void market(ServerLevel l, int t) {
        if (t == 1) for (int i = 0; i < 8; i++) if (i != 3 && i != 6 && i != 7) FOLK.get(i).getNavigation().stop();
        if (t % 20 == 1 && t < 200) {
            go(7, -9, 84.4);
            go(6, -9, 82.5);
            if (t > 90) go(3, 2, 86);
        }
        if (t == 30) FOLK.get(2).act(1, 36);
        if (t == 25 || t == 150) FOLK.get(0).act(3, 70);
        if (t == 95 || t == 215) FOLK.get(1).act(3, 60);
        if (t == 170) FOLK.get(5).act(1, 36);
    }

    private static void go(int who, double x, double z) {
        com.fimkov.witchsatelier.entity.TownWitchEntity e = FOLK.get(who);
        e.getNavigation().moveTo(cx + x, 62 + town.street(x, z) + 1.05, cz + z, 0.85);
    }

    private static void shop(List<VisualCheck.Shot> out, String name, double ex, double ey, double ez, double tx, double ty, double tz) {
        view(out, name, 6000, KalhnShop.X0 + ex, ey + 0.001, KalhnShop.Z0 + ez, KalhnShop.X0 + tx, ty, KalhnShop.Z0 + tz);
    }

    private static boolean roomy(double x, double z) {
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (!town.walk(x + i, z + j)) return false;
        return true;
    }

    private static boolean sea(ServerLevel l, int x, int z) {
        return l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).is(BiomeTags.IS_OCEAN) && l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).value().getBaseTemperature() > 0.3f
                && !l.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z)).unwrapKey().map(k -> k.location().getPath()).orElse("").matches(".*(cold|frozen).*");
    }

    private static void build(ServerLevel l) {
        if (built) return;
        built = true;
        long t0 = System.nanoTime();
        search:
        for (int r = 6; r < 160; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
            if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
            boolean all = true;
            for (int a = -280; a <= 280 && all; a += 70) for (int b = -280; b <= 280; b += 70) if (!sea(l, i * 128 + a, j * 128 + b)) { all = false; break; }
            if (all) { cx = i * 128; cz = j * 128; break search; }
        }
        town = new KalhnTown(7);
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} at {} {}", town.count(), cx, cz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0, ox = cx - KalhnTown.C, oz = cz - KalhnTown.C;
        for (int x = 0; x < KalhnTown.N; x++) for (int z = 0; z < KalhnTown.N; z++) {
            BlockState low = town.get(x, KalhnTown.LOW, z);
            if (low != null) for (int y = 62 + KalhnTown.LOW - 1; y > 0; y--) {
                p.set(ox + x, y, oz + z);
                if (l.getFluidState(p).isEmpty() && !l.getBlockState(p).isAir()) break;
                l.setBlock(p, Blocks.STONE.defaultBlockState(), 18);
            }
            for (int y = KalhnTown.LOW; y < KalhnTown.HIGH; y++) {
                BlockState s = town.get(x, y, z);
                if (s == null) continue;
                p.set(ox + x, 62 + y, oz + z);
                if (l.getBlockState(p) != s) { l.setBlock(p, s, 18); n++; }
            }
        }
        for (int x = 0; x < KalhnTown.N; x++) for (int z = 0; z < KalhnTown.N; z++) for (int y = 0; y < KalhnTown.HIGH; y++) {
            BlockState s = town.get(x, y, z);
            if (s == null || !KalhnTown.joins(s)) continue;
            p.set(ox + x, 62 + y, oz + z);
            BlockState t = Block.updateFromNeighbourShapes(s, l, p);
            if (t != s) l.setBlock(p, t, 18);
        }
        if (l.getBlockEntity(new BlockPos(cx + KalhnShop.X0 - 1, 62 + KalhnShop.ONE + 4, cz + KalhnShop.Z0 + 13)) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)
            for (boolean side : new boolean[]{true, false}) sign.setText(sign.getText(side).setMessage(1, net.minecraft.network.chat.Component.literal("The Starry")).setMessage(2, net.minecraft.network.chat.Component.literal("Sword")), side);
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} blocks in {} s", n, (System.nanoTime() - t0) / 1_000_000_000L);
    }
}
