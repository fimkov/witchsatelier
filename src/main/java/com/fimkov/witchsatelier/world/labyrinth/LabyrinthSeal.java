package com.fimkov.witchsatelier.world.labyrinth;

import java.util.ArrayList;
import java.util.List;

/**
 * The spell that holds the labyrinth together, as it is painted round the side of its pillar: two thin lines, a band of lying
 * loops between spirals, a third line and within it a band of signs. The lower part follows what is seen of it in the anime, but
 * for the blurred streak down through all the lines there, which is where it was broken; the upper part goes on in the same order,
 * and the middle is empty but for the three dots. Nobody can read it.
 */
public final class LabyrinthSeal {
    private LabyrinthSeal() {}

    /** Its outer line's radius in blocks, which keeps it off the edge of the blocks it ends on, and how broad its lines are. */
    public static final double RADIUS = 6.42, LINE = 0.125;
    /** The radius of the pillar it is on, whose middle is the middle of a block. */
    public static final double PILLAR = 10.5;
    /** How far the stair round it stands out. */
    public static final double STAIR = 4.3;

    private static final double SECOND = 0.945, INNER = 0.755, BAND = SECOND - INNER, STEP = 0.004;

    /** All its lines, each as x, y, x, y, ... with the outer line's radius 1, x to the right and y up. */
    public static final List<double[]> LINES = draw();

