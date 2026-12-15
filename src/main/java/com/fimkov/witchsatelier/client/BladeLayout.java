package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a sword's or axe's small rings lie on its own item picture, found from the picture's pixels so a mod's weapon
 * fits as well as a vanilla one: the blade (or the axe's head) and the line the rings run along, and how many of the
 * picture's pixels make one page unit, so the row of rings fills the blade and each ring its width. In the picture's 16
 * pixels, y up (the item model's space times 16).
 * <p>
 * Page units: u along the row, the middle ring at 0 and the others at {@link PageKind#BLADE_SLOTS}; v across it.
 * The drawing screen lays the picture out by this, and the glyph on the weapon in the world is drawn by it, so it sits
 * where it was drawn.
 */
public record BladeLayout(float cx, float cy, float ax, float ay, float unit, float holdU, float holdV) {
    /** The point of the picture at page point (u, v), in pixels. */
    public float[] at(float u, float v) {
        return new float[]{cx + (ax * u - ay * v) * unit, cy + (ay * u + ax * v) * unit};
    }

    /** The row's direction as an angle, radians, y up. */
    public float angle() {
        return (float) Math.atan2(ay, ax);
    }

    private static final Map<String, BladeLayout> CACHE = new HashMap<>();

    /** Rings from the guard to the tip, in page units: the outer edges of the outer rings. */
    private static final float ROW = PageKind.BLADE_SLOTS[PageKind.BLADE_SLOTS.length - 1] - PageKind.BLADE_SLOTS[0] + 2 * PageKind.BLADE_SLOT_R;
    private static final float RING = 2 * PageKind.BLADE_SLOT_R;

    public static boolean axe(ItemStack st) {
        return st.is(net.minecraft.tags.ItemTags.AXES) || st.getItem() instanceof net.minecraft.world.item.AxeItem;
    }

    public static BladeLayout of(ItemStack st) {
        String key = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        BladeLayout l = CACHE.get(key);
        if (l == null) {
            boolean axe = axe(st);
            List<float[]> px = pixels(st);
            l = px.size() < 12 ? fallback(axe) : axe ? axeOf(px) : swordOf(px);
            CACHE.put(key, l);
        }
        return l;
    }

    /** Vanilla's shapes, for a picture that cannot be read. */
    private static BladeLayout fallback(boolean axe) {
        float d = (float) Math.sqrt(0.5);
        return axe ? new BladeLayout(9.6f, 12.0f, d, -d, 2.4f, -0.6f, -3.0f) : new BladeLayout(11.2f, 11.2f, d, d, 3.6f, -2.6f, 0);
    }

    /** The opaque pixels' middles, in 16ths, y up. */
    private static List<float[]> pixels(ItemStack st) {
        List<float[]> out = new ArrayList<>();
        try {
            var sprite = Minecraft.getInstance().getItemRenderer().getModel(st, null, null, 0).getParticleIcon();
            ResourceLocation name = sprite.contents().name();
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(file); NativeImage im = NativeImage.read(in)) {
                int n = Math.min(im.getWidth(), im.getHeight());
                float k = 16f / n;
                for (int y = 0; y < n; y++) for (int x = 0; x < n; x++)
                    if ((im.getPixelRGBA(x, y) >>> 24) >= 128) out.add(new float[]{(x + 0.5f) * k, 16 - (y + 0.5f) * k, k});
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /**
     * A sword: its blade runs corner to corner, up and to the right. Along that line the picture is narrow on the blade and
     * wide at the guard: the blade is the narrow run from beyond the guard to the tip.
     */
    private static BladeLayout swordOf(List<float[]> px) {
        float d = (float) Math.sqrt(0.5);
        float ax = d, ay = d;
        float[][] ts = new float[px.size()][];
        float tMin = Float.MAX_VALUE, tMax = -Float.MAX_VALUE;
        for (int i = 0; i < px.size(); i++) {
            float[] p = px.get(i);
            float t = p[0] * ax + p[1] * ay, s = -p[0] * ay + p[1] * ax;
            ts[i] = new float[]{t, s, p[2]};
            tMin = Math.min(tMin, t);
            tMax = Math.max(tMax, t);
        }
        int bins = Math.max(4, Math.round((tMax - tMin) / 0.7f)) + 1;
        float bw = (tMax - tMin) / (bins - 1);
        float[] lo = new float[bins], hi = new float[bins];
        java.util.Arrays.fill(lo, Float.MAX_VALUE);
        java.util.Arrays.fill(hi, -Float.MAX_VALUE);
        for (float[] q : ts) {
            int b = Math.min(bins - 1, Math.round((q[0] - tMin) / bw));
            lo[b] = Math.min(lo[b], q[1] - q[2] * 0.7f);
            hi[b] = Math.max(hi[b], q[1] + q[2] * 0.7f);
        }
        // the blade's width: as it is over the upper part of the picture's length
        List<Float> upper = new ArrayList<>();
        for (int b = bins * 45 / 100; b < bins * 85 / 100; b++) if (hi[b] > lo[b]) upper.add(hi[b] - lo[b]);
        upper.sort(Float::compare);
        float width = upper.isEmpty() ? 3.5f : upper.get(upper.size() / 2);
        // the guard: the last place below the blade where it is much wider than the blade
        int guard = 0;
        for (int b = 0; b < bins * 3 / 4; b++) if (hi[b] > lo[b] && hi[b] - lo[b] > width * 1.6f) guard = b;
        float t0 = tMin + (guard + 0.8f) * bw, t1 = tMax;
        float mid = 0;
        int n = 0;
        for (int b = guard + 1; b < bins; b++) if (hi[b] > lo[b]) { mid += (hi[b] + lo[b]) / 2; n++; }
        mid = n == 0 ? 0 : mid / n;
        float unit = Math.min((t1 - t0) / ROW, width / RING);
        float tc = (t0 + t1) / 2;
        float cx = ax * tc - ay * mid, cy = ay * tc + ax * mid;
        // the hand takes the grip by its end, leaving the guard to be seen
        float tg = tMin + 0.6f;
        return new BladeLayout(cx, cy, ax, ay, unit, (tg - tc) / unit, 0);
    }

    /**
     * An axe: its haft runs up and to the right to the head at the top, which lies across it. The head is where the
     * picture is wide across the haft; the rings run along the head, across the haft.
     */
    private static BladeLayout axeOf(List<float[]> px) {
        float d = (float) Math.sqrt(0.5);
        // h along the haft (up to the head), a across it
        float hMin = Float.MAX_VALUE, hMax = -Float.MAX_VALUE;
        for (float[] p : px) {
            float h = p[0] * d + p[1] * d;
            hMin = Math.min(hMin, h);
            hMax = Math.max(hMax, h);
        }
        int bins = Math.max(4, Math.round((hMax - hMin) / 0.7f)) + 1;
        float bw = (hMax - hMin) / (bins - 1);
        float[] lo = new float[bins], hi = new float[bins];
        java.util.Arrays.fill(lo, Float.MAX_VALUE);
        java.util.Arrays.fill(hi, -Float.MAX_VALUE);
        for (float[] p : px) {
            float h = p[0] * d + p[1] * d, a = p[0] * d - p[1] * d;
            int b = Math.min(bins - 1, Math.round((h - hMin) / bw));
            lo[b] = Math.min(lo[b], a - p[2] * 0.7f);
            hi[b] = Math.max(hi[b], a + p[2] * 0.7f);
        }
        List<Float> lower = new ArrayList<>();
        for (int b = 0; b < bins / 2; b++) if (hi[b] > lo[b]) lower.add(hi[b] - lo[b]);
        lower.sort(Float::compare);
        float haft = lower.isEmpty() ? 2 : lower.get(lower.size() / 2);
        int first = bins;
        for (int b = 0; b < bins; b++) if (hi[b] > lo[b] && hi[b] - lo[b] > haft * 2.2f) { first = Math.min(first, b); }
        if (first == bins) return fallback(true);
        // the head's pixels: past where it widens
        float h0 = hMin + (first - 0.5f) * bw;
        float aLo = Float.MAX_VALUE, aHi = -Float.MAX_VALUE, hTop = -Float.MAX_VALUE, sx = 0, sy = 0;
        int n = 0;
        for (float[] p : px) {
            float h = p[0] * d + p[1] * d, a = p[0] * d - p[1] * d;
            if (h < h0) continue;
            aLo = Math.min(aLo, a - p[2] / 2);
            aHi = Math.max(aHi, a + p[2] / 2);
            hTop = Math.max(hTop, h + p[2] / 2);
            sx += p[0];
            sy += p[1];
            n++;
        }
        float length = aHi - aLo, depth = hTop - h0;
        float unit = Math.min(length / ROW, depth / RING);
        float ac = (aLo + aHi) / 2, hc = (h0 + hTop) / 2;
        // the row runs along a, which is (d, -d): to the right and down the picture
        float cx = d * hc + d * ac, cy = d * hc - d * ac;
        // the hand on the haft, some way below the head
        float hHold = Math.max(hMin + 1.5f, h0 - 5);
        return new BladeLayout(cx, cy, d, -d, unit, 0, -(hc - hHold) / unit);
    }

    /** For a resource reload: pictures may have changed. */
    public static void forget() {
        CACHE.clear();
    }
}
