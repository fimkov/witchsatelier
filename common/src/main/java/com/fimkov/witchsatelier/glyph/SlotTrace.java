package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.glyph.recognize.Pt;

import java.util.ArrayList;
import java.util.List;

/**
 * A pen led along the slots of a stencil that is pressed down: wherever the hand wavers, the ink lies in the slot next to it.
 * The pen keeps to the slot it is in and runs on along it without cutting corners; ink already laid by this line is not gone
 * over again when the hand trembles back. Far from every slot it touches only copper, and leaves nothing.
 */
public final class SlotTrace {
    /** What comes of a move of the hand: points of ink in their order, and where the line is broken off. */
    public interface Ink {
        void point(Pt p);
        void lift();
    }

    private record Slot(double[] x, double[] y, double step, boolean closed, boolean[] inked) {
        int n() { return x.length; }
        double length() { return (n() - 1) * step; }

        Pt at(double s) {
            if (n() == 1) return new Pt(x[0], y[0]);
            double f = s / step;
            if (closed) f = ((f % (n() - 1)) + n() - 1) % (n() - 1);
            int i = Math.max(0, Math.min(n() - 2, (int) Math.floor(f)));
            double k = Math.max(0, Math.min(1, f - i));
            return new Pt(x[i] + (x[i + 1] - x[i]) * k, y[i] + (y[i + 1] - y[i]) * k);
        }

        /** The place along the slot nearest to the hand, looked for from {@code from} to {@code to}. */
        double nearest(Pt hand, double from, double to) {
            if (n() == 1) return 0;
            if (!closed) {
                from = Math.max(0, from);
                to = Math.min(length(), to);
            }
            double best = from, far = at(from).dist(hand), d = at(to).dist(hand);
            if (d < far) {
                far = d;
                best = to;
            }
            for (double s = from; s < to; s += step / 2) {
                d = at(s).dist(hand);
                if (d < far) {
                    far = d;
                    best = s;
                }
            }
            return best;
        }

        void ink(double s) {
            if (n() == 1) {
                inked[0] = true;
                return;
            }
            for (int i = (int) Math.floor(s / step + 0.01); i <= (int) Math.ceil(s / step - 0.01); i++) {
                int k = closed ? Math.floorMod(i, n() - 1) : Math.max(0, Math.min(n() - 1, i));
                inked[k] = true;
                if (closed && k == 0) inked[n() - 1] = true;
            }
        }
    }

    private final List<Slot> slots = new ArrayList<>();
    private final double size, reach, step;
    private Slot in;
    /** Along the slot: where this line began, how far it has come (to either side), and which way it runs (0 until it moves). */
    private double start, end;
    private int way;
    private Pt last;

    /** @param lines the slots where they lie on the surface; {@code size} is the stencil's half-width there */
    public SlotTrace(List<List<Pt>> lines, double size) {
        this.size = size;
        this.reach = size * 0.3;
        this.step = size / 28;
        for (List<Pt> l : lines) {
            double length = 0;
            for (int i = 1; i < l.size(); i++) length += l.get(i).dist(l.get(i - 1));
            if (length < step) {
                slots.add(new Slot(new double[]{l.get(0).x()}, new double[]{l.get(0).y()}, step, false, new boolean[1]));
                continue;
            }
            int n = (int) Math.max(2, Math.ceil(length / step) + 1);
            double each = length / (n - 1), gone = 0;
            double[] x = new double[n], y = new double[n];
            int at = 1;
            for (int i = 0; i < n; i++) {
                double want = Math.min(length, i * each);
                while (at < l.size() - 1 && gone + l.get(at).dist(l.get(at - 1)) < want) gone += l.get(at).dist(l.get(at++ - 1));
                Pt a = l.get(at - 1), b = l.get(at);
                double d = a.dist(b), k = d < 1e-9 ? 0 : Math.max(0, Math.min(1, (want - gone) / d));
                x[i] = a.x() + (b.x() - a.x()) * k;
                y[i] = a.y() + (b.y() - a.y()) * k;
            }
            slots.add(new Slot(x, y, each, l.get(0).dist(l.get(l.size() - 1)) < size * 0.06 && length > size * 0.3, new boolean[n]));
        }
    }

    /** The pen comes off the surface; what little it missed of its slot is filled first. */
    public void up(Ink ink) {
        finish(ink);
        in = null;
        last = null;
    }

    /** Whether ink lies along every slot. */
    public boolean done() {
        for (Slot s : slots) {
            int bare = 0;
            for (boolean b : s.inked) if (!b) bare++;
            if (bare > 0 && (s.n() < 3 || bare * s.step > Math.max(size * 0.05, s.length() * 0.03))) return false;
        }
        return true;
    }

    /** Which samples of each slot have ink, for the tests and films. */
    public String debugMap() {
        StringBuilder b = new StringBuilder();
        for (Slot s : slots) {
            b.append(' ');
            for (boolean i : s.inked) b.append(i ? '#' : '.');
        }
        return b.toString();
    }

