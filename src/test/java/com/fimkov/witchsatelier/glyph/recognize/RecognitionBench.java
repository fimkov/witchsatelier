package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * The recognition benchmark: not a test, a measurement, run only when asked for.
 * <ul>
 * <li>{@code ./gradlew test --tests '*RecognitionBench*' -Pbench=OUT.txt}: every sigil, centre sign and sign type drawn
 * by a {@link Scribe} at three levels of care, scored per class with a confusion table, and negative cases (scrawls,
 * unfinished rings) for false readings.</li>
 * <li>{@code -Pcorpus=DIR[:DIR...] -PcorpusOut=OUT.tsv [-PcorpusVersion=N] [-PcorpusForce=N]}: reads every drawing txt in
 * the folders the way the game picks a glyph (the largest ring, the strokes in it) and writes one line per glyph found.
 * A drawing is read under the version in its {@code #version} line, else corpusVersion; corpusForce reads all under one.
 * The drawings themselves stay out of the repository: delta-work/todo/wa-190/tools/glyph_corpus.py extracts them from
 * a world's witchsatelier_glyphs.dat, without authors or places.</li>
 * </ul>
 */
class RecognitionBench {
    static final double INK = 1.0 / 16;
    static final int SAMPLES = Integer.getInteger("witchsatelier.bench.samples", 24);
    static final int NEGATIVES = Integer.getInteger("witchsatelier.bench.negatives", 60);
    /** Signs a sigil's samples carry when they carry any: the common ones. */
    static final List<SignType> COMMON = List.of(SignType.COLUMN, SignType.LEVITATION, SignType.DISPERSION, SignType.BOLT,
            SignType.CRUSH, SignType.PULL, SignType.RAIN, SignType.RADIAL);
    static final List<Sigil> SIGILS = List.of(Sigil.FIRE, Sigil.WATER, Sigil.EARTH, Sigil.WIND, Sigil.LIGHT, Sigil.WIND_UNDERFOOT,
            Sigil.AERIFORMS, Sigil.CRYSTAL);

    /** One glyph scored. */
    record Score(boolean closed, boolean centreOk, String centreRead, int marks, int marksOk, int extras, boolean exact) {}

    static final class Tally {
        int n, closed, centreOk, marks, marksOk, extras, exact;

        void add(Score s) {
            n++;
            if (s.closed()) closed++;
            if (s.centreOk()) centreOk++;
            marks += s.marks();
            marksOk += s.marksOk();
            extras += s.extras();
            if (s.exact()) exact++;
        }
    }

    static double logUniform(Random rnd, double lo, double hi) {
        return Math.exp(Math.log(lo) + rnd.nextDouble() * (Math.log(hi) - Math.log(lo)));
    }

    /** Reads a scribe's glyph as the game would: upright on a wall (even seeds) or from any side on a floor (odd). */
    static GlyphReading read(Scribe s, boolean floor) {
        if (!floor) return GlyphAnalyzer.analyze(s.strokes, INK, Math.PI / 2);
        double up = s.turn + Math.PI / 2 + s.g(0.35);
        s.up = up;
        return GlyphAnalyzer.analyzeFromAnySide(s.strokes, INK, up);
    }

    static Scribe draw(long seed, Scribe.Hand hand, List<List<Pt>> centre, List<SignType> signs) {
        Scribe s = new Scribe(seed, hand);
        boolean floor = (seed & 1) == 1;
        double radius = 1.2 * logUniform(s.rnd, 0.5, 2.0);
        double turn = floor ? s.rnd.nextDouble() * Math.PI * 2 : Math.toRadians(s.g(hand.tilt()));
        return s.glyph(radius, turn, centre, signs);
    }

    static final String DUMP = System.getProperty("witchsatelier.bench.dump");

    /** With {@code -PbenchDump=DIR}, a glyph read wrong is written there as a drawing, to look at. */
    static void dump(String name, Scribe s, GlyphReading r, boolean floor) {
        if (DUMP == null) return;
        StringBuilder sb = new StringBuilder("#ink " + INK + "\n#up " + String.format(Locale.ROOT, "%.1f", Math.toDegrees(s.up)) + "\n#flat " + (floor ? 1 : 0) + "\n# read as: " + r.describe() + "\n");
        for (List<Pt> st : s.strokes) {
            for (int i = 0; i < st.size(); i++) sb.append(i > 0 ? " " : "").append(String.format(Locale.ROOT, "%.4f %.4f", st.get(i).x(), st.get(i).y()));
            sb.append('\n');
        }
        try {
            Files.createDirectories(Path.of(DUMP));
            Files.writeString(Path.of(DUMP, name + ".txt"), sb.toString());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static Score score(Scribe s, GlyphReading r, Sigil sigil, SignType centre, Map<String, Integer> confusion) {
        boolean closed = r.closed();
        String got = r.sigil() != null ? r.sigil().name() : r.centerSign() != null ? r.centerSign().name() : "none";
        if (!closed) got = "open";
        String want = sigil != null ? sigil.name() : centre != null ? centre.name() : "none";
        boolean centreOk = closed && r.core() == null && want.equals(got);
        List<GlyphReading.ReadSign> left = new ArrayList<>(closed ? r.signs() : List.of());
        int ok = 0;
        for (Scribe.Mark m : s.marks) {
            GlyphReading.ReadSign best = null;
            for (GlyphReading.ReadSign rs : left) {
                if (rs.centroid().dist(m.at()) > 0.6 * m.size()) continue;
                if (best == null || rs.centroid().dist(m.at()) < best.centroid().dist(m.at())) best = rs;
            }
            String read = !closed ? "open" : best == null ? "missed" : best.type().name();
            if (best != null) left.remove(best);
            if (m.type().name().equals(read)) ok++;
            else if (confusion != null) confusion.merge(m.type().name() + " -> " + read, 1, Integer::sum);
        }
        int extras = left.size() + (closed ? r.unknown() : 0) + (closed ? r.sides().size() : 0);
        boolean exact = centreOk && ok == s.marks.size() && extras == 0;
        return new Score(closed, centreOk, got, s.marks.size(), ok, extras, exact);
    }

    @Test
    void benchmark() throws IOException {
        String out = System.getProperty("witchsatelier.bench");
        if (out == null) return;
        StringBuilder rep = new StringBuilder();
        long t0 = System.currentTimeMillis();
        Map<String, Tally> overall = new LinkedHashMap<>();
        Map<String, Map<String, Tally>> perClass = new TreeMap<>();
        Map<String, Integer> centreConfusion = new TreeMap<>(), signConfusion = new TreeMap<>();

        for (Scribe.Hand hand : Scribe.HANDS) {
            Tally all = overall.computeIfAbsent(hand.name(), k -> new Tally());
            // sigils, bare or with four common signs
            for (Sigil sg : SIGILS) {
                for (int i = 0; i < SAMPLES; i++) {
                    long seed = 1_000_003L * sg.ordinal() + 7919L * i + hand.name().hashCode();
                    Random pick = new Random(seed ^ 0x5DEECE66DL);
                    SignType common = COMMON.get(pick.nextInt(COMMON.size()));
                    List<SignType> signs = i % 2 == 0 ? List.of() : List.of(common, common, common, common);
                    Scribe s = draw(seed, hand, Scribe.sigil(sg), signs);
                    GlyphReading r = read(s, (seed & 1) == 1);
                    Score sc = score(s, r, sg, null, null);
                    if (!sc.exact()) dump(hand.name() + "_sigil_" + sg + "_" + i, s, r, (seed & 1) == 1);
                    if (!sc.centreOk() && sc.closed()) centreConfusion.merge(hand.name() + " " + sg + " -> " + sc.centreRead(), 1, Integer::sum);
                    perClass.computeIfAbsent("sigil " + sg, k -> new LinkedHashMap<>()).computeIfAbsent(hand.name(), k -> new Tally()).add(sc);
                    all.add(sc);
                }
            }
            // centre signs, bare or with four Columns
            for (SignType ct : SignType.values()) {
                if (!ct.centerCapable) continue;
                for (int i = 0; i < SAMPLES; i++) {
                    long seed = 2_000_003L * ct.ordinal() + 7919L * i + hand.name().hashCode();
                    List<SignType> signs = i % 2 == 0 ? List.of() : List.of(SignType.COLUMN, SignType.COLUMN, SignType.COLUMN, SignType.COLUMN);
                    Scribe s = draw(seed, hand, Scribe.sign(ct), signs);
                    GlyphReading r = read(s, (seed & 1) == 1);
                    Score sc = score(s, r, null, ct, null);
                    if (!sc.exact()) dump(hand.name() + "_centre_" + ct + "_" + i, s, r, (seed & 1) == 1);
                    if (!sc.centreOk() && sc.closed()) centreConfusion.merge(hand.name() + " " + ct + " -> " + sc.centreRead(), 1, Integer::sum);
                    perClass.computeIfAbsent("centre " + ct, k -> new LinkedHashMap<>()).computeIfAbsent(hand.name(), k -> new Tally()).add(sc);
                    all.add(sc);
                }
            }
            // sign types round a sigil: four alike, or two alike between two of another kind
            for (SignType st : SignType.values()) {
                if (st == SignType.FLOAT) continue; // the canon Float is drawn only, never read
                for (int i = 0; i < SAMPLES; i++) {
                    long seed = 3_000_003L * st.ordinal() + 7919L * i + hand.name().hashCode();
                    Random pick = new Random(seed ^ 0x5DEECE66DL);
                    Sigil sg = SIGILS.get(pick.nextInt(SIGILS.size()));
                    List<SignType> signs;
                    if (Scribe.picture(st)) signs = List.of(st, st);
                    else if (i % 2 == 0) signs = List.of(st, st, st, st);
                    else {
                        SignType other;
                        do other = COMMON.get(pick.nextInt(COMMON.size())); while (other == st);
                        signs = List.of(st, other, st, other);
                    }
                    Scribe s = draw(seed, hand, Scribe.sigil(sg), signs);
                    GlyphReading r = read(s, (seed & 1) == 1);
                    Map<String, Integer> conf = new TreeMap<>();
                    Score sc = score(s, r, sg, null, conf);
                    if (!sc.exact()) dump(hand.name() + "_sign_" + st + "_" + i, s, r, (seed & 1) == 1);
                    // only this class's marks count for the class
                    int mine = 0, mineOk = 0;
                    for (Scribe.Mark m : s.marks) if (m.type() == st) mine++;
                    int wrong = 0;
                    for (var e : conf.entrySet()) if (e.getKey().startsWith(st.name() + " -> ")) wrong += e.getValue();
                    mineOk = mine - wrong;
                    for (var e : conf.entrySet()) signConfusion.merge(hand.name() + " " + e.getKey(), e.getValue(), Integer::sum);
                    Score classScore = new Score(sc.closed(), sc.centreOk(), sc.centreRead(), mine, mineOk, sc.extras(), sc.exact());
                    perClass.computeIfAbsent("sign " + st, k -> new LinkedHashMap<>()).computeIfAbsent(hand.name(), k -> new Tally()).add(classScore);
                    all.add(sc);
                }
            }
        }

        rep.append(String.format(Locale.ROOT, "# recognition benchmark, %d samples per class and hand, %d negatives per kind and hand%n%n", SAMPLES, NEGATIVES));
        rep.append("## overall (every positive glyph)\n");
        rep.append(String.format(Locale.ROOT, "%-10s %7s %7s %7s %7s %9s%n", "hand", "closed", "centre", "signs", "exact", "extras/g"));
        for (var e : overall.entrySet()) {
            Tally t = e.getValue();
            rep.append(String.format(Locale.ROOT, "%-10s %7.3f %7.3f %7.3f %7.3f %9.3f%n", e.getKey(), t.closed / (double) t.n,
                    t.centreOk / (double) t.n, t.marks == 0 ? 1 : t.marksOk / (double) t.marks, t.exact / (double) t.n, t.extras / (double) t.n));
        }
        rep.append("\n## per class: centre classes score the centre, sign classes the marks of that kind\n");
        rep.append(String.format(Locale.ROOT, "%-24s %9s %9s %9s%n", "class", "careful", "ordinary", "sloppy"));
        for (var e : perClass.entrySet()) {
            rep.append(String.format(Locale.ROOT, "%-24s", e.getKey()));
            for (Scribe.Hand h : Scribe.HANDS) {
                Tally t = e.getValue().get(h.name());
                double v = e.getKey().startsWith("sign ") ? (t.marks == 0 ? 1 : t.marksOk / (double) t.marks) : t.centreOk / (double) t.n;
                rep.append(String.format(Locale.ROOT, " %9.3f", v));
            }
            rep.append('\n');
        }
        rep.append("\n## centre confusions (closed rings only)\n");
        centreConfusion.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> rep.append(String.format(Locale.ROOT, "%4d  %s%n", e.getValue(), e.getKey())));
        rep.append("\n## sign confusions (drawn -> read; missed = no sign read there, open = ring not closed)\n");
        signConfusion.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(80)
                .forEach(e -> rep.append(String.format(Locale.ROOT, "%4d  %s%n", e.getValue(), e.getKey())));

        rep.append("\n## negatives (false readings; lower is better)\n");
        rep.append(String.format(Locale.ROOT, "%-10s %12s %14s %14s %16s %12s %12s%n", "hand", "scrawl-sigil", "scrawl-signs/g", "scrawl-sign-g", "sign-g/closed", "unfinished", "ringless"));
        for (Scribe.Hand hand : Scribe.HANDS) {
            int sigilFp = 0, signFp = 0, signFpGlyphs = 0, signClosed = 0, openFp = 0, ringlessFp = 0;
            for (int i = 0; i < NEGATIVES; i++) {
                long seed = 9_000_011L * i + hand.name().hashCode();
                // a scrawl where the sigil goes
                Scribe a = new Scribe(seed, hand);
                a.radius = 1.2 * logUniform(a.rnd, 0.5, 2.0);
                a.ring(a.radius, 360);
                a.scrawl(new Pt(0, 0), 0.3 * a.radius, 1 + a.rnd.nextInt(3));
                GlyphReading ra = read(a, (seed & 1) == 1);
                if (ra.closed() && (ra.sigil() != null || ra.centerSign() != null)) { sigilFp++; dump(hand.name() + "_neg_scrawlsigil_" + i, a, ra, (seed & 1) == 1); }
                // a real sigil with scrawls where the signs go
                Scribe b = new Scribe(seed + 1, hand);
                b.glyph(1.2 * logUniform(b.rnd, 0.5, 2.0), 0, Scribe.sigil(SIGILS.get(i % SIGILS.size())), List.of());
                double start = b.rnd.nextDouble() * 90;
                for (int k = 0; k < 4; k++) {
                    double pos = Math.toRadians(start + 90 * k);
                    b.scrawl(new Pt(Math.cos(pos) * 0.62 * b.radius, Math.sin(pos) * 0.62 * b.radius), 0.14 * b.radius, 1 + b.rnd.nextInt(2));
                }
                GlyphReading rb = read(b, ((seed + 1) & 1) == 1);
                if (rb.closed()) {
                    signClosed++;
                    signFp += rb.signs().size();
                    if (!rb.signs().isEmpty()) { signFpGlyphs++; dump(hand.name() + "_neg_scrawlsigns_" + i, b, rb, ((seed + 1) & 1) == 1); }
                }
                // an unfinished ring, with a proper glyph inside
                Scribe c = new Scribe(seed + 2, hand);
                c.radius = 1.2 * logUniform(c.rnd, 0.5, 2.0);
                c.ring(c.radius, 150 + c.rnd.nextDouble() * 185);
                c.symbol(Scribe.sigil(SIGILS.get(i % SIGILS.size())), new Pt(0, 0), c.radius * 0.65, 0);
                for (int k = 0; k < 4; k++) {
                    double pos = Math.toRadians(45 + 90 * k);
                    c.symbol(Scribe.sign(SignType.COLUMN), new Pt(Math.cos(pos) * 0.62 * c.radius, Math.sin(pos) * 0.62 * c.radius), 0.33 * c.radius, pos - Math.PI / 2);
                }
                if (read(c, ((seed + 2) & 1) == 1).closed()) openFp++;
                // scrawls with no ring at all
                Scribe d = new Scribe(seed + 3, hand);
                d.radius = 1.2 * logUniform(d.rnd, 0.5, 2.0);
                d.scrawl(new Pt(0, 0), d.radius, 4 + d.rnd.nextInt(5));
                if (read(d, ((seed + 3) & 1) == 1).closed()) ringlessFp++;
            }
            rep.append(String.format(Locale.ROOT, "%-10s %12.3f %14.3f %14.3f %16.3f %12.3f %12.3f%n", hand.name(), sigilFp / (double) NEGATIVES,
                    signFp / (double) NEGATIVES, signFpGlyphs / (double) NEGATIVES, signFpGlyphs / (double) Math.max(1, signClosed), openFp / (double) NEGATIVES, ringlessFp / (double) NEGATIVES));
        }
        rep.append(String.format(Locale.ROOT, "%n(%d s)%n", (System.currentTimeMillis() - t0) / 1000));
        Files.writeString(Path.of(out), rep.toString());
        System.out.println(rep);
    }

    /** A drawing file: its strokes and the header lines that tell how it was read. */
    record DrawingFile(Path path, List<List<Pt>> strokes, double ink, double up, boolean flat, int version, String readAs) {}

    static DrawingFile load(Path f, int defaultVersion) throws IOException {
        List<List<Pt>> strokes = new ArrayList<>();
        double ink = INK, up = Math.PI / 2;
        Boolean flat = null;
        int version = defaultVersion;
        String readAs = "";
        for (String line : Files.readAllLines(f)) {
            if (line.isBlank()) continue;
            if (line.startsWith("#ink ")) { ink = Double.parseDouble(line.substring(5).trim()); continue; }
            if (line.startsWith("#up ")) { up = Math.toRadians(Double.parseDouble(line.substring(4).trim())); continue; }
            if (line.startsWith("#flat ")) { flat = line.substring(6).trim().equals("1"); continue; }
            if (line.startsWith("#version ")) { version = Integer.parseInt(line.substring(9).trim()); continue; }
            if (line.startsWith("# read as: ")) { readAs = line.substring(11).trim(); continue; }
            if (line.startsWith("#")) continue;
            String[] t = line.trim().split(" ");
            List<Pt> s = new ArrayList<>();
            for (int i = 0; i + 1 < t.length; i += 2) s.add(new Pt(Double.parseDouble(t[i]), Double.parseDouble(t[i + 1])));
            strokes.add(s);
        }
        // a dump made in game has no #flat: a floor's up follows the player's look, a wall's is straight up
        if (flat == null) flat = Math.abs(up - Math.PI / 2) > 1e-3;
        return new DrawingFile(f, strokes, ink, up, flat, version, readAs);
    }

    /** The glyphs in a drawing as the game finds them: each ring not inside a larger one, with the strokes in it. */
    static List<GlyphReading> readLikeTheGame(DrawingFile d) {
        return Templates.readingAs(d.version(), () -> {
            List<RingFinder.Ring> rings = RingFinder.find(d.strokes(), d.ink());
            List<GlyphReading> out = new ArrayList<>();
            for (RingFinder.Ring ring : rings) {
                boolean inner = false;
                for (RingFinder.Ring o : rings) {
                    if (o != ring && o.radius() > ring.radius() && o.center().dist(ring.center()) + ring.radius() <= o.radius() * 1.05) inner = true;
                }
                if (inner) continue;
                List<List<Pt>> sub = new ArrayList<>();
                for (int i = 0; i < d.strokes().size(); i++) {
                    List<Pt> s = d.strokes().get(i);
                    if (s.isEmpty()) continue;
                    if (ring.strokes().contains(i) || PointCloud.centroid(s).dist(ring.center()) < ring.radius() * 1.02) sub.add(s);
                }
                out.add(d.flat() ? GlyphAnalyzer.analyzeFromAnySide(sub, d.ink(), d.up()) : GlyphAnalyzer.analyze(sub, d.ink(), d.up()));
            }
            return out;
        });
    }

    static String category(GlyphReading r) {
        if (r.ring() == null) return "noring";
        if (!r.closed()) return "open";
        boolean centre = r.sigil() != null || r.centerSign() != null;
        if (!centre && r.signs().isEmpty() && r.unknown() == 0) return "empty";
        if (!centre) return "nothing";
        return r.unknown() > 0 ? "unknown-marks" : "read";
    }

    @Test
    void corpus() throws IOException {
        String dirs = System.getProperty("witchsatelier.corpus");
        if (dirs == null) return;
        String out = System.getProperty("witchsatelier.corpusOut", "corpus.tsv");
        int version = Integer.getInteger("witchsatelier.corpusVersion", Templates.CURRENT);
        // with corpusForce every drawing is read under that version, as if drawn anew with it
        Integer force = Integer.getInteger("witchsatelier.corpusForce");
        StringBuilder tsv = new StringBuilder("file\tglyph\tcategory\tcx\tcy\tr\tcentre\tsigns\tunknown\tsides\tread_as\treading\n");
        Map<String, Integer> counts = new TreeMap<>();
        for (String dir : dirs.split(":")) {
            List<Path> files;
            try (var s = Files.list(Path.of(dir))) {
                files = s.filter(p -> p.toString().endsWith(".txt")).sorted(Comparator.comparing(Path::toString)).toList();
            }
            for (Path f : files) {
                DrawingFile d = load(f, version);
                if (force != null) d = new DrawingFile(d.path(), d.strokes(), d.ink(), d.up(), d.flat(), force, d.readAs());
                List<GlyphReading> rs = readLikeTheGame(d);
                if (rs.isEmpty()) {
                    counts.merge("noring", 1, Integer::sum);
                    tsv.append(f.getFileName()).append("\t0\tnoring\t\t\t\t\t\t\t\t").append(d.readAs()).append("\t").append(d.strokes().size()).append(" strokes\n");
                    continue;
                }
                for (int k = 0; k < rs.size(); k++) {
                    GlyphReading r = rs.get(k);
                    String cat = category(r);
                    counts.merge(cat, 1, Integer::sum);
                    String centre = r.sigil() != null ? r.sigil().name() : r.centerSign() != null ? r.centerSign().name() : "-";
                    StringBuilder signs = new StringBuilder();
                    for (GlyphReading.ReadSign s : r.signs()) signs.append(signs.isEmpty() ? "" : ",").append(s.type()).append(s.inverted() ? "~" : "");
                    tsv.append(String.format(Locale.ROOT, "%s\t%d\t%s\t%.3f\t%.3f\t%.3f\t%s\t%s\t%d\t%s\t%s\t%s%n", f.getFileName(), k, cat,
                            r.ring().center().x(), r.ring().center().y(), r.ring().radius(), centre, signs, r.unknown(), r.sides(), d.readAs(), r.describe()));
                }
            }
        }
        Files.writeString(Path.of(out), tsv.toString());
        System.out.println("corpus: " + counts);
    }
}
