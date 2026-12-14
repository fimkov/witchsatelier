package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.SealchairBlock;
import com.fimkov.witchsatelier.client.model.SealchairModels;
import com.fimkov.witchsatelier.entity.SealchairEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The sealchair up and walking, at rest as a block, and held as an item, all one model. Its walk is a slow trot on
 * diagonal pairs: each hoof lifts with a bend at the knee, the seat rides a little lower as the legs spread and shifts
 * its weight from side to side, and it leans into the walk on a spring, so it lags as it sets off and nods past
 * upright when it stops, its back swaying after it. When it gets up it dips first and springs up; when it settles it
 * slides onto its spot, sinks with a sigh and straightens.
 */
public class SealchairRenderer extends MobRenderer<SealchairEntity, SealchairRenderer.Model> {
    /** Which of the chair's looks is drawn: 0 cottage, 1 spindle, 2 hearth (see SealchairModels). */
    public static int look = 0;

    private final Model[] models;
    private final Map<SealchairEntity, Springs> springs = new WeakHashMap<>();

    public SealchairRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(SealchairModels.LAYERS[0])), 0.45f);
        models = bake(ctx.getModelSet());
    }

    static Model[] bake(EntityModelSet set) {
        Model[] out = new Model[SealchairModels.LAYERS.length];
        for (int i = 0; i < out.length; i++) out[i] = new Model(set.bakeLayer(SealchairModels.LAYERS[i]));
        return out;
    }

    static int lookIndex() {
        return Mth.clamp(look, 0, SealchairModels.LAYERS.length - 1);
    }

    @Override
    public void render(SealchairEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        model = models[lookIndex()];
        model.springs = springs.computeIfAbsent(e, k -> new Springs());
        super.render(e, yaw, pt, ps, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(SealchairEntity e) {
        return SealchairModels.TEXTURES[lookIndex()];
    }

    /** What the walk keeps from frame to frame: the lean of the seat, the sway of the back, the roll into a turn. */
    static final class Springs {
        float last = -1, lean, leanV, back, backV, roll, rollV;

        /** Moves x toward target as a spring does, stiffness k and damping c per tick; returns the new velocity. */
        static float[] step(float x, float v, float target, float k, float c, float dt) {
            for (float left = dt; left > 1e-4f; left -= 0.25f) {
                float h = Math.min(0.25f, left);
                v += (k * (target - x) - c * v) * h;
                x += v * h;
            }
            return new float[]{x, v};
        }
    }

    /** A pose for the model: how far through its gait it is, how hard it walks, and the springs' and the crouch's state. */
    record Pose(float phase, float amount, float time, float lean, float back, float roll, float crouch) {
        static final Pose REST = new Pose(0, 0, 0, 0, 0, 0, 0);
    }

    public static class Model extends EntityModel<SealchairEntity> {
        private final ModelPart root, body, back;
        private final ModelPart[] legs = new ModelPart[4], shins = new ModelPart[4];
        private static final String[] LEGS = {"fl", "fr", "bl", "br"};
        private final float bodyY;
        Springs springs;

        public Model(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            back = body.getChild("back");
            for (int i = 0; i < 4; i++) {
                legs[i] = body.getChild("leg_" + LEGS[i]);
                shins[i] = legs[i].getChild("shin_" + LEGS[i]);
            }
            bodyY = body.getInitialPose().y;
        }

        @Override
        public void setupAnim(SealchairEntity e, float limbSwing, float amount, float age, float yaw, float pitch) {
            if (e == null || springs == null) {
                pose(Pose.REST);
                return;
            }
            Springs s = springs;
            float dt = s.last < 0 ? 0 : Mth.clamp(age - s.last, 0, 2);
            s.last = age;
            float turn = Mth.wrapDegrees(e.yBodyRot - e.yBodyRotO);
            float[] l = Springs.step(s.lean, s.leanV, amount * 0.09f, 0.22f, 0.42f, dt);
            s.lean = l[0];
            s.leanV = l[1];
            // the back follows the seat late and swings past it: a softer spring, pushed by how fast the seat tips
            float[] b = Springs.step(s.back, s.backV, -s.leanV * 4f, 0.16f, 0.30f, dt);
            s.back = b[0];
            s.backV = b[1];
            float[] r = Springs.step(s.roll, s.rollV, Mth.clamp(-turn * 0.018f, -0.12f, 0.12f), 0.2f, 0.45f, dt);
            s.roll = r[0];
            s.rollV = r[1];
            pose(new Pose(limbSwing * 0.62f, amount, age, s.lean, s.back, s.roll, rise(age)));
        }

        /** Getting up: a dip as it gathers itself, a spring up a little past standing, and down to it again. */
        static float rise(float age) {
            float u = age / 14f;
            if (u >= 1) return 0;
            if (u < 0.35f) return 1.6f * ease(u / 0.35f);
            if (u < 0.65f) return Mth.lerp(ease((u - 0.35f) / 0.3f), 1.6f, -0.7f);
            return Mth.lerp(ease((u - 0.65f) / 0.35f), -0.7f, 0);
        }

        static float ease(float u) {
            u = Mth.clamp(u, 0, 1);
            return u * u * (3 - 2 * u);
        }

        void pose(Pose p) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float a = p.amount();
            float sin = Mth.sin(p.phase()), cos = Mth.cos(p.phase());
            float idle = 1 - Mth.clamp(a * 4, 0, 1);
            // the seat: lower as the legs spread, a slow breath when it stands, the springs' lean and roll, the crouch
            body.y = bodyY + 0.55f * a * Math.abs(sin) + Mth.sin(p.time() * 0.075f) * 0.14f * idle + p.crouch();
            body.xRot += p.lean() + p.crouch() * 0.03f;
            body.zRot += p.roll() + 0.04f * a * sin;
            body.yRot += 0.035f * a * cos;
            back.xRot += p.back() - p.crouch() * 0.05f + Mth.sin(p.time() * 0.075f - 0.8f) * 0.012f * idle;
            for (int i = 0; i < 4; i++) {
                boolean front = i < 2;
                boolean pairA = i == 0 || i == 3;
                float swing = pairA ? sin : -sin;
                float lift = Math.max(0, pairA ? cos : -cos);
                ModelPart leg = legs[i], shin = shins[i];
                // keep the hooves under the seat however it tips
                leg.xRot -= body.xRot;
                leg.zRot -= body.zRot;
                leg.xRot += -swing * 0.48f * a - lift * 0.22f * a;
                shin.xRot += lift * 0.85f * a;
                // the crouch bends every knee, front and hind the other way about, as an animal folds
                float c = p.crouch();
                leg.xRot += (front ? -0.16f : 0.16f) * c;
                shin.xRot += (front ? 0.3f : -0.3f) * c;
            }
        }

        @Override
        public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, int color) {
            body.render(ps, vc, light, overlay, color);
        }
    }

    /** The chair at rest as a block; for a moment after it settles it slides onto its spot, sinks and straightens. */
    public static class AtRest implements BlockEntityRenderer<SealchairBlock.Entity> {
        private final Model[] models;

        public AtRest(BlockEntityRendererProvider.Context ctx) {
            models = bake(ctx.getModelSet());
        }

        @Override
        public void render(SealchairBlock.Entity be, float pt, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            Model model = models[lookIndex()];
            float yaw = be.getBlockState().getValue(SealchairBlock.FACING).toYRot();
            float sinceSettle = be.getLevel() == null || be.settledAt < 0 ? 99 : be.getLevel().getGameTime() - be.settledAt + pt;
            float slide = 1 - Model.ease(sinceSettle / 8f);
            ps.pushPose();
            ps.translate(0.5 + be.settledDx * slide, 0, 0.5 + be.settledDz * slide);
            ps.mulPose(Axis.YP.rotationDegrees(180 - (yaw + Mth.wrapDegrees(be.settledYaw - yaw) * slide)));
            ps.scale(-1, -1, 1);
            ps.translate(0, -1.501, 0);
            model.pose(settlePose(sinceSettle));
            model.renderToBuffer(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(SealchairModels.TEXTURES[lookIndex()])), light, overlay, -1);
            ps.popPose();
        }

        /** Settling: a slow sink as its knees give, the back nodding forward after the seat, then straight again. */
        static Pose settlePose(float t) {
            if (t >= 22) return Pose.REST;
            float sink = t < 9 ? 2.0f * Model.ease(t / 9f) : 2.0f * (1 - Model.ease((t - 9) / 13f));
            float nod = Mth.sin(Mth.clamp((t - 3) / 19f, 0, 1) * Mth.PI * 1.5f) * 0.09f * (1 - Mth.clamp(t / 22f, 0, 1));
            return new Pose(0, 0, t, -sink * 0.015f, nod, 0, sink);
        }
    }

    /** The chair as an item: the model itself, at rest, in hand, on the ground and in the inventory. */
    public static final class ItemRenderer extends BlockEntityWithoutLevelRenderer {
        private Model[] models;

        public ItemRenderer() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            if (models == null) models = bake(Minecraft.getInstance().getEntityModels());
            Model model = models[lookIndex()];
            ps.pushPose();
            ps.translate(0.5, 0, 0.5);
            ps.scale(-0.62f, -0.62f, 0.62f);
            ps.translate(0, -1.5, 0);
            model.pose(Pose.REST);
            model.renderToBuffer(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(SealchairModels.TEXTURES[lookIndex()])), light,
                    overlay == 0 ? OverlayTexture.NO_OVERLAY : overlay, -1);
            ps.popPose();
        }
    }
}
