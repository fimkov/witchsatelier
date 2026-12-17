package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.client.model.Model;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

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

    public static IClientItemExtensions cloakExtension() {
        return new IClientItemExtensions() {
            private HumanoidModel<?> cloak;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack,
                    EquipmentSlot slot, HumanoidModel<?> original) {
                if (cloak == null) cloak = WitchModels.bake(CLOAK);
                return cloak;
            }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack,
                    EquipmentSlot slot, Model model,
                    float limbSwing, float amount, float partialTick, float age, float yaw, float pitch) {
                if (model instanceof HumanoidModel<?> humanoid) moveCloak(humanoid, entity, limbSwing, amount, partialTick, age);
            }
        };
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
        // Seated, the cloak pools round him like a skirt: each column drapes down over the hips, splayed a little
        // over the crossed legs, until it meets the ground; from there the rest of it lies flat on the ground, out
        // from him, gathered into a short band so the hem lies a hand's breadth out and no panel juts out rigid.
        float b = m.body.xRot, cb = Mth.cos(b), sb = Mth.sin(b);
        // the ground, a little above so the lying panels' thickness stays out of it
        float ground = 24 - 0.6f;
        for (int c = 0; c < gr.cols().length; c++) {
            MantleModels.Col cl = gr.cols()[c];
            boolean side = Math.abs(cl.theta()) > 1;
            // the trunk stands at his right (-x): the cloth on that side keeps in close to him, clear of it
            boolean trunkSide = side && cl.x() < 0;
            double pool = trunkSide ? POOL_TRUNK : side ? POOL_SIDE : POOL;
            double splay = trunkSide ? SPLAY * 0.6 : SPLAY;
            double px = cl.x(), py = gr.hingeY(), pz = cl.z();
            int rows = cl.widths().length;
            int lieFrom = rows; // the first row lying flat on the ground
            for (int r = 0; r < rows; r++) {
                ModelPart p = m.body.getChild(MantleModels.panel(0, c, r));
                double stream = 0.04 + 0.02 * r - b;
                double theta = cl.theta();
                // a few panels sit a touch higher or lower, so the spread cloth is not one flat sheet
                double crumple = 0.04 * Mth.sin(c * 2.1f + r * 1.3f);
                // the hang widens row by row, like a skirt: close along the arms and hips, flaring toward the hem
                // at the sides it first falls in over the arm, close to the hips, and only then flares
                double u = r / (double) Math.max(1, rows - 1);
                double hang = cl.flare() + 0.03 * r + splay * seat * (side ? -0.9 + 1.9 * u : 0.15 + 1.1 * u);
                double natural = gr.lengths()[r];
                double hStart = m.body.y + py * cb - pz * sb;
                double flare, len;
                if (r < lieFrom) {
                    flare = hang + crumple;
                    rotation(R, stream, theta, flare);
                    double dy = R[4] * cb - R[7] * sb; // how fast the panel goes down, per pixel of it
                    double hEnd = hStart + dy * natural;
                    if (hEnd > ground && dy > 1e-3) {
                        // it meets the ground partway: it ends there, and the rows after it lie on the ground
                        len = Mth.clamp((ground - hStart) / dy, 0.2, natural);
                        lieFrom = r + 1;
                    } else len = natural;
                    p.yScale = (float) (len / natural);
                    // and widens with it, closing the gaps between the columns round him
                    p.xScale = 1 + (side ? 0.5f : 0.3f) * seat * r / Math.max(1, rows - 1);
                } else {
                    // lying flat: turned out until it runs level along the ground; at the open side the hem curls
                    // a little forward round the crossed legs, as a skirt settles
                    theta = cl.theta() + (side && !trunkSide ? Math.signum(cl.theta()) * WRAP * seat : 0);
                    double lo = hang, hi = hang + 2.8;
                    for (int i = 0; i < 14; i++) {
                        double mid = (lo + hi) / 2;
                        rotation(R, stream, theta, mid);
                        if (R[4] * cb - R[7] * sb > 0) lo = mid; else hi = mid;
                    }
                    flare = (lo + hi) / 2 + crumple * 0.3;
                    double rest = 0;
                    for (int q = lieFrom; q < rows; q++) rest += gr.lengths()[q];
                    double k = Math.min(1, pool / rest);
                    len = natural * k;
                    p.yScale = (float) k;
                    // lying, it spreads sideways too, closing the gaps between the columns round him
                    p.xScale = 1 + 0.4f * seat;
                    // and the start of it sits on the ground, whatever was cut short above
                    double drop = ground - hStart;
                    if (drop > 0) {
                        py += drop * cb;
                        pz -= drop * sb;
                    }
                }
                rotation(R, stream, theta, flare);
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
    /** How far the seated cloak lies out on the ground behind him, and at his sides (short of the trunk), in pixels. */
    private static final float POOL = 4.5f, POOL_SIDE = 3f, POOL_TRUNK = 1.5f;
    /** How far the seated cloak splays out over the hips and crossed legs. */
    private static final float SPLAY = 0.22f;
    /** How far the hem lying at his open side curls forward. */
    private static final float WRAP = 0.55f;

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
