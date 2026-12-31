package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.world.kalhn.KalhnTown.H;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the houses of Kalhn stand. They line the streets one beside the other; what is left between a front and its street is paved
 * with it, and the rest is left to {@link KalhnCourts}.
 */
final class KalhnLots extends KalhnPart {
    /**
     * The lots with their walls: the corner to the north-west from the middle of the town, how wide (x) and how deep (z), from the
     * square outward. They were laid out for the streets as they run now; a street that is moved needs its houses moved.
     */
    private static final int[][] LOTS = {
            {-36, -6, 8, 13}, {-31, 16, 8, 8}, {27, 3, 13, 10}, {28, -6, 13, 9}, {25, -20, 12, 10}, {17, -31, 8, 8}, {-32, -26, 13, 8}, {3, -37, 12, 8},
            {-38, -14, 11, 8}, {-12, 28, 8, 13}, {5, 28, 9, 13}, {25, 13, 13, 9}, {-9, -41, 8, 12}, {20, 22, 13, 9}, {-17, -41, 8, 13}, {-42, 7, 13, 9},
            {-25, -35, 8, 9}, {-20, 31, 8, 8}, {25, -31, 8, 11}, {-32, 24, 9, 8}, {-39, 16, 8, 8}, {-44, -4, 8, 8}, {15, -42, 9, 11}, {2, -46, 13, 9},
            {44, 7, 12, 10}, {42, 17, 12, 10}, {-50, -30, 11, 8}, {45, -16, 13, 10}, {48, -6, 10, 8}, {-44, -38, 9, 8}, {43, -26, 12, 10}, {-57, -14, 10, 11},
            {-57, 5, 10, 11}, {39, -36, 11, 10}, {39, 27, 12, 9}, {-23, 45, 8, 13}, {-33, -51, 8, 11}, {-56, -22, 10, 8}, {30, 38, 8, 12}, {-8, -60, 12, 10},
            {-15, 49, 9, 12}, {10, 48, 9, 13}, {-25, -57, 8, 12}, {-58, 16, 13, 10}, {19, 47, 8, 10}, {1, 50, 9, 13}, {-17, -61, 9, 13}, {34, -44, 12, 8},
            {-46, 35, 12, 10}, {-31, 46, 8, 8}, {-54, 26, 12, 9}, {38, 36, 8, 8}, {4, -61, 13, 10}, {29, -53, 11, 9}, {17, -63, 9, 13}, {62, 1, 8, 8},
            {62, -12, 8, 13}, {59, 17, 8, 8}, {-52, -53, 9, 9}, {-64, -42, 12, 10}, {-74, -2, 9, 12}, {56, 32, 8, 12}, {-74, -14, 9, 12}, {59, -33, 12, 10},
            {64, 9, 13, 8}, {-44, -64, 9, 11}, {-74, 10, 9, 9}, {-74, -22, 11, 8}, {50, -51, 8, 8}, {55, -43, 13, 10}, {42, 52, 8, 9}, {65, -20, 13, 8},
            {-14, -76, 11, 8}, {-60, -51, 8, 9}, {-23, -75, 9, 9}, {70, 1, 8, 8}, {-48, 54, 10, 12}, {67, 17, 8, 11}, {-64, 38, 8, 10}, {50, 44, 13, 10},
            {70, -12, 9, 13}, {-59, 48, 11, 8}, {-3, -79, 12, 9}, {45, -62, 9, 11}, {-52, -61, 8, 8}, {-75, -30, 10, 8}, {-33, -76, 10, 13}, {9, -79, 8, 9},
            {-27, 68, 9, 12}, {64, 34, 8, 8}, {-80, 19, 13, 9}, {58, -51, 8, 8}, {-36, 67, 9, 9}, {24, -76, 10, 8}, {40, 61, 10, 9}, {-77, 31, 13, 8},
            {-83, -7, 9, 13}, {50, 54, 8, 10}, {-82, -15, 8, 8}, {-82, 6, 8, 13}, {34, -76, 10, 13}, {-58, 56, 10, 8}, {54, -60, 8, 9}, {-73, 39, 9, 9},
            {-14, -85, 11, 9}, {-22, -83, 8, 8}, {-67, 48, 8, 8}, {44, -72, 10, 10}, {-3, -87, 13, 8}, {10, -89, 13, 10}, {30, -84, 10, 8}};
    /** How far a front may stand back from its street. */
    private static final int BACK = 3;

