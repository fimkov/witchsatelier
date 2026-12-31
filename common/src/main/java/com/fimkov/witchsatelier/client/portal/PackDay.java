package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * The pale light and the haze of the labyrinth for those who play with a shader pack. A pack takes the place for the Nether, and
 * many give that a dim light and a dark fog of their own whatever the game asks for. So its finished picture is lifted to the
 * brightness it has without a pack, as far as it is short of that, and the haze is laid over it by its depth.
 */
public final class PackDay {
    private PackDay() {}

    private static RawShader day, meter;
    private static int vao, vbo;
    private static RenderTarget scene, depth, level;
    private static long last;

    public static void register(RegisterShadersEvent e) {
        day = RawShader.load(e.getResourceProvider(), day, "labyrinth_day", "Position");
        meter = RawShader.load(e.getResourceProvider(), meter, "labyrinth_meter", "Position");
    }

    /** {@code want} is how bright what stands about is to be, {@code much} fades all of it, and the haze is {@code colour} from there to there. */
    public static void draw(RenderLevelStageEvent e, float[] colour, float from, float to, float want, float much) {
        if (day == null || meter == null || much < 0.01f) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        scene = CrossBlend.fitting(main, scene, false);
        depth = CrossBlend.fitting(main, depth, true);
        CrossBlend.copy(main, scene, GL11.GL_COLOR_BUFFER_BIT);
        CrossBlend.copy(main, depth, GL11.GL_DEPTH_BUFFER_BIT);
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
        }
        long now = System.nanoTime();
        float dt = (now - last) / 1e9f;
        last = now;
        boolean fresh = level == null || dt > 1;
        if (level == null) {
            level = new TextureTarget(1, 1, false, Minecraft.ON_OSX);
            // finer than a picture's colours, or it would stop short of what it follows
            GlStateManager._bindTexture(level.getColorTextureId());
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, 1, 1, 0, GL11.GL_RGBA, GL11.GL_FLOAT, null);
            GlStateManager._bindTexture(0);
        }
        Matrix4f back = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).invert();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferUploader.invalidate();
        int[] textures = {scene.getColorTextureId(), depth.getDepthTextureId(), level.getColorTextureId()}, were = new int[3];
        for (int i = 2; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            were[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager._bindTexture(i == 2 ? 0 : textures[i]);
        }

        level.bindWrite(true);
        // a pack may leave these otherwise than the game believes them to be, and then it would not set them
        boolean blended = GL11.glIsEnabled(GL11.GL_BLEND);
        int[] ways = {GL14.GL_BLEND_SRC_RGB, GL14.GL_BLEND_DST_RGB, GL14.GL_BLEND_SRC_ALPHA, GL14.GL_BLEND_DST_ALPHA, GL20.GL_BLEND_EQUATION_RGB, GL20.GL_BLEND_EQUATION_ALPHA};
        for (int i = 0; i < ways.length; i++) ways[i] = GL11.glGetInteger(ways[i]);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        meter.use();
        common(meter, back);
        GL20.glUniform1f(meter.uniform("Rate"), fresh ? 1 : 1 - (float) Math.exp(-dt * 2.5));
        fill();

        main.bindWrite(true);
        GL11.glDisable(GL11.GL_BLEND);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(textures[2]);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        day.use();
        common(day, back);
        GL20.glUniform1i(day.uniform("Meter"), 2);
        GL20.glUniform2f(day.uniform("ScreenSize"), main.width, main.height);
        GL20.glUniform3f(day.uniform("Colour"), colour[0], colour[1], colour[2]);
        GL20.glUniform2f(day.uniform("Haze"), from, to);
        GL20.glUniform1f(day.uniform("Want"), want);
        GL20.glUniform1f(day.uniform("Much"), much);
        fill();

        GL14.glBlendFuncSeparate(ways[0], ways[1], ways[2], ways[3]);
        GL20.glBlendEquationSeparate(ways[4], ways[5]);
        if (blended) GL11.glEnable(GL11.GL_BLEND);
        GL30.glBindVertexArray(0);
        for (int i = 2; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(were[i]);
        }
        GlStateManager._glUseProgram(0);
        BufferUploader.invalidate();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void common(RawShader s, Matrix4f back) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GL20.glUniformMatrix4fv(s.uniform("InvViewProj"), false, back.get(stack.mallocFloat(16)));
        }
        GL20.glUniform1i(s.uniform("Scene"), 0);
        GL20.glUniform1i(s.uniform("Depth"), 1);
    }

    private static void fill() {
        GL30.glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1, -1, 0, 3, -1, 0, -1, 3, 0}, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
        GlStateManager._colorMask(true, true, true, false);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._colorMask(true, true, true, true);
    }

    /** Out of the labyrinth nothing of it is kept. */
    public static void release() {
        for (RenderTarget t : new RenderTarget[]{scene, depth, level}) if (t != null) t.destroyBuffers();
        scene = depth = level = null;
    }
}
