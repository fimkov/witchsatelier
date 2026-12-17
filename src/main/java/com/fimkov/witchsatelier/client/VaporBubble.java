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
 * The Vapor Bubble as everyone sees it: two loose shallow saucers, the seal inked inside each. At rest they lie face to
 * face as one flat round case. Held in use, the holder's hand stays flat under the lower saucer while the other lifts
 * the upper one away (a little press first, then a spring that runs past and settles). The water is born on the seals
 * as a thread that unrolls outward into a coil, ring after ring, until the coils merge into one mass that fills the
 * whole space between them, bulging past the rims, and its whirl settles. Looking down leans the pair forward and the
 * water pours off the lower saucer's lip as a stream ({@link VaporStream}); let go before that and the saucers close
 * on it and it runs away.
 *
 * <p>All of it follows from the use the game already shares (who uses it, for how long, where they look), so the
 * holder and anyone watching see the same. First person is drawn by {@link VaporHands}, third person by
 * {@link VaporLayer}, the arms raised by {@link #pose}.
 */
public final class VaporBubble {
    private VaporBubble() {}

    static final ModelResourceLocation LID = model("vapor_saucer"), BALL = model("vapor_ball"), DROP = model("vapor_drop"),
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

    /** One holder's saucers: how far apart, how much in both hands, how far tipped, and the water between them. */
    static final class Anim {
        double open, openV, two, twoV, tilt, tiltV;
        /** How much has gathered (0..1), and how much of that is still between the saucers. */
        double fill, water;
        /** Ticks in use, ticks the saucers have been tipped, ticks since the use ended. */
        double used, tipped, after = 99;
        boolean using, streaming;
        /** Ticks since the stream last stopped. */
        double sinceStream = 99;
        /** The whirl of the water about the axis (radians, per tick), and where it settles once full (NaN before). */
        double spin, spinV, rest = Double.NaN;
        /** The water's colour where the holder stands (the biome's, as water blocks there have it). */
        int tint = 0x3F76E4;
        /** How much water shows (springs after what has gathered, a little past it when it fills). */
        double grow, growV;
        double last = Double.NaN;
        /** Where the lower saucer's lip was last drawn, in the world (for the stream). */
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

    /** This holder's saucers moved on to now; null when they hold no bubble. */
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
        a.tint = net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(mc.level, who.blockPosition());
        if (Double.isNaN(a.last)) a.last = time;
        double dt = Math.max(0, Math.min(4, time - a.last));
        a.last = time;
        if (dt == 0) return a;

        boolean using = who.isUsingItem() && isBubble(who.getUseItem());
        if (using && !a.using) {
            a.fill = a.water = a.tipped = 0;
            a.grow = a.growV = a.spinV = 0;
            a.rest = Double.NaN;
        }
        if (!using && a.using) {
            a.after = 0;
        }
        a.using = using;
        a.used = using ? who.getTicksUsingItem() + pt : 0;
        ItemStack other = hand == InteractionHand.MAIN_HAND ? who.getOffhandItem() : who.getMainHandItem();
        // with a limited charge, only the water it holds shows (none once dry; it rises again as a glyph refills it)
        double have = VaporBubbleItem.shown(who.getItemInHand(hand));
        double twoTo = using || other.isEmpty() ? 1 : 0;
        double openTo, tiltTo = 0;
        if (using) {
            // a little press together first, then they are drawn apart
            openTo = a.used < 3 ? -0.12 : 1;
            a.fill = Math.max(a.fill, smooth((a.used - 6) / (VaporBubbleItem.FILL_TICKS - 6.0)));
            boolean tip = VaporBubbleItem.tipped((int) a.used, who.getViewXRot(pt), a.tipped > 0 ? 1 : 0);
            a.tipped = tip ? a.tipped + dt : 0;
            tiltTo = tip ? 1 : 0;
            // it never runs out: the stream is fed from the air as fast as it pours (with a charge, while it lasts)
            a.water = a.fill * have;
        } else {
            a.after += dt;
            // let go: the saucers close and the water is gone (what was still falling falls on, see the stream)
            openTo = 0;
            tiltTo = 0;
            a.water = Math.max(0, a.water - dt / 2.5);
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
            // the water winds up as it gathers; once full the whirl slows, runs a little past and settles back
            if (a.using && a.used < VaporBubbleItem.FILL_TICKS) {
                a.spinV += (0.17 - a.spinV) * 0.08 * h;
            } else {
                if (Double.isNaN(a.rest)) a.rest = a.spin + a.spinV * 7;
                a.spinV += (0.06 * (a.rest - a.spin) - 0.22 * a.spinV) * h;
            }
            a.spin += a.spinV * h;
            // while it gathers the water is first a coil on the seals, and only swells into one mass as the coils merge
            double growTo = a.using ? a.water * smooth((a.fill - 0.55) / 0.45) : a.water;
            a.growV += (0.15 * (growTo - a.grow) - 0.45 * a.growV) * h;
            a.grow = Math.max(0, a.grow + a.growV * h);
        }
        boolean streaming = a.using && a.tipped > 3 && have > 0.01;
        if (a.streaming && !streaming) a.sinceStream = 0;
        else a.sinceStream += dt;
        a.streaming = streaming;
        return a;
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------------ the shape of the pair

    /** In saucer diameters: half the gap between the rims when fully apart, a saucer's depth behind its rim. */
    static final float HALF_OPEN = 0.44f, BACK = 3 / 14f;
    /** The water's radius at full, in saucer diameters: it fills the space between the saucers and bulges past their rims. */
    static final float WATER_R = 0.65f;

    /** Half the gap between the two rims now, in saucer diameters. */
    static float gapHalf(Anim a) {
        return HALF_OPEN * (float) Mth.clamp(a.open, 0, 1.2);
    }

    /** How far the pair leans forward to pour (radians, on top of any lean of the view). */
    static float tip(Anim a) {
        return (float) Mth.clamp(a.tilt, -0.2, 1.2) * 0.8f;
    }

    /** The pair's axis (the lower saucer to the upper) leaned forward by {@code tip}. */
    static Vector3f axis(Vector3f up, Vector3f fwd, float tip) {
        return new Vector3f(up).mul(Mth.cos(tip)).add(new Vector3f(fwd).mul(Mth.sin(tip)));
    }

    /** Forward across the saucers' faces, square to {@link #axis}. */
    static Vector3f across(Vector3f up, Vector3f fwd, float tip) {
        return new Vector3f(fwd).mul(Mth.cos(tip)).sub(new Vector3f(up).mul(Mth.sin(tip)));
    }

    // ------------------------------------------------------------------ the arms in third person

    /** Set while the first-person arms are drawn, whose model must keep its plain pose. */
    static boolean drawingFirstPerson;

    /** A saucer's diameter on a player, in model units (16 pixels): wider than the chest is half. */
    static final float D_3P = 8.5f / 16;

    /** Where the middle of the pair is held on a player (model space, pixels; y down, -z forward): shut and fully open. */
    private static final Vector3f REST_3P = new Vector3f(0, 8.5f, -6.5f), OPEN_3P = new Vector3f(0, 3.5f, -8.5f);

    /** The pair's middle on a player when both hands hold it, in model units. */
    static Vector3f centre3p(Anim a) {
        float up = (float) Mth.clamp(a.open * 1.4, 0, 1);
        float press = (float) Math.max(0, -a.open);
        Vector3f c = new Vector3f(REST_3P).lerp(OPEN_3P, up).add(0, press * 6 + (float) Mth.clamp(a.tilt, 0, 1.2) * 1.5f, 0);
        return c.div(16);
    }

    /**
     * Where each fist goes (model units): the lower one flat under the lower saucer, the upper one over the upper saucer's
     * rim on its own side, a little forward.
     */
    static Vector3f[] grips(Anim a, Vector3f c, Vector3f up, Vector3f fwd, float tip, float d, float px, HumanoidArm lower) {
        Vector3f ax = axis(up, fwd, tip), fw = across(up, fwd, tip);
        Vector3f side = new Vector3f(up).cross(fwd).normalize(); // toward the model's +x in model space (y down)
        float sLower = lower == HumanoidArm.RIGHT ? -1 : 1; // a model's right arm is toward -x
        float gh = gapHalf(a) * d;
        Vector3f lo = new Vector3f(c).sub(new Vector3f(ax).mul(gh + BACK * d + 1.1f * px)).add(new Vector3f(side).mul(sLower * px));
        Vector3f hi = new Vector3f(c).add(new Vector3f(ax).mul(gh + BACK * d * 0.5f + 1.0f * px))
                .add(new Vector3f(side).mul(-sLower * d * 0.28f)).add(new Vector3f(fw).mul(d * 0.18f));
        return new Vector3f[] {lo, hi};
    }

    /**
     * Raises both arms for the saucers: the holder's hand flat under the lower one, the other over the upper one; together
     * low before the waist at rest, the upper hand lifted to head height as they part, both leaning forward to pour.
     */
    public static void pose(LivingEntity e, ModelPart rightArm, ModelPart leftArm, ModelPart head) {
        if (drawingFirstPerson || !(e instanceof Player)) return;
        Minecraft mc = Minecraft.getInstance();
        Anim a = anim(e, mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (a == null || a.two < 0.01) return;
        float two = (float) Mth.clamp(a.two, 0, 1);
        HumanoidArm holder = arm(e, hand(e));
        Vector3f c = centre3p(a);
        Vector3f[] g = grips(a, c, new Vector3f(0, -1, 0), new Vector3f(0, 0, -1), tip(a), D_3P, 1 / 16f, holder);
        for (int side = 0; side < 2; side++) {
            boolean right = side == 0;
            ModelPart arm = right ? rightArm : leftArm;
            boolean isHolder = right == (holder == HumanoidArm.RIGHT);
            float w = isHolder ? Math.min(1, two * 3) : two;
            aim(arm, new Vector3f(isHolder ? g[0] : g[1]).mul(16), w);
        }
    }

    /** Turns an arm so its fist reaches the target (pixels, model space), weighted against its own pose. */
    private static void aim(ModelPart arm, Vector3f target, float w) {
        Vector3f d = new Vector3f(target).sub(arm.x, arm.y, arm.z);
        float dist = d.length();
        if (dist < 1e-3f) return;
        d.div(dist);
        float x = -(float) Math.acos(Mth.clamp(d.y, -1, 1));
        float sx = Mth.sin(x);
        float y = Math.abs(sx) < 1e-4f ? 0 : (float) Mth.atan2(d.x / sx, d.z / sx);
        // an arm is a fixed length: a target too near is met by drawing the shoulder back a little
        float pull = Mth.clamp(10.5f - dist, 0, 2) * w;
        arm.x -= d.x * pull;
        arm.y -= d.y * pull;
        arm.z -= d.z * pull;
        arm.xRot = Mth.lerp(w, arm.xRot, x);
        arm.yRot = Mth.lerp(w, arm.yRot, y);
        arm.zRot = Mth.lerp(w, arm.zRot, 0);
    }

    // ------------------------------------------------------------------ drawing the pair

    /**
     * Draws the two saucers face to face along their axis, the water filling the space between them, and the moisture
     * drawn in, in the current space.
     *
     * @param c the middle between the two rims
     * @param up which way is up in this space
     * @param fwd which way is forward (away from the holder)
     * @param view an extra lean of the pair toward the eye (radians), for first person
     * @param d a saucer's diameter in this space
     * @return the lower saucer's front lip, where the water pours from
     */
    static Vector3f drawPair(PoseStack ps, MultiBufferSource buffers, int light, ItemStack stack, Anim a, Vector3f c, Vector3f up,
                             Vector3f fwd, float view, float d, double time) {
        float tip = tip(a) + view;
        Vector3f ax = axis(up, fwd, tip), fw = across(up, fwd, tip);
        float gh = gapHalf(a) * d;
        float lid = d * 16 / 14f; // the saucer model is 14 pixels across
        for (int side = 0; side < 2; side++) {
            boolean upper = side == 1;
            // each saucer's back (its dome) faces away from the other; the inked insides face each other
            Vector3f dome = new Vector3f(ax).mul(upper ? 1 : -1);
            Vector3f rim = new Vector3f(c).add(new Vector3f(dome).mul(gh));
            Vector3f z = new Vector3f(fw);
            Vector3f x = new Vector3f(dome).cross(z);
            ps.pushPose();
            ps.translate(rim.x, rim.y, rim.z);
            ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(x, dome, z)));
            ps.scale(lid, lid, lid);
            ps.translate(-0.5, -0.5, -0.5);
            model(LID, stack, ps, buffers, light, false);
            ps.popPose();
        }
        Vector3f lip = new Vector3f(c).sub(new Vector3f(ax).mul(gh)).add(new Vector3f(fw).mul(d * 0.5f));
        // the water: one mass held between the insides, as large as the gap lets it; tipped, it sags toward the lip
        float w = (float) Mth.clamp(a.grow, 0, 1.15);
        float tilt = (float) Mth.clamp(a.tilt, 0, 1.2);
        float ghn = gapHalf(a);
        float rn = Math.min(WATER_R * (float) Math.cbrt(w), (float) Math.sqrt(ghn * ghn + 0.235f) * 1.03f);
        float rw = rn * d;
        Vector3f wc = new Vector3f(c).add(new Vector3f(ax).mul((float) (Math.sin(time * 0.11) * 0.015 * d)))
                .add(new Vector3f(fw).mul(tilt * (0.5f * d - rw) * 0.5f)).add(new Vector3f(ax).mul(-tilt * Math.max(0, gh - rw) * 0.8f));
        Vector3f bx = new Vector3f(ax).cross(fw).normalize();
        if (w > 0.02f && rw > 0.01f) {
            float s = rw * 16 / 7f; // the water model is 14 pixels across
            // small slow ripples running over the surface
            float rip = 1 + 0.018f * (float) Math.sin(time * 0.13);
            ps.pushPose();
            ps.translate(wc.x, wc.y, wc.z);
            ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(bx, ax, fw)));
            ps.mulPose(com.mojang.math.Axis.YP.rotation((float) a.spin));
            // a deeper, greener heart seen through the surface, then the surface itself, both water as the world has it
            ps.pushPose();
            ps.scale(s * 0.72f, s * 0.72f, s * 0.72f);
            ps.translate(-0.5, -0.5, -0.5);
            water(BALL, ps, buffers, light, deep(a.tint), 0.45f);
            ps.popPose();
            ps.scale(s * rip, s / rip, s * rip);
            ps.translate(-0.5, -0.5, -0.5);
            water(BALL, ps, buffers, light, a.tint, 0.74f);
            ps.popPose();
            // a few soft glints of light drifting slowly over the near, upper side
            for (int g = 0; g < 3; g++) {
                double gth = time * 0.035 + g * 2.1;
                float gh2 = 0.35f + 0.25f * (float) Math.sin(time * 0.05 + g * 1.7);
                float ring = Mth.sqrt(1 - gh2 * gh2) * rw * 1.02f;
                Vector3f gp = new Vector3f(wc).add(new Vector3f(bx).mul((float) Math.cos(gth) * ring))
                        .add(new Vector3f(fw).mul((float) Math.sin(gth) * ring)).add(new Vector3f(ax).mul(gh2 * rw));
                float gs = d * 0.05f * (0.6f + 0.4f * (float) Math.sin(time * 0.07 + g));
                drop(ps, buffers, light, gp, ax, bx, fw, gth, gs, 0xF2FBFF, 0.55f);
            }
            // the whirl on its surface: two bands of water winding round it, which slow and fade as it settles
            float swirl = (float) Mth.clamp(Math.abs(a.spinV) / 0.08, 0, 1);
            if (swirl > 0.05f) {
                for (int band = 0; band < 2; band++) {
                    for (int j = 0; j < 16; j++) {
                        float hgt = -0.75f + j * 1.5f / 15;
                        double th = a.spin * 1.6 + band * Math.PI + hgt * 2.4;
                        float ring = Mth.sqrt(Math.max(0, 1 - hgt * hgt)) * rw * 1.01f;
                        Vector3f dp = new Vector3f(wc).add(new Vector3f(bx).mul((float) Math.cos(th) * ring))
                                .add(new Vector3f(fw).mul((float) Math.sin(th) * ring)).add(new Vector3f(ax).mul(hgt * rw));
                        drop(ps, buffers, light, dp, ax, bx, fw, th, d * 0.4f * swirl * Mth.sqrt(Math.max(0.2f, 1 - hgt * hgt)), a.tint, 0.7f);
                    }
                }
            }
        }
        // the water is born on the seals: a thin thread at each one's heart that unrolls outward as a coil, ring after
        // ring, each ring a little further off the face, so the two coils rise toward each other like springs until they
        // meet in the middle and merge into the mass between them
        if (a.using && a.fill > 0.001 && a.fill < 1) {
            float f = (float) a.fill;
            float unroll = (float) smooth(f / 0.75);
            float fade = 1 - (float) smooth((f - 0.8) / 0.2);
            float merge = (float) smooth((f - 0.55) / 0.35);
            float turns = 3, rMax = 0.56f * d;
            double full = turns * Math.PI * 2, phiMax = unroll * full;
            float thick = d * (0.05f + 0.025f * f) * fade;
            for (int face = 0; face < 2; face++) {
                float sgn = face == 0 ? 1 : -1; // the lower coil rises up the axis, the upper one down it
                Vector3f base = new Vector3f(c).add(new Vector3f(ax).mul(-sgn * (gh + d * 0.5f / 14)));
                double rot = a.spin * 0.5 * sgn + face * Math.PI;
                double step;
                for (double phi = 0; phi < phiMax; phi += step) {
                    float t = (float) (phi / full);
                    float r = rMax * (0.04f + 0.96f * t);
                    step = Math.max(0.1, d * 0.04 / r);
                    double th = phi * sgn + rot;
                    // the newest ring, at the outer end, is still thin
                    float lead = (float) Mth.clamp((phiMax - phi) / 2.0, 0.3, 1);
                    float off = (gh + d * 0.5f / 14) * 0.96f * t;
                    float hgt = thick * lead + merge * gh * 0.35f;
                    Vector3f at = new Vector3f(base).add(new Vector3f(bx).mul((float) Math.cos(th) * r))
                            .add(new Vector3f(fw).mul((float) Math.sin(th) * r)).add(new Vector3f(ax).mul(sgn * off));
                    float wd = thick * lead;
                    ribbon(ps, buffers, light, at, ax, bx, fw, th, Math.max(wd * 1.8f, d * 0.045f), hgt, wd, a.tint);
                }
            }
        }
        return lip;
    }

    /** A piece of the water coil: a block of water {@code len} along its path, {@code hgt} up the axis, {@code wid} across. */
    private static void ribbon(PoseStack ps, MultiBufferSource buffers, int light, Vector3f at, Vector3f ax, Vector3f bx, Vector3f fw,
                               double th, float len, float hgt, float wid, int tint) {
        if (wid < 1e-4f) return;
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(bx, ax, fw)));
        ps.mulPose(com.mojang.math.Axis.YP.rotation((float) (-th - Math.PI / 2)));
        ps.scale(len * 8, hgt * 8, wid * 8); // the droplet model is 2 pixels
        ps.translate(-0.5, -0.5, -0.5);
        water(DROP, ps, buffers, light, tint, 0.75f);
        ps.popPose();
    }

    /** One droplet at {@code at} (the model is 2 pixels: {@code size} 8 makes it a block), drawn out along its path round the axis. */
    private static void drop(PoseStack ps, MultiBufferSource buffers, int light, Vector3f at, Vector3f ax, Vector3f bx,
                             Vector3f fw, double th, float size, int rgb, float alpha) {
        if (size < 1e-3f) return;
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(bx, ax, fw)));
        ps.mulPose(com.mojang.math.Axis.YP.rotation((float) (-th - Math.PI / 2)));
        ps.scale(size * 2.6f, size, size);
        ps.translate(-0.5, -0.5, -0.5);
        water(DROP, ps, buffers, light, rgb, alpha);
        ps.popPose();
    }

    /** Draws a water model as the world draws water: its animated texture in the given colour, see-through. */
    static void water(ModelResourceLocation id, PoseStack ps, MultiBufferSource buffers, int light, int rgb, float alpha) {
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(id);
        var vc = buffers.getBuffer(Sheets.translucentItemSheet());
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        var rand = net.minecraft.util.RandomSource.create(42);
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            rand.setSeed(42);
            for (var q : m.getQuads(null, dir, rand)) vc.putBulkData(ps.last(), q, r, g, b, alpha, light, OverlayTexture.NO_OVERLAY);
        }
        rand.setSeed(42);
        for (var q : m.getQuads(null, null, rand)) vc.putBulkData(ps.last(), q, r, g, b, alpha, light, OverlayTexture.NO_OVERLAY);
    }

    /** The colour of deeper water: darker and a touch greener. */
    static int deep(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return ((int) (r * 0.45f) << 16) | ((int) Math.min(255, g * 0.75f + 18) << 8) | (int) (b * 0.7f);
    }

    static void model(ModelResourceLocation id, ItemStack stack, PoseStack ps, MultiBufferSource buffers, int light, boolean water) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel m = mc.getModelManager().getModel(id);
        var vc = ItemRenderer.getFoilBufferDirect(buffers, water ? Sheets.translucentItemSheet() : Sheets.cutoutBlockSheet(), true,
                !water && stack.hasFoil());
        mc.getItemRenderer().renderModelLists(m, stack, light, OverlayTexture.NO_OVERLAY, ps, vc);
    }

    /** Notes where the lower saucer's lip is in the world, for the stream poured from it. */
    static void ballAt(Anim a, double x, double y, double z) {
        a.bx = x;
        a.by = y;
        a.bz = z;
    }

    /** Whether a player's hand item is left out of the usual drawing: the saucers are drawn by {@link VaporLayer}. */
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