    /** The share of the slots with ink in them. */
    public double covered() {
        int all = 0, inked = 0;
        for (Slot s : slots) {
            all += s.n();
            for (boolean b : s.inked) if (b) inked++;
        }
        return all == 0 ? 1 : inked / (double) all;
    }

    /** The hand comes to {@code hand} with the pen down. */
    public void move(Pt hand, Ink ink) {
        double went = last == null ? 0 : last.dist(hand);
        last = hand;
        Slot was = in;
        if (in != null) {
            double now = way < 0 ? start - end : start + end, look = Math.max(size * 0.16, went * 1.6);
            double to = in.nearest(hand, now - look, now + look), off = in.at(to).dist(hand);
            // it has left this slot: too far off it, or come right over to another
            boolean left = off > reach;
            boolean out = full(in) || !in.closed && way != 0 && (way > 0 ? to > in.length() - step : to < step);
            if (!left && off > (out ? size * 0.03 : reach * 0.4)) {
                // (from the end of a slot the pen goes over more readily, to one that is still bare)
                Slot other = nearestSlot(hand);
                left = other != null && other != in && other.at(other.nearest(hand, 0, other.length())).dist(hand) < off * (out && !full(other) ? 0.75 : 0.35);
                if (left && out) run(to, ink);
            }
            if (!left) {
                run(to, ink);
                return;
            }
            finish(ink);
            ink.lift();
            in = null;
        }
        Slot s = nearestSlot(hand);
        if (s == null) return;
        double at = s.nearest(hand, 0, s.length());
        if (s.at(at).dist(hand) > reach) return;
        if (s == was) {
            // it set off the wrong way from a sharp point, and comes round by the other side: the line goes on from there
            double off = at - start;
            if (s.closed && Math.abs(off) > s.length() / 2) off -= Math.signum(off) * s.length();
            if (off * way < 0 && Math.abs(off) < size * 0.9) {
                int turned = -way;
                begin(s, start, ink);
                way = turned;
                run(start + off, ink);
                return;
            }
        }
        begin(s, toEnd(s, at, 0.22), ink);
    }

    private void begin(Slot s, double at, Ink ink) {
        in = s;
        start = at;
        end = 0;
        way = 0;
        s.ink(at);
        ink.point(s.at(at));
    }

    /** Close to an end of the slot is at its end: nobody has to feel for the last hair of it. */
    private double toEnd(Slot s, double at, double share) {
        if (s.closed) return at;
        double near = Math.min(size * share, s.length() * 0.45);
        return at < near ? 0 : at > s.length() - near ? s.length() : at;
    }

    /** The pen leaves a slot it has mostly filled: the short stretches it missed are filled too. */
    private void finish(Ink ink) {
        if (in == null) return;
        int n = in.n(), bare = 0;
        for (boolean b : in.inked) if (!b) bare++;
        if (bare == 0 || bare > n * 0.5 && in.length() > size * 0.35) return;
        for (int i = 0; i < n; i++) {
            if (in.inked[i]) continue;
            int from = i;
            while (i < n && !in.inked[i]) i++;
            if ((i - from) * in.step > size * 0.5) continue;
            ink.lift();
            for (int k = Math.max(0, from - 1); k <= Math.min(n - 1, i); k++) {
                in.inked[k] = true;
                ink.point(new Pt(in.x[k], in.y[k]));
            }
        }
    }

    private void run(double to, Ink ink) {
        to = toEnd(in, to, 0.07);
        double off = to - start;
        if (way == 0) {
            if (Math.abs(off) < step) return;
            way = off > 0 ? 1 : -1;
        } else if (off * way < -size * 0.08) {
            // back past where this line began: a new one goes on from there the other way
            Slot s = in;
            double from = start;
            ink.lift();
            begin(s, from, ink);
            way = off > 0 ? 1 : -1;
        }
        double want = off * way, full = in.closed ? in.length() : Double.MAX_VALUE;
        // (a round slot is closed when the pen is nearly back where it began)
        want = in.closed && want > full - Math.min(size * 0.22, full * 0.15) ? full : want;
        while (end < want - 1e-9) {
            end = Math.min(want, end + in.step);
            in.ink(start + end * way);
            ink.point(in.at(start + end * way));
        }
    }

    private Slot nearestSlot(Pt hand) {
        Slot best = null;
        double far = Double.MAX_VALUE;
        for (Slot s : slots) {
            double d = s.at(s.nearest(hand, 0, s.length())).dist(hand);
            // one with no ink in it yet is taken before one that is done
            if (full(s)) d = d * 1.5 + size * 0.05;
            if (d < far) {
                far = d;
                best = s;
            }
        }
        return best;
    }

    private static boolean full(Slot s) {
        for (boolean b : s.inked) if (!b) return false;
        return true;
    }
}
