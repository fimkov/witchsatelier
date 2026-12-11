package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A hand drawing glyphs for the recognition benchmark, with the faults of a real hand given as explicit knobs (see
 * {@link Hand}): wobble, pen lifts in the middle of a line, a ring whose ends fall short or run past each other, a ring
 * drawn in pieces, signs off their place, uneven proportions. Unlike {@link HandDrawn} it records where every mark was
 * put, so a reading can be scored mark by mark. Ring centre is the origin; sizes are in blocks, ink is 1/16.
 */
final class Scribe {
    /**
     * How sloppy the hand is. {@code gapDeg}: the most a ring's ends may fall short of meeting (degrees);
     * {@code overDeg}: the most they may run past; {@code pieces}: chance a ring is drawn in two or three strokes;
     * {@code lifts}: chance a line of a symbol is broken by a pen lift; {@code wobble}: tremor of a line, in symbol units;
     * {@code proportion}: spread of a symbol's width, height and shear; {@code place}: spread of a sign's place, as a
     * fraction of the ring's radius; {@code tilt}: spread of a symbol's turn, degrees.
     */
    record Hand(String name, double gapDeg, double overDeg, double pieces, double lifts, double wobble, double proportion,
                double place, double tilt) {}

    static final Hand CAREFUL = new Hand("careful", 1.5, 15, 0.2, 0.05, 0.02, 0.06, 0.03, 5);
    static final Hand ORDINARY = new Hand("ordinary", 3.5, 30, 0.35, 0.15, 0.035, 0.12, 0.06, 10);
    static final Hand SLOPPY = new Hand("sloppy", 6, 45, 0.5, 0.3, 0.05, 0.2, 0.1, 16);
    static final List<Hand> HANDS = List.of(CAREFUL, ORDINARY, SLOPPY);

    /** A mark put down: a sign of {@code type} centred near {@code at}. */
    record Mark(SignType type, Pt at, double size) {}

    final Random rnd;
    final Hand hand;
    final List<List<Pt>> strokes = new ArrayList<>();
    final List<Mark> marks = new ArrayList<>();
    double radius;
    /** The turn of the whole glyph on the surface. */
    double turn;
    /** The up direction it was read with (straight up on a wall). */
    double up = Math.PI / 2;

    Scribe(long seed, Hand hand) {
        this.rnd = new Random(seed);
        this.hand = hand;
    }

    double g(double sd) {
        return rnd.nextGaussian() * sd;
    }

    /** The shape drawn for a sigil: its first current template. */
    static List<List<Pt>> sigil(Sigil s) {
        return Templates.SIGILS.stream().filter(t -> t.sigil() == s).findFirst().orElseThrow().strokes();
    }

    /** The shape drawn for a sign: the first upright template the reader reads (the canon one where there is one). */
    static List<List<Pt>> sign(SignType type) {
        return Templates.signs().stream().filter(t -> t.sign() == type && !t.reversed()).findFirst()
                .orElseGet(() -> Templates.SIGNS.stream().filter(t -> t.sign() == type && !t.reversed()).findFirst().orElseThrow())
                .strokes();
    }

    static boolean picture(SignType t) {
        return t == SignType.BIRD || t == SignType.HORSE || t == SignType.DANCING_PUPPET;
    }

    /** A whole glyph: a ring, a centre (or none), and signs evenly round it. */
    Scribe glyph(double radius, double turn, List<List<Pt>> centre, List<SignType> signs) {
        this.radius = radius;
        this.turn = turn;
        ring(radius, 360);
        if (centre != null) symbol(centre, new Pt(0, 0), radius * 0.65 * Math.exp(g(0.6 * hand.proportion())), 0);
        double start = rnd.nextDouble() * 90;
        for (int k = 0; k < signs.size(); k++) {
            SignType t = signs.get(k);
            double pos = Math.toRadians(start + k * 360.0 / signs.size() + g(hand.tilt() * 0.5));
            double at = radius * (0.62 + g(hand.place()));
            double size = radius * (picture(t) ? 0.4 : 0.33) * Math.exp(g(0.6 * hand.proportion()));
            Pt p = new Pt(Math.cos(pos) * at, Math.sin(pos) * at);
            symbol(sign(t), p, size, pos - Math.PI / 2);
            marks.add(new Mark(t, world(p), size));
        }
        return this;
    }

