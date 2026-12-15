package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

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
        twoBone(g, p, side, hand, side == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L, rightEdge ? 18 : -18);
        end(g);
    }

    /**
     * The pen arm: the nib at the screen point ({@code px}, {@code py}), the pen pinched behind it and leaning back to
     * the wrist, tipped along the stroke by {@code lean}; off the surface it lifts a little towards the eye.
     */
    static void pen(GuiGraphics g, ItemStack pen, float px, float py, boolean down, float lean, float shown, int w, int h) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        lift += ((down ? 0 : 1) - lift) * (1 - (float) Math.exp(-dt * 16));
        leanNow += (lean - leanNow) * (1 - (float) Math.exp(-dt * 10));
        // the nib stays on the cursor; lifted, it is nearer the eye
        Vector3f nib = eye(px, py, DEPTH - 0.025f * lift, w, h);
        nib.y -= (1 - shown) * 0.3f;
        HumanoidArm side = p.getMainArm();
        Vector3f shoulder = side == HumanoidArm.RIGHT ? SHOULDER_R : SHOULDER_L;
        begin(g, w, h);
        if (pen.isEmpty()) {
            // no pen: the fingertip on the page, the hand just behind it
            twoBone(g, p, side, new Vector3f(nib).add(0.03f, -0.02f, 0.02f), shoulder, 0);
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
        twoBone(g, p, side, hand, shoulder, 0);
        PoseStack ps = new PoseStack();
        ps.translate(nib.x, nib.y, nib.z);
        ps.scale(PEN, PEN, PEN);
        BookPoses.renderPen(ps, g.bufferSource(), 0xF000F0, p, pen, dir);
        end(g);
    }

    /** The arm in two bones: the forearm to the hand from an elbow bent down and out, the upper arm on to the shoulder. */
    private static void twoBone(GuiGraphics g, LocalPlayer p, HumanoidArm side, Vector3f hand, Vector3f shoulder, float roll) {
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
        MultiBufferSource buf = g.bufferSource();
        PoseStack ps = new PoseStack();
        // the upper arm first, laid the other way round and drawn out to reach the shoulder: its hand end down there out
        // of sight, its shoulder end at the elbow, under the forearm's end
        float reach = new Vector3f(s).distance(elbow) + 0.04f;
        upperArm(ps, buf, p, side, s, elbow, reach / BONE);
        BookHands.arm(ps, buf, 0xF000F0, p, side, hand, elbow, roll);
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
