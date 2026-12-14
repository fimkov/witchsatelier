package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FluttergramEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * A fluttergram is a letter folded to fly, never a bird: drawn as paper, in flight, in hand and in the inventory. It
 * flutters slowly, each fold following the one before it a little late, the way paper rides the air. Its looks:
 * a sealed envelope whose flap lifts and falls, a letter folded in three that ripples from front to back, and a
 * folded packet that rocks while a ribbon streams behind it.
 */
public class FluttergramRenderer extends EntityRenderer<FluttergramEntity> {
    /** Which look is drawn: 0 envelope, 1 tri-folded letter, 2 packet with a ribbon. */
    public static int look = 0;

    static final ResourceLocation[] TEXTURES = {tex("envelope"), tex("letter"), tex("packet")};
    /** A texel of the paper's texture, in blocks. */
    private static final float TEXEL = 1 / 24f;
    /** One slow beat of the flutter, in ticks per radian: a beat takes about eighteen ticks. */
    private static final float BEAT = 0.35f;

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/fluttergram_" + name + ".png");
    }

    static int lookIndex() {
        return Mth.clamp(look, 0, TEXTURES.length - 1);
    }

    public FluttergramRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0.15f;
    }

    @Override
    public ResourceLocation getTextureLocation(FluttergramEntity e) {
        return TEXTURES[lookIndex()];
    }

    @Override
    public void render(FluttergramEntity e, float entityYaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        Vec3 v = e.getDeltaMovement();
        double h = Math.sqrt(v.x * v.x + v.z * v.z);
        float yaw = h > 1e-3 ? (float) Math.atan2(v.x, v.z) : 0;
        // nose up as it climbs and down as it glides in, never steeper than a paper plane would hold
        float pitch = (float) Mth.clamp(-Math.atan2(v.y, Math.max(h, 1e-3)), -0.6, 0.6) * 0.7f;
        float t = e.tickCount + pt + (e.getId() % 17) * 3.1f;
        ps.pushPose();
        ps.translate(0, 0.14 + Mth.sin(t * BEAT - 0.6f) * 0.05f, 0);
        ps.mulPose(Axis.YP.rotation(yaw));
        ps.mulPose(Axis.XP.rotation(pitch));
        draw(ps, buffers, light, OverlayTexture.NO_OVERLAY, t, 1f, lookIndex());
        ps.popPose();
        super.render(e, entityYaw, pt, ps, buffers, light);
    }

    /** Draws the paper, centred on the pose's origin, flying toward +z: {@code amp} 1 in full flight, 0 lying still. */
    static void draw(PoseStack ps, MultiBufferSource buffers, int light, int overlay, float t, float amp, int look) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(TEXTURES[look]));
        ps.pushPose();
        ps.scale(TEXEL, TEXEL, TEXEL);
        float w = t * BEAT;
        switch (look) {
            case 1 -> letter(ps, vc, light, overlay, w, amp);
            case 2 -> packet(ps, vc, light, overlay, w, amp);
            default -> envelope(ps, vc, light, overlay, w, amp);
        }
        ps.popPose();
    }

    /** The envelope: its back half bends on the beat, and the flap at its leading edge lifts a moment after. */
    private static void envelope(PoseStack ps, VertexConsumer vc, int light, int overlay, float w, float amp) {
        ps.mulPose(Axis.ZP.rotation(amp * 0.07f * Mth.sin(w * 0.5f)));
        // front half, from the crease to the leading edge; texture rows run from the leading edge back
        panel(ps, vc, -8, 0, 8, 5, 0, 5, 16, 0, 17, 33, light, overlay);
        ps.pushPose();
        ps.mulPose(Axis.XP.rotation(amp * 0.24f * Mth.sin(w)));
        panel(ps, vc, -8, -5, 8, 0, 0, 10, 16, 5, 17, 33, light, overlay);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, 0.06f, 5);
        ps.mulPose(Axis.XP.rotation(0.06f + amp * (0.28f + 0.24f * Mth.sin(w - 1.2f))));
        panel(ps, vc, -8, -7, 8, 0, 0, 29, 16, 22, 17, 17 + 16, light, overlay);
        ps.popPose();
    }

    /** The letter in three: the middle panel holds, the front and back ones ripple, the back one following late. */
    private static void letter(PoseStack ps, VertexConsumer vc, int light, int overlay, float w, float amp) {
        panel(ps, vc, -7, -3, 7, 3, 0, 12, 14, 6, 16, 16 + 14, light, overlay);
        ps.pushPose();
        ps.translate(0, 0, 3);
        ps.mulPose(Axis.XP.rotation(-0.12f - amp * 0.3f * Mth.sin(w)));
        panel(ps, vc, -7, 0, 7, 6, 0, 6, 14, 0, 16, 16 + 14, light, overlay);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, 0, -3);
        ps.mulPose(Axis.XP.rotation(0.16f + amp * 0.34f * Mth.sin(w - 1.3f)));
        panel(ps, vc, -7, -6, 7, 0, 0, 18, 14, 12, 16, 16 + 14, light, overlay);
        ps.popPose();
    }

    /** The packet, a diamond rocking on the air, and its ribbon in a wave that grows toward the free end. */
    private static void packet(PoseStack ps, VertexConsumer vc, int light, int overlay, float w, float amp) {
        ps.mulPose(Axis.ZP.rotation(amp * 0.12f * Mth.sin(w)));
        ps.mulPose(Axis.XP.rotation(amp * 0.06f * Mth.sin(w + 1)));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(45));
        panel(ps, vc, -6, -6, 6, 6, 0, 12, 12, 0, 13, 13 + 12, light, overlay);
        ps.popPose();
        ps.translate(0, -0.05f, -8.2f);
        for (int i = 0; i < 6; i++) {
            float k = 0.4f + 0.6f * i / 5f;
            // lying still the ribbon curls aside; in flight it streams back in a wave
            float still = 1 - Mth.clamp(amp * 2, 0, 1);
            ps.mulPose(Axis.YP.rotation(0.22f * still + amp * 0.18f * k * Mth.sin(0.7f * w - 0.8f * i)));
            ps.mulPose(Axis.XP.rotation(0.05f + amp * 0.32f * k * Mth.sin(w - 0.9f * i)));
            panel(ps, vc, -1, -3, 1, 0, 0, 13 + 3 * (i + 1), 2, 13 + 3 * i, 3, 5, light, overlay);
            ps.translate(0, 0, -3);
        }
    }

    /**
     * A flat sheet from (x0, z0) to (x1, z1) on y = 0, its top face from the texture's rows v0 (at z1) to v1 (at z0) and
     * columns u0 to u1, its underside from columns bu0 to bu1 (mirrored, so it reads right from below).
     */
    private static void panel(PoseStack ps, VertexConsumer vc, float x0, float z0, float x1, float z1,
                              float u0, float v1, float u1, float v0, float bu0, float bu1, int light, int overlay) {
        PoseStack.Pose p = ps.last();
        float s = 1 / 64f;
        vertex(vc, p, x0, z1, u0 * s, v0 * s, 1, light, overlay);
        vertex(vc, p, x1, z1, u1 * s, v0 * s, 1, light, overlay);
        vertex(vc, p, x1, z0, u1 * s, v1 * s, 1, light, overlay);
        vertex(vc, p, x0, z0, u0 * s, v1 * s, 1, light, overlay);

        vertex(vc, p, x0, z0, bu1 * s, v1 * s, -1, light, overlay);
        vertex(vc, p, x1, z0, bu0 * s, v1 * s, -1, light, overlay);
        vertex(vc, p, x1, z1, bu0 * s, v0 * s, -1, light, overlay);
        vertex(vc, p, x0, z1, bu1 * s, v0 * s, -1, light, overlay);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float z, float u, float v, float ny, int light, int overlay) {
        // paper lets the light through: its underside is lit as its top is, not left dark as a solid's would be
        vc.addVertex(p, x, 0, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** The fluttergram as an item: lying still in the inventory and in frames, stirring a little in hand. */
    public static final class ItemRenderer extends BlockEntityWithoutLevelRenderer {
        public ItemRenderer() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
            Minecraft mc = Minecraft.getInstance();
            float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
            float t = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
            float amp = switch (ctx) {
                case GUI, FIXED, NONE -> 0f;
                case GROUND -> 0.15f;
                default -> 0.22f;
            };
            int look = lookIndex();
            ps.pushPose();
            ps.translate(0.5, 0.5, 0.5);
            if (ctx == ItemDisplayContext.GUI || ctx == ItemDisplayContext.FIXED) {
                float fit = look == 2 ? 0.62f : look == 1 ? 0.92f : 1.0f;
                if (look == 2) ps.translate(0, 0, 0.16);
                ps.scale(fit, fit, fit);
            }
            draw(ps, buffers, light, overlay == 0 ? OverlayTexture.NO_OVERLAY : overlay, t, amp, look);
            ps.popPose();
        }
    }
}
