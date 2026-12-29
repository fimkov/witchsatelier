package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.item.InkPenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The reading and drawing pose seen from outside: the arms reach for the book (one bearing it from under its board, the
 * other on the page or with the pen), the head bows to it, and the book itself is drawn open between the hands. The
 * book's own motion (how it opens, its sway, the page turns, where the free hand goes) is worked out in {@link #rig},
 * which first person ({@link BookHands}) uses too.
 */
public final class BookPoses {
    private BookPoses() {}

    /** The pen as held to the page: its length in blocks, and how far up it the fingers grip it. */
    static final float PEN_SCALE = 0.3f, PEN_LEN = 0.32f, PEN_GRIP = 0.11f;

    /** The book's state at this moment, in its own frame (see {@link OpenBookMesh}). */
    static final class Rig {
        OpenBookMesh.Spec b;
        /** Which side of the spread the bearing hand is under: -1 the left board, 1 the right. */
        int side;
        float hold, open, leafQ = -1, tilt, roll, yaw, bob, lift, draw;
        int leafDir = 1;
        boolean floating;
        /** Where the bearing hand goes, and the free hand; the pen's lean from its nib up to the hand. */
        Vector3f grip, hand, penDir;
        /** The page under the free hand: a point on it and its normal. */
        Vector3f pagePoint, pageNormal;
        ItemStack pen = ItemStack.EMPTY;
        /** The bookmark strip (its points, and the way across it at each), or null. */
        float[][] ribbon;
    }

