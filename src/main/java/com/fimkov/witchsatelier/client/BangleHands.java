package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.item.artifact.LightTracerBangleItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * A Light Tracer Bangle is worn, not held: in first person the hand carrying it is drawn bare with the bangle round its
 * wrist (third person puts it there through the model's hand transform). Held to use, the forearm comes up and turns
 * so the bangle faces forward, on a spring, and the crystal is lit from within.
 */
public final class BangleHands {
    private BangleHands() {}

    /** Which look the bangle is drawn in (1..3). */
    public static int look = 1;

    private static final double[] RAISE = new double[2], RAISE_V = new double[2];

    static void onRenderHand(RenderHandEvent e) {
        ItemStack stack = e.getItemStack();
        if (!(stack.getItem() instanceof LightTracerBangleItem)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isInvisible()) return;
        e.setCanceled(true);
        InteractionHand hand = e.getHand();
        boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        float f = right ? 1 : -1;
        float s = raise(hand.ordinal(), player.isUsingItem() && player.getUsedItemHand() == hand);
        float t = player.tickCount + e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        float breathe = Mth.sin(t * 0.08f) * 0.006f;
        // raised: the forearm comes up into view and rolls the wrist towards the middle
        ps.translate(f * -0.10f * s, 0.12f * s + breathe, -0.06f * s);
        ps.mulPose(Axis.XP.rotationDegrees(10f * s));
        ps.mulPose(Axis.ZP.rotationDegrees(f * 10f * s));
        int light = e.getPackedLight();
        if (s > 0.02f) {
            int block = Math.max(LightTexture.block(light), Math.round(15 * Math.min(1, s * 1.3f)));
            light = LightTexture.pack(block, LightTexture.sky(light));
        }
        renderArmWithBangle(ps, e.getMultiBufferSource(), e.getPackedLight(), light, player, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT,
                stack, e.getEquipProgress());
        ps.popPose();
    }

    /** Moves the hand's raise on its spring towards 1 while in use and back to 0 after. */
    private static float raise(int h, boolean using) {
        long now = System.nanoTime();
        double dt = LAST[h] == 0 ? 0 : Math.min(0.1, (now - LAST[h]) / 1e9);
        LAST[h] = now;
        TARGET[h] = using ? 1 : 0;
        step(h, dt);
        return (float) RAISE[h];
    }

    private static final double[] TARGET = new double[2];
    private static final long[] LAST = new long[2];

    private static void step(int h, double dt) {
        double ticks = dt * 20;
        for (double left = ticks; left > 1e-6; left -= 0.25) {
            double k = Math.min(0.25, left);
            RAISE_V[h] += (0.30 * (TARGET[h] - RAISE[h]) - 0.62 * RAISE_V[h]) * k;
            RAISE[h] += RAISE_V[h] * k;
        }
    }

    private static void renderArmWithBangle(PoseStack ps, MultiBufferSource buffers, int armLight, int bangleLight, AbstractClientPlayer player,
                                            HumanoidArm arm, ItemStack stack, float equip) {
        Minecraft mc = Minecraft.getInstance();
        boolean right = arm == HumanoidArm.RIGHT;
        float f = right ? 1 : -1;
        // the bare hand, posed as the game poses an empty one
        ps.translate(f * 0.64f, -0.6f + equip * -0.6f, -0.72f);
        ps.mulPose(Axis.YP.rotationDegrees(f * 45f));
        ps.translate(f * -1.0f, 3.6f, 3.5f);
        ps.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        ps.mulPose(Axis.XP.rotationDegrees(200f));
        ps.mulPose(Axis.YP.rotationDegrees(f * -135f));
        ps.translate(f * 5.6f, 0, 0);
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        if (right) pr.renderRightHand(ps, buffers, armLight, player);
        else pr.renderLeftHand(ps, buffers, armLight, player);
        // the bangle where the arm's hand holds things, its own transform taking it up to the wrist
        PlayerModel<AbstractClientPlayer> model = pr.getModel();
        ps.pushPose();
        (right ? model.rightArm : model.leftArm).translateAndRotate(ps);
        ps.mulPose(Axis.XP.rotationDegrees(-90f));
        ps.mulPose(Axis.YP.rotationDegrees(180f));
        ps.translate(f / 16f, 0.125f, -0.625f);
        mc.getItemRenderer().renderStatic(player, stack, right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                !right, ps, buffers, player.level(), bangleLight, OverlayTexture.NO_OVERLAY, player.getId());
        ps.popPose();
    }
}
