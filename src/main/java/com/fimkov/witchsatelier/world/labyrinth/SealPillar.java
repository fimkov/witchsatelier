package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;

import java.util.ArrayList;
import java.util.List;

import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DX;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.DZ;
import static com.fimkov.witchsatelier.world.labyrinth.CityBlocks.of;

/**
 * The one great pillar that carries the labyrinth's spell: upright and stouter than the others, in a round place of its own, with
 * a broad stair without a railing winding up its outside. The drawing is on its side just over the stair, high above the roofs;
 * the climb lies open to the dragon but for a few recesses it does not get into. All of it is counted along the angle round the
 * pillar, 0 being the middle of the drawing and more being to its right, the way the stair goes up.
 */
final class SealPillar {
    /** Half the breadth of its place: where a street comes in the dragon stands clear of the stair. */
    static final int HALF = 18;
    /** Its place lies no higher than this, for a long way up. */
    static final int LOW = 38;
    static final double THICK = LabyrinthSeal.PILLAR, OUTER = THICK + LabyrinthSeal.STAIR;
    /** Where people walk on the stair, how many blocks of it make half a block of height, and how many before the drawing, where it is steep. */
    private static final double MID = THICK + 2.2, RUN = 4.5, STEEP = 1.5;
    /** This far to both sides of the drawing it is steep. The stair ends to its right of the drawing: from here it is level, and here it breaks off. */
    private static final double LEVEL = 1.2, END = 1.85;
    /** Nothing else in the city is made of these: the dragon's blows glance off them, or the way up would soon be gone. */
    private static final short DARK = of("polished_andesite"), PALE = of("polished_andesite_slab");

    final int x, z, base, y;
    /** The way the drawing faces. */
    int side;
    /** How many halves of a block the stair is over the place, under the middle of the drawing. */
    private final int under;
    final List<Spot> climb = new ArrayList<>();

    SealPillar(int x, int z, int base) {
        this.x = x;
        this.z = z;
        this.base = base;
        y = Math.clamp(base + 66, 108, 116);
        under = (int) Math.round(2 * (y + 0.5 - LabyrinthSeal.RADIUS * 1.08 - 1.4 - base));
    }

    /** How far that place on the ground is from its middle. */
    double off(double px, double pz) {
        return Math.hypot(px - x, pz - z);
    }

    LabyrinthPlan.Face face() {
        int in = (int) THICK, breadth = 2 * (int) Math.ceil(LabyrinthSeal.RADIUS) + 1;
        return new LabyrinthPlan.Face(x + DX[side] * in, y, z + DZ[side] * in, side, breadth, breadth);
    }

    /** Halves of a block over the place, there on the stair. */
    private int rise(double angle) {
        return under + (int) Math.floor((Math.clamp(angle, -LEVEL, LEVEL) / STEEP + Math.min(angle + LEVEL, 0) / RUN) * MID + 0.5);
    }

    private double foot() {
        return -LEVEL - (under - 0.5 - LEVEL * MID / STEEP) * RUN / MID;
    }

    /** The height feet stand at over a stair so many halves up. */
    private int feet(int rise) {
        return base + (rise + 1) / 2;
    }

