package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.StrangerAttire;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stranger: Iguin, the masked Brimmed Cap who sold Coco the picture book at the festival, in the anime's colours
 * ({@link StrangerAttire}). Mostly seated at the stall: cross-legged on the ground, the cloak spread round, an open
 * trunk of books at the right hand and a bowl in front. Sitting down and getting up are staged: a hand down to the
 * ground, the hips lowered onto it, the legs swung forward and crossed (and back the other way). The showing, as in the
 * first episode: a look up and a slow beckon, an open hand as they speak of magic and a slow arc for the sky, a hand
 * drawn in and swept out low over the visitor's feet as the stones light up, then a book fetched from the trunk and
 * held out in both hands with the capped pen laid on it; handed over with a small push and a nod, or put back. Standing it walks with a hip
 * bow, recoils when hurt, turns in its cloak when it leaves, and falls when it dies.
 */
public class StrangerRenderer extends HumanoidMobRenderer<StrangerEntity, StrangerRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "stranger"), "main");
    private static final ResourceLocation SKIN = tex("stranger");
    private static final ResourceLocation CLOAK = tex("stranger_cloak");
    private static final ResourceLocation HAT = tex("stranger_hat");
    private static final ResourceLocation STALL = tex("stranger_stall");

    private final ModelPart stall;

    public static LayerDefinition layer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64);
    }

    /** The body's layer, the cloak's, the hat's and the stall's. */
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(LAYER, StrangerRenderer::layer);
        StrangerAttire.registerLayers(e);
    }

    /**
     * How big the Stranger is drawn, stall and all, beside a player: seated it comes up to a standing player's chest,
     * the tip of the cone about level with their head.
     */
    public static final float STATURE = 0.8f;

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + name + ".png");
    }

    public StrangerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5f * STATURE);
        stall = ctx.bakeLayer(StrangerAttire.STALL);
        addLayer(new Cloak(this));
        addLayer(new Hat(this));
        addLayer(new Book(this, ctx.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(StrangerEntity entity) {
        return SKIN;
    }

    @Override
    public void render(StrangerEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.hasStall()) renderStall(e, partialTick, pose, buffers, light);
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /** The trunk and the bowl, where the stall was set down: they stay there if the Stranger gets up and walks off. */
    private void renderStall(StrangerEntity e, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float sink = 1;
        float v = e.vanishTime(partialTick);
        if (v >= 0 && v < StrangerEntity.VANISH_TICKS) sink = 1 - smooth((v - 14) / (StrangerEntity.VANISH_TICKS - 18));
        else if (v >= StrangerEntity.VANISH_TICKS) sink = smooth((v - StrangerEntity.VANISH_TICKS) / 14f);
        if (sink <= 0.01f) return;
        Vec3 at = e.stall();
        double x = at.x - Mth.lerp(partialTick, e.xo, e.getX());
        double y = at.y - Mth.lerp(partialTick, e.yo, e.getY());
        double z = at.z - Mth.lerp(partialTick, e.zo, e.getZ());
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - e.stallYaw()));
        // gone with the Stranger: it shrinks down into the ground
        pose.scale(sink * STATURE, sink * STATURE, sink * STATURE);
        pose.scale(-1.04f, -1.06f, 1.04f);
        pose.translate(0, -1.501f, 0);
        stall.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(STALL)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    protected void scale(StrangerEntity e, PoseStack pose, float partialTick) {
        float v = e.vanishTime(partialTick);
        float w = 1, h = 1;
        if (v >= 0) {
            // drawn up a little as it turns, then pinched away to nothing; one kept here by a trade springs back
            float t = v / StrangerEntity.VANISH_TICKS;
            if (t < 1) {
                float pinch = smooth(Mth.clamp((t - 0.6f) / 0.4f, 0, 1));
                h = 1 + 0.08f * Mth.sin(Mth.clamp(t / 0.75f, 0, 1) * Mth.PI) - pinch * 0.9f;
                w = 1 - pinch * pinch;
            } else {
                float back = Mth.clamp((v - StrangerEntity.VANISH_TICKS) / 14f, 0, 1);
                w = h = spring(back);
            }
        }
        pose.scale(1.04f * w * STATURE, 1.06f * h * STATURE, 1.04f * w * STATURE);
    }

    @Override
    protected void setupRotations(StrangerEntity e, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale) {
        if (e.deathTime > 0) {
            pose.mulPose(Axis.YP.rotationDegrees(180 - yBodyRot));
            // a stagger back, then the fall to the side gathering speed, a small bounce on the ground and still
            float t = e.deathTime + partialTick - 1;
            float back = t < 7 ? Mth.sin(t / 7 * Mth.PI) * 9 : 0;
            float fall = t < 5 ? 0 : t < 15 ? 90 * ease((t - 5) / 10) * ease((t - 5) / 10) : 90 - 7 * Mth.sin(Mth.clamp((t - 15) / 5, 0, 1) * Mth.PI);
            pose.mulPose(Axis.XP.rotationDegrees(-back));
            pose.mulPose(Axis.ZP.rotationDegrees(fall));
            return;
        }
        Gait g = gait(e, partialTick);
        super.setupRotations(e, pose, bob, g == null ? yBodyRot : g.yaw, partialTick, scale);
        // into the bend, and past upright out of it
        if (g != null) pose.mulPose(Axis.ZP.rotationDegrees(-g.roll));
        float v = e.vanishTime(partialTick);
        if (v >= 0 && v < StrangerEntity.VANISH_TICKS) {
            // it turns in its cloak, slowly and then fast
            float t = Mth.clamp((v - 8) / (StrangerEntity.VANISH_TICKS - 8), 0, 1);
            pose.mulPose(Axis.YP.rotationDegrees(-540 * t * t));
        }
    }

    // ------------------------------------------------------------------------------------------------- the run

    /** His weight while he runs: the body comes round after his feet, leans into the bend, and he looks back over a shoulder, all on springs. */
    private static final class Gait {
        float yaw, turn, roll, rollV, over, overV;
        double last = Double.NaN;
    }

    private static final java.util.Map<StrangerEntity, Gait> GAITS = new java.util.WeakHashMap<>();

    /** Null when he is not on his run. */
    private static Gait gait(StrangerEntity e, float partial) {
        if (e.runPhase() == StrangerRun.Phase.NONE) return null;
        Gait g = GAITS.computeIfAbsent(e, k -> new Gait());
        float want = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        double now = e.tickCount + partial, dt = now - g.last;
        if (Double.isNaN(dt) || dt > 10 || dt < 0) {
            g.yaw = want;
            g.turn = g.roll = g.rollV = 0;
            g.last = now;
            return g;
        }
        g.last = now;
        float speed = Mth.clamp(e.walkAnimation.speed(partial), 0, 1);
        int n = Math.max(1, Mth.ceil(dt / 0.2));
        float h = (float) dt / n;
        for (int i = 0; i < n; i++) {
            g.turn = Mth.clamp(g.turn + (0.3f * Mth.wrapDegrees(want - g.yaw) - 0.85f * g.turn) * h, -24, 24);
            g.yaw += g.turn * h;
            g.rollV += (0.16f * (Mth.clamp(g.turn * 1.1f, -15, 15) * speed - g.roll) - 0.34f * g.rollV) * h;
            g.roll += g.rollV * h;
            g.overV += (0.13f * (e.over() - g.over) - 0.42f * g.overV) * h;
            g.over += g.overV * h;
        }
        return g;
    }

    // ------------------------------------------------------------------------------------------------- curves

    static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float ease(float t) {
        return Mth.clamp(t, 0, 1);
    }

    /** From 0 to 1 with one swing past and back: a spring let go. */
    static float spring(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (float) Math.exp(-5 * t) * Mth.cos(t * 9.5f);
    }

    /** A soft back-and-forth that drifts, never a wiggle: two slow sines out of step. */
    static float drift(float age, float seed) {
        return Mth.sin(age * 0.021f + seed) * 0.6f + Mth.sin(age * 0.0137f + seed * 2.3f) * 0.4f;
    }

    /** One hump from 0 up to 1 and back over [a, b]. */
    static float hump(float t, float a, float b) {
        return Mth.sin(Mth.clamp((t - a) / (b - a), 0, 1) * Mth.PI);
    }

    // ------------------------------------------------------------------------------------------------- model

    public static class Model extends HumanoidModel<StrangerEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        /** How seated the figure is this frame, 0 standing to 1 on the ground, for the cloak. */
        float seated;
        /** Where the book is drawn this frame (model space, pixels), its tilt back, which hold, and its scale. */
        float bookX, bookY, bookZ, bookTilt, bookScale;
        int bookMode;

        /** The seat's staging: hips lowered (px), legs forward, legs crossed, hip bow, right hand down to the ground. */
        private static float[] seat(StrangerEntity e, float partial) {
            byte s = e.seat();
            float t = e.seatTime(partial);
            if (s == StrangerEntity.SEATED) {
                float u = Mth.clamp(t / StrangerEntity.SIT_TICKS, 0, 1);
                float hand = smooth(u / 0.25f) * (1 - smooth((u - 0.62f) / 0.25f));
                float bow = Mth.lerp(smooth((u - 0.5f) / 0.35f), 0.42f * smooth(u / 0.28f), 0.16f);
                // a hand down to the ground first, the hips lowered onto it, a small settle when down
                float lower = 1.5f * smooth(u / 0.25f) + 8.5f * smooth((u - 0.25f) / 0.38f) + 0.5f * hump(u, 0.84f, 1f);
                float fwd = smooth((u - 0.22f) / 0.4f);
                float cross = spring((u - 0.6f) / 0.4f);
                return new float[]{lower, fwd, cross, bow, hand};
            }
            if (t > 1000) return new float[]{0, 0, 0, 0, 0};
            if (s == StrangerEntity.STARTLED) {
                float v = Mth.clamp(t / StrangerEntity.STARTLE_TICKS, 0, 1);
                return new float[]{10 * (1 - smooth(v / 0.7f)), 1 - smooth(v / 0.6f), 1 - smooth(v / 0.3f),
                        0.16f * (1 - smooth(v / 0.5f)) - 0.12f * hump(v, 0.2f, 1f), 0};
            }
            float v = Mth.clamp(t / StrangerEntity.STAND_TICKS, 0, 1);
            // the legs uncrossed, a hand down, the weight forward over the feet, pushed up, and straightened past upright
            float cross = 1 - smooth(v / 0.25f);
            float hand = smooth(v / 0.2f) * (1 - smooth((v - 0.55f) / 0.25f));
            float bow = Mth.lerp(smooth((v - 0.35f) / 0.4f), 0.16f + 0.32f * smooth(v / 0.25f), 0) - 0.06f * hump(v, 0.75f, 1f);
            float lower = 10 * (1 - smooth((v - 0.2f) / 0.45f));
            float fwd = 1 - smooth((v - 0.2f) / 0.4f);
            return new float[]{lower, fwd, cross, bow, hand};
        }

        /** Arm angles (x, z) that point an arm from its shoulder toward a point, both in model space. */
        private static void aimAt(ModelPart arm, float x, float y, float z, float w) {
            float dx = x - arm.x, dy = y - arm.y, dz = z - arm.z;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= len; dy /= len; dz /= len;
            // the arm hangs along +y; x then z rotation turns (0, 1, 0) into (-sin z cos x, cos z cos x, sin x)
            float xr = (float) Math.asin(Mth.clamp(dz, -1, 1));
            float zr = (float) Mth.atan2(-dx, dy);
            arm.xRot = Mth.lerp(w, arm.xRot, xr);
            arm.yRot = Mth.lerp(w, arm.yRot, 0);
            arm.zRot = Mth.lerp(w, arm.zRot, zr);
        }

        /** The hand's point (9.5 down the arm), model space. */
        private static float[] hand(ModelPart a) {
            float vx = Mth.sin(a.xRot) * Mth.sin(a.yRot), vy = Mth.cos(a.xRot), vz = Mth.sin(a.xRot) * Mth.cos(a.yRot);
            float wx = vx * Mth.cos(a.zRot) - vy * Mth.sin(a.zRot), wy = vx * Mth.sin(a.zRot) + vy * Mth.cos(a.zRot);
            return new float[]{a.x + 9.5f * wx, a.y + 9.5f * wy, a.z + 9.5f * vz};
        }

        /** Model-space places the seated hands go to: the trunk's opening, the hold out in front, the lap. */
        static final float[] TRUNK = {-12.8f, 16.5f, -9.4f}, HOLD = {3.4f, 17f, -9.6f}, LAP = {2.2f, 19.5f, -6.5f};

        @Override
        public void setupAnim(StrangerEntity e, float limbSwing, float amount, float age, float yaw, float pitch) {
            // the base model does not set these back
            body.x = body.yRot = body.zRot = 0;
            super.setupAnim(e, limbSwing, amount, age, yaw, pitch);
            float partial = age - e.tickCount;
            amount = Mth.clamp(amount, 0, 1);
            float still = Mth.clamp(1 - amount * 4, 0, 1);
            float run = Mth.clamp((amount - 0.55f) / 0.35f, 0, 1);
            float seed = (e.getId() % 97) * 0.37f;

            // walking: a soft arm swing kept close in; running: arms pumping wider
            float swing = Mth.lerp(run, 0.45f, 0.9f);
            rightArm.xRot *= swing;
            leftArm.xRot *= swing;
            rightArm.zRot += 0.06f + 0.12f * run;
            leftArm.zRot -= 0.06f + 0.12f * run;

            // at rest the hands are folded in front, the breath lifting them a little
            float breath = Mth.sin(age * 0.07f + seed) * 0.03f;
            rightArm.xRot = Mth.lerp(still, rightArm.xRot, -0.42f + breath);
            leftArm.xRot = Mth.lerp(still, leftArm.xRot, -0.42f + breath);
            rightArm.yRot = Mth.lerp(still, rightArm.yRot, -0.55f);
            leftArm.yRot = Mth.lerp(still, leftArm.yRot, 0.55f);
            // set outright: the base model never resets the head's roll
            head.zRot = still * 0.1f * drift(age, seed);
            head.xRot += still * 0.04f * drift(age * 0.7f, seed + 1);

            float bow = 0.05f * amount + 0.16f * run + still * 0.012f * Mth.sin(age * 0.07f + seed);

            float show = e.showTime(partial), gift = e.giftTime(partial), back = e.returnTime(partial);
            boolean busy = show >= 0 || gift >= 0 || back >= 0;

            // now and then, at rest and not showing, a slow tilt of the cone to one side as if listening
            float cycle = (age + seed * 40) % 260;
            if (still > 0 && !busy && cycle < 70) {
                float side = ((int) ((age + seed * 40) / 260) & 1) == 0 ? 1 : -1;
                float tilt = -0.05f * Mth.sin(Mth.clamp(cycle / 8, 0, 1) * Mth.PI)
                        + 0.24f * (smooth((cycle - 4) / 18) - spring(Mth.clamp((cycle - 40) / 30, 0, 1)));
                head.zRot += still * side * tilt;
                head.xRot += still * 0.06f * (smooth((cycle - 6) / 18) - smooth((cycle - 40) / 20));
            }

            float[] st = seat(e, partial);
            float lower = st[0], fwd = st[1], cross = st[2], hand = st[4];
            seated = Mth.clamp(lower / 10, 0, 1);
            bow = Mth.lerp(seated, bow, 0) + st[3] + seated * 0.006f * Mth.sin(age * 0.07f + seed);

            // the leaving: arms drawn across, wrapping the cloak round, the head down
            float v = e.vanishTime(partial);
            if (v >= 0) {
                float w = smooth(v / 8) * (1 - smooth((v - StrangerEntity.VANISH_TICKS) / 10));
                rightArm.xRot = Mth.lerp(w, rightArm.xRot, -0.95f);
                leftArm.xRot = Mth.lerp(w, leftArm.xRot, -0.95f);
                rightArm.yRot = Mth.lerp(w, rightArm.yRot, -0.95f);
                leftArm.yRot = Mth.lerp(w, leftArm.yRot, 0.95f);
                head.xRot = Mth.lerp(w, head.xRot, 0.3f);
                bow = Mth.lerp(w, bow, 0.12f);
            }

            // hurt: thrown back at once, the arms up, then a swing past upright and settled
            if (e.hurtTime > 0 && e.deathTime == 0) {
                float t = Mth.clamp((10 - e.hurtTime + partial) / 10f, 0, 1);
                float s = (float) Math.exp(-3.2f * t) * Mth.cos(t * 7.5f);
                bow += -0.32f * s;
                head.xRot -= 0.35f * s;
                float guard = (float) Math.exp(-2.5f * t) * (1 - (float) Math.exp(-30 * t));
                rightArm.xRot = Mth.lerp(guard, rightArm.xRot, -1.5f);
                leftArm.xRot = Mth.lerp(guard, leftArm.xRot, -1.2f);
                rightArm.yRot = Mth.lerp(guard, rightArm.yRot, -0.3f);
                leftArm.yRot = Mth.lerp(guard, leftArm.yRot, 0.45f);
            }

            // dying: the arms thrown up and out as it staggers, trailing as it falls
            if (e.deathTime > 0) {
                float t = (e.deathTime + partial - 1) / 20f;
                float fling = smooth(t / 0.3f);
                rightArm.xRot = Mth.lerp(fling, rightArm.xRot, -2.4f);
                leftArm.xRot = Mth.lerp(fling, leftArm.xRot, -2.1f);
                rightArm.zRot = Mth.lerp(fling, rightArm.zRot, 0.5f);
                leftArm.zRot = Mth.lerp(fling, leftArm.zRot, -0.6f);
                head.xRot = Mth.lerp(fling, head.xRot, -0.4f);
                bow = Mth.lerp(fling, bow, -0.15f);
            }

            // the showing's leans: forward over the lit ground, toward the trunk for the book, a nod giving it
            if (show >= 0) {
                bow += 0.03f * smooth((show - StrangerEntity.CALL_END) / 14) * (1 - smooth((show - StrangerEntity.MAGIC_END) / 8))
                        + 0.07f * spring((show - StrangerEntity.PATH_AT + 4) / 22) * (1 - smooth((show - StrangerEntity.MAGIC_END + 12) / 12))
                        + 0.2f * hump(show, StrangerEntity.MAGIC_END, StrangerEntity.FETCH_END - 4) + 0.06f * smooth((show - StrangerEntity.FETCH_END + 8) / 8);
            }
            if (gift >= 0) bow += 0.06f * (1 - smooth((gift - 6) / 14)) + 0.06f * hump(gift, 0, 10);
            if (back >= 0) bow += 0.2f * hump(back, 0, 18);

            float dip = 0, over = 0;
            turned = 0;
            var phase = e.runPhase();
            if (phase != StrangerRun.Phase.NONE) {
                float t = e.runTime(partial);
                Gait g = gait(e, partial);
                over = g.over;
                // the head's own turn is told against the body as it is, not as it is drawn
                head.yRot += Mth.wrapDegrees(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) - g.yaw) * Mth.DEG_TO_RAD;
                // a stride no wider than legs go, and the hips sink with it, so that a foot is on the ground
                float stride = Mth.lerp(run, 1, 0.6f);
                rightLeg.xRot *= stride;
                leftLeg.xRot *= stride;
                dip += 11 * run * (1 - Mth.cos(Math.max(Math.abs(rightLeg.xRot), Math.abs(leftLeg.xRot))));
                // she has seen him: he is quite still, his head goes slowly over to one side, and a hand comes up out of the cloak
                float meet = phase == StrangerRun.Phase.MEET ? t : phase == StrangerRun.Phase.RUN && t < 5 ? 40 : -1;
                if (meet >= 0 && seated < 0.1f) {
                    float let = phase == StrangerRun.Phase.RUN ? 1 - smooth(t / 5) : 1;
                    head.zRot += 0.34f * let * spring((meet - 4) / 26);
                    aimAt(rightArm, -6.2f, 5.5f - 3.5f * spring((meet - 14) / 20), -10, let * smooth((meet - 9) / 9));
                }
                switch (phase) {
                    case RUN -> {
                        // a crouch before he is off, then leaning far into it, the lean itself coming in with a swing
                        dip = 2.6f * hump(t, 0, 9);
                        bow += 0.14f * hump(t, 0, 7) + 0.2f * run * spring((t - 4) / 20);
                        // the arms kept low while he looks back, or the shoulder would hide the eye
                        float low = smooth(Math.abs(over));
                        rightArm.xRot *= 1 - 0.6f * low;
                        leftArm.xRot *= 1 - 0.6f * low;
                    }
                    case WAIT -> {
                        bow += 0.12f * (1 - spring(t / 18)) + 0.035f * Mth.sin(age * 0.16f) * (1 - smooth(t / 90));
                        // come on: the hand drawn up and in, twice, then the head to one side while he waits for an answer
                        float c = (t - 16) % 84;
                        if (t > 16 && still > 0) {
                            float up = still * smooth(c / 9) * (1 - smooth((c - 40) / 12)), curl = hump(c, 9, 22) + hump(c, 23, 36);
                            aimAt(rightArm, -6.2f + 2.4f * curl, 4.5f - 1.5f * curl, -10.5f + 4.5f * curl, up);
                            head.zRot += 0.26f * still * smooth((c - 38) / 12) * (1 - smooth((c - 68) / 14));
                        }
                    }
                    case GO -> {
                        bow += 0.22f * smooth(t / 5);
                        dip = 1.2f * smooth(t / 5);
                        aimAt(rightArm, -5.5f, -4.5f, -3f, smooth(t / 4));
                    }
                    default -> { }
                }
                // the arch: drawn back, then one round sweep with the whole arm, and the hand thrown open towards it
                float drawn = PassageClient.drawing(e.position(), partial);
                if (drawn >= 0 && phase != StrangerRun.Phase.GO) {
                    int ring = com.fimkov.witchsatelier.world.labyrinth.Passages.DRAWN;
                    float hold = smooth(drawn / 3) * (1 - smooth((drawn - ring - 5) / 7));
                    Vec3 tip = PassageClient.tip(e.position(), partial);
                    if (tip != null) {
                        // the whole arm out after the line, wherever on the wall it is just then
                        Vec3 r = tip.subtract(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()))
                                .yRot((g.yaw - 180) * Mth.DEG_TO_RAD).scale(16 / STATURE);
                        aimAt(rightArm, (float) -r.x, 24 - (float) r.y, (float) r.z, hold);
                        // the shoulders go round with it, and the other arm out behind for the balance
                        float lean = Mth.clamp((float) -r.x / 30, -0.5f, 0.5f) * hold;
                        over -= lean * 0.5f;
                        leftArm.xRot = Mth.lerp(hold, leftArm.xRot, 0.7f);
                        leftArm.zRot = Mth.lerp(hold, leftArm.zRot, -0.7f);
                        bow += 0.16f * hold * (0.6f + (float) (12 - r.y) / 30);
                    }
                    bow -= 0.16f * hump(drawn, 0, 5);
                }
            }

            var drop = com.fimkov.witchsatelier.client.fx.DropScene.lean(e);
            if (drop != null) {
                bow = drop.bow();
                head.setRotation(drop.nod(), drop.turn(), drop.side());
            }
            hipBow(bow);
            if (drop != null) {
                rightArm.setRotation(drop.right()[0], drop.right()[1], drop.right()[2]);
                leftArm.setRotation(drop.left()[0], drop.left()[1], drop.left()[2]);
                rightLeg.xRot = drop.rightLeg();
                leftLeg.xRot = drop.leftLeg();
            }
            setAllVisible(drop == null || drop.part() != 2);
            if (Math.abs(over) > 0.002f) twist(over * 0.65f, over * 1.6f);
            lowerBy(lower + dip);
            legs(fwd, cross);

            // seated, the hands rest in the lap; the right one goes down to the ground while sitting or rising
            float lap = seated * (1 - (busy ? 1 : 0));
            if (lap > 0) {
                aimAt(rightArm, -LAP[0], LAP[1] + 0.5f * Mth.sin(age * 0.07f + seed), LAP[2], lap);
                aimAt(leftArm, LAP[0], LAP[1] + 0.5f * Mth.sin(age * 0.07f + seed), LAP[2], lap);
                rightArm.yRot = -0.25f * lap;
                leftArm.yRot = 0.25f * lap;
            }
            if (hand > 0) aimAt(rightArm, -9f, 24.5f, -1f, hand);

            bookMode = 0;
            bookScale = 0;
            if (busy) showing(e, show, gift, back, age, seed);
            hat.copyFrom(head);
        }

        /** The showing, the giving and the putting back, seated: hands placed in model space, arms aimed at them. */
        private void showing(StrangerEntity e, float t, float g, float r, float age, float seed) {
            float breathe = 0.4f * Mth.sin(age * 0.07f + seed);
            float[] lapR = {-LAP[0], LAP[1], LAP[2]}, lapL = {LAP[0], LAP[1], LAP[2]};
            float[] holdR = {-HOLD[0], HOLD[1] + breathe, HOLD[2]}, holdL = {HOLD[0], HOLD[1] + breathe, HOLD[2]};
            float[] rh = lapR.clone(), lh = lapL.clone();
            int mode = 0;
            float scale = 0;
            if (t >= 0) {
                int c = StrangerEntity.CALL_END, p0 = StrangerEntity.PATH_AT;
                // the call: a small dip first, then the head comes up and the open hand rises with one slow beckon
                float up = spring((t - 4) / 16) * (1 - smooth((t - c + 4) / 12));
                float[] call = {-6.5f, 9.5f - 1.8f * hump(t, 14, 30), -10.5f + 2.2f * hump(t, 14, 30)};
                rh = mix(rh, call, up);
                rh[1] += 0.9f * hump(t, 0, 5);
                head.xRot += 0.06f * hump(t, 0, 5) - 0.16f * smooth((t - 4) / 8) * (1 - smooth((t - c) / 12));
                // speaking of magic: the hand opens upward, palm up, rising a little as if offering the world
                int w0 = StrangerEntity.WONDER_AT;
                float open = spring((t - w0) / 18) * (1 - smooth((t - StrangerEntity.CARRIAGE_AT + 14) / 10));
                rh = mix(rh, new float[]{-5.8f, 12.5f - 1.2f * hump(t, w0 + 4, StrangerEntity.CARRIAGE_AT - 10), -11f}, open);
                head.zRot += 0.07f * open;
                // the carriage: the hand gathered to the chest (the wind-up), then raised slowly, open, while the vision
                // gathers over it, and let go as softly as a bird; held up there, following the carriage round, the cone tipping back
                // to watch it climb; then down to the lap
                int k0 = StrangerEntity.CARRIAGE_AT, s0 = StrangerEntity.SPRING_AT;
                float gather = smooth((t - k0 + 12) / 8) * (1 - smooth((t - k0) / 4));
                rh = mix(rh, new float[]{-3.4f, 9.5f, -6f}, gather);
                float fling = spring((t - k0) / 26) * (1 - smooth((t - s0 + 20) / 18));
                float follow = smooth((t - k0 - StrangerMagic.FORM) / (StrangerMagic.FLIGHT * 0.55f));
                rh = mix(rh, new float[]{-6.5f + 4.5f * follow, -1.5f - 1.5f * follow, -9.5f + 2f * follow}, fling);
                head.xRot += 0.08f * gather - 0.42f * fling * (0.4f + 0.6f * follow);
                head.yRot -= 0.3f * fling * Mth.sin(follow * Mth.PI);
                // the spring: the hand drawn back again, then held out low and palm down over the cobbles between
                // them, and lifted slowly as if drawing the water up after it; then back to the lap
                float gather2 = smooth((t - s0 + 10) / 6) * (1 - smooth((t - s0 + 1) / 5));
                rh = mix(rh, new float[]{-3.2f, 10f, -6f}, gather2);
                float over = spring((t - s0 + 1) / 18) * (1 - smooth((t - s0 - 40) / 12));
                float draw = smooth((t - s0 - 8) / 24);
                rh = mix(rh, new float[]{-3.8f, 15.5f - 4.5f * draw, -13.5f}, over);
                head.xRot += 0.06f * gather2 + over * (0.3f - 0.18f * draw);
                // the path: the hand drawn back to the chest (the wind-up), then swept out low over the visitor's feet
                // with a little overshoot, held there, drifting, while the stones burn; then back to the lap
                float wind = smooth((t - p0 + 18) / 10) * (1 - smooth((t - p0 + 4) / 6));
                rh = mix(rh, new float[]{-3.2f, 9.8f, -5.5f}, wind);
                float out = spring((t - p0 + 4) / 22) * (1 - smooth((t - StrangerEntity.MAGIC_END + 14) / 14));
                float sweep = 1.6f * StrangerRenderer.drift(t * 6, 0.7f);
                rh = mix(rh, new float[]{-4.5f + sweep, 16.5f, -13.5f}, out);
                head.xRot += 0.08f * wind + 0.22f * out;
                if (out > 0.5f) lh = mix(lh, new float[]{LAP[0] + 0.6f, LAP[1] - 0.4f, LAP[2] - 0.8f}, out);
                // the fetch: the head to the trunk, the right hand down into it, out with a book, both hands to the hold
                int f0 = StrangerEntity.MAGIC_END;
                float look = smooth((t - f0) / 6) * (1 - smooth((t - f0 - 18) / 6));
                head.yRot = Mth.lerp(look, head.yRot, 0.55f);
                head.xRot = Mth.lerp(look, head.xRot, 0.3f);
                float reach = smooth((t - f0 - 3) / 8) * (1 - smooth((t - f0 - 14) / 8));
                float[] in = {TRUNK[0], TRUNK[1] + 1.8f * hump(t, f0 + 10, f0 + 16), TRUNK[2]};
                rh = mix(rh, in, reach);
                float hold = smooth((t - f0 - 16) / 9);
                rh = mix(rh, holdR, hold);
                lh = mix(lh, holdL, smooth((t - f0 - 18) / 8));
                if (t > f0 + 13) {
                    mode = t < f0 + 22 ? 1 : 2;
                    scale = smooth((t - f0 - 13) / 2);
                }
            }
            if (g >= 0) {
                // taken: a small push forward and a nod as it goes, then the hands back to the lap
                float push = hump(g, 0, 8);
                float home = spring((g - 6) / 18);
                rh = mix(new float[]{holdR[0], holdR[1], holdR[2] - 1.5f * push}, lapR, home);
                lh = mix(new float[]{holdL[0], holdL[1], holdL[2] - 1.5f * push}, lapL, home);
                head.xRot += 0.22f * hump(g, 1, 14);
                mode = 2;
                scale = 1 - smooth((g - 3) / 4);
            }
            if (r >= 0) {
                // not taken: carried back to the trunk in the right hand and laid in, then back to the lap
                float go = smooth(r / 8) * (1 - smooth((r - 11) / 9));
                float[] at = mix(holdR, TRUNK, smooth(r / 9));
                rh = mix(lapR, at, Math.max(go, 1 - smooth(r / 2)));
                lh = mix(holdL, lapL, smooth(r / 8));
                head.yRot = Mth.lerp(go, head.yRot, 0.6f);
                mode = 1;
                scale = 1 - smooth((r - 8) / 3);
            }
            aimAt(rightArm, rh[0], rh[1], rh[2], 1);
            aimAt(leftArm, lh[0], lh[1], lh[2], 1);
            if (mode != 0 && scale > 0.01f) {
                float[] a = hand(rightArm), b = hand(leftArm);
                bookMode = mode;
                bookScale = scale;
                if (mode == 1) {
                    bookX = a[0] + 0.5f; bookY = a[1] - 2.8f; bookZ = a[2] - 1.2f; bookTilt = 10;
                } else {
                    // held up by its lower corners, the cover to the visitor, standing in front of the rods
                    bookX = (a[0] + b[0]) / 2; bookY = (a[1] + b[1]) / 2 - 3.2f; bookZ = Math.min(a[2], b[2]) - 1.2f; bookTilt = 8;
                }
            }
        }

        private static float[] mix(float[] a, float[] b, float w) {
            return new float[]{Mth.lerp(w, a[0], b[0]), Mth.lerp(w, a[1], b[1]), Mth.lerp(w, a[2], b[2])};
        }

        /** How many degrees further round his head is than the entity's, for the hat. */
        float turned;

        /** Turns the trunk with the arms by so much about its own spine, however it is bent, and the head by {@code more} beyond that. */
        private void twist(float by, float more) {
            var turn = new org.joml.Quaternionf().rotateX(body.xRot).rotateY(by).rotateX(-body.xRot);
            for (ModelPart p : new ModelPart[]{body, rightArm, leftArm}) {
                var at = turn.transform(new org.joml.Vector3f(p.x, p.y - 12, p.z));
                p.setPos(at.x, at.y + 12, at.z);
                var to = turn.mul(new org.joml.Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot), new org.joml.Quaternionf()).getEulerAnglesZYX(new org.joml.Vector3f());
                p.setRotation(to.x, to.y, to.z);
            }
            head.yRot += by + more;
            turned = (by + more) * Mth.RAD_TO_DEG;
        }

        /** Lowers everything above the hips by l pixels: seated, the hips sit on the ground. */
        private void lowerBy(float l) {
            body.y += l;
            head.y += l;
            rightArm.y += l;
            leftArm.y += l;
            rightLeg.y = 12 + l;
            leftLeg.y = 12 + l;
        }

        /** The legs swung forward (f) and crossed at the shins (c), the right over the left. */
        private void legs(float f, float c) {
            if (f <= 0 && c <= 0) return;
            rightLeg.xRot = Mth.lerp(f, rightLeg.xRot, -1.48f);
            leftLeg.xRot = Mth.lerp(f, leftLeg.xRot, -1.48f);
            rightLeg.yRot = -0.62f * c;
            leftLeg.yRot = 0.62f * c;
            rightLeg.zRot = Mth.lerp(f, rightLeg.zRot, 0);
            leftLeg.zRot = Mth.lerp(f, leftLeg.zRot, 0);
            rightLeg.y -= 1.3f * c;
            rightLeg.z -= 0.5f * c;
        }

        /**
         * Bends the upper body forward (or back) about the hips by b: the legs stay where they are, the body turns
         * about the hip, and the head and the arms ride on its top.
         */
        private void hipBow(float b) {
            float c = Mth.cos(b), s = Mth.sin(b);
            float ny = 12 - 12 * c, nz = -12 * s;
            // set outright, not added: the base model resets the heights but not the depths
            body.xRot += b;
            body.y = ny;
            body.z = nz;
            head.y = ny;
            head.z = nz;
            // the shoulders sit 2 below the neck on the body
            rightArm.y = leftArm.y = ny + 2 * c;
            rightArm.z = leftArm.z = nz + 2 * s;
            rightArm.xRot += b;
            leftArm.xRot += b;
        }
    }

    // ------------------------------------------------------------------------------------------------- layers

    /** The cloth cloak under the feather ruff; seated, spread on the ground round the figure. */
    private static final class Cloak extends RenderLayer<StrangerEntity, Model> {
        private HumanoidModel<StrangerEntity> model;

        Cloak(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            var drop = com.fimkov.witchsatelier.client.fx.DropScene.lean(e);
            if (drop != null && drop.part() == 2) return;
            if (model == null) model = (HumanoidModel<StrangerEntity>) WitchModels.bake(StrangerAttire.CLOAK);
            getParentModel().copyPropertiesTo(model);
            model.setAllVisible(true);
            StrangerAttire.moveCloak(model, e, limbSwing, amount, partialTick, age, getParentModel().seated);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CLOAK)), light, LivingEntityRenderer.getOverlayCoords(e, 0));
            if (drop != null) com.fimkov.witchsatelier.client.fx.DropScene.wings(e, getParentModel(), pose, buffers, light);
        }
    }

    /** The cone with the eye, the rods and the ribbon, on springs. */
    private static final class Hat extends RenderLayer<StrangerEntity, Model> {
        private HumanoidModel<StrangerEntity> model;

        Hat(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            var drop = com.fimkov.witchsatelier.client.fx.DropScene.lean(e);
            if (drop != null && drop.part() == 1) return;
            if (model == null) model = (HumanoidModel<StrangerEntity>) WitchModels.bake(StrangerAttire.HAT);
            getParentModel().copyPropertiesTo(model);
            model.setAllVisible(false);
            model.head.visible = true;
            HatSway.apply(model, e, partialTick, age, getParentModel().turned, drop == null && e.runPhase() == StrangerRun.Phase.NONE ? 9 : 0.34f);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(HAT)), light, LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }

    /** The book from the trunk, drawn where the model put it: in the right hand, or held out in both. */
    private static final class Book extends RenderLayer<StrangerEntity, Model> {
        private final ItemInHandRenderer items;
        private ItemStack book, pen;

        Book(RenderLayerParent<StrangerEntity, Model> parent, ItemInHandRenderer items) {
            super(parent);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            Model m = getParentModel();
            if (m.bookMode == 0 || m.bookScale <= 0.01f) return;
            if (book == null) book = new ItemStack(ModItems.GRIMOIRE.get());
            pose.pushPose();
            pose.translate(m.bookX / 16f, m.bookY / 16f, m.bookZ / 16f);
            // model space has y down: turn it the right way up, the cover toward the front
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            if (m.bookTilt != 0) pose.mulPose(Axis.XP.rotationDegrees(m.bookTilt));
            float sc = 0.5f * m.bookScale;
            pose.scale(sc, sc, sc);
            items.renderItem(e, book, ItemDisplayContext.FIXED, false, pose, buffers, light);
            if (m.bookMode == 2) {
                // held out, the pen lies across the cover, its capped vial up to one side: the "wand" that comes with it
                if (pen == null) pen = com.fimkov.witchsatelier.item.InkPenItem.withInkAttached();
                pose.translate(0.02f, 0.02f, -0.07f);
                pose.mulPose(Axis.ZP.rotationDegrees(-38));
                pose.scale(0.82f, 0.82f, 0.82f);
                items.renderItem(e, pen, ItemDisplayContext.FIXED, false, pose, buffers, light);
            }
            pose.popPose();
        }
    }
}
