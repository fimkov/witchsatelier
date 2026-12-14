package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Vector3f;

/**
 * The Vapor Bubble in first person: both bare hands, a lid in each, the water floating between. The bubble is one stack
 * in one hand, but it takes both: whatever the other hand carries is lowered out of sight while the lids are held
 * apart, and comes back after. With the other hand empty, both hands hold the closed box even at rest.
 */
public final class VaporHands {
    private VaporHands() {}

    /** Lid and ball scales, and the gap between the rims when fully apart (all in the hand view's units). */
    static float LID = 0.40f, BALL = 0.48f, GAP = 0.30f;
    /** Where the middle of the pair is held, and how far each lid's inside turns toward the eye. */
    static float CX = 0, CY = -0.24f, CZ = -0.66f, FACE_IN = 0.42f;
    /** Where a crown sits against its fist (fist centre minus crown, for the right hand; mirrored for the left). */
    static float GRIP_X = 0.06f, GRIP_Y = -0.05f, GRIP_Z = 0.03f;
    /** How far each arm leans in at the elbow as the hands come together (degrees). */
    static float LEAN = 8;
    /** How far the shut box is turned toward the eye (radians). */
    static float REST_TURN = 0.45f;

    static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible()) return;
        InteractionHand vh = VaporBubble.hand(p);
        if (vh == null) return;
        float pt = e.getPartialTick();
        VaporBubble.Anim a = VaporBubble.anim(p, pt);
        if (a == null) return;
        float two = (float) Mth.clamp(a.two, 0, 1);
        PoseStack ps = e.getPoseStack();
        if (e.getHand() != vh) {
            if (two < 0.01f) return;
            e.setCanceled(true);
            // the other hand's own thing, lowered away while that hand holds a lid
            ItemStack st = e.getItemStack();
            if (st.isEmpty() || two > 0.98f) return;
            HumanoidArm side = VaporBubble.arm(p, e.getHand());
            int i = side == HumanoidArm.RIGHT ? 1 : -1;
            float equip = Math.max(e.getEquipProgress(), two);
            ps.pushPose();
            ps.translate(i * 0.56f, -0.52f + equip * -0.6f, -0.72f);
            mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(p, st,
                    side == HumanoidArm.RIGHT ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                    side == HumanoidArm.LEFT, ps, e.getMultiBufferSource(), e.getPackedLight());
            ps.popPose();
            return;
        }
        e.setCanceled(true);
        draw(mc, p, a, two, e.getItemStack(), ps, e.getMultiBufferSource(), e.getPackedLight(), e.getEquipProgress(), pt);
    }

    private static void draw(Minecraft mc, LocalPlayer p, VaporBubble.Anim a, float two, ItemStack stack, PoseStack ps, MultiBufferSource buffers,
                             int light, float equip, float pt) {
        HumanoidArm holder = VaporBubble.arm(p, VaporBubble.hand(p));
        float tilt = (float) Mth.clamp(a.tilt, -0.2, 1.2);
        float depth = 4 / 16f * LID;
        float half = depth + (float) Math.max(-0.02, a.open) * GAP / 2;
        // both hands: the pair held before the chest, lowered a touch to pour
        float rest = 1 - (float) Mth.clamp(a.open * 2, 0, 1);
        Vector3f mid = new Vector3f(CX, CY + 0.05f * rest + 0.07f * tilt - equip * 0.6f, CZ - 0.06f * rest - 0.04f * tilt);
        // shut, the box is turned to show the eye one lid's crown; drawn apart, they come square to each other
        float turn = REST_TURN * (1 - (float) Mth.clamp(a.open * 2, 0, 1));
        Vector3f across = new Vector3f(half * Mth.cos(turn), 0, half * Mth.sin(turn) * (holder == HumanoidArm.RIGHT ? 1 : -1));
        Vector3f cr2 = new Vector3f(mid).add(across), cl2 = new Vector3f(mid).sub(across);
        // one hand: the closed box in the holder's fist where the game holds things
        float hs = holder == HumanoidArm.RIGHT ? 1 : -1;
        Vector3f one = new Vector3f(natural(hs)).sub(grip(hs)).add(0, -equip * 0.6f, 0);
        Vector3f cr, cl;
        if (holder == HumanoidArm.RIGHT) {
            cr = new Vector3f(one).lerp(cr2, two);
            cl = new Vector3f(cr).sub(new Vector3f(across).mul(2));
            cl.lerp(cl2, two);
        } else {
            cl = new Vector3f(one).lerp(cl2, two);
            cr = new Vector3f(cl).add(new Vector3f(across).mul(2));
            cr.lerp(cr2, two);
        }
        // the arms, each moved so its fist holds its lid; the free one rises from below as it comes to take a lid
        for (int side = 0; side < 2; side++) {
            float f = side == 0 ? 1 : -1;
            boolean isHolder = (f > 0) == (holder == HumanoidArm.RIGHT);
            float w = isHolder ? 1 : two;
            if (w < 0.01f) continue;
            Vector3f fist = new Vector3f(f > 0 ? cr : cl).add(grip(f));
            if (!isHolder) fist.add(0, -0.8f * (1 - two), 0);
            arm(mc, p, ps, buffers, light, f, fist, LEAN * two * (1 - (float) Mth.clamp(a.open, 0, 1) * 0.6f));
        }
        double time = p.tickCount + pt;
        Vector3f c = VaporBubble.drawPair(ps, buffers, light, stack, a, cl, cr, new Vector3f(0, 1, 0), new Vector3f(0, 0, -1), LID,
                BALL, FACE_IN * two * (float) Mth.clamp(a.open * 1.5, 0, 1), time, false, false);
        // the ball in the world, for the stream: the hand view's own field of view taken back to the world's
        Camera cam = mc.gameRenderer.getMainCamera();
        double k = Math.tan(Math.toRadians(mc.options.fov().get()) / 2) / Math.tan(Math.toRadians(70) / 2);
        Vector3f v = new Vector3f((float) (c.x * k), (float) (c.y * k), c.z);
        cam.rotation().transform(v);
        VaporBubble.ballAt(a, cam.getPosition().x + v.x, cam.getPosition().y + v.y, cam.getPosition().z + v.z);
    }

    private static Vector3f grip(float f) {
        return new Vector3f(f * GRIP_X, GRIP_Y, GRIP_Z);
    }

    /** The vanilla first-person arm's placing, without swing or equip. */
    private static void chain(PoseStack s, float f) {
        s.translate(f * 0.64f, -0.6f, -0.72f);
        s.mulPose(Axis.YP.rotationDegrees(f * 45f));
        s.translate(f * -1.0f, 3.6f, 3.5f);
        s.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        s.mulPose(Axis.XP.rotationDegrees(200f));
        s.mulPose(Axis.YP.rotationDegrees(f * -135f));
        s.translate(f * 5.6f, 0, 0);
    }

    /** Where that arm's fist is in the hand view when the game draws it plainly. */
    private static Vector3f natural(float f) {
        PoseStack s = new PoseStack();
        chain(s, f);
        return s.last().pose().transformPosition(new Vector3f(f * -6 / 16f, 12.5f / 16, 0));
    }

    private static void arm(Minecraft mc, LocalPlayer p, PoseStack ps, MultiBufferSource buffers, int light, float f, Vector3f fist, float lean) {
        Vector3f nat = natural(f);
        ps.pushPose();
        // turned about the fist (the elbow swings in), then moved so the fist is where it should be
        ps.translate(fist.x, fist.y, fist.z);
        ps.mulPose(Axis.ZP.rotationDegrees(f * lean));
        ps.translate(-nat.x, -nat.y, -nat.z);
        chain(ps, f);
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        VaporBubble.drawingFirstPerson = true;
        try {
            if (f > 0) pr.renderRightHand(ps, buffers, light, p);
            else pr.renderLeftHand(ps, buffers, light, p);
        } finally {
            VaporBubble.drawingFirstPerson = false;
        }
        ps.popPose();
    }
}
