package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/**
 * The taken witch's sight going out at the rite like an old television switched off, and coming back: the picture
 * brightens and squeezes to a glowing line, the line draws in to a point, the point fades; it stays dark while the
 * knights go; then the picture opens again from a line, dim at first, slowly.
 * <p>
 * Drawn over the finished frame: the frame is copied aside and drawn back squeezed. Timed by the rite scene's clock.
 */
public final class TvOff {
    private TvOff() {}

    /** Seconds the picture takes to go out, stays dark, and takes to come back. */
    public static final float OFF = 0.8f, DARK = 1.5f, BACK = 2.6f;

    private static boolean listening, active;
    private static TextureTarget copy;

    /** Starts the switching off, if it is not on already; its time is the scene's clock from the rite. */
    public static void start(float since) {
        if (active) return;
        active = true;
        if (!listening) {
            listening = true;
            Events.on(EventPriority.HIGH, RenderFrameEvent.Post.class, TvOff::onFramePost);
        }
    }

    public static boolean active() {
        return active;
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static void onFramePost(RenderFrameEvent.Post e) {
        if (!active) return;
        float k = RiteScene.clock() - RiteScene.ERASE;
        if (k > OFF + DARK + BACK || k < 0) {
            active = false;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        if (copy == null || copy.width != w || copy.height != h) {
            if (copy != null) copy.destroyBuffers();
            copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        }
        // the frame as drawn, set aside
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);

        Matrix4f projBefore = RenderSystem.getProjectionMatrix();
        VertexSorting sortBefore = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -1, 1), VertexSorting.ORTHOGRAPHIC_Z);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();

        rect(0, 0, w, h, 0, 0, 0, 1);
        if (k < OFF) off(k / OFF, w, h);
        else if (k > OFF + DARK) back((k - OFF - DARK) / BACK, w, h);
        scanlines(w, h, k < OFF ? 0.5f : k > OFF + DARK ? 0.5f * (1 - ease((k - OFF - DARK) / BACK)) : 0);

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projBefore, sortBefore);
    }

    /** Going out, {@code k} from 0 to 1: squeezed to a bright line, the line drawn in to a point, the point fading. */
    private static void off(float k, int w, int h) {
        if (k < 0.45f) {
            float f = ease(k / 0.45f);
            float sh = Math.max(3, h * (float) Math.pow(1 - f, 2.2));
            float y0 = (h - sh) / 2;
            picture(0, y0, w, sh, 1 + 1.6f * f, 1 - 0.7f * f);
            glow(0, h / 2f - sh / 2 - 6, w, sh + 12, 0.47f * f);
        } else if (k < 0.75f) {
            float f = ease((k - 0.45f) / 0.3f);
            float lw = Math.max(6, w * (1 - f) * (1 - f));
            glow((w - lw) / 2 - 10, h / 2f - 10, lw + 20, 20, 0.55f);
            rect((w - lw) / 2, h / 2f - 2, lw, 4, 0.98f, 0.99f, 1, 1);
        } else {
            float f = (k - 0.75f) / 0.25f;
            float r = 6 * (1 - f), a = 1 - f;
            if (r > 0.5f) {
                glow(w / 2f - 4 * r, h / 2f - 4 * r, 8 * r, 8 * r, 0.5f * a);
                rect(w / 2f - r, h / 2f - r, 2 * r, 2 * r, a, a, a, 1);
            }
        }
    }

    /** Coming back, {@code k} from 0 to 1: a dim line opening slowly into the picture, brightening as it opens. */
    private static void back(float k, int w, int h) {
        float f = ease(k);
        float sh = Math.max(2, h * (float) Math.pow(f, 0.8));
        float bright = 0.15f + 0.85f * ease((k - 0.15f) / 0.85f);
        picture(0, (h - sh) / 2, w, sh, bright, 0.4f + 0.6f * f);
        if (k < 0.35f) glow(0, (h - sh) / 2 - 4, w, sh + 8, 0.2f * (1 - k / 0.35f));
    }

    /** The set-aside frame drawn into this rectangle, its light scaled by {@code bright}, its colour by {@code colour}. */
    private static void picture(float x, float y, float w, float h, float bright, float colour) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.disableBlend();
        // the colour goes towards grey as the picture brightens (as the mock's: less colour, more light)
        float c = Mth.clamp(bright, 0, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(x, y + h, 0).setUv(0, 0).setColor(c, c, c, 1);
        b.addVertex(x + w, y + h, 0).setUv(1, 0).setColor(c, c, c, 1);
        b.addVertex(x + w, y, 0).setUv(1, 1).setColor(c, c, c, 1);
        b.addVertex(x, y, 0).setUv(0, 1).setColor(c, c, c, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        // the brightening past full: added white light, washing the colour out
        if (bright > 1) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            float add = Mth.clamp((bright - 1) * 0.6f + (1 - colour) * 0.3f, 0, 1);
            rect(x, y, w, h, 1, 1, 1, add);
            RenderSystem.defaultBlendFunc();
        }
    }

    /** A soft glow: rectangles of falling light out from this one. */
    private static void glow(float x, float y, float w, float h, float strength) {
        if (strength <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        for (int i = 6; i >= 1; i--) {
            float g = i * 5;
            rect(x - g, y - g, w + 2 * g, h + 2 * g, 0.55f, 0.59f, 0.67f, strength * 0.12f);
        }
        RenderSystem.defaultBlendFunc();
    }

    /** Dark lines every third row, as an old screen's. */
    private static void scanlines(int w, int h, float k) {
        if (k <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float a = 0.35f * k;
        for (int y = 0; y < h; y += 3) {
            b.addVertex(0, y + 1, 0).setColor(0, 0, 0, a);
            b.addVertex(w, y + 1, 0).setColor(0, 0, 0, a);
            b.addVertex(w, y, 0).setColor(0, 0, 0, a);
            b.addVertex(0, y, 0).setColor(0, 0, 0, a);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void rect(float x, float y, float w, float h, float r, float g, float bl, float a) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (a < 1) RenderSystem.enableBlend();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(x, y + h, 0).setColor(r, g, bl, a);
        b.addVertex(x + w, y + h, 0).setColor(r, g, bl, a);
        b.addVertex(x + w, y, 0).setColor(r, g, bl, a);
        b.addVertex(x, y, 0).setColor(r, g, bl, a);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }
}
