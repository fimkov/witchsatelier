package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.QuillkitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static com.fimkov.witchsatelier.client.model.QuillkitMotion.*;

/**
 * The Quillkit's body: a loaf of a trunk, a big head with fan ears, a tail in three lengths ending in a feather of two.
 * Loose fur (bib, fringes, ruff, tuft) is cut-out sheets hung on springs. {@link QuillkitMotion} says how everything
 * stands; this only puts the parts there. The mesh and the coats come from one script, so they always agree.
 */
public final class QuillkitModel extends EntityModel<QuillkitEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "quillkit"), "main");
    /** The model is built larger than life for its detail, and drawn at this size. */
    public static final float SCALE = 0.6f;

    private final ModelPart root, body, bib, fringeL, fringeR, head, jaw, mouth, eyeL, eyeR, tuft, ruffL, ruffR,
            earL, earR, earTipL, earTipR, tail1, tail2, tail3, vane1, vane2, armL, armR, handL, handR, legL, legR, footL, footR;

    public QuillkitModel(ModelPart root) {
        super(RenderType::entityCutout);
        this.root = root;
        body = root.getChild("body");
        bib = body.getChild("bib");
        fringeL = body.getChild("fringe_l");
        fringeR = body.getChild("fringe_r");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        mouth = head.getChild("mouth");
        eyeL = head.getChild("eye_l");
        eyeR = head.getChild("eye_r");
        tuft = head.getChild("tuft");
        ruffL = head.getChild("ruff_l");
        ruffR = head.getChild("ruff_r");
        earL = head.getChild("ear_l");
        earR = head.getChild("ear_r");
        earTipL = earL.getChild("eartip_l");
        earTipR = earR.getChild("eartip_r");
        tail1 = body.getChild("tail1");
        tail2 = tail1.getChild("tail2");
        tail3 = tail2.getChild("tail3");
        vane1 = tail3.getChild("vane1");
        vane2 = vane1.getChild("vane2");
        armL = root.getChild("arm_l");
        armR = root.getChild("arm_r");
        handL = armL.getChild("hand_l");
        handR = armR.getChild("hand_r");
        legL = root.getChild("leg_l");
        legR = root.getChild("leg_r");
        footL = legL.getChild("foot_l");
        footR = legR.getChild("foot_r");
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // <mesh>
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-5, -8, -6, 10, 8, 12).texOffs(66, 20).addBox(-4, -9, -4, 8, 1, 9).texOffs(34, 42).addBox(-4, -7, 6, 8, 6, 1), PartPose.offset(0, 20.5F, 0));
        PartDefinition bib = body.addOrReplaceChild("bib", CubeListBuilder.create().texOffs(90, 42).addBox(-4, 0, 0, 8, 6, 0), PartPose.offset(0, -5, -6.2F));
        PartDefinition fringeL = body.addOrReplaceChild("fringe_l", CubeListBuilder.create().texOffs(44, 0).addBox(0, 0, -6, 0, 4, 12), PartPose.offset(5.02F, -3, 0));
        PartDefinition fringeR = body.addOrReplaceChild("fringe_r", CubeListBuilder.create().texOffs(68, 0).addBox(0, 0, -6, 0, 4, 12), PartPose.offset(-5.02F, -3, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(92, 0).addBox(-5, -6, -7, 10, 8, 7).texOffs(64, 42).addBox(-4, -7, -6, 8, 1, 5).texOffs(118, 20).addBox(5, -2, -6, 1, 4, 4).texOffs(104, 34).addBox(-6, -2, -6, 1, 4, 4).texOffs(80, 49).addBox(-2, -1, -8, 4, 2, 1).texOffs(14, 55).addBox(-1, -1.4F, -8.4F, 2, 1, 1), PartPose.offset(0, -5.5F, -4.5F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(6, 55).addBox(-1.5F, 0, -1, 3, 1, 1), PartPose.offset(0, 1, -6.6F));
        PartDefinition mouth = head.addOrReplaceChild("mouth", CubeListBuilder.create().texOffs(116, 49).addBox(-1.5F, 0, 0, 3, 3, 0), PartPose.offset(0, 1, -7.06F));
        PartDefinition eyeL = head.addOrReplaceChild("eye_l", CubeListBuilder.create().texOffs(122, 49).addBox(-1.5F, -1.5F, 0, 3, 3, 0), PartPose.offset(3.5F, -1.5F, -7.04F));
        PartDefinition eyeR = head.addOrReplaceChild("eye_r", CubeListBuilder.create().texOffs(0, 55).addBox(-1.5F, -1.5F, 0, 3, 3, 0), PartPose.offset(-3.5F, -1.5F, -7.04F));
        PartDefinition tuft = head.addOrReplaceChild("tuft", CubeListBuilder.create().texOffs(90, 49).addBox(-2.5F, -3, 0, 5, 3, 0), PartPose.offset(0, -6.8F, -4));
        PartDefinition ruffL = head.addOrReplaceChild("ruff_l", CubeListBuilder.create().texOffs(118, 42).addBox(0, -3, 0, 3, 6, 0), PartPose.offset(5.4F, 0, -3));
        PartDefinition ruffR = head.addOrReplaceChild("ruff_r", CubeListBuilder.create().texOffs(0, 49).addBox(-3, -3, 0, 3, 6, 0), PartPose.offset(-5.4F, 0, -3));
        PartDefinition earL = head.addOrReplaceChild("ear_l", CubeListBuilder.create().texOffs(42, 49).addBox(-2, -4, 0, 7, 5, 0), PartPose.offset(3.6F, -5.8F, -2.5F));
        PartDefinition eartipL = earL.addOrReplaceChild("eartip_l", CubeListBuilder.create().texOffs(6, 49).addBox(-2, -5, 0, 9, 5, 0), PartPose.offset(0, -4, 0));
        PartDefinition earR = head.addOrReplaceChild("ear_r", CubeListBuilder.create().texOffs(56, 49).addBox(-5, -4, 0, 7, 5, 0), PartPose.offset(-3.6F, -5.8F, -2.5F));
        PartDefinition eartipR = earR.addOrReplaceChild("eartip_r", CubeListBuilder.create().texOffs(24, 49).addBox(-7, -5, 0, 9, 5, 0), PartPose.offset(0, -4, 0));
        PartDefinition tail1 = body.addOrReplaceChild("tail1", CubeListBuilder.create().texOffs(100, 20).addBox(-2, -2, 0, 4, 4, 5), PartPose.offset(0, -3, 6));
        PartDefinition tail2 = tail1.addOrReplaceChild("tail2", CubeListBuilder.create().texOffs(72, 34).addBox(-1.5F, -1.5F, 0, 3, 3, 5), PartPose.offset(0, 0, 4.5F));
        PartDefinition tail3 = tail2.addOrReplaceChild("tail3", CubeListBuilder.create().texOffs(106, 42).addBox(-1, -1, 0, 2, 2, 4), PartPose.offset(0, 0, 4.5F));
        PartDefinition vane1 = tail3.addOrReplaceChild("vane1", CubeListBuilder.create().texOffs(88, 34).addBox(-0.5F, -0.5F, 0, 1, 1, 7).texOffs(0, 42).addBox(-5, 0, 0, 10, 0, 7).texOffs(16, 20).addBox(0, -3, 0, 0, 6, 7), PartPose.offset(0, 0, 3.5F));
        PartDefinition vane2 = vane1.addOrReplaceChild("vane2", CubeListBuilder.create().texOffs(70, 49).addBox(-0.5F, -0.5F, 0, 1, 1, 4).texOffs(0, 34).addBox(-5, 0, 0, 10, 0, 8).texOffs(0, 20).addBox(0, -3, 0, 0, 6, 8), PartPose.offset(0, 0, 7));
        PartDefinition armL = root.addOrReplaceChild("arm_l", CubeListBuilder.create().texOffs(114, 34).addBox(-1.5F, 0, -1.5F, 3, 4, 3), PartPose.offset(3, 19.5F, -4));
        PartDefinition armR = root.addOrReplaceChild("arm_r", CubeListBuilder.create().texOffs(52, 42).addBox(-1.5F, 0, -1.5F, 3, 4, 3), PartPose.offset(-3, 19.5F, -4));
        PartDefinition handL = armL.addOrReplaceChild("hand_l", CubeListBuilder.create().texOffs(100, 49).addBox(-1, -0.5F, -2.5F, 2, 1, 2), PartPose.offset(0, 4, 0));
        PartDefinition handR = armR.addOrReplaceChild("hand_r", CubeListBuilder.create().texOffs(108, 49).addBox(-1, -0.5F, -2.5F, 2, 1, 2), PartPose.offset(0, 4, 0));
        PartDefinition legL = root.addOrReplaceChild("leg_l", CubeListBuilder.create().texOffs(30, 20).addBox(-1.5F, -3, -3, 3, 6, 6), PartPose.offset(4.4F, 19, 3));
        PartDefinition legR = root.addOrReplaceChild("leg_r", CubeListBuilder.create().texOffs(48, 20).addBox(-1.5F, -3, -3, 3, 6, 6), PartPose.offset(-4.4F, 19, 3));
        PartDefinition footL = legL.addOrReplaceChild("foot_l", CubeListBuilder.create().texOffs(36, 34).addBox(-1.5F, -1, -5, 3, 2, 6), PartPose.offset(0, 4, 1));
        PartDefinition footR = legR.addOrReplaceChild("foot_r", CubeListBuilder.create().texOffs(54, 34).addBox(-1.5F, -1, -5, 3, 2, 6), PartPose.offset(0, 4, 1));
        // </mesh>
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public void setupAnim(QuillkitEntity e, float limbSwing, float amount, float age, float headYaw, float headPitch) {
        pose(QuillkitMotion.of(e).step(e, limbSwing, amount, age, headYaw, headPitch), e.isBaby());
    }

    /** Puts every part where the motion has it. */
    public void pose(QuillkitMotion m, boolean baby) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float sq = Mth.clamp(m.at(SQUASH), -0.35f, 0.4f), breath = m.breath, puff = Math.max(-0.05f, m.at(PUFF));

        root.y = m.at(ROOT_Y);
        root.yRot = m.at(ROOT_YAW);
        body.y += m.at(BODY_Y);
        body.z += m.at(BODY_Z);
        body.xRot = m.at(BODY_PITCH);
        body.yRot = m.at(BODY_YAW);
        body.zRot = m.at(BODY_ROLL);
        body.yScale = 1 - sq + breath * 0.022f + puff * 0.12f;
        body.xScale = 1 + sq * 0.5f + breath * 0.014f + puff * 0.22f;
        body.zScale = 1 + sq * 0.3f + puff * 0.08f;

        head.y += m.at(HEAD_Y) - breath * 0.12f;
        head.z += m.at(HEAD_Z);
        head.xRot = m.at(HEAD_PITCH) - m.at(BODY_PITCH);
        head.yRot = m.at(HEAD_YAW);
        head.zRot = m.at(HEAD_TILT);
        // the trunk's squash does not squeeze the face
        head.xScale = (baby ? 1.22f : 1) / body.xScale;
        head.yScale = (baby ? 1.22f : 1) / body.yScale;
        head.zScale = (baby ? 1.22f : 1) / body.zScale;

        float open = Math.max(0, m.at(JAW));
        jaw.y += open * 2.2f;
        jaw.xRot = open * 0.35f;
        mouth.yScale = open;
        mouth.visible = open > 0.04f;
        eye(eyeL, m.eye(EYE_L));
        eye(eyeR, m.eye(EYE_R));
        tuft.xRot = 0.35f + m.at(FUR) * 0.8f - puff * 0.3f;
        ruffL.yRot = -0.55f - m.at(FUR) * 0.4f + puff * 0.4f;
        ruffR.yRot = -ruffL.yRot;
        ruffL.xScale = ruffR.xScale = 1 + puff * 0.7f;
        bib.xRot = -0.12f - m.at(FUR) * 0.5f - puff * 0.35f;
        fringeL.zRot = -0.14f - puff * 0.5f - m.at(FUR_SIDE) * 0.5f;
        fringeR.zRot = 0.14f + puff * 0.5f - m.at(FUR_SIDE) * 0.5f;

        ear(earL, earTipL, m.at(EAR_L), m.at(EAR_SPREAD), m.at(EARTIP), 1);
        ear(earR, earTipR, m.at(EAR_R), m.at(EAR_SPREAD), m.at(EARTIP), -1);

        tail1.xRot = m.at(TAIL1) - m.at(BODY_PITCH);
        tail2.xRot = m.at(TAIL2);
        tail3.xRot = m.at(TAIL3);
        vane1.xRot = m.at(VANE1);
        vane2.xRot = m.at(VANE2);
        tail1.yRot = m.at(TAIL_YAW) * 0.8f;
        tail2.yRot = m.at(TAIL_YAW2) * 0.8f;
        tail3.yRot = m.at(TAIL_YAW2) * 0.8f;
        vane1.yRot = m.at(VANE_YAW);
        vane2.yRot = m.at(VANE_YAW) * 0.8f;
        vane1.zRot = m.at(VANE_ROLL);

        float lift = m.at(LEGS_UP);
        limb(armL, handL, m.at(ARM_L), m.at(PAW_L), lift, m.at(BODY_Y), m.at(BODY_PITCH));
        limb(armR, handR, m.at(ARM_R), m.at(PAW_R), lift, m.at(BODY_Y), m.at(BODY_PITCH));
        haunch(legL, footL, m.at(LEG_L), m.at(FOOT_L), m.at(BODY_Y), m.at(LEGS_OUT), 1);
        haunch(legR, footR, m.at(LEG_R), m.at(FOOT_R), m.at(BODY_Y), m.at(LEGS_OUT), -1);
    }

    private static void eye(ModelPart eye, float open) {
        eye.visible = open > 0.12f;
        eye.yScale = open;
        // the lid comes down from above
        eye.y += (1 - Math.min(1, open)) * 0.9f;
    }

    private static void ear(ModelPart ear, ModelPart tip, float back, float spread, float bend, int side) {
        ear.xRot = -back;
        ear.yRot = -side * 0.35f;
        ear.zRot = side * spread;
        tip.xRot = -bend;
    }

    private static void limb(ModelPart arm, ModelPart hand, float swing, float raise, float tuck, float bodyY, float pitch) {
        // the shoulders go up and back with the chest
        arm.y += Math.min(0, pitch) * 4.6f;
        arm.z += -Math.min(0, pitch) * 1.2f;
        arm.y += -raise * 2.2f + Math.min(0, bodyY) * 0.8f;
        arm.z += -raise * 1.6f + tuck * 1.5f;
        arm.xRot = swing - raise * 1.25f;
        arm.yScale = 1 - tuck * 0.55f;
        arm.y += tuck * 1.8f;
        hand.xRot = -swing * 0.6f + raise * 0.9f;
    }

    private static void haunch(ModelPart leg, ModelPart foot, float swing, float step, float bodyY, float out, int side) {
        leg.y += Math.max(-1, Math.min(2, bodyY)) * 0.5f - Math.max(0, step) * 1.4f;
        leg.z -= out * 9;
        leg.xRot = swing;
        leg.yRot = -side * out;
        foot.xRot = -swing;
        foot.y += Math.max(-1, Math.min(2, bodyY)) * -0.5f;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        root.render(pose, buffer, light, overlay, color);
    }
}
