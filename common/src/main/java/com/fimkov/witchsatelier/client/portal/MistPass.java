package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import java.util.List;

/**
 * Lays the mist over the finished picture of the world, by its depth. The game's own fog would not do: shader packs draw none of it
 * or one of their own, and Distant Horizons' hills stand behind it. What has no depth (the sky, those hills) counts as far away, so
 * sight is closed there too. No particles are asked for.
 */
public final class MistPass {
    private MistPass() {}

    /**
     * Something mist-like that lies somewhere: a ball about {@code at} (from the eye), so many times as high as it is wide. Of one that
     * comes out of a window there is only what lies on the side of its wall that {@code out} points to.
     */
    public record Ball(Vec3 at, float radius, float dense, float high, Vec3 out) {
        public Ball(Vec3 at, float radius, float dense, float high) {
            this(at, radius, dense, high, Vec3.ZERO);
        }
    }

    /** The hollow of a gate, filled with mist that grows thicker the way {@code in}; {@code near} is 0 when it is too far off to be drawn. */
    public record Box(Vec3 mid, Vec3 half, Vec3 in, float near) {}

    /**
     * What the mist is like in this frame. {@code walk} is where the eye is in the drifting of it, {@code sight} how far one sees,
     * {@code thick} fades all of it in from nothing; the low mist is so dense, so high, and the eye so far above its ground. The world
     * behind it is made {@code bright} times as bright, and {@code pale} of its colour is taken. {@code hand} is how
     * far the light on her hand is that of the mist, where the picture has the hand in it already.
     */
    public record Air(Vec3 walk, float time, float thick, float sight, float lowDense, float lowHigh, float eyeHigh, float[] colour, float bright, float pale, float hand, List<Ball> balls, List<Box> boxes) {}

    private static RawShader shader;
    private static int vao, vbo, grain;
    private static RenderTarget scene, depth;
    private static Matrix4f viewProj;
    private static boolean taken;

    public static void register(RegisterShadersEvent e) {
        shader = RawShader.load(e.getResourceProvider(), shader, "labyrinth_mist", "Position");
    }

    /** With a shader pack the picture is only finished after its last pass. */
    public static boolean afterPack() {
        return FarAtmosphere.afterPack();
    }

    /** Keeps the depth of the level just drawn, before the hand clears it. */
    public static void level(RenderLevelStageEvent e) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        depth = CrossBlend.fitting(main, depth, true);
        viewProj = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        CrossBlend.copy(main, depth, GL11.GL_DEPTH_BUFFER_BIT);
        taken = true;
    }

    /** Whether there is a level's picture that has no mist over it yet. */
    public static boolean waits() {
        return taken;
    }

    /** Keeps the whole finished frame, hand and all, to stand in for those drawn while she is in no world. */
    public static void keepWhole() {
        CrossBlend.keepWhole();
    }

    public static void freeze() {
        CrossBlend.freeze();
    }

    public static void release() {
        if (scene != null) scene.destroyBuffers();
        if (depth != null) depth.destroyBuffers();
        scene = depth = null;
        taken = false;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    public static void draw(Air air) {
        taken = false;
        if (shader == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        scene = CrossBlend.fitting(main, scene, false);
        CrossBlend.copy(main, scene, GL11.GL_COLOR_BUFFER_BIT);
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            grain = grain();
        }
        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        BufferUploader.invalidate();
        shader.use();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GL20.glUniformMatrix4fv(shader.uniform("InvViewProj"), false, new Matrix4f(viewProj).invert().get(stack.mallocFloat(16)));
        }
        GL20.glUniform2f(shader.uniform("ScreenSize"), main.width, main.height);
        vec("Walk", air.walk);
        GL20.glUniform1f(shader.uniform("Time"), air.time);
        GL20.glUniform1f(shader.uniform("Thick"), air.thick);
        GL20.glUniform1f(shader.uniform("Sight"), air.sight);
        GL20.glUniform3f(shader.uniform("Low"), air.lowDense, air.lowHigh, air.eyeHigh);
        GL20.glUniform3f(shader.uniform("Colour"), air.colour[0], air.colour[1], air.colour[2]);
        GL20.glUniform2f(shader.uniform("Grade"), air.bright, air.pale);
        GL20.glUniform1f(shader.uniform("Hand"), air.hand);
        int balls = Math.min(8, air.balls.size()), boxes = Math.min(2, air.boxes.size());
        GL20.glUniform1i(shader.uniform("Balls"), balls);
        for (int i = 0; i < balls; i++) {
            Ball b = air.balls.get(i);
            GL20.glUniform4f(shader.uniform("Ball[" + i + "]"), (float) b.at.x, (float) b.at.y, (float) b.at.z, b.radius);
            GL20.glUniform2f(shader.uniform("BallKind[" + i + "]"), b.dense, b.high);
            GL20.glUniform4f(shader.uniform("BallCut[" + i + "]"), (float) b.out.x, (float) b.out.y, (float) b.out.z, b.out == Vec3.ZERO ? -1 : (float) b.out.dot(b.at));
        }
        GL20.glUniform1i(shader.uniform("Boxes"), boxes);
        for (int i = 0; i < boxes; i++) {
            Box b = air.boxes.get(i);
            vec("BoxMid[" + i + "]", b.mid);
            vec("BoxHalf[" + i + "]", b.half);
            vec("BoxIn[" + i + "]", b.in);
            GL20.glUniform1f(shader.uniform("BoxNear[" + i + "]"), b.near);
        }
        GL20.glUniform1i(shader.uniform("Scene"), 0);
        GL20.glUniform1i(shader.uniform("Depth"), 1);
        GL20.glUniform1i(shader.uniform("Grain"), 2);
        int[] textures = {scene.getColorTextureId(), depth.getDepthTextureId()}, were = new int[2];
        for (int i = 1; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            were[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager._bindTexture(textures[i]);
        }
        // of a kind the game knows nothing of, on a unit of its own
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int grainWas = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D), samplerWas = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        GL33.glBindSampler(2, 0);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, grain);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL30.glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1, -1, 0, 3, -1, 0, -1, 3, 0}, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
        GlStateManager._colorMask(true, true, true, false);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._colorMask(true, true, true, true);
        GL30.glBindVertexArray(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, grainWas);
        GL33.glBindSampler(2, samplerWas);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        for (int i = 1; i >= 0; i--) {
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

    /** Random values in a cube that repeats, for the mist's drifting: reckoned in the shader they cost more than all the rest. */
    private static int grain() {
        java.nio.ByteBuffer random = org.lwjgl.system.MemoryUtil.memAlloc(32 * 32 * 32);
        java.util.Random from = new java.util.Random(7);
        while (random.hasRemaining()) random.put((byte) from.nextInt(256));
        random.flip();
        int was = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D), id = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, id);
        // whatever was uploaded before may have left these set
        int[] unpack = {GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}, were = new int[unpack.length];
        for (int i = 0; i < unpack.length; i++) {
            were[i] = GL11.glGetInteger(unpack[i]);
            GL11.glPixelStorei(unpack[i], i == 0 ? 1 : 0);
        }
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, 32, 32, 32, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, random);
        for (int i = 0; i < unpack.length; i++) GL11.glPixelStorei(unpack[i], were[i]);
        for (int filter : new int[]{GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, filter, GL11.GL_LINEAR);
        for (int side : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, side, GL11.GL_REPEAT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, was);
        org.lwjgl.system.MemoryUtil.memFree(random);
        return id;
    }

    private static void vec(String name, Vec3 v) {
        GL20.glUniform3f(shader.uniform(name), (float) v.x, (float) v.y, (float) v.z);
    }
}
