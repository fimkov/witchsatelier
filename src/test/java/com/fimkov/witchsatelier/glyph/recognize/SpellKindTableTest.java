package com.fimkov.witchsatelier.glyph.recognize;

import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellKind;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The combat/utility table names every grimoire spell, and the rule a drawn glyph is judged by agrees with it. */
class SpellKindTableTest {
    @Test
    void everySpellIsClassifiedAndTheRuleAgrees() {
        List<GlyphLibrary.Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        List<String> missing = new ArrayList<>(), disagree = new ArrayList<>();
        StringBuilder table = new StringBuilder();
        for (GlyphLibrary.Recipe r : all) {
            SpellKind.Kind want = SpellKind.TABLE.get(r.name());
            if (want == null) {
                missing.add(r.name());
                continue;
            }
            for (int i = 0; i < 3; i++) {
                GlyphReading g = RobustnessTest.read(r, 9001L + 37L * i + r.name().hashCode(), 0);
                if (!GlyphLibrary.readsAs(r, g)) continue;
                var p = SpellCompiler.compile(g, GlyphFrame.facing(new Vec3(0, 1, 0)), Vec3.ZERO, 1, 1, 1, 0);
                SpellKind.Kind got = SpellKind.of(p);
                if (got != want) disagree.add(r.name() + " table " + want + " rule " + got + " (" + p.summary() + ")");
                break;
            }
            table.append(String.format("%-22s %s%n", r.name(), want));
        }
        for (String name : SpellKind.TABLE.keySet()) if (GlyphLibrary.byName(name) == null) missing.add("unknown " + name);
        System.out.println("SPELL KINDS\n" + table);
        assertTrue(missing.isEmpty(), "not in the table: " + missing);
        assertTrue(disagree.isEmpty(), "the rule and the table disagree: " + disagree);
    }
}
