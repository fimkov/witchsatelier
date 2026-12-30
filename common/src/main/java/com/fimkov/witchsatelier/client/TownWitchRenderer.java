package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.BrimhatRenderer.Spring;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.fimkov.witchsatelier.entity.TownWitchEntity.*;

/**
 * The people of Kalhn. The skin, the hat and the cloak of each are put together by {@link Townsfolk}; the cloak swings as
 * the mantles do and the hat sways as the hats do. Everything they do with their hands, heads and knees is a pose the
 * springs are drawn toward, so that one thing flows into the next.
 */
public class TownWitchRenderer extends HumanoidMobRenderer<TownWitchEntity, TownWitchRenderer.Model> {
    private final Model wide, slim;

    public TownWitchRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(Townsfolk.body(false)), 0.45f);
        Townsfolk.forget();
        wide = model;
        slim = new Model(Townsfolk.body(true));
        addLayer(new Clothes(this));
    }

    @Override
    public ResourceLocation getTextureLocation(TownWitchEntity e) {
        Townsfolk.Dress d = Townsfolk.dress(e.look());
        return Motion.of(e).shut ? d.shut() : d.open();
    }

    @Override
    public void render(TownWitchEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        model = Townsfolk.slim(e.look()) ? slim : wide;
        Townsfolk.wear(model.head, model.body, e.look());
        Motion m = Motion.of(e);
        m.step(e, partialTick);
        shadowRadius = 0.45f * e.look().scale();
        // what the quilt covers is not drawn, so that no toe or hem comes through it
        boolean up = !e.isSleeping();
        model.rightLeg.visible = model.leftLeg.visible = up;
        model.front.visible &= up;
        model.back.visible &= up;
        super.render(e, yaw, partialTick, pose, buffers, light);
        if (e.isSleeping()) quilt(e, m, pose, buffers, light);
        if (m.glyph != null) m.drawGlyph(e, partialTick, pose, buffers, light);
    }

    /** A quilt in the colour of the bed over the one asleep, up to the shoulders, that rises and falls as they breathe. */
    private static void quilt(TownWitchEntity e, Motion m, PoseStack pose, MultiBufferSource buffers, int light) {
        var at = e.getSleepingPos().orElse(null);
        var head = e.getBedOrientation();
        if (at == null || head == null || !(e.level().getBlockState(at).getBlock() instanceof net.minecraft.world.level.block.BedBlock bed)) return;
        var wool = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(bed.getColor().getName() + "_wool")).defaultBlockState();
        float s = e.look().scale(), high = (Motion.side(e) == 0 ? 0.46f : 0.58f) * (0.4f + 0.6f * s) * (1 + 0.035f * Mth.sin((float) m.last * 0.05f + e.getId() * 1.7f)), from = 0.02f + 0.1f * (1 - s);
        pose.pushPose();
        pose.translate(0, -0.12, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-head.getOpposite().toYRot()));
        float legs = 1.52f * s;
        layer(wool, pose, buffers, light, 0.99f, high * (Motion.side(e) == 0 ? 0.4f : 0.56f), from, 1.47f);
        layer(wool, pose, buffers, light, 0.8f, high * 0.82f, from + 0.01f, legs + 0.05f);
        layer(wool, pose, buffers, light, 0.58f, high, from + 0.02f, legs - 0.03f);
        pose.popPose();
    }

    private static void layer(net.minecraft.world.level.block.state.BlockState of, PoseStack pose, MultiBufferSource buffers, int light, float wide, float high, float from, float to) {
        pose.pushPose();
        pose.translate(-wide / 2, 0, from);
        pose.scale(wide, high, to - from);
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer().renderSingleBlock(of, pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    protected void setupRotations(TownWitchEntity e, PoseStack pose, float bob, float yaw, float partialTick, float scale) {
        super.setupRotations(e, pose, bob, yaw, partialTick, scale);
        float side = Motion.side(e);
        if (e.isSleeping() && side != 0) {
            // on one side, a shoulder in the mattress
            pose.translate(0, 0, -0.14f * scale);
            pose.mulPose(Axis.YP.rotationDegrees(side * 74));
        }
    }

    // ------------------------------------------------------------------------------------------------ how they move

    /** Where every part of them is drawn to, stepped once a frame. */
    private static final class Motion {
        private static final Map<TownWitchEntity, Motion> ALL = new WeakHashMap<>();
        private static final int RX = 0, RY = 1, RZ = 2, LX = 3, LY = 4, LZ = 5, NOD = 6, TURN = 7, TILT = 8, LEAN = 9, TWIST = 10, DOWN = 11, LEG = 12, HOP = 13, SWAY = 14, N = 15;
        private static final float[] HZ = {1.9f, 1.9f, 2.1f, 1.9f, 1.9f, 2.1f, 1.6f, 1.4f, 1.3f, 1.3f, 1.4f, 1.5f, 1.6f, 3.4f, 1.2f}, ZETA = {0.55f, 0.6f, 0.5f, 0.55f, 0.6f, 0.5f, 0.55f, 0.6f, 0.6f, 0.65f, 0.6f, 0.72f, 0.7f, 0.6f, 0.65f};

        static Motion of(TownWitchEntity e) { return ALL.computeIfAbsent(e, k -> new Motion()); }

        /** On the back, the left or the right side: each sleeps their own way. */
        static float side(TownWitchEntity e) { return Math.floorMod(e.seed(), 3) - 1; }

        final Spring[] s = new Spring[N];
        double last = Double.NaN;
        int count = -1, act;
        float since, blinkAt, dt;
        boolean shut, first = true;
        String prop = "";
        List<float[]> glyph;
        float glyphAt, glyphDone = Float.NaN, glyphLength;
        double gx, gy, gz;
        int glyphColour, sparked;

        Motion() { for (int i = 0; i < N; i++) s[i] = new Spring(); }

        float v(int i) { return s[i].v; }

        void step(TownWitchEntity e, float partial) {
            float now = e.tickCount + partial;
            dt = Double.isNaN(last) ? 0 : (float) Mth.clamp(now - last, 0, 4) / 20f;
            last = now;
            if (e.actCount() != count) {
                if (act == DRAW && e.act() != DRAW && glyph != null && Float.isNaN(glyphDone)) glyphDone = now;
                count = e.actCount();
                act = e.act();
                since = now;
                if (act == DRAW) begin(e, now);
            }
            if (glyph != null && !Float.isNaN(glyphDone) && now - glyphDone > 90) glyph = null;
            float t = now - since, own = e.getId() * 1.7f;
            TownLook l = e.look();
            boolean child = l.child(), walking = e.walkAnimation.speed(partial) > 0.12f;
            float amount = Math.min(1, e.walkAnimation.speed(partial)), at = e.walkAnimation.position(partial) * 0.6662f, swing = Mth.cos(at) * amount;
            float breathe = Mth.sin(now * 0.05f + own), slow = Mth.sin(now * 0.021f + own);
            float[] g = new float[N];
            g[RX] = (child ? 0.7f : 0.5f) * swing + 0.03f * breathe; g[RZ] = 0.08f + 0.02f * breathe;
            g[LX] = -(child ? 0.7f : 0.5f) * swing - 0.03f * breathe; g[LZ] = -0.08f - 0.02f * breathe;
            g[TILT] = 0.03f * slow; g[LEAN] = l.old() ? 0.12f : walking ? 0.05f : 0; g[SWAY] = walking ? 0 : 0.35f * Mth.sin(now * 0.017f + own * 3);
            g[HOP] = child && walking ? 0.5f * Math.abs(Mth.sin(at)) * amount : 0;
            if (e.posture() == SIT) { g[DOWN] = 9.6f; g[LEG] = -1.42f; g[RX] = g[LX] = -0.55f; g[RZ] = 0.05f; g[LZ] = -0.05f; g[SWAY] = 0; }
            if (e.posture() == KNEEL) { g[DOWN] = 6.6f; g[LEG] = 1.25f; g[LEAN] = 0.42f; g[LX] = -0.95f; g[LZ] = -0.1f; g[RX] = -0.8f; g[SWAY] = 0; }
            prop = carried(e, g, swing);
            pose(e, g, t, own, now, child, l.old());
            Entity hand = e.hand();
            if (hand instanceof TownWitchEntity up) {
                // the child's right hand reaches up into the grown one's left
                float high = 1.05f + 0.35f * (up.look().scale() - l.scale());
                g[RX] = -0.25f + 0.12f * swing; g[RY] = 0; g[RZ] = 1.55f + 0.5f * (high - 1); g[TILT] += -0.05f;
                if (act == TUG) { float p = pulse(t, 0.55f); g[RZ] += 0.35f * p; g[LEAN] -= 0.1f * p; g[NOD] = -0.3f; }
                Motion m = of(up);
                m.led = now;
                m.ledAt = up.tickCount;
            }
            if (e.tickCount - ledAt < 3 && ledAt > 0) { g[LX] = 0.05f; g[LY] = 0; g[LZ] = -0.52f; if (prop.contains("book") || prop.contains("basket")) prop = ""; }
            for (int i = 0; i < N; i++) {
                if (first) s[i].v = g[i]; else s[i].step(g[i], HZ[i] * (child ? 1.12f : 1), ZETA[i], dt);
            }
            first = false;
            // the eyes shut now and then, and all the while they sleep, laugh or yawn
            if (now > blinkAt + 3) blinkAt = now + 30 + (float) Math.random() * 90;
            shut = e.isSleeping() || now >= blinkAt || act == LAUGH && t % 30 < 22 || act == YAWN && t > 10 && t < 38 || act == STRETCH && t > 12 && t < 40;
        }

        int ledAt = -100;
        float led;

        private static float pulse(float t, float speed) { float p = Mth.sin(t * speed * 0.6f); return p * p; }

        /** 0 before, 1 after, with soft ends. */
        private static float ease(float t, float from, float to) { t = Mth.clamp((t - from) / (to - from), 0, 1); return t * t * (3 - 2 * t); }

        private static String carried(TownWitchEntity e, float[] g, float swing) {
            switch (e.carried()) {
                case BASKET -> { g[LX] = -0.75f + 0.05f * swing; g[LZ] = -0.12f; return "basket"; }
                case BOOK -> { g[LX] = -0.5f; g[LZ] = 0.1f; g[LY] = 0.4f; return ""; }
                case CRATE -> { g[RX] = g[LX] = -1.05f; g[RY] = -0.12f; g[LY] = 0.12f; g[LEAN] -= 0.1f; return "crate"; }
                case LOAF -> { g[RX] = -0.85f; g[RY] = -0.35f; return "loaf"; }
                case POLE -> { g[RX] = -1.1f + 0.06f * swing; g[RZ] = 0.1f; return "pole"; }
                case DOLL -> { g[RX] = -1.2f; g[RY] = -0.5f; return "doll"; }
                case JAR -> { g[RX] = -0.95f; g[RY] = -0.3f; return "jar"; }
                default -> { return ""; }
            }
        }

        private void pose(TownWitchEntity e, float[] g, float t, float own, float now, boolean child, boolean old) {
            float a = Mth.sin(t * 0.19f + own), b = Mth.sin(t * 0.13f + own * 2);
            boolean sit = e.posture() == SIT;
            switch (act) {
                case WAVE -> {
                    // up goes the arm, and the hand waves twice, unhurried
                    g[RX] = -2.6f; g[RY] = 0.1f; g[RZ] = 0.35f + 0.26f * Mth.sin(t * 0.42f); g[TILT] = 0.12f; g[NOD] = -0.08f; g[SWAY] = 0.5f;
                    if (child) { g[HOP] = 1.4f * Math.max(0, Mth.sin(t * 0.42f)); g[LZ] = -0.35f; }
                }
                case OWN -> {
                    if (e.look().glasses()) { g[RX] = -2.0f; g[RY] = -0.12f; g[RZ] = 0.05f; g[NOD] = 0.14f; g[LEAN] += 0.05f; }
                    else if (child || (e.seed() & 1) == 0) { float p = ease(t, 6, 18) - ease(t, 30, 42); g[RX] = -2.75f; g[LX] = -2.75f; g[RY] = -0.2f; g[LY] = 0.2f; g[NOD] = 0.16f * p; }
                    else { g[RX] = -0.95f + 0.25f * Mth.sin(t * 0.3f); g[RY] = -0.5f; g[NOD] = 0.32f; g[TURN] = -0.1f; }
                }
                case TALK -> {
                    g[RX] = -0.8f - 0.32f * a; g[RY] = -0.2f; g[RZ] = 0.14f + 0.14f * b; g[LX] = -0.5f + 0.3f * b; g[LZ] = -0.14f - 0.05f * a; g[NOD] = 0.08f * a; g[TILT] = 0.07f * b; g[SWAY] = 0.6f * b; g[TWIST] = 0.06f * a;
                }
                case DRAW -> {
                    // the pen goes round with the line; the tongue would be out if there were one
                    float p = Mth.clamp((t - 14) / 130f, 0, 1);
                    float[] at = tip(p);
                    boolean done = p >= 1;
                    g[RX] = -0.95f + 0.16f * at[1]; g[RY] = -0.12f - 0.34f * at[0]; g[RZ] = 0.05f; g[TWIST] = -0.08f * at[0]; g[NOD] = 0.28f; g[TILT] = 0.1f * at[0];
                    if (done) { g[RX] = -0.5f; g[LEAN] = 0.1f; g[NOD] = 0.35f; g[LX] = -0.5f; }
                    prop = done ? "" : "pen";
                }
                case WRITE -> {
                    g[LX] = -0.95f; g[LY] = 0.3f; g[LZ] = 0.05f; g[RX] = -1.05f + 0.06f * Mth.sin(t * 0.7f); g[RY] = -0.42f + 0.12f * Mth.sin(t * 0.23f); g[NOD] = 0.42f - 0.35f * bump(t, 44, 64); g[TILT] = 0.08f; prop = "pad pen";
                }
                case RAISE -> { float p = 0.1f * Mth.sin(t * 0.5f); g[RX] = -3.0f; g[RY] = 0; g[RZ] = 0.05f + p; g[TILT] = -0.12f; g[NOD] = -0.12f; g[HOP] = sit ? 0.5f * Math.abs(Mth.sin(t * 0.25f)) : 0; g[LX] = -0.7f; prop = "pad"; }
                case TEACH -> {
                    // a circle in the air, a line down, and a look at the class
                    float w = t * 0.14f; boolean round = t < 56;
                    g[RX] = -1.75f + (round ? 0.34f * Mth.cos(w * 1.4f) : 0.4f * b); g[RY] = (round ? 0.34f * Mth.sin(w * 1.4f) : 0.3f) - 0.1f; g[RZ] = 0.1f;
                    g[LX] = -0.95f; g[LY] = 0.25f; g[NOD] = round ? -0.14f : 0.1f; g[TWIST] = 0.1f * b; g[SWAY] = 0.5f * b; g[TILT] = 0.06f * a; prop = "book";
                }
                case READ -> {
                    float turn = bump(t % 56, 34, 50);
                    g[LX] = -1.05f; g[LY] = 0.32f; g[RX] = -0.9f - 0.12f * turn; g[RY] = -0.3f - 0.4f * turn; g[RZ] = 0.1f; g[NOD] = 0.4f; g[TURN] = 0.1f * Mth.sin(t * 0.11f); prop = "book";
                }
                case SWEEP -> {
                    // both hands on the shaft, the whole body swings with it; now and then a breath, leaning on it
                    float w = Mth.sin(t * 0.17f), rest = ease(t, 92, 104);
                    g[RX] = Mth.lerp(rest, -0.62f + 0.16f * w, -0.9f); g[RY] = Mth.lerp(rest, -0.35f + 0.38f * w, -0.3f); g[RZ] = 0.1f; g[LX] = Mth.lerp(rest, -0.95f + 0.1f * w, -1.05f); g[LY] = Mth.lerp(rest, 0.4f + 0.38f * w, 0.4f); g[LZ] = 0;
                    g[TWIST] = (1 - rest) * 0.3f * w; g[LEAN] = Mth.lerp(rest, 0.24f, 0.1f); g[NOD] = Mth.lerp(rest, 0.25f, -0.1f); g[SWAY] = (1 - rest) * w; prop = "broom";
                }
                case SHOW -> {
                    // brings it out from below, turns it in the light
                    float up = ease(t, 0, 14);
                    g[RX] = -0.4f - 0.95f * up; g[RY] = -0.25f; g[RZ] = 0.05f + 0.16f * Mth.sin(t * 0.16f) * up; g[LX] = -1.1f * up; g[LY] = 0.35f; g[NOD] = 0.12f - 0.2f * bump(t, 26, 48); g[TILT] = 0.08f; g[LEAN] += 0.08f * up;
                    prop = Math.floorMod(count, 3) == 0 ? "loaf" : Math.floorMod(count, 3) == 1 ? "jar" : "book";
                    if (prop.equals("book")) { g[LX] = -1.2f * up; g[RX] = -0.5f - 0.5f * up; }
                }
                case PONDER -> { g[RX] = -2.05f + 0.05f * b; g[RY] = -0.42f; g[RZ] = 0; g[LX] = -0.9f; g[LY] = 0.75f; g[NOD] = 0.16f; g[TILT] = 0.13f; g[LEAN] += 0.1f; g[SWAY] = -0.7f; }
                case DRINK -> { float p = bump(t % 70, 14, 46); g[RX] = -1.2f - 0.75f * p; g[RY] = -0.35f - 0.1f * p; g[RZ] = 0; g[NOD] = 0.08f - 0.36f * p; prop = "mug"; }
                case STRETCH -> { float p = ease(t, 2, 18) - ease(t, 40, 56); g[RX] = Mth.lerp(p, g[RX], -2.95f); g[LX] = Mth.lerp(p, g[LX], -2.95f); g[RZ] = 0.1f + 0.42f * p; g[LZ] = -0.1f - 0.42f * p; g[LEAN] = -0.16f * p; g[NOD] = -0.3f * p; g[HOP] = 0.7f * p; }
                case YAWN -> { float p = ease(t, 4, 14) - ease(t, 36, 46); g[RX] = Mth.lerp(p, g[RX], -2.0f); g[RY] = -0.4f * p; g[NOD] = -0.24f * p; g[TILT] = 0.08f * p; g[LEAN] -= 0.05f * p; }
                case TIP -> { float p = ease(t, 8, 16) - ease(t, 26, 34); g[RX] = -2.7f; g[RY] = -0.15f; g[RZ] = 0; g[LEAN] += 0.2f * p; g[NOD] = 0.26f * p; g[LX] = -0.35f * p; g[LY] = 0.6f * p; }
                case LIGHT -> { float p = ease(t, 0, 16) - ease(t, 46, 58); g[RX] = -1.1f - 1.35f * p; g[RZ] = 0.05f; g[LX] = -0.9f - 1.0f * p; g[LY] = 0.45f; g[NOD] = -0.62f * p; g[LEAN] -= 0.08f * p; prop = "pole"; }
                case CHEER -> { float h = Math.max(0, Mth.sin(t * 0.42f)); g[HOP] = 3.4f * h; g[RX] = -2.5f; g[LX] = -2.5f; g[RZ] = 0.45f - 0.2f * h; g[LZ] = -0.45f + 0.2f * h; g[NOD] = -0.12f; if (sit) g[HOP] = 0; }
                case LAUGH -> { float p = Mth.sin(t * 0.34f); g[RX] = -1.15f; g[RY] = -0.6f; g[LX] = -1.0f; g[LY] = 0.62f; g[LEAN] += 0.12f + 0.05f * p; g[NOD] = -0.1f + 0.07f * p; g[HOP] = 0.35f * Math.max(0, p); g[TILT] = 0.08f; }
                case POINT -> { g[RX] = -1.5f - 0.08f * Mth.sin(t * 0.2f); g[RY] = 0.05f; g[RZ] = 0; g[LEAN] += 0.06f; g[TILT] = -0.05f; if (child) g[HOP] = 0.6f * Math.max(0, Mth.sin(t * 0.36f)); }
                case SKY -> { g[RX] = -2.32f; g[RY] = -0.38f; g[RZ] = 0; g[NOD] = -0.46f; g[LEAN] -= 0.08f; g[TURN] = 0.35f * Mth.sin(t * 0.06f); }
                case GIVE -> { float p = ease(t, 2, 14) - ease(t, 26, 38); g[RX] = -0.7f - 0.72f * p; g[RY] = -0.12f; g[LEAN] += 0.14f * p; g[NOD] = 0.12f * p; if (e.carried() == NOTHING) prop = "jar"; }
                case CLAP -> { float c = Mth.sin(t * 0.62f); g[RX] = g[LX] = -1.25f; g[RY] = -0.42f - 0.2f * c; g[LY] = 0.42f + 0.2f * c; g[HOP] = 1.2f * Math.max(0, Mth.sin(t * 0.31f)); g[TILT] = 0.08f * c; }
                case BECKON -> { g[RX] = -2.1f - 0.4f * Mth.sin(t * 0.32f); g[RZ] = 0.3f; g[LX] = -2.0f; g[LY] = 0.5f; g[LEAN] += 0.08f; g[NOD] = -0.08f; }
                default -> {}
            }
        }

        /** Up and down again between two moments. */
        private static float bump(float t, float from, float to) { return t < from || t > to ? 0 : Mth.sin((t - from) / (to - from) * Mth.PI); }

        // ---------------------------------------------------------------------------------------- the glyph on the paving

        private static final String[] TRIES = {"lantern", "birds_of_light", "pillar_of_flame", "sylph_heel"};
        private static final int[] LIGHTS = {0xFFE9A8, 0x9FE8FF, 0xFFC38A, 0xBFF5C8, 0xE6C8FF};

        /** What the child draws: a page of the library, laid on the ground before the knees. */
        private void begin(TownWitchEntity e, float now) {
            var all = GlyphLibrary.ALL;
            var r = all.get(Math.floorMod(e.seed() * 31 + count * 7, all.size()));
            glyph = GlyphLibrary.strokesOf(GlyphLibrary.draw(r, RandomSource.create(e.seed() + count), false, InkType.CONJURING)).stream().map(st -> {
                float[] f = new float[st.size() * 2];
                for (int i = 0; i < st.size(); i++) { Pt p = st.get(i); f[2 * i] = (float) p.x(); f[2 * i + 1] = (float) p.y(); }
                return f;
            }).toList();
            glyphLength = 0;
            for (float[] f : glyph) glyphLength += length(f);
            glyphAt = now;
            glyphDone = Float.NaN;
            sparked = 0;
            glyphColour = LIGHTS[Math.floorMod(e.seed() + count, LIGHTS.length)];
            float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
            gx = e.getX() - Mth.sin(yaw) * 0.86;
            gy = e.getY();
            gz = e.getZ() + Mth.cos(yaw) * 0.86;
        }

        private static float length(float[] f) {
            float n = 0;
            for (int i = 2; i + 1 < f.length; i += 2) n += Mth.sqrt((f[i] - f[i - 2]) * (f[i] - f[i - 2]) + (f[i + 1] - f[i - 1]) * (f[i + 1] - f[i - 1]));
            return n;
        }

        /** Where the pen is when so much of the glyph is drawn, each way from -1 to 1. */
        private float[] tip(float part) {
            if (glyph == null) return new float[]{0, 0};
            float left = part * glyphLength;
            for (float[] f : glyph) for (int i = 2; i + 1 < f.length; i += 2) {
                left -= Mth.sqrt((f[i] - f[i - 2]) * (f[i] - f[i - 2]) + (f[i + 1] - f[i - 1]) * (f[i + 1] - f[i - 1]));
                if (left <= 0) return new float[]{f[i], f[i + 1]};
            }
            return new float[]{0, 0};
        }

        void drawGlyph(TownWitchEntity e, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float now = e.tickCount + partial, t = now - glyphAt, drawn = Mth.clamp((t - 14) / 130f, 0, 1) * glyphLength;
            // it takes when the last line closes: a flash, then a steady light that fades when the child gets up
            float lit = t < 146 ? 0 : Mth.clamp((t - 146) / 8f, 0, 1), fade = Float.isNaN(glyphDone) ? 1 : Mth.clamp(1 - (now - glyphDone - 40) / 50f, 0, 1), flash = lit * (float) Math.exp(-Math.max(0, t - 154) / 9f);
            if (fade <= 0) return;
            pose.pushPose();
            pose.translate(gx - Mth.lerp(partial, e.xo, e.getX()), gy - Mth.lerp(partial, e.yo, e.getY()) + 0.012, gz - Mth.lerp(partial, e.zo, e.getZ()));
            pose.mulPose(Axis.YP.rotationDegrees(180 - e.yBodyRot));
            Matrix4f m = pose.last().pose();
            VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
            float size = 0.46f, b = Math.max(light >> 4 & 15, (light >> 20 & 15) * 0.9f) / 15f;
            int ink = Mth.color(0.16f * b, 0.13f * b, 0.2f * b) & 0xFFFFFF;
            for (float[] f : glyph) {
                for (int i = 2; i + 1 < f.length && drawn > 0; i += 2) {
                    float x0 = f[i - 2] * size, z0 = -f[i - 1] * size, x1 = f[i] * size, z1 = -f[i + 1] * size, n = Mth.sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0)) / size;
                    if (n > drawn) { x1 = x0 + (x1 - x0) * drawn / n; z1 = z0 + (z1 - z0) * drawn / n; }
                    drawn -= n;
                    if (lit > 0) {
                        quad(vc, m, x0, z0, x1, z1, 0.09f + 0.08f * flash, 0, (int) (fade * lit * (46 + 90 * flash)) << 24 | glyphColour);
                        quad(vc, m, x0, z0, x1, z1, 0.026f, 0.003f, (int) (fade * 245) << 24 | mix(ink, mix(glyphColour, 0xFFFFFF, 0.55f), lit));
                    } else quad(vc, m, x0, z0, x1, z1, 0.026f, 0.003f, (int) (fade * 235) << 24 | ink);
                }
            }
            pose.popPose();
            if (lit > 0 && fade > 0.3f && e.tickCount != sparked) {
                sparked = e.tickCount;
                var rnd = e.getRandom();
                for (int i = 0; i < (flash > 0.4f ? 4 : rnd.nextInt(3) == 0 ? 1 : 0); i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, q = 0.42 * Math.sqrt(rnd.nextDouble());
                    e.level().addParticle(ColorParticleOption.create(ModParticles.MOTE.get(), 0xFF000000 | glyphColour), gx + Math.cos(a) * q, gy + 0.06, gz + Math.sin(a) * q, 0, 0.018 + 0.03 * rnd.nextDouble(), 0);
                }
            }
        }

        private static int mix(int a, int b, float t) {
            int out = 0;
            for (int s = 0; s <= 16; s += 8) out |= Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
            return out;
        }

        private static void quad(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float w, float y, int argb) {
            float dx = x1 - x0, dz = z1 - z0, len = Mth.sqrt(dx * dx + dz * dz);
            if (len < 1e-4f) return;
            float hw = w / 2, nx = -dz / len * hw, nz = dx / len * hw, ex = dx / len * hw * 0.6f, ez = dz / len * hw * 0.6f;
            vc.addVertex(m, x0 - ex - nx, y, z0 - ez - nz).setColor(argb);
            vc.addVertex(m, x0 - ex + nx, y, z0 - ez + nz).setColor(argb);
            vc.addVertex(m, x1 + ex + nx, y, z1 + ez + nz).setColor(argb);
            vc.addVertex(m, x1 + ex - nx, y, z1 + ez - nz).setColor(argb);
        }
    }

    // ------------------------------------------------------------------------------------------------ the body

    public static class Model extends HumanoidModel<TownWitchEntity> {
        private final ModelPart front, back;
        private final ModelPart[] hang;

        Model(ModelPart root) {
            super(root);
            front = body.getChild("skirtF");
            back = body.getChild("skirtB");
            hang = new ModelPart[]{head.getChild("fall"), head.getChild("tail"), head.getChild("braidBack"), head.getChild("braidR"), head.getChild("braidL")};
        }

        @Override
        public void setupAnim(TownWitchEntity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, limbSwingAmount, age, yaw, pitch);
            Motion m = Motion.of(e);
            // children have larger heads for their size
            head.xScale = head.yScale = head.zScale = e.child() ? 1.16f : 1;
            if (e.isSleeping()) { sleep(e, age); return; }
            body.xScale = body.zScale = 1;
            float lean = m.v(Motion.LEAN), twist = m.v(Motion.TWIST), down = m.v(Motion.DOWN) - m.v(Motion.HOP), leg = m.v(Motion.LEG), sway = m.v(Motion.SWAY);
            float still = Mth.clamp(Math.abs(leg), 0, 1);
            rightLeg.xRot = rightLeg.xRot * 0.75f * (1 - still) + leg;
            leftLeg.xRot = leftLeg.xRot * 0.75f * (1 - still) + leg;
            rightLeg.yRot = still * (leg < 0 ? 0.16f : -0.1f);
            leftLeg.yRot = -rightLeg.yRot;
            rightLeg.zRot = 0.03f + sway * 0.03f;
            leftLeg.zRot = -0.03f + sway * 0.03f;
            body.xRot = lean;
            body.yRot = twist;
            // a stoop: the hips stay over the feet, the shoulders and the head come forward
            float dz = -12 * Mth.sin(lean), dy = 12 * (1 - Mth.cos(lean)) + down, dx = -sway * 0.45f;
            body.x = dx; body.z = dz; body.y = dy;
            head.x = dx; head.z = dz; head.y = dy;
            float cos = 5 * Mth.cos(twist), sin = 5 * Mth.sin(twist);
            rightArm.x = dx - cos; rightArm.z = dz + sin; leftArm.x = dx + cos; leftArm.z = dz - sin;
            rightArm.y = 2 + dy; leftArm.y = 2 + dy;
            rightLeg.y = leftLeg.y = 12 + down;
            rightLeg.z = leftLeg.z = 0;
            rightLeg.x = -1.9f + dx * 0.6f; leftLeg.x = 1.9f + dx * 0.6f;
            rightArm.xRot = m.v(Motion.RX); rightArm.yRot = m.v(Motion.RY) + twist; rightArm.zRot = m.v(Motion.RZ);
            leftArm.xRot = m.v(Motion.LX); leftArm.yRot = m.v(Motion.LY) + twist; leftArm.zRot = m.v(Motion.LZ);
            head.xRot += m.v(Motion.NOD);
            head.yRot += m.v(Motion.TURN);
            head.zRot = m.v(Motion.TILT);
            float fore = Math.min(rightLeg.xRot, leftLeg.xRot), aft = Math.max(rightLeg.xRot, leftLeg.xRot);
            front.xRot = (leg < -0.3f ? fore * 0.94f : Math.min(0, fore) * 0.8f) - lean;
            back.xRot = Math.max(0, aft) * 0.8f - lean;
            float air = 0.05f * Mth.sin(age * 0.09f);
            for (int i = 0; i < hang.length; i++) {
                hang[i].xRot = Mth.clamp(-head.xRot, -0.5f, 0.4f) + air + 0.1f * m.v(Motion.HOP) + (i == 1 ? 0.18f : 0);
                hang[i].zRot = -head.zRot * 0.6f - 0.06f * sway;
            }
        }

        /** Abed: the chest rises and falls; on the back with a hand on it, or curled on one side. */
        private void sleep(TownWitchEntity e, float age) {
            float side = Motion.side(e), breath = Mth.sin(age * 0.055f + e.getId());
            for (ModelPart p : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) { p.xRot = p.yRot = p.zRot = 0; p.z = 0; }
            head.x = body.x = 0; head.y = body.y = 0;
            rightArm.x = -5; leftArm.x = 5; rightArm.y = leftArm.y = 2;
            rightLeg.x = -1.9f; leftLeg.x = 1.9f; rightLeg.y = leftLeg.y = 12;
            body.zScale = 1 + 0.05f * breath;
            body.xScale = 1 + 0.015f * breath;
            head.xRot = 0.1f + 0.02f * breath;
            if (side == 0) {
                rightArm.xRot = -0.62f - 0.03f * breath; rightArm.yRot = -0.62f; leftArm.zRot = -0.2f; leftArm.xRot = -0.05f;
                head.yRot = 0.4f; leftLeg.zRot = -0.12f; rightLeg.zRot = 0.05f;
            } else {
                rightArm.xRot = -1.35f; leftArm.xRot = -1.15f; rightArm.yRot = -0.2f; leftArm.yRot = 0.2f;
                rightLeg.xRot = -0.55f; leftLeg.xRot = -0.35f; head.xRot = 0.24f;
            }
            front.xRot = Math.min(rightLeg.xRot, leftLeg.xRot) * 0.8f;
            back.xRot = 0;
            for (ModelPart p : hang) { p.xRot = 0; p.zRot = 0; }
        }
    }

    // ------------------------------------------------------------------------------------------------ hat, cloak and things

    private static final class Clothes extends RenderLayer<TownWitchEntity, Model> {
        private final Map<String, HumanoidModel<TownWitchEntity>> cloaks = new HashMap<>(), hats = new HashMap<>();
        private final ModelPart propRoot = Townsfolk.props();
        private final HumanoidModel<TownWitchEntity> props = new HumanoidModel<>(propRoot);

        Clothes(RenderLayerParent<TownWitchEntity, Model> parent) { super(parent); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, TownWitchEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            TownLook l = e.look();
            Townsfolk.Dress d = Townsfolk.dress(l);
            int over = LivingEntityRenderer.getOverlayCoords(e, 0);
            HumanoidModel<TownWitchEntity> hat = hats.computeIfAbsent(l.hat() + l.hatTip(), k -> new HumanoidModel<>(Townsfolk.hat(l)));
            getParentModel().copyPropertiesTo(hat);
            hat.setAllVisible(false);
            hat.head.visible = true;
            if (e.isSleeping()) {
                // the hat stands at the foot of the bed until morning
                pose.pushPose();
                float side = Motion.side(e);
                pose.mulPose(Axis.YP.rotationDegrees(side * 74));
                if (side != 0) pose.translate(0, 0, 0.14f);
                pose.translate(0.1f, 1.5f, -0.3f);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.mulPose(Axis.YP.rotationDegrees(24));
                pose.scale(0.92f, 0.92f, 0.92f);
                hat.head.setPos(0, 6.1f, 0);
                hat.head.setRotation(0, 0, 0);
                HatSway.apply(hat, e, partialTick, ageInTicks, 0, 0.05f);
                hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.hat())), light, over);
                pose.popPose();
                return;
            }
            HumanoidModel<TownWitchEntity> cloak = cloaks.computeIfAbsent(l.cloak(), k -> new HumanoidModel<>(Townsfolk.cloak(l)));
            getParentModel().copyPropertiesTo(cloak);
            cloak.setAllVisible(true);
            MantleCloth.apply(cloak, Townsfolk.cloakShape(l), e, limbSwing, limbSwingAmount, partialTick, ageInTicks, true);
            cloak.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.cloak())), light, over);
            // the hat is lifted in a greeting
            Motion m = Motion.of(e);
            HatSway.apply(hat, e, partialTick, ageInTicks, 0, 0.3f);
            if (m.act == TIP) {
                float t = ageInTicks - m.since, up = Motion.ease(t, 10, 17) - Motion.ease(t, 26, 34);
                hat.head.y -= 3.2f * up;
                hat.head.zRot += 0.22f * up;
            }
            hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.hat())), light, over);
            if (m.prop.isEmpty()) return;
            getParentModel().copyPropertiesTo(props);
            props.setAllVisible(true);
            props.head.visible = props.hat.visible = false;
            Townsfolk.hold(propRoot, m.prop);
            props.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(d.props())), light, over);
        }
    }
}
