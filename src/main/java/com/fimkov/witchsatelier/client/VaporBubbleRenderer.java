package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * The Vapor Bubble in a hand: two trays, shut. Held open (hold use) they part on a spring, with a little press first;
 * water gathers from the middle of the lower tray outwards and rises until it is full; then it is poured with a tip
 * forward and the trays shut again with a small bounce.
 *
 * <p>Each look is three models: the lower tray (or left dish), the lid (or right dish) and the water, under
 * {@code item/gadget/vapor_v<n>_*}. Looks 1 and 2 open on a hinge at the back; look 3's dishes are pulled apart
 * sideways and the water gathers between them as a bead.
 */
public final class VaporBubbleRenderer extends BlockEntityWithoutLevelRenderer {
    /** Which look the bubble is drawn in (1..3). */
    public static int look = 1;
    static final int LOOKS = 3;

    private static final ModelResourceLocation[][] PARTS = new ModelResourceLocation[LOOKS][3];

    static {
        String[] part = {"base", "lid", "water"};
        for (int i = 0; i < LOOKS; i++)
            for (int k = 0; k < 3; k++)
                PARTS[i][k] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID,
                        "item/gadget/vapor_v" + (i + 1) + "_" + part[k]));
    }

    static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (ModelResourceLocation[] l : PARTS) for (ModelResourceLocation m : l) e.register(m);
    }

    /** How far open the lid of looks 1 and 2 swings, and how far apart look 3's dishes go (pixels each). */
    private static final float LID_DEGREES = 112, PART = 3.2f;

    /** One hand's bubble: how open, how full, how far tipped to pour, and when it was last moved on. */
    private static final class Anim {
        double open, openV, tilt, tiltV, fill, pour, last = Double.NaN;
        boolean using;
    }

    private static final Map<Long, Anim> ANIMS = new HashMap<>();

    public VaporBubbleRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        Anim a = anim(stack, time, pt);
        double open = a == null ? 0 : a.open, fill = a == null ? 0 : a.fill, tilt = a == null ? 0 : a.tilt;
        int i = Math.max(1, Math.min(LOOKS, look)) - 1;

        ps.pushPose();
        ps.translate(0.5, 0.5, 0.5);
        if (ctx.firstPerson()) {
            // held up a little towards the eye while open
            ps.translate(0, 0.05 * Math.max(0, open), 0.03 * Math.max(0, open));
            ps.mulPose(Axis.XP.rotationDegrees((float) (10 * Math.max(0, open))));
        }
        // tipped away to pour
        ps.mulPose(Axis.XP.rotationDegrees((float) (-48 * tilt)));
        ps.translate(-0.5, -0.5, -0.5);

        if (i < 2) {
            part(PARTS[i][0], stack, ps, buffers, light, overlay, false);
            ps.pushPose();
            ps.translate(0, 2.5 / 16, 2.45 / 16);
            ps.mulPose(Axis.XP.rotationDegrees((float) (-LID_DEGREES * open)));
            ps.translate(0, -2.5 / 16, -2.45 / 16);
            part(PARTS[i][1], stack, ps, buffers, light, overlay, false);
            ps.popPose();
            if (fill > 0.01) {
                // the water spreads from the middle of the tray, then rises to its brim
                float spread = (float) smooth(Math.min(1, fill / 0.55)), rise = (float) (0.12 + 0.88 * smooth(fill));
                ps.pushPose();
                ps.translate(0.5, 1.5 / 16, 0.5);
                ps.scale(Math.max(0.05f, spread), rise, Math.max(0.05f, spread));
                ps.translate(-0.5, -1.5 / 16, -0.5);
                part(PARTS[i][2], stack, ps, buffers, light, overlay, true);
                ps.popPose();
            }
        } else {
            float d = (float) (PART * open / 16);
            ps.pushPose();
            ps.translate(-d, 0, 0);
            part(PARTS[i][0], stack, ps, buffers, light, overlay, false);
            ps.popPose();
            ps.pushPose();
            ps.translate(d, 0, 0);
            part(PARTS[i][1], stack, ps, buffers, light, overlay, false);
            ps.popPose();
            if (fill > 0.01) {
                float k = (float) smooth(fill);
                ps.pushPose();
                ps.translate(0.5, 0.5, 0.5);
                ps.scale(k * Math.max(0.2f, (float) Math.min(1, open)), k, k);
                ps.translate(-0.5, -0.5, -0.5);
                part(PARTS[i][2], stack, ps, buffers, light, overlay, true);
                ps.popPose();
            }
        }
        ps.popPose();
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private static void part(ModelResourceLocation id, ItemStack stack, PoseStack ps, MultiBufferSource buffers, int light, int overlay,
                             boolean water) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel m = mc.getModelManager().getModel(id);
        var vc = ItemRenderer.getFoilBufferDirect(buffers, water ? Sheets.translucentItemSheet() : Sheets.cutoutBlockSheet(), true,
                !water && stack.hasFoil());
        mc.getItemRenderer().renderModelLists(m, stack, light, overlay, ps, vc);
    }

    /** The animation of the hand that holds this stack, moved on to {@code time}; null when no one holds it. */
    private static Anim anim(ItemStack stack, double time, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        LivingEntity who = null;
        InteractionHand hand = null;
        for (Player p : mc.level.players()) {
            if (p.getMainHandItem() == stack) { who = p; hand = InteractionHand.MAIN_HAND; break; }
            if (p.getOffhandItem() == stack) { who = p; hand = InteractionHand.OFF_HAND; break; }
        }
        if (who == null) return null;
        long key = (long) who.getId() * 2 + hand.ordinal();
        Anim a = ANIMS.computeIfAbsent(key, k -> new Anim());
        if (ANIMS.size() > 64) ANIMS.keySet().removeIf(k -> k != key && mc.level.getEntity((int) (k / 2)) == null);
        if (Double.isNaN(a.last)) a.last = time;
        double dt = Math.max(0, Math.min(4, time - a.last));
        a.last = time;
        if (dt == 0) return a;

        boolean using = who.isUsingItem() && who.getUsedItemHand() == hand;
        double used = using ? who.getTicksUsingItem() + pt : 0;
        if (a.using && !using && a.fill > 0.85) a.pour = 12;
        a.using = using;
        double openTo, tiltTo = 0;
        if (using) {
            // a little press shut first, then they part
            openTo = used < 2.5 ? -0.05 : 1;
            a.fill = Math.max(a.fill, smooth((used - 4) / (VaporBubbleItem.FILL_TICKS - 5)));
        } else if (a.pour > 0) {
            a.pour -= dt;
            openTo = 1;
            tiltTo = 1;
            if (a.tilt > 0.6) a.fill = Math.max(0, a.fill - dt / 7);
        } else {
            openTo = 0;
            a.fill = Math.max(0, a.fill - dt / 4);
        }
        for (double left = dt; left > 1e-6; left -= 0.25) {
            double h = Math.min(0.25, left);
            boolean shutting = openTo <= 0;
            double k = shutting ? 0.32 : 0.45, d = shutting ? 0.38 : 0.62;
            a.openV += (k * (openTo - a.open) - d * a.openV) * h;
            a.open += a.openV * h;
            if (shutting && openTo == 0 && a.open < 0) {
                a.open = 0;
                a.openV = Math.abs(a.openV) < 0.02 ? 0 : -a.openV * 0.3;
            }
            if (a.open < -0.06) { a.open = -0.06; a.openV = 0; }
            a.tiltV += (0.28 * (tiltTo - a.tilt) - 0.62 * a.tiltV) * h;
            a.tilt += a.tiltV * h;
        }
        return a;
    }
}
