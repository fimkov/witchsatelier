package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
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
import org.joml.Vector3f;

/**
 * The Vapor Bubble in first person: the lower saucer flat on the holder's palm, the other hand over the upper one, the
 * water filling the space between. The bubble is one stack in one hand, but it takes both: whatever the other hand
 * carries is lowered out of sight while the saucers are held apart, and comes back after. With the other hand empty,
 * both hands hold the shut pair even at rest.
 */
public final class VaporHands {
    private VaporHands() {}

    /** A saucer's diameter in the hand view's units. */
    static float D = 0.48f;
    /** Where the middle of the pair is held, shut and fully open (hand view: x right, y up, -z ahead). */
    static float RX = 0, RY = -0.56f, RZ = -1.02f, OX = 0, OY = -0.36f, OZ = -1.14f;
    /** How far the pair leans its top toward the eye, so the upper saucer's back and the lower one's inside show (radians). */
    static float VIEW = -0.32f;
    /** How far each arm leans in at the elbow, and how far it is swung to come in from its own side (degrees). */
    static float LEAN = 10, YAW = 40;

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
            // the other hand's own thing, lowered away while that hand holds a saucer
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
        float hs = holder == HumanoidArm.RIGHT ? 1 : -1;
        Vector3f up = new Vector3f(0, 1, 0), fwd = new Vector3f(0, 0, -1);
        float open = (float) Mth.clamp(a.open * 1.4, 0, 1);
        float press = (float) Math.max(0, -a.open);
        float tilt = (float) Mth.clamp(a.tilt, 0, 1.2);
        Vector3f c = new Vector3f(RX, RY, RZ).lerp(new Vector3f(OX, OY, OZ), open).add(0, -press * 0.3f - tilt * 0.05f - equip * 0.6f, 0);
        // in one hand: the shut pair sits on that fist where the game holds things
        if (two < 0.999f) {
            Vector3f one = natural(hs).add(0, VaporBubble.BACK * D + 0.02f - equip * 0.6f, 0);
            c = one.lerp(c, two);
        }
        float view = VIEW * Math.max(two, 0.4f);
        float tip = VaporBubble.tip(a) + view;
        Vector3f ax = VaporBubble.axis(up, fwd, tip), fw = VaporBubble.across(up, fwd, tip);
        float gh = VaporBubble.gapHalf(a) * D;
        // the holder's fist flat under the lower saucer; the other over the upper saucer's rim on its own side
        Vector3f lower = new Vector3f(c).sub(new Vector3f(ax).mul(gh + VaporBubble.BACK * D + 0.06f));
        Vector3f upper = new Vector3f(c).add(new Vector3f(ax).mul(gh + VaporBubble.BACK * D * 0.4f + 0.05f))
                .add(-hs * D * 0.46f, 0, 0).add(new Vector3f(fw).mul(D * 0.1f));
        for (int side = 0; side < 2; side++) {
            float f = side == 0 ? 1 : -1;
            boolean isHolder = (f > 0) == (holder == HumanoidArm.RIGHT);
            float w = isHolder ? 1 : two;
            if (w < 0.01f) continue;
            Vector3f fist = new Vector3f(isHolder ? lower : upper);
            if (!isHolder) fist.add(0, -0.8f * (1 - two), 0);
            arm(mc, p, ps, buffers, light, f, fist, two);
        }
        double time = p.tickCount + pt;
        Vector3f lip = VaporBubble.drawPair(ps, buffers, light, stack, a, c, up, fwd, view, D, time);
        // the lip in the world, for the stream: the hand view's own field of view taken back to the world's
        Camera cam = mc.gameRenderer.getMainCamera();
        double k = Math.tan(Math.toRadians(mc.options.fov().get()) / 2) / Math.tan(Math.toRadians(70) / 2);
        Vector3f v = new Vector3f((float) (lip.x * k), (float) (lip.y * k), lip.z);
        cam.rotation().transform(v);
        VaporBubble.ballAt(a, cam.getPosition().x + v.x, cam.getPosition().y + v.y, cam.getPosition().z + v.z);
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

    private static void arm(Minecraft mc, LocalPlayer p, PoseStack ps, MultiBufferSource buffers, int light, float f, Vector3f fist, float two) {
        Vector3f nat = natural(f);
        ps.pushPose();
        // turned about the fist (swung in from its own side, the elbow leaning in), then moved so the fist is where it should be
        ps.translate(fist.x, fist.y, fist.z);
        ps.mulPose(Axis.YP.rotationDegrees(f * YAW * two));
        ps.mulPose(Axis.ZP.rotationDegrees(f * LEAN * two));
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
