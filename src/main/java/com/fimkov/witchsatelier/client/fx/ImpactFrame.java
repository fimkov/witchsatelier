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
import net.minecraft.util.RandomSource;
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
 * Anime impact frames: two drawings, one tick each, over the whole screen at a big moment. Frame A is a negative
 * (dark field, lit shapes and speed lines in paper), frame B the paper field with ink shapes, ink speed lines and the
 * element's colour as the one accent; then straight back to colour.
 * <p>
 * Without a shader pack it reads the finished picture through a small core shader (two tones split on brightness,
 * ink edges). With an Iris shader pack on, it does not touch the pack's picture: a flat tone over the screen and the
 * speed lines (the overlay fallback). It is a GUI layer below all others, so it shows even with the HUD hidden,
 * and it is drawn after Iris has finished its composite.
 * <p>
 * The client setting {@code impactFrames} turns it off; at most one pair every two seconds.
 */
public final class ImpactFrame {
    private ImpactFrame() {}

    private static final int COOLDOWN = 40;
    private static final float[] INK = {0.07f, 0.06f, 0.09f};
    private static final float[] PAPER = {0.96f, 0.93f, 0.86f};

    private static int frame = -1;
    private static boolean armed;
    private static int ticks, lastAt = -COOLDOWN;
    private static float[] accent = {0.25f, 0.72f, 0.54f};
    private static long seed;

    private static ShaderInstance shader;
    private static RenderTarget copy;

    /** Shows the pair from the next tick on, unless turned off or one showed in the last two seconds. */
    public static boolean trigger(int accentRgb) {
        if (!FxConfig.impactFrames() || ticks - lastAt < COOLDOWN) return false;
        lastAt = ticks;
        frame = 0;
        armed = true;
        seed = RandomSource.create().nextLong();
        accent = new float[]{((accentRgb >> 16) & 255) / 255f, ((accentRgb >> 8) & 255) / 255f, (accentRgb & 255) / 255f};
        return true;
    }

    public static boolean showing() {
        return frame >= 0;
    }

    public static void onClientTick(ClientTickEvent.Post e) {
        ticks++;
        if (armed) { armed = false; return; }
        if (frame >= 0 && ++frame > 1) frame = -1;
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
        if (frame < 0 || armed) return;
        boolean negative = frame == 0;
        float w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        g.flush();
        RenderSystem.disableDepthTest();
        if (shader != null && !shaderPackOn()) scene(m, w, h, negative);
        else flat(m, w, h, negative);
        lines(m, w, h, negative);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void scene(Matrix4f m, float w, float h, boolean negative) {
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
        shader.safeGetUniform("Negative").set(negative ? 1f : 0f);
        shader.safeGetUniform("Ink").set(INK[0], INK[1], INK[2]);
        shader.safeGetUniform("Paper").set(PAPER[0], PAPER[1], PAPER[2]);
        shader.safeGetUniform("Accent").set(accent[0], accent[1], accent[2]);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(m, 0, h, 0);
        b.addVertex(m, w, h, 0);
        b.addVertex(m, w, 0, 0);
        b.addVertex(m, 0, 0, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** The overlay fallback under a shader pack: one flat tone over the pack's picture. */
    private static void flat(Matrix4f m, float w, float h, boolean negative) {
        float[] c = negative ? INK : PAPER;
        float a = negative ? 0.8f : 0.72f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(m, 0, h, 0).setColor(c[0], c[1], c[2], a);
        b.addVertex(m, w, h, 0).setColor(c[0], c[1], c[2], a);
        b.addVertex(m, w, 0, 0).setColor(c[0], c[1], c[2], a);
        b.addVertex(m, 0, 0, 0).setColor(c[0], c[1], c[2], a);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /**
     * Bold radial speed lines, as ink strokes are drawn: each one from beyond the screen edge toward a clear middle,
     * kinked at two joints, widest at the edge and tapering to a point, uneven in width and reach, with a few very
     * bold ones; each of the two frames throws its own set.
     */
    private static void lines(Matrix4f m, float w, float h, boolean negative) {
        float[] c = negative ? PAPER : INK;
        RandomSource r = RandomSource.create(seed + (negative ? 0 : 7919));
        float cx = w / 2, cy = h / 2;
        float far = (float) Math.hypot(w, h) * 0.62f, clear = Math.min(w, h) * 0.26f, unit = Math.min(w, h) / 100f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int n = 46, joints = 3;
        for (int i = 0; i < n; i++) {
            double a = (i + r.nextFloat() * 0.9) * Math.PI * 2 / n;
            float inner = clear * (0.75f + r.nextFloat() * 1.3f);
            float half = unit * (0.35f + r.nextFloat() * 1.1f) * (r.nextInt(6) == 0 ? 2.8f : 1);
            float px = 0, py = 0, pw = 0;
            for (int k = 0; k <= joints; k++) {
                float t = (float) k / joints;
                float rad = far + (inner - far) * t;
                double ang = a + (k == 0 || k == joints ? 0 : (r.nextFloat() - 0.5f) * 0.035f);
                float x = cx + (float) Math.cos(ang) * rad, y = cy + (float) Math.sin(ang) * rad;
                float hw = half * (1 - t) * (1 - t * 0.3f);
                if (k > 0) {
                    // across the line, at right angles to the ray
                    float nx = (float) -Math.sin(a), ny = (float) Math.cos(a);
                    tri(b, m, px - nx * pw, py - ny * pw, px + nx * pw, py + ny * pw, x + nx * hw, y + ny * hw, c);
                    tri(b, m, px - nx * pw, py - ny * pw, x + nx * hw, y + ny * hw, x - nx * hw, y - ny * hw, c);
                }
                px = x;
                py = y;
                pw = hw;
            }
        }
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
    }

    private static void tri(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float[] c) {
        b.addVertex(m, x0, y0, 0).setColor(c[0], c[1], c[2], 1f);
        b.addVertex(m, x1, y1, 0).setColor(c[0], c[1], c[2], 1f);
        b.addVertex(m, x2, y2, 0).setColor(c[0], c[1], c[2], 1f);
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
