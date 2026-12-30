package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Where to look into the houses of the town from, for the pictures: the eye and what it looks at, from the middle of the town. */
public final class KalhnHomeLook {
    private KalhnHomeLook() {}

    /**
     * Kinds 0 to 2 are families, old people and scholars, 3 to 8 the traders in their order, 9 the living room of a teacher.
     * Views 0 and 1 are below, 2 is upstairs, 3 the box of toys.
     */
    public static double[] at(KalhnPlan plan, int kind, int view) {
        KalhnTown t = plan.town;
        KalhnTown.H best = null;
        int size = 0;
        for (KalhnRooms r : t.rooms) {
            if (kind > 8 || r.stair < 0 || r.kind.ordinal() != Math.min(3, kind) || kind >= 3 && r.shop != kind - 2) continue;
            if (view == 3) { double[] q = toys(t, r.h); if (q != null) return q; }
            if (r.wide * r.deep > size) { best = r.h; size = r.wide * r.deep; }
        }
        if (kind == 9) best = t.ateliers.get(0).h();
        if (best == null || view == 3) return null;
        int y = best.floor + 1 + (view == 2 || kind == 9 ? 4 : 0);
        // from the place and in the direction with the widest view, the second time another way
        int[] eye = null;
        double turn = 0, first = -9;
        for (int n = 0; n < (view == 1 ? 2 : 1); n++) {
            double most = -1;
            if (eye != null) first = turn;
            for (int x = best.x0 + 1; x < best.x1; x++) for (int z = best.z0 + 1; z < best.z1; z++) {
                if (!t.get(x, y + 1, z).isAir() || t.get(x, y, z).isSolid() || t.get(x, y - 1, z).isAir()) continue;
                double[] far = new double[32];
                for (int k = 0; k < 32; k++) for (double d = 0.3; d < 12; d += 0.3) {
                    int a = (int) Math.round(x + d * Math.cos(k * Math.PI / 16)), b = (int) Math.round(z + d * Math.sin(k * Math.PI / 16));
                    if (a <= best.x0 || a >= best.x1 || b <= best.z0 || b >= best.z1 || !t.get(a, y + 1, b).isAir()) break;
                    far[k] = d;
                }
                for (int k = 0; k < 32; k++) {
                    double sum = 0, a = k * Math.PI / 16;
                    for (int m = -5; m <= 5; m++) sum += Math.sqrt(far[k + m & 31]);
                    if (first > -9 && Math.cos(a - first) > -0.3) continue;
                    if (sum > most) { most = sum; eye = new int[]{x, z}; turn = a; }
                }
            }
        }
        double dx = Math.cos(turn), dz = Math.sin(turn);
        WitchsAtelier.LOGGER.info("[visualcheck] home {} view {}: {} by {}, eye {} {} {}", kind, view, best.x1 - best.x0 - 1, best.z1 - best.z0 - 1, eye[0], y, eye[1]);
        return look(eye[0] + 0.5 - dx * 0.3, y + 1.66, eye[1] + 0.5 - dz * 0.3, eye[0] + 0.5 + 4 * dx, y + 0.65, eye[1] + 0.5 + 4 * dz);
    }

    private static double[] toys(KalhnTown t, KalhnTown.H h) {
        for (int y = h.floor + 1; y < h.floor + 6; y += 4) for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) {
            var s = t.get(x, y, z);
            if (!s.is(ModBlocks.TOY_BOX.get())) continue;
            Direction d = s.getValue(HorizontalDirectionalBlock.FACING);
            int ex = x + 2 * d.getStepX(), ez = z + 2 * d.getStepZ();
            if (t.get(ex, y + 1, ez).isAir() && t.get(x + d.getStepX(), y + 1, z + d.getStepZ()).isAir()) return look(ex + 0.5, y + 1.5, ez + 0.5, x + 0.5, y + 0.4, z + 0.5);
        }
        return null;
    }

    private static double[] look(double x, double y, double z, double tx, double ty, double tz) {
        return new double[]{x - KalhnTown.C, y + KalhnPlan.SEA, z - KalhnTown.C, tx - KalhnTown.C, ty + KalhnPlan.SEA, tz - KalhnTown.C};
    }
}
