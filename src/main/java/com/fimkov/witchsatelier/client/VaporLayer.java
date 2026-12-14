package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The Vapor Bubble seen on a player: a lid in each fist (the item itself draws nothing there), the water floating
 * between them. With the other hand busy and the bubble at rest, the closed box sits in the one hand that holds it.
 */
public final class VaporLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public VaporLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbAmount,
                       float pt, float age, float headYaw, float headPitch) {
        InteractionHand hand = VaporBubble.hand(player);
        if (hand == null || player.isInvisible()) return;
        VaporBubble.Anim a = VaporBubble.anim(player, pt);
        if (a == null) return;
        ItemStack stack = player.getItemInHand(hand);
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        HumanoidArm holder = VaporBubble.arm(player, hand);
        Vector3f fr = fist(m, HumanoidArm.RIGHT), fl = fist(m, HumanoidArm.LEFT);
        // each crown sits against the inner side of its fist
        Vector3f across = new Vector3f(fr).sub(fl);
        if (across.lengthSquared() < 1e-6f) across.set(-1, 0, 0);
        across.normalize(); // left to right
        Vector3f hr = new Vector3f(fr).sub(new Vector3f(across).mul(2 / 16f)), hl = new Vector3f(fl).add(new Vector3f(across).mul(2 / 16f));
        float two = (float) Mth.clamp(a.two, 0, 1);
        if (two < 0.999f) {
            // the other lid rides with the holder's until the other hand has come to take it
            float apart = 2 * VaporBubble.halfApart(a);
            Vector3f modelRight = new Vector3f(-1, 0, 0); // a model's right arm is towards -x
            if (holder == HumanoidArm.RIGHT) hl.set(new Vector3f(hr).sub(new Vector3f(modelRight).mul(apart)).lerp(hl, two));
            else hr.set(new Vector3f(hl).add(new Vector3f(modelRight).mul(apart)).lerp(hr, two));
        }
        double time = player.tickCount + pt;
        Vector3f c = VaporBubble.drawPair(ps, buffers, light, stack, a, hl, hr, new Vector3f(0, -1, 0), new Vector3f(0, 0, -1),
                VaporBubble.LID_3P, VaporBubble.BALL_3P, 0, time, false, false);
        // the ball in the world: the renderer's turn, flip and scale undone by hand
        float yaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
        Vector3f w = new Vector3f(-c.x, -(c.y - 1.501f), c.z).mul(0.9375f * player.getScale());
        Axis.YP.rotationDegrees(180 - yaw).transform(w);
        Vec3 at = player.getPosition(pt);
        VaporBubble.ballAt(a, at.x + w.x, at.y + w.y + (player.isCrouching() ? -0.125 : 0), at.z + w.z);
    }

    /** The middle of a fist's end, in the model's space. */
    private static Vector3f fist(PlayerModel<AbstractClientPlayer> m, HumanoidArm arm) {
        PoseStack s = new PoseStack();
        m.translateToHand(arm, s);
        Vector3f p = new Vector3f(arm == HumanoidArm.RIGHT ? -1 / 16f : 1 / 16f, 10.5f / 16, 0);
        return s.last().pose().transformPosition(p);
    }
}
