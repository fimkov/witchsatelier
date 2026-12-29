package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Tracing;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.PlayLevelSoundEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** What a closed ring tells about marks it could not read, and the guide's coverage. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class UnreadInkGameTests {
    private UnreadInkGameTests() {}

    /** A tangle that is no sign, about {@code at}. */
    static double[] scribble(Pt at, double size, long seed) {
        Random r = new Random(seed);
        List<double[]> knots = new ArrayList<>();
        for (int i = 0; i < 13; i++) knots.add(new double[]{at.x() + (r.nextDouble() - 0.5) * size, at.y() + (r.nextDouble() - 0.5) * size});
        List<Double> out = new ArrayList<>();
        for (int i = 1; i < knots.size(); i++) for (int k = 0; k < 8; k++) {
            out.add(knots.get(i - 1)[0] + (knots.get(i)[0] - knots.get(i - 1)[0]) * k / 8);
            out.add(knots.get(i - 1)[1] + (knots.get(i)[1] - knots.get(i - 1)[1]) * k / 8);
        }
        return out.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static List<List<Pt>> points(List<double[]> strokes) {
        List<List<Pt>> out = new ArrayList<>();
        for (double[] s : strokes) {
            List<Pt> p = new ArrayList<>();
            for (int i = 0; i + 1 < s.length; i += 2) p.add(new Pt(s[i], s[i + 1]));
            out.add(p);
        }
        return out;
    }

    /** A seed whose tangle the reading makes nothing of, beside those strokes. */
    private static double[] unreadable(GameTestHelper h, List<double[]> glyph, Pt at, double size) {
        for (long seed = 1; seed < 60; seed++) {
            double[] s = scribble(at, size, seed);
            List<double[]> all = new ArrayList<>(glyph);
            all.add(s);
            GlyphReading r = GlyphAnalyzer.analyze(points(all), GlyphService.INK_WIDTH);
            if (r.unknown() == 1 && r.unread().equals(List.of(all.size() - 1))) return s;
        }
        h.fail("no tangle goes unread");
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void theReadingTellsWhichStrokesItCouldNotRead(GameTestHelper h) {
        Pt c = new Pt(0.5, 0.5);
        var clean = new GlyphSketch(c, 1.4).ring(0, 362).sigil(Sigil.LIGHT, 0.8).signs(SignType.COLUMN, 3, Orientation.OUTWARD, 0.4, 90).strokes;
        GlyphReading r = GlyphAnalyzer.analyze(points(clean), GlyphService.INK_WIDTH);
        if (r.unknown() != 0 || !r.unread().isEmpty()) h.fail("a clean glyph has no unread strokes: " + r.describe());
        var base = new GlyphSketch(c, 1.4).ring(0, 362).sigil(Sigil.LIGHT, 0.8).strokes;
        double[] s = unreadable(h, base, new Pt(c.x() + 0.95, c.y()), 0.5);
        List<double[]> all = new ArrayList<>(base);
        all.add(s);
        r = GlyphAnalyzer.analyze(points(all), GlyphService.INK_WIDTH);
        if (r.sigil() != Sigil.LIGHT) h.fail("the sigil should still read beside the tangle: " + r.describe());
        h.succeed();
    }

    private static final List<Consumer<PlayLevelSoundEvent.AtPosition>> EARS = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean LISTENS = new AtomicBoolean();

    /** Draws on the floor and hands the hisses heard at the glyph over: their volume and pitch. */
    private static void drawn(GameTestHelper h, List<double[]> strokes, Consumer<List<float[]>> then) {
        var level = h.getLevel();
        BlockPos abs = h.absolutePos(new BlockPos(5, 0, 5));
        SurfacePlane plane = SurfacePlane.of(abs, Direction.UP);
        Vec3 mid = Vec3.atCenterOf(abs);
        List<float[]> heard = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> ear = e -> {
            if (e.getLevel() == level && e.getSound() != null && e.getSound().value() == SoundEvents.CANDLE_EXTINGUISH && e.getPosition().distanceTo(mid) < 4)
                heard.add(new float[]{e.getNewVolume(), e.getNewPitch()});
        };
        if (LISTENS.compareAndSet(false, true)) Events.on(PlayLevelSoundEvent.AtPosition.class, e -> EARS.forEach(l -> l.accept(e)));
        EARS.add(ear);
        GlyphService.inscribe(level, plane, strokes, null);
        // the reading is done off the server thread: wait for its sound, or long enough to know there is none
        check(h, 40, heard, () -> {
            EARS.remove(ear);
            then.accept(heard);
        });
    }

    private static void check(GameTestHelper h, int left, List<float[]> heard, Runnable then) {
        h.runAfterDelay(1, () -> {
            // these ticks run as fast as they can, so while a reading is still under way they do not count; and what is
            // heard first may come before the reading that lights the glyph
            boolean reading = GlyphService.readsPending();
            if (reading || heard.isEmpty() && left > 0) check(h, reading ? left : left - 1, heard, then);
            else h.runAfterDelay(2, then);
        });
    }

    private static Pt middle(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos abs = h.absolutePos(new BlockPos(5, 0, 5));
        return SurfacePlane.of(abs, Direction.UP).toUV(Vec3.atCenterOf(abs).add(0, 0.5, 0));
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void aWorkingGlyphKeepsItsUnreadMarksInMind(GameTestHelper h) {
        Pt c = middle(h);
        var strokes = new GlyphSketch(c, 1.4).ring(0, 362).sigil(Sigil.LIGHT, 0.8).strokes;
        strokes.add(0, unreadable(h, strokes, new Pt(c.x() + 0.95, c.y()), 0.5));
        List<ActiveSpell> spells = new ArrayList<>();
        drawn(h, strokes, heard -> {
            if (spells.size() != 1) h.fail("the glyph should work in spite of the tangle, spells " + spells.size());
            else if (spells.get(0).unread.size() != 1) h.fail("one stroke went unread, kept " + spells.get(0).unread);
            if (heard.stream().noneMatch(s -> s[0] == 0.5f)) h.fail("the unread mark should hiss softly");
            h.succeed();
        });
        // looked at as soon as it is lit: so untidy a glyph may misfire on its first turn, by the game's own rule
        GlyphService.activeSpells(h.getLevel()).stream().filter(s -> s.program.origin().distanceTo(h.absoluteVec(new Vec3(5.5, 1, 5.5))) < 4).forEach(spells::add);
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void aSmallGlyphPuffs(GameTestHelper h) {
        Pt c = middle(h);
        drawn(h, new GlyphSketch(c, 0.33).sigil(Sigil.LIGHT, 0.3).ring(0, 364).strokes, heard -> {
            if (heard.isEmpty() || heard.stream().anyMatch(s -> s[1] != 1.3f)) h.fail("a ring too small should give its small puff, heard " + heard.size());
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2000)
    public static void aRoundPartOfALargerDrawingDoesNotPuff(GameTestHelper h) {
        Pt c = middle(h);
        // the outer ring still open, a small closed round with ink in it inside
        var strokes = new GlyphSketch(c, 1.4).ring(40, 330).strokes;
        strokes.addAll(new GlyphSketch(c, 0.33).sigil(Sigil.LIGHT, 0.3).ring(0, 364).strokes);
        strokes.addAll(new GlyphSketch(new Pt(c.x() + 0.6, c.y()), 0.1).ring(0, 200).strokes);
        drawn(h, strokes, heard -> {
            if (!heard.isEmpty()) h.fail("a round part of a glyph still being drawn should stay silent");
            h.succeed();
        });
    }

    /** The guide's warm parts are found by the copy's own measure: ink near a point of it covers it, ink further off does not. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void coverageFollowsTheInk(GameTestHelper h) {
        double r = 2, reach = Tracing.reach(r);
        List<Pt> ring = points(new GlyphSketch(new Pt(0, 0), r).ring(0, 360).strokes).get(0);
        List<Pt> guide = Tracing.along(ring);
        for (int i = 1; i < guide.size(); i++) if (guide.get(i).dist(guide.get(i - 1)) > 0.0501) h.fail("the guide should be tested every step");
        for (double off : new double[]{0, reach * 0.8, reach * 1.5}) {
            List<Pt> half = points(new GlyphSketch(new Pt(0, 0), r + off).ring(0, 180).strokes).get(0);
            int covered = 0;
            for (Pt g : guide) {
                boolean on = false;
                for (int i = 1; i < half.size() && !on; i++) on = Tracing.covers(half.get(i - 1), half.get(i), g, reach);
                if (on) covered++;
            }
            double share = (double) covered / guide.size();
            if (off > reach ? share > 0.02 : Math.abs(share - 0.5) > 0.04) h.fail("half a ring " + off + " off covers " + share);
        }
        h.succeed();
    }
}
