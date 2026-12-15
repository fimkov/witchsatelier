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
 * The Vapor Bubble seen on a player: the two saucers held one above the other, the lower flat on the holder's palm, the
 * upper under the other hand, the water filling the space between. With the other hand busy and the bubble at rest, the
 * shut pair sits on the one hand that holds it.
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
        HumanoidArm holder = VaporBubble.arm(player, hand);
        Vector3f up = new Vector3f(0, -1, 0), fwd = new Vector3f(0, 0, -1);
        float d = VaporBubble.D_3P;
        Vector3f c = VaporBubble.centre3p(a);
        float two = (float) Mth.clamp(a.two, 0, 1);
        if (two < 0.999f) {
            // in one hand: the shut pair rests on that fist
            Vector3f onFist = fist(getParentModel(), holder).add(0, -(VaporBubble.BACK * d + 1.1f / 16), 0);
            c = onFist.lerp(c, two);
        }
        double time = player.tickCount + pt;
        Vector3f lip = VaporBubble.drawPair(ps, buffers, light, stack, a, c, up, fwd, 0, d, time);
        // the lip in the world: the renderer's turn, flip and scale undone by hand
        float yaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
        Vector3f w = new Vector3f(-lip.x, -(lip.y - 1.501f), lip.z).mul(0.9375f * player.getScale());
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
