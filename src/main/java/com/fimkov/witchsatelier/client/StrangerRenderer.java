package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.ClothMotion;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.StrangerLooks;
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
 * The Stranger: Iguin, the masked Brimmed Cap who sold Coco the picture book at the festival. A cloth cloak and a hat that
 * sway on springs, and a body that moves with wind-up and follow-through: hands folded at rest, now and then a touch
 * to the hat; a hip bow into the walk and a deeper lean when it runs; a recoil when hurt; the giving of the gift (a
 * small circle drawn in the air, then the book held out with a bow); a turn in the cloak when it leaves; a stagger and
 * a fall when it dies.
 * Mock round: {@link #look} picks one of the looks in {@link StrangerLooks} (0 is the old one, to compare).
 */
public class StrangerRenderer extends HumanoidMobRenderer<StrangerEntity, StrangerRenderer.Model> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "stranger"), "main");
    /** Which look is drawn: 1 (manga) or 2 (anime colours), or 0 for the old one. */
    public static int look = 1;

    private static final ResourceLocation OLD_SKIN = tex("stranger");
    private static final ResourceLocation[] SKINS = new ResourceLocation[StrangerLooks.COUNT + 1];
    private static final ResourceLocation[] CLOAKS = new ResourceLocation[StrangerLooks.COUNT + 1];
    private static final ResourceLocation[] HATS = new ResourceLocation[StrangerLooks.COUNT + 1];
    private static final RenderType[] HAT_GLOW = new RenderType[StrangerLooks.COUNT + 1];
    private static final RenderType[] EYES = new RenderType[StrangerLooks.COUNT + 1];

    static {
        EYES[0] = RenderType.eyes(tex("stranger_eyes"));
        for (int i = 1; i <= StrangerLooks.COUNT; i++) {
            SKINS[i] = tex("stranger_" + i);
            CLOAKS[i] = tex("stranger_cloak_" + i);
            HATS[i] = tex("stranger_hat_" + i);
            HAT_GLOW[i] = RenderType.eyes(tex("stranger_hat_" + i + "_glow"));
            EYES[i] = RenderType.eyes(tex("stranger_eyes_" + i));
        }
    }

    public static LayerDefinition layer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 64);
    }

    /** The body's layer and the looks' cloaks and hats. */
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(LAYER, StrangerRenderer::layer);
        StrangerLooks.registerLayers(e);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + name + ".png");
    }

    private static int look() {
        return Mth.clamp(look, 0, StrangerLooks.COUNT);
    }

    public StrangerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5f);
        addLayer(new OldAttire(this, WitchModels.MANTLE, tex("stranger_mantle")));
        addLayer(new OldAttire(this, WitchModels.HAT, tex("stranger_hat")));
        addLayer(new Cloak(this));
        addLayer(new Hat(this));
        addLayer(new Eyes(this));
        addLayer(new Gift(this, ctx.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(StrangerEntity entity) {
        return look() == 0 ? OLD_SKIN : SKINS[look()];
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
                // gathering in: a lean back, the book drawn to the chest, the other hand rising
                {9, -0.1f, -1.15f, -0.75f, 0, -1.55f, 0.15f, 0, -0.05f},
                // the small circle in the air (the circle itself is laid over the left arm below)
                {28, -0.06f, -1.1f, -0.7f, 0, -1.6f, 0.25f, 0, 0.15f},
                // held out with a bow, the free hand swept open
                {34, 0.42f, -1.55f, -0.08f, 0, -0.35f, 0.2f, -0.75f, 0.2f},
                {39, 0.34f, -1.45f, -0.1f, 0, -0.25f, 0.15f, -0.6f, 0.12f},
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

            // now and then, at rest, a touch to the hat: the hand comes up, the head dips, a beat, and down again
            float cycle = (age + seed * 40) % 260;
            if (still > 0 && cycle < 44) {
                float up = smooth(cycle / 12) - smooth((cycle - 26) / 16);
                float dip = smooth((cycle - 8) / 8) - smooth((cycle - 24) / 14);
                float k = still * up;
                rightArm.xRot = Mth.lerp(k, rightArm.xRot, -2.55f);
                rightArm.yRot = Mth.lerp(k, rightArm.yRot, -0.35f);
                rightArm.zRot = Mth.lerp(k, rightArm.zRot, 0.15f);
                head.xRot += still * dip * 0.28f;
                bow += still * dip * 0.06f;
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

    /** The cloth cloak of the chosen look. */
    private static final class Cloak extends RenderLayer<StrangerEntity, Model> {
        private final HumanoidModel<?>[] models = new HumanoidModel<?>[StrangerLooks.COUNT + 1];

        Cloak(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            int l = look();
            if (l == 0) return;
            if (models[l] == null) models[l] = WitchModels.bake(StrangerLooks.cloakLayer(l));
            HumanoidModel<StrangerEntity> m = (HumanoidModel<StrangerEntity>) models[l];
            getParentModel().copyPropertiesTo(m);
            m.setAllVisible(true);
            StrangerLooks.moveCloak(m, l, e, limbSwing, amount, partialTick, age);
            m.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CLOAKS[l])), light, LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }

    /** The hat of the chosen look, on springs, and whatever of it glows. */
    private static final class Hat extends RenderLayer<StrangerEntity, Model> {
        private final HumanoidModel<?>[] models = new HumanoidModel<?>[StrangerLooks.COUNT + 1];

        Hat(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            int l = look();
            if (l == 0) return;
            if (models[l] == null) models[l] = WitchModels.bake(StrangerLooks.hatLayer(l));
            HumanoidModel<StrangerEntity> m = (HumanoidModel<StrangerEntity>) models[l];
            getParentModel().copyPropertiesTo(m);
            m.setAllVisible(false);
            m.head.visible = true;
            HatSway.apply(m, e, partialTick, age);
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0);
            m.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(HATS[l])), light, overlay);
            if (e.deathTime == 0) m.renderToBuffer(pose, buffers.getBuffer(HAT_GLOW[l]), 0xF000F0, overlay);
        }
    }

    /** Glints in the shadow of the face. */
    private static final class Eyes extends RenderLayer<StrangerEntity, Model> {
        Eyes(RenderLayerParent<StrangerEntity, Model> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float amount,
                           float partialTick, float age, float yaw, float pitch) {
            if (e.deathTime > 0) return;
            getParentModel().renderToBuffer(pose, buffers.getBuffer(EYES[look()]), 0xF000F0, LivingEntityRenderer.getOverlayCoords(e, 0));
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

    /** The old look (look 0): the shared mantle and pointed hat models in the Stranger's colours. */
    private static final class OldAttire extends RenderLayer<StrangerEntity, Model> {
        private final ModelLayerLocation loc;
        private final ResourceLocation texture;
        private HumanoidModel<StrangerEntity> model;

        OldAttire(RenderLayerParent<StrangerEntity, Model> parent, ModelLayerLocation loc, ResourceLocation texture) {
            super(parent);
            this.loc = loc;
            this.texture = texture;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack pose, MultiBufferSource buffers, int light, StrangerEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (look() != 0) return;
            if (model == null) model = (HumanoidModel<StrangerEntity>) WitchModels.bake(loc);
            getParentModel().copyPropertiesTo(model);
            model.setAllVisible(true);
            ClothMotion.apply(model, e, limbSwing, limbSwingAmount, ageInTicks, 0);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light,
                    LivingEntityRenderer.getOverlayCoords(e, 0));
        }
    }
}
