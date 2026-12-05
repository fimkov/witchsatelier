package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;

/**
 * The air of the place a window looks into, when that place is in another kind of dimension. The far side is drawn
 * into this frame, so it is lit, fogged and skied as the dimension the eye stands in: the Nether seen from the
 * Overworld showed under a blue daytime sky, its floor in daylight. Once the frame is finished (by the shader pack
 * as well, when one is on) a pass over the disc gives its far side the destination's look instead: its sky where the
 * far side shows none, its fog by distance, and the tone its light gives everything there. Only what lies behind the
 * disc is touched, never what stands in front of it or the hand.
 *
 * <p>Without a shader pack the sky and fog are the destination's own (its dimension and biome); with one, they are
 * the pack's, measured in the harness (Delta's Winter), as the pack draws them itself only for the dimension it is in.</p>
 */
final class FarAtmosphere {
    private FarAtmosphere() {}

    /** Sky from top to horizon, fog colour and reach (blocks from the eye, and how thick at most), and the tone multiplied in. */
    record Look(float[] skyTop, float[] skyLow, float[] fog, float fogStart, float fogEnd, float fogMax, float[] grade) {}

    private static float[] rgb(int r, int g, int b) {
        return new float[]{r / 255f, g / 255f, b / 255f};
    }

    private static float[] rgb(int packed) {
        return rgb((packed >> 16) & 255, (packed >> 8) & 255, packed & 255);
    }

    // Delta's Winter, measured from the harness's Nether crossing film: the void, the fog at the horizon, and the
    // floor of the same place seen through the window (in Overworld daylight) against seen there
    private static final Look NETHER_PACK = new Look(rgb(31, 90, 89), rgb(44, 115, 114), rgb(42, 108, 107), 6, 64, 0.85f, new float[]{0.58f, 0.54f, 0.54f});
    private static final Look END_PACK = new Look(rgb(14, 10, 22), rgb(30, 22, 42), rgb(24, 18, 34), 12, 128, 0.7f, new float[]{0.55f, 0.5f, 0.65f});

    /** How a place of dimension type {@code dimType} looks from here, or null when it looks as here. */
    static Look of(SnapshotLevel snap, PortalFrame far, boolean pack) {
        Minecraft mc = Minecraft.getInstance();
        if (snap == null || snap.dimType == null || mc.level == null) return null;
        ResourceLocation there = effects(snap.dimType), here = mc.level.dimensionType().effectsLocation();
        if (there == null || there.equals(here)) return null;
        String kind = there.getPath();
        if (kind.equals("the_nether")) {
            if (pack) return NETHER_PACK;
            float[] fog = rgb(biomeFog(snap, far, 0x330808));
            return new Look(fog, fog, fog, 10, 96, 1f, new float[]{1f, 0.86f, 0.76f});
        }
        if (kind.equals("the_end")) {
            if (pack) return END_PACK;
            return new Look(rgb(20, 16, 28), rgb(34, 28, 44), rgb(26, 20, 34), 12, 160, 0.8f, new float[]{0.85f, 0.8f, 0.95f});
        }
        // the Overworld (or one like it) seen from the Nether or the End: its sky at this time of day, no fog
        float day = daylight(mc);
        float[] top = rgb(biomeSky(snap, far, 0x78A7FF)), low = rgb(pack ? 0xD5D9DD : 0xC0D8FF);
        for (int i = 0; i < 3; i++) {
            top[i] *= day;
            low[i] *= Math.max(0.05f, day);
        }
        return new Look(top, low, low, 1e5f, 2e5f, 0f, new float[]{1f, 1f, 1f});
    }