    private record Lot(int x0, int z0, int x1, int z1) {}

    KalhnLots(KalhnTown town) { super(town); }

    void build() {
        List<Lot> lots = new ArrayList<>();
        for (int[] l : LOTS) lots.add(new Lot(C + l[0], C + l[1], C + l[0] + l[2] - 1, C + l[1] + l[3] - 1));
        for (Lot l : lots) mark(l, KalhnTown.HOUSE);
        for (Lot l : lots) forecourt(l);
        for (Lot l : lots) settle(l);
    }

    private void mark(Lot l, byte as) { for (int x = l.x0; x <= l.x1; x++) for (int z = l.z0; z <= l.z1; z++) use[at(x, z)] = as; }

    /** The cell of the wall on side {@code k}, {@code t} along it. */
    private static int wallX(Lot l, int k, int t) { return k == 0 ? l.x1 : k == 1 ? l.x0 : l.x0 + t; }

    private static int wallZ(Lot l, int k, int t) { return k == 2 ? l.z1 : k == 3 ? l.z0 : l.z0 + t; }

    private static int length(Lot l, int k) { return (k < 2 ? l.z1 - l.z0 : l.x1 - l.x0) + 1; }

    /** How many free cells there are before this place of the wall, up to {@code most}. */
    private int gap(Lot l, int k, int t, int most) {
        int x = wallX(l, k, t), z = wallZ(l, k, t), n = 0;
        while (n < most && use[at(x + (n + 1) * WAYS[k].getStepX(), z + (n + 1) * WAYS[k].getStepZ())] == KalhnTown.FREE) n++;
        return n;
    }

    private byte before(Lot l, int k, int t, int gap) { return use[at(wallX(l, k, t) + (gap + 1) * WAYS[k].getStepX(), wallZ(l, k, t) + (gap + 1) * WAYS[k].getStepZ())]; }

    private static boolean paving(byte u) { return u == KalhnTown.STREET || u == KalhnTown.MARKET; }

    /** How much of this side looks at a street right before it. */
    private double fronting(Lot l, int k) {
        double out = 0;
        for (int t = 0; t < length(l, k); t++) {
            int g = gap(l, k, t, BACK + 1);
            if (g <= BACK && paving(before(l, k, t, g))) out += 1 - g * 0.25;
        }
        return out;
    }

    /** The side with the best front, or -1 if a door would lead nowhere. */
    private int front(Lot l) {
        int side = -1;
        double most = 2;
        for (int k = 0; k < 4; k++) {
            // a long house stands lengthwise to the street where it can
            double f = fronting(l, k) * (length(l, k) > length(l, (k + 2) % 4) ? 1.35 : 1);
            if (f > most) { most = f; side = k; }
        }
        return side;
    }

    /** What is free between a front and its street becomes a part of that. */
    private void forecourt(Lot l) {
        int k = front(l);
        if (k < 0) return;
        for (int t = 0; t < length(l, k); t++) {
            int g = gap(l, k, t, BACK + 1);
            if (g == 0 || g > BACK || !paving(before(l, k, t, g))) continue;
            float level = ground[at(wallX(l, k, t) + (g + 1) * WAYS[k].getStepX(), wallZ(l, k, t) + (g + 1) * WAYS[k].getStepZ())];
            for (int n = 1; n <= g; n++) {
                int i = at(wallX(l, k, t) + n * WAYS[k].getStepX(), wallZ(l, k, t) + n * WAYS[k].getStepZ());
                use[i] = KalhnTown.STREET;
                ground[i] = level;
            }
        }
    }

