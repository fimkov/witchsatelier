package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;

/**
 * Explicit GL state for the mod's own immediate-mode world draws (glow motes, glass clouds, sky streaks).
 * Each draw sets every depth and blend switch it needs instead of trusting whatever the previous pass left:
 * another mod's particle sheet or render pass can leave depth testing off or the depth function changed
 * (one mod in the pack turns depth testing off after its particles and never back on), and a draw that
 * inherits that shows through walls. {@link #settle()} hands back the state the particle engine itself leaves,
 * with depth testing on, so a later careless draw is hidden behind walls rather than seen through them.
 */
public final class FxGlState {
    private FxGlState() {
    }

    /** Tests against the scene depth with the vanilla LEQUAL function; {@code write} sets the depth mask. */
    public static void depthTested(boolean write) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(write);
    }

    /** Additive light: source alpha scales the colour, the destination is kept whole. */
    public static void additive() {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
    }

    /** Plain alpha blending, as vanilla translucent geometry uses. */
    public static void translucent() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** Back to the particle engine's resting state: depth tested with LEQUAL and written, no blending, back faces culled. */
    public static void settle() {
        depthTested(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }
}
