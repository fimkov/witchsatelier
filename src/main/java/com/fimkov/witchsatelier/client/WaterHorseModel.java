package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.WaterHorseEntity;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Water Horse: the horse's own shape with water streaming off it, as Qifrey's horse of water in chapter 27. Behind
 * the mane two sheets of spray, the tail running on in two more lengths, and a crown of splash round each hoof while it
 * stands on something. Every one of them hangs on a damped spring: they lag behind the body, stream back at a gallop,
 * swing out of a turn and settle again, never shaking.
 * <p>
 * The texture is 128x64: the horse's 64x64 layout on the left, the new parts on the right.
 */
public class WaterHorseModel extends HorseModel<WaterHorseEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "water_horse"), "main");

    private final ModelPart body, tail, tailMid, tailTip, maneUpper, maneLower;
    private final ModelPart[] legs, crowns;

    /** The springs of one horse, carried from frame to frame. */
    private static final class Springs {
        float age = Float.NaN, yaw;
        final float[] x = new float[16], v = new float[16];
    }

    private final Map<WaterHorseEntity, Springs> springs = new WeakHashMap<>();

    public WaterHorseModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        tail = body.getChild("tail");
        tailMid = tail.getChild("tail_mid");
        tailTip = tailMid.getChild("tail_tip");
        ModelPart head = root.getChild("head_parts");
        maneUpper = head.getChild("mane_upper");
        maneLower = head.getChild("mane_lower");
        legs = new ModelPart[]{root.getChild("right_front_leg"), root.getChild("left_front_leg"),
                root.getChild("right_hind_leg"), root.getChild("left_hind_leg")};
        crowns = new ModelPart[4];
        for (int i = 0; i < 4; i++) crowns[i] = legs[i].getChild("splash");
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = HorseModel.createBodyMesh(CubeDeformation.NONE);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.getChild("head_parts");
        // two sheets of spray behind the mane, hung from its top and from half way down the neck
        head.addOrReplaceChild("mane_upper", CubeListBuilder.create().texOffs(64, 0).addBox(-0.5F, 0, 0, 1, 8, 5),
                PartPose.offset(0, -11, 6.5F));
        head.addOrReplaceChild("mane_lower", CubeListBuilder.create().texOffs(78, 0).addBox(-0.5F, 0, 0, 1, 8, 4),
                PartPose.offset(0, -3.5F, 6.5F));
        // the tail runs on: a middle and a tip, each hung from the end of the one before
        // the horse's own tail, shorter: the rest of its length is in the two parts that follow it
        PartDefinition tail = root.getChild("body").addOrReplaceChild("tail", CubeListBuilder.create().texOffs(42, 36).addBox(-1.5F, 0, 0, 3, 9, 4),
                PartPose.offsetAndRotation(0, -5, 2, (float) (Math.PI / 6), 0, 0));
        PartDefinition mid = tail.addOrReplaceChild("tail_mid", CubeListBuilder.create().texOffs(90, 0).addBox(-1.5F, 0, -1.5F, 3, 6, 3),
                PartPose.offset(0, 8.5F, 2));
        mid.addOrReplaceChild("tail_tip", CubeListBuilder.create().texOffs(104, 0).addBox(-1, 0, -1, 2, 5, 2),
                PartPose.offset(0, 5.5F, 0));
        // a crown of splash round each hoof, its pivot on the ground under the hoof
        String[] legNames = {"right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"};
        float[][] at = {{1, 0.1F}, {-1, 0.1F}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) {
            root.getChild(legNames[i]).addOrReplaceChild("splash", CubeListBuilder.create().texOffs(64, 16).addBox(-3, -2, -3, 6, 2, 6),
                    PartPose.offset(at[i][0], 10, at[i][1]));
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    // spring slots
    private static final int TAIL = 0, TAIL_MID = 1, TAIL_TIP = 2, TAIL_SWAY = 3, TIP_SWAY = 4, MANE_UP = 5, MANE_LOW = 6,
            SPEED = 7, CROWN = 8; // CROWN..CROWN+3

    @Override
    public void setupAnim(WaterHorseEntity e, float limbSwing, float amount, float age, float headYaw, float headPitch) {
        super.setupAnim(e, limbSwing, amount, age, headYaw, headPitch);
        Springs s = springs.computeIfAbsent(e, k -> new Springs());
        float yaw = e.yBodyRot;
        if (Float.isNaN(s.age) || age < s.age || age - s.age > 20) {
            s.age = age;
            s.yaw = yaw;
            settle(s);
        }
        float dt = Math.min(age - s.age, 3);
        float turn = dt > 0 ? Mth.wrapDegrees(yaw - s.yaw) / dt : 0;
        s.age = age;
        s.yaw = yaw;
        boolean ground = e.onGround() || e.isInWater();

        // the speed itself eases in and out, so a sudden stop still lets the water run on a moment
        step(s, SPEED, Mth.clamp(amount, 0, 1), 0.06f, 0.75f, dt);
        float sp = s.x[SPEED];
        float gait = Mth.cos(limbSwing * 0.6662F) * sp;
        float turnLean = Mth.clamp(turn * 0.035f, -0.6f, 0.6f);
        float drift = Mth.sin(age * 0.045f + e.getId()) * 0.08f;

        // the tail: lifted and streaming back at speed, each length a little softer than the one before it
        step(s, TAIL, 0.6f + sp * 0.9f + gait * 0.12f, 0.10f, 0.55f, dt);
        step(s, TAIL_MID, 0.35f - sp * 0.3f, 0.07f, 0.5f, dt);
        step(s, TAIL_TIP, 0.3f - sp * 0.25f, 0.05f, 0.45f, dt);
        step(s, TAIL_SWAY, -turnLean + drift, 0.06f, 0.5f, dt);
        step(s, TIP_SWAY, -turnLean * 0.8f + drift * 1.4f, 0.04f, 0.45f, dt);
        tail.xRot = s.x[TAIL];
        tail.yRot = s.x[TAIL_SWAY] + (e.tailCounter != 0 ? Mth.cos(age * 0.35f) * 0.3f : 0);
        tailMid.xRot = s.x[TAIL_MID] + (s.x[TAIL] - (0.6f + sp * 0.9f)) * 0.6f;
        tailMid.yRot = s.x[TIP_SWAY] - s.x[TAIL_SWAY];
        tailTip.xRot = s.x[TAIL_TIP] + (s.x[TAIL] - (0.6f + sp * 0.9f)) * 0.5f;
        tailTip.yRot = (s.x[TIP_SWAY] - s.x[TAIL_SWAY]) * 0.7f;

        // the mane's spray: swept back by the run, its lower sheet a beat behind the upper
        step(s, MANE_UP, 0.35f + sp * 0.6f + gait * 0.1f + drift, 0.09f, 0.55f, dt);
        step(s, MANE_LOW, 0.3f + sp * 0.5f - gait * 0.08f + drift * 0.6f, 0.06f, 0.5f, dt);
        maneUpper.xRot = s.x[MANE_UP];
        maneLower.xRot = s.x[MANE_LOW];
        maneUpper.zRot = -turnLean * 0.4f;
        maneLower.zRot = -turnLean * 0.3f;

        // the crowns: spread wide while the hoof is planted and the horse runs, a calm ring when it stands
        for (int i = 0; i < 4; i++) {
            ModelPart leg = legs[i], crown = crowns[i];
            float planted = 1 - Mth.clamp(Math.abs(leg.xRot) / 0.7f, 0, 1);
            float want = ground ? 0.18f + sp * 1.2f * planted : 0;
            step(s, CROWN + i, want, 0.12f, 0.6f, dt);
            float c = Math.max(0, s.x[CROWN + i]);
            crown.visible = c > 0.04f;
            crown.xRot = -leg.xRot;
            crown.xScale = crown.zScale = 0.7f + c * 0.3f;
            crown.yScale = c;
        }
    }

    private static void settle(Springs s) {
        java.util.Arrays.fill(s.v, 0);
        s.x[TAIL] = 0.6f;
        s.x[TAIL_MID] = 0.35f;
        s.x[TAIL_TIP] = 0.3f;
        s.x[MANE_UP] = 0.35f;
        s.x[MANE_LOW] = 0.3f;
        for (int i = 0; i < 4; i++) s.x[CROWN + i] = 0.18f;
    }

    /** One damped spring toward its target over dt ticks: stiffness k per tick squared, damping ratio z. */
    private static void step(Springs s, int i, float target, float k, float z, float dt) {
        float c = 2 * z * Mth.sqrt(k);
        int n = Math.max(1, Mth.ceil(dt / 0.5f));
        float h = dt / n;
        for (int j = 0; j < n; j++) {
            s.v[i] += (k * (target - s.x[i]) - c * s.v[i]) * h;
            s.x[i] += s.v[i] * h;
        }
    }
}
