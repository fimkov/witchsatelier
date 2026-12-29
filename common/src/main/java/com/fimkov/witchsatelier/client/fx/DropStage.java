package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.portal.RawShader;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.util.function.BiConsumer;

/**
 * Where {@link DropScene} is put on: a stage of its own that has nothing of the level in it, neither its camera nor its light. Figures
 * and city are drawn into pictures aside and laid over the finished frame by two programs of the mod's own, so a shader pack, which is
 * done by then, has no part in it.
 */
final class DropStage {
    private DropStage() {}

    private static RawShader figure, city;
    private static TextureTarget front, back;
    private static int vao, vbo;

    static final float NEAR = 0.05f, FAR = 60, CITY_NEAR = 1, CITY_FAR = 2400;

    static void shaders(RegisterShadersEvent e) {
        figure = RawShader.load(e.getResourceProvider(), figure, "drop_picture", "drop_figure", new String[]{"Position"});
        city = RawShader.load(e.getResourceProvider(), city, "drop_picture", "drop_city", new String[]{"Position"});
    }

    static void close() {
        for (TextureTarget t : new TextureTarget[]{front, back}) if (t != null) t.destroyBuffers();
        front = back = null;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    static float aspect() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        return main.width / (float) main.height;
    }

    /** From where, at what, what is up, and how wide. */
    record Eye(Vector3f at, Vector3f to, Vector3f up, float fov) {
        Matrix4f view() {
            return new Matrix4f().lookAt(at, to, up);
        }

        Matrix4f lens(float near, float far) {
            return new Matrix4f().perspective(fov * Mth.DEG_TO_RAD, aspect(), near, far);
        }

        /** How many pixels of a picture so high a block takes up that is one block off. */
        float focal(float height) {
            return height / (2 * (float) Math.tan(fov * Mth.DEG_TO_RAD / 2));
        }

        /** Where that is in the picture: from the middle, 1 is half the picture's height. */
        Vector3f project(Vector3f p) {
            Vector4f q = lens(NEAR, FAR).mul(view()).transform(new Vector4f(p, 1));
            return new Vector3f(q.x / q.w * aspect(), q.y / q.w, q.w);
        }
    }

    /** Everything as it was, whatever is done in between. */
    static void aside(Runnable what) {
        RenderSystem.backupProjectionMatrix();
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        try {
            what.run();
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            FxGlState.settle();
        }
    }

    /** The pictures aside made ahead of the first that needs them. */
    static void warm() {
        front = sized(front, fine());
        back = sized(back, 1);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Twice as fine as the screen where there is room for it: edges want to be smooth. */
    private static float fine() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        return Mth.clamp(Mth.sqrt(10e6f / (main.width * (float) main.height)), 1, 2);
    }