    void build(CityStone s) {
        int r = (int) Math.ceil(OUTER);
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
            double far = Math.hypot(a, b);
            if (far > OUTER || LabyrinthSeal.stone(a, b)) continue;
            for (double at = angle(a, b) + 2 * Math.PI; at >= foot(); at -= 2 * Math.PI) {
                int up = at > END ? 0 : rise(at);
                if (up < 1) continue;
                int top = base + (up - 1) / 2, low = top - (far < THICK + 1.7 ? 3 : 2);
                // near the ground it is solid, or one would crawl about under it
                if (low < base + 4) low = base;
                for (int k = low; k < top; k++) s.set(x + a, k, z + b, DARK);
                if (low > base && far > THICK + 2.8) s.set(x + a, low, z + b, far > THICK + 3.6 ? AIR : CityBlocks.corbel("stone_brick", inward(a, b)));
                s.set(x + a, top, z + b, up % 2 == 1 ? PALE : DARK);
                for (int k = 0; k < 4; k++) s.set(x + a, top + 1 + k, z + b, AIR);
                s.keep(x + a, top + 1, z + b);
            }
        }
        surface(s);
        double whole = -foot();
        for (double at : new double[]{-whole * 0.88, -whole * 0.76, -whole * 0.64, -whole * 0.52, -whole * 0.4, -whole * 0.28, -whole * 0.16, -1.15, 1.5}) recess(s, at);
        Spot last = null;
        for (double at = foot() + 0.02; at < END - 0.1; at += 0.02) {
            int px = (int) Math.round(MID * along(0, at)), pz = (int) Math.round(MID * along(1, at));
            double turn = angle(px, pz);
            while (turn < at - Math.PI) turn += 2 * Math.PI;
            while (turn > at + Math.PI) turn -= 2 * Math.PI;
            Spot next = new Spot(x + px, feet(rise(turn)), z + pz);
            if (!next.equals(last)) climb.add(last = next);
        }
    }

    /** The clean pale stone the drawing is on: all of the pillar from there up, wearing off into its common stone below, so that it is known from afar. */
    private void surface(CityStone s) {
        int r = (int) THICK, sure = y - (int) LabyrinthSeal.RADIUS - 3, wears = 26;
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
            if (!LabyrinthSeal.stone(a, b) || Math.hypot(a, b) < THICK - 1.7) continue;
            for (int k = sure - wears; k < CityStone.Y1 && s.get(x + a, k, z + b) != CityBlocks.VAULT; k++) {
                // in long tongues, as water leaves them
                double left = (sure - k) / (double) wears;
                if (left < 0.65 * hash(a, b, 0) + 0.35 * hash(a, b, k / 3) + 0.02) s.set(x + a, k, z + b, CityBlocks.SPELL_FACE);
            }
        }
    }

    private static double hash(int a, int b, int c) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536.0;
    }

    /** A hollow in the pillar beside the stair, three wide and three deep: enough for people, too little for a dragon's head. */
    private void recess(CityStone s, double at) {
        // its floor is level with a whole step
        while (rise(at) % 2 != 0) at -= 0.02;
        int floor = feet(rise(at));
        double nx = along(0, at), nz = along(1, at);
        int r = (int) THICK;
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
            double in = a * nx + b * nz, by = a * nz - b * nx;
            if (!LabyrinthSeal.stone(a, b) || in < THICK - 3.6 || Math.abs(by) > 1.6) continue;
            s.set(x + a, floor - 1, z + b, DARK);
            for (int k = 0; k < 3; k++) s.set(x + a, floor + k, z + b, AIR);
            s.set(x + a, floor + 3, z + b, DARK);
            s.keep(x + a, floor, z + b);
        }
    }

    private double angle(int a, int b) {
        double out = a * DX[side] + b * DZ[side], right = a * LabyrinthSeal.rightX(side) + b * LabyrinthSeal.rightZ(side);
        return Math.atan2(right, out);
    }

    /** On the stair under the middle of the drawing. */
    Spot before() {
        Spot best = null;
        double least = 1e9;
        for (Spot c : climb) {
            double far = Math.hypot(c.x() - x - DX[side] * MID, c.z() - z - DZ[side] * MID) + (c.y() < y - 12 ? 99 : 0);
            if (far < least) { least = far; best = c; }
        }
        return best;
    }

    /** The way out from the middle at that angle, along x (0) or z (1). */
    private double along(int axis, double at) {
        return Math.cos(at) * (axis == 0 ? DX[side] : DZ[side]) + Math.sin(at) * (axis == 0 ? LabyrinthSeal.rightX(side) : LabyrinthSeal.rightZ(side));
    }

    private static int inward(int a, int b) {
        return Math.abs(a) > Math.abs(b) ? a > 0 ? 1 : 0 : b > 0 ? 3 : 2;
    }

    /** What is wrong with it in the finished city, or null: the drawing's stone is whole, nothing stands before it, and one gets up there. */
    static String flaw(CityStone s, LabyrinthPlan p) {
        LabyrinthPlan.Face f = p.face;
        for (LabyrinthSeal.Piece piece : LabyrinthSeal.pieces(f.side())) for (int i = 0; i < piece.p().length; i += 3) {
            int[] b = piece.block(i, f);
            if (s.get(b[0], b[1], b[2]) != CityBlocks.SPELL_FACE) return "the spell's stone has a hole at " + b[0] + " " + b[1] + " " + b[2];
            for (int k = 1; k <= 2; k++) if (!s.air(b[0] + DX[piece.way()] * k, b[1], b[2] + DZ[piece.way()] * k) && s.get(b[0] + DX[piece.way()] * k, b[1], b[2] + DZ[piece.way()] * k) != CityBlocks.SPELL_FACE)
                return "something stands before the spell at " + b[0] + " " + b[1] + " " + b[2];
        }
        for (Spot at : p.climb) if (!p.walked(at)) return "the stair to the spell is broken at " + at;
        return null;
    }
}
