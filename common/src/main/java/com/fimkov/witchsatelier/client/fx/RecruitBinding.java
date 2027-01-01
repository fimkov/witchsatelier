package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.entity.Recruitment;
import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.fimkov.witchsatelier.client.fx.RecruitScene.seg;
import static com.fimkov.witchsatelier.client.fx.RecruitScene.smoother;
import static com.fimkov.witchsatelier.client.fx.RecruitScene.spring;

/**
 * The yes, as a staged scene on her client: the two of them rise slowly off the ground into an ink sky of drifting motes
 * and slow-turning rings of forbidden signs, facing each other, her limbs gone slack. An unseen hand lifts her hat off; it
 * turns over in the air and comes apart into ribbons of ink that stream into his open palm. He draws a ring of light over
 * her head with his pen, the ribbons gather into it, and out of it the Brimhat's Hat takes shape piece by piece: the brim
 * unrolls, the crown rises and bends over into its hook, the band lights up. It settles onto her head with its weight and a
 * small bounce, and the brim snaps down with a click and a ripple of red light. He sends her the page and the bottle; they
 * float to her hands; the two of them drift back down.
 * <p>
 * All of it is drawn here, over the dark: the server keeps both of them standing where they were (the others see them on
 * the ground), and the real hats change on its own clock, under this. Times in seconds of the stage, matched to
 * {@link Recruitment}'s ticks.
 */
final class RecruitBinding {
    private RecruitBinding() {}

    /** For the harness: the camera at her eyes instead of the orbit. */
    static boolean eyes;

    static final float RISE_END = 2.4f, LIFT_OFF = 1.4f, DISSOLVE = 2.6f, DRAW = 3.5f, GATHER = 4.6f, FORM = 5.4f,
            DROP = 7.0f, LAND = 7.3f, SNAP = Recruitment.HAT_ON / 20f, GIFT_OUT = 7.95f, GIFT_IN = Recruitment.GIFT / 20f,
            DESCEND = 10.0f, DOWN = 11.7f;
    /** How high they rise (her; he rises a little more, to loom). */
    static final double LIFT = 2.3;
    /** Where the neck sits on a player, above the feet; the size of a player's model. */
    private static final double NECK = 1.501 * 0.9375;
    private static final float PLAYER = 0.9375f;
    private static final double RING_ABOVE = 1.3, RING_R = 0.62;

    private static ItemStack oldHat = ItemStack.EMPTY;
    private static final Map<ModelLayerLocation, ModelPart> HEADS = new HashMap<>();

    static void begin(ItemStack hat) {
        oldHat = hat.copy();
    }