    private static TextureTarget sized(TextureTarget t, float k) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = Math.round(main.width * k), h = Math.round(main.height * k);
        if (t != null && t.width == w && t.height == h) return t;
        if (t != null) t.destroyBuffers();
        t = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        t.setFilterMode(GL11.GL_LINEAR);
        t.setClearColor(0, 0, 0, 0);
        return t;
    }

    private static void look(Eye eye, float near, float far) {
        RenderSystem.setProjectionMatrix(eye.lens(near, far), VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.identity();
        mv.mul(eye.view());
        RenderSystem.applyModelViewMatrix();
    }

    /** How figures are laid over the picture. */
    static final class Look {
        float gold, warm, cold = 1, rim = 1, haze, expose = 1.25f, alpha = 1;
        boolean plain;
        /** Where the light comes from in the dark, as the picture has it: to the right, up, towards us. */
        final Vector3f light = new Vector3f(0.35f, 1, -0.35f);
    }

    /** Draws figures from there, lit from {@code sun} and a little from everywhere, and lays them over the frame. */
    static void figures(Eye eye, Vector3f sun, Look look, BiConsumer<PoseStack, MultiBufferSource.BufferSource> what) {
        if (figure == null || look.alpha <= 0.003f) return;
        front = sized(front, fine());
        front.clear(Minecraft.ON_OSX);
        front.bindWrite(true);
        look(eye, NEAR, FAR);
        FogRenderer.setupNoFog();
        FxGlState.settle();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Vector3f s = new Vector3f(sun).normalize();
        RenderSystem.setShaderLights(s, new Vector3f(-s.x * 0.4f, 0.8f, -s.z * 0.4f).normalize());
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        try {
            what.accept(new PoseStack(), buffers);
        } finally {
            buffers.endBatch();
            Lighting.setupLevel();
        }
        lay(figure, front, () -> {
            set(figure, "Near", NEAR);
            set(figure, "Far", FAR);
            set(figure, "Focal", eye.focal(Minecraft.getInstance().getMainRenderTarget().height));
            set(figure, "Gold", look.gold);
            set(figure, "Warm", look.warm);
            set(figure, "Cold", look.cold);
            set(figure, "Rim", look.rim);
            set(figure, "Haze", look.haze);
            set(figure, "Expose", look.expose);
            set(figure, "Plain", look.plain ? 1 : 0);
            GL20.glUniform3f(figure.uniform("Light"), look.light.x, look.light.y, look.light.z);
            set(figure, "Alpha", look.alpha);
        });
    }

    /** The city from there, so far out of focus. */
    static void city(Eye eye, DropCity town, float blur) {
        if (city == null) return;
        back = sized(back, 1);
        back.clear(Minecraft.ON_OSX);
        back.bindWrite(true);
        look(eye, CITY_NEAR, CITY_FAR);
        FxGlState.settle();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        town.draw(eye.view(), eye.lens(CITY_NEAR, CITY_FAR));
        Matrix4f to = eye.lens(CITY_NEAR, CITY_FAR).mul(eye.view().setTranslation(0, 0, 0)).invert();
        lay(city, back, () -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                GL20.glUniformMatrix4fv(city.uniform("Back"), false, to.get(stack.mallocFloat(16)));
            }
            set(city, "Blur", blur);
        });
    }

    private static void set(RawShader s, String name, float v) {
        GL20.glUniform1f(s.uniform(name), v);
    }

    /** One picture over the whole frame by that program. */
    private static void lay(RawShader s, RenderTarget from, Runnable uniforms) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(true);
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferUploader.invalidate();
        s.use();
        uniforms.run();
        GL20.glUniform2f(s.uniform("Screen"), main.width, main.height);
        GL20.glUniform1i(s.uniform("Color"), 0);
        GL20.glUniform1i(s.uniform("Depth"), 1);
        int[] pictures = {from.getColorTextureId(), from.getDepthTextureId()}, were = new int[2];
        for (int i = 1; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            were[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager._bindTexture(pictures[i]);
            // a sampler object left on the unit would have its say instead of the picture's own filter
            if (org.lwjgl.opengl.GL.getCapabilities().glBindSampler != 0) org.lwjgl.opengl.GL33.glBindSampler(i, 0);
        }
        GL30.glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1, -1, 0, 3, -1, 0, -1, 3, 0}, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL30.glBindVertexArray(0);
        for (int i = 1; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(were[i]);
        }
        GlStateManager._glUseProgram(0);
        BufferUploader.invalidate();
        RenderSystem.defaultBlendFunc();
        FxGlState.settle();
    }

    /** For what is drawn flat over the frame: from -aspect to aspect across, from -1 to 1 upwards. */
    static void flat() {
        float a = aspect();
        open(new Matrix4f().setOrtho(-a, a, -1, 1, -1, 1), VertexSorting.ORTHOGRAPHIC_Z, new Matrix4f());
    }

    /** For what stands in the space of the scene, but behind or before all figures. */
    static void space(Eye eye) {
        open(eye.lens(NEAR, FAR), VertexSorting.DISTANCE_TO_ORIGIN, eye.view());
    }

    private static void open(Matrix4f lens, VertexSorting sorting, Matrix4f view) {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        RenderSystem.setProjectionMatrix(lens, sorting);
        RenderSystem.getModelViewStack().set(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }
}
