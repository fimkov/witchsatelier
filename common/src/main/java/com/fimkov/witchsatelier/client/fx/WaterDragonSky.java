package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.WaterDragonRenderer;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonEntity;
import com.fimkov.witchsatelier.entity.WaterDragonPath;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The sky over a Water Dragon: the hole it tears in the clouds, the lumps of cloud that wheel round it, and the light that
 * falls through. Vanilla's clouds are cut by a plug drawn into the depth buffer only, in the shape of the hole, just before
 * they are drawn. A shader pack makes clouds of its own, which nothing here can cut: the lumps, the light and the dragon
 * are there all the same, as they are where clouds are turned off and under the vault of the labyrinth.
 */
public final class WaterDragonSky {
    private WaterDragonSky() {}

    private static final RenderType LUMP = RenderType.entityTranslucentCull(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/water_dragon/sheet.png"));
    /** How wide the hole stands when it is open, in blocks from its middle; less under a vault. */
    private static final float WIDE = 36, NARROW = 17;
    private static final int LUMPS = 190;

    private record Seen(WaterDragonEntity e, Vec3 home, float t) {}
    private static final List<Seen> SEEN = new ArrayList<>();

    public static void init() {
        Events.on(RenderLevelStageEvent.class, WaterDragonSky::render);
    }

    /** Told by the renderer in every frame it draws one. */
    public static void seen(WaterDragonEntity e, float partial) {
        for (Seen s : SEEN) if (s.e == e) return;
        SEEN.add(new Seen(e, e.home(), (float) e.age(partial)));
    }

    private static float wide(WaterDragonEntity e) {
        return e.level().dimension() == LabyrinthDragonEntity.LABYRINTH ? NARROW : WIDE;
    }

    private static float hash(int a, int b) {
        int h = a * 0x27d4eb2d + b * 0x165667b1;
        h = (h ^ h >>> 15) * 0x85ebca6b;
        return ((h ^ h >>> 13) & 0xFFFF) / 65536f;
    }

    private static float ease(float f) {
        f = Mth.clamp(f, 0, 1);
        return f * f * (3 - 2 * f);
    }

    // ------------------------------------------------------------------------------------------------ the clouds

    /** The lumps torn out of the clouds, wheeling round the hole in five arms and sagging towards it. */
    public static void clouds(WaterDragonEntity e, Vec3 now, float t, float partial, PoseStack.Pose m, MultiBufferSource buffers) {
        WaterDragonPath path = e.path();
        float open = (float) path.hole(t);
        if (open < 0.02f) return;
        ClientLevel level = (ClientLevel) e.level();
        boolean vault = level.dimension() == LabyrinthDragonEntity.LABYRINTH;
        Vec3 c = vault ? new Vec3(0.74, 0.79, 0.86) : level.getCloudColor(partial);
        float sun = WaterDragonRenderer.sun(level, partial), wide = wide(e), part = wide / WIDE;
        Vec3 at = e.home().subtract(now);
        float ox = (float) at.x, oy = (float) (at.y + path.top), oz = (float) at.z, way = (e.getId() & 1) == 0 ? 1 : -1;
        VertexConsumer out = buffers.getBuffer(LUMP);
        // a shader pack sees only their shaded undersides, which would be near black: they get light of their own there, its warmth taken out again
        boolean pack = PackDraws.on();
        int light = pack ? LightTexture.pack(14, 15) : LightTexture.FULL_BRIGHT;
        if (pack) c = new Vec3(Math.max(c.x * 0.7, 0.12), Math.max(c.y * 0.9, 0.2), Math.max(c.z, 0.33));
        for (int i = 0; i < LUMPS; i++) {
            float f = hash(i, 1), far = 0.86f + 1.05f * f * f, grow = ease(open * 1.5f - f * 0.5f);
            if (grow <= 0.01f) continue;
            int arm = i % 5;
            // the nearer the hole, the faster it wheels
            float a = way * (arm * Mth.TWO_PI / 5 + far * 2.5f + (hash(i, 2) - 0.5f) * 0.75f - t * 0.0105f / (far * far)), r = far * wide * (0.35f + 0.65f * open);
            float size = (4.5f + 6 * hash(i, 3)) * part * grow, high = (2.2f + 2.4f * hash(i, 4)) * part * grow;
            float sag = Mth.clamp(1.3f - far, 0, 1);
            float y = oy - sag * 15 * part * open + (hash(i, 5) - 0.5f) * 3 + Mth.sin(t * 0.03f + i) * 0.5f;
            // its rim towards the hole is lit by what falls through
            float warm = sun * Mth.clamp(1.25f - far * 0.75f, 0, 1) * open, solid = 0.86f * Mth.clamp((1.95f - far) * 2.2f, 0, 1) * grow;
            lump(out, m, ox + Mth.cos(a) * r, y, oz + Mth.sin(a) * r, a, size * 0.62f, high, size, c, warm, solid, light);
        }
    }

    /** A box of cloud turned with its way round, shaded side by side as vanilla's clouds are. */
    private static void lump(VertexConsumer out, PoseStack.Pose m, float x, float y, float z, float turn, float wide, float high, float deep, Vec3 c, float warm, float solid, int light) {
        float cos = Mth.cos(turn), sin = Mth.sin(turn);
        for (int f = 0; f < 6; f++) {
            float shade = switch (f) { case 0 -> 0.72f; case 1 -> 1; case 2, 3 -> 0.9f; default -> 0.82f; };
            // the side that faces the middle takes the light
            float w = f == 2 ? warm : f == 0 ? warm * 0.55f : warm * 0.3f;
            int colour = (int) (solid * 255) << 24 | (int) (Mth.clamp(Mth.lerp(w, (float) c.x * shade, 1), 0, 1) * 255) << 16
                    | (int) (Mth.clamp(Mth.lerp(w, (float) c.y * shade, 0.9f), 0, 1) * 255) << 8 | (int) (Mth.clamp(Mth.lerp(w, (float) c.z * shade, 0.62f), 0, 1) * 255);
            for (int k = 0; k < 4; k++) {
                float u = k == 1 || k == 2 ? 1 : -1, v = k >= 2 ? 1 : -1, px, py, pz;
                switch (f) {
                    case 0 -> { px = u; py = -1; pz = v; }
                    case 1 -> { px = -u; py = 1; pz = v; }
                    case 2 -> { px = -1; py = u; pz = v; }
                    case 3 -> { px = 1; py = -u; pz = v; }
                    case 4 -> { px = -u; py = v; pz = -1; }
                    default -> { px = u; py = v; pz = 1; }
                }
                px *= wide;
                py *= high * 0.5f;
                pz *= deep;
                // (a white spot of the texture)
                out.addVertex(m, x + px * cos - pz * sin, y + py, z + px * sin + pz * cos).setColor(colour).setUv(WHITE_U, WHITE_V).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(m, 0, 1, 0);
            }
        }
    }

    private static final float WHITE_U = 11.5f / 64, WHITE_V = 32.5f / 64;

    /** Just before the clouds are drawn: the depth of the hole, so that none is drawn behind it. */
    public static void cut(Matrix4f view, Matrix4f projection, RenderTarget clouds, double x, double y, double z) {
        if (SEEN.isEmpty() || PackDraws.on()) return;
        ClientLevel level = Minecraft.getInstance().level;
        float high = level == null ? Float.NaN : level.effects().getCloudHeight();
        if (Float.isNaN(high)) return;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (Seen s : SEEN) {
            float r = WIDE * (float) s.e.path().hole(s.t);
            if (r < 2 || s.home.y > high) continue;
            // on the side of the clouds the eye is on
            float ox = (float) (s.home.x - x), oz = (float) (s.home.z - z), at = (float) (high - y) + (y > high + 2 ? 4.5f : 0.2f);
            // in steps of four blocks, as the clouds have steps of their own
            for (int k = -Mth.ceil(r / 4); k < Mth.ceil(r / 4); k++) {
                float mid = (k + 0.5f) * 4, half = r * r - mid * mid;
                if (half <= 0) continue;
                half = Math.round(Mth.sqrt(half) / 4) * 4;
                bb.addVertex(ox - half, at, oz + k * 4);
                bb.addVertex(ox + half, at, oz + k * 4);
                bb.addVertex(ox + half, at, oz + k * 4 + 4);
                bb.addVertex(ox - half, at, oz + k * 4 + 4);
            }
        }
        MeshData mesh = bb.build();
        if (mesh == null) return;
        if (clouds != null) clouds.bindWrite(false);
        RenderSystem.colorMask(false, false, false, false);
        FxGlState.depthTested(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionShader);
        drawn(mesh, view);
        RenderSystem.colorMask(true, true, true, true);
        FxGlState.settle();
        if (clouds != null) Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    private static void drawn(MeshData mesh, Matrix4f view) {
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.set(view);
        RenderSystem.applyModelViewMatrix();
        BufferUploader.drawWithShader(mesh);
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    // ------------------------------------------------------------------------------------------------ the light

    private static void render(RenderLevelStageEvent e) {
        if (PackDraws.shadow()) return;
        boolean last = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL;
        // (a shader pack would make a hard surface of what is only light: then it goes over what the pack has made)
        if (!SEEN.isEmpty() && e.getStage() == (PackDraws.on() ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_PARTICLES)) light(e);
        if (last) SEEN.clear();
    }

    private static void light(RenderLevelStageEvent e) {
        Vec3 eye = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f same = new Matrix4f();
        for (Seen s : SEEN) {
            WaterDragonPath path = s.e.path();
            float open = (float) Math.min(1, path.hole(s.t)), sun = WaterDragonRenderer.sun((ClientLevel) s.e.level(), partial), wide = wide(s.e);
            float bright = open * ease((s.t - 10) / 30) * (0.16f + 0.84f * sun);
            if (bright < 0.01f) continue;
            Vec3 foot = s.home.subtract(eye), top = foot.add(0, path.top, 0);
            glow(bb, same, top.add(0, 5, 0), wide * 1.15f * open, bright * 0.75f, sun);
            for (int i = 0; i < 9; i++) {
                float a = Mth.TWO_PI * (i + hash(i, 31) * 0.7f) / 9, r = (0.2f + 0.62f * hash(i, 32)) * wide, breath = 0.6f + 0.4f * Mth.sin(s.t * (0.018f + 0.014f * hash(i, 33)) + i * 2);
                // all from the one sun, so all lean one way
                Vec3 from = top.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), to = foot.add(Mth.cos(a) * r * 0.9 - path.top * 0.16, 0, Mth.sin(a) * r * 0.9 + path.top * 0.05);
                LabyrinthAir.beam(bb, same, to, from, 2.2f + 3.6f * hash(i, 34), 1.5f + 2.6f * hash(i, 35), 0.2f * bright * breath, 0);
            }
            glitter(bb, same, foot, s, bright, sun);
        }
        MeshData mesh = bb.build();
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
        FxGlState.depthTested(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        drawn(mesh, e.getModelViewMatrix());
        FxGlState.settle();
    }

    /** The bright sky in the hole, fading to its rim. */
    private static void glow(BufferBuilder bb, Matrix4f m, Vec3 at, float wide, float bright, float sun) {
        int n = 32;
        float[][] ring = {{0, 0.62f}, {0.45f, 0.5f}, {0.8f, 0.24f}, {1, 0}};
        for (int i = 0; i < n; i++) for (int k = 0; k + 1 < ring.length; k++) for (int c = 0; c < 4; c++) {
            float a = Mth.TWO_PI * (i + (c == 1 || c == 2 ? 1 : 0)) / n;
            float[] q = ring[k + (c >= 2 ? 1 : 0)];
            float b = q[1] * bright;
            bb.addVertex(m, (float) at.x + Mth.cos(a) * q[0] * wide, (float) at.y, (float) at.z + Mth.sin(a) * q[0] * wide)
                    .setColor(b * Mth.lerp(sun, 0.7f, 1), b * Mth.lerp(sun, 0.82f, 0.93f), b * Mth.lerp(sun, 1, 0.66f), 1f);
        }
    }

    /** Fine drops hang in the light, and long after the wave they still come down. */
    private static void glitter(BufferBuilder bb, Matrix4f m, Vec3 foot, Seen s, float bright, float sun) {
        float since = s.t - s.e.path().strike, there = 0.35f * ease((s.t - 40) / 40) + 0.65f * ease((since - 4) / 20);
        for (int i = 0; i < 260; i++) {
            float f = 1 - ((hash(i, 51) + s.t * (0.0022f + 0.003f * hash(i, 52))) % 1), a = Mth.TWO_PI * hash(i, 53) + s.t * 0.004f, r = Mth.sqrt(hash(i, 54)) * 26;
            Vec3 p = foot.add(Mth.cos(a) * r, f * 26, Mth.sin(a) * r);
            double far = p.length();
            if (far < 1 || far > 110) continue;
            float b = there * bright * Mth.sin((float) Math.PI * f) * (0.35f + 0.65f * Math.max(0, Mth.sin(s.t * 0.21f + i * 1.7f)));
            if (b < 0.02f) continue;
            Vec3 side = p.cross(new Vec3(0, 1, 0)).normalize().scale(0.035 + 0.035 * hash(i, 55) + far * 0.0006), up = side.cross(p).normalize().scale(side.length());
            for (int c = 0; c < 4; c++) {
                double u = c == 0 || c == 3 ? -1 : 1, v = c < 2 ? -1 : 1;
                bb.addVertex(m, (float) (p.x + side.x * u + up.x * v), (float) (p.y + side.y * u + up.y * v), (float) (p.z + side.z * u + up.z * v))
                        .setColor(b * Mth.lerp(sun, 0.75f, 1), b * Mth.lerp(sun, 0.88f, 0.94f), b * Mth.lerp(sun, 1, 0.7f), 1f);
            }
        }
    }
}