    Pt world(Pt p) {
        return p.rotate(turn);
    }

    /** A ring swept through about {@code sweepDeg} degrees, with the hand's gap or overshoot where its ends meet. */
    Scribe ring(double radius, double sweepDeg) {
        double ecc = Math.abs(g(0.03 + hand.proportion() * 0.15)), eccAt = rnd.nextDouble() * Math.PI;
        double w3 = g(0.01 + hand.wobble() * 0.2), w5 = g(0.006 + hand.wobble() * 0.12);
        double p3 = rnd.nextDouble() * 6, p5 = rnd.nextDouble() * 6;
        double drift = g(0.02 + hand.proportion() * 0.1);
        double a0 = rnd.nextDouble() * Math.PI * 2;
        double end = sweepDeg >= 360
                ? 360 + (rnd.nextDouble() < 0.35 ? -rnd.nextDouble() * hand.gapDeg() : rnd.nextDouble() * hand.overDeg())
                : sweepDeg;
        double sweep = Math.toRadians(end);
        int parts = rnd.nextDouble() < hand.pieces() ? 2 + rnd.nextInt(2) : 1;
        double step = 0.02 / radius;
        for (int k = 0; k < parts; k++) {
            // each piece starts a little before or after where the last one ended
            double from = a0 + sweep * k / parts + (k > 0 ? Math.toRadians(g(4)) : 0);
            double to = a0 + sweep * (k + 1) / parts;
            List<Pt> s = new ArrayList<>();
            for (double a = from; a <= to; a += step * (0.7 + rnd.nextDouble() * 0.6)) {
                double t = (a - a0) / (Math.PI * 2);
                double r = radius * (1 + ecc * Math.cos(2 * (a - eccAt)) + w3 * Math.sin(3 * a + p3) + w5 * Math.sin(5 * a + p5) + drift * t);
                s.add(new Pt(Math.cos(a) * r, Math.sin(a) * r));
            }
            if (s.size() > 1) strokes.add(jitter(s, 0.004));
        }
        return this;
    }

    /** A symbol drawn with the hand's faults; template units are -1..1, {@code size} is its full width. */
    void symbol(List<List<Pt>> template, Pt at, double size, double rot) {
        double unit = size / 2;
        Pt c = at.plus(new Pt(g(0.03 * radius * hand.place() / 0.06), g(0.03 * radius * hand.place() / 0.06)));
        double sx = Math.exp(g(hand.proportion())), sy = Math.exp(g(hand.proportion()));
        double shear = g(hand.proportion() * 0.7);
        double r = rot + Math.toRadians(g(hand.tilt()));
        double wob = hand.wobble(), f1 = 2 + rnd.nextDouble() * 3, f2 = 2 + rnd.nextDouble() * 3, ph1 = rnd.nextDouble() * 6, ph2 = rnd.nextDouble() * 6;
        for (List<Pt> st : template) {
            if (st.size() == 1) {
                Pt d = st.get(0);
                Pt q = c.plus(new Pt((d.x() * sx + d.y() * shear) * unit, d.y() * sy * unit).rotate(r));
                double rr = 0.02 + rnd.nextDouble() * 0.025;
                List<Pt> dot = new ArrayList<>();
                int n = 5 + rnd.nextInt(8);
                for (int i = 0; i <= n; i++) {
                    double a = i * Math.PI * 2 * 1.2 / n;
                    dot.add(world(q.plus(new Pt(Math.cos(a) * rr, Math.sin(a) * rr))));
                }
                strokes.add(jitter(dot, 0.003));
                continue;
            }
            List<Pt> line = ends(resample(st, 0.02));
            List<Pt> out = new ArrayList<>();
            for (int i = 0; i < line.size(); i++) {
                Pt p = line.get(i);
                double t = (double) i / Math.max(1, line.size() - 1);
                double wx = wob * Math.sin(f1 * t * Math.PI * 2 + ph1), wy = wob * Math.sin(f2 * t * Math.PI * 2 + ph2);
                Pt local = new Pt(((p.x() + wx) * sx + (p.y() + wy) * shear) * unit, (p.y() + wy) * sy * unit);
                out.add(world(c.plus(local.rotate(r))));
            }
            out = spaced(out, 0.02);
            if (out.size() > 10 && rnd.nextDouble() < hand.lifts()) {
                // the pen lifts for a moment: a short gap in the line
                int cut = 3 + rnd.nextInt(out.size() - 6);
                int skip = 1 + rnd.nextInt(2);
                strokes.add(jitter(new ArrayList<>(out.subList(0, cut)), 0.003));
                strokes.add(jitter(new ArrayList<>(out.subList(Math.min(out.size() - 2, cut + skip), out.size())), 0.003));
            } else {
                strokes.add(jitter(out, 0.003));
            }
        }
    }

