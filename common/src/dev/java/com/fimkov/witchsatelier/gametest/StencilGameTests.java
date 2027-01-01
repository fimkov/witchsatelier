package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.SlotTrace;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.StencilItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Stencils: cut at a stonecutter, and a pen in a shaking hand led along their slots writes the very sign that is cut out. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class StencilGameTests {
    private static final double SIZE = 0.35;

    @GameTest(template = "empty")
    public static void stonecutterCutsEveryStencil(GameTestHelper h) {
        var level = h.getLevel();
        ItemStack c = new ItemStack(Items.COPPER_INGOT);
        ItemStack blank = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 2, List.of(c, c, c, c)), level)
                .map(r -> r.value().getResultItem(level.registryAccess())).orElse(ItemStack.EMPTY);
        h.assertTrue(blank.is(ModItems.STENCIL_BLANK.get()) && blank.getCount() == 4, "four copper ingots give " + blank);
        Set<Object> cut = new HashSet<>();
        for (var r : level.getRecipeManager().getRecipesFor(RecipeType.STONECUTTING, new SingleRecipeInput(blank), level))
            cut.add(r.value().getResultItem(level.registryAccess()).getItem());
        for (var s : ModItems.STENCILS) h.assertTrue(cut.contains(s.get()), "no way to cut " + s.get());
        h.assertTrue(cut.size() == ModItems.STENCILS.size(), cut.size() + " cuts for " + ModItems.STENCILS.size() + " stencils");
        h.succeed();
    }

    /** The hand goes along each slot, off it by up to {@code shake} of the stencil's size, and lifts between two slots or not. */
    private static List<List<Pt>> drawn(StencilItem s, double shake, boolean lifts, long seed) {
        Random rnd = new Random(seed);
        List<List<Pt>> slots = new ArrayList<>();
        for (List<Pt> l : s.slots()) slots.add(l.stream().map(p -> p.scale(SIZE)).toList());
        SlotTrace trace = new SlotTrace(slots, SIZE);
        List<List<Pt>> ink = new ArrayList<>();
        List<Pt> line = new ArrayList<>();
        Runnable lift = () -> {
            if (!line.isEmpty()) ink.add(List.copyOf(line));
            line.clear();
        };
        SlotTrace.Ink out = new SlotTrace.Ink() {
            public void point(Pt p) { line.add(p); }
            public void lift() { lift.run(); }
        };
        // (a steady hand needs to go over it once, one that shakes may have to look for what it missed)
        for (int go = 0; go < (lifts && shake < 0.01 ? 1 : 3) && !trace.done(); go++) for (List<Pt> l : slots) {
            double ox = 0, oy = 0;
            for (Pt p : l) {
                ox = ox * 0.6 + (rnd.nextDouble() - 0.5) * 0.8 * shake * SIZE;
                oy = oy * 0.6 + (rnd.nextDouble() - 0.5) * 0.8 * shake * SIZE;
                trace.move(new Pt(p.x() + ox, p.y() + oy), out);
            }
            if (lifts) {
                trace.up(out);
                lift.run();
            }
        }
        lift.run();
        if (!trace.done()) throw new net.minecraft.gametest.framework.GameTestAssertException(s + ": only " + trace.covered() + " of the slots filled, shake " + shake);
        return ink;
    }

    private static double off(List<List<Pt>> slots, Pt p) {
        double best = 9;
        for (List<Pt> l : slots) for (int i = 0; i < l.size(); i++) {
            Pt a = l.get(Math.max(0, i - 1)).scale(SIZE), b = l.get(i).scale(SIZE);
            double dx = b.x() - a.x(), dy = b.y() - a.y(), q = dx * dx + dy * dy, t = q < 1e-12 ? 0 : Math.max(0, Math.min(1, ((p.x() - a.x()) * dx + (p.y() - a.y()) * dy) / q));
            best = Math.min(best, Math.hypot(p.x() - a.x() - dx * t, p.y() - a.y() - dy * t));
        }
        return best;
    }

    @GameTest(template = "empty")
    public static void shakingHandFillsTheSlotsAndNothingElse(GameTestHelper h) {
        for (var r : ModItems.STENCILS) for (double shake : new double[]{0, 0.06, 0.14}) for (boolean lifts : new boolean[]{true, false}) {
            StencilItem s = r.get();
            double ink = 0, slot = 0;
            for (List<Pt> l : drawn(s, shake, lifts, 11)) for (int i = 0; i < l.size(); i++) {
                h.assertTrue(off(s.slots(), l.get(i)) < SIZE * 0.02, s + ": ink beside the slot by " + off(s.slots(), l.get(i)));
                if (i > 0) {
                    h.assertTrue(l.get(i).dist(l.get(i - 1)) < SIZE * 0.08, s + ": the line cuts across the copper");
                    ink += l.get(i).dist(l.get(i - 1));
                }
            }
            for (List<Pt> l : s.slots()) for (int i = 1; i < l.size(); i++) slot += l.get(i).dist(l.get(i - 1)) * SIZE;
            h.assertTrue(ink < slot * (shake == 0 ? 1.35 : 3), s + ": " + ink / slot + " times the ink, shake " + shake);
        }
        h.succeed();
    }

    /** With a ring by hand round it, each sigil done with its stencil is read as itself. */
    @GameTest(template = "empty")
    public static void stencilledSigilsAreRead(GameTestHelper h) {
        StringBuilder wrong = new StringBuilder();
        for (var r : ModItems.STENCILS) {
            StencilItem s = r.get();
            if (s.sigil == null) continue;
            var plain = GlyphAnalyzer.analyze(ringed(s.slots().stream().map(l -> l.stream().map(p -> p.scale(SIZE)).toList()).toList()), 0.0625);
            if (plain.sigil() != s.sigil) wrong.append(" (").append(s.shape()).append(" itself as ").append(plain.sigil()).append(')');
            for (long seed = 1; seed <= 4; seed++) {
                var got = GlyphAnalyzer.analyze(ringed(drawn(s, 0.12, seed % 2 == 0, seed)), 0.0625, Math.PI / 2);
                if (got.sigil() != s.sigil) wrong.append(' ').append(s.shape()).append(" as ").append(got.sigil());
            }
        }
        h.assertTrue(wrong.isEmpty(), "sigils not read:" + wrong);
        h.succeed();
    }

    /** Four times the sign round a sigil of fire, each with its foot to the middle as the stencil turns it: that sign, not reversed. */
    @GameTest(template = "empty")
    public static void stencilledSignsAreRead(GameTestHelper h) {
        StringBuilder wrong = new StringBuilder();
        for (var r : ModItems.STENCILS) {
            StencilItem s = r.get();
            if (s.sign == null) continue;
            List<List<Pt>> all = new ArrayList<>(drawn(ModItems.STENCILS.get(0).get(), 0.1, true, 5));
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 2 * k;
                for (List<Pt> l : drawn(s, 0.1, k % 2 == 0, 20 + k)) all.add(l.stream().map(p -> p.rotate(a - Math.PI / 2).plus(new Pt(Math.cos(a) * 0.95, Math.sin(a) * 0.95))).toList());
            }
            var got = GlyphAnalyzer.analyze(ringed(all), 0.0625, Math.PI / 2);
            long right = got.signs().stream().filter(x -> x.type() == s.sign).count();
            // (these two are much the same upside down, and are read either way)
            boolean even = s.sign == SignType.DANCING_PUPPET || s.sign == SignType.BILLOWING;
            if (!even && got.signs().stream().anyMatch(x -> x.type() == s.sign && x.inverted())) wrong.append(" (").append(s.shape()).append(" turned round)");
            if (right != 4) wrong.append(' ').append(s.shape()).append(' ').append(right).append(got.signs().stream().map(x -> x.type().name()).toList());
        }
        h.assertTrue(wrong.isEmpty(), "signs not read:" + wrong);
        h.succeed();
    }

    private static List<List<Pt>> ringed(List<List<Pt>> ink) {
        List<List<Pt>> all = new ArrayList<>(ink);
        List<Pt> ring = new ArrayList<>();
        for (int i = 0; i <= 160; i++) {
            double a = Math.PI * 2 * i / 160, r = 1.5 + 0.02 * Math.sin(a * 3);
            ring.add(new Pt(Math.cos(a) * r, Math.sin(a) * r));
        }
        all.add(ring);
        return all;
    }
}