    /** Every book but the pocket quire floats a little between the hands, held up at the chest; the quire lies in the palm. */
    static boolean floats(OpenBookMesh.Spec b) {
        return b != OpenBookMesh.PALM_QUIRE;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static Rig rig(LivingEntity e, BookAnim.Anim a, float pt, float scale) {
        Rig r = new Rig();
        OpenBookMesh.Spec b = OpenBookMesh.spec(BookAnim.book(e, a));
        OpenBookMesh.Spec unscaled = b;
        r.floating = floats(b);
        float k = scale * (r.floating ? 1.2f : 1);
        b = b.scaled(k);
        r.b = b;
        r.side = BookAnim.bookArm(e, a) == HumanoidArm.LEFT ? -1 : 1;
        float t = a.age + pt;
        r.hold = a.hold.at(pt);
        r.open = Math.max(0, a.open.at(pt));
        r.lift = a.lift.at(pt);
        r.draw = Mth.clamp(a.draw.at(pt), 0, 1);
        float press = Mth.clamp(a.press.at(pt), 0, 1);

        // breathing: a slow rise and fall, a slower roll; a floating book drifts on its own a little more
        r.bob = Mth.sin(t * 0.09f) * 0.006f + (r.floating ? Mth.sin(t * 0.07f + 0.6f) * 0.012f : 0);
        r.roll = Mth.sin(t * 0.05f + 1) * 1.6f + (r.floating ? Mth.sin(t * 0.043f) * 2.5f : 0);
        // the wind-up and the clap tip it towards her; opening fast it lags behind; laid flatter for writing
        r.tilt = r.lift * 7f - a.open.v * 1.4f + Mth.sin(t * 0.09f + 0.7f) * 1.1f - r.draw * 9f;
        r.yaw = r.draw * -r.side * 5f;

        r.grip = OpenBookMesh.underBoard(b, r.side);
        if (r.floating) r.grip.add(0, -0.05f - Mth.sin(t * 0.07f + 0.6f) * 0.01f, 0);

        boolean pen = a.writable && !a.pen.isEmpty();
        r.pen = pen ? a.pen : ItemStack.EMPTY;
        Vector3f up = new Vector3f(-Mth.sin(OpenBookMesh.VEE * Mth.DEG_TO_RAD) * -r.side, Mth.cos(OpenBookMesh.VEE * Mth.DEG_TO_RAD), 0);
        r.penDir = new Vector3f(-r.side * 0.55f, 1f, 0.3f).normalize();
        // resting on the page she does not draw on: near its foot, by the outer edge
        Vector3f restNib = r.side < 0 ? OpenBookMesh.onRightPage(b, 0.75f, -0.85f, 0) : OpenBookMesh.onLeftPage(b, -0.75f, -0.85f, 0);
        Vector3f rest = pen ? restNib.add(new Vector3f(r.penDir).mul(PEN_GRIP)) : restNib.add(new Vector3f(up).mul(0.02f));
        // drawing: the nib where the stroke is, lifted off the page between strokes
        float u = a.pu.at(pt), v = a.pv.at(pt);
        Vector3f nib = OpenBookMesh.onRightPage(b, u, v, (1 - press) * 0.025f);
        Vector3f drawHand = pen ? new Vector3f(nib).add(new Vector3f(r.penDir).mul(PEN_GRIP)) : new Vector3f(nib).add(new Vector3f(up).mul(0.02f));
        r.hand = new Vector3f(rest).lerp(drawHand, r.draw);
        if (r.floating && !a.writable) {
            // the free hand does not touch a floating book: it hovers by its other side, palm up
            r.hand = OpenBookMesh.underBoard(b, -r.side).add(0, -0.05f + Mth.sin(t * 0.07f + 2.2f) * 0.01f, 0);
        }
        r.pagePoint = OpenBookMesh.onRightPage(b, 0, 0, 0);
        r.pageNormal = up;

        // a page turn: the hand reaches for the corner, carries the leaf over half its way and lets it fall the rest
        float tt = a.turnT(pt);
        if (tt >= 0 && r.open > 0.6f) {
            float T = tt * BookAnim.TURN_TICKS;
            float q = Mth.clamp((T - 4) / 9f, 0, 1);
            r.leafQ = q;
            r.leafDir = a.turnDir;
            float carry = Math.min(q, 0.55f);
            float[] tip = OpenBookMesh.leaf(b, carry, a.turnDir, 0.93f);
            Vector3f corner = new Vector3f(tip[0], tip[1] + 0.012f, b.h() * 0.3f);
            if (pen) corner.add(0, PEN_GRIP * 0.5f, 0);
            float letGo = 4 + 0.55f * 9;
            float w = T < 4 ? ease(T / 4) : T < letGo ? 1 : 1 - ease((T - letGo) / (BookAnim.TURN_TICKS - letGo));
            r.hand.lerp(corner, w);
        }

        // the bookmark: tucked behind the book on opening, laid back on the page before shutting, by the free hand
        if (BookMark.has(unscaled)) {
            r.ribbon = BookMark.strip(a, unscaled, pt, r.open, k);
            float[] w = {0};
            Vector3f at = BookMark.hand(a, unscaled, pt, w);
            if (at != null && w[0] > 0) {
                Vector3f to = at.mul(k).add(new Vector3f(up).mul(0.018f));
                if (pen) to.add(new Vector3f(r.penDir).mul(PEN_GRIP * 0.6f));
                r.hand.lerp(to, w[0]);
            }
        }
        return r;
    }

    // ---- third person ---------------------------------------------------------------------------------------------

    /** Books are drawn larger held by others than in one's own hands, as held items are: they read at a distance. */
    static final float BOOK_3P = 1.3f;

    /** The arm's reach from its pivot to where the hand holds things, in model pixels. */
    private static final float REACH = 9.5f;

    /** The book's frame in the model's space (blocks, y down, -z ahead): where it is held and how tipped. */
    static Matrix4f bookFrame(Rig r, HumanoidModel<?> m) {
        // held up at the chest, tipped towards the face
        float y = 5.5f, z = -10f, tilt = 46;
        float crouch = m.crouching ? 3.2f : 0;
        Matrix4f f = new Matrix4f().translation(0, (y + crouch) / 16f + r.bob * -1, z / 16f);
        f.rotateZ(Mth.PI);
        f.rotateX((tilt + r.tilt) * Mth.DEG_TO_RAD);
        f.rotateY(r.yaw * Mth.DEG_TO_RAD);
        f.rotateZ(r.roll * Mth.DEG_TO_RAD);
        // the wind-up and the clap: the whole book dips
        f.translateLocal(0, -r.lift * 0.025f, 0);
        return f;
    }

    /** Where a hand on an arm from {@code pivot} lands reaching for {@code target}: on the plane through it, at arm's length. */
    static Vector3f reachOnto(Vector3f pivot, Vector3f target, Vector3f normal, float reach) {
        Vector3f n = new Vector3f(normal).normalize();
        float dist = new Vector3f(pivot).sub(target).dot(n);
        Vector3f foot = new Vector3f(pivot).sub(new Vector3f(n).mul(dist));
        if (Math.abs(dist) >= reach) return foot;
        float rc = Mth.sqrt(reach * reach - dist * dist);
        Vector3f along = new Vector3f(target).sub(foot);
        if (along.lengthSquared() < 1e-6f) return target;
        return foot.add(along.normalize().mul(rc));
    }

    /** Points the arm at a spot (model pixels), blended over the pose it had by {@code k}. */
    private static void aim(ModelPart arm, Vector3f at, float k) {
        Vector3f d = new Vector3f(at).sub(arm.x, arm.y, arm.z).normalize();
        float a = -(float) Math.acos(Mth.clamp(d.y, -1, 1));
        float b = (float) Math.atan2(-d.x, -d.z);
        arm.xRot = Mth.lerp(k, arm.xRot, a);
        arm.yRot = Mth.lerp(k, arm.yRot, b);
        arm.zRot = Mth.lerp(k, arm.zRot, 0);
    }

    /** Where the hand of that arm is now, in model pixels. */
    private static Vector3f handOf(ModelPart arm) {
        Vector3f d = new Vector3f(0, REACH, 0);
        new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(d);
        return d.add(arm.x, arm.y, arm.z);
    }

    private static Vector3f px(Matrix4f f, Vector3f local) {
        return f.transformPosition(new Vector3f(local)).mul(16);
    }

    /**
     * Poses the arms and the head for a book held open; false when the player has none, leaving the arms to the other
     * poses. Called last in the player model's setup.
     */
    public static boolean pose(LivingEntity e, PlayerModel<?> m, float age) {
        if (age == 0) return false; // the first-person hand is set up with every angle at zero
        BookAnim.Anim a = BookAnim.of(e);
        if (a == null || e.isSleeping() || e.isFallFlying() || e.isVisuallySwimming()) return false;
        float pt = BookAnim.partialTick();
        Rig r = rig(e, a, pt, BOOK_3P * (OpenBookMesh.spec(BookAnim.book(e, a)) == OpenBookMesh.PALM_QUIRE ? 1.45f : 1));
        float k = r.hold;
        Matrix4f f = bookFrame(r, m);
        boolean left = r.side < 0;
        ModelPart bearing = left ? m.leftArm : m.rightArm, free = left ? m.rightArm : m.leftArm;

        Vector3f normal = f.transformDirection(new Vector3f(0, 1, 0));
        Vector3f grip = px(f, r.grip);
        Vector3f gripAt = reachOnto(new Vector3f(bearing.x, bearing.y, bearing.z), grip, normal, REACH);
        aim(bearing, gripAt, k);
        // closing, the book goes down with the bearing hand rather than staying in the air
        Vector3f follow = handOf(bearing).sub(gripAt).mul(1 - Mth.clamp(k, 0, 1));
        f = new Matrix4f().translation(follow.x / 16f, follow.y / 16f, follow.z / 16f).mul(f);

        Vector3f pageNormal = f.transformDirection(new Vector3f(r.pageNormal));
        Vector3f hand = px(f, r.hand);
        Vector3f handAt = r.floating && !a.writable ? reachOnto(new Vector3f(free.x, free.y, free.z), hand, normal, REACH)
                : reachOnto(new Vector3f(free.x, free.y, free.z), hand, pageNormal, REACH);
        aim(free, handAt, k);

        // the head bows to the book, and tips a little to the side while she draws
        Vector3f c = f.transformPosition(new Vector3f()).mul(16);
        float bow = (float) Math.atan2(c.y - m.head.y + 4, -c.z);
        m.head.xRot = Mth.lerp(Mth.clamp(k, 0, 1), m.head.xRot, Mth.clamp(bow * 0.45f + r.draw * 0.08f, -0.2f, 0.7f));
        m.head.yRot = Mth.lerp(Mth.clamp(k, 0, 1) * 0.8f, m.head.yRot, 0);
        m.head.zRot = Mth.lerp(Mth.clamp(k, 0, 1), m.head.zRot, r.draw * r.side * 0.09f);
        m.hat.copyFrom(m.head);

        a.frame3p = f;
        a.hand3p = handOf(free).div(16);
        a.rig3p = r;
        return true;
    }

    /** Whether the item drawn in that arm should be left out: the book (drawn open instead) or the pen (drawn at the nib). */
    public static boolean hides(LivingEntity e, HumanoidArm arm, ItemStack shown) {
        BookAnim.Anim a = BookAnim.of(e);
        if (a == null) return false;
        HumanoidArm bearing = BookAnim.bookArm(e, a);
        if (arm == bearing) return true;
        return a.writable && !a.pen.isEmpty() && shown.getItem() instanceof InkPenItem;
    }

    /** Draws the open book between the hands, and the pen in the free one. */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing, float limbAmount,
                           float pt, float age, float headYaw, float headPitch) {
            BookAnim.Anim a = BookAnim.of(p);
            if (a == null || a.frame3p == null || a.rig3p == null || p.isInvisible()) return;
            Rig r = a.rig3p;
            ps.pushPose();
            ps.mulPose(a.frame3p);
            OpenBookMesh.render(ps, buffers, light, r.b, r.open, r.leafQ, r.leafDir, r.ribbon);
            ps.popPose();
            if (!r.pen.isEmpty()) {
                // the pen from the hand down to the page
                Vector3f dir = a.frame3p.transformDirection(new Vector3f(r.penDir)).normalize();
                Vector3f nib = new Vector3f(a.hand3p).sub(new Vector3f(dir).mul(PEN_GRIP));
                ps.pushPose();
                ps.translate(nib.x, nib.y, nib.z);
                renderPen(ps, buffers, light, p, r.pen, dir);
                ps.popPose();
            }
        }
    }

    /** The pen with its nib at the pose's origin, lying along {@code dir}. */
    static void renderPen(PoseStack ps, MultiBufferSource buffers, int light, LivingEntity holder, ItemStack pen, Vector3f dir) {
        ps.mulPose(new Quaternionf().rotationTo(0, 1, 0, dir.x, dir.y, dir.z));
        ps.mulPose(Axis.YP.rotationDegrees(35));
        ps.scale(PEN_SCALE, PEN_SCALE, PEN_SCALE);
        ps.translate(0, 0.569f, 0);
        Minecraft.getInstance().getItemRenderer().renderStatic(holder, pen, ItemDisplayContext.NONE, false, ps, buffers,
                holder.level(), light, OverlayTexture.NO_OVERLAY, holder.getId());
    }
}
