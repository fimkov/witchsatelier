package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Templates.Template;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;

public final class SymbolRecognizer {
    static final double ZERO_SCORE_DISTANCE = 3.0;
    private static final double[] JITTER = {0, Math.toRadians(-12), Math.toRadians(12), Math.toRadians(-24), Math.toRadians(24)};

    public record Match(Template template, Orientation orientation, double distance, double score) {
        public static final Match NONE = new Match(null, Orientation.OUTWARD, Double.POSITIVE_INFINITY, 0);
    }

    private SymbolRecognizer() {}

    private static final ThreadLocal<Map<Object, Object>> CACHE = new ThreadLocal<>();

    private record Key(char kind, List<List<Pt>> strokes, double angle) {}

    static <T> T cached(Supplier<T> work) {
        if (CACHE.get() != null) return work.get();
        CACHE.set(new HashMap<>());
        try {
            return work.get();
        } finally {
            CACHE.remove();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T memo(char kind, List<List<Pt>> strokes, double angle, Supplier<T> compute) {
        Map<Object, Object> m = CACHE.get();
        if (m == null) return compute.get();
        Key k = new Key(kind, strokes, angle);
        Object v = m.get(k);
        if (v == null) {
            v = compute.get();
            m.put(new Key(kind, copy(strokes), angle), v);
        }
        return (T) v;
    }

    private static List<List<Pt>> copy(List<List<Pt>> strokes) {
        List<List<Pt>> out = new ArrayList<>(strokes.size());
        for (List<Pt> s : strokes) out.add(List.copyOf(s));
        return out;
    }

    public static Match classifyCenter(List<List<Pt>> strokes) {
        return memo(IN_CORE.get() ? 'k' : 'c', strokes, 0, () -> classifyCenterNow(strokes));
    }

    /** Set while a framed core is read: an Apple is drawn alone in a plain ring, never inside a frame. */
    static final ThreadLocal<Boolean> IN_CORE = ThreadLocal.withInitial(() -> false);

    private static Match classifyCenterNow(List<List<Pt>> strokes) {
        Pt[][] jittered = turns(PointCloud.normalize(strokes))[0];
        Match[] per = perTemplate(centre(), (t, bound) -> matchTurned(jittered, t, Orientation.OUTWARD, bound));
        if (!Templates.handSigils().isEmpty() && !latticeLike(strokes)) {
            List<Template> c = centre();
            for (int i = 0; i < per.length; i++) if (Templates.handSigils().contains(c.get(i))) per[i] = Match.NONE;
        }
        Match best = Match.NONE;
        if (IN_CORE.get() && Templates.readingVersion() >= 2) {
            for (int i = 0; i < per.length; i++)
                if (per[i].template() != null && per[i].template().sigil() == Sigil.APPLE) per[i] = new Match(per[i].template(), per[i].orientation(), Double.POSITIVE_INFINITY, 0);
        }
        for (Match m : per) best = better(best, m);
        if (Templates.readingVersion() >= 2) best = dotsDecide(strokes, per, refine(strokes, per, best));
        if (Templates.readingVersion() >= 3) best = dotless(strokes, per, best);
        if (Templates.readingVersion() >= 2) best = boxOrRays(strokes, faintPicture(per, loopless(strokes, per, best)));
        return squareOrDiamond(strokes, per, best);
    }

    /**
     * From version 2: the canon Repetition is a circle with a wave through it. Drawn large in a ring's middle, its circle
     * closes; a middle with no closed loop in it is no Repetition and gives way to the closest other symbol. (Small
     * Repetitions in a band are left alone: a quick small circle often does not close.)
     */
    private static Match loopless(List<List<Pt>> strokes, Match[] per, Match best) {
        if (best.template() == null || best.template().sign() != SignType.REPETITION || hasLoop(strokes)) return best;
        Match alt = Match.NONE;
        for (Match m : per) if (m != null && m.template() != null && m.template().sign() != SignType.REPETITION) alt = better(alt, m);
        return alt.template() != null ? alt : best;
    }

    /**
     * From version 2: a picture (a puppet, a horse) in the middle must be drawn as surely as one in the ring; a faint
     * one gives way to the closest symbol that is not a picture.
     */
    private static Match faintPicture(Match[] per, Match best) {
        if (best.template() == null || !GlyphAnalyzer.PICTURES.contains(best.template().sign()) || best.score() >= GlyphAnalyzer.PICTURE_SCORE) return best;
        Match alt = Match.NONE;
        for (Match m : per) if (m != null && m.template() != null && !GlyphAnalyzer.PICTURES.contains(m.template().sign())) alt = better(alt, m);
        return alt.template() != null ? alt : best;
    }

    /**
     * From version 2: Vision is only straight rays, a Window is a box round a cross. When a Vision has a closed loop
     * drawn in it and the Window is a close second, it is a Window. An Earth drawn with no dots and a box in it (a
     * Window read upside down) gives way the same, with a little more room.
     */
    private static Match boxOrRays(List<List<Pt>> strokes, Match best) {
        if (best.template() == null) return best;
        double room;
        if (best.template().sign() == SignType.VISION) room = 0.15;
        else if (best.template().sigil() == Sigil.EARTH && dots(strokes) == 0) room = 0.2;
        else return best;
        if (!hasLoop(strokes)) return best;
        Match window = exactCentre(strokes, t -> t.sign() == SignType.WINDOW);
        return window.template() != null && window.score() >= best.score() - room ? window : best;
    }

    /** Whether some stroke closes on itself: its ends come near and it walls in an area (a ray drawn out and back does not). */
    static boolean hasLoop(List<List<Pt>> strokes) {
        double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
        for (List<Pt> st : strokes) for (Pt p : st) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y()); }
        double size = Math.max(maxX - minX, maxY - minY);
        if (!(size > 0)) return false;
        for (List<Pt> st : strokes) {
            if (st.size() < 4) continue;
            double len = PointCloud.pathLength(st), area = 0;
            for (int i = 0; i < st.size(); i++) {
                Pt a = st.get(i), b = st.get((i + 1) % st.size());
                area += a.x() * b.y() - b.x() * a.y();
            }
            if (len > size * 1.2 && st.get(0).dist(st.get(st.size() - 1)) < size * 0.35 && Math.abs(area) / 2 > size * size * 0.1) return true;
        }
        return false;
    }