    static ItemStack oldHat() {
        return oldHat;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // where everything is

    /** How far up off the ground, 0 to 1: a small dip first, then up slowly, a slow bob, and back down at the end. */
    static float air(float s) {
        float up = smoother(seg(s, 0.3f, RISE_END));
        float down = smoother(seg(s, DESCEND, DOWN));
        return up * (1 - down);
    }

    static double lift(float s, boolean him) {
        float t = s - (him ? 0 : 0.15f);
        double dip = -0.07 * Mth.sin(Mth.PI * seg(t, 0, 0.45f));
        double bob = 0.05 * Mth.sin(t * 1.5f + (him ? 1.2f : 0)) * air(t);
        return dip + (LIFT + (him ? 0.3 : 0)) * air(t) + bob;
    }

    private static Vec3 forward(Vec3 her, Vec3 him) {
        Vec3 f = him.subtract(her).multiply(1, 0, 1);
        return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    /** Her right (looking at him): her forward turned a quarter clockwise seen from above. */
    private static Vec3 right(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    private static Vec3 ringCentre(Vec3 herL) {
        return herL.add(0, NECK + RING_ABOVE, 0);
    }

    /** The tip of his pen and his open palm, roughly where his posed hands are. */
    private static Vec3 pen(Vec3 himL, Vec3 toHer) {
        return himL.add(0, 1.95, 0).add(toHer.scale(0.55)).add(right(toHer).scale(0.32));
    }

    private static Vec3 palm(Vec3 himL, Vec3 toHer) {
        return himL.add(0, 1.2, 0).add(toHer.scale(0.6)).subtract(right(toHer).scale(0.38));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the camera

    /** The camera and where it looks: a slow orbit round the two of them, craning up for the ring and the hat. */
    static Vec3[] camera(float s, Vec3 her, Vec3 him) {
        Vec3 f = forward(her, him), r = right(f);
        Vec3 herL = her.add(0, lift(s, false), 0), himL = him.add(0, lift(s, true), 0);
        if (eyes) {
            Vec3 eye = herL.add(0, NECK + 0.22, 0);
            float up = smoother(seg(s, DRAW - 0.2f, DRAW + 0.6f)) * (1 - smoother(seg(s, GATHER, GATHER + 0.9f)));
            // from her eyes the hat forms right over her, out of sight: she watches his pen draw instead
            Vec3 at = himL.add(0, 1.4, 0).lerp(pen(himL, f.scale(-1)).add(0, 0.35, 0), up);
            return new Vec3[] {eye, at};
        }
        Vec3 c = her.lerp(him, 0.45).add(0, lift(s, false) + 1.3, 0);
        float a = Mth.lerp(smoother(seg(s, 0.4f, 11.5f)), 38, 118) * Mth.DEG_TO_RAD;
        float crane = smoother(seg(s, 2.9f, 4.2f)) * (1 - smoother(seg(s, GIFT_OUT - 0.4f, GIFT_IN)));
        double radius = 4.6 - 0.9 * crane;
        double h = 0.35 + 1.45 * crane;
        Vec3 dir = f.scale(-Math.cos(a)).add(r.scale(Math.sin(a)));
        Vec3 cam = c.add(dir.scale(radius)).add(0, h, 0);
        // during the hat it looks at her head and the ring over it; otherwise between them
        float onHat = smoother(seg(s, DRAW - 0.5f, DRAW + 0.8f)) * (1 - smoother(seg(s, SNAP + 0.3f, GIFT_OUT + 0.4f)));
        Vec3 at = c.lerp(herL.add(0, NECK + 0.7, 0), onHat * 0.8);
        return new Vec3[] {cam, at};
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the poses

    private static float now() {
        return (float) RecruitScene.now();
    }

    private static int herId, himId;
    private static float poseS;

    /** Her limbs slack in the air, reaching for the gift; his pen arm drawing, his other hand open for the ink, both held out to give. */
    private static void pose(LivingEntity e, HumanoidModel<?> m) {
        float s = poseS, t = now(), w = air(s);
        if (e.getId() == herId) {
            set(m.rightArm, w, 0.15f + 0.05f * Mth.sin(t * 0.9f), 0, 0.22f + 0.04f * Mth.sin(t * 0.7f));
            set(m.leftArm, w, 0.12f + 0.05f * Mth.sin(t * 0.9f + 1), 0, -0.22f - 0.04f * Mth.sin(t * 0.7f + 2));
            set(m.rightLeg, w, 0.14f + 0.06f * Mth.sin(t * 0.8f), 0, 0.04f);
            set(m.leftLeg, w, -0.04f + 0.06f * Mth.sin(t * 0.8f + 1.5f), 0, -0.04f);
            float take = smoother(seg(s, GIFT_OUT + 0.5f, GIFT_IN - 0.2f)) * (1 - smoother(seg(s, GIFT_IN + 0.3f, DESCEND)));
            set(m.rightArm, take, -0.85f, -0.15f, 0.08f);
            set(m.leftArm, take, -0.85f, 0.15f, -0.08f);
            // her head stays level: her hat sits on it
            m.head.xRot = Mth.lerp(w, m.head.xRot, 0);
            m.head.yRot = Mth.lerp(w, m.head.yRot, 0);
            m.hat.copyFrom(m.head);
        } else if (e.getId() == himId) {
            float palm = smoother(seg(s, DISSOLVE - 0.4f, DISSOLVE + 0.2f)) * (1 - smoother(seg(s, GATHER + 0.6f, FORM + 0.4f)));
            set(m.leftArm, palm, -1.25f, 0.25f, -0.12f);
            float draw = smoother(seg(s, DRAW - 0.4f, DRAW)) * (1 - smoother(seg(s, GATHER + 0.2f, GATHER + 0.8f)));
            float sweep = Mth.TWO_PI * smoother(seg(s, DRAW, GATHER));
            set(m.rightArm, draw, -2.05f + 0.2f * Mth.sin(sweep), -0.2f + 0.22f * Mth.cos(sweep), 0.05f);
            float give = smoother(seg(s, GIFT_OUT - 0.4f, GIFT_OUT)) * (1 - smoother(seg(s, GIFT_OUT + 0.6f, GIFT_IN)));
            set(m.rightArm, give, -1.1f, 0.1f, 0);
            set(m.leftArm, give, -1.1f, -0.1f, 0);
            m.head.xRot = Mth.lerp(draw, m.head.xRot, -0.35f);
            m.hat.copyFrom(m.head);
        }
    }

    private static void set(ModelPart p, float w, float x, float y, float z) {
        if (w <= 0) return;
        p.xRot = Mth.lerp(w, p.xRot, x);
        p.yRot = Mth.lerp(w, p.yRot, y);
        p.zRot = Mth.lerp(w, p.zRot, z);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // drawing

    static void render(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, Entity herE, Entity himE,
                       float s, float partial, ResourceLocation white) {
        Vec3 her = herE.getPosition(partial);
        Vec3 him = himE == null ? her.add(0, 0, 2.4) : himE.getPosition(partial);
        Vec3 f = forward(her, him);
        Vec3 herL = her.add(0, lift(s, false), 0), himL = him.add(0, lift(s, true), 0);
        float yaw = (float) Math.toDegrees(Math.atan2(-f.x, f.z));

        RenderType ink = RenderType.entityTranslucentEmissive(white);
        sky(buffers.getBuffer(ink), ps.last(), cam, her.lerp(him, 0.5).add(0, lift(s, false) + 1.2, 0), s);
        buffers.endBatch(ink);

        // the figures, posed, lifted; her own head bare: the hats are drawn here
        herId = herE.getId();
        himId = himE == null ? 0 : himE.getId();
        poseS = s;
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = RecruitBinding::pose;
        try {
            if (himE != null) RecruitScene.figure(mc, himE, himL, cam, 1, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            if (eyes) {
                // from her own eyes: not her body from inside her head
            } else if (herE instanceof net.minecraft.world.entity.player.Player p) {
                // her head and hands bare for the scene: the hats are drawn here, and her old hat may be in her hand by now
                var inv = p.getInventory();
                int sel = inv.selected;
                ItemStack head = inv.armor.get(EquipmentSlot.HEAD.getIndex()), main = inv.items.get(sel), off = inv.offhand.get(0);
                inv.armor.set(EquipmentSlot.HEAD.getIndex(), ItemStack.EMPTY);
                inv.items.set(sel, ItemStack.EMPTY);
                inv.offhand.set(0, ItemStack.EMPTY);
                try {
                    RecruitScene.figure(mc, herE, herL, cam, 1, partial, ps, buffers, LightTexture.FULL_BRIGHT);
                } finally {
                    inv.armor.set(EquipmentSlot.HEAD.getIndex(), head);
                    inv.items.set(sel, main);
                    inv.offhand.set(0, off);
                }
            } else RecruitScene.figure(mc, herE, herL, cam, 1, partial, ps, buffers, LightTexture.FULL_BRIGHT);
        } finally {
            PoseOverride.hook = before;
        }

        Vec3 neck = herL.add(0, NECK, 0);
        oldHatGoing(mc, ps, buffers, cam, neck, yaw, s);
        newHat(ps, buffers, cam, neck, yaw, s, himE instanceof com.fimkov.witchsatelier.entity.BrimhatEntity b ? b.look() : 2);

        VertexConsumer vc = buffers.getBuffer(ink);
        PoseStack.Pose pose = ps.last();
        streams(vc, pose, cam, neck, himL, f, s);
        ring(vc, pose, cam, herL, himL, f, s);
        band(vc, pose, cam, neck, s);
        ripple(vc, pose, cam, neck, s);
        buffers.endBatch(ink);
        gift(mc, ps, buffers, cam, herL, himL, f, s);
    }

    // the sky ------------------------------------------------------------------------------------------------------

    /** Ink motes drifting slowly up and round, and two wide rings of forbidden signs turning slowly about the two of them. */
    static float sky(float s) {
        return smoother(seg(s, 0.2f, 1.8f)) * (1 - smoother(seg(s, DESCEND + 0.4f, DOWN + 0.2f)));
    }

    private static void sky(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 c, float s) {
        float sky = sky(s);
        if (sky <= 0.01f) return;
        float t = now();
        for (int i = 0; i < 150; i++) {
            float h1 = hash(i * 3 + 1), h2 = hash(i * 3 + 2), h3 = hash(i * 3 + 3);
            float a = h1 * Mth.TWO_PI + t * (0.02f + 0.03f * h3);
            float r = 2.6f + 6.5f * h2;
            float y = ((h3 * 8 + t * (0.12f + 0.1f * h1)) % 8f) - 3;
            Vec3 p = c.add(Mth.cos(a) * r, y, Mth.sin(a) * r);
            float twinkle = 0.55f + 0.45f * Mth.sin(t * (0.6f + h2) + i);
            int col = i % 11 == 0 ? 0xD8B0B4 : i % 3 == 0 ? 0x4A2060 : 0x8C1828;
            float edge = 1 - smoother(seg(Math.abs(y), 2.2f, 3f));
            mote(vc, pose, cam, p, 0.025f + 0.06f * h1, col, 0.75f * twinkle * sky * edge);
        }
        glyphRing(vc, pose, cam, c.add(0, -1.3, 0), 3.4, t * 0.07f, 0.28f * sky, 28);
        glyphRing(vc, pose, cam, c.add(0, 2.0, 0), 4.3, -t * 0.05f, 0.2f * sky, 36);
    }

    private static float hash(int i) {
        int x = i * 0x9E3779B1;
        x ^= x >>> 15;
        x *= 0x85EBCA77;
        x ^= x >>> 13;
        return (x & 0xFFFFFF) / (float) 0x1000000;
    }

    /** A flat ring of two circles with signs between them, turned {@code turn} about its middle. */
    private static void glyphRing(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 c, double r, float turn, float alpha, int signs) {
        if (alpha <= 0.01f) return;
        int col = 0xA01A2C;
        ribbon(vc, pose, cam, circle(c, r, turn, 1), 0.035f, 0.035f, col, col, alpha);
        ribbon(vc, pose, cam, circle(c, r * 0.9, turn, 1), 0.02f, 0.02f, col, col, alpha * 0.8f);
        for (int i = 0; i < signs; i++) {
            float a = turn + i * Mth.TWO_PI / signs;
            double rr = r * 0.95;
            Vec3 m = c.add(Math.cos(a) * rr, 0, Math.sin(a) * rr);
            Vec3 tan = new Vec3(-Math.sin(a), 0, Math.cos(a)), out = new Vec3(Math.cos(a), 0, Math.sin(a));
            // a small mark: a tick, a bar, or a hook, by turns
            List<Vec3> mark = switch (i % 3) {
                case 0 -> List.of(m.add(out.scale(-0.07)), m.add(out.scale(0.07)));
                case 1 -> List.of(m.add(tan.scale(-0.07)).add(out.scale(0.03)), m.add(tan.scale(0.07)).add(out.scale(0.03)));
                default -> List.of(m.add(out.scale(-0.07)), m, m.add(tan.scale(0.06)).add(out.scale(0.05)));
            };
            ribbon(vc, pose, cam, mark, 0.022f, 0.022f, col, col, alpha);
        }
    }

    private static List<Vec3> circle(Vec3 c, double r, float turn, float upto) {
        List<Vec3> pts = new ArrayList<>();
        int n = 64;
        for (int i = 0; i <= n * upto; i++) {
            float a = turn + i * Mth.TWO_PI / n;
            pts.add(c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
        return pts;
    }

    // the hats -----------------------------------------------------------------------------------------------------

    private static ModelPart head(ModelLayerLocation layer) {
        return HEADS.computeIfAbsent(layer, l -> Minecraft.getInstance().getEntityModels().bakeLayer(l).getChild("head"));
    }

    private static ModelLayerLocation layerOf(ItemStack hat) {
        if (!(hat.getItem() instanceof WitchAttireItem w)) return null;
        return switch (w.style) {
            case APPRENTICE_HAT -> WitchModels.HAT;
            case WITCH_HAT -> WitchModels.WITCH_HAT;
            case BRIMHAT_HAT -> WitchModels.BRIMHAT_HAT;
            case IGUIN_HAT -> com.fimkov.witchsatelier.client.model.StrangerAttire.HAT;
            default -> null;
        };
    }

    /** A hat model at a neck, turned with the head, then moved and turned about its own middle; its pose set by {@code shape}. */
    private static void hatAt(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, ModelPart head, ResourceLocation tex,
                              Vec3 neck, float yaw, float spin, float tilt, float squash, float alpha) {
        ps.pushPose();
        ps.translate(neck.x - cam.x, neck.y - cam.y, neck.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        ps.translate(0, 0.45, 0);
        ps.mulPose(Axis.YP.rotation(spin));
        ps.mulPose(Axis.XP.rotation(tilt));
        ps.scale(1, squash, 1);
        ps.translate(0, -0.45, 0);
        ps.scale(-PLAYER, -PLAYER, PLAYER);
        RenderType type = RenderType.entityTranslucent(tex);
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        head.render(ps, buffers.getBuffer(type), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, a << 24 | 0xFFFFFF);
        buffers.endBatch(type);
        ps.popPose();
    }

    /** Her own hat: on her head, lifted by an unseen hand, turned over, coming apart into ink. */
    private static void oldHatGoing(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, Vec3 neck, float yaw, float s) {
        if (oldHat.isEmpty() || s > DISSOLVE + 1.0f || eyes && s < LIFT_OFF + 0.9f) return;
        // a small settle down first, as if pressed, then up
        float press = 0.03f * Mth.sin(Mth.PI * seg(s, LIFT_OFF, LIFT_OFF + 0.3f));
        float up = smoother(seg(s, LIFT_OFF + 0.2f, DISSOLVE + 0.4f));
        float over = smoother(seg(s, LIFT_OFF + 0.6f, DISSOLVE + 0.6f));
        float gone = smoother(seg(s, DISSOLVE + 0.1f, DISSOLVE + 0.95f));
        Vec3 at = neck.add(0, -press + 0.85 * up, 0);
        float spin = 0.9f * over, tilt = Mth.PI * over;
        ModelLayerLocation layer = layerOf(oldHat);
        boolean sewn = oldHat.getItem() instanceof com.fimkov.witchsatelier.item.attire.SewnItem;
        if ((layer != null || sewn) && oldHat.getItem() instanceof WitchAttireItem w) {
            ResourceLocation tex = w.getArmorTexture(oldHat, mc.player, EquipmentSlot.HEAD, null, false);
            ModelPart h = sewn ? com.fimkov.witchsatelier.client.model.SewnLook.head(oldHat) : head(layer);
            h.getAllParts().forEach(ModelPart::resetPose);
            float shrink = 1 - 0.35f * gone;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y + 0.45, at.z - cam.z);
            ps.scale(shrink, shrink, shrink);
            ps.translate(-(at.x - cam.x), -(at.y - cam.y + 0.45), -(at.z - cam.z));
            hatAt(ps, buffers, cam, h, tex, at, yaw, spin, tilt, 1, 1 - gone);
            ps.popPose();
        } else if (gone < 1) {
            // another helmet: the item as heads wear it
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y + 0.25, at.z - cam.z);
            ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            ps.mulPose(Axis.YP.rotation(spin));
            ps.mulPose(Axis.XP.rotation(tilt));
            float k = 0.62f * (1 - gone);
            ps.scale(k, k, k);
            mc.getItemRenderer().renderStatic(oldHat, ItemDisplayContext.HEAD, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0);
            buffers.endBatch();
            ps.popPose();
        }
    }

    /** The new hat comes in the catching Brimhat's own trim, as the bound hat she is given has it. */
    private static ResourceLocation brimTex(int look) {
        return ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, WitchAttireItem.brimHatTexture(look));
    }

    /** Where the new hat's neck is: in the ring as it forms, falling with its weight, a small bounce on her head. */
    private static Vec3 newHatNeck(Vec3 neck, float s) {
        double formed = RING_ABOVE - 0.36;
        if (s < DROP) return neck.add(0, formed, 0);
        if (s < LAND) {
            float u = seg(s, DROP, LAND);
            return neck.add(0, formed * (1 - u * u), 0);
        }
        float x = s - LAND;
        return neck.add(0, 0.07 * Math.exp(-5 * x) * Math.abs(Math.sin(9 * x)), 0);
    }

    /** The Brimhat's Hat: taking shape out of the ring, then on her head. */
    private static void newHat(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, Vec3 neck, float yaw, float s, int look) {
        if (s < FORM || eyes) return;
        ModelPart h = head(WitchModels.BRIMHAT_HAT);
        h.getAllParts().forEach(ModelPart::resetPose);
        ModelPart root = h.getChild("hat_root");
        // the brim unrolls outward from the middle, with a spring
        float brim = Math.max(0.02f, spring(seg(s, FORM, FORM + 0.7f)));
        for (String n : new String[] {"brim_core", "brim_ring", "cuff"}) {
            ModelPart p = root.getChild(n);
            p.xScale = brim;
            p.zScale = brim;
        }
        ModelPart ring = root.getChild("brim_ring");
        int fringe = 0;
        for (String side : new String[] {"brim_front", "brim_back", "brim_left", "brim_right"}) {
            ModelPart b = ring.getChild(side);
            for (int i = 0; i < 40; i++) {
                if (!b.hasChild("fringe_" + i)) continue;
                ModelPart p = b.getChild("fringe_" + i);
                p.yScale = Math.max(0.01f, spring(seg(s, FORM + 0.5f + fringe * 0.012f, FORM + 0.9f + fringe * 0.012f)));
                fringe++;
            }
            // the snap: the brim pressed down past its rest and back, a spring
            float snap = s < SNAP ? 0 : (float) (Math.exp(-5 * (s - SNAP)) * Math.sin(10 * (s - SNAP)));
            float droop = 0.1f * smoother(seg(s, SNAP - 0.05f, SNAP + 0.2f)) + 0.25f * snap;
            switch (side) {
                case "brim_front" -> b.xRot += droop;
                case "brim_back" -> b.xRot -= droop;
                case "brim_left" -> b.zRot += droop;
                default -> b.zRot -= droop;
            }
        }
        // the crown rises a piece at a time, straight; then bends over into its hook, past and back
        float rise = seg(s, FORM + 0.25f, FORM + 1.15f) * 13;
        float bend = spring(seg(s, FORM + 0.9f, DROP + 0.1f));
        ModelPart c = root.getChild("crown_0");
        for (int i = 0; i <= 12; i++) {
            c.yScale = Math.max(0.01f, smoother(Mth.clamp(rise - i, 0, 1)));
            if (i > 0) c.xRot = c.getInitialPose().xRot * bend;
            if (!c.hasChild("crown_" + (i + 1))) break;
            c = c.getChild("crown_" + (i + 1));
        }
        // landing: a squash and back
        float squash = s < LAND ? 1 : 1 - 0.1f * (float) (Math.exp(-7 * (s - LAND)) * Math.cos(11 * (s - LAND)));
        float appear = smoother(seg(s, FORM, FORM + 0.3f));
        hatAt(ps, buffers, cam, h, brimTex(look), newHatNeck(neck, s), yaw, 0, 0, squash, appear);
    }

    // the ink ------------------------------------------------------------------------------------------------------

    /** The ink of her hat streaming to his palm; then from his palm into the ring. */
    private static void streams(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 neck, Vec3 himL, Vec3 f, float s) {
        Vec3 palm = palm(himL, f.scale(-1));
        Vec3 hatAt = neck.add(0, 0.85 + 0.45, 0);
        Vec3 rc = neck.add(0, RING_ABOVE, 0);
        float t = now();
        // from her eyes the streams would run right across her face: there only the ink in his palm is seen
        for (int i = 0; i < 6 && !eyes; i++) {
            float off = i * 0.09f;
            Vec3 side = right(f).scale((i - 2.5) * 0.12);
            stream(vc, pose, cam, hatAt, hatAt.lerp(palm, 0.35).add(0, 0.7 + 0.1 * i, 0).add(side),
                    palm.add(0, 0.5, 0).add(side.scale(0.5)), palm, seg(s, DISSOLVE + off, DISSOLVE + 0.9f + off), t, i);
            double a = i * Mth.TWO_PI / 6;
            Vec3 rim = rc.add(Math.cos(a) * RING_R, 0, Math.sin(a) * RING_R);
            stream(vc, pose, cam, palm, palm.add(0, 0.9, 0).add(side), rim.add(0, 0.6, 0), rim, seg(s, GATHER + off, GATHER + 0.85f + off), t, i + 6);
        }
        // the ink held in his palm meanwhile, a slow pulse
        float held = smoother(seg(s, DISSOLVE + 0.5f, DISSOLVE + 1.0f)) * (1 - smoother(seg(s, GATHER + 0.3f, GATHER + 1.0f)));
        if (held > 0) mote(vc, pose, cam, palm, 0.1f + 0.025f * Mth.sin(t * 2), 0xC02234, 0.85f * held);
    }

    /** One ribbon of ink flowing along a curve: its head runs ahead as {@code k} goes 0 to 1, its tail following. */
    private static void stream(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float k, float t, int i) {
        if (k <= 0 || k >= 1) return;
        float head = smoother(Math.min(1, k * 1.4f)), tail = smoother(Math.max(0, k * 1.4f - 0.4f));
        List<Vec3> pts = new ArrayList<>();
        int n = 18;
        for (int j = 0; j <= n; j++) {
            float u = Mth.lerp(j / (float) n, tail, head);
            Vec3 p = bezier(a, b, c, d, u);
            pts.add(p.add(0, 0.04 * Mth.sin(u * 9 + t * 2 + i), 0));
        }
        ribbon(vc, pose, cam, pts, 0.025f, 0.08f, 0x3A0610, 0xC02234, 0.95f);
    }

    /** The ring he draws over her head: drawn round by a thread of light from his pen, its signs, its glow; gone once the hat is down. */
    private static void ring(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 herL, Vec3 himL, Vec3 f, float s) {
        Vec3 c = ringCentre(herL);
        float drawn = smoother(seg(s, DRAW, GATHER));
        if (drawn <= 0) return;
        float fade = eyes ? 1 - smoother(seg(s, GATHER, GATHER + 0.5f)) : 1 - smoother(seg(s, DROP + 0.1f, LAND + 0.35f));
        if (fade <= 0) return;
        float glow = 0.35f + 0.65f * smoother(seg(s, GATHER + 0.4f, FORM + 0.2f));
        float turn = (float) Math.atan2(f.z, f.x) + Mth.PI + now() * 0.15f * smoother(seg(s, GATHER, FORM));
        int core = 0xF04A60, halo = 0x9A1428;
        List<Vec3> outer = circle(c, RING_R, turn, drawn);
        ribbon(vc, pose, cam, outer, 0.13f, 0.13f, halo, halo, 0.28f * glow * fade);
        ribbon(vc, pose, cam, outer, 0.03f, 0.03f, core, core, 0.95f * fade);
        float inner = smoother(seg(s, DRAW + 0.7f, GATHER + 0.2f));
        if (inner > 0) ribbon(vc, pose, cam, circle(c, RING_R * 0.8, turn, inner), 0.022f, 0.022f, core, core, 0.85f * fade);
        // the signs between the circles, and the two Eyes of a forbidden glyph across from each other
        float signs = seg(s, GATHER - 0.1f, GATHER + 0.5f);
        for (int i = 0; i < 12 && signs * 12 > i; i++) {
            float a = turn + i * Mth.TWO_PI / 12;
            Vec3 m = c.add(Math.cos(a) * RING_R * 0.9, 0, Math.sin(a) * RING_R * 0.9);
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            ribbon(vc, pose, cam, List.of(m.add(out.scale(-0.035)), m.add(out.scale(0.035))), 0.018f, 0.018f, core, core, 0.9f * fade);
        }
        float eyes = smoother(seg(s, GATHER + 0.2f, GATHER + 0.7f));
        for (int e = 0; e < 2 && eyes > 0; e++) {
            float a = turn + e * Mth.PI + Mth.HALF_PI;
            Vec3 m = c.add(Math.cos(a) * RING_R * 0.55, 0, Math.sin(a) * RING_R * 0.55);
            Vec3 tan = new Vec3(-Math.sin(a), 0, Math.cos(a)), out = new Vec3(Math.cos(a), 0, Math.sin(a));
            List<Vec3> lid = new ArrayList<>();
            for (int j = 0; j <= 16 * eyes; j++) {
                float u = j / 16f * Mth.TWO_PI;
                lid.add(m.add(tan.scale(0.11 * Math.cos(u))).add(out.scale(0.05 * Math.sin(u))));
            }
            ribbon(vc, pose, cam, lid, 0.016f, 0.016f, core, core, 0.9f * fade);
            if (eyes > 0.8f) mote(vc, pose, cam, m, 0.035f, core, fade);
        }
        // the thread of light from his pen to where the ring is being drawn
        if (drawn > 0 && drawn < 1) {
            Vec3 nib = outer.get(outer.size() - 1);
            Vec3 tip = pen(himL, f.scale(-1));
            List<Vec3> thread = new ArrayList<>();
            for (int j = 0; j <= 12; j++) {
                float u = j / 12f;
                thread.add(tip.lerp(nib, u).add(0, 0.25 * Mth.sin(Mth.PI * u), 0));
            }
            ribbon(vc, pose, cam, thread, 0.012f, 0.02f, 0xE07080, core, 0.8f);
            mote(vc, pose, cam, nib, 0.06f, 0xFFD0D8, 0.95f);
        }
    }

    /** The band of the hat lighting up as it takes shape: a ring of light with signs round the crown, staying faintly. */
    private static void band(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 neck, float s) {
        float lit = smoother(seg(s, FORM + 1.0f, DROP)) * (0.45f + 0.55f * (1 - smoother(seg(s, SNAP + 0.3f, SNAP + 1.5f))));
        if (lit <= 0.01f || eyes) return;
        Vec3 at = newHatNeck(neck, s).add(0, 0.47, 0);
        double r = 0.285;
        float turn = now() * 0.4f;
        ribbon(vc, pose, cam, circle(at, r, turn, 1), 0.02f, 0.02f, 0xF04A60, 0xF04A60, 0.85f * lit);
        for (int i = 0; i < 8; i++) {
            float a = turn + i * Mth.TWO_PI / 8;
            Vec3 m = at.add(Math.cos(a) * (r + 0.004), 0, Math.sin(a) * (r + 0.004));
            ribbon(vc, pose, cam, List.of(m.add(0, -0.03, 0), m.add(0, 0.03, 0)), 0.014f, 0.014f, 0xFFB0BC, 0xFFB0BC, 0.9f * lit);
        }
    }

    /** The click: a ripple of red light running out round her from the brim, and a fainter one after it. */
    private static void ripple(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 neck, float s) {
        for (int k = 0; k < 2; k++) {
            float u = seg(s, SNAP + k * 0.18f, SNAP + 0.9f + k * 0.18f);
            if (u <= 0 || u >= 1) continue;
            float e = smoother(u);
            ribbon(vc, pose, cam, circle(neck.add(0, eyes ? -0.7 : 0.36, 0), 0.45 + 1.4 * e, 0, 1), 0.05f * (1 - e) + 0.01f, 0.05f * (1 - e) + 0.01f,
                    0xF04A60, 0xF04A60, (1 - e) * (k == 0 ? 0.95f : 0.5f));
        }
    }

    /** His gifts: the page and the bottle float from his hands to hers, turning slowly, and are taken in. */
    private static void gift(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, Vec3 herL, Vec3 himL, Vec3 f, float s) {
        Vec3 from = himL.add(0, 1.25, 0).add(f.scale(0.55));
        Vec3 to = herL.add(0, 0.95, 0).add(f.scale(0.45));
        ItemStack[] gifts = {new ItemStack(ModItems.TORN_PAGE.get()), new ItemStack(ModItems.BLOOD_INK.get())};
        for (int i = 0; i < 2; i++) {
            float u = seg(s, GIFT_OUT + i * 0.25f, GIFT_IN - 0.25f + i * 0.25f);
            if (u <= 0) continue;
            float k = smoother(u);
            float taken = smoother(seg(s, GIFT_IN + i * 0.25f - 0.2f, GIFT_IN + i * 0.25f + 0.25f));
            if (taken >= 1) continue;
            Vec3 side = right(f).scale(i == 0 ? 0.2 : -0.2);
            Vec3 p = bezier(from.add(side), from.lerp(to, 0.33).add(0, 0.55, 0).add(side.scale(2)), from.lerp(to, 0.7).add(0, 0.35, 0), to.add(side), k);
            p = p.add(0, 0.04 * Mth.sin(now() * 2 + i), 0);
            ps.pushPose();
            ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            ps.mulPose(Axis.YP.rotation(now() * 0.8f + i));
            float size = 1.2f * smoother(seg(s, GIFT_OUT + i * 0.25f, GIFT_OUT + i * 0.25f + 0.3f)) * (1 - taken);
            ps.scale(size, size, size);
            mc.getItemRenderer().renderStatic(gifts[i], ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0);
            buffers.endBatch();
            ps.popPose();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** The sounds of the scene, each once as its moment passes. */
    static void cues(float was, float s) {
        if (passed(was, s, 0.3f)) RecruitScene.ui(SoundEvents.BEACON_POWER_SELECT, 0.5f, 0.6f);
        if (passed(was, s, LIFT_OFF + 0.2f) && !oldHat.isEmpty()) RecruitScene.ui(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6f, 0.8f);
        if (passed(was, s, DISSOLVE + 0.1f)) RecruitScene.ui(SoundEvents.INK_SAC_USE, 0.7f, 0.9f);
        if (passed(was, s, DRAW)) RecruitScene.ui(SoundEvents.ENCHANTMENT_TABLE_USE, 0.6f, 0.8f);
        if (passed(was, s, GATHER)) RecruitScene.ui(SoundEvents.SOUL_ESCAPE.value(), 0.6f, 1f);
        if (passed(was, s, FORM)) RecruitScene.ui(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 0.9f);
        if (passed(was, s, FORM + 0.6f)) RecruitScene.ui(SoundEvents.BOOK_PAGE_TURN, 0.6f, 0.7f);
        if (passed(was, s, LAND)) RecruitScene.ui(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.7f, 1f);
        if (passed(was, s, SNAP)) {
            RecruitScene.ui(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.5f, 0.6f);
            RecruitScene.ui(SoundEvents.CHAIN_PLACE, 0.7f, 0.8f);
        }
        if (passed(was, s, GIFT_OUT)) RecruitScene.ui(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.6f);
        if (passed(was, s, GIFT_IN)) RecruitScene.ui(SoundEvents.BOTTLE_FILL, 0.7f, 0.5f);
        if (passed(was, s, DESCEND)) RecruitScene.ui(SoundEvents.BEACON_DEACTIVATE, 0.6f, 0.6f);
    }

    private static boolean passed(float was, float now, float at) {
        return was < at && now >= at;
    }

    // ---------------------------------------------------------------------------------------------------------------

    private static void mote(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 p, float size, int rgb, float alpha) {
        if (alpha <= 0.01f) return;
        Vec3 d = p.subtract(cam);
        if (d.lengthSqr() < 1e-6) return;
        d = d.normalize();
        Vec3 r = d.cross(new Vec3(0, 1, 0));
        if (r.lengthSqr() < 1e-6) r = new Vec3(1, 0, 0);
        r = r.normalize().scale(size);
        Vec3 u = r.cross(d).normalize().scale(size);
        RecruitScene.quad(vc, pose, cam, p.subtract(r).subtract(u), p.add(r).subtract(u), p.add(r).add(u), p.subtract(r).add(u), rgb, rgb, rgb, rgb, alpha);
    }

    private static void ribbon(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, List<Vec3> pts, float w0, float w1, int c0, int c1, float alpha) {
        RecruitScene.ribbon(vc, pose, cam, pts, w0, w1, c0, c1, alpha);
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u) {
        float v = 1 - u;
        return a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
    }
}
