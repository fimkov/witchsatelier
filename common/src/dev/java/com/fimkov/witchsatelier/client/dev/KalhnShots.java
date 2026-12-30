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
        view(out, "kalhn_04_market", 5000, -2, 8.7, 84, 1, 15, 50);
        view(out, "kalhn_05_stairs", 5000, KalhnTown.main(66), 16.2, 65, 0, 40, 20);
        view(out, "kalhn_06_down", 5000, KalhnTown.main(44), 17.2, 45, 1, 9, 88);
        view(out, "kalhn_07_back", 6000, 100, 70, -130, 0, 30, 0);
        view(out, "kalhn_08_tower", 6000, 24, 60, 40, 0, 88, 0);
        view(out, "kalhn_09_night", 13100, -90, 60, 130, 0, 36, 0);
        return out;
    }

    private static void view(List<VisualCheck.Shot> out, String name, int time, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex, dy = ty - ey, dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        out.add(new VisualCheck.Shot(name, name.contains("00") ? 700 : 260, l -> {
            build(l);
            l.setDayTime(time);
            l.setWeatherParameters(100000, 0, false, false);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> { mc.options.hideGui = true; mc.options.renderDistance().set(24); mc.options.fov().set(70); });
            double x = ex, y = ey, z = ez;
            if (ey < 20 && Math.hypot(ex, ez) < 86) {
                // on foot: the nearest place in a street, at a grown witch's height
                search:
                for (int r = 0; r < 12; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (roomy(ex + i, ez + j)) { x = ex + i; z = ez + j; break search; }
                y = town.street(x, z) + 2.65;
            }
            VisualCheck.visitEye = new Vec3(cx + x, 62 + y, cz + z);
        }, new Vec3(ex, 62 + ey, ez), yaw, pitch, false));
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
        WitchsAtelier.LOGGER.info("[visualcheck] kalhn: {} blocks in {} s", n, (System.nanoTime() - t0) / 1_000_000_000L);
    }
}
