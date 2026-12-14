package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The Vapor Bubble as everyone sees it: two loose copper lids, one in each hand. At rest they are held together as one
 * small round box. Held in use, the hands draw them apart (a little press first, then a spring that runs past and
 * settles), moisture spirals in from the air into the gap and gathers into a ball of water that floats there, bobbing.
 * Looking down tips the lids open underneath and the water pours out as a stream ({@link VaporStream}); let go before
 * that and the lids close on it and it runs away.
 *
 * <p>All of it follows from the use the game already shares (who uses it, for how long, where they look), so the
 * holder and anyone watching see the same. First person is drawn by {@link VaporHands}, third person by
 * {@link VaporLayer}, the arms raised by {@link #pose}.
 */
public final class VaporBubble {
    private VaporBubble() {}

    static final ModelResourceLocation LID = model("vapor_lid"), BALL = model("vapor_ball"), DROP = model("vapor_drop"),
            CLOSED = model("vapor_closed");

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/gadget/" + name));
    }

    static void registerAdditional(ModelEvent.RegisterAdditional e) {
        e.register(LID);
        e.register(BALL);
        e.register(DROP);
        e.register(CLOSED);
    }

    /** One holder's lids: how far apart, how much in both hands, how far tipped, and the water between them. */
    static final class Anim {
        double open, openV, two, twoV, tilt, tiltV;
        /** How much has gathered (0..1), and how much of that is still between the lids. */
        double fill, water;
        /** Ticks in use, ticks the lids have been tipped, ticks since the use ended. */
        double used, tipped, after = 99;
        boolean using, poured;
        double last = Double.NaN;
        /** Where the water ball was last drawn, in the world (for the stream). */
        double bx = Double.NaN, by, bz;
    }

    private static final Map<Integer, Anim> ANIMS = new HashMap<>();

    static boolean isBubble(ItemStack s) {
        return s.getItem() instanceof VaporBubbleItem;
    }

    /** The hand holding the bubble (the main hand first), or null. */
    static InteractionHand hand(LivingEntity who) {
        if (isBubble(who.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (isBubble(who.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    /** Which arm holds the bubble. */
    static HumanoidArm arm(LivingEntity who, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? who.getMainArm() : who.getMainArm().getOpposite();
    }

    /** This holder's lids moved on to now; null when they hold no bubble. */
    static Anim anim(LivingEntity who, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        InteractionHand hand = hand(who);
        if (hand == null) {
            ANIMS.remove(who.getId());
            return null;
        }
        Anim a = ANIMS.computeIfAbsent(who.getId(), k -> new Anim());
        if (ANIMS.size() > 64) ANIMS.keySet().removeIf(k -> mc.level.getEntity(k) == null);
        double time = mc.level.getGameTime() + pt;
        if (Double.isNaN(a.last)) a.last = time;
        double dt = Math.max(0, Math.min(4, time - a.last));
        a.last = time;
        if (dt == 0) return a;

        boolean using = who.isUsingItem() && isBubble(who.getUseItem());
        if (using && !a.using) {
            a.fill = a.water = a.tipped = 0;
            a.poured = false;
        }
        if (!using && a.using) {
            a.poured = a.tipped >= VaporBubbleItem.POUR_TICKS - 1.5;
            a.after = 0;
        }
        a.using = using;
        a.used = using ? who.getTicksUsingItem() + pt : 0;
        ItemStack other = hand == InteractionHand.MAIN_HAND ? who.getOffhandItem() : who.getMainHandItem();
        double twoTo = using || other.isEmpty() ? 1 : 0;
        double openTo, tiltTo = 0;
        if (using) {
            // a little press together first, then they are drawn apart
            openTo = a.used < 3 ? -0.12 : 1;
            a.fill = Math.max(a.fill, smooth((a.used - 4) / (VaporBubbleItem.FILL_TICKS - 4.0)));
            boolean tip = VaporBubbleItem.tipped((int) a.used, who.getViewXRot(pt), a.tipped > 0 ? 1 : 0);
            a.tipped = tip ? a.tipped + dt : 0;
            tiltTo = tip ? 1 : 0;
            a.water = a.fill * (1 - smooth((a.tipped - 3) / (VaporBubbleItem.POUR_TICKS - 3.0)));
        } else {
            a.after += dt;
            // poured: the lids stay tipped while the last of the stream falls, then close; spilled: they close at once
            boolean draining = a.poured && a.after < 5;
            openTo = draining ? 1 : 0;
            tiltTo = draining ? 1 : 0;
            a.water = Math.max(0, a.water - dt / (a.poured ? 2.0 : 3.0));
            if (a.after > 8) a.fill = 0;
        }
        for (double left = dt; left > 1e-6; left -= 0.25) {
            double h = Math.min(0.25, left);
            boolean shutting = openTo <= 0;
            double k = shutting ? 0.34 : 0.26, d = shutting ? 0.62 : 0.42;
            a.openV += (k * (openTo - a.open) - d * a.openV) * h;
            a.open += a.openV * h;
            if (shutting && openTo == 0 && a.open < 0) {
                // the rims meet with a small knock back
                a.open = 0;
                a.openV = Math.abs(a.openV) < 0.02 ? 0 : -a.openV * 0.3;
            }
            if (a.open < -0.14) { a.open = -0.14; a.openV = 0; }
            a.twoV += (0.22 * (twoTo - a.two) - 0.58 * a.twoV) * h;
            a.two += a.twoV * h;
            a.tiltV += (0.24 * (tiltTo - a.tilt) - 0.55 * a.tiltV) * h;
            a.tilt += a.tiltV * h;
        }
        return a;
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ the arms in third person

    /** Set while the first-person arms are drawn, whose model must keep its plain pose. */
    static boolean drawingFirstPerson;

    /** Model units (a block) per lid: a lid is 10 pixels across at scale 1. */
    static final float LID_3P = 0.55f, BALL_3P = 0.62f;
    /** The gap between the rims when the lids are fully apart (blocks, third person). */
    static final float GAP_3P = 0.30f;

    /**
     * Raises both arms for the lids: held together low in front at rest, up before the chest while in use, drawn apart
     * as the lids part, and lowered with the gaze to pour.
     */
    public static void pose(LivingEntity e, ModelPart rightArm, ModelPart leftArm, ModelPart head) {
        if (drawingFirstPerson || !(e instanceof Player)) return;
        Minecraft mc = Minecraft.getInstance();
        Anim a = anim(e, mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (a == null || a.two < 0.01) return;
        float two = (float) Mth.clamp(a.two, 0, 1);
        float up = (float) Mth.clamp(a.open * 1.4, 0, 1);
        // at rest the forearms come forward; in use the arms rise, and follow the gaze down when it tips the lids
        float x = Mth.lerp(up, -0.62f, -1.22f) + (float) (a.tilt * 0.3 * Mth.clamp(head.xRot, 0, 1.2f));
        // the hands apart by the box's width, or by the gap: solve each arm's turn for its fist to land there
        float half = halfApart(a) * 16 + 2; // pixels from the middle to each fist's centre
        float reach = Math.max(4, 10 * Mth.sin(-x));
        float turn = (float) Math.asin(Mth.clamp((half - 6) / reach, -0.9f, 0.9f));
        HumanoidArm holder = arm(e, hand(e));
        for (int side = 0; side < 2; side++) {
            boolean right = side == 0;
            ModelPart arm = right ? rightArm : leftArm;
            float w = right == (holder == HumanoidArm.RIGHT) ? Math.min(1, two * 3) : two;
            float yr = right ? turn : -turn;
            arm.xRot = Mth.lerp(w, arm.xRot, x);
            arm.yRot = Mth.lerp(w, arm.yRot, yr);
            arm.zRot = Mth.lerp(w, arm.zRot, 0);
        }
    }

    /** Half the distance between the lids' crowns (blocks, third person scale). */
    static float halfApart(Anim a) {
        float depth = 4 / 16f * LID_3P;
        return depth + (float) Math.max(-0.02, a.open) * GAP_3P / 2;
    }

    // ------------------------------------------------------------------ drawing the pair

    /**
     * Draws the lids, the floating water and the moisture drawn in, in the current space.
     *
     * @param hl,hr where the left and right lids' crowns sit (against the hands)
     * @param upHint which way is up in this space
     * @param fwdHint which way is forward (away from the holder)
     * @param lid lid scale (1 = 10 pixels across)
     * @param ball the water ball's scale at full
     * @param faceIn how far (radians) each lid turns its inside toward the holder
     * @return the ball's centre, in this space
     */
    static Vector3f drawPair(PoseStack ps, MultiBufferSource buffers, int light, ItemStack stack, Anim a, Vector3f hl, Vector3f hr,
                             Vector3f upHint, Vector3f fwdHint, float lid, float ball, float faceIn, double time, boolean onlyRight,
                             boolean onlyLeft) {
        Vector3f ax = new Vector3f(hr).sub(hl);
        float apart = ax.length();
        if (apart < 1e-4f) ax.set(1, 0, 0); else ax.div(apart);
        Vector3f f = new Vector3f(fwdHint).sub(new Vector3f(ax).mul(fwdHint.dot(ax)));
        if (f.lengthSquared() < 1e-6f) f.set(0, 0, -1);
        f.normalize();
        Vector3f u = new Vector3f(ax).cross(f);
        if (u.dot(upHint) < 0) u.negate();
        Vector3f mid = new Vector3f(hl).add(hr).mul(0.5f);
        float tilt = (float) Mth.clamp(a.tilt, -0.2, 1.2);
        float tip = tilt * 0.85f; // the lids open underneath by this much (radians each)
        float depth = 4 / 16f * lid;
        for (int side = 0; side < 2; side++) {
            boolean right = side == 1;
            if (right ? onlyLeft : onlyRight) continue;
            float s = right ? 1 : -1;
            // the dome points to its hand; tipped, the domes rise so the insides face down; turned a little to the eye
            Vector3f dome = new Vector3f(ax).mul(s * Mth.cos(tip) * Mth.cos(faceIn))
                    .add(new Vector3f(u).mul(Mth.sin(tip)))
                    .add(new Vector3f(f).mul(Mth.sin(faceIn) * Mth.cos(tip))).normalize();
            Vector3f crown = right ? hr : hl;
            Vector3f rim = new Vector3f(crown).sub(new Vector3f(dome).mul(depth));
            Vector3f z = new Vector3f(f).sub(new Vector3f(dome).mul(f.dot(dome))).normalize();
            Vector3f x = new Vector3f(dome).cross(z);
            ps.pushPose();
            ps.translate(rim.x, rim.y, rim.z);
            ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(x, dome, z)));
            ps.scale(lid, lid, lid);
            ps.translate(-0.5, -0.5, -0.5);
            model(LID, stack, ps, buffers, light, false);
            ps.popPose();
        }
        if (onlyLeft || onlyRight) return mid;
        // the water: gathered into a ball that bobs between the lids; tipped, it sags out underneath as it pours
        float w = (float) Mth.clamp(a.water, 0, 1);
        Vector3f c = new Vector3f(mid).add(new Vector3f(u).mul((float) (Math.sin(time * 0.11) * 0.012 * lid / LID_3P)));
        float r = 4 / 16f * ball;
        c.add(new Vector3f(u).mul(-tilt * r * 0.6f)).add(new Vector3f(f).mul(tilt * r * 0.25f));
        if (w > 0.02f) {
            float k = (float) Math.cbrt(w);
            float wob = 1 + 0.035f * (float) Math.sin(time * 0.19);
            float sx = ball * k * wob, sy = ball * k / wob * (1 + tilt * 0.25f);
            ps.pushPose();
            ps.translate(c.x, c.y, c.z);
            Vector3f bz = new Vector3f(f), bx = new Vector3f(u).cross(bz);
            ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(bx, u, bz)));
            ps.mulPose(com.mojang.math.Axis.YP.rotation((float) (time * 0.03)));
            ps.scale(sx, sy, sx);
            ps.translate(-0.5, -0.5, -0.5);
            model(BALL, stack, ps, buffers, light, true);
            ps.popPose();
        }
        // moisture spiralling in from the air while it gathers
        if (a.using && a.used > 2) {
            float reach = 0.6f * lid / LID_3P;
            for (int i = 0; i < 24; i++) {
                int armN = i % 4;
                double p = ((a.used / 18.0) + (i / 4) / 6.0 + armN * 0.07) % 1.0;
                double born = a.used - p * 18;
                if (born < 1 || born > VaporBubbleItem.FILL_TICKS - 6) continue;
                double rr = reach * Math.pow(1 - p, 1.3);
                double th = armN * Math.PI / 2 + p * Math.PI * 2.4 + time * 0.03;
                double hh = reach * 0.35 * Math.pow(1 - p, 1.6) * (armN % 2 == 1 ? -0.6 : 1);
                Vector3f d = new Vector3f(c)
                        .add(new Vector3f(ax).mul((float) (Math.cos(th) * rr)))
                        .add(new Vector3f(f).mul((float) (Math.sin(th) * rr)))
                        .add(new Vector3f(u).mul((float) hh));
                float size = (float) (ball * 0.32 * Math.min(1, p / 0.2) * (p > 0.8 ? 0.4 + 0.6 * (1 - p) / 0.2 : 1));
                ps.pushPose();
                ps.translate(d.x, d.y, d.z);
                ps.mulPose(com.mojang.math.Axis.YP.rotation((float) th));
                ps.scale(size, size, size);
                ps.translate(-0.5, -0.5, -0.5);
                model(DROP, stack, ps, buffers, light, true);
                ps.popPose();
            }
        }
        return c;
    }

    static void model(ModelResourceLocation id, ItemStack stack, PoseStack ps, MultiBufferSource buffers, int light, boolean water) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel m = mc.getModelManager().getModel(id);
        var vc = ItemRenderer.getFoilBufferDirect(buffers, water ? Sheets.translucentItemSheet() : Sheets.cutoutBlockSheet(), true,
                !water && stack.hasFoil());
        mc.getItemRenderer().renderModelLists(m, stack, light, OverlayTexture.NO_OVERLAY, ps, vc);
    }

    /** Notes where the ball is in the world, for the stream drawn from it. */
    static void ballAt(Anim a, double x, double y, double z) {
        a.bx = x;
        a.by = y;
        a.bz = z;
    }

    /** Whether a player's hand item is left out of the usual drawing: the lids are drawn by {@link VaporLayer}. */
    public static boolean hides(LivingEntity e, HumanoidArm arm, ItemStack stack) {
        if (!(e instanceof Player) || stack.isEmpty()) return false;
        if (isBubble(stack)) return true;
        InteractionHand hand = hand(e);
        if (hand == null || arm == arm(e, hand)) return false;
        Anim a = ANIMS.get(e.getId());
        return a != null && a.two > 0.5;
    }

    /** For the harness: how long this holder's lids have been tipped. */
    public static double debugTipped(LivingEntity e) {
        Anim a = ANIMS.get(e.getId());
        return a == null ? 0 : a.tipped;
    }

    static Anim peek(int id) {
        return ANIMS.get(id);
    }
}
