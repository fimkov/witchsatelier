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

    /** Loaded with the game's own shaders: compiled by hand mid-frame, a program of ours crashed AMD's driver. */
    static void register(net.neoforged.neoforge.client.event.RegisterShadersEvent e) {
        Program.register(e);
    }

    /** The pass itself: a quad over the opening's box, inside the disc, over what lies behind the disc. */
    private static final class Program {
        private static net.minecraft.client.renderer.ShaderInstance shader;
        private static int vao, vbo;

        static void register(net.neoforged.neoforge.client.event.RegisterShadersEvent e) {
            try {
                e.registerShader(new net.minecraft.client.renderer.ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "windowway_atmosphere"),
                        com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION), sh -> shader = sh);
            } catch (java.io.IOException ex) {
                WitchsAtelier.LOGGER.warn("windowway atmosphere shader failed to load; far places keep this place's air", ex);
            }
        }

        static boolean ready() {
            if (shader == null) return false;
            if (vao == 0) {
                vao = GL30.glGenVertexArrays();
                vbo = GL15.glGenBuffers();
            }
            return true;
        }

        static void draw(Pending p, int mode) {
            FarSide.Opening o = p.hole();
            Look look = p.look();
            int[] vp = o.vp;
            float w = vp[2], h = vp[3];
            float ax = o.x0 / w * 2 - 1, bx = o.x1 / w * 2 - 1, ay = o.y0 / h * 2 - 1, by = o.y1 / h * 2 - 1;
            float[] verts = {ax, ay, 0, bx, ay, 0, bx, by, 0, ax, ay, 0, bx, by, 0, ax, by, 0};
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            if (mode == 0) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            else RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            BufferUploader.invalidate();
            shader.safeGetUniform("InvViewProj").set(o.invViewProj);
            shader.safeGetUniform("ScreenSize").set(w, h);
            shader.safeGetUniform("ScreenOrigin").set((float) vp[0], (float) vp[1]);
            shader.safeGetUniform("Eye").set(o.eye.x, o.eye.y, o.eye.z);
            shader.safeGetUniform("Center").set(o.center.x, o.center.y, o.center.z);
            shader.safeGetUniform("Normal").set(o.normal.x, o.normal.y, o.normal.z);
            shader.safeGetUniform("Radius").set(o.radius);
            shader.safeGetUniform("Mode").set(mode);
            shader.safeGetUniform("SkyTop").set(look.skyTop()[0], look.skyTop()[1], look.skyTop()[2]);
            shader.safeGetUniform("SkyLow").set(look.skyLow()[0], look.skyLow()[1], look.skyLow()[2]);
            shader.safeGetUniform("Fog").set(look.fog()[0], look.fog()[1], look.fog()[2]);
            shader.safeGetUniform("FogRange").set(look.fogStart(), look.fogEnd(), look.fogMax());
            shader.safeGetUniform("Grade").set(look.grade()[0], look.grade()[1], look.grade()[2]);
            shader.setSampler("Depth", p.texture());
            shader.apply();
            GL30.glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STREAM_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
            shader.clear();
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
