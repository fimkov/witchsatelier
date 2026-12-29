package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DX;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DZ;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.E;
import static com.fimkov.witchsatelier.world.labyrinth.CityMap.M;

/**
 * Finds where somebody who walks about the city could fall in and never get out again without breaking or placing a block, mostly
 * slots between tall houses, and mends each such pit: a ladder up one of its walls, or where none fits it is filled up.
 */
final class CityPits {
    private CityPits() {}

    private static final int DEEP = 40;

    /** The places at its bottom, and the lowest height one falls from. */
    private record Pit(List<int[]> cells, int from) {}

    /** Mends all of them; {@code taken} are places where something lies. Returns where one can walk then. */
    static BitSet mend(CityStone s, BitSet taken, int x, int y, int z) {
        BitSet walk = s.walk(x, y, z);
        for (int round = 0; round < 9; round++) {
            List<Pit> pits = find(s, walk);
            if (pits.isEmpty()) return walk;
            for (Pit p : pits) if (!ladder(s, walk, taken, p) && (p.cells.size() <= 60 || round > 1)) fill(s, taken, p);
            walk = s.walk(x, y, z);
        }
        return walk;
    }

    static int count(CityStone s, BitSet walk) {
        return find(s, walk).size();
    }

    private static List<Pit> find(CityStone s, BitSet walk) {
        List<Pit> out = new ArrayList<>();
        // as long as the whole city in bits: one for all pits, wiped after each
        BitSet known = new BitSet(), seen = new BitSet();
        for (int i = walk.nextSetBit(0); i >= 0; i = walk.nextSetBit(i + 1)) {
            int y = i % CityStone.H + CityStone.Y0, z = i / CityStone.H % CityMap.N, x = i / CityStone.H / CityMap.N;
            for (int d = 0; d < 4; d++) {
                int tx = x + DX[d], tz = z + DZ[d], ty = bottom(s, tx, y, tz);
                if (ty == y || ty < 0) continue;
                int t = CityStone.at(tx, ty, tz);
                if (walk.get(t) || known.get(t)) continue;
                Pit p = pit(s, walk, known, seen, tx, ty, tz, y);
                if (p != null) out.add(p);
            }
        }
        return out;
    }

    /** Where one lands who steps into that column at that height, or -1 when one does not get into it. */
    private static int bottom(CityStone s, int x, int y, int z) {
        if (!CityMap.inside(x, z) || !s.air(x, y, z) || !s.air(x, y + 1, z)) return -1;
        int ty = y;
        while (ty > y - DEEP && ty > CityStone.Y0 + 1 && !s.stands(x, ty, z)) {
            if (!s.air(x, ty - 1, z)) return -1;
            ty--;
        }
        return s.stands(x, ty, z) ? ty : -1;
    }

    /** All that is reached from there, by falling too; null when that leads to where one can walk. */
    private static Pit pit(CityStone s, BitSet walk, BitSet known, BitSet seen, int x0, int y0, int z0, int from) {
        List<int[]> cells = new ArrayList<>();
        ArrayDeque<int[]> open = new ArrayDeque<>();
        List<Integer> marked = new ArrayList<>();
        open.add(new int[]{x0, y0, z0});
        seen.set(CityStone.at(x0, y0, z0));
        marked.add(CityStone.at(x0, y0, z0));
        boolean out = false;
        while (!open.isEmpty() && !out) {
            int[] c = open.poll();
            cells.add(c);
            for (int d = 0; d < 5 && !out; d++) {
                int x = d < 4 ? c[0] + DX[d] : c[0], z = d < 4 ? c[2] + DZ[d] : c[2];
                int fall = d < 4 ? bottom(s, x, c[1], z) : -1;
                for (int k = -3; k <= 2; k++) {
                    int y = k == 2 ? fall : c[1] + k;
                    if (y < 0 || !CityStone.within(x, y, z) || !CityStone.within(x, y - 1, z) || !s.stands(x, y, z)) continue;
                    int i = CityStone.at(x, y, z);
                    if (seen.get(i) || k < 2 && !s.moves(c[0], c[1], c[2], x, y, z)) continue;
                    if (walk.get(i)) { out = true; break; }
                    seen.set(i);
                    marked.add(i);
                    open.add(new int[]{x, y, z});
                }
            }
        }
        for (int i : marked) {
            seen.clear(i);
            if (!out) known.set(i);
        }
        if (out) return null;
        return new Pit(cells, from);
    }

    /** The shortest ladder out of it. */
    private static boolean ladder(CityStone s, BitSet walk, BitSet taken, Pit p) {
        int least = 60;
        int[] best = null;
        for (int[] c : p.cells) for (int d = 0; d < 4; d++) {
            int x = c[0], z = c[2], bx = x + DX[d], bz = z + DZ[d];
            for (int y = c[1]; y - c[1] < least && y < CityStone.Y1 - 3; y++) {
                if (!s.air(x, y, z) || taken.get(CityStone.at(x, y, z)) || !s.air(x, y + 1, z) || !s.solid(bx, y, bz) || s.get(bx, y, bz) == CityBlocks.SPELL_FACE) break;
                if (!leads(s, walk, x, y, z)) continue;
                least = y - c[1];
                best = new int[]{x, c[1], z, y, d};
                break;
            }
        }
        if (best == null) return false;
        for (int y = best[1]; y <= best[3]; y++) s.set(best[0], y, best[2], CityBlocks.ladder(best[4] ^ 1));
        return true;
    }

    private static boolean leads(CityStone s, BitSet walk, int x, int y, int z) {
        for (int d = 0; d < 4; d++) for (int k = -3; k <= 1; k++) {
            int tx = x + DX[d], tz = z + DZ[d];
            if (tx < M || tz < M || tx >= E || tz >= E) continue;
            if (walk.get(CityStone.at(tx, y + k, tz)) && s.moves(x, y, z, tx, y + k, tz)) return true;
        }
        return false;
    }

    private static void fill(CityStone s, BitSet taken, Pit p) {
        short stone = CityBlocks.of("stone");
        for (int[] c : p.cells) for (int y = c[1]; y < p.from; y++) {
            if (!s.air(c[0], y, c[2]) || taken.get(CityStone.at(c[0], y, c[2]))) break;
            s.set(c[0], y, c[2], stone);
        }
    }
}
