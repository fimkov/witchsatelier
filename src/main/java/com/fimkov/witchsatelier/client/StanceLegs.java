package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The legs of a player sitting down to draw, bent at the knee. The player model's leg is one straight block, so lowered
 * hips over feet that stay put cannot be shown with it; these legs are the same skin cut in two at the knee, thigh and
 * shin, and the shin turns about the front edge of the knee so the knee cap stays closed however far it bends.
 * <p>
 * Each leg is solved from the hip to where its foot is wanted, the knee going out the way it is told: the thigh and the
 * shin are of one length each, so the knee is the one point that fits, on that side.
 */
final class StanceLegs {
    private StanceLegs() {}

    /** One model pixel in blocks. */
    static final float PX = 0.9375f / 16;
    /** From the hip to the knee's front edge, and from there to the middle of the sole, in pixels (six down, two across). */
    private static final float BONE = (float) Math.sqrt(40);
    /** The tilt of that line off the leg's length: atan(2/6). */
    private static final float TILT = (float) Math.atan2(2, 6);
    /** Hips, in model pixels: the right leg's and the left's. */
    static final Vector3f HIP_R = new Vector3f(-1.9f, 12, 0), HIP_L = new Vector3f(1.9f, 12, 0);

    /** One leg's pose: the thigh's angles as a model part takes them, and the knee's bend. */
    record Leg(float xRot, float yRot, float zRot, float knee) {}

    private static ModelPart[] parts;

    /** The leg cut at the knee: a thigh of the leg's top six rows, a shin of its bottom six and the sole under it. */
    private static ModelPart leg(int u, int v, float grow) {
        Set<Direction> all = EnumSet.allOf(Direction.class), noBottom = EnumSet.complementOf(EnumSet.of(Direction.DOWN));
        // the thigh: its sides are the top six of the leg's twelve rows; its foot end stays shut inside the knee
        ModelPart.Cube thigh = new ModelPart.Cube(u, v, -2, 0, -2, 4, 6, 4, grow, grow, grow, false, 64, 64, noBottom);
        // the shin, hung from the knee's front edge: the bottom six rows, and the sole drawn on its own below
        // Separate the side faces at the overlap, where thigh and shin turn in the same plane.
        float shinWidth = grow + 0.018f;
        ModelPart.Cube shin = new ModelPart.Cube(u, v + 6, -2, 0, 0, 4, 6, 4, shinWidth, grow, grow, false, 64, 64, noBottom);
        ModelPart.Cube sole = new ModelPart.Cube(u, v, -2, 6, 0, 4, 0, 4, shinWidth, grow, grow, false, 64, 64, EnumSet.of(Direction.DOWN));
        ModelPart lower = new ModelPart(List.of(shin, sole), Map.of());
        return new ModelPart(List.of(thigh), Map.of("lower", lower));
    }

    private static ModelPart[] parts() {
        if (parts == null) parts = new ModelPart[]{leg(0, 16, 0), leg(16, 48, 0), leg(0, 32, 0.25f), leg(0, 48, 0.25f)};
        return parts;
    }

