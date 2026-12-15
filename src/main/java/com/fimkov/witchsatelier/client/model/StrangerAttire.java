package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stranger's attire, Iguin as in the anime's first episode: a cloth cloak under a feather ruff moved by
 * {@link MantleCloth}, and the tall cone with the lidless eye, its rods and its ribbon moved by {@link HatSway}, both
 * from {@link StrangerData}.
 */
public final class StrangerAttire {
    private StrangerAttire() {}

    public static final ModelLayerLocation CLOAK = loc("stranger_cloak");
    public static final ModelLayerLocation HAT = loc("stranger_hat");
    public static final ModelLayerLocation STALL = loc("stranger_stall");

    private static ModelLayerLocation loc(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name), "main");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(CLOAK, () -> MantleModels.build(StrangerData.CLOAK));
        e.registerLayerDefinition(HAT, StrangerData::hat);
        e.registerLayerDefinition(STALL, StrangerStallData::stall);
    }

    /**
     * Moves the cloak. Seated ({@code seat} above 0) it is laid out instead of swung: every column hangs from its
     * hinge as at rest, and where it would pass into the ground it bends out and lies spread on it, so the cloak
     * settles round the seated figure like a skirt, as in the festival panel.
     */
    public static void moveCloak(HumanoidModel<?> m, LivingEntity e, float limbSwing, float amount, float partialTick, float age, float seat) {
        MantleCloth.apply(m, StrangerData.CLOAK, e, limbSwing, amount, partialTick, age);
        MantleModels.Group gr = StrangerData.CLOAK.groups()[0];
        for (int c = 0; c < gr.cols().length; c++)
            for (int r = 0; r < gr.cols()[c].widths().length; r++) {
                ModelPart p = m.body.getChild(MantleModels.panel(0, c, r));
                p.xScale = 1;
                p.yScale = 1;
            }
        if (seat <= 0.001f) return;
        float b = m.body.xRot, cb = Mth.cos(b), sb = Mth.sin(b);
        // the ground, a little above so the lying panels' thickness stays out of it
        float ground = 24 - 0.6f;
        // seated the cloth pools: what would lie further out than a hand's breadth is gathered up under it, so the
        // panels are drawn shorter, just long enough to reach the ground and lie a little way out on it
        float total = 0;
        for (float l : gr.lengths()) total += l;
        float hang = ground - (m.body.y + gr.hingeY() * cb);
        float k = Mth.lerp(seat, 1, Mth.clamp((hang + POOL) / total, 0.45f, 1));
        for (int c = 0; c < gr.cols().length; c++) {
            MantleModels.Col cl = gr.cols()[c];
            double px = cl.x(), py = gr.hingeY(), pz = cl.z();
            double lift = 0;
            for (int r = 0; r < cl.widths().length; r++) {
                ModelPart p = m.body.getChild(MantleModels.panel(0, c, r));
                double stream = 0.04 + 0.02 * r - b;
                // a few panels sit a touch higher or lower, so the spread cloth is not one flat sheet
                double crumple = 0.05 * Mth.sin(c * 2.1f + r * 1.3f);
                double flare = cl.flare() + 0.03 * r + crumple + lift;
                float len = gr.lengths()[r] * k;
                p.yScale = k;
                double hStart = m.body.y + py * cb - pz * sb;
                double target = Math.max(ground, hStart);
                if (endHeight(m.body.y, cb, sb, px, py, pz, stream, cl.theta(), flare, len) > target) {
                    double lo = 0, hi = 2.2;
                    for (int i = 0; i < 12; i++) {
                        double mid = (lo + hi) / 2;
                        if (endHeight(m.body.y, cb, sb, px, py, pz, stream, cl.theta(), flare + mid, len) > target) lo = mid; else hi = mid;
                    }
                    lift += hi * seat;
                    flare += hi * seat;
                    // lying, it spreads sideways a little too, closing the gaps between the columns
                    p.xScale = 1 + 0.35f * seat * (float) Math.min(1, hi / 1.2);
                }
                rotation(R, stream, cl.theta(), flare);
                p.x = (float) px; p.y = (float) py; p.z = (float) pz;
                euler(R, p);
                px += R[1] * len; py += R[4] * len; pz += R[7] * len;
            }
        }
    }

    public static void moveCloak(HumanoidModel<?> m, LivingEntity e, float limbSwing, float amount, float partialTick, float age) {
        moveCloak(m, e, limbSwing, amount, partialTick, age, 0);
    }

    private static final double[] R = new double[9];
    /** How far the seated cloak lies out on the ground, in pixels. */
    private static final float POOL = 4.5f;

    private static double endHeight(float bodyY, float cb, float sb, double px, double py, double pz, double stream, double theta,
                                    double flare, float len) {
        rotation(R, stream, theta, flare);
        double ey = py + R[4] * len, ez = pz + R[7] * len;
        return bodyY + ey * cb - ez * sb;
    }

    /** out = Rx(stream) Ry(theta) Rx(flare), row-major, as {@link MantleCloth} lays a panel without roll. */
    private static void rotation(double[] out, double stream, double theta, double flare) {
        double cs = Math.cos(stream), ss = Math.sin(stream), ct = Math.cos(theta), st = Math.sin(theta), cf = Math.cos(flare), sf = Math.sin(flare);
        double b00 = ct, b01 = st * sf, b02 = st * cf;
        double b10 = 0, b11 = cf, b12 = -sf;
        double b20 = -st, b21 = ct * sf, b22 = ct * cf;
        out[0] = b00; out[1] = b01; out[2] = b02;
        out[3] = cs * b10 - ss * b20; out[4] = cs * b11 - ss * b21; out[5] = cs * b12 - ss * b22;
        out[6] = ss * b10 + cs * b20; out[7] = ss * b11 + cs * b21; out[8] = ss * b12 + cs * b22;
    }

    /** A part's angles for the rotation m = Rz Ry Rx, the order a ModelPart turns in. */
    private static void euler(double[] m, ModelPart p) {
        double sy = -m[6];
        if (sy > 0.99999) {
            p.yRot = Mth.HALF_PI; p.zRot = 0; p.xRot = (float) Math.atan2(m[1], m[4]);
        } else if (sy < -0.99999) {
            p.yRot = -Mth.HALF_PI; p.zRot = 0; p.xRot = (float) Math.atan2(-m[1], m[4]);
        } else {
            p.yRot = (float) Math.asin(sy);
            p.xRot = (float) Math.atan2(m[7], m[8]);
            p.zRot = (float) Math.atan2(m[3], m[0]);
        }
    }
}