    private void settle(Lot l) {
        H h = new H();
        h.x0 = l.x0; h.z0 = l.z0; h.x1 = l.x1; h.z1 = l.z1;
        h.side = front(l);
        float low = 99, high = -99, sum = 0;
        int n = 0;
        for (int x = h.x0 - 1; x <= h.x1 + 1; x++) for (int z = h.z0 - 1; z <= h.z1 + 1; z++) {
            boolean in = x >= h.x0 && x <= h.x1 && z >= h.z0 && z <= h.z1;
            float g = ground[at(x, z)];
            low = Math.min(low, g);
            high = Math.max(high, g);
            if (!in && h.side >= 0 && paved(x, z) && (h.side == 0 && x > h.x1 || h.side == 1 && x < h.x0 || h.side == 2 && z > h.z1 || h.side == 3 && z < h.z0)) { sum += g; n++; }
        }
        h.floor = n > 0 ? Math.round(sum / n) : Math.round((low + high) / 2) + 1;
        entrance(h);
        // no house without a way in: its place is a yard then
        if (h.side < 0) { mark(l, KalhnTown.FREE); return; }
        h.base = h.floor;
        while (h.base - low >= STOREY - 0.5) h.base -= STOREY;
        int small = Math.min(h.x1 - h.x0, h.z1 - h.z0) + 1, big = Math.max(h.x1 - h.x0, h.z1 - h.z0) + 1;
        double tall = hash(h.x0, h.z0, 170);
        // slim ones look over the others; one that shows its cellars down the hill is high enough
        int storeys = small == 8 && big < 10 && tall < 0.22 ? 4 : tall < 0.42 && h.base == h.floor ? 3 : 2;
        while (h.floor + storeys * STOREY < high + 2) storeys++;
        h.top = h.floor + storeys * STOREY;
        h.alongX = h.x1 - h.x0 > h.z1 - h.z0 || h.x1 - h.x0 == h.z1 - h.z0 && hash(h.x0, h.z0, 171) < 0.5;
        if (big - small <= 1 && hash(h.x0, h.z0, 172) < 0.4) h.alongX = !h.alongX;
        h.style = (int) (9.7 * hash(h.x0, h.z0, 173));
        h.roof = (int) (5 * hash(h.x0, h.z0, 174));
        town.houses.add(h);
    }

    /** Finds the place for the door: a street before it to walk up on, and a room behind it. The floor lies as high as the street there; a house without such a place has no door. */
    private void entrance(H h) {
        int best = 999, side = -1;
        for (int k = 0; k < 4; k++) {
            Direction out = WAYS[k], r = out.getClockWise();
            boolean onX = k < 2;
            if ((onX ? h.x1 - h.x0 : h.z1 - h.z0) < 3 || (onX ? h.z1 - h.z0 : h.x1 - h.x0) < 3) continue;
            int fix = k == 0 ? h.x1 : k == 1 ? h.x0 : k == 2 ? h.z1 : h.z0, from = onX ? h.z0 : h.x0, to = onX ? h.z1 : h.x1;
            for (int t = from + 1; t < to; t++) {
                int x = (onX ? fix : t) + out.getStepX(), z = (onX ? t : fix) + out.getStepZ();
                if (!paved(x, z) || !paved(x + out.getStepX(), z + out.getStepZ())) continue;
                int here = top(x, z), beside = 0;
                if (Math.abs(top(x + out.getStepX(), z + out.getStepZ()) - here) > 1) continue;
                for (int s = -1; s <= 1; s += 2) if (paved(x + s * r.getStepX(), z + s * r.getStepZ()) && Math.abs(top(x + s * r.getStepX(), z + s * r.getStepZ()) - here) <= 1) beside++;
                // on the side it was laid out for if that can be, on level ground, and near the middle of the wall
                int bad = (k == h.side ? 0 : 40) + (2 - beside) * 12 + Math.abs(here - h.floor) * 6 + (int) (4 * hash(x, z, 150)) + (Math.min(t - from, to - t) == 1 ? 3 : 0);
                if (bad < best) { best = bad; side = k; h.door = t; }
            }
        }
        h.side = side;
        if (side < 0) return;
        Direction out = WAYS[side];
        h.floor = top((side == 0 ? h.x1 : side == 1 ? h.x0 : h.door) + out.getStepX(), (side == 2 ? h.z1 : side == 3 ? h.z0 : h.door) + out.getStepZ());
    }
}
