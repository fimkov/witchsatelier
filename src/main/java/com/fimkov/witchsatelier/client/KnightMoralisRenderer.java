package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
        // the anime's attire over the posed body: helmet, beak, wings, hood, hair, robe, collar, pauldrons and cape
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, KnightMoralisEntity e,
                               float ls, float la, float pt, float age, float yaw, float pitch) {
                if (e.isInvisible()) return;
                KnightUniform.draw(pose, buffers, light, LivingEntityRenderer.getOverlayCoords(e, 0), getParentModel(),
                        age / 20f, com.fimkov.witchsatelier.client.fx.RiteScene.drag(e));
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(KnightMoralisEntity e) {
        return KnightUniform.skin();
    }

    @Override
    protected void scale(KnightMoralisEntity e, PoseStack pose, float partialTick) {
        pose.scale(1.05f, 1.05f, 1.05f);
    }

    public static class Model extends HumanoidModel<KnightMoralisEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(KnightMoralisEntity e, float limbSwing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(e, limbSwing, amount, age, yaw, pitch);

            leftArm.xRot *= 0.6f;
            body.yRot = Mth.sin(limbSwing * 0.6662f) * 0.05f * amount;
            if (e.bindPose > 0) {
                float t = Math.min(1, e.bindPose / 8f);

                leftArm.xRot = Mth.lerp(t, leftArm.xRot, -1.5f + head.xRot);
                leftArm.yRot = Mth.lerp(t, leftArm.yRot, 0.1f + head.yRot);
                rightArm.xRot = Mth.lerp(t, rightArm.xRot, -0.3f);
                body.xRot = 0.08f * t;
            }
            // drawing an attack glyph in the air: the quire hand comes up and points at the quarry (no sword swing)
            if (e.castPose > 0) {
                float drawn = KnightMoralisEntity.CAST_POSE - e.castPose;
                float t = Math.min(1, Math.min(drawn / 4f, e.castPose / 6f));
                rightArm.xRot = Mth.lerp(t, rightArm.xRot, -1.45f + head.xRot);
                rightArm.yRot = Mth.lerp(t, rightArm.yRot, -0.1f + head.yRot);
                rightArm.zRot = Mth.lerp(t, rightArm.zRot, 0f);
                body.yRot = Mth.lerp(t, body.yRot, -0.12f);
            }
            // the black seal of memory erasure held out before the witch's eyes in the left hand
            float seal = com.fimkov.witchsatelier.client.fx.MemorySeals.raised(e.getId(),
                    net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
            if (seal > 0) {
                leftArm.xRot = Mth.lerp(seal, leftArm.xRot, -1.55f + head.xRot * 0.5f);
                leftArm.yRot = Mth.lerp(seal, leftArm.yRot, 0.25f);
                leftArm.zRot = Mth.lerp(seal, leftArm.zRot, 0f);
            }
            PoseOverride.apply(e, this);
        }
    }
}
