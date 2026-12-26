package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.List;

/**
 * The spell that holds the labyrinth together, as it is painted round the side of its pillar: two thin lines, a band of lying
 * loops between spirals, a third line and within it a band of signs. The lower part follows what is seen of it in the anime; the
 * upper part goes on in the same order, and the middle is empty but for the three dots. Nobody can read it.
 */
public final class LabyrinthSeal {
    private LabyrinthSeal() {}

    /** Its outer line's radius in blocks, and how broad its lines are. */
    public static final double RADIUS = 6.5, LINE = 0.125;
    /** The radius of the pillar it is on, whose middle is the middle of a block. */
    public static final double PILLAR = 10.5;
    /** How far the stair round it stands out. */
    public static final double STAIR = 4.3;

    private static final double SECOND = 0.945, INNER = 0.73, BAND = SECOND - INNER, STEP = 0.004;

    /** All its lines, each as x, y, x, y, ... with the outer line's radius 1, x to the right and y up. */
    public static final List<double[]> LINES = draw();

    private static List<double[]> draw() {
        List<double[]> out = new ArrayList<>();
        for (double r : new double[]{1, SECOND, INNER}) {
            double[] ring = new double[2 * 721];
            for (int i = 0; i <= 720; i++) { ring[2 * i] = r * Math.sin(i * Math.PI / 360); ring[2 * i + 1] = -r * Math.cos(i * Math.PI / 360); }
            out.add(ring);
        }
        for (int k = 0; k < 6; k++) {
            loops(out, 13 + 60 * k);
            sprout(out, 43 + 60 * k);
        }
        for (int half = 0; half < 2; half++) signs(out, 180 * half);
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * 2 / 3 * k, x = 0.1 * Math.sin(a), y = 0.1 * Math.cos(a);
            double[] dot = new double[50];
            for (int i = 0; i < 25; i++) { double r = 0.024 - 0.0009 * i; dot[2 * i] = x + r * Math.cos(i * 0.6); dot[2 * i + 1] = y + r * Math.sin(i * 0.6); }
            out.add(dot);
        }
        return List.copyOf(out);
    }

    /** A lying eight with an arc over its crossing and a stroke through the arc, and a spiral winding out of either end. */
    private static void loops(List<double[]> out, double at) {
        band(out, at, true, 0, .38, .2, .55, .45, .64, .68, .55, .79, .38, .68, .2, .45, .13, .2, .2, 0, .38, -.2, .55, -.45, .64, -.68, .55, -.79, .38, -.68, .2, -.45, .13, -.2, .2, 0, .38);
        band(out, at, true, -.3, .54, -.17, .74, 0, .8, .17, .74, .3, .54);
        band(out, at, false, 0, .38, .02, .89);
        for (int s = -1; s <= 1; s += 2)
            band(out, at, true, s * .79, .38, s * .98, .24, s * 1.2, .175, s * 1.46, .16, s * 1.7, .25, s * 1.83, .44, s * 1.7, .68, s * 1.49, .76, s * 1.29, .65, s * 1.24, .47, s * 1.36, .33, s * 1.52, .36, s * 1.555, .5);
    }

    /** What parts one of them from the next: a stem from the second line inwards, with a leaf to either side where it comes through the inner one. */
    private static void sprout(List<double[]> out, double at) {
        band(out, at, false, 0, 0, 0, 1.07);
        for (int s = -1; s <= 1; s += 2) band(out, at, true, 0, .62, s * .07, .82, s * .22, .94, s * .4, 1);
    }

    /** Along the band of loops: how far to the right of {@code at} degrees and how far in from the second line, in breadths of the band. */
    private static void band(List<double[]> out, double at, boolean round, double... p) {
        double[] c = round ? curve(p) : lines(p);
        for (int i = 0; i < c.length; i += 2) {
            double r = SECOND - BAND * c[i + 1], a = Math.toRadians(at) + c[i] * BAND / ((SECOND + INNER) / 2);
            c[i] = r * Math.sin(a);
            c[i + 1] = -r * Math.cos(a);
        }
        out.add(c);
    }

    private static void signs(List<double[]> out, double on) {
        for (int k = 0; k < 3; k++) sign(out, on - 85 + 10.5 * k, .645, false, -.06, .062, 0, 0, -.084, -.041);
        dancer(out, on - 43);
        for (int k = 0; k < 4; k++) sign(out, on - 17 + 7 * k, .61, false, -.026, .064, .02, 0, -.034, -.064);
        // the little upright ones over them
        sign(out, on - 11, .485, false, 0, .085, .008, 0);
        sign(out, on - 11, .485, false, -.026, -.002, .04, .004);
        sign(out, on - 3.5, .5, false, 0, .085, .004, 0);
        sign(out, on - 3.5, .5, false, -.03, -.004, .036, .004);
        for (int k = 0; k < 3; k++) {
            sign(out, on - 17 + 13 * k, .33, false, 0, .1, .006, 0, -.018, -.006);
        }
        // a wedge in a bowl, whose line runs out into a spiral
        sign(out, on + 13, .68, true, -.085, .27, -.09, .21, -.07, .155, -.02, .12, .035, .095, .062, .055, .045, .012, .005, .002, -.02, .03, -.004, .06, .022, .052);
        sign(out, on + 13, .68, false, -.05, .285, .05, .27, -.015, .17, -.05, .285);
        for (int k = 0; k < 4; k++) sign(out, on + 27 + 7 * k, .61, false, -.026, .064, .02, 0, -.034, -.064);
        // what follows is seen in no picture
        sign(out, on + 62, .6, false, -.045, .075, .045, .075, -.045, -.06, .045, -.06, -.045, .075);
        sign(out, on + 76, .6, true, .012, .012, .022, .035, 0, .05, -.03, .03, -.028, -.012, .005, -.035, .045, -.015, .055, .035, .04, .09);
        sign(out, on + 69, .44, false, 0, .085, .006, 0);
        sign(out, on + 69, .44, false, -.03, -.002, .036, .004);
        sign(out, on + 88, .47, false, 0, .085, .006, 0);
        sign(out, on + 88, .47, false, -.03, -.002, .036, .004);
    }

    /** A round body, a line for a back, and thin bent limbs. */
    private static void dancer(List<double[]> out, double at) {
        double r = .585;
        sign(out, at, r, true, .004, .13, -.05, .143, -.078, .185, -.065, .25, -.02, .272, .02, .235, .024, .175, .004, .13, .009, .08, -.001, .033, 0, 0);
        sign(out, at, r, false, 0, .032, -.04, .041, -.053, -.034, -.076, -.024);
        sign(out, at, r, false, 0, .032, .068, .046, .118, -.018, .15, -.035);
        sign(out, at, r, false, .13, -.042, .168, -.028);
        sign(out, at, r, true, 0, 0, -.027, -.02, -.022, -.066, .003, -.112);
        sign(out, at, r, false, .003, -.112, -.031, -.106);
        sign(out, at, r, true, 0, 0, .034, -.045, .098, -.102);
        sign(out, at, r, true, 0, 0, .06, -.012, .11, -.045, .178, -.094);
        sign(out, at, r, false, .178, -.094, .212, -.088);
    }

    /** A sign that stands upright on the ring at {@code at} degrees to the right of its lowest point, its own middle {@code r} from the ring's. */
    private static void sign(List<double[]> out, double at, double r, boolean round, double... p) {
        double[] c = round ? curve(p) : lines(p);
        double sin = Math.sin(Math.toRadians(at)), cos = Math.cos(Math.toRadians(at));
        for (int i = 0; i < c.length; i += 2) {
            double x = c[i], y = c[i + 1] - r;
            c[i] = x * cos - y * sin;
            c[i + 1] = x * sin + y * cos;
        }
        out.add(c);
    }

    private static double[] lines(double[] p) {
        List<Double> out = new ArrayList<>();
        for (int i = 0; i + 3 < p.length; i += 2) {
            int n = (int) Math.ceil(Math.hypot(p[i + 2] - p[i], p[i + 3] - p[i + 1]) / STEP);
            for (int k = i == 0 ? 0 : 1; k <= n; k++) for (int c = 0; c < 2; c++) out.add(p[i + c] + (p[i + 2 + c] - p[i + c]) * k / n);
        }
        return out.stream().mapToDouble(d -> d).toArray();
    }

    /** A line drawn in one sweep through all those points. */
    private static double[] curve(double[] p) {
        int n = p.length / 2;
        boolean closed = p[0] == p[2 * n - 2] && p[1] == p[2 * n - 1];
        List<Double> out = new ArrayList<>();
        for (int i = 0; i + 1 < n; i++) {
            int a = i > 0 ? i - 1 : closed ? n - 2 : 0, d = i + 2 < n ? i + 2 : closed ? 1 : n - 1, steps = (int) Math.ceil(Math.hypot(p[2 * i + 2] - p[2 * i], p[2 * i + 3] - p[2 * i + 1]) / STEP);
            for (int k = i == 0 ? 0 : 1; k <= steps; k++) {
                double t = k / (double) steps, tt = t * t, ttt = tt * t;
                for (int c = 0; c < 2; c++) {
                    double v = p[2 * i + c], w = p[2 * i + 2 + c], from = (w - p[2 * a + c]) / 2, to = (p[2 * d + c] - v) / 2;
                    out.add(v * (2 * ttt - 3 * tt + 1) + from * (ttt - 2 * tt + t) + w * (3 * tt - 2 * ttt) + to * (ttt - tt));
                }
            }
        }
        return out.stream().mapToDouble(d -> d).toArray();
    }

    // ------------------------------------------------------------------------------------------------ on the pillar

    /**
     * A line on one side of the pillar's blocks: the way that side faces, as {@link LabyrinthPlan} counts them, and its points as
     * x, y, z from the lowest corner of the block in the middle of the pillar at the height of the drawing's middle.
     */
    public record Piece(int way, double[] p) {
        /** The block its point {@code i} is on, in the city's numbers. */
        public int[] block(int i, LabyrinthPlan.Face f) {
            int[] m = middle(f);
            return new int[]{m[0] + (int) Math.floor(p[i] - CityBlocks.DX[way] * 0.5), m[1] + (int) Math.floor(p[i + 1]), m[2] + (int) Math.floor(p[i + 2] - CityBlocks.DZ[way] * 0.5)};
        }
    }

    /** The block in the middle of the pillar at the height of the drawing's middle, from the city's corner. */
    public static int[] middle(LabyrinthPlan.Face f) {
        int in = (int) PILLAR;
        return new int[]{f.x() - CityBlocks.DX[f.side()] * in, f.y(), f.z() - CityBlocks.DZ[f.side()] * in};
    }

    /** Whether that column, counted from the pillar's middle, is of its stone. */
    static boolean stone(int a, int b) {
        return a * a + b * b <= PILLAR * PILLAR + 0.4;
    }

    /** The way to the right for whoever stands before a wall that faces {@code side}. */
    public static int rightX(int side) { return side == 2 ? 1 : side == 3 ? -1 : 0; }
    public static int rightZ(int side) { return side == 0 ? -1 : side == 1 ? 1 : 0; }

    @SuppressWarnings("unchecked")
    private static final List<Piece>[] ON = new List[4];

    /** All its lines laid round a pillar on which it faces {@code side}, broken where they go over an edge of the blocks. */
    public static synchronized List<Piece> pieces(int side) {
        if (ON[side] == null) {
            List<Piece> out = new ArrayList<>();
            for (double[] line : LINES) lay(out, line, side);
            ON[side] = List.copyOf(out);
        }
        return ON[side];
    }

    private static void lay(List<Piece> out, double[] line, int side) {
        List<double[]> run = new ArrayList<>();
        double[] last = null;
        for (int i = 0; i < line.length; i += 2) {
            double at = line[i] * RADIUS / PILLAR, dx = Math.cos(at) * CityBlocks.DX[side] + Math.sin(at) * rightX(side), dz = Math.cos(at) * CityBlocks.DZ[side] + Math.sin(at) * rightZ(side);
            // out from the middle until the stone ends
            int a = 0, b = 0;
            double far = 0;
            boolean alongX = false;
            while (stone(a, b)) {
                double tx = Math.abs(dx) < 1e-9 ? 1e9 : (a + Math.signum(dx) * 0.5) / dx, tz = Math.abs(dz) < 1e-9 ? 1e9 : (b + Math.signum(dz) * 0.5) / dz;
                alongX = tx < tz;
                far = Math.min(tx, tz);
                if (alongX) a += dx > 0 ? 1 : -1;
                else b += dz > 0 ? 1 : -1;
            }
            int way = alongX ? dx > 0 ? 0 : 1 : dz > 0 ? 2 : 3;
            double[] p = {0.5 + dx * far, 0.5 + line[i + 1] * RADIUS, 0.5 + dz * far, way};
            if (last != null && (last[3] != way || Math.abs(last[alongX ? 0 : 2] - p[alongX ? 0 : 2]) > 1e-6)) {
                piece(out, run, true);
                run.clear();
                run.add(null);
            }
            run.add(p);
            last = p;
        }
        piece(out, run, false);
    }

    /** One of them, its points no farther apart than a rag is broad; at an edge it stops short by half its breadth, which its end is drawn beyond. */
    private static void piece(List<Piece> out, List<double[]> run, boolean cut) {
        boolean from = !run.isEmpty() && run.get(0) == null;
        List<double[]> p = new ArrayList<>(from ? run.subList(1, run.size()) : run);
        if (p.isEmpty()) return;
        double[] first = p.get(0), end = p.get(p.size() - 1);
        double long_ = 0;
        for (int i = 1; i < p.size(); i++) long_ += away(p.get(i - 1), p.get(i));
        double less = Math.min(LINE / 2, long_ * 0.45);
        if (from) while (p.size() > 2 && away(first, p.get(0)) < less) p.remove(0);
        if (cut) while (p.size() > 2 && away(end, p.get(p.size() - 1)) < less) p.remove(p.size() - 1);
        List<double[]> kept = new ArrayList<>();
        double[] was = null;
        for (int i = 0; i < p.size(); i++) if (was == null || i == p.size() - 1 || away(was, p.get(i + 1)) > 0.11) kept.add(was = p.get(i));
        double[] all = new double[kept.size() * 3];
        for (int i = 0; i < all.length; i++) all[i] = kept.get(i / 3)[i % 3];
        out.add(new Piece((int) first[3], all));
    }

    private static double away(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
