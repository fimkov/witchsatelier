package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.HorseStrands;
import com.fimkov.witchsatelier.entity.ElementHorse;
import com.fimkov.witchsatelier.entity.FireHorseEntity;
import com.fimkov.witchsatelier.entity.HorseKind;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Draws a horse of any element, back faces culled (so a clear one's far side never shows through and nothing z-fights),
 * from a flipbook in which its element moves along the body. While it comes out of the ring or falls apart, {@link #FADES}
 * more pictures of it eaten away pixel by pixel stand in for the flipbook, and the whole horse moves as its element
 * would ({@link #scale}). Most keep a little light of their own, so they do not go dark at night or in a cave.
 */
public class ElementHorseRenderer extends AbstractHorseRenderer<ElementHorse, ElementHorseModel> {
    private static final int FADES = 8;

    /** How a kind is drawn: its flipbook, the least light it is seen by, and whether its body is itself light. */
    private record Look(int frames, int ticksPerFrame, int light, boolean glowing) {}

    private static Look lookOf(HorseKind kind) {
        return switch (kind) {
            case WATER -> new Look(32, 2, 6, false);
            case FIRE -> new Look(24, 3, 9, false);
            case WIND -> new Look(32, 2, 7, false);
            case EARTH -> new Look(1, 1, 0, false);
            case LIGHT -> new Look(32, 2, 15, true);
        };
    }

    static String folder(HorseKind kind) {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + "_horse";
    }

    private static ResourceLocation[] pictures(HorseKind kind, String name, int n) {
        ResourceLocation[] out = new ResourceLocation[n];
        for (int i = 0; i < n; i++) out[i] = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/" + folder(kind) + "/" + String.format(name, i) + ".png");
        return out;
    }

    private final HorseKind kind;
    private final Look look;
    private final ResourceLocation[] flow, fade;
    /** The Wind Horse for a shader pack, which makes a solid thing of a clear one: in its stead as much is left out as one should see through. */
    private final ResourceLocation[] packed;

    public ElementHorseRenderer(EntityRendererProvider.Context ctx, HorseKind kind) {
        super(ctx, new ElementHorseModel(ctx.bakeLayer(ElementHorseModel.layerOf(kind)), kind), 1.1f);
        this.kind = kind;
        look = lookOf(kind);
        flow = pictures(kind, "flow_%02d", look.frames);
        fade = pictures(kind, "fade_%d", FADES);
        packed = kind == HorseKind.WIND ? pictures(kind, "pack_%02d", look.frames) : flow;
        if (kind == HorseKind.FIRE) addLayer(new Embers(this));
        addLayer(new Strands(this));
    }

    /** Which picture of it being eaten away it is at, or -1 while it is whole. */
    private static int fadeOf(ElementHorse e) {
        float pt = net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float away = Math.max(1 - e.came(pt) * 1.15f, e.gone(pt));
        return away <= 0 ? -1 : Math.min(FADES - 1, (int) (away * (FADES + 0.5f)));
    }

    private ResourceLocation picture(ElementHorse e, ResourceLocation[] flow, ResourceLocation[] fade) {
        int away = fadeOf(e);
        return away >= 0 ? fade[away] : flow[Math.floorMod(e.tickCount / look.ticksPerFrame + e.getId() * 5, flow.length)];
    }

    @Override
    public ResourceLocation getTextureLocation(ElementHorse e) {
        return picture(e, PackDraws.on() ? packed : flow, fade);
    }

    @Override
    protected RenderType getRenderType(ElementHorse e, boolean bodyVisible, boolean translucent, boolean glowing) {
        ResourceLocation tex = getTextureLocation(e);
        if (!bodyVisible && !translucent) return glowing ? RenderType.outline(tex) : null;
        return look.glowing ? RenderType.entityTranslucentEmissive(tex) : RenderType.entityTranslucentCull(tex);
    }

    @Override
    protected int getBlockLightLevel(ElementHorse e, BlockPos pos) {
        return Math.max(look.light, super.getBlockLightLevel(e, pos));
    }

    /** Only what light does not pass through or come from has a shadow. */
    @Override
    protected float getShadowRadius(ElementHorse e) {
        if (kind != HorseKind.WATER && kind != HorseKind.EARTH) return 0;
        return super.getShadowRadius(e) * e.came(0) * (1 - e.gone(0));
    }

    @Override
    public void render(ElementHorse e, float yaw, float pt, PoseStack ps, MultiBufferSource buffers, int light) {
        float away = Math.max(1 - e.came(pt), e.gone(pt));
        // the last of it goes clear rather than out
        model.tint = (int) (255 * Mth.clamp((1 - away) * 5, 0, 1)) << 24 | 0xFFFFFF;
        ps.pushPose();
        if (e instanceof FireHorseEntity f) ps.translate(0, f.lift(pt), 0);
        super.render(e, yaw, pt, ps, buffers, light);
        ps.popPose();
        if (!e.marks.isEmpty() && !e.isInvisible()) HorseStrands.marks(e, entityRenderDispatcher.camera.getPosition(), pt, ps, buffers);
    }

    /** The horse as a whole while it comes and while it goes; the feet are at the origin here, and up is down. */
    @Override
    protected void scale(ElementHorse e, PoseStack ps, float pt) {
        super.scale(e, ps, pt);
        float c = e.came(pt), g = e.gone(pt), gg = g * g;
        if (c >= 1 && g <= 0) return;
        float back = 1 - c, late = back * back * back;
        // over its height a little and back, as anything that springs up does
        float up = 1 - (float) (Math.exp(-5 * c) * Math.cos(c * 8)) * (1 - c * c * c);
        switch (kind) {
            case WATER -> {
                float wide = 1 + 0.9f * late + 0.9f * gg;
                ps.scale(wide, Math.max(0.02f, up * (1 - 0.94f * gg)), wide);
            }
            case FIRE -> {
                float wide = (0.55f + 0.45f * up) * (1 - 0.25f * gg);
                ps.scale(wide, Math.max(0.02f, (0.3f + 0.7f * up) * (1 - 0.4f * gg)), wide);
            }
            case WIND -> {
                float wide = (1 - 0.75f * late) * (1 - 0.6f * gg);
                ps.mulPose(Axis.YP.rotationDegrees(-400 * late + 300 * g * gg));
                ps.scale(wide, Math.max(0.02f, (0.2f + 0.8f * up) * (1 + 0.5f * gg)), wide);
            }
            case EARTH -> {
                // out of the ground in two heaves, and back down into it, settling wider as it slumps
                float heave = c < 0.45f ? 0.55f * ease(c / 0.45f) : 0.55f + 0.45f * ease((c - 0.45f) / 0.55f);
                ps.translate(0, 1.7f * (1 - heave), 0);
                ps.scale(1 + 0.3f * gg, 1 - 0.7f * gg, 1 + 0.15f * gg);
            }
            case LIGHT -> ps.translate(0, -0.45f * gg, 0);
        }
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    /** The glow in the cracks of the horse of fire, its own light over the dark of the coals. */
    private final class Embers extends RenderLayer<ElementHorse, ElementHorseModel> {
        private final ResourceLocation[] glow = pictures(kind, "glow_%02d", look.frames), glowFade = pictures(kind, "glowfade_%d", FADES);

        Embers(ElementHorseRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, ElementHorse e, float limbSwing, float amount, float pt, float age, float headYaw, float headPitch) {
            if (e.isInvisible()) return;
            int heat = (int) (255 * ((FireHorseEntity) e).flames());
            getParentModel().renderToBuffer(ps, buffers.getBuffer(RenderType.entityTranslucentEmissive(picture(e, glow, glowFade))), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, heat << 24 | 0xFFFFFF);
        }
    }

    /** Manes and tails drawn in strokes: flames, wind, lines of light. */
    private static final class Strands extends RenderLayer<ElementHorse, ElementHorseModel> {
        Strands(ElementHorseRenderer parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buffers, int light, ElementHorse e, float limbSwing, float amount, float pt, float age, float headYaw, float headPitch) {
            if (!e.isInvisible()) HorseStrands.draw(e, getParentModel(), ps, buffers, age, pt);
        }
    }
}
