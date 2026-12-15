package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.StrangerAttire;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.entity.StrangerEntity;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stranger: Iguin, the masked Brimmed Cap who sold Coco the picture book at the festival, in the anime's colours
 * ({@link StrangerAttire}). A cloth cloak under a feather ruff and a tall cone that sway on springs, and a body that
 * moves with wind-up and follow-through: hands folded at rest, now and then a slow tilt of the cone to one side as if
 * listening; a hip bow into the walk and a deeper lean when it runs; a recoil when hurt; the giving of the gift (a
 * small circle drawn in the air, then the book held out at the chest with a bow from the hips); a turn in the cloak
 * when it leaves; a stagger and a fall when it dies.
 */
public class StrangerRenderer extends HumanoidMobRenderer<StrangerEntity, StrangerRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "stranger"), "main");
    private static final ResourceLocation SKIN = tex("stranger");
    private static final ResourceLocation CLOAK = tex("stranger_cloak");
    private static final ResourceLocation HAT = tex("stranger_hat");

    public static LayerDefinition layer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64);
    }

    /** The body's layer, the cloak's and the hat's. */
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(LAYER, StrangerRenderer::layer);
        StrangerAttire.registerLayers(e);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + name + ".png");
    }

    public StrangerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5f);
        addLayer(new Cloak(this));
        addLayer(new Hat(this));
        addLayer(new Gift(this, ctx.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(StrangerEntity entity) {
        return SKIN;
    }

    @Override
    protected void scale(StrangerEntity e, PoseStack pose, float partialTick) {
        float s = 1;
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
        pose.scale(1.04f * s * w, 1.06f * s * h, 1.04f * s * w);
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
        super.setupRotations(e, pose, bob, yBodyRot, partialTick, scale);
        float v = e.vanishTime(partialTick);
        if (v >= 0 && v < StrangerEntity.VANISH_TICKS) {
            // it turns in its cloak, slowly and then fast
            float t = Mth.clamp((v - 8) / (StrangerEntity.VANISH_TICKS - 8), 0, 1);
            pose.mulPose(Axis.YP.rotationDegrees(-540 * t * t));
        }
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

    // ------------------------------------------------------------------------------------------------- model

    public static class Model extends HumanoidModel<StrangerEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        /** Key poses of the giving: tick, hip bow, right arm x/y/z, left arm x/y/z, head x. */
        private static final float[][] GIFT = {
                {0, 0, -0.6f, -0.55f, 0, -0.6f, 0.55f, 0, 0},
                // gathering in: a lean back, the book drawn in low against the chest, the other hand rising beside it
                {9, -0.08f, -0.7f, -0.7f, 0, -1.15f, 0.55f, -0.1f, -0.04f},
                // the small circle in the air, off to the side of the rods (laid over the left arm below)
                {28, -0.05f, -0.72f, -0.65f, 0, -1.2f, 0.6f, -0.15f, 0.06f},
                // held out at the chest with a bow from the hips, the free hand swept open and down
                {34, 0.26f, -1.15f, -0.1f, 0, -0.3f, 0.2f, -0.7f, 0.1f},
                {39, 0.22f, -1.1f, -0.12f, 0, -0.22f, 0.15f, -0.55f, 0.06f},
                // up again, a little past upright, and settled
                {47, -0.05f, -0.7f, -0.45f, 0, -0.5f, 0.45f, -0.1f, -0.04f},
                {56, 0, -0.6f, -0.55f, 0, -0.6f, 0.55f, 0, 0}};

        private static float[] key(float t) {
            float[] out = new float[GIFT[0].length - 1];
            for (int i = 0; i + 1 < GIFT.length; i++) {
                float[] a = GIFT[i], b = GIFT[i + 1];
                if (t > b[0] && i + 2 < GIFT.length) continue;
                float u = smooth((t - a[0]) / (b[0] - a[0]));
                for (int k = 0; k < out.length; k++) out[k] = Mth.lerp(u, a[k + 1], b[k + 1]);
                return out;
            }
            return out;
        }

        @Override
        public void setupAnim(StrangerEntity e, float limbSwing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, amount, age, yaw, pitch);
            float partial = age - e.tickCount;
            amount = Mth.clamp(amount, 0, 1);
            float still = Mth.clamp(1 - amount * 4, 0, 1);
            float run = Mth.clamp((amount - 0.55f) / 0.35f, 0, 1);
            float seed = (e.getId() % 97) * 0.37f;

            // walking: a soft arm swing kept close in, hands drifting back toward the fold as the stride shortens;
            // running: arms pumping wider
            float swing = Mth.lerp(run, 0.45f, 0.9f);
            rightArm.xRot *= swing;
            leftArm.xRot *= swing;
            rightArm.zRot += 0.06f + 0.12f * run;
            leftArm.zRot -= 0.06f + 0.12f * run;

            // at rest the hands are folded in front, the breath lifting them a little
            float breath = Mth.sin(age * 0.07f + seed) * 0.03f;
            rightArm.xRot = Mth.lerp(still, rightArm.xRot, -0.6f + breath);
            leftArm.xRot = Mth.lerp(still, leftArm.xRot, -0.6f + breath);
            rightArm.yRot = Mth.lerp(still, rightArm.yRot, -0.55f);
            leftArm.yRot = Mth.lerp(still, leftArm.yRot, 0.55f);
            // set outright: the base model never resets the head's roll
            head.zRot = still * 0.1f * drift(age, seed);
            head.xRot += still * 0.04f * drift(age * 0.7f, seed + 1);

            // the hip bow: into the walk, more into the run, and a breath at rest
            float bow = 0.05f * amount + 0.16f * run + still * 0.012f * Mth.sin(age * 0.07f + seed);

            // now and then, at rest, a slow tilt of the cone to one side as if listening: a small dip the other way
            // first, over and held, then back past upright and settled (the hat's springs trail the tip and ribbon)
            float cycle = (age + seed * 40) % 260;
            if (still > 0 && cycle < 70) {
                float side = ((int) ((age + seed * 40) / 260) & 1) == 0 ? 1 : -1;
                float tilt = -0.05f * Mth.sin(Mth.clamp(cycle / 8, 0, 1) * Mth.PI)
                        + 0.24f * (smooth((cycle - 4) / 18) - spring(Mth.clamp((cycle - 40) / 30, 0, 1)));
                head.zRot += still * side * tilt;
                head.xRot += still * 0.06f * (smooth((cycle - 6) / 18) - smooth((cycle - 40) / 20));
            }

            // the giving
            float g = e.giftTime(partial);
            if (g >= 0) {
                float[] k = key(g);
                float w = smooth(g / 4) * (1 - smooth((g - 50) / 6));
                bow = Mth.lerp(w, bow, k[0]);
                rightArm.xRot = Mth.lerp(w, rightArm.xRot, k[1]);
                rightArm.yRot = Mth.lerp(w, rightArm.yRot, k[2]);
                rightArm.zRot = Mth.lerp(w, rightArm.zRot, k[3]);
                leftArm.xRot = Mth.lerp(w, leftArm.xRot, k[4]);
                leftArm.yRot = Mth.lerp(w, leftArm.yRot, k[5]);
                leftArm.zRot = Mth.lerp(w, leftArm.zRot, k[6]);
                head.xRot = Mth.lerp(w, head.xRot, k[7]);
                if (g > 9 && g < 30) {
                    // one slow circle drawn with the fingertip, easing in and out
                    float c = smooth((g - 9) / 19) * Mth.TWO_PI;
                    float r = Mth.sin(smooth((g - 9) / 19) * Mth.PI);
                    leftArm.xRot += Mth.cos(c) * 0.28f * r;
                    leftArm.yRot += Mth.sin(c) * 0.32f * r;
                }
            }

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

            hipBow(bow);
            hat.copyFrom(head);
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

    /** The cloth cloak under the feather ruff. */
    private static final class Cloak extends RenderLayer<StrangerEntity, Model> {
        private HumanoidModel<StrangerEntity> model;

        Cloak(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            if (model == null) model = (HumanoidModel<StrangerEntity>) WitchModels.bake(StrangerAttire.CLOAK);
            getParentModel().copyPropertiesTo(model);
            model.setAllVisible(true);
            StrangerAttire.moveCloak(model, e, limbSwing, amount, partialTick, age);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CLOAK)), light, LivingEntityRenderer.getOverlayCoords(e, 0));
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
            if (model == null) model = (HumanoidModel<StrangerEntity>) WitchModels.bake(StrangerAttire.HAT);
            getParentModel().copyPropertiesTo(model);
            model.setAllVisible(false);
            model.head.visible = true;
            HatSway.apply(model, e, partialTick, age);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(HAT)), light, LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }

    /** The book in the hand while it is being given (only when the hand is empty: a trader may hold a potion). */
    private static final class Gift extends RenderLayer<StrangerEntity, Model> {
        private final ItemInHandRenderer items;
        private ItemStack book;

        Gift(RenderLayerParent<StrangerEntity, Model> parent, ItemInHandRenderer items) {
            super(parent);
            this.items = items;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            float g = e.giftTime(partialTick);
            if (g < 0 || g > 36 || !e.getMainHandItem().isEmpty()) return;
            if (book == null) book = new ItemStack(ModItems.GRIMOIRE.get());
            pose.pushPose();
            getParentModel().translateToHand(HumanoidArm.RIGHT, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(1 / 16f, 0.125f, -0.625f);
            items.renderItem(e, book, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
            pose.popPose();
        }
    }
}