    /**
     * From version 2: Earth and Aeriforms carry dots that Fire and Wind lack, and a glyph read from any side can make
     * an Earth drawn upside down look like Fire. When dots are drawn and the dotted symbol is a close second, it wins.
     */
    private static Match dotsDecide(List<List<Pt>> strokes, Match[] per, Match best) {
        if (best.template() == null || best.template().sigil() == null) return best;
        Sigil dotted = switch (best.template().sigil()) {
            case FIRE -> Sigil.EARTH;
            case WIND -> Sigil.AERIFORMS;
            default -> null;
        };
        if (dotted == null || dots(strokes) < 2) return best;
        Match alt = Match.NONE;
        for (Match m : per) if (m != null && m.template() != null && m.template().sigil() == dotted) alt = better(alt, m);
        return alt.template() != null && alt.distance() <= best.distance() * 1.35 ? alt : best;
    }

    /**
     * From version 3: the other way round. Aeriforms is Wind with arrow fans and four dots; a hurried Wind's side ticks
     * fan out enough to look like Aeriforms, but it has no dots. An Aeriforms read with at most one dot-like mark
     * ({@link #blobs}), with Wind a close second, is the Wind.
     */
    private static Match dotless(List<List<Pt>> strokes, Match[] per, Match best) {
        if (best.template() == null || best.template().sigil() != Sigil.AERIFORMS || blobs(strokes) >= 2) return best;
        Match alt = Match.NONE;
        for (Match m : per) if (m != null && m.template() != null && m.template().sigil() == Sigil.WIND) alt = better(alt, m);
        return alt.template() != null && alt.distance() <= best.distance() * 1.35 ? alt : best;
    }

