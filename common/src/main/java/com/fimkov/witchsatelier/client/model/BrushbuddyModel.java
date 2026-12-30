package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static com.fimkov.witchsatelier.client.model.BrushbuddyMotion.*;

/**
 * The Brushbuddy's body after the manga's own sheet: a short trunk with a domed head that has no neck and no ears, round
 * ringed eyes, four thin clawed legs, and a tail as thick as the trunk and three times as long. The tail is a chain of
 * lengths, each put where the one before it ends, so it can coil, drag and never sink into the floor. A second, sparse
 * skin of loose hairs stands off the fur. {@link BrushbuddyMotion} says how everything stands; this only puts the parts
 * there. The mesh and the coats come from one script, so they always agree.
 */
public final class BrushbuddyModel extends EntityModel<BrushbuddyEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "brushbuddy"), "main");
    /** The model is built larger than life for its detail, and drawn at this size. */
    public static final float SCALE = 0.4f;
    /** Size of a young one, whose tail is still short. */
    public static final float YOUNG = 0.6f;
    /** Length of one tail segment, half its thickness, and the ground, in model pixels. */
    private static final float SEGMENT = 6, HALF = 5, GROUND = 24;

    private final ModelPart root, body, head, tuft, mouth, eyeL, eyeR, pupilL, pupilR, lidL, lidR, armL, armR, handL, handR, legL, legR, footL, footR, berry;
    private final ModelPart[] tail = new ModelPart[TAIL], fur = new ModelPart[TAIL + 2];

    public BrushbuddyModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        body = root.getChild("body");
        head = root.getChild("head");
        tuft = head.getChild("tuft");
        mouth = head.getChild("mouth");
        eyeL = head.getChild("eye_l");
        eyeR = head.getChild("eye_r");
        pupilL = head.getChild("pupil_l");
        pupilR = head.getChild("pupil_r");
        lidL = head.getChild("lid_l");
        lidR = head.getChild("lid_r");
        armL = root.getChild("arm_l");
        armR = root.getChild("arm_r");
        handL = armL.getChild("hand_l");
        handR = armR.getChild("hand_r");
        legL = root.getChild("leg_l");
        legR = root.getChild("leg_r");
        footL = legL.getChild("foot_l");
        footR = legR.getChild("foot_r");
        berry = root.getChild("berry");
        for (int i = 0; i < TAIL; i++) {
            tail[i] = root.getChild("tail" + i);
            fur[i] = tail[i].getChild("tail" + i + "_fur");
        }
        fur[TAIL] = body.getChild("body_fur");
        fur[TAIL + 1] = head.getChild("head_fur");
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // <mesh>
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(44, 27).addBox(-6, -4, -12, 12, 8, 13).texOffs(88, 0).addBox(-5, -5, -12, 10, 10, 13), PartPose.offset(0, 15, 5));
        PartDefinition bodyFur = body.addOrReplaceChild("body_fur", CubeListBuilder.create().texOffs(94, 27).addBox(-6, -4, -12, 12, 8, 13, new CubeDeformation(0.55F)).texOffs(134, 0).addBox(-5, -5, -12, 10, 10, 13, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(180, 0).addBox(-6, -9.5F, -5, 12, 13, 10).texOffs(0, 0).addBox(-5, -11, -6, 10, 15, 12).texOffs(156, 68).addBox(-4, -11.8F, -5, 8, 1, 10), PartPose.offset(0, 14, -4));
        PartDefinition headFur = head.addOrReplaceChild("head_fur", CubeListBuilder.create().texOffs(0, 27).addBox(-6, -9.5F, -5, 12, 13, 10, new CubeDeformation(0.55F)).texOffs(44, 0).addBox(-5, -11, -6, 10, 15, 12, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tuft = head.addOrReplaceChild("tuft", CubeListBuilder.create().texOffs(24, 84).addBox(-3, -2, 0, 6, 2, 0), PartPose.offset(0, -11.7F, -1));
        PartDefinition mouth = head.addOrReplaceChild("mouth", CubeListBuilder.create().texOffs(16, 84).addBox(-2, 0, 0, 4, 4, 0), PartPose.offset(0, -3.6F, -6.06F));
        PartDefinition eyeL = head.addOrReplaceChild("eye_l", CubeListBuilder.create().texOffs(240, 27).addBox(-4, -4, 0, 8, 8, 0), PartPose.offset(2.75F, -6.8F, -6.08F));
        PartDefinition pupilL = head.addOrReplaceChild("pupil_l", CubeListBuilder.create().texOffs(244, 50).addBox(-3, -3, 0, 6, 6, 0), PartPose.offset(2.75F, -6.8F, -6.14F));
        PartDefinition lidL = head.addOrReplaceChild("lid_l", CubeListBuilder.create().texOffs(0, 84).addBox(-4, -2, 0, 8, 4, 0), PartPose.offset(2.75F, -6.4F, -6.1F));
        PartDefinition eyeR = head.addOrReplaceChild("eye_r", CubeListBuilder.create().texOffs(240, 27).addBox(-4, -4, 0, 8, 8, 0), PartPose.offset(-2.75F, -6.8F, -6.08F));
        PartDefinition pupilR = head.addOrReplaceChild("pupil_r", CubeListBuilder.create().texOffs(244, 50).addBox(-3, -3, 0, 6, 6, 0), PartPose.offset(-2.75F, -6.8F, -6.14F));
        PartDefinition lidR = head.addOrReplaceChild("lid_r", CubeListBuilder.create().texOffs(0, 84).addBox(-4, -2, 0, 8, 4, 0), PartPose.offset(-2.75F, -6.4F, -6.1F));
        PartDefinition armL = root.addOrReplaceChild("arm_l", CubeListBuilder.create().texOffs(224, 68).addBox(-1.5F, -1, -1.5F, 3, 3, 3).texOffs(236, 68).addBox(-1, 2, -1, 2, 3, 2), PartPose.offset(3.8F, 18.6F, -6.5F));
        PartDefinition handL = armL.addOrReplaceChild("hand_l", CubeListBuilder.create().texOffs(244, 68).addBox(-1.5F, -0.6F, -2.4F, 3, 1, 3), PartPose.offset(0, 5, 0));
        PartDefinition legL = root.addOrReplaceChild("leg_l", CubeListBuilder.create().texOffs(224, 68).addBox(-1.5F, -1, -1.5F, 3, 3, 3).texOffs(236, 68).addBox(-1, 2, -1, 2, 3, 2), PartPose.offset(4, 18.6F, 3));
        PartDefinition footL = legL.addOrReplaceChild("foot_l", CubeListBuilder.create().texOffs(244, 68).addBox(-1.5F, -0.6F, -2.4F, 3, 1, 3), PartPose.offset(0, 5, 0));
        PartDefinition armR = root.addOrReplaceChild("arm_r", CubeListBuilder.create().texOffs(224, 68).addBox(-1.5F, -1, -1.5F, 3, 3, 3).texOffs(236, 68).addBox(-1, 2, -1, 2, 3, 2), PartPose.offset(-3.8F, 18.6F, -6.5F));
        PartDefinition handR = armR.addOrReplaceChild("hand_r", CubeListBuilder.create().texOffs(244, 68).addBox(-1.5F, -0.6F, -2.4F, 3, 1, 3), PartPose.offset(0, 5, 0));
        PartDefinition legR = root.addOrReplaceChild("leg_r", CubeListBuilder.create().texOffs(224, 68).addBox(-1.5F, -1, -1.5F, 3, 3, 3).texOffs(236, 68).addBox(-1, 2, -1, 2, 3, 2), PartPose.offset(-4, 18.6F, 3));
        PartDefinition footR = legR.addOrReplaceChild("foot_r", CubeListBuilder.create().texOffs(244, 68).addBox(-1.5F, -0.6F, -2.4F, 3, 1, 3), PartPose.offset(0, 5, 0));
        PartDefinition berry = root.addOrReplaceChild("berry", CubeListBuilder.create().texOffs(192, 68).addBox(-2, -2, -2, 4, 4, 4).texOffs(36, 84).addBox(-0.5F, -3, -0.5F, 1, 1, 1), PartPose.offset(0, 16, -12));
        PartDefinition tail0 = root.addOrReplaceChild("tail0", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 6));
        PartDefinition tail0Fur = tail0.addOrReplaceChild("tail0_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail1 = root.addOrReplaceChild("tail1", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 12));
        PartDefinition tail1Fur = tail1.addOrReplaceChild("tail1_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail2 = root.addOrReplaceChild("tail2", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 18));
        PartDefinition tail2Fur = tail2.addOrReplaceChild("tail2_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail3 = root.addOrReplaceChild("tail3", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 24));
        PartDefinition tail3Fur = tail3.addOrReplaceChild("tail3_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail4 = root.addOrReplaceChild("tail4", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 30));
        PartDefinition tail4Fur = tail4.addOrReplaceChild("tail4_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail5 = root.addOrReplaceChild("tail5", CubeListBuilder.create().texOffs(64, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(224, 0).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 36));
        PartDefinition tail5Fur = tail5.addOrReplaceChild("tail5_fur", CubeListBuilder.create().texOffs(100, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(144, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail6 = root.addOrReplaceChild("tail6", CubeListBuilder.create().texOffs(136, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(176, 27).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 42));
        PartDefinition tail6Fur = tail6.addOrReplaceChild("tail6_fur", CubeListBuilder.create().texOffs(172, 50).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(208, 27).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail7 = root.addOrReplaceChild("tail7", CubeListBuilder.create().texOffs(208, 50).addBox(-5, -4, -1, 10, 8, 8).texOffs(0, 50).addBox(-4, -5, -1, 8, 10, 8), PartPose.offset(0, 15, 48));
        PartDefinition tail7Fur = tail7.addOrReplaceChild("tail7_fur", CubeListBuilder.create().texOffs(0, 68).addBox(-5, -4, -1, 10, 8, 8, new CubeDeformation(0.55F)).texOffs(32, 50).addBox(-4, -5, -1, 8, 10, 8, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        PartDefinition tail8 = root.addOrReplaceChild("tail8", CubeListBuilder.create().texOffs(92, 68).addBox(-4.5F, -3.5F, -1, 9, 7, 7).texOffs(36, 68).addBox(-3.5F, -4.5F, -1, 7, 9, 7).texOffs(208, 68).addBox(-3, -3, 6, 6, 6, 1.4F), PartPose.offset(0, 15, 54));
        PartDefinition tail8Fur = tail8.addOrReplaceChild("tail8_fur", CubeListBuilder.create().texOffs(124, 68).addBox(-4.5F, -3.5F, -1, 9, 7, 7, new CubeDeformation(0.55F)).texOffs(64, 68).addBox(-3.5F, -4.5F, -1, 7, 9, 7, new CubeDeformation(0.55F)), PartPose.offset(0, 0, 0));
        // </mesh>
        return LayerDefinition.create(mesh, 256, 128);
    }

    @Override
    public void setupAnim(BrushbuddyEntity e, float limbSwing, float amount, float age, float headYaw, float headPitch) {
        pose(BrushbuddyMotion.of(e).step(e, limbSwing, amount, age, headYaw, headPitch), e.isBaby());
    }

    /** Whether the loose hairs are drawn: from afar they are only cost. */
    public void furry(boolean near) {
        for (ModelPart f : fur) f.visible = near;
    }

    /** Puts every part where the motion has it. */
    public void pose(BrushbuddyMotion m, boolean young) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float sq = Mth.clamp(m.at(SQUASH), -0.35f, 0.4f), breath = m.breath, puff = Math.max(-0.05f, m.at(PUFF));
        float bodyPitch = m.at(BODY_PITCH), bodyYaw = m.at(BODY_YAW);

        root.y = m.at(ROOT_Y);
        root.yRot = m.at(ROOT_YAW);
        body.y += m.at(BODY_Y);
        body.z += m.at(BODY_Z);
        body.xRot = bodyPitch;
        body.yRot = bodyYaw;
        body.zRot = m.at(BODY_ROLL);
        body.yScale = 1 - sq + breath * 0.02f + puff * 0.14f;
        body.xScale = 1 + sq * 0.5f + breath * 0.022f + puff * 0.18f;
        body.zScale = 1 + sq * 0.2f;

        float big = (young ? 1.12f : 1);
        // the head goes where the front of the trunk carries it, but holds itself level
        float sin = Mth.sin(bodyPitch), cos = Mth.cos(bodyPitch);
        float neckY = body.y - cos + 9 * sin, neckZ = body.z - sin - 9 * cos;
        head.x = Mth.sin(bodyYaw) * (neckZ - body.z);
        head.y = neckY + m.at(HEAD_Y) - breath * 0.15f;
        head.z = body.z + (neckZ - body.z) * Mth.cos(bodyYaw) + m.at(HEAD_Z);
        head.xRot = m.at(HEAD_PITCH);
        head.yRot = m.at(HEAD_YAW) + bodyYaw;
        head.zRot = m.at(HEAD_TILT) + m.at(BODY_ROLL);
        head.xScale = big * (1 + puff * 0.12f);
        // it stretches up when it is curious, and gives when it lands
        head.yScale = big * (1 + m.at(NECK) - sq * 0.5f);
        head.zScale = big * (1 + puff * 0.12f);
        tuft.xRot = 0.2f + m.at(FUR) * 0.9f;
        tuft.yScale = 1 + puff;

        eye(eyeL, pupilL, lidL, m.eye(EYE_L), m);
        eye(eyeR, pupilR, lidR, m.eye(EYE_R), m);
        lidR.zRot = -(lidL.zRot = m.at(SMILE) * 0.12f);
        float open = Math.max(0, m.at(JAW));
        mouth.visible = open > 0.06f;
        mouth.xScale = 0.55f + open * 0.45f;
        mouth.yScale = open;

        for (ModelPart f : fur) f.xScale = f.yScale = 1 + puff * 0.16f;

        float armY = body.y + 3.6f * cos + 10.5f * sin, armZ = body.z + 3.6f * sin - 10.5f * cos;
        arm(armL, handL, m.at(ARM_L), m.at(PAW_L), armY, armZ, neckY, neckZ, 1);
        arm(armR, handR, m.at(ARM_R), m.at(PAW_R), armY, armZ, neckY, neckZ, -1);
        // the fruit it eats, between the paws
        float eats = Mth.clamp((m.at(PAW_L) - 1.1f) * 3, 0, 1);
        berry.visible = eats > 0.05f;
        berry.setPos(0, neckY + 4.2f + m.at(HEAD_PITCH) * 2, neckZ - 11.2f);
        berry.xScale = berry.yScale = berry.zScale = eats;
        leg(legL, footL, m.at(LEG_L), m.at(FOOT_L), m.at(BODY_Y), m.at(LEGS_OUT), 1);
        leg(legR, footR, m.at(LEG_R), m.at(FOOT_R), m.at(BODY_Y), m.at(LEGS_OUT), -1);

        // the tail, length by length from the rump
        float length = young ? 0.36f : 1, thick = (young ? 0.92f : 1);
        float pitch = 0, yaw = bodyYaw * 0.5f, x = 0, y = body.y, z = body.z + Mth.cos(bodyPitch);
        for (int i = 0; i < TAIL; i++) {
            pitch += m.at(TAIL_PITCH + i);
            yaw += m.at(TAIL_YAW + i);
            float fat = thick * (1 + puff * 0.2f + breath * 0.012f * (1 - i / (float) TAIL)), step = SEGMENT * length;
            float dy = -Mth.sin(pitch) * step, flat = Mth.cos(pitch) * step, lie = pitch;
            float floor = GROUND - HALF * fat * (i == TAIL - 1 ? 0.9f : 1) - root.y;
            if (m.lies && y + dy > floor) {
                // it lies along the floor
                dy = Math.max(floor - y, -step * 0.6f);
                lie = (float) Math.asin(-dy / step);
                flat = Mth.cos(lie) * step;
            }
            ModelPart t = tail[i];
            t.setPos(x, y, z);
            t.xRot = lie;
            t.yRot = yaw;
            t.zRot = m.at(TAIL_ROLL) * i / TAIL;
            t.xScale = t.yScale = fat;
            t.zScale = length + (young ? 0.12f : 0);
            x += Mth.sin(yaw) * flat;
            y += dy;
            z += Mth.cos(yaw) * flat;
        }
    }

    private static void eye(ModelPart eye, ModelPart pupil, ModelPart lid, float open, BrushbuddyMotion m) {
        boolean shut = open < 0.22f;
        eye.visible = pupil.visible = !shut;
        lid.visible = shut;
        eye.xScale = 0.56f;
        eye.yScale = 0.56f * open;
        float small = 0.37f * (1 + m.at(PUPIL));
        pupil.xScale = small;
        pupil.yScale = small * Math.min(1, open * 1.2f);
        pupil.x += Mth.clamp(m.at(GAZE_X), -0.55f, 0.55f);
        pupil.y += Mth.clamp(m.at(GAZE_Y), -0.5f, 0.5f) * open;
        lid.xScale = 0.5f;
        lid.yScale = 0.5f;
    }

    private static void arm(ModelPart arm, ModelPart hand, float swing, float fold, float y, float z, float neckY, float neckZ, int side) {
        // folded, the little arms lie on the belly
        float in = Math.min(fold, 1);
        arm.y = Mth.lerp(in, y, neckY + 5.2f);
        arm.z = Mth.lerp(in, z, neckZ - 7.4f);
        arm.x -= side * in * 0.6f;
        arm.xRot = swing - fold * 0.55f;
        arm.zRot = side * in * 0.28f;
        hand.xRot = -swing * 0.5f + in * 0.9f;
    }

    private static void leg(ModelPart leg, ModelPart foot, float swing, float step, float bodyY, float out, int side) {
        leg.y += Mth.clamp(bodyY, -1.5f, 0.4f) - Math.max(0, step) * 1.6f;
        // sat or lain on, the hind feet are out in front of it and only the toes show
        float tuck = Mth.clamp((bodyY - 0.4f) / 4, 0, 1);
        leg.z -= out * 5;
        leg.yScale = 1 - tuck * 0.55f;
        leg.y += tuck * 2.6f;
        leg.x += side * tuck * 1.2f;
        leg.xRot = swing;
        leg.yRot = -side * out * 0.5f;
        foot.xRot = -swing;
        foot.yScale = 1 / leg.yScale;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        root.render(pose, buffer, light, overlay, color);
    }
}
