package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

public final class WitchRenderTypes extends RenderType {
    public static final RenderType CLOUD = create("witchsatelier_cloud", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS,
            1024, false, true, CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                            WitchsAtelier.MODID, "textures/fx/lift_cloud.png"), true, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /**
     * Additive light that never writes depth: the sum is the same in any order, so its quads are not sorted by
     * distance on upload (sorting thousands of ring and beam quads each frame cost more than drawing them).
     */
    public static final RenderType GLOW = create("witchsatelier_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            4096, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    private static final java.util.Map<ResourceLocation, RenderType> LIGHT_TEX = new java.util.HashMap<>();

    /**
     * Additive textured light, depth tested but never written: for things drawn in light, as the Stranger's
     * illusions and the lit stones' bloom, which brighten what is behind them rather than cover it.
     */
    public static RenderType lightTex(ResourceLocation texture) {
        return LIGHT_TEX.computeIfAbsent(texture, t -> create("witchsatelier_light_tex", DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 1024, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new TextureStateShard(t, false, false))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)));
    }

    public static final RenderType VEIL = create("witchsatelier_veil", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            4096, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /**
     * Dark and light laid over one another in the order they are given: one buffer, never sorted. Iris gathers the buffers of a
     * frame and draws them in an order of its own, which put the dark of the labyrinth's arch over the light in it.
     */
    public static final RenderType LAYERS = create("witchsatelier_layers", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            4096, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /**
     * {@link #GLOW} and {@link #VEIL} drawn with the lightning shader. They look the same without a shader pack, but
     * Iris draws the lightning shader as light, where it draws the plain colour shader as a solid surface: the flight
     * trail's soft-edged lines turned into flat bright blocks under Photon. Photon draws lightning white.
     */
    public static final RenderType GLOW_LIT = create("witchsatelier_glow_lit", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            4096, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    public static final RenderType VEIL_LIT = create("witchsatelier_veil_lit", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            4096, false, true, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false));

    /**
     * Additive glow motes. The particle engine turns depth testing on once per pass, then runs every sheet's
     * {@code begin} in turn, so a sheet drawn earlier in the same pass (the pack's other mods add their own) can
     * leave depth testing off or the depth function changed; this sheet sets its whole depth and blend state
     * itself. It does not set the shader: the engine sets it just before {@code begin}, and under Iris that is
     * the shader pack's translucent particle program, which a second call here would replace with the opaque one.
     */
    public static final ParticleRenderType GLOW_PARTICLES = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator t, TextureManager tm) {
            FxGlState.depthTested(true);
            FxGlState.additive();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            return t.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        /** Drawn with the translucent particles, after translucent terrain (NeoForge and Iris both split on this). */
        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "witchsatelier:glow";
        }
    };

    /**
     * The Drawn style's ink strokes: plain alpha blending over opaque flat-coloured ribbons, depth tested and
     * written, so a stroke hides what is behind it as a cutout does and its dark ink edge survives (an additive sheet
     * cannot darken). Like {@link #GLOW_PARTICLES} it sets its own depth and blend state and leaves the shader to
     * the engine (under Iris, the shader pack's particle program), and it is drawn in the translucent pass.
     */
    public static final ParticleRenderType CEL_PARTICLES = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator t, TextureManager tm) {
            FxGlState.depthTested(true);
            FxGlState.translucent();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            return t.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "witchsatelier:ink";
        }
    };

    /**
     * The soft light under the Drawn style's glyph lines, sparkles and flames: additive, depth tested but never
     * written (a clear fringe must not hide what lies behind it), drawn with the translucent particles.
     */
    public static final ParticleRenderType HALO_PARTICLES = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator t, TextureManager tm) {
            FxGlState.depthTested(false);
            FxGlState.additive();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            return t.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "witchsatelier:halo";
        }
    };

    /**
     * A wash of haze ({@link HazeParticle}): plain alpha blending, depth tested but never written, so a wash never
     * hides the strokes behind it; drawn with the translucent particles.
     */
    public static final ParticleRenderType HAZE_PARTICLES = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator t, TextureManager tm) {
            FxGlState.depthTested(false);
            FxGlState.translucent();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            return t.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "witchsatelier:haze";
        }
    };

    private WitchRenderTypes(String name, VertexFormat fmt, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                             Runnable setup, Runnable clear) {
        super(name, fmt, mode, size, crumbling, sort, setup, clear);
    }
}