    /**
     * Marks drawn as dots, counted by their shape rather than only their size: a tap, or a small mark that curls round on
     * itself (its ends close together for its length). A short straight piece, a tick or a line broken by a lifted pen,
     * is no dot however small; a dot drawn a little large on a small symbol still is.
     */
    static int blobs(List<List<Pt>> strokes) {
        double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
        for (List<Pt> st : strokes) for (Pt p : st) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y()); }
        double size = Math.max(maxX - minX, maxY - minY);
        if (!(size > 0)) return 0;
        int n = 0;
        for (List<Pt> st : strokes) {
            if (st.isEmpty()) continue;
            double a = Double.POSITIVE_INFINITY, b = a, c = -a, d = -a;
            for (Pt p : st) { a = Math.min(a, p.x()); c = Math.max(c, p.x()); b = Math.min(b, p.y()); d = Math.max(d, p.y()); }
            double extent = Math.max(c - a, d - b);
            if (extent > size * 0.2 || !apart(st, strokes, size * 0.02)) continue;
            double path = PointCloud.pathLength(st), chord = st.get(0).dist(st.get(st.size() - 1));
            if (extent <= size * 0.04 || chord <= 0.2 * path) n++;
        }
        return n;
    }

    /** Small separate marks (dots, or tiny loops drawn for dots) among a symbol's strokes. */
    static int dots(List<List<Pt>> strokes) {
        double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
        for (List<Pt> st : strokes) for (Pt p : st) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y()); }
        double size = Math.max(maxX - minX, maxY - minY);
        if (!(size > 0)) return 0;
        int n = 0;
        for (List<Pt> st : strokes) {
            if (st.isEmpty()) continue;
            double a = Double.POSITIVE_INFINITY, b = a, c = -a, d = -a;
            for (Pt p : st) { a = Math.min(a, p.x()); c = Math.max(c, p.x()); b = Math.min(b, p.y()); d = Math.max(d, p.y()); }
            // the canon Wind's side ticks are a seventh of it: not dots; nor is a piece of a line cut where two soles meet
            if (Math.max(c - a, d - b) <= size * 0.1 && apart(st, strokes, size * 0.04)) n++;
        }
        return n;
    }

    /** Whether no point of {@code st} comes within {@code gap} of another stroke: a dot stands apart. */
    private static boolean apart(List<Pt> st, List<List<Pt>> strokes, double gap) {
        for (List<Pt> o : strokes) {
            if (o == st) continue;
            for (Pt p : st) for (Pt q : o) if (p.dist(q) < gap) return false;
        }
        return true;
    }

    /** How many of the coarse ranking's best symbols the fine look compares. */
    private static final int FINE_CANDIDATES = 3;
    private static final double[] FINE_JITTER = {0, Math.toRadians(-12), Math.toRadians(12)};
    private static final Map<Template, Pt[]> FINE_CLOUDS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * From version 2: the 48-point look blurs small marks (drops, dots, spiral ends), so the best few symbols it finds
     * are compared again at twice the detail, and the closest there wins. Only a handful of templates, so it stays cheap.
     */
    private static Match refine(List<List<Pt>> strokes, Match[] per, Match coarse) {
        if (coarse.template() == null) return coarse;
        List<Match> ranked = new ArrayList<>();
        for (Match m : per) if (m != null && m.template() != null && Double.isFinite(m.distance())) ranked.add(m);
        ranked.sort(Comparator.comparingDouble(Match::distance));
        List<Match> pick = new ArrayList<>();
        java.util.Set<Object> classes = new java.util.HashSet<>();
        for (Match m : ranked) {
            Object cls = m.template().sigil() != null ? m.template().sigil() : m.template().sign();
            if (classes.add(cls)) pick.add(m);
            if (pick.size() == FINE_CANDIDATES) break;
        }
        if (pick.size() < 2 || pick.get(1).distance() > coarse.distance() * 1.3) return coarse;
        Pt[] fine = PointCloud.normalizeFine(strokes);
        Match best = null, winner = coarse;
        for (Match m : pick) {
            Object cls = m.template().sigil() != null ? m.template().sigil() : m.template().sign();
            // every template of that symbol (canon and old), at the fine detail
            for (Template t : centre()) {
                Object tc = t.sigil() != null ? t.sigil() : t.sign();
                if (!tc.equals(cls)) continue;
                Pt[] tf = FINE_CLOUDS.computeIfAbsent(t, x -> PointCloud.normalizeFine(x.strokes()));
                double d = Double.POSITIVE_INFINITY;
                for (double j : FINE_JITTER) d = Math.min(d, PointCloud.distance(PointCloud.rotate(fine, j), tf, d));
                d *= (double) PointCloud.N / PointCloud.FINE;
                if (best == null || d < best.distance()) {
                    best = new Match(t, Orientation.OUTWARD, d, 0);
                    winner = m;
                }
            }
        }
        // the fine look only picks between the candidates; the score stays the coarse one, on the scale every threshold uses
        return winner;
    }

    /**
     * Whether a mark is a lattice: lines crossing one another in many places apart (a Crystal drawn as a grid), not
     * rays meeting at one point (Vision) nor a shape with a line or two across it.
     */
    static boolean latticeLike(List<List<Pt>> strokes) {
        List<Pt[]> segs = new ArrayList<>();
        double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
        for (List<Pt> s : strokes) for (Pt p : s) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y()); }
        double size = Math.max(maxX - minX, maxY - minY);
        // a grid's lines run two ways at right angles; a triangle's or a star's do not
        if (!(size > 0) || lineAlignment(strokes) < 0.55) return false;
        for (int k = 0; k < strokes.size(); k++) {
            List<Pt> s = strokes.get(k);
            for (int i = 1; i < s.size(); i++) segs.add(new Pt[]{s.get(i - 1), s.get(i), new Pt(k, i)});
        }
        List<Pt> cross = new ArrayList<>();
        for (int a = 0; a < segs.size(); a++) {
            for (int b = a + 1; b < segs.size(); b++) {
                Pt[] p = segs.get(a), q = segs.get(b);
                // neighbours along one stroke touch at their ends: that is no crossing
                if (p[2].x() == q[2].x() && Math.abs(p[2].y() - q[2].y()) <= 2) continue;
                Pt x = intersect(p[0], p[1], q[0], q[1]);
                if (x == null) continue;
                boolean known = false;
                for (Pt c : cross) if (c.dist(x) < 0.12 * size) { known = true; break; }
                if (!known) cross.add(x);
                if (cross.size() >= 6) return true;
            }
        }
        // a quick hand stops a line where it meets another rather than drawing through: an end on another stroke's
        // ink is a meeting too
        double touch = 0.05 * size;
        for (int k = 0; k < strokes.size(); k++) {
            List<Pt> s = strokes.get(k);
            if (s.isEmpty()) continue;
            for (Pt end : new Pt[]{s.get(0), s.get(s.size() - 1)}) {
                boolean meets = false;
                for (int j = 0; j < strokes.size() && !meets; j++) {
                    if (j == k) continue;
                    for (Pt q : strokes.get(j)) if (q.dist(end) < touch) { meets = true; break; }
                }
                if (!meets) continue;
                boolean known = false;
                for (Pt c : cross) if (c.dist(end) < 0.12 * size) { known = true; break; }
                if (!known) cross.add(end);
                if (cross.size() >= 6) return true;
            }
        }
        return false;
    }

    private static Pt intersect(Pt a, Pt b, Pt c, Pt d) {
        double r1 = b.x() - a.x(), r2 = b.y() - a.y(), s1 = d.x() - c.x(), s2 = d.y() - c.y();
        double den = r1 * s2 - r2 * s1;
        if (Math.abs(den) < 1e-12) return null;
        double t = ((c.x() - a.x()) * s2 - (c.y() - a.y()) * s1) / den, u = ((c.x() - a.x()) * r2 - (c.y() - a.y()) * r1) / den;
        if (t < 0 || t > 1 || u < 0 || u > 1) return null;
        return new Pt(a.x() + t * r1, a.y() + t * r2);
    }

    private static Match squareOrDiamond(List<List<Pt>> strokes, Match[] per, Match best) {
        if (best.template() == null) return best;
        boolean light = best.template().sigil() == Sigil.LIGHT;
        boolean window = best.template().sign() == SignType.WINDOW;
        if (!light && !window) return best;
        Match other = exactCentre(strokes, t -> light ? t.sign() == SignType.WINDOW : t.sigil() == Sigil.LIGHT);

        if (other.template() == null || other.score() < 0.2) return best;
        int shape = boxShape(strokes);
        if (shape == 0 || (shape < 0) == window) return best;
        return other;
    }

    static int boxShape(List<List<Pt>> strokes) {
        double a = lineAlignment(strokes);
        return a > 0.65 ? -1 : a < 0.45 ? 1 : 0;
    }

    static double lineAlignment(List<List<Pt>> strokes) {
        double minX = Double.POSITIVE_INFINITY, minY = minX, maxX = -minX, maxY = -minX;
        for (List<Pt> s : strokes) for (Pt p : s) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y()); }
        double size = Math.max(maxX - minX, maxY - minY);
        if (!(size > 0)) return 0.5;

        double step = 0.1 * size, sx = 0, sy = 0, len = 0;
        for (List<Pt> s : strokes) {
            if (s.isEmpty()) continue;
            Pt from = s.get(0);
            for (int i = 1; i < s.size(); i++) {
                Pt p = s.get(i);
                double d = p.dist(from);
                if (d < step && i < s.size() - 1) continue;
                if (d > 1e-9) {
                    double ang = 4 * Math.atan2(p.y() - from.y(), p.x() - from.x());
                    sx += d * Math.cos(ang); sy += d * Math.sin(ang); len += d;
                }
                from = p;
            }
        }
        return len > 0 ? Math.hypot(sx, sy) / len : 0.5;
    }

    public static Match classifySign(List<List<Pt>> strokes, double outwardAngle) {
        return memo('s', strokes, outwardAngle, () -> classifySignNow(strokes, outwardAngle));
    }

    private static Match classifySignNow(List<List<Pt>> strokes, double outwardAngle) {
        Match best = Match.NONE;
        for (Match m : signMatches(strokes, outwardAngle)) best = better(best, m);
        return best;
    }

    private static Match[] signMatches(List<List<Pt>> strokes, double outwardAngle) {
        Pt[][][] turns = turns(PointCloud.normalize(turn(strokes, Math.PI / 2 - outwardAngle)));
        return perTemplate(Templates.signs(), (t, bound) -> {
            Match best = Match.NONE;
            for (int o = 0; o < ORIENT.length; o++) best = better(best, matchTurned(turns[o], t, ORIENT[o], Math.min(best.distance(), bound)));
            return best;
        });
    }

    /** The templates a ring's centre may hold, per template version (built once each). */
    private static final Map<Integer, List<Template>> CENTRE = new java.util.concurrent.ConcurrentHashMap<>();

    private static List<Template> centre() {
        return CENTRE.computeIfAbsent(Templates.readingVersion(), v -> centreTemplates());
    }

    private static List<Template> centreTemplates() {
        List<Template> out = new ArrayList<>(Templates.sigils());
        out.addAll(Templates.handSigils());
        for (Template t : Templates.signs()) if (t.sign().centerCapable) out.add(t);
        return List.copyOf(out);
    }

    private static Match[] perTemplate(List<Template> templates, BiFunction<Template, Double, Match> match) {
        Match[] out = new Match[templates.size()];
        AtomicLong best = new AtomicLong(Double.doubleToLongBits(Double.POSITIVE_INFINITY));
        IntStream.range(0, out.length).parallel().forEach(i -> {
            Match m = match.apply(templates.get(i), Double.longBitsToDouble(best.get()) + FAR);
            out[i] = m;
            best.accumulateAndGet(Double.doubleToLongBits(m.distance()),
                    (a, b) -> Double.longBitsToDouble(b) < Double.longBitsToDouble(a) ? b : a);
        });
        double min = Double.POSITIVE_INFINITY;
        for (Match m : out) min = Math.min(min, m.distance());
        for (int i = 0; i < out.length; i++) {
            if (out[i].distance() > min + FAR) out[i] = new Match(out[i].template(), out[i].orientation(), Double.POSITIVE_INFINITY, 0);
        }
        return out;
    }

    public static Match exactSign(List<List<Pt>> strokes, double outwardAngle, SignType type) {
        Pt[][][] turns = turns(PointCloud.normalize(turn(strokes, Math.PI / 2 - outwardAngle)));
        Match best = Match.NONE;
        for (Template t : Templates.signs()) {
            if (t.sign() != type) continue;
            for (int o = 0; o < ORIENT.length; o++) best = better(best, matchTurned(turns[o], t, ORIENT[o], Double.POSITIVE_INFINITY));
        }
        return best;
    }

    private static Match exactCentre(List<List<Pt>> strokes, java.util.function.Predicate<Template> which) {
        Pt[][] jittered = turns(PointCloud.normalize(strokes))[0];
        Match best = Match.NONE;
        for (Template t : centre()) if (which.test(t)) best = better(best, matchTurned(jittered, t, Orientation.OUTWARD, Double.POSITIVE_INFINITY));
        return best;
    }

    public static List<Match> rankSign(List<List<Pt>> strokes, double outwardAngle) {
        return memo('r', strokes, outwardAngle, () -> rankSignNow(strokes, outwardAngle));
    }

    private static List<Match> rankSignNow(List<List<Pt>> strokes, double outwardAngle) {
        Map<SignType, Match> per = new EnumMap<>(SignType.class);
        for (Match m : signMatches(strokes, outwardAngle)) per.merge(m.template().sign(), m, (a, b) -> a.distance() <= b.distance() ? a : b);
        List<Match> out = new ArrayList<>(per.values());
        out.sort(Comparator.comparingDouble(Match::distance));
        if (Templates.readingVersion() >= 2) boxedRegion(strokes, out);
        return out;
    }

    /**
     * From version 2: a Region is a stem under a closed box, a Dispersion a stem over an open bowl. A hurried box can
     * score as the bowl; when a closed loop is drawn and the Region is a close second, it is the Region.
     */
    private static void boxedRegion(List<List<Pt>> strokes, List<Match> rank) {
        if (rank.size() < 2 || rank.get(0).template().sign() != SignType.DISPERSION || !hasLoop(strokes)) return;
        for (int i = 1; i < rank.size(); i++) {
            Match m = rank.get(i);
            if (m.template().sign() != SignType.REGION) continue;
            if (m.score() >= rank.get(0).score() - 0.15 && m.score() >= GlyphAnalyzer.MIN_SCORE) rank.add(0, rank.remove(i));
            return;
        }
    }

    public static List<Match> rankCenter(List<List<Pt>> strokes) {
        Pt[] cloud = PointCloud.normalize(strokes);
        List<Match> out = new ArrayList<>();
        for (Template t : Templates.sigils()) out.add(matchJittered(cloud, 0, t, Orientation.OUTWARD));
        if (latticeLike(strokes)) for (Template t : Templates.handSigils()) out.add(matchJittered(cloud, 0, t, Orientation.OUTWARD));
        for (Template t : Templates.signs()) if (t.sign().centerCapable) out.add(matchJittered(cloud, 0, t, Orientation.OUTWARD));
        out.sort(Comparator.comparingDouble(Match::distance));
        return out;
    }

    static List<List<Pt>> turn(List<List<Pt>> strokes, double angle) {
        if (Math.abs(angle) < 1e-9) return strokes;
        List<List<Pt>> out = new ArrayList<>(strokes.size());
        for (List<Pt> s : strokes) {
            List<Pt> q = new ArrayList<>(s.size());
            for (Pt p : s) q.add(p.rotate(angle));
            out.add(q);
        }
        return out;
    }

    private static final double FAR = 0.6;
    private static final Orientation[] ORIENT = {Orientation.OUTWARD, Orientation.INWARD, Orientation.CCW, Orientation.CW};
    private static final double[] ORIENT_TURN = {0, Math.PI, -Math.PI / 2, Math.PI / 2};

    private static Pt[][][] turns(Pt[] cloud) {
        Pt[][][] out = new Pt[ORIENT.length][JITTER.length][];
        for (int o = 0; o < ORIENT.length; o++) for (int j = 0; j < JITTER.length; j++) out[o][j] = PointCloud.rotate(cloud, ORIENT_TURN[o] + JITTER[j]);
        return out;
    }

    private static Match matchTurned(Pt[][] jittered, Template t, Orientation o, double bound) {
        double best = bound;
        for (Pt[] c : jittered) best = PointCloud.distance(c, t.cloud(), best);
        double score = Math.max(0, 1 - best / ZERO_SCORE_DISTANCE);
        return new Match(t, o, best, score);
    }

    private static Match matchJittered(Pt[] cloud, double rotation, Template t, Orientation o) {
        double best = Double.POSITIVE_INFINITY;
        for (double j : JITTER) {
            best = PointCloud.distance(PointCloud.rotate(cloud, rotation + j), t.cloud(), best);
        }
        double score = Math.max(0, 1 - best / ZERO_SCORE_DISTANCE);
        return new Match(t, o, best, score);
    }

    private static Match better(Match a, Match b) {
        if (b.distance() < a.distance() - 1e-6) {
            if (a.template() == b.template() && a.orientation() == Orientation.OUTWARD && b.distance() > a.distance() - 0.05) return a;
            return b;
        }
        return a;
    }
}
