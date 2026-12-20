package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/**
 * The player's own arms over the page screen, drawn as in first person with a held book ({@link BookHands}): whole
 * forearms with their sleeves coming up from below the screen, one holding the thing drawn on by its edge, the other
 * with the pen pinched at the cursor. Each arm bends at an elbow below the view and turns from the shoulder, so the
 * pen arm swings after the cursor instead of a fist sliding about.
 */
final class DrawArms {
    private DrawArms() {}

    private static final float FOV = 70, TAN = (float) Math.tan(Math.toRadians(FOV / 2));
    /** How far from the eye the thing drawn on is taken to be held, in blocks: it sets the arms' size on screen. */
    private static final float DEPTH = 0.95f;
    /** The pen drawn larger than in a held book, to be seen at all over the page. */
    private static final float PEN = 1.4f;
    /** One bone of the arm, upper arm or forearm, as {@link BookHands} draws an arm (12 pixels at its scale). */
    private static final float BONE = 0.75f * 0.72f;
    private static final Vector3f SHOULDER_R = new Vector3f(0.62f, -0.72f, -0.18f), SHOULDER_L = new Vector3f(-0.62f, -0.72f, -0.18f);

    private static float lift = 1, leanNow;
    /** How far the pen arm is put down out of the page (0 at work, 1 gone), on a spring, and where it is going. */
    private static float stow, stowV;
    private static boolean tucked;

    /**
     * Puts the pen arm down below the page while a glyph is being picked or stamped, so it covers neither the ghost nor
     * the list, and brings it back after. It rises a touch before it drops (a wind-up) and settles with a small overshoot.
     */
    static void tuck(boolean away) {
        if (away != tucked) stowV += away ? -1.6f : 0.8f;
        tucked = away;
    }

    /** Steps the stow spring by {@code dt} seconds. */
    private static void stepStow(float dt) {
        for (float left = dt; left > 0; left -= 0.008f) {
            float h = Math.min(0.008f, left);
            float k = 70, c = 2 * (float) Math.sqrt(k) * 0.68f;
            stowV += (k * ((tucked ? 1 : 0) - stow) - c * stowV) * h;
            stow += stowV * h;
        }
    }
    private static long lastNanos;

    /** The point on screen ({@code px}, {@code py}) at {@code depth} in front of the eye. */
    private static Vector3f eye(float px, float py, float depth, int w, int h) {
        float aspect = w / (float) h;
        return new Vector3f((2 * px / w - 1) * TAN * aspect * depth, (1 - 2 * py / h) * TAN * depth, -depth);
    }

