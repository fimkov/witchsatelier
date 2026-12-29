package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class HandsRenderer {
    private static final float REACH_X = -0.16f, REACH_Y = 0.10f, REACH_Z = -0.12f, REACH_PITCH = -14f;
    private static final float DIP_X = -0.52f, DIP_Y = -0.06f, DIP_DEPTH = 0.10f;
    private static final int DIP_TICKS = 14;

    private static final float WELL_X = 0.43f, WELL_Y = -0.17f, WELL_Z = -0.75f, WELL_SCALE = 0.42f;

    private static int dipTick = -1;
    private static int lastNib = -1;
    private static float reach;
    private static long lastFrame;

    private HandsRenderer() {}

    static void onClientTick(ClientTickEvent.Post e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        ItemStack pen = p.getMainHandItem();
        int nib = -1;
        if (pen.getItem() instanceof InkPenItem) {
            LoadedInk l = InkPenItem.loaded(pen);
            nib = l == null ? 0 : l.amount();
        }
        if (lastNib >= 0 && nib > lastNib) dipTick = 0;
        lastNib = nib;
        if (dipTick >= 0 && ++dipTick > DIP_TICKS) dipTick = -1;
    }

    private static void updateReach() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float target = ClientDrawing.active() && !ClientDrawing.erasingNow() ? 1f : 0f;
        reach += (target - reach) * (1 - (float) Math.exp(-dt * 9));
        // a glyph on the pen for stamping: the pen hand goes down and out, clear of the ghost where the player looks;
        // it rises a touch first and settles with a small overshoot, and comes back when the stamp is put away
        boolean away = BlockStamp.active() != null;
        if (away != stampTucked) stampV += away ? -1.4f : 0.7f;
        stampTucked = away;
        for (float left = dt; left > 0; left -= 0.008f) {
            float h = Math.min(0.008f, left);
            float k = 70, c = 2 * (float) Math.sqrt(k) * 0.68f;
            stampV += (k * ((away ? 1 : 0) - stampAway) - c * stampV) * h;
            stampAway += stampV * h;
        }
    }

    private static float stampAway, stampV;
    private static boolean stampTucked;

    static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || player.isInvisible()) return;
        ItemStack main = player.getMainHandItem();
        ItemStack stack = e.getItemStack();
        boolean right = (e.getHand() == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        HumanoidArm arm = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
        if (e.getHand() == InteractionHand.OFF_HAND) {
            if (main.getItem() instanceof InkPenItem && PenDetach.phase(player, e.getPartialTick()) != null) {
                // the vial just pulled off the pen: the free hand is drawn with the pen hand until it has gone down
                e.setCanceled(true);
                offHidden = true;
                return;
            }
            if (offHidden) {
                // and then comes back up the usual way, with what it holds now
                offHidden = false;
                mc.gameRenderer.itemInHandRenderer.itemUsed(InteractionHand.OFF_HAND);
            }
        }
        if (e.getHand() == InteractionHand.OFF_HAND && stack.getItem() instanceof InkPenItem) {
            // a pen carried in the off hand is held in a hand too, the way the drawing hand holds it, not left floating
            e.setCanceled(true);
            renderArmWithItem(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), player, arm, stack, e.getEquipProgress(), 0);
            return;
        }
        if (stack.is(ModItems.INK_VIAL.get())) {
            // the little vial never floats beside the screen: it stands in a hand, whichever hand and whatever the other holds
            e.setCanceled(true);
            vialInHand(e, player, stack, arm);
            return;
        }
        if (!(main.getItem() instanceof InkPenItem)) return;
        float pt = e.getPartialTick();
        float t = player.tickCount + pt;
        PoseStack ps = e.getPoseStack();
        float side = right ? 1 : -1;

        if (e.getHand() == InteractionHand.MAIN_HAND) {
            e.setCanceled(true);
            updateReach();
            ps.pushPose();
            float breathe = Mth.sin(t * 0.08f) * 0.006f;
            float r = reach;

            float sx = ClientDrawing.swayX * r, sy = ClientDrawing.swayY * r;
            float secs = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
            float scratch = ClientDrawing.scratch * r * Mth.sin(secs * 21f) * 0.0035f;
            ps.translate(side * REACH_X * r - sx * 0.035f, REACH_Y * r + breathe + sy * 0.03f + scratch, REACH_Z * r);
            ps.translate(side * 0.22f * stampAway, -0.5f * stampAway, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(-side * 14f * stampAway));
            ps.mulPose(Axis.XP.rotationDegrees(REACH_PITCH * r + sy * 4f));
            ps.mulPose(Axis.YP.rotationDegrees(-sx * 5f));
            if (dipTick >= 0) {
                float d = (dipTick + pt) / DIP_TICKS;
                float go = Mth.sin(d * Mth.PI);
                float dunk = Math.max(0, Mth.sin(d * Mth.PI * 2 - Mth.HALF_PI)) * DIP_DEPTH;
                ps.translate(side * DIP_X * go, DIP_Y * go - dunk, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(side * 18f * go));
            }
            PenDetach.Phase ph = PenDetach.phase(player, pt);
            float flip = 0;
            if (ph != null) {
                // the pen hand comes up toward the middle and the pen is turned over in the fingers, its capped top
                // up to the free hand; it gives a little at the pop
                float h = ph.hold();
                ps.translate(side * DETACH_PEN[0] * h, DETACH_PEN[1] * h - 0.05f * ph.recoil(), DETACH_PEN[2] * h);
                ps.mulPose(Axis.ZP.rotationDegrees(side * (DETACH_PEN[3] * h + 6f * ph.twist())));
                ps.mulPose(Axis.XP.rotationDegrees(DETACH_PEN[4] * h + 8f * ph.recoil()));
                flip = ph.flip();
            }
            renderArmWithItem(ps, e.getMultiBufferSource(), e.getPackedLight(), player, arm, stack, ph != null ? 0 : e.getEquipProgress(), flip);
            ps.popPose();
            if (ph != null) freeHand(ps, e.getMultiBufferSource(), e.getPackedLight(), player, arm.getOpposite(), ph);
        } else if (stack.getItem() instanceof InkwellItem) {
            e.setCanceled(true);
            float lift = dipTick >= 0 ? Mth.sin((dipTick + pt) / DIP_TICKS * Mth.PI) : 0;
            float bob = Mth.sin(t * 0.08f + 1) * 0.005f;

            ps.pushPose();
            ps.translate(side * (-0.06f - 0.06f * lift), -0.08f + 0.04f * lift + bob, 0.02f);
            renderArm(ps, e.getMultiBufferSource(), e.getPackedLight(), player, arm, e.getEquipProgress());
            ps.popPose();
            ps.pushPose();
            ps.translate(side * (WELL_X - 0.06f * lift), WELL_Y + 0.04f * lift + bob - e.getEquipProgress() * 0.6f, WELL_Z);
            ps.mulPose(Axis.YP.rotationDegrees(side * -25f));
            ps.scale(WELL_SCALE, WELL_SCALE, WELL_SCALE);
            mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIXED, false, ps, e.getMultiBufferSource(),
                    player.level(), e.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
            ps.popPose();
        }
    }

    /** The vial sunk a little into the fist that holds it: where it is, and its size. */
    private static final float VIAL_X = 0.54f, VIAL_Y = -0.31f, VIAL_Z = -0.95f, VIAL_SCALE = 0.44f;

    private static void vialInHand(RenderHandEvent e, LocalPlayer player, ItemStack stack, HumanoidArm arm) {
        float side = arm == HumanoidArm.RIGHT ? 1 : -1, pt = e.getPartialTick();
        float lift = dipTick >= 0 && e.getHand() == InteractionHand.OFF_HAND ? Mth.sin((dipTick + pt) / DIP_TICKS * Mth.PI) : 0;
        float bob = Mth.sin((player.tickCount + pt) * 0.08f + 1) * 0.005f;
        float push = Mth.sin(e.getSwingProgress() * Mth.PI); // reaching out to set it down
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(side * (-0.06f * lift - 0.10f * push), 0.04f * lift + bob - 0.03f * push, -0.16f * push);
        ps.pushPose();
        ps.translate(side * -0.06f, -0.08f, 0.02f);
        renderArm(ps, e.getMultiBufferSource(), e.getPackedLight(), player, arm, e.getEquipProgress());
        ps.popPose();
        ps.translate(side * VIAL_X, VIAL_Y - e.getEquipProgress() * 0.6f, VIAL_Z);
        ps.mulPose(Axis.ZP.rotationDegrees(side * 7f));
        ps.mulPose(Axis.YP.rotationDegrees(side * -25f));
        ps.scale(VIAL_SCALE, VIAL_SCALE, VIAL_SCALE);
        Minecraft.getInstance().getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIXED, false, ps, e.getMultiBufferSource(),
                player.level(), e.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
        ps.popPose();
    }

    /** Pen hand while the vial comes off: x, y, z offset (toward the middle, up, in), roll and pitch at full hold. */
    /** The off hand was hidden for the free hand's part in pulling a vial off. */
    private static boolean offHidden;

    static final float[] DETACH_PEN = {-0.12f, 0.12f, -0.04f, 14f, -12f};
    /** Free hand at the vial: x, y, z offset from its own side (toward the middle, up, in) and its roll. */
    static final float[] DETACH_FREE = {-0.55f, 0.2f, -0.12f, 12f};
    /** Where in the hand frame the pen turns over (y, z): end over end in the fingers, its capped top up to the free hand. */
    static final float[] FLIP_GRIP = {0f, 0f};

    /**
     * The free hand pulling the vial off: it comes in from its side to the pen's top, twists with it, tightens, and at
     * the pop draws away down and out, carrying the vial when it went to that hand.
     */
    private static void freeHand(PoseStack ps, MultiBufferSource buffers, int light, LocalPlayer player, HumanoidArm arm, PenDetach.Phase ph) {
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack held = player.getItemInHand(hand);
        boolean carries = ph.fling() > 0 || ph.recoil() > 0 ? held.getItem() instanceof InkwellItem : false;
        if (!held.isEmpty() && !carries) return; // a hand already full does not help: the pen hand does it alone
        float f = arm == HumanoidArm.RIGHT ? 1 : -1;
        float h = ph.hold(), fl = ph.fling();
        ps.pushPose();
        ps.translate(f * (DETACH_FREE[0] * h + 0.25f * fl), DETACH_FREE[1] * h - 0.03f * ph.tight() - 0.55f * fl - 0.9f * ph.drop() + 0.02f * ph.twist(),
                DETACH_FREE[2] * h);
        ps.mulPose(Axis.ZP.rotationDegrees(f * (DETACH_FREE[3] * h - 9f * ph.twist() + 20f * fl)));
        if (carries) renderArmWithItem(ps, buffers, light, player, arm, held, 0, 0);
        else renderArm(ps, buffers, light, player, arm, 0);
        ps.popPose();
    }

    private static void renderArm(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player, HumanoidArm arm, float equip) {
        Minecraft mc = Minecraft.getInstance();
        boolean right = arm == HumanoidArm.RIGHT;
        float f = right ? 1 : -1;
        ps.translate(f * 0.64f, -0.6f + equip * -0.6f, -0.72f);
        ps.mulPose(Axis.YP.rotationDegrees(f * 45f));
        ps.translate(f * -1.0f, 3.6f, 3.5f);
        ps.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        ps.mulPose(Axis.XP.rotationDegrees(200f));
        ps.mulPose(Axis.YP.rotationDegrees(f * -135f));
        ps.translate(f * 5.6f, 0, 0);
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        if (right) pr.renderRightHand(ps, buffers, light, player);
        else pr.renderLeftHand(ps, buffers, light, player);
    }

    private static void renderArmWithItem(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                          HumanoidArm arm, ItemStack stack, float equip, float flip) {
        Minecraft mc = Minecraft.getInstance();
        boolean right = arm == HumanoidArm.RIGHT;
        float f = right ? 1 : -1;
        ps.translate(f * 0.64f, -0.6f + equip * -0.6f, -0.72f);
        ps.mulPose(Axis.YP.rotationDegrees(f * 45f));
        ps.translate(f * -1.0f, 3.6f, 3.5f);
        ps.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        ps.mulPose(Axis.XP.rotationDegrees(200f));
        ps.mulPose(Axis.YP.rotationDegrees(f * -135f));
        ps.translate(f * 5.6f, 0, 0);
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        if (right) pr.renderRightHand(ps, buffers, light, player);
        else pr.renderLeftHand(ps, buffers, light, player);

        PlayerModel<AbstractClientPlayer> model = pr.getModel();
        ps.pushPose();
        (right ? model.rightArm : model.leftArm).translateAndRotate(ps);
        ps.mulPose(Axis.XP.rotationDegrees(-90f));
        ps.mulPose(Axis.YP.rotationDegrees(180f));
        ps.translate(f / 16f, 0.125f, -0.625f);
        if (flip != 0) {
            // turned over about the grip, a little up the pen from the hand
            ps.translate(0, FLIP_GRIP[0], FLIP_GRIP[1]);
            ps.mulPose(Axis.ZP.rotationDegrees(-f * 180 * flip));
            ps.translate(0, -FLIP_GRIP[0], -FLIP_GRIP[1]);
        }
        mc.getItemRenderer().renderStatic(player, stack, right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                !right, ps, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
        ps.popPose();
    }
}
