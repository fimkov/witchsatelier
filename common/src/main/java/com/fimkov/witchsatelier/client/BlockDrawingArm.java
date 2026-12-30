package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** The player's skin split at the elbow, with the original UVs on both halves. */
final class BlockDrawingArm {
    private static final float UPPER = 4;
    private static final float FOREARM = 5.5f;
    static final float REACH = UPPER + FOREARM;
    private static final Skin[][][] SKIN = new Skin[2][2][2];

    private BlockDrawingArm() {}

    private record Skin(ModelPart upper, ModelPart lower) {}

    record Pose(Vector3f shoulder, Vector3f elbow, Vector3f grip, Quaternionf upper, Quaternionf lower) {}

    static Pose solve(Vector3f shoulder, Vector3f target, Vector3f pole, Quaternionf rest) {
        Vector3f axis = new Vector3f(target).sub(shoulder);
        float distance = axis.length();
        if (distance < 1e-4f) axis = rest.transform(new Vector3f(0, 1, 0));
        else axis.div(distance);
        float length = Mth.clamp(distance, 3.2f, REACH);
        float across = (UPPER * UPPER - FOREARM * FOREARM + length * length) / (2 * length);
        float offset = Mth.sqrt(Math.max(0, UPPER * UPPER - across * across));
        Vector3f bend = new Vector3f(pole).sub(new Vector3f(axis).mul(pole.dot(axis)));
        if (bend.lengthSquared() < 1e-4f) {
            Vector3f restBack = rest.transform(new Vector3f(0, 0, 1));
            bend = restBack.sub(new Vector3f(axis).mul(restBack.dot(axis)));
        }
        if (bend.lengthSquared() < 1e-4f) bend = rest.transform(new Vector3f(1, 0, 0)).cross(axis);
        bend.normalize();
        Vector3f x = new Vector3f(axis).cross(bend).normalize();
        Vector3f elbow = new Vector3f(shoulder).add(new Vector3f(axis).mul(across)).add(bend.mul(offset));
        Vector3f grip = new Vector3f(shoulder).add(axis.mul(length));
        return new Pose(shoulder, elbow, grip, rotation(x, new Vector3f(elbow).sub(shoulder)),
                rotation(x, new Vector3f(grip).sub(elbow)));
    }

    private static Quaternionf rotation(Vector3f x, Vector3f length) {
        Vector3f y = length.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }

    static void render(PoseStack stack, VertexConsumer vertices, int light, int overlay, Pose pose,
                       HumanoidArm side, boolean slim, boolean sleeve) {
        draw(stack, vertices, light, overlay, pose, skin(side, slim, false));
        if (sleeve) draw(stack, vertices, light, overlay, pose, skin(side, slim, true));
    }

    private static Skin skin(HumanoidArm side, boolean slim, boolean sleeve) {
        int arm = side == HumanoidArm.RIGHT ? 0 : 1;
        int shape = slim ? 1 : 0;
        int layer = sleeve ? 1 : 0;
        Skin part = SKIN[arm][shape][layer];
        if (part != null) return part;
        int u = arm == 0 ? 40 : sleeve ? 48 : 32;
        int v = arm == 0 ? (sleeve ? 32 : 16) : 48;
        int width = slim ? 3 : 4;
        float expand = sleeve ? 0.25f : 0;
        var shoulderAndSides = EnumSet.complementOf(EnumSet.of(Direction.DOWN));
        // Keep a small overlap at the elbow so the skin stays closed as the arm bends.
        var upper = new ModelPart.Cube(u, v, -width / 2f, -2, -2, width, 6, 4,
                expand, expand + 0.35f, expand, false, 64, 64, shoulderAndSides);
        float forearmWidth = expand + 0.018f;
        var lower = new ModelPart.Cube(u, v + 6, -width / 2f, 0, -2, width, 6, 4,
                forearmWidth, expand, expand, false, 64, 64, shoulderAndSides);
        var palm = new ModelPart.Cube(u, v, -width / 2f, 6, -2, width, 0, 4,
                forearmWidth, expand + 0.001f, expand, false, 64, 64, EnumSet.of(Direction.DOWN));
        var forearm = new ModelPart(List.of(lower, palm), Map.of());
        part = new Skin(new ModelPart(List.of(upper), Map.of()), forearm);
        SKIN[arm][shape][layer] = part;
        return part;
    }

    private static void draw(PoseStack stack, VertexConsumer vertices, int light, int overlay, Pose pose, Skin part) {
        Vector3f shoulder = pose.shoulder();
        stack.pushPose();
        stack.translate(shoulder.x / 16, shoulder.y / 16, shoulder.z / 16);
        stack.mulPose(pose.upper());
        part.upper.render(stack, vertices, light, overlay);
        stack.popPose();

        Vector3f elbow = pose.elbow();
        stack.pushPose();
        stack.translate(elbow.x / 16, elbow.y / 16, elbow.z / 16);
        stack.mulPose(pose.lower());
        part.lower.render(stack, vertices, light, overlay);
        stack.popPose();
    }
}
