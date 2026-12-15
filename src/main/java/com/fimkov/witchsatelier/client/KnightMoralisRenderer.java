package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.RiteScene;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class KnightMoralisRenderer extends HumanoidMobRenderer<KnightMoralisEntity, HumanoidModel<KnightMoralisEntity>> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "knight_moralis"), "main");
    public static LayerDefinition layer() {
        return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(0.0f), 0), 64, 64);
    }

    public KnightMoralisRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(LAYER)), 0.5f);
        // the uniform over the posed body: hat, wings, hair, collar, coat, cape, and the seals under the shoes in flight
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, KnightMoralisEntity e,
                               float ls, float la, float pt, float age, float yaw, float pitch) {
                if (e.isInvisible()) return;
                KnightUniform.draw(pose, buffers, light, LivingEntityRenderer.getOverlayCoords(e, 0), getParentModel(), e, age);
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(KnightMoralisEntity e) {
        return KnightUniform.skin(e);
    }

    @Override
    protected void scale(KnightMoralisEntity e, PoseStack pose, float partialTick) {
        pose.scale(1.05f, 1.05f, 1.05f);
    }

    /** The whole figure leans into its flight and banks into turns, recoils when hit and gives at the knees on landing. */
    @Override
    protected void setupRotations(KnightMoralisEntity e, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale) {
        super.setupRotations(e, pose, bob, yBodyRot, partialTick, scale);
        if (e.deathTime > 0 || RiteScene.acting(e)) return;
        KnightMotion.State s = KnightMotion.of(e);
        float lean = s.pos[KnightMotion.LEAN] + 0.35f * s.pos[KnightMotion.RECOIL];
        float bank = s.pos[KnightMotion.BANK];
        float squat = Math.max(0, s.pos[KnightMotion.SQUAT]);
        // in flight a slow rise and fall, as if borne on the air
        float hover = s.pos[KnightMotion.FLY] * 0.05f * Mth.sin((e.tickCount + partialTick) * 0.09f);
        pose.translate(0, hover - squat * 0.06f, 0);
        pose.translate(0, 0.95f, 0);
        pose.mulPose(Axis.XP.rotation(lean));
        pose.mulPose(Axis.ZP.rotation(bank));
        pose.translate(0, -0.95f, 0);
    }

    public static class Model extends HumanoidModel<KnightMoralisEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(KnightMoralisEntity e, float limbSwing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, amount, age, yaw, pitch);
            float pt = Mth.clamp(age - e.tickCount, 0, 1);
            KnightMotion.State s = KnightMotion.step(e, age, pt, RiteScene.drag(e), 0);
            float[] p = s.pos;

            // walking: a measured stride, the arms held close; running, the body leans a little
            leftArm.xRot *= 0.55f;
            rightArm.xRot *= 0.7f;
            body.yRot = Mth.sin(limbSwing * 0.6662f) * 0.05f * amount;

            // flight on sylph shoes: legs straight and together, toes down, the heels touching; the pennant arm trails
            float fly = Mth.clamp(p[KnightMotion.FLY], 0, 1.2f);
            if (fly > 0.001f) {
                float drift = Mth.sin(age * 0.07f) * 0.05f;
                float f = Math.min(1, fly);
                rightLeg.xRot = Mth.lerp(f, rightLeg.xRot, 0.08f + drift);
                leftLeg.xRot = Mth.lerp(f, leftLeg.xRot, 0.2f - drift);
                rightLeg.yRot = Mth.lerp(f, rightLeg.yRot, 0.04f);
                leftLeg.yRot = Mth.lerp(f, leftLeg.yRot, -0.04f);
                rightLeg.zRot = Mth.lerp(f, rightLeg.zRot, -0.035f);
                leftLeg.zRot = Mth.lerp(f, leftLeg.zRot, 0.035f);
                float trail = Mth.clamp(s.airFwd * 0.06f, 0, 0.5f);
                // the pennant arm a little forward, so the staff stands upright as the body leans into the flight
                leftArm.xRot = Mth.lerp(f, leftArm.xRot, -0.5f + 0.25f * trail + 0.04f * Mth.sin(age * 0.06f));
                leftArm.zRot = Mth.lerp(f, leftArm.zRot, -0.14f - 0.03f * Mth.sin(age * 0.05f + 1));
                rightArm.xRot = Mth.lerp(f, rightArm.xRot, -0.35f + 0.5f * trail);
                rightArm.zRot = Mth.lerp(f, rightArm.zRot, 0.12f);
            }
            // the heel click of a takeoff: the legs snap in and spring back; the arms flick out and settle
            float click = p[KnightMotion.CLICK];
            rightLeg.zRot -= 0.06f * click;
            leftLeg.zRot += 0.06f * click;
            float spread = p[KnightMotion.SPREAD];
            rightArm.zRot += 0.09f * spread;
            leftArm.zRot -= 0.09f * spread;
            // landing: the knees give (the figure sinks in setupRotations) and the legs open a little
            float squat = Math.max(0, p[KnightMotion.SQUAT]);
            rightLeg.xRot -= 0.12f * squat;
            leftLeg.xRot += 0.06f * squat;
            // hit: thrown back from the head down, the arms lifted, then caught again
            float recoil = p[KnightMotion.RECOIL];
            head.xRot += 0.25f * recoil;
            rightArm.xRot += 0.15f * recoil;
            leftArm.xRot += 0.15f * recoil;

            // the binding light: the pennant hand points at the quarry
            s.goal[KnightMotion.BIND] = e.bindPose > 0 ? Math.min(1, e.bindPose / 6f) : 0;
            float bind = Mth.clamp(p[KnightMotion.BIND], 0, 1.1f);
            if (bind > 0.001f) {
                leftArm.xRot = Mth.lerp(bind, leftArm.xRot, -1.5f + head.xRot);
                leftArm.yRot = Mth.lerp(bind, leftArm.yRot, 0.1f + head.yRot);
                leftArm.zRot = Mth.lerp(Math.min(1, bind), leftArm.zRot, 0);
                body.xRot += 0.06f * bind;
            }

            cast(e, s, pt);

            // the pennant hand stays on the staff, which stands plumb beside the knight (PennantItemRenderer), except
            // while it points the binding light
            float hold = 1 - Math.min(1, bind);
            if (hold > 0 && e.getOffhandItem().getItem() instanceof com.fimkov.witchsatelier.item.artifact.CapturePennantItem) {
                ModelPart arm = e.isLeftHanded() ? rightArm : leftArm;
                arm.xRot = Mth.lerp(hold, arm.xRot, com.fimkov.witchsatelier.client.PennantItemRenderer.ARM_X);
                arm.yRot = Mth.lerp(hold, arm.yRot, 0);
                arm.zRot = Mth.lerp(hold, arm.zRot, com.fimkov.witchsatelier.client.PennantItemRenderer.armZ(!e.isLeftHanded()));
            }

            if (e.deathTime > 0) {
                float d = Math.min(1, (e.deathTime + pt) / 10f);
                d = d * d * (3 - 2 * d);
                head.xRot = Mth.lerp(d, head.xRot, 0.6f);
                rightArm.xRot = Mth.lerp(d, rightArm.xRot, -0.25f);
                leftArm.xRot = Mth.lerp(d, leftArm.xRot, -0.15f);
                rightArm.zRot = Mth.lerp(d, rightArm.zRot, 0.5f);
                leftArm.zRot = Mth.lerp(d, leftArm.zRot, -0.45f);
                rightLeg.xRot = Mth.lerp(d, rightLeg.xRot, 0.05f);
                leftLeg.xRot = Mth.lerp(d, leftLeg.xRot, -0.08f);
            }
            hat.copyFrom(head);
            PoseOverride.apply(e, this);
        }

        /**
         * Drawing an attack glyph in the air with the palm quire's hand, in step with the ink the server draws: the
         * hand is drawn back across the chest (the wind-up), comes up to point at the quarry and goes once round the
         * circle of ink, pushes the glyph off at its close, and then sinks back, overshooting a little as it settles.
         */
        private void cast(KnightMoralisEntity e, KnightMotion.State s, float pt) {
            float[] p = s.pos;
            float dx = 0, dy = 0, twist = 0;
            if (e.castPose > 0) {
                float d = KnightMoralisEntity.CAST_POSE - e.castPose + pt;
                float aimX = -1.45f + head.xRot, aimY = -0.05f + head.yRot;
                float tx, ty;
                if (d < 3) {
                    float w = smooth(d / 3);
                    tx = Mth.lerp(w, rightArm.xRot, -0.95f);
                    ty = Mth.lerp(w, rightArm.yRot, -0.55f);
                    twist = 0.22f * w;
                } else if (d < 14) {
                    // the ink's circle: begun at the hand's right, going up (the server's phase)
                    float a = Mth.TWO_PI * d / 14f;
                    tx = aimX - 0.3f * Mth.sin(a);
                    ty = aimY + 0.3f * Mth.cos(a);
                    twist = 0.22f * (1 - smooth(Math.min(1, (d - 3) / 3)));
                } else if (d < 17) {
                    tx = aimX - 0.15f;
                    ty = aimY;
                    twist = -0.12f * smooth((d - 14) / 3);
                } else {
                    tx = rightArm.xRot;
                    ty = rightArm.yRot;
                }
                dx = tx - rightArm.xRot;
                dy = ty - rightArm.yRot;
            }
            s.goal[KnightMotion.CAST_X] = dx;
            s.goal[KnightMotion.CAST_Y] = dy;
            s.goal[KnightMotion.TWIST] = twist;
            rightArm.xRot += p[KnightMotion.CAST_X];
            rightArm.yRot += p[KnightMotion.CAST_Y];
            body.yRot += p[KnightMotion.TWIST];
            if (Math.abs(p[KnightMotion.CAST_X]) > 0.3f) {
                // the other hand steadies the pennant against the push
                leftArm.xRot = Mth.lerp(0.5f, leftArm.xRot, -0.35f);
            }
        }

        private static float smooth(float x) {
            x = Mth.clamp(x, 0, 1);
            return x * x * (3 - 2 * x);
        }
    }
}
