package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * The first moments after a crossing. The far side seen through a window is drawn into the near side's frame: it ends
 * some thirty blocks off, and has the near side's clouds, light and shadows, or none. Stepping through changes all of
 * that from one frame to the next, and the change is seen as a blink. So the last picture before the crossing is kept,
 * laid over the first ones after it where each thing now stands (both are pictures of the same place, a step apart),
 * and let go: what is near in a moment, the distance a little slower.
 *
 * <p>While a crossing into another dimension is under way the client also draws frames in which she is nowhere yet: the
 * last whole picture stands in for those ({@link #freeze}).</p>
 */
final class CrossBlend {
    private CrossBlend() {}

    private static final long NEAR_MS = 220, FAR_MS = 450;
    /** A longer frame than this counts as this long: the change is spread over a few frames however long each takes. */
    private static final long FRAME_MS = 40;
    /** The last picture is let go at the latest this long after the crossing, whether the place is built or not. */
    private static final long WAIT_MS = 900;

    private static RawShader shader;
    private static int vao, vbo;

    /** A finished picture of the level, its depth, and the eye it was seen from. */
    private static final class Shot {
        RenderTarget target;
        Matrix4f viewProj;
        Vec3 eye;
        long at;

        void size(RenderTarget main) {
            if (target != null && target.width == main.width && target.height == main.height && target.isStencilEnabled() == main.isStencilEnabled()) return;
            target = make(main, target, true);
            eye = null;
        }
    }

    /** A target the size and kind of {@code main} in place of {@code old}; what is being drawn to stays so. */
    private static RenderTarget make(RenderTarget main, RenderTarget old, boolean depth) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (old != null) old.destroyBuffers();
        RenderTarget t = new TextureTarget(main.width, main.height, depth, Minecraft.ON_OSX);
        // depth is only copied between depths of one kind
        if (depth && main.isStencilEnabled()) t.enableStencil();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        return t;
    }

    /** {@code is} if it is of the size and kind of {@code main}, else a new one in its place. */
    static RenderTarget fitting(RenderTarget main, RenderTarget is, boolean depth) {
        return is != null && is.width == main.width && is.height == main.height && (!depth || is.isStencilEnabled() == main.isStencilEnabled()) ? is : make(main, is, depth);
    }

    /** Gives the pictures' memory back. */
    static void release() {
        clear();
        for (Shot s : new Shot[]{last, kept, NOW}) {
            if (s.target != null) s.target.destroyBuffers();
            s.target = null;
            s.eye = null;
        }
        if (whole != null) whole.destroyBuffers();
        whole = null;
        depthTaken = false;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    /** The picture of this frame or the last, and the one a crossing holds on to. */
    private static Shot last = new Shot(), kept = new Shot();
    /** The depth of the frame being drawn. */
    private static final Shot NOW = new Shot();
    private static RenderTarget whole;
    private static boolean wholeTaken;

    private static PortalFrame from, to;
    private static long startedMs, drawnMs, goneMs;
    private static boolean free;
    private static boolean depthTaken;

    private static final long HAND_MS = 400;
    private static int handLight, handFrom;
    private static long handSince;

    /** The light on her hands: it goes over into that of the place she came out at, and does not jump. */
    static int handLight(int light) {
        long ms = System.currentTimeMillis() - handSince;
        if (ms < HAND_MS) {
            float a = left(ms, HAND_MS);
            int block = Math.round((handFrom & 0xFFFF) * a + (light & 0xFFFF) * (1 - a));
            int sky = Math.round((handFrom >>> 16) * a + (light >>> 16) * (1 - a));
            light = sky << 16 | block;
        }
        return handLight = light;
    }

    static void register(RegisterShadersEvent e) {
        shader = RawShader.load(e.getResourceProvider(), shader, "windowway_blend", "Position");
    }

    static boolean active() {
        return from != null;
    }

    /**
     * She has just gone through {@code near} and comes out of {@code far}. With {@code waiting} the place round her may
     * not be here yet: the last picture is held until {@link #arrived}.
     */
    static void start(PortalFrame near, PortalFrame far, boolean waiting) {
        long now = System.currentTimeMillis();
        handFrom = handLight;
        handSince = now;
        from = to = null;
        if (last.eye == null || now - last.at > 10_000 || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        Shot s = kept;
        kept = last;
        last = s;
        last.eye = null;
        from = near;
        to = far;
        startedMs = now;
        drawnMs = now;
        goneMs = 0;
        free = !waiting;
    }

    /** The place she came out at is here: the last picture may go. */
    static void arrived() {
        free = true;
    }

    static void clear() {
        from = to = null;
        last.eye = kept.eye = null;
        wholeTaken = false;
    }

    /** Keeps the depth of the level just drawn, before the hand clears it. */
    static void depth(RenderLevelStageEvent e, boolean nearWindow) {
        depthTaken = false;
        if (!nearWindow && from == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        NOW.size(main);
        NOW.eye = e.getCamera().getPosition();
        NOW.viewProj = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        copy(main, NOW.target, GL11.GL_DEPTH_BUFFER_BIT);
        depthTaken = true;
    }

    /** The picture of the level is finished: lays the last one over it, and keeps it if she stands near a window. */
    static void finish(boolean nearWindow) {
        if (!depthTaken) return;
        depthTaken = false;
        if (from != null) {
            try {
                draw();
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.warn("windowway blend failed", t);
                from = null;
            }
        }
        if (!nearWindow) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        last.size(main);
        last.eye = NOW.eye;
        last.viewProj = NOW.viewProj;
        last.at = System.currentTimeMillis();
        copy(main, last.target, GL11.GL_COLOR_BUFFER_BIT);
        copy(NOW.target, last.target, GL11.GL_DEPTH_BUFFER_BIT);
    }

    /** Keeps the whole finished frame, gui and hand and all, to stand in while she is nowhere. */
    static void keepWhole() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (whole == null || whole.width != main.width || whole.height != main.height) {
            whole = make(main, whole, false);
        }
        copy(main, whole, GL11.GL_COLOR_BUFFER_BIT);
        wholeTaken = true;
    }

    /** Shows the last whole frame again in place of the one just drawn. */
    static void freeze() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (wholeTaken && whole.width == main.width && whole.height == main.height) copy(whole, main, GL11.GL_COLOR_BUFFER_BIT);
    }

    static void copy(RenderTarget a, RenderTarget b, int what) {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, a.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, b.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, a.width, a.height, 0, 0, b.width, b.height, what, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
    }

    private static float left(long ms, long span) {
        double x = Math.max(0, Math.min(1, ms / (double) span));
        return (float) (1 - x * x * (3 - 2 * x));
    }

    private static void draw() {
        long now = System.currentTimeMillis();
        if (now - startedMs > WAIT_MS) free = true;
        if (free) goneMs += Math.min(FRAME_MS, now - drawnMs);
        drawnMs = now;
        long since = goneMs;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (since >= FAR_MS || shader == null || kept.eye == null || kept.target.width != main.width || kept.target.height != main.height) {
            from = to = null;
            return;
        }
        // a place seen from the eye now, as it lay round the eye then: back through the pair of windows
        Vec3 o = PortalFrame.mapPoint(to, from, NOW.eye).subtract(kept.eye);
        Matrix4f toPrev = new Matrix4f().translation((float) o.x, (float) o.y, (float) o.z).rotate(PortalFrame.rotation(to, from));
        Vec3 c = from.center().subtract(kept.eye), n = from.n();
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
        }
        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferUploader.invalidate();
        shader.use();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            matrix(stack, "InvViewProj", new Matrix4f(NOW.viewProj).invert());
            matrix(stack, "ToPrev", toPrev);
            matrix(stack, "PrevViewProj", kept.viewProj);
            matrix(stack, "InvPrevViewProj", new Matrix4f(kept.viewProj).invert());
        }
        GL20.glUniform2f(shader.uniform("ScreenSize"), main.width, main.height);
        GL20.glUniform3f(shader.uniform("Center"), (float) c.x, (float) c.y, (float) c.z);
        GL20.glUniform3f(shader.uniform("Normal"), (float) n.x, (float) n.y, (float) n.z);
        GL20.glUniform1f(shader.uniform("Radius"), (float) (from.discRadius() * 0.98));
        GL20.glUniform1f(shader.uniform("Near"), left(since, NEAR_MS));
        GL20.glUniform1f(shader.uniform("Far"), left(since, FAR_MS));
        GL20.glUniform1i(shader.uniform("Depth"), 0);
        GL20.glUniform1i(shader.uniform("Prev"), 1);
        GL20.glUniform1i(shader.uniform("PrevDepth"), 2);
        int[] textures = {NOW.target.getDepthTextureId(), kept.target.getColorTextureId(), kept.target.getDepthTextureId()};
        int[] were = new int[3];
        for (int i = 2; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            were[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager._bindTexture(textures[i]);
        }
        GL30.glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1, -1, 0, 3, -1, 0, -1, 3, 0}, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL30.glBindVertexArray(0);
        for (int i = 2; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(were[i]);
        }
        GlStateManager._glUseProgram(0);
        BufferUploader.invalidate();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void matrix(MemoryStack stack, String name, Matrix4f m) {
        GL20.glUniformMatrix4fv(shader.uniform(name), false, m.get(stack.mallocFloat(16)));
    }
}