    private static ResourceLocation effects(String dimType) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation id = ResourceLocation.tryParse(dimType);
        if (id == null || mc.level == null) return null;
        return mc.level.registryAccess().registry(Registries.DIMENSION_TYPE).flatMap(r -> r.getOptional(id))
                .map(t -> t.effectsLocation()).orElse(id);
    }

    private static int biomeFog(SnapshotLevel snap, PortalFrame far, int fallback) {
        var b = snap.biomeAt(BlockPos.containing(far.center()));
        return b == null ? fallback : b.value().getFogColor();
    }

    private static int biomeSky(SnapshotLevel snap, PortalFrame far, int fallback) {
        var b = snap.biomeAt(BlockPos.containing(far.center()));
        return b == null ? fallback : b.value().getSkyColor();
    }

    /** How bright the Overworld's sky is now: full by day, a little by night. */
    private static float daylight(Minecraft mc) {
        long t = mc.level.getDayTime() % 24000L;
        double angle = ((t / 24000.0) - 0.25);
        angle = angle - Math.floor(angle);
        double a = angle + ((1 - (Math.cos(angle * Math.PI) + 1) / 2) - angle) / 3;
        float b = (float) (Math.cos(a * Math.PI * 2) * 2 + 0.5);
        return Math.max(0.08f, Math.min(1, b));
    }

    // ---- the frame's far sides that need it ----------------------------------------------------------------------

    private record Pending(FarSide.Opening hole, Look look, int texture) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final int[] TEXTURES = new int[3];
    private static final int[] TEXTURE_W = new int[3], TEXTURE_H = new int[3];
    private static boolean drawn;

    /** A new frame: what was kept for the last one goes. */
    static void beginFrame() {
        PENDING.clear();
        drawn = false;
    }

    /**
     * Keeps the depth of the opening's box as it is now (the far side drawn into it), for the pass over the finished
     * frame. The target holding the level's depth is bound by the caller.
     */
    static void capture(FarSide.Opening hole, Look look) {
        int k = PENDING.size();
        if (k >= TEXTURES.length) return;
        int[] vp = hole.vp;
        if (TEXTURES[k] == 0) TEXTURES[k] = GlStateManager._genTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(TEXTURES[k]);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
        if (TEXTURE_W[k] != vp[2] || TEXTURE_H[k] != vp[3]) {
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
            GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, vp[0], vp[1], vp[2], vp[3], 0);
            TEXTURE_W[k] = vp[2];
            TEXTURE_H[k] = vp[3];
        } else {
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, hole.x0, hole.y0, vp[0] + hole.x0, vp[1] + hole.y0, hole.x1 - hole.x0, hole.y1 - hole.y0);
        }
        if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        PENDING.add(new Pending(hole, look, TEXTURES[k]));
    }

    /**
     * Draws the destination's air over every far side kept this frame, onto the finished image in the main target.
     * Called once a frame, at the first point the image is finished: before the hand without a shader pack (the
     * hand is drawn over it later), after the pack's last pass with one (its hand is in the image, in front of the
     * disc, and left alone).
     */
    static void draw() {
        if (drawn || PENDING.isEmpty()) return;
        drawn = true;
        if (!Program.ready()) return;
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        try {
            for (Pending p : PENDING) {
                Program.draw(p, 0);
                Program.draw(p, 1);
            }
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.debug("far side atmosphere failed", t);
        }
    }

    /** Whether the pass waits for the shader pack's last pass: then it is drawn over the finished frame. */
    static boolean afterPack() {
        return FarSide.packActive();
    }

    /** The pass itself: a quad over the opening's box, inside the disc, over what lies behind the disc. */
    private static final class Program {
        private static int program = -2, vao, vbo, uScreen, uOrigin, uDepth, uInv, uEye, uCenter, uNormal, uRadius,
                uMode, uSkyTop, uSkyLow, uFog, uFogRange, uGrade;

        private static final String VERTEX = """
                #version 150
                in vec2 Position;
                void main() {
                    gl_Position = vec4(Position, 0.0, 1.0);
                }
                """;

        // Mode 0 multiplies the destination's tone into the far side (not its sky); mode 1 lays its fog over the far
        // side by distance, and its sky where the far side shows nothing
        private static final String FRAGMENT = """
                #version 150
                uniform sampler2D Depth;
                uniform vec2 ScreenSize;
                uniform vec2 ScreenOrigin;
                uniform mat4 InvViewProj;
                uniform vec3 Eye;
                uniform vec3 Center;
                uniform vec3 Normal;
                uniform float Radius;
                uniform int Mode;
                uniform vec3 SkyTop;
                uniform vec3 SkyLow;
                uniform vec3 Fog;
                uniform vec3 FogRange;
                uniform vec3 Grade;
                out vec4 fragColor;
                void main() {
                    vec2 uv = (gl_FragCoord.xy - ScreenOrigin) / ScreenSize;
                    float depth = texture(Depth, uv).r;
                    vec4 farPoint = InvViewProj * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
                    vec3 dir = farPoint.xyz / farPoint.w - Eye;
                    float dn = dot(dir, Normal);
                    if (abs(dn) < 1e-9) discard;
                    float t = dot(Center - Eye, Normal) / dn;
                    if (t <= 0.0 || length(Eye + dir * t - Center) > Radius) discard;
                    float facing = sign(dot(Eye - Center, Normal));
                    bool sky = depth >= 0.999999;
                    vec3 p = vec3(0.0);
                    if (!sky) {
                        vec4 q = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
                        p = q.xyz / q.w;
                        // in front of the disc: whatever stands there (the hand among it) is this place's own
                        if (dot(p - Center, Normal) * facing > -0.01) discard;
                    }
                    if (Mode == 0) {
                        if (sky) discard;
                        fragColor = vec4(Grade, 1.0);
                        return;
                    }
                    if (sky) {
                        float up = clamp(normalize(dir).y * 2.2 + 0.15, 0.0, 1.0);
                        fragColor = vec4(mix(SkyLow, SkyTop, up), 1.0);
                        return;
                    }
                    float f = clamp((length(p - Eye) - FogRange.x) / max(1e-3, FogRange.y - FogRange.x), 0.0, 1.0) * FogRange.z;
                    if (f <= 0.0) discard;
                    fragColor = vec4(Fog, f);
                }
                """;

        static boolean ready() {
            if (program == -2) {
                program = -1;
                try {
                    int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX), fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
                    int p = GL20.glCreateProgram();
                    GL20.glAttachShader(p, vs);
                    GL20.glAttachShader(p, fs);
                    GL20.glBindAttribLocation(p, 0, "Position");
                    GL30.glBindFragDataLocation(p, 0, "fragColor");
                    GL20.glLinkProgram(p);
                    if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
                    GL20.glDeleteShader(vs);
                    GL20.glDeleteShader(fs);
                    uScreen = GL20.glGetUniformLocation(p, "ScreenSize");
                    uOrigin = GL20.glGetUniformLocation(p, "ScreenOrigin");
                    uDepth = GL20.glGetUniformLocation(p, "Depth");
                    uInv = GL20.glGetUniformLocation(p, "InvViewProj");
                    uEye = GL20.glGetUniformLocation(p, "Eye");
                    uCenter = GL20.glGetUniformLocation(p, "Center");
                    uNormal = GL20.glGetUniformLocation(p, "Normal");
                    uRadius = GL20.glGetUniformLocation(p, "Radius");
                    uMode = GL20.glGetUniformLocation(p, "Mode");
                    uSkyTop = GL20.glGetUniformLocation(p, "SkyTop");
                    uSkyLow = GL20.glGetUniformLocation(p, "SkyLow");
                    uFog = GL20.glGetUniformLocation(p, "Fog");
                    uFogRange = GL20.glGetUniformLocation(p, "FogRange");
                    uGrade = GL20.glGetUniformLocation(p, "Grade");
                    vao = GL30.glGenVertexArrays();
                    vbo = GL15.glGenBuffers();
                    program = p;
                } catch (Throwable t) {
                    WitchsAtelier.LOGGER.warn("windowway atmosphere program failed; far places keep this place's air", t);
                }
            }
            return program > 0;
        }

        private static int compile(int type, String src) {
            int s = GL20.glCreateShader(type);
            GL20.glShaderSource(s, src);
            GL20.glCompileShader(s);
            if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(s));
            return s;
        }

        static void draw(Pending p, int mode) {
            FarSide.Opening o = p.hole();
            Look look = p.look();
            int[] vp = o.vp;
            float w = vp[2], h = vp[3];
            float ax = o.x0 / w * 2 - 1, bx = o.x1 / w * 2 - 1, ay = o.y0 / h * 2 - 1, by = o.y1 / h * 2 - 1;
            float[] verts = {ax, ay, bx, ay, bx, by, ax, ay, bx, by, ax, by};
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            if (mode == 0) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            else RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            BufferUploader.invalidate();
            GlStateManager._glUseProgram(program);
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                GL20.glUniformMatrix4fv(uInv, false, o.invViewProj.get(stack.mallocFloat(16)));
            }
            GL20.glUniform2f(uScreen, w, h);
            GL20.glUniform2f(uOrigin, vp[0], vp[1]);
            GL20.glUniform3f(uEye, o.eye.x, o.eye.y, o.eye.z);
            GL20.glUniform3f(uCenter, o.center.x, o.center.y, o.center.z);
            GL20.glUniform3f(uNormal, o.normal.x, o.normal.y, o.normal.z);
            GL20.glUniform1f(uRadius, o.radius);
            GL20.glUniform1i(uMode, mode);
            GL20.glUniform3f(uSkyTop, look.skyTop()[0], look.skyTop()[1], look.skyTop()[2]);
            GL20.glUniform3f(uSkyLow, look.skyLow()[0], look.skyLow()[1], look.skyLow()[2]);
            GL20.glUniform3f(uFog, look.fog()[0], look.fog()[1], look.fog()[2]);
            GL20.glUniform3f(uFogRange, look.fogStart(), look.fogEnd(), look.fogMax());
            GL20.glUniform3f(uGrade, look.grade()[0], look.grade()[1], look.grade()[2]);
            GL20.glUniform1i(uDepth, 0);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(p.texture());
            GL30.glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STREAM_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 8, 0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
            GlStateManager._glUseProgram(0);
            BufferUploader.invalidate();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }
}
