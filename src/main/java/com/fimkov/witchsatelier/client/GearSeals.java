package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.attire.GearGlyphs;
import com.fimkov.witchsatelier.item.attire.GearWear;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ElementLook;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The glyph drawn on worn armour and on a held sword or axe, in ink on the piece where it was drawn: on the helmet's
 * forehead, the chestplate's back, the outer thigh of the leggings, and as a row of small rings along the blade. While
 * the glyph is at work it shines in its spell's colour, and it flashes when it fires (seen as its wear going up a step).
 * <p>
 * Three looks for the visual check ({@link #look}): 1 thin ink lines glowing faintly and steadily; 2 ink with light
 * running along its lines, as on the sylph soles; 3 plain ink that only lights when it fires (a lasting spell breathes
 * faintly).
 */
public final class GearSeals<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    public GearSeals(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    public static int look = 1;

    /** What a piece's glyph does and its spell's colour, by the read it came from. */
    private record Shine(GearGlyphs.Use use, int color) {}

    private static final Map<GearGlyphs.Read, Shine> SHINE = new LinkedHashMap<>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<GearGlyphs.Read, Shine> e) { return size() > 128; }
    };

    private static Shine shine(GearGlyphs.Read r) {
        Shine s = SHINE.get(r);
        if (s == null) {
            double[] ink = r.ink();
            SpellProgram p = SpellCompiler.compile(r.reading(), GlyphFrame.facing(new Vec3(0, 1, 0)), Vec3.ZERO, r.scale(), ink[0], ink[1], ink[2]);
            s = new Shine(GearGlyphs.use(p), ElementLook.color(p.element(), p.centerSign()));
            SHINE.put(r, s);
        }
        return s;
    }

    /** Per glyph (by its drawing): its wear when last drawn here and the time it last fired. */
    private static final Map<Integer, float[]> FIRED = new LinkedHashMap<>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, float[]> e) { return size() > 256; }
    };

    private static float now() {
        var mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** Ticks since the glyph on this stack last fired (a large number if not lately). */
    private static float sinceFired(ItemStack st, GlyphPages.Page page) {
        int key = page.hashCode();
        int wear = GearWear.of(st);
        float t = now();
        float[] f = FIRED.get(key);
        if (f == null) {
            FIRED.put(key, new float[]{wear, -1e4f});
            return 1e4f;
        }
        if (wear > f[0]) f[1] = t;
        f[0] = wear;
        return Math.max(0, t - f[1]);
    }

    /** How brightly the glyph shines now, 0..1, and the phase of light running along it. */
    private static float glow(Shine s, float since) {
        float flash = since < 14 ? (float) Math.sin(Math.PI * Math.min(1, (since + 2) / 16f)) : 0;
        float idle = switch (s.use()) {
            case STEADY -> look == 3 ? 0.08f + 0.05f * (float) Math.sin(now() * 0.08f) : look == 1 ? 0.32f : 0.5f;
            case STRIKE -> look == 3 ? 0 : look == 1 ? 0.18f : 0.3f;
            case NONE -> 0;
        };
        return Math.min(1, idle + flash);
    }

    // ---- on worn armour ----------------------------------------------------------------------------------------------

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limbSwing, float limbSwingAmount,
                       float partialTick, float age, float netHeadYaw, float headPitch) {
        if (e.isInvisible()) return;
        piece(pose, buffers, e, EquipmentSlot.HEAD, getParentModel().head);
        piece(pose, buffers, e, EquipmentSlot.CHEST, getParentModel().body);
        piece(pose, buffers, e, EquipmentSlot.LEGS, getParentModel().rightLeg);
    }

    /**
     * Where each piece's ring lies on its model part, in the part's pixels: the face's middle point, the page's x and y
     * directions on it (one page unit long), and the face's outward normal. These match the drawing screen's pictures
     * ({@link GearFaces}), so the glyph sits where it was drawn.
     */
    private record Face(Vector3f mid, Vector3f x, Vector3f y, Vector3f out) {}

    private static final Face HELMET = new Face(new Vector3f(0, -6.29f, -5.02f), new Vector3f(2.08f, 0, 0), new Vector3f(0, -2.08f, 0), new Vector3f(0, 0, -1));
    private static final Face BACK = new Face(new Vector3f(0, 3.8f, 3.02f), new Vector3f(-2.67f, 0, 0), new Vector3f(0, -2.67f, 0), new Vector3f(0, 0, 1));
    private static final Face THIGH = new Face(new Vector3f(-2.52f, 2.03f, 0), new Vector3f(0, 0, -1.9f), new Vector3f(0, -1.9f, 0), new Vector3f(-1, 0, 0));

    private void piece(PoseStack pose, MultiBufferSource buffers, T e, EquipmentSlot slot, ModelPart part) {
        ItemStack st = GearGlyphs.glyphed(e, slot);
        if (st.isEmpty() || !part.visible) return;
        GlyphPages.Page page = st.get(ModComponents.GLYPH_PAGES.get()).page(0);
        Face f = slot == EquipmentSlot.HEAD ? HELMET : slot == EquipmentSlot.CHEST ? BACK : THIGH;
        pose.pushPose();
        part.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draw(pose.last().pose(), buffers, st, page, PageKind.of(st), f, 0.3f, 1);
        pose.popPose();
    }

    /**
     * The glyph's lines on a face: the ink, and over it the light. {@code w} is the line's width in the face's units, and
     * {@code ring} the share of a page unit a blade's small ring is drawn at (1 elsewhere).
     */
    private static void draw(Matrix4f m, MultiBufferSource buffers, ItemStack st, GlyphPages.Page page, PageKind kind, Face f, float w, float ring) {
        GearGlyphs.Read read = GearGlyphs.read(page, kind);
        Shine s = read == null ? new Shine(GearGlyphs.Use.NONE, 0) : shine(read);
        double wear = GearWear.fade(st);
        float since = sinceFired(st, page), g = read == null ? 0 : glow(s, since);
        float t = now();
        VertexConsumer ink = buffers.getBuffer(RenderType.debugQuads());
        for (GlyphPages.PageStroke ps : page.strokes()) {
            if (ps.ink().invisible) continue;
            int c = worn(ps.ink().color | 0xFF000000, wear);
            strokes(m, ink, ps.pts(), kind, f, w, ring, i -> c, 0.002f);
        }
        if (g <= 0.01f) return;
        VertexConsumer glow = buffers.getBuffer(com.fimkov.witchsatelier.client.fx.WitchRenderTypes.VEIL);
        int rgb = s.color() & 0xFFFFFF;
        // brighter than the spell's own colour, so it reads as light on the dark ink
        int lit = lighter(rgb);
        for (GlyphPages.PageStroke ps : page.strokes()) {
            if (ps.ink().invisible) continue;
            float[] p = ps.pts();
            float[] at = along(p);
            float total = at[at.length - 1];
            strokes(m, glow, p, kind, f, w * 0.85f, ring, i -> {
                float wave = look == 2 ? 0.35f + 0.65f * (float) Math.max(0, Math.sin(at[i] * 7 - t * 0.25f)) : 1;
                float a = Math.min(1, g * wave);
                return (Math.round(a * 230) << 24) | lit;
            }, 0.02f);
        }
    }

    private static float[] along(float[] p) {
        int n = p.length / 2;
        float[] at = new float[Math.max(1, n)];
        for (int i = 1; i < n; i++) at[i] = at[i - 1] + (float) Math.hypot(p[i * 2] - p[i * 2 - 2], p[i * 2 + 1] - p[i * 2 - 1]);
        return at;
    }

    private interface Colour {
        int at(int i);
    }

    /**
     * One stroke's segments laid on the face. On a blade each small ring's strokes are drawn round that ring's own middle
     * at {@code ring} of their size, and a link between rings runs along the blade at its full length.
     */
    private static void strokes(Matrix4f m, VertexConsumer vc, float[] p, PageKind kind, Face f, float w, float ring, Colour colour, float lift) {
        int n = p.length / 2;
        if (n < 2) return;
        float cx = 0, k = 1;
        if (kind == PageKind.BLADE && ring != 1) {
            float sx = 0;
            for (int i = 0; i < n; i++) sx += p[i * 2];
            sx /= n;
            int slot = PageKind.bladeSlot(sx, 0);
            boolean own = slot >= 0;
            for (int i = 0; i < n && own; i++) own = PageKind.bladeSlot(p[i * 2], p[i * 2 + 1]) == slot;
            if (own) { cx = PageKind.BLADE_SLOTS[slot]; k = ring; }
        }
        for (int i = 1; i < n; i++) {
            float x0 = cx + (p[i * 2 - 2] - cx) * k, y0 = p[i * 2 - 1] * k, x1 = cx + (p[i * 2] - cx) * k, y1 = p[i * 2 + 1] * k;
            segment(vc, m, f, x0, y0, x1, y1, w, lift, colour.at(i));
        }
    }

    private static void segment(VertexConsumer vc, Matrix4f m, Face f, float x0, float y0, float x1, float y1, float w, float lift, int argb) {
        Vector3f a = point(f, x0, y0, lift), b = point(f, x1, y1, lift);
        Vector3f d = new Vector3f(b).sub(a);
        float len = d.length();
        if (len < 1e-5f) return;
        d.div(len);
        Vector3f side = new Vector3f(d).cross(f.out()).normalize(w / 2);
        Vector3f ext = new Vector3f(d).mul(w / 2);
        Vector3f s0 = new Vector3f(a).sub(ext), s1 = new Vector3f(b).add(ext);
        quad(vc, m, new Vector3f(s0).sub(side), new Vector3f(s0).add(side), new Vector3f(s1).add(side), new Vector3f(s1).sub(side), argb);
    }

    private static Vector3f point(Face f, float x, float y, float lift) {
        return new Vector3f(f.mid()).add(new Vector3f(f.x()).mul(x)).add(new Vector3f(f.y()).mul(y)).add(new Vector3f(f.out()).mul(lift));
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int argb) {
        vc.addVertex(m, a.x, a.y, a.z).setColor(argb);
        vc.addVertex(m, b.x, b.y, b.z).setColor(argb);
        vc.addVertex(m, c.x, c.y, c.z).setColor(argb);
        vc.addVertex(m, d.x, d.y, d.z).setColor(argb);
        // and the other way round, so it shows from either side
        vc.addVertex(m, d.x, d.y, d.z).setColor(argb);
        vc.addVertex(m, c.x, c.y, c.z).setColor(argb);
        vc.addVertex(m, b.x, b.y, b.z).setColor(argb);
        vc.addVertex(m, a.x, a.y, a.z).setColor(argb);
    }

    private static int lighter(int rgb) {
        int out = 0;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = rgb >> sh & 255;
            out |= Math.min(255, c + (255 - c) / 2) << sh;
        }
        return out;
    }

    /** Ink worn by use fades toward a pale grey, as on the drawing screen. */
    private static int worn(int argb, double f) {
        if (f <= 0) return argb;
        int pale = 0xFFB8B4AC, out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = argb >> sh & 0xFF, p = pale >> sh & 0xFF;
            out |= (int) Math.round(c + (p - c) * 0.75 * f) << sh;
        }
        return out;
    }

    // ---- on a held weapon ---------------------------------------------------------------------------------------

    /**
     * The flat of a sword's blade on its item picture, in the picture's 16 pixels (y up, the item's model space times
     * 16): the blade runs up and to the right, corner to corner. Each small ring is drawn round its own middle on it.
     */
    private static final Face SWORD_FRONT = new Face(new Vector3f(10.9f, 10.9f, 8.5f), new Vector3f(1.84f, 1.84f, 0), new Vector3f(-1.46f, 1.46f, 0), new Vector3f(0, 0, 1));
    private static final Face SWORD_BACK = new Face(new Vector3f(10.9f, 10.9f, 7.5f), new Vector3f(1.84f, 1.84f, 0), new Vector3f(-1.46f, 1.46f, 0), new Vector3f(0, 0, -1));
    /** An axe's head on its item picture, across the top of the haft. */
    private static final Face AXE_FRONT = new Face(new Vector3f(9.6f, 12.0f, 8.5f), new Vector3f(1.35f, -1.35f, 0), new Vector3f(1.07f, 1.07f, 0), new Vector3f(0, 0, 1));
    private static final Face AXE_BACK = new Face(new Vector3f(9.6f, 12.0f, 7.5f), new Vector3f(1.35f, -1.35f, 0), new Vector3f(1.07f, 1.07f, 0), new Vector3f(0, 0, -1));

    /** Called as an item is drawn, its model's transforms on the pose and its picture in the unit box. */
    public static void onItem(ItemStack st, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers) {
        if (ctx == ItemDisplayContext.GUI || st.isEmpty()) return;
        PageKind kind = PageKind.of(st);
        if (kind != PageKind.BLADE) return;
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty()) return;
        boolean axe = st.is(net.minecraft.tags.ItemTags.AXES) || st.getItem() instanceof net.minecraft.world.item.AxeItem;
        pose.pushPose();
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Matrix4f m = pose.last().pose();
        float ring = 1f;
        draw(m, buffers, st, gp.page(0), kind, axe ? AXE_FRONT : SWORD_FRONT, 0.13f, ring);
        draw(m, buffers, st, gp.page(0), kind, axe ? AXE_BACK : SWORD_BACK, 0.13f, ring);
        pose.popPose();
    }
}
