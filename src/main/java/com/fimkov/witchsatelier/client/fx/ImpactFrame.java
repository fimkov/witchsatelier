package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.fx.FxConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.lang.reflect.Method;

/**
 * The ink flash (the client setting {@code impactFrames}): at a big moment, such as the shoes' gust out of a fall, the
 * picture is redrawn for an instant as a pen-and-ink illustration on paper (ink on the edges, hatching in the
 * shadows, a faint wash of colour) and fades back over two more beats, as a storybook page turning to its drawing.
 * <p>
 * It is timed by drawn frames, not ticks: each beat shows on at least one frame and for at least its time, so a slow
 * frame rate cannot skip it. Without a shader pack it reads the finished picture through a small core shader; with an
 * Iris shader pack it reads the pack's finished picture the same way (drawn as a GUI layer, after the pack's
 * composite), and falls back to a plain paper wash if the shader is missing. A GUI layer below all others, so it shows
 * even with the HUD hidden; at most one every two seconds.
 */
public final class ImpactFrame {
    private ImpactFrame() {}

    private static final int COOLDOWN = 40;
    private static final float[] INK = {0.13f, 0.10f, 0.12f};
    private static final float[] PAPER = {0.97f, 0.94f, 0.87f};
    /** The beats: how strong the drawing lies over the picture, and the least time each shows (ns). */
    private static final float[] MIX = {1f, 0.62f, 0.3f};
    private static final long[] HOLD = {90_000_000L, 50_000_000L, 50_000_000L};

    private static int beat = -1, beatFrames;
    private static long beatStart;
    private static int ticks, lastAt = -COOLDOWN;
    private static float[] accent = {0.25f, 0.72f, 0.54f};

    private static ShaderInstance shader;
    private static RenderTarget copy;

    /** Shows the flash from the next drawn frame on, unless turned off or one showed in the last two seconds. */
    public static boolean trigger(int accentRgb) {
        if (!FxConfig.impactFrames() || ticks - lastAt < COOLDOWN) return false;
        lastAt = ticks;
        beat = 0;
        beatFrames = 0;
        beatStart = -1;
        accent = new float[]{((accentRgb >> 16) & 255) / 255f, ((accentRgb >> 8) & 255) / 255f, (accentRgb & 255) / 255f};
        return true;
    }

    public static boolean showing() {
        return beat >= 0;
    }

    public static void onClientTick(ClientTickEvent.Post e) {
        ticks++;
    }

    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerBelowAll(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "impact_frame"), ImpactFrame::render);
    }

    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "impact_frame"), DefaultVertexFormat.POSITION), s -> shader = s);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        if (beat < 0) return;
        long now = System.nanoTime();
        if (beatStart < 0) beatStart = now;
        if (beatFrames > 0 && now - beatStart >= HOLD[beat]) {
            beatFrames = 0;
            beatStart = now;
            if (++beat >= MIX.length) {
                beat = -1;
                return;
            }
        }
        beatFrames++;
        float w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        g.flush();
        RenderSystem.disableDepthTest();
        if (shader != null) scene(m, w, h, MIX[beat]);
        else wash(m, w, h, MIX[beat]);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void scene(Matrix4f m, float w, float h, float mix) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            copy.setClearColor(0, 0, 0, 0);
        }
        if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        int was = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, was);

        shader.safeGetUniform("ScreenSize").set((float) main.width, (float) main.height);
        shader.safeGetUniform("Mix").set(mix);
        shader.safeGetUniform("Ink").set(INK[0], INK[1], INK[2]);
        shader.safeGetUniform("Paper").set(PAPER[0], PAPER[1], PAPER[2]);
        shader.safeGetUniform("Accent").set(accent[0], accent[1], accent[2]);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(m, 0, h, 0);
        b.addVertex(m, w, h, 0);
        b.addVertex(m, w, 0, 0);
        b.addVertex(m, 0, 0, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** Without the shader: a plain paper wash over the picture. */
    private static void wash(Matrix4f m, float w, float h, float mix) {
        float a = 0.7f * mix;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(m, 0, h, 0).setColor(PAPER[0], PAPER[1], PAPER[2], a);
        b.addVertex(m, w, h, 0).setColor(PAPER[0], PAPER[1], PAPER[2], a);
        b.addVertex(m, w, 0, 0).setColor(PAPER[0], PAPER[1], PAPER[2], a);
        b.addVertex(m, 0, 0, 0).setColor(PAPER[0], PAPER[1], PAPER[2], a);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static Method irisInstance, irisInUse;
    private static boolean irisLooked;

    /** True while an Iris shader pack draws the world (its API, looked up by reflection: Iris is not a dependency). */
    public static boolean shaderPackOn() {
        if (!ModList.get().isLoaded("iris")) return false;
        try {
            if (!irisLooked) {
                irisLooked = true;
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisInstance = api.getMethod("getInstance");
                irisInUse = api.getMethod("isShaderPackInUse");
            }
            if (irisInstance == null) return true;
            return (boolean) irisInUse.invoke(irisInstance.invoke(null));
        } catch (ReflectiveOperationException | LinkageError ex) {
            irisInstance = null;
            return true;
        }
    }
}
