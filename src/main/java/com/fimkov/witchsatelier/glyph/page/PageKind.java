package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public enum PageKind {
    PAPER(1, 1, 0.9, false, true),
    BOOK(8, 8, 1.0, false, true),

    PALM_QUIRE(16, 64, 0.8, true, true),

    TORN_PAGE(1, 1, 0.8, true, false),

    BOOTS(1, 1, 0.7, false, true),

    ARTIFACT(1, 1, 0.7, false, true),

    GRIMOIRE(10, 16, 1.0, false, false),

    WITCH_GRIMOIRE(16, 16, 1.0, false, true),

    PLATE(1, 1, 0.9, false, true),

    /** A Drawing Sheet laid on a block: drawn on in place, never cast; costs ink as a paper page does. */
    SHEET(1, 1, 0.9, false, true);

    public final int pages;
    public final int maxPages;
    public final double scale;
    public final boolean round;
    public final boolean erasable;

    PageKind(int pages, int maxPages, double scale, boolean round, boolean erasable) {
        this.pages = pages;
        this.maxPages = maxPages;
        this.scale = scale;
        this.round = round;
        this.erasable = erasable;
    }

    public static final float SOLE_GAP = 0.14f;

    /**
     * The outline of a pair of soles on the boots' drawing screen, in page units: each sole is centred at
     * {@code +-centre}, runs from heel to toe over {@code +-reach}, and is {@code width} wide either side of its middle,
     * narrowing to {@code heel} at the heel and pinched by {@code waist} under the arch. Reinforced soles are wider,
     * longer and barely pinched, so a bigger ring fits on them.
     */
    public record Soles(float centre, float reach, float width, float heel, float waist, float guideScale) {
        public static final Soles PLAIN = new Soles(0.5f, 0.98f, 0.47f, 0.40f, 0.2f, 0.82f);
        public static final Soles REINFORCED = new Soles(0.54f, 1.04f, 0.5f, 0.46f, 0.08f, 0.95f);

        public static Soles of(boolean reinforced) {
            return reinforced ? REINFORCED : PLAIN;
        }

        /** Half the width of a sole at height {@code y}; 0 off its ends. */
        public float halfWidth(float y) {
            if (y > reach || y < -reach) return 0;
            double t = (y + reach) / (2 * reach);
            double w = t > 0.8 ? Math.sqrt(Math.max(0, 1 - Math.pow((t - 0.8) / 0.2, 2))) * width : width;
            if (t < 0.18) w = Math.sqrt(Math.max(0, 1 - Math.pow((0.18 - t) / 0.18, 2))) * heel;
            double arch = Math.exp(-Math.pow((t - 0.42) / 0.12, 2));
            w *= 1 - waist * arch;
            if (t >= 0.18 && t < 0.3) w = heel + (w - heel) * (t - 0.18) / 0.12;
            return (float) w;
        }

        /**
         * Where the forefoot ends and the heel begins, in page units: the line under the arch the drawing screen draws.
         * A pair of sylph shoes carries two seals, a big one under the forefoot that holds its witch up on the air and a
         * small one on the heels that drives her through it; a stroke wholly below this line belongs to the heel seal.
         */
        public float heelTop() {
            return -0.55f * reach / PLAIN.reach;
        }

        /** The forefoot seal's middle (its height on the page; across, it sits where the soles meet) and its guide radius. */
        public float toeCentre() {
            return (heelTop() + reach) / 2;
        }

        public float toeRadius() {
            return (reach - heelTop()) / 2 * 0.82f;
        }

        /** The heel seal's middle and its guide radius. */
        public float heelCentre() {
            return (heelTop() - reach) / 2;
        }

        public float heelRadius() {
            return (reach + heelTop()) / 2 * 0.8f;
        }

        /** Whether a stroke (x, y pairs in page units) lies wholly on the heels. */
        public boolean onHeel(float[] pts) {
            if (pts.length < 2) return false;
            float top = heelTop();
            for (int i = 1; i < pts.length; i += 2) if (pts[i] >= top) return false;
            return true;
        }

        /** Whether a point of the page lies on one of the two soles. */
        public boolean contains(float x, float y) {
            float hw = halfWidth(y);
            return hw > 0 && (Math.abs(x + centre) <= hw || Math.abs(x - centre) <= hw);
        }
    }

    public static List<List<Pt>> joinSoles(List<List<Pt>> strokes) {
        List<List<Pt>> out = new ArrayList<>();
        for (var s : strokes) {
            List<Pt> q = new ArrayList<>(s.size());
            for (var p : s) q.add(new Pt(p.x() - Math.signum(p.x()) * Math.min(Math.abs(p.x()), SOLE_GAP), p.y()));
            out.add(q);
        }
        return out;
    }

    public static List<float[]> splitForSoles(float[] pts, float scale) {
        List<float[]> parts = new ArrayList<>();
        List<Float> cur = new ArrayList<>();
        float prevX = 0, prevY = 0;
        for (int i = 0; i + 1 < pts.length; i += 2) {
            float x = pts[i] * scale, y = pts[i + 1] * scale;
            if (i > 0 && Math.signum(x) != Math.signum(prevX) && x != 0 && prevX != 0) {
                float t = prevX / (prevX - x), ym = prevY + (y - prevY) * t;
                cur.add(Math.signum(prevX) * SOLE_GAP); cur.add(ym);
                parts.add(toArray(cur));
                cur = new ArrayList<>();
                cur.add(Math.signum(x) * SOLE_GAP); cur.add(ym);
            }
            cur.add(x + Math.signum(x) * SOLE_GAP); cur.add(y);
            prevX = x; prevY = y;
        }
        if (cur.size() >= 2) parts.add(toArray(cur));
        return parts;
    }

    private static float[] toArray(List<Float> l) {
        float[] f = new float[l.size()];
        for (int i = 0; i < f.length; i++) f[i] = l.get(i);
        return f;
    }

    public boolean readOnly() {
        return this == GRIMOIRE;
    }

    public boolean book() {
        return this == GRIMOIRE || this == WITCH_GRIMOIRE;
    }

    public static PageKind of(ItemStack stack) {
        if (Awakening.dormant(stack)) return ARTIFACT;
        if (stack.is(ModItems.GRIMOIRE.get())) return GRIMOIRE;
        if (stack.is(ModItems.WITCH_GRIMOIRE.get())) return WITCH_GRIMOIRE;
        if (stack.is(Items.PAPER)) return PAPER;
        if (stack.is(ModItems.PALM_QUIRE.get())) return PALM_QUIRE;
        if (stack.is(ModItems.TORN_PAGE.get())) return TORN_PAGE;
        if (stack.is(ModItems.GLYPH_PLATE.get())) return PLATE;
        if (stack.getItem() instanceof ArmorItem a && a.getType() == ArmorItem.Type.BOOTS) return BOOTS;
        return null;
    }
}
