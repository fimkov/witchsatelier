package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The book held open in first person: both arms come up from below, one bearing the book, the other on the page or with
 * the pen. With a screen open over it (the page screen, a book's screen) the book is held lower, so the hands and the
 * book's foot show under the screen's page and the pen hand still follows the cursor.
 */
public final class BookHands {
    private BookHands() {}

    /** Where the shoulders are, seen from the eye: below and a little to each side, just behind the near plane. */
    private static final Vector3f SHOULDER_R = new Vector3f(0.78f, -0.58f, -0.3f), SHOULDER_L = new Vector3f(-0.78f, -0.58f, -0.3f);

    private static final float ARM_SCALE = 0.72f;

    static Matrix4f bookFrame(BookPoses.Rig r, boolean screen) {
        // held up in the middle of the view, tipped towards the face
        float y = -0.14f, z = -0.72f, tilt = 56;
        // a pocket book is held nearer, to be seen at all
        if (r.b.h() < 0.2f) { z *= 0.8f; y *= 0.85f; }
        if (screen) y -= 0.06f;
        float away = 1 - r.hold;
        Matrix4f f = new Matrix4f().translation(0, y + r.bob - away * 0.55f + r.lift * 0.02f, z);
        f.rotateX((tilt + r.tilt - away * 25) * Mth.DEG_TO_RAD);
        f.rotateY(r.yaw * Mth.DEG_TO_RAD);
        f.rotateZ(r.roll * Mth.DEG_TO_RAD);
        return f;
    }

    static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        // a page screen up draws the arms itself, over the world: the world's own hands would be a second pair
        if (mc.screen instanceof PageScreen page && page.shown() > 0.4f) {
            e.setCanceled(true);
            return;
        }
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible()) return;
        BookAnim.Anim a = BookAnim.of(p);
        if (a == null) return;
        BookPoses.Rig r = BookPoses.rig(p, a, BookAnim.partialTick(), 1);
        // put away and sunk out of sight: the hands as they are again
        if (!a.on && r.hold < 0.15f) return;
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        PoseStack ps = e.getPoseStack();
        MultiBufferSource buf = e.getMultiBufferSource();
        int light = e.getPackedLight();
        Matrix4f f = bookFrame(r, mc.screen != null && !a.scripted);

        ps.pushPose();
        ps.mulPose(f);
        OpenBookMesh.render(ps, buf, light, r.b, r.open, r.leafQ, r.leafDir, r.ribbon);
        ps.popPose();

        HumanoidArm bearing = BookAnim.bookArm(p, a);
        Vector3f grip = f.transformPosition(new Vector3f(r.grip));
        Vector3f hand = f.transformPosition(new Vector3f(r.hand));
        arm(ps, buf, light, p, bearing, grip, bearing == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L, 0);
        HumanoidArm free = bearing.getOpposite();
        arm(ps, buf, light, p, free, hand, free == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L, 0);
        if (!r.pen.isEmpty()) {
            Vector3f dir = f.transformDirection(new Vector3f(r.penDir)).normalize();
            Vector3f nib = new Vector3f(hand).sub(new Vector3f(dir).mul(BookPoses.PEN_GRIP));
            ps.pushPose();
            ps.translate(nib.x, nib.y, nib.z);
            BookPoses.renderPen(ps, buf, light, p, r.pen, dir);
            ps.popPose();
        }
    }

    /** The arm with its hand at {@code hand} (eye space), coming from the shoulder; {@code roll} turns it about itself. */
    static void arm(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, HumanoidArm side,
                            Vector3f hand, Vector3f shoulder, float roll) {
        Vector3f d = new Vector3f(hand).sub(shoulder).normalize();
        Vector3f toEye = new Vector3f(hand).negate().normalize();
        Vector3f z = new Vector3f(toEye).sub(new Vector3f(d).mul(toEye.dot(d)));
        if (z.lengthSquared() < 1e-6f) z.set(0, 0, 1);
        z.normalize();
        Vector3f x = new Vector3f(d).cross(z).normalize();
        Quaternionf q = new Quaternionf().setFromNormalized(new Matrix3f(x, d, z));
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        boolean right = side == HumanoidArm.RIGHT;
        float cx = (right ? -1 : 1) * (slim ? 5.5f : 6f) / 16f;
        ps.pushPose();
        ps.translate(hand.x, hand.y, hand.z);
        ps.mulPose(q);
        // held out at the book the arms would fill the view: drawn slimmer than the arm at rest, round the hand
        ps.scale(ARM_SCALE, ARM_SCALE, ARM_SCALE);
        if (roll != 0) ps.mulPose(Axis.YP.rotationDegrees(roll));
        ps.translate(-cx, -0.72f, 0);
        PlayerRenderer pr = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        if (right) pr.renderRightHand(ps, buf, light, p);
        else pr.renderLeftHand(ps, buf, light, p);
        ps.popPose();
    }
}
