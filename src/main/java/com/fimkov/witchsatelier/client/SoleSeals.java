package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.FlightTrail;
import com.fimkov.witchsatelier.client.fx.SoleCloud;
import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.attire.SoleWear;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The flight glyph drawn on the soles of worn shoes, each sole carrying its half, as on the shoes' drawing screen:
 * the left half of the page on the right foot, the right half on the left, the halves meeting along the inner edges.
 * Soaring, the ink lights up: a flash where the halves meet when the heels click for a takeoff, a glow along the lines
 * while she flies that runs faster the faster she goes, and on landing the light going out.
 */
public final class SoleSeals<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    public SoleSeals(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /** How the seals light up, for the visual check's variants: 0 a steady glow, 1 light tracing the lines, 2 traced with a ring below her. */
    public static int look = 1;

    /**
     * Per witch: {glow 0..1, ticks since the heels clicked (or a large number), phase of the light running along the
     * lines, last age, how hard the heel seal drives her 0..1, cloud visibility 0..1}.
     */
    private static final Map<Entity, float[]> STATE = new WeakHashMap<>();
    private static final float NEVER = 1e4f;

    /** The heels clicked together: a takeoff or a lift-off on the shoes. */
    public static void clicked(Entity e) {
        float[] s = state(e);
        s[1] = 0;
    }

    /** The heel seal pushed: the seals flash as for a click, with nothing else set going. */
    public static void flashHeels(Entity e) {
        state(e)[1] = 0;
    }

    /** Ticks since this witch's heels last clicked, or a large number. */
    public static float sinceClick(Entity e, float age) {
        float[] s = STATE.get(e);
        return s == null ? NEVER : s[1];
    }

    private static float[] state(Entity e) {
        return STATE.computeIfAbsent(e, k -> new float[] {0, NEVER, 0, -1, 0, 0});
    }

    /** Eases the glow toward soaring or not, by animation time (several model passes a frame move it once). */
    private static float[] step(LivingEntity e, float age, boolean hasSeals) {
        float[] s = state(e);
        float dt = s[3] < 0 ? 0 : age - s[3];
        if (dt < 0 || dt > 20) dt = 0;
        if (dt > 0) {
            boolean soaring = SpellFxClient.soaring(e);
            float aim = soaring ? 1 : 0;
            // lights up quickly, goes out slowly from the rim inward
            float rate = soaring ? 0.25f : 0.08f;
            s[0] += (aim - s[0]) * (1 - (float) Math.pow(1 - rate, dt));
            s[1] = Math.min(NEVER, s[1] + dt);
            double speed = Math.sqrt(Math.pow(e.getX() - e.xo, 2) + Math.pow(e.getY() - e.yo, 2) + Math.pow(e.getZ() - e.zo, 2));
            s[2] += dt * (0.02f + (float) Math.min(0.6, speed) * 0.12f);
            // the heel seal drives her across the air: it shines as she goes, and only faintly while she hangs still
            double across = Math.hypot(e.getX() - e.xo, e.getZ() - e.zo);
            float drive = soaring && !SpellFxClient.soarHover(e) ? 0.2f + 0.8f * (float) Math.min(1, across / 0.3) : 0;
            s[4] += (drive - s[4]) * (1 - (float) Math.pow(1 - 0.2f, dt));
            boolean cloud = hasSeals && soaring && !e.isInWater() && !e.isPassenger();
            s[5] = Mth.clamp(s[5] + dt * (cloud ? 1f / SoleCloud.APPEAR : -1f / SoleCloud.DISSIPATE), 0, 1);
        }
        s[3] = age;
        return s;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limbSwing, float limbSwingAmount,
                       float partialTick, float age, float netHeadYaw, float headPitch) {
        ItemStack boots = e.getItemBySlot(EquipmentSlot.FEET);
        GlyphPages gp = PageKind.of(boots) == PageKind.BOOTS ? boots.get(ModComponents.GLYPH_PAGES.get()) : null;
        boolean hasSeals = gp != null && !gp.page(0).strokes().isEmpty();
        if (!hasSeals && !STATE.containsKey(e)) return;
        float[] s = step(e, age, hasSeals);
        if (s[5] > 0 && SpellFxClient.captureSoles()) captureSoles(pose, e, partialTick, s[5]);
        if (!hasSeals) return;
        PageKind.Soles soles = PageKind.Soles.PLAIN;
        double wear = SoleWear.fade(boots);
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        sole(pose, vc, null, getParentModel().rightLeg, gp.page(0), soles, -1, wear, s);
        sole(pose, vc, null, getParentModel().leftLeg, gp.page(0), soles, 1, wear, s);
        // the light goes on top, added to what is under it, as light does
        // drawn over, not added: many lines in so small a space would otherwise pile up into a white blot
        VertexConsumer glow = buffers.getBuffer(com.fimkov.witchsatelier.client.fx.WitchRenderTypes.VEIL);
        if (look == 2 && s[1] < 18) underfoot(pose, glow, gp.page(0), s[1]);
        sole(pose, null, glow, getParentModel().rightLeg, gp.page(0), soles, -1, wear, s);
        sole(pose, null, glow, getParentModel().leftLeg, gp.page(0), soles, 1, wear, s);
    }

    /** Leg-space pixels: the bottom of the shoe (the boots' armour box, a pixel out from the leg) and its half size. */
    private static final float BOTTOM = 13.02f, HALF = 2.7f;

    private void captureSoles(PoseStack pose, T wearer, float partialTick, float visibility) {
        Matrix4f right = solePose(pose, getParentModel().rightLeg);
        Matrix4f left = solePose(pose, getParentModel().leftLeg);
        Vec3 a = new Vec3(right.transformPosition(0, BOTTOM, 0, new Vector3f()));
        Vec3 b = new Vec3(left.transformPosition(0, BOTTOM, 0, new Vector3f()));
        Vector3f rightNormal = right.transformDirection(0, 1, 0, new Vector3f());
        Vector3f leftNormal = left.transformDirection(0, 1, 0, new Vector3f());
        Vec3 outward = new Vec3(rightNormal.add(leftNormal)).normalize();
        Vector3f rightEdge = right.transformDirection(1, 0, 0, new Vector3f());
        Vector3f leftEdge = left.transformDirection(1, 0, 0, new Vector3f());
        Vec3 across = new Vec3(rightEdge.add(leftEdge));
        across = across.subtract(outward.scale(across.dot(outward))).normalize();
        Vec3 center = a.lerp(b, 0.5);
        SpellFxClient.captureSoleCloud(wearer, new SoleCloud(center, outward, across, visibility));
        if (wearer instanceof Player player) FlightTrail.captureSoles(player, center, partialTick);
    }

    private static Matrix4f solePose(PoseStack pose, ModelPart leg) {
        pose.pushPose();
        leg.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Matrix4f result = new Matrix4f(pose.last().pose());
        pose.popPose();
        return result;
    }

    /** A page point across, with the gap between the two soles' halves taken out: the drawing as it was drawn. */
    private static float joined(float x) {
        return x - Math.signum(x) * Math.min(Math.abs(x), PageKind.SOLE_GAP);
    }

    private static void sole(PoseStack pose, VertexConsumer vc, VertexConsumer glowVc, ModelPart leg, GlyphPages.Page page, PageKind.Soles soles,
                             int side, double wear, float[] s) {
        pose.pushPose();
        leg.translateAndRotate(pose);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Matrix4f m = pose.last().pose();
        float centre = side * soles.centre();
        float glow = s[0], click = s[1];
        // the flash where the halves meet: strongest at the inner edge, a few ticks after the click
        float flash = click < 10 ? (float) Math.sin(Math.PI * Math.min(1, click / 10f)) : 0;
        for (GlyphPages.PageStroke st : page.strokes()) {
            if (st.ink().invisible) continue;
            float[] p = st.pts();
            if (p.length < 4 || Math.signum(p[0]) != side) continue;
            int ink = worn(st.ink().color | 0xFF000000, wear);
            // the forefoot seal holds her up and shines all through the flight; the heel seal shines as it drives her
            float share = soles.onHeel(p) ? s[4] : 1;
            int n = p.length / 2;
            // light runs along each stroke from its start, as if the ring were traced round
            float trace = look == 0 ? 1 : Math.min(1, click / 12f);
            float total = 0;
            float[] at = new float[n];
            for (int i = 1; i < n; i++) {
                total += (float) Math.hypot(p[i * 2] - p[i * 2 - 2], p[i * 2 + 1] - p[i * 2 - 1]);
                at[i] = total;
            }
            for (int i = 1; i < n; i++) {
                float u1 = (p[i * 2] - centre) / soles.width();
                // one scale both ways, so the glyph keeps its shape: the sole's length spans the shoe's
                float k = HALF / soles.reach();
                float x0 = (p[i * 2 - 2] - centre) * k, z0 = -p[i * 2 - 1] * k, x1 = (p[i * 2] - centre) * k, z1 = -p[i * 2 + 1] * k;
                if (vc != null) {
                    segment(vc, m, x0, z0, x1, z1, 0.35f, 0, ink);
                    continue;
                }
                if (glow <= 0.01f && flash <= 0) continue;
                float f = total <= 0 ? 0 : at[i] / total;
                float lit = glow * share * (f <= trace ? 1 : 0);
                // a soft wave of brightness running along the lines: faster the faster she flies
                float wave = look == 0 ? 0.15f : 0.5f + 0.5f * (float) Math.sin((at[i] * 9 - s[2] * 6));
                float inner = 1 - Math.min(1, Math.abs(u1 - side * -1) * 0.5f);
                float a = Math.min(1, lit * (0.45f + 0.35f * wave) + flash * inner);
                if (a <= 0.01f) continue;
                // the seals shine cyan on the soles, as in the anime; the wake they leave is green
                // thin lines with a faint halo: a wide or white glow on a sole only a few pixels across runs into a blot
                segment(glowVc, m, x0, z0, x1, z1, 0.3f, 0.02f, (Math.round(a * 235) << 24) | 0x5CF2DC);
            }
        }
        pose.popPose();
    }

    /**
     * The whole seal, its halves joined, flashed large on the air under her feet when the heels click: it spreads from
     * the size of the shoes and fades as it goes. In the model's space (blocks, y down, the feet at {@link #FEET}).
     */
    private static void underfoot(PoseStack pose, VertexConsumer vc, GlyphPages.Page page, float since) {
        float t = since / 18f;
        float grow = 1 - (1 - t) * (1 - t);
        float scale = 0.35f + 1.4f * grow, a = (1 - t) * (t < 0.15f ? t / 0.15f : 1);
        if (a <= 0.01f) return;
        Matrix4f m = pose.last().pose();
        java.util.List<java.util.List<com.fimkov.witchsatelier.glyph.recognize.Pt>> pts = new java.util.ArrayList<>();
        for (GlyphPages.PageStroke st : page.strokes()) {
            if (st.ink().invisible) continue;
            java.util.List<com.fimkov.witchsatelier.glyph.recognize.Pt> l = new java.util.ArrayList<>();
            for (int i = 0; i + 1 < st.pts().length; i += 2) l.add(new com.fimkov.witchsatelier.glyph.recognize.Pt(st.pts()[i], st.pts()[i + 1]));
            pts.add(l);
        }
        for (var l : PageKind.joinSoles(pts)) {
            for (int i = 1; i < l.size(); i++) {
                var p0 = l.get(i - 1);
                var p1 = l.get(i);
                float x0 = (float) p0.x() * scale, z0 = (float) -p0.y() * scale, x1 = (float) p1.x() * scale, z1 = (float) -p1.y() * scale;
                flat(vc, m, x0, z0, x1, z1, 0.09f, FEET, (Math.round(a * 110) << 24) | 0x3FE6D2);
                flat(vc, m, x0, z0, x1, z1, 0.035f, FEET - 0.002f, (Math.round(a * 255) << 24) | 0xD8FFF8);
            }
        }
    }

    /** The soles' height in the model's space, in blocks. */
    private static final float FEET = 1.49f;

    private static void flat(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float w, float y, int argb) {
        float dx = x1 - x0, dz = z1 - z0, len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4f) return;
        float hw = w / 2, nx = -dz / len * hw, nz = dx / len * hw, ex = dx / len * hw, ez = dz / len * hw;
        float ax = x0 - ex, az = z0 - ez, bx = x1 + ex, bz = z1 + ez;
        vc.addVertex(m, ax - nx, y, az - nz).setColor(argb);
        vc.addVertex(m, ax + nx, y, az + nz).setColor(argb);
        vc.addVertex(m, bx + nx, y, bz + nz).setColor(argb);
        vc.addVertex(m, bx - nx, y, bz - nz).setColor(argb);
        vc.addVertex(m, bx - nx, y, bz - nz).setColor(argb);
        vc.addVertex(m, bx + nx, y, bz + nz).setColor(argb);
        vc.addVertex(m, ax + nx, y, az + nz).setColor(argb);
        vc.addVertex(m, ax - nx, y, az - nz).setColor(argb);
    }

    /** One piece of a line on the sole, {@code w} pixels wide, drawn both ways round so it shows from below. */
    private static void segment(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float w, float lift, int argb) {
        float dx = x1 - x0, dz = z1 - z0, len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-4f) return;
        float hw = w / 2, nx = -dz / len * hw, nz = dx / len * hw, ex = dx / len * hw, ez = dz / len * hw;
        float y = BOTTOM + lift;
        float ax = x0 - ex, az = z0 - ez, bx = x1 + ex, bz = z1 + ez;
        vc.addVertex(m, ax - nx, y, az - nz).setColor(argb);
        vc.addVertex(m, ax + nx, y, az + nz).setColor(argb);
        vc.addVertex(m, bx + nx, y, bz + nz).setColor(argb);
        vc.addVertex(m, bx - nx, y, bz - nz).setColor(argb);
        vc.addVertex(m, bx - nx, y, bz - nz).setColor(argb);
        vc.addVertex(m, bx + nx, y, bz + nz).setColor(argb);
        vc.addVertex(m, ax + nx, y, az + nz).setColor(argb);
        vc.addVertex(m, ax - nx, y, az - nz).setColor(argb);
    }

    /** Ink worn by flight fades toward the sole's leather, as on the drawing screen. */
    private static int worn(int argb, double f) {
        if (f <= 0) return argb;
        int sole = 0xFFC9AB88, out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = argb >> sh & 0xFF, p = sole >> sh & 0xFF;
            out |= (int) Math.round(c + (p - c) * 0.75 * f) << sh;
        }
        return out;
    }
}