    /** A line's ends run a little past or stop a little short. */
    private List<Pt> ends(List<Pt> line) {
        if (line.size() < 4) return line;
        List<Pt> out = new ArrayList<>(line);
        for (int end = 0; end < 2; end++) {
            double d = g(hand.proportion() * 0.6);
            int n = out.size();
            Pt a = end == 0 ? out.get(0) : out.get(n - 1), b = end == 0 ? out.get(1) : out.get(n - 2);
            if (d > 0) {
                Pt dir = a.minus(b);
                double len = dir.len();
                if (len < 1e-9) continue;
                Pt ext = a.plus(dir.scale(d / len));
                if (end == 0) out.add(0, ext); else out.add(ext);
            } else {
                int drop = (int) Math.min(n / 4, Math.round(-d / 0.02));
                for (int i = 0; i < drop && out.size() > 3; i++) out.remove(end == 0 ? 0 : out.size() - 1);
            }
        }
        return out;
    }

    /** A random scrawl of {@code n} smooth strokes inside a box of half-width {@code half} round {@code at}. */
    void scrawl(Pt at, double half, int n) {
        for (int k = 0; k < n; k++) {
            Pt p = at.plus(new Pt((rnd.nextDouble() * 2 - 1) * half, (rnd.nextDouble() * 2 - 1) * half));
            double head = rnd.nextDouble() * Math.PI * 2, bend = g(0.25);
            double len = half * (0.8 + rnd.nextDouble() * 2.5);
            List<Pt> s = new ArrayList<>();
            s.add(p);
            for (double done = 0; done < len; done += 0.02) {
                head += bend * 0.02 / Math.max(0.05, half) * 3 + g(0.15);
                if (rnd.nextDouble() < 0.03) bend = g(0.5);
                Pt q = p.plus(new Pt(Math.cos(head) * 0.02, Math.sin(head) * 0.02));
                // turn back from the edge of the box
                if (Math.abs(q.x() - at.x()) > half || Math.abs(q.y() - at.y()) > half) {
                    head += Math.PI * 0.6;
                    continue;
                }
                p = q;
                s.add(world(p));
            }
            if (s.size() > 2) strokes.add(jitter(s, 0.003));
        }
    }

    private List<Pt> jitter(List<Pt> s, double sd) {
        List<Pt> out = new ArrayList<>(s.size());
        for (Pt p : s) out.add(new Pt(p.x() + rnd.nextGaussian() * sd, p.y() + rnd.nextGaussian() * sd));
        return out;
    }

    private static List<Pt> resample(List<Pt> s, double step) {
        List<Pt> out = new ArrayList<>();
        out.add(s.get(0));
        for (int i = 1; i < s.size(); i++) {
            Pt a = s.get(i - 1), b = s.get(i);
            int n = Math.max(1, (int) Math.ceil(a.dist(b) / step));
            for (int k = 1; k <= n; k++) out.add(new Pt(a.x() + (b.x() - a.x()) * k / n, a.y() + (b.y() - a.y()) * k / n));
        }
        return out;
    }

    private static List<Pt> spaced(List<Pt> s, double step) {
        List<Pt> out = new ArrayList<>();
        out.add(s.get(0));
        Pt last = s.get(0);
        for (int i = 1; i < s.size(); i++) {
            if (s.get(i).dist(last) >= step || i == s.size() - 1) {
                out.add(s.get(i));
                last = s.get(i);
            }
        }
        return out;
    }
}
