package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.BrimhatRenderer.Spring;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The people of Kalhn. Each look has its own body, hat and cloak ({@link Townsfolk}); the cloak swings as the mantles
 * do and the hat sways as the hats do. Their arms and head move on springs: a wave, a hand to the glasses or the hat,
 * a few gestures while they talk.
 */
public class TownWitchRenderer extends HumanoidMobRenderer<TownWitchEntity, TownWitchRenderer.Model> {
    private final Model[] models = new Model[Townsfolk.count()];

    public TownWitchRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(Townsfolk.body(0)), 0.45f);
        models[0] = model;
        addLayer(new Clothes(this));
    }

    @Override
    public ResourceLocation getTextureLocation(TownWitchEntity e) { return Townsfolk.texture(e.look(), ""); }

    @Override
    public void render(TownWitchEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        int i = e.look();
        if (models[i] == null) models[i] = new Model(Townsfolk.body(i));
        model = models[i];
        Motion.of(e).step(e, partialTick);
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /** Their arms and head, stepped once a frame. */
    private static final class Motion {
        private static final Map<TownWitchEntity, Motion> ALL = new WeakHashMap<>();

        static Motion of(TownWitchEntity e) { return ALL.computeIfAbsent(e, k -> new Motion()); }

        final Spring rx = new Spring(), ry = new Spring(), rz = new Spring(), lx = new Spring(), lz = new Spring(), nod = new Spring(), tilt = new Spring(), lean = new Spring();
        double last = Double.NaN;
        int act;
        float since;

        void step(TownWitchEntity e, float partial) {
            float now = e.tickCount + partial;
            float dt = Double.isNaN(last) ? 0 : (float) Mth.clamp(now - last, 0, 4) / 20f;
            last = now;
            if (e.act() != act) { act = e.act(); since = now; }
            float t = now - since, own = e.getId() * 1.7f;
            float swing = Mth.cos(e.walkAnimation.position(partial) * 0.6662f) * Math.min(1, e.walkAnimation.speed(partial));
            boolean old = e.look() == TownWitchEntity.NOLNOA;
            float breathe = Mth.sin(now * 0.05f + own);
            float a = 0.5f * swing + 0.03f * breathe, b = 0, c = 0.08f, d = -0.5f * swing - 0.03f * breathe, f = -0.08f, n = 0, r = 0.03f * Mth.sin(now * 0.021f + own), l = old ? 0.12f : 0;
            switch (act) {
                case TownWitchEntity.WAVE -> {
                    // the arm goes up and the hand waves twice, unhurried
                    a = -2.55f; b = 0.1f; c = 0.35f + 0.24f * Mth.sin(t * 0.42f); r = 0.1f; n = -0.05f;
                }
                case TownWitchEntity.OWN -> {
                    if (old) { a = -2.0f; b = -0.12f; c = 0.05f; n = 0.14f; l += 0.06f; }
                    else { a = -2.75f; b = -0.2f; c = -0.02f; n = 0.06f; r = -0.06f; }
                }
                case TownWitchEntity.TALK -> {
                    float s = Mth.sin(t * 0.19f + own), q = Mth.sin(t * 0.13f + own * 2);
                    a = -0.75f - 0.3f * s; b = -0.2f; c = 0.12f + 0.12f * q; d = -0.45f + 0.28f * q; f = -0.12f; n = 0.07f * s; r = 0.06f * q;
                }
                default -> {}
            }
            rx.step(a, 1.9f, 0.55f, dt); ry.step(b, 1.9f, 0.6f, dt); rz.step(c, 2.2f, 0.5f, dt);
            lx.step(d, 1.9f, 0.55f, dt); lz.step(f, 1.9f, 0.55f, dt);
            nod.step(n, 1.6f, 0.55f, dt); tilt.step(r, 1.3f, 0.6f, dt); lean.step(l, 1.2f, 0.7f, dt);
        }
    }

    public static class Model extends HumanoidModel<TownWitchEntity> {
        private final ModelPart front, back;
        private final ModelPart[] hang;

        Model(ModelPart root) {
            super(root);
            front = body.hasChild("skirt_f") ? body.getChild("skirt_f") : null;
            back = body.hasChild("skirt_b") ? body.getChild("skirt_b") : null;
            hang = head.hasChild("braid_r") ? new ModelPart[]{head.getChild("braid_r"), head.getChild("braid_l")} : head.hasChild("fall") ? new ModelPart[]{head.getChild("fall")} : new ModelPart[0];
        }

        @Override
        public void setupAnim(TownWitchEntity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, limbSwingAmount, age, yaw, pitch);
            Motion m = Motion.of(e);
            float lean = m.lean.v;
            rightLeg.xRot *= 0.75f;
            leftLeg.xRot *= 0.75f;
            body.xRot = lean;
            // a stoop: the hips stay over the feet, the shoulders and the head come forward
            float dz = -12 * Mth.sin(lean), dy = 12 * (1 - Mth.cos(lean));
            body.z = dz; body.y = dy;
            head.z = dz; head.y = dy;
            rightArm.z = dz; leftArm.z = dz;
            rightArm.y = 2 + dy; leftArm.y = 2 + dy;
            rightArm.xRot = m.rx.v; rightArm.yRot = m.ry.v; rightArm.zRot = m.rz.v;
            leftArm.xRot = m.lx.v; leftArm.yRot = 0; leftArm.zRot = m.lz.v;
            head.xRot += m.nod.v;
            head.zRot = m.tilt.v;
            // children have larger heads for their size
            head.xScale = head.yScale = head.zScale = e.child() ? 1.14f : 1;
            float fore = Math.min(rightLeg.xRot, leftLeg.xRot), aft = Math.max(rightLeg.xRot, leftLeg.xRot);
            if (front != null) front.xRot = Math.min(0, fore) * 0.8f - lean;
            if (back != null) back.xRot = Math.max(0, aft) * 0.8f - lean;
            for (ModelPart p : hang) p.xRot = Mth.clamp(-head.xRot, -0.5f, 0.4f) + 0.05f * Mth.sin(age * 0.09f);
        }
    }

    private static final class Clothes extends RenderLayer<TownWitchEntity, Model> {
        @SuppressWarnings("unchecked")
        private final HumanoidModel<TownWitchEntity>[] cloaks = new HumanoidModel[Townsfolk.count()], hats = new HumanoidModel[Townsfolk.count()];

        Clothes(RenderLayerParent<TownWitchEntity, Model> parent) { super(parent); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, TownWitchEntity e, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int i = e.look(), over = LivingEntityRenderer.getOverlayCoords(e, 0);
            if (cloaks[i] == null) {
                cloaks[i] = new HumanoidModel<>(Townsfolk.cloak(i));
                hats[i] = new HumanoidModel<>(Townsfolk.hat(i));
            }
            HumanoidModel<TownWitchEntity> cloak = cloaks[i], hat = hats[i];
            getParentModel().copyPropertiesTo(cloak);
            cloak.setAllVisible(true);
            MantleCloth.apply(cloak, Townsfolk.cloakShape(i), e, limbSwing, limbSwingAmount, partialTick, ageInTicks, true);
            cloak.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Townsfolk.texture(i, "_cloak"))), light, over);
            getParentModel().copyPropertiesTo(hat);
            hat.setAllVisible(false);
            hat.head.visible = true;
            HatSway.apply(hat, e, partialTick, ageInTicks, 0, 0.3f);
            hat.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(Townsfolk.texture(i, "_hat"))), light, over);
        }
    }
}