    /** The hand holding the thing at the screen point ({@code px}, {@code py}) of its edge. */
    static void holding(GuiGraphics g, float px, float py, int w, int h) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        holding(g, px, py, w, h, p.getMainArm().getOpposite(), false);
    }

    /**
     * The {@code side} arm holding the thing at the screen point ({@code px}, {@code py}) of its edge; {@code rightEdge}
     * when that is the thing's right edge, so the fingers come over it from the right.
     */
    static void holding(GuiGraphics g, float px, float py, int w, int h, HumanoidArm side, boolean rightEdge) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        Vector3f at = g.pose().last().pose().transformPosition(new Vector3f(px, py, 0));
        float t = (p.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) * 0.05f;
        // breathing: the held thing and its hand rise and settle a hair
        // the fingers come over the edge onto the face, the arm under it
        Vector3f hand = eye(at.x, at.y, DEPTH, w, h).add(rightEdge ? -0.06f : 0.06f, 0.035f + Mth.sin(t) * 0.003f, 0.03f);
        begin(g, w, h);
        twoBone(g, p, side, hand, side == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L, rightEdge ? 18 : -18, null, 0);
        end(g);
    }

    /**
     * The pen arm: the nib at the screen point ({@code px}, {@code py}), the pen pinched behind it and leaning back to
     * the wrist, tipped along the stroke by {@code lean}; off the surface it lifts a little towards the eye.
     */
    static void pen(GuiGraphics g, ItemStack pen, float px, float py, boolean down, float lean, float shown, int w, int h, InkOverlap ink) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        lift += ((down ? 0 : 1) - lift) * (1 - (float) Math.exp(-dt * 16));
        leanNow += (lean - leanNow) * (1 - (float) Math.exp(-dt * 10));
        stepStow(dt);
        // put away for the stamp: down and out under the bottom of the screen
        if (stow > 0.985f && tucked) return;
        // the nib stays on the cursor; lifted, it is nearer the eye
        Vector3f nib = eye(px, py, DEPTH - 0.025f * lift, w, h);
        nib.y -= (1 - shown) * 0.3f;
        nib.y -= stow * (nib.y + TAN * DEPTH + 0.55f);
        nib.x += stow * (p.getMainArm() == HumanoidArm.RIGHT ? 0.12f : -0.12f);
        HumanoidArm side = p.getMainArm();
        Vector3f shoulder = side == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L;
        begin(g, w, h);
        if (pen.isEmpty()) {
            // no pen: the fingertip on the page, the hand just behind it
            twoBone(g, p, side, new Vector3f(nib).add(side == HumanoidArm.RIGHT ? 0.03f : -0.03f, -0.02f, 0.02f), shoulder, 0, ink, dt);
            end(g);
            return;
        }
        // held as a pen is: pinched a little way up from the nib, the shaft rising out over the knuckles between thumb
        // and finger, back and up towards the eye, tipped along the stroke. The item's own model stands on its nib
        // (see BookPoses.renderPen), so laying it along this line puts its nib on the cursor whatever the tool.
        float sx = side == HumanoidArm.RIGHT ? 1 : -1;
        Vector3f dir = new Vector3f(sx * (0.5f + leanNow * 0.2f), 0.5f, 0.6f).normalize();
        Vector3f grip = new Vector3f(nib).add(new Vector3f(dir).mul(BookPoses.PEN_GRIP * PEN * 1.15f));
        // the fist closes below and behind the shaft, so the shaft shows above it
        Vector3f hand = new Vector3f(grip).add(sx * 0.03f, -0.03f, -0.012f);
        // the pen goes down first: a see-through hand drawn over it then lets it show, instead of hiding it behind
        // the depth the hand wrote
        PoseStack ps = new PoseStack();
        ps.translate(nib.x, nib.y, nib.z);
        ps.scale(PEN, PEN, PEN);
        BookPoses.renderPen(ps, g.bufferSource(), 0xF000F0, p, pen, dir);
        g.bufferSource().endBatch();
        twoBone(g, p, side, hand, shoulder, 0, ink, dt);
        end(g);
    }

    /** Rub with the knuckles against the page. The wrist rocks with the actual drag distance. */
    static void rub(GuiGraphics g, float x, float y, float travel, float lean, int w, int h, InkOverlap ink) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        HumanoidArm side = player.getMainArm();
        boolean right = side == HumanoidArm.RIGHT;
        float phase = travel * 0.18f;
        float rock = Mth.sin(phase), press = Mth.cos(phase);
        Vector3f fist = eye(x + rock * 1.3f, y + press * 0.9f, DEPTH - 0.015f, w, h);
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        float roll = (right ? 24 : -24) + rock * 9 + lean * 12;
        begin(g, w, h);
        twoBone(g, player, side, fist, right ? SHOULDER_R : SHOULDER_L, roll, ink, dt);
        end(g);
    }

    /** The arm in two bones: the forearm to the hand from an elbow bent down and out, the upper arm on to the shoulder. */
    private static void twoBone(GuiGraphics g, LocalPlayer p, HumanoidArm side, Vector3f hand, Vector3f shoulder, float roll, InkOverlap ink, float dt) {
        Vector3f s = new Vector3f(shoulder);
        if (side == HumanoidArm.LEFT && shoulder.x > 0 || side == HumanoidArm.RIGHT && shoulder.x < 0) s.x = -s.x;
        Vector3f d = new Vector3f(hand).sub(s);
        float dist = d.length();
        d.normalize();
        Vector3f elbow;
        if (dist >= 2 * BONE * 0.98f) {
            elbow = new Vector3f(hand).sub(new Vector3f(d).mul(BONE));
        } else {
            float along = dist / 2, out = (float) Math.sqrt(Math.max(0, BONE * BONE - along * along));
            // the elbow drops down and away from the body
            Vector3f pole = new Vector3f(Math.signum(s.x) * 0.6f, -1, 0.2f);
            pole.sub(new Vector3f(d).mul(pole.dot(d))).normalize();
            elbow = new Vector3f(s).add(new Vector3f(d).mul(along)).add(pole.mul(out));
        }
        float opacity = (ink == null ? 1 : ink.opacity(hand, elbow, s, g.guiWidth(), g.guiHeight(), dt))
                * com.fimkov.witchsatelier.config.ClientConfig.handOpacity();
        boolean fading = opacity < 0.999f;
        MultiBufferSource buffers = g.bufferSource();
        if (fading) {
            RenderType translucent = RenderType.entityTranslucentCull(p.getSkin().texture());
            buffers = type -> g.bufferSource().getBuffer(translucent);
            RenderSystem.setShaderColor(1, 1, 1, opacity);
        }
        try {
            PoseStack ps = new PoseStack();
            // The upper arm reaches the shoulder from beneath the forearm at the elbow.
            float reach = s.distance(elbow) + 0.04f;
            upperArm(ps, buffers, p, side, s, elbow, reach / BONE);
            BookHands.arm(ps, buffers, 0xF000F0, p, side, hand, elbow, roll);
        } finally {
            if (fading) {
                try {
                    g.bufferSource().endBatch();
                } finally {
                    RenderSystem.setShaderColor(1, 1, 1, 1);
                }
            }
        }
    }

    /** {@link BookHands#arm}, drawn {@code stretch} times as long, its hand end at {@code end}, coming from {@code from}. */
    private static void upperArm(PoseStack ps, MultiBufferSource buf, LocalPlayer p, HumanoidArm side, Vector3f end, Vector3f from, float stretch) {
        Vector3f d = new Vector3f(end).sub(from).normalize();
        Vector3f toEye = new Vector3f(end).negate().normalize();
        Vector3f z = new Vector3f(toEye).sub(new Vector3f(d).mul(toEye.dot(d)));
        if (z.lengthSquared() < 1e-6f) z.set(0, 0, 1);
        z.normalize();
        Vector3f x = new Vector3f(d).cross(z).normalize();
        boolean slim = p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        boolean right = side == HumanoidArm.RIGHT;
        float cx = (right ? -1 : 1) * (slim ? 5.5f : 6f) / 16f;
        ps.pushPose();
        ps.translate(end.x, end.y, end.z);
        ps.mulPose(new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, d, z)));
        ps.scale(0.72f * 0.98f, 0.72f * stretch, 0.72f * 0.98f);
        ps.translate(-cx, -0.72f, 0);
        var pr = (net.minecraft.client.renderer.entity.player.PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher()
                .<net.minecraft.client.player.AbstractClientPlayer>getRenderer(p);
        if (right) pr.renderRightHand(ps, buf, 0xF000F0, p);
        else pr.renderLeftHand(ps, buf, 0xF000F0, p);
        ps.popPose();
    }

    /** The visible ink for this frame, in the same GUI coordinates as the projected arm. */
    static final class InkOverlap {
        private record Stroke(float[] points, int count) {}

        private final List<Stroke> strokes = new ArrayList<>();
        private float x, y, scaleX, scaleY;
        private float alpha = 1;

        void startFrame(Matrix4f pose, float cx, float cy, float r) {
            strokes.clear();
            x = pose.m00() * cx + pose.m30();
            y = pose.m11() * cy + pose.m31();
            scaleX = pose.m00() * r;
            scaleY = pose.m11() * r;
        }

        void add(float[] points, int count) {
            if (count > 0) strokes.add(new Stroke(points, count));
        }

        float opacity(Vector3f hand, Vector3f elbow, Vector3f shoulder, int w, int h, float dt) {
            boolean covered = false;
            if (!strokes.isEmpty()) {
                Vector2f tip = screen(hand, w, h);
                Vector2f joint = screen(elbow, w, h);
                Vector2f root = screen(shoulder, w, h);
                // Half the sleeve width at the hand, projected with the same perspective as the arm.
                float radius = 0.085f * h / (2 * TAN * Math.max(0.1f, -hand.z));
                covered = covers(tip, joint, radius) || covers(joint, root, radius);
            }
            float target = covered ? 0.24f : 1f;
            alpha += (target - alpha) * (1 - (float) Math.exp(-dt * (covered ? 18 : 10)));
            if (!covered && alpha > 0.995f) alpha = 1;
            return alpha;
        }

        private boolean covers(Vector2f a, Vector2f b, float radius) {
            double limit = radius * radius;
            for (Stroke stroke : strokes) {
                float[] pts = stroke.points();
                float prevX = x + pts[0] * scaleX, prevY = y - pts[1] * scaleY;
                if (Line2D.ptSegDistSq(a.x, a.y, b.x, b.y, prevX, prevY) <= limit) return true;
                for (int i = 1; i < stroke.count(); i++) {
                    float nextX = x + pts[i * 2] * scaleX, nextY = y - pts[i * 2 + 1] * scaleY;
                    if (Line2D.ptSegDistSq(a.x, a.y, b.x, b.y, nextX, nextY) <= limit
                            || Line2D.ptSegDistSq(prevX, prevY, nextX, nextY, a.x, a.y) <= limit
                            || Line2D.ptSegDistSq(prevX, prevY, nextX, nextY, b.x, b.y) <= limit
                            || Line2D.linesIntersect(prevX, prevY, nextX, nextY, a.x, a.y, b.x, b.y)) return true;
                    prevX = nextX;
                    prevY = nextY;
                }
            }
            return false;
        }
    }

    private static Vector2f screen(Vector3f point, int w, int h) {
        float scale = h / (2 * TAN * Math.max(0.02f, -point.z));
        return new Vector2f(w * 0.5f + point.x * scale, h * 0.5f - point.y * scale);
    }

    private static Matrix4f savedProjection;
    private static VertexSorting savedSorting;

    private static void begin(GuiGraphics g, int w, int h) {
        g.flush();
        savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective(FOV * Mth.DEG_TO_RAD, w / (float) h, 0.02f, 50f),
                VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        Lighting.setupForEntityInInventory();
    }

    private static void end(GuiGraphics g) {
        g.bufferSource().endBatch();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        // what the screen draws after the arms goes over them, as it would without
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
    }
}