    private static List<double[]> draw() {
        List<double[]> out = new ArrayList<>();
        for (double r : new double[]{1, SECOND, INNER}) {
            double[] ring = new double[2 * 721];
            for (int i = 0; i <= 720; i++) { ring[2 * i] = r * Math.sin(i * Math.PI / 360); ring[2 * i + 1] = -r * Math.cos(i * Math.PI / 360); }
            out.add(ring);
        }
        for (int k = 0; k < 8; k++) loops(out, 16.5 + 45 * k);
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
        band(out, at, true, 0, .38, .22, .55, .5, .64, .76, .55, .88, .38, .76, .2, .5, .13, .22, .2, 0, .38, -.22, .55, -.5, .64, -.76, .55, -.88, .38, -.76, .2, -.5, .13, -.22, .2, 0, .38);
        band(out, at, true, -.32, .56, -.18, .75, 0, .81, .18, .75, .32, .56);
        band(out, at, false, 0, .38, .02, .9);
        for (int s = -1; s <= 1; s += 2)
            band(out, at, true, s * .88, .38, s * .98, .25, s * 1.13, .175, s * 1.33, .155, s * 1.53, .24, s * 1.64, .43, s * 1.54, .65, s * 1.36, .74, s * 1.19, .64, s * 1.14, .47, s * 1.25, .34, s * 1.39, .37, s * 1.42, .5);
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

    /** None of them lies over an edge of the pillar's blocks, where it would come apart for whoever looks from the side. */
    private static void signs(List<double[]> out, double on) {
        for (double[] v : new double[][]{{-49, .604}, {-71.5, .69}, {-84, .665}}) sign(out, on + v[0], v[1], false, -.05, .055, 0, 0, -.072, -.034);
        dancer(out, on - 35);
        for (int k = 0; k < 4; k++) chevron(out, on - 8.8 + 5.4 * k);
        // the little upright ones over them, and strokes over these
        sign(out, on - 12, .43, false, 0, .08, .006, 0);
        sign(out, on - 12, .43, false, -.026, -.002, .034, .004);
        sign(out, on - 12, .43, false, -.036, .026, -.03, .02);
        sign(out, on - 3, .525, false, 0, .08, .004, 0);
        sign(out, on - 3, .525, false, -.03, -.004, .034, .004);
        sign(out, on + 1, .335, false, 0, .1, .006, 0, -.018, -.006);
        sign(out, on + 11, .33, false, 0, .1, .006, 0);
        sign(out, on + 21, .325, false, 0, .1, .006, 0, -.018, -.006);
        // a wedge in a bowl, whose line runs out into a spiral
        sign(out, on + 15, .69, true, -.085, .27, -.09, .21, -.07, .155, -.02, .12, .035, .095, .062, .055, .045, .012, .005, .002, -.02, .03, -.004, .06, .022, .052);
        sign(out, on + 15, .69, false, -.05, .285, .05, .27, -.015, .17, -.05, .285);
        for (int k = 0; k < 4; k++) chevron(out, on + 26 + 6 * k);
        // what follows is seen in no picture
        sign(out, on + 57, .55, false, -.04, .065, .04, .065, -.04, -.055, .04, -.055, -.04, .065);
        sign(out, on + 72, .48, true, .012, .012, .022, .035, 0, .05, -.03, .03, -.028, -.012, .005, -.035, .045, -.015, .055, .035, .04, .09);
        sign(out, on + 70.5, .69, false, 0, .06, .006, 0);
        sign(out, on + 70.5, .69, false, -.03, -.002, .036, .004);
    }

    private static void chevron(List<double[]> out, double at) {
        sign(out, at, .655, false, -.026, .064, .02, 0, -.034, -.064);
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

    /** Straight onto the blocks as one sees them from before it, so that it is whole from there; and over the side of every step, so that it is whole from the side too. */
    private static void lay(List<Piece> out, double[] line, int side) {
        List<double[]> run = new ArrayList<>();
        for (int i = 0; i < line.length; i += 2) {
            double x = line[i] * RADIUS, y = 0.5 + line[i + 1] * RADIUS;
            int col = (int) Math.floor(x + 0.5);
            if (i > 0) {
                double was = line[i - 2] * RADIUS, high = 0.5 + line[i - 1] * RADIUS;
                int to = col > (int) Math.floor(was + 0.5) ? 1 : -1;
                for (int c = (int) Math.floor(was + 0.5); c != col; c += to) {
                    if (out(c) == out(c + to)) continue;
                    double edge = c + 0.5 * to, up = high + (y - high) * (edge - was) / (x - was), a = out(c) + 0.5, b = out(c + to) + 0.5;
                    run.add(at(side, edge - 1e-3 * to, up, a, side));
                    piece(out, run, true);
                    int way = turned(side, a > b ? to : -to), n = (int) Math.ceil(Math.abs(b - a) / 0.05);
                    run.clear();
                    run.add(null);
                    for (int k = 0; k <= n; k++) run.add(at(side, edge, up, a + (b - a) * k / n, way));
                    piece(out, run, true);
                    run.clear();
                    run.add(null);
                    run.add(at(side, edge + 1e-3 * to, up, b, side));
                }
            }
            run.add(at(side, x, y, out(col) + 0.5, side));
        }
        piece(out, run, false);
    }

    /** How far out the pillar's foremost block is, so many to the right of its middle. */
    private static int out(int col) {
        int a = 0;
        while (stone(a + 1, col)) a++;
        return a;
    }

    /** The way to the right of one that faces {@code side}, or to its left. */
    private static int turned(int side, int right) {
        for (int d = 0; d < 4; d++) if (CityBlocks.DX[d] == right * rightX(side) && CityBlocks.DZ[d] == right * rightZ(side)) return d;
        throw new IllegalArgumentException();
    }

    private static double[] at(int side, double right, double y, double out, int way) {
        return new double[]{0.5 + out * CityBlocks.DX[side] + right * rightX(side), y, 0.5 + out * CityBlocks.DZ[side] + right * rightZ(side), way};
    }

    /** One of them, its points no farther apart than a rag is broad, and closer where it bends; at an edge it stops short by half its breadth, which its end is drawn beyond. */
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
        int at = 0;
        for (int i = 0; i < p.size(); i++) if (was == null || i == p.size() - 1 || away(was, p.get(i + 1)) > 0.11 || away(was, p.get(i)) > 0.035 && turns(p, at, i)) {
            kept.add(was = p.get(i));
            at = i;
        }
        double[] all = new double[kept.size() * 3];
        for (int i = 0; i < all.length; i++) all[i] = kept.get(i / 3)[i % 3];
        out.add(new Piece((int) first[3], all));
    }

    /** Whether the line has bent enough from there to there that a straight piece between them would show its corners. */
    private static boolean turns(List<double[]> p, int from, int to) {
        double[] a = p.get(from), b = p.get(from + 1), c = p.get(to), d = p.get(to + 1);
        double along = 0;
        for (int k = 0; k < 3; k++) along += (b[k] - a[k]) * (d[k] - c[k]);
        return along < 0.993 * away(a, b) * away(c, d);
    }

    private static double away(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
