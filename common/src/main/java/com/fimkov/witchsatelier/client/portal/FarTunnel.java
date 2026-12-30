package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * The endless corridor of two windows that face each other. Inside a far side seen inside a far side, a window of the
 * same pair shows up again, and inside that one again, without end. Drawing them all would cost a far side each; as
 * in mirror games, the deepest one instead shows the picture last seen through the window she looks through, fitted
 * into its disc and a little darker. That picture holds the corridor itself, so the next frame shows it one step
 * deeper, and so on: an endless corridor for the price of one textured disc.
 */
final class FarTunnel {
    private FarTunnel() {}

    /** How much darker each step of the corridor is. */
    private static final float DIM = 0.82f;

    private static RawShader shader;
    private static int vao, vbo, texture = -1, texW, texH;
    /** The box last copied (in the viewport's pixels), and the frame it was copied in. */
    private static int bx0, by0, bx1, by1;
    private static long copiedAt = Long.MIN_VALUE;
    private static long frame;
    /** The opening whose picture is wanted for the next frame, set while drawing this one. */
    private static FarSide.Opening wanted;

    /** Built while the game loads its shaders (see {@link RawShader}). */
    static void register(RegisterShadersEvent e) {
        shader = RawShader.load(e.getResourceProvider(), shader, "windowway_tunnel", "Position", "UV");
    }

    /**
     * Draws a window seen again in the corridor (its middle {@code c} and rim, relative to the eye) with the picture
     * last seen through {@code top}, which is copied again at the end of this frame. False when there is no picture yet:
     * the caller draws the plain disc then.
     */
    static boolean draw(Vec3 c, Vec3[] rim, FarSide.Opening top) {
        wanted = top;
        if (shader == null || texture < 0 || frame - copiedAt > 2 || bx1 <= bx0 || by1 <= by0) return false;
        int[] vp = top.vp;
        Matrix4f viewProj = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix());
        int n = rim.length;
        float[] sx = new float[n + 1], sy = new float[n + 1];
        Vector4f q = new Vector4f();
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (int i = 0; i <= n; i++) {
            Vec3 p = i == n ? c : rim[i];
            viewProj.transform(q.set((float) p.x, (float) p.y, (float) p.z, 1f));
            if (q.w <= 1e-4f) return false;
            sx[i] = (q.x / q.w * 0.5f + 0.5f) * vp[2];
            sy[i] = (q.y / q.w * 0.5f + 0.5f) * vp[3];
            if (i < n) {
                x0 = Math.min(x0, sx[i]); x1 = Math.max(x1, sx[i]);
                y0 = Math.min(y0, sy[i]); y1 = Math.max(y1, sy[i]);
            }
        }
        if (x1 - x0 < 2 || y1 - y0 < 2) return false;
        // the disc's box on screen now takes the box the picture was copied from
        float[] verts = new float[n * 3 * 5];
        int k = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            for (int idx : new int[]{n, i, j}) {
                Vec3 p = idx == n ? c : rim[idx];
                float u = (bx0 + (sx[idx] - x0) / (x1 - x0) * (bx1 - bx0)) / texW;
                float v = (by0 + (sy[idx] - y0) / (y1 - y0) * (by1 - by0)) / texH;
                verts[k++] = (float) p.x; verts[k++] = (float) p.y; verts[k++] = (float) p.z;
                verts[k++] = u; verts[k++] = v;
            }
        }
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
        }
        Minecraft mc = Minecraft.getInstance();
        boolean packTarget = FarSide.bindLevelTarget();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        BufferUploader.invalidate();
        shader.use();
        try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            GL20.glUniformMatrix4fv(shader.uniform("ProjMat"), false, RenderSystem.getProjectionMatrix().get(stack.mallocFloat(16)));
            GL20.glUniformMatrix4fv(shader.uniform("ModelViewMat"), false, RenderSystem.getModelViewMatrix().get(stack.mallocFloat(16)));
        }
        GL20.glUniform1i(shader.uniform("Prev"), 0);
        GL20.glUniform1f(shader.uniform("Dim"), DIM);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);
        GL30.glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 20, 0);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 20, 12);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, n * 3);
        GL30.glBindVertexArray(0);
        GlStateManager._glUseProgram(0);
        BufferUploader.invalidate();
        RenderSystem.enableCull();
        if (packTarget) mc.getMainRenderTarget().bindWrite(false);
        return true;
    }

    /**
     * Copies the picture of the opening wanted this frame from the finished image, for the next frame's corridor. Called
     * once a frame where {@link FarAtmosphere} draws: the image is finished there, without the hand where it can be.
     */
    static void capture() {
        frame++;
        FarSide.Opening o = wanted;
        wanted = null;
        if (o == null) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        int[] vp = o.vp;
        if (texture < 0) texture = GlStateManager._genTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);
        if (texW != main.width || texH != main.height) {
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_BORDER);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_BORDER);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, main.width, main.height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, null);
            texW = main.width;
            texH = main.height;
        }
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        int ax = Math.max(0, o.x0), ay = Math.max(0, o.y0), cx = Math.min(texW, o.x1), cy = Math.min(texH, o.y1);
        if (cx > ax && cy > ay) {
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, ax, ay, vp[0] + ax, vp[1] + ay, cx - ax, cy - ay);
            bx0 = ax; by0 = ay; bx1 = cx; by1 = cy;
            copiedAt = frame;
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
    }
}
