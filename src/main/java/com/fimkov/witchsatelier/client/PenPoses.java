package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/**
 * Players drawing on a page held in a hand with a pen they only carry: the pen is shown in the drawing hand
 * and the arms take a writing pose, the pen hand moving while a stroke goes down. Others are told by the
 * server ({@link DrawingPoses}); the local player's own state comes from its open page screen.
 */
public final class PenPoses {
    public record Drawing(InteractionHand pageHand, boolean stroking, ItemStack pen) {}

    private static final Map<Integer, Drawing> OTHERS = new HashMap<>();
    private static Drawing local;

    private PenPoses() {}

    static void accept(Payloads.DrawingPose p) {
        BookAnim.remote(p);
        if (p.state() == DrawingPoses.TURN_ON || p.state() == DrawingPoses.TURN_BACK) return;
        if (p.state() == DrawingPoses.NONE || p.pen().isEmpty()) OTHERS.remove(p.entity());
        else OTHERS.put(p.entity(), new Drawing(p.pageHand(), p.state() == DrawingPoses.STROKING, p.pen()));
    }

    static void forget(int entity) {
        OTHERS.remove(entity);
        BookAnim.forget(entity);
    }

    static void clear() {
        OTHERS.clear();
        local = null;
    }

    /** The local page screen opened, a stroke started or ended (state 1 or 2), or the screen closed (0). */
    static void local(InteractionHand pageHand, byte state) {
        var mc = Minecraft.getInstance();
        Drawing now = state == DrawingPoses.NONE ? null : new Drawing(pageHand, state == DrawingPoses.STROKING, ItemStack.EMPTY);
        boolean changed = now == null ? local != null : local == null || local.stroking() != now.stroking() || local.pageHand() != pageHand;
        local = now;
        var conn = mc.getConnection();
        if (changed && conn != null && conn.hasChannel(Payloads.PageDrawing.TYPE)) {
            PacketDistributor.sendToServer(new Payloads.PageDrawing(pageHand, state));
        }
    }

    /** For the visual check: the local player draws (stroking or not), or stops ({@code null}). */
    public static void debugLocal(InteractionHand pageHand, Boolean stroking) {
        local(pageHand, stroking == null ? DrawingPoses.NONE : stroking ? DrawingPoses.STROKING : DrawingPoses.OPEN);
    }

    public static Drawing of(LivingEntity e) {
        if (!(e instanceof Player p)) return null;
        var mc = Minecraft.getInstance();
        if (p == mc.player) {
            if (local == null) return null;
            ItemStack pen = InkPenItem.pagePen(p);
            return pen.isEmpty() ? null : new Drawing(local.pageHand(), local.stroking(), pen);
        }
        return OTHERS.isEmpty() ? null : OTHERS.get(p.getId());
    }

    /** The pen to show in that arm instead of what the hand holds, or null to leave the hand as it is. */
    public static ItemStack penIn(LivingEntity e, HumanoidArm arm) {
        Drawing d = of(e);
        if (d == null) return null;
        return drawingArm(e, d) == arm ? d.pen() : null;
    }

    private static HumanoidArm drawingArm(LivingEntity e, Drawing d) {
        boolean penInMain = d.pageHand() == InteractionHand.OFF_HAND;
        return penInMain ? e.getMainArm() : e.getMainArm().getOpposite();
    }

    /**
     * Lays the arms in a writing pose: the page held up in front, the pen hand over it, scribbling while a
     * stroke goes down and lifted a little between strokes. Called at the end of the model's own setup.
     */
    public static void pose(LivingEntity e, ModelPart rightArm, ModelPart leftArm, float age, float headPitch, boolean crouching) {
        if (age == 0) return; // the first-person hand is set up with every angle at zero: leave it as it is
        if (PenDetach.pose(e, rightArm, leftArm, age)) return;
        Drawing d = of(e);
        if (d == null || BookAnim.of(e) != null || e.isSleeping() || e.isFallFlying() || e.isVisuallySwimming() || e.getPose() == Pose.SPIN_ATTACK) return;
        HumanoidArm penArm = drawingArm(e, d);
        ModelPart pen = penArm == HumanoidArm.RIGHT ? rightArm : leftArm;
        ModelPart page = penArm == HumanoidArm.RIGHT ? leftArm : rightArm;
        float in = penArm == HumanoidArm.RIGHT ? -1 : 1; // the pen arm's inward yaw; the page arm's is the opposite
        float look = Mth.clamp(headPitch * Mth.DEG_TO_RAD, -0.6f, 0.9f) * 0.35f;
        float base = (crouching ? 0.4f : 0f) + look;
        float bob = Mth.sin(age * 0.067f) * 0.04f;

        page.xRot = -0.95f + base + bob;
        page.yRot = -in * 0.32f;
        page.zRot = -in * 0.05f;

        float scribbleX = 0, scribbleY = 0, lift = 0.14f;
        if (d.stroking()) {
            lift = 0;
            scribbleX = Mth.sin(age * 1.7f) * 0.05f + Mth.sin(age * 0.53f) * 0.04f;
            scribbleY = Mth.sin(age * 1.1f) * 0.12f + Mth.sin(age * 0.31f) * 0.08f;
        }
        pen.xRot = -0.88f + base + bob * 0.5f - lift + scribbleX;
        pen.yRot = in * 0.48f + scribbleY;
        pen.zRot = in * 0.08f;
    }
}