    /**
     * Solves one leg in model space (pixels; y down the leg, z to the back): from {@code hip} to {@code foot}, the middle
     * of the sole, the knee out towards {@code kneeWay}. A foot out of reach is reached for with the leg straight.
     */
    static Leg solve(Vector3f hip, Vector3f foot, Vector3f kneeWay) {
        Vector3f d = new Vector3f(foot).sub(hip);
        float len = d.length();
        if (len < 1e-4f) d.set(0, 1, 0);
        Vector3f e = new Vector3f(d).normalize();
        // the knee's way, square to the hip-foot line
        Vector3f n = new Vector3f(kneeWay).sub(new Vector3f(e).mul(kneeWay.dot(e)));
        if (n.lengthSquared() < 1e-6f) n.set(0, 0, -1).sub(new Vector3f(e).mul(-e.z));
        if (n.lengthSquared() < 1e-6f) n.set(1, 0, 0);
        n.normalize();
        // with the leg straight the two lines meet at 2*TILT, so the far end is 12 px off at most
        float reach = 2 * BONE * Mth.cos(TILT);
        float dd = Mth.clamp(len, 0.2f * BONE, reach * 0.9999f);
        float h = (float) Math.sqrt(Math.max(0, BONE * BONE - dd * dd / 4));
        Vector3f knee = new Vector3f(e).mul(dd / 2).add(new Vector3f(n).mul(h));
        Vector3f e1 = new Vector3f(knee).normalize();
        // the thigh's back, square to it in the bend: away from the knee's front
        Vector3f back = new Vector3f(n).sub(new Vector3f(e1).mul(n.dot(e1))).negate();
        if (back.lengthSquared() < 1e-6f) back.set(0, 0, 1);
        back.normalize();
        Vector3f x = new Vector3f(e1).cross(back).normalize();
        // the leg's length lies TILT behind the line to the knee's front edge
        Vector3f y = new Vector3f(e1).mul(Mth.cos(TILT)).add(new Vector3f(back).mul(Mth.sin(TILT)));
        Vector3f z = new Vector3f(x).cross(y).normalize();
        // the shin: its length lies TILT in front of the line from the knee to the sole
        Vector3f s1 = new Vector3f(e).mul(dd).sub(knee).normalize();
        Vector3f sBack = new Vector3f(x).cross(s1).normalize();
        Vector3f ys = new Vector3f(s1).mul(Mth.cos(TILT)).sub(new Vector3f(sBack).mul(Mth.sin(TILT)));
        float bend = (float) Math.atan2(new Vector3f(y).cross(ys).dot(x), y.dot(ys));
        // the angles a model part turns by, Z then Y then X, read off the frame's axes (its columns)
        float ax = (float) Math.atan2(y.z, z.z), ay = (float) Math.asin(Mth.clamp(-x.z, -1, 1)), az = (float) Math.atan2(x.y, x.x);
        return new Leg(ax, ay, az, Math.max(0, bend));
    }

    /** Sets the model's own legs to the thighs, for whatever else follows them (armour), and hides them. */
    static void hide(PlayerModel<?> m, Leg right, Leg left) {
        set(m.rightLeg, right);
        set(m.leftLeg, left);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.rightLeg.visible = false;
        m.leftLeg.visible = false;
        m.rightPants.visible = false;
        m.leftPants.visible = false;
    }

    private static void set(ModelPart p, Leg l) {
        p.xRot = l.xRot;
        p.yRot = l.yRot;
        p.zRot = l.zRot;
    }

    /**
     * Draws both legs bent, on a pose stack in the model's own space (as the renderer draws the body), with the outer
     * layer where the skin shows it.
     */
    static void render(PoseStack ps, VertexConsumer vc, int light, int overlay, Leg right, Leg left, boolean pantsR, boolean pantsL) {
        ModelPart[] p = parts();
        draw(p[0], HIP_R, right, ps, vc, light, overlay);
        draw(p[1], HIP_L, left, ps, vc, light, overlay);
        if (pantsR) draw(p[2], HIP_R, right, ps, vc, light, overlay);
        if (pantsL) draw(p[3], HIP_L, left, ps, vc, light, overlay);
    }

    private static void draw(ModelPart part, Vector3f hip, Leg l, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        part.setPos(hip.x, hip.y, hip.z);
        part.setRotation(l.xRot, l.yRot, l.zRot);
        ModelPart lower = part.getChild("lower");
        lower.setPos(0, 6, -2);
        lower.setRotation(l.knee, 0, 0);
        part.render(ps, vc, light, overlay);
    }

    /** The model-space point of a world point, for a body drawn with {@code model} (model pixels to world). */
    static Vector3f toModel(Matrix4f inv, Vector3f world) {
        return inv.transformPosition(new Vector3f(world));
    }
}
