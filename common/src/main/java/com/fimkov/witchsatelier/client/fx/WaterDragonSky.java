package com.fimkov.witchsatelier.client.fx;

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
 * The sky over a Water Dragon: the hole it tears in the clouds, the clouds that are drawn in to it and drunk up, and the light
 * that falls through. Vanilla's clouds are cut by a plug drawn into the depth buffer only, in the shape of the hole, just before
 * they are drawn. A shader pack makes clouds of its own, which nothing here can cut: the lumps, the light and the dragon
 * are there all the same, as they are where clouds are turned off and under the vault of the labyrinth.
 */
public final class WaterDragonSky {
    private WaterDragonSky() {}

    private static final RenderType LUMP = RenderType.entityTranslucentCull(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    /** How wide the hole stands when it is open, in blocks from its middle; less under a vault. */
    private static final float WIDE = 36, NARROW = 17;
    private static final int LUMPS = 400, ARMS = 4;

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

    /** When the last of the dragon has come out of the clouds: by then it has drunk all the water there was in them. */
    private static float out(WaterDragonPath path) {
        double lo = 0, hi = path.strike;
        for (int i = 0; i < 12; i++) {
            double mid = (lo + hi) / 2;
            if (path.head(mid) < path.length * 1.12) lo = mid; else hi = mid;
        }
        return (float) hi;
    }

    /**
     * The clouds all round give up their water: lumps come away from them, wheel in to the middle, quicker and thinner the
     * nearer they come, and go down a funnel into the dragon as it pours out. Once it is out nothing is left of them.
     */
    public static void clouds(WaterDragonEntity e, Vec3 now, float t, float partial, PoseStack.Pose m, MultiBufferSource buffers) {
        WaterDragonPath path = e.path();
        float end = out(path);
        if (t > end + 6) return;
        ClientLevel level = (ClientLevel) e.level();
        boolean vault = level.dimension() == LabyrinthDragonEntity.LABYRINTH;
        Vec3 c = vault ? new Vec3(0.74, 0.79, 0.86) : level.getCloudColor(partial);
        float sun = WaterDragonRenderer.sun(level, partial), wide = wide(e), part = wide / WIDE;
        Vec3 at = e.home().subtract(now);
        float way = (e.getId() & 1) == 0 ? 1 : -1;
        Vec3 top = at.add(0, path.top, 0);
        VertexConsumer out = buffers.getBuffer(LUMP);
        // a shader pack sees only their shaded undersides, which would be near black: they get light of their own there, its warmth taken out again
        boolean pack = PackDraws.on();
        int light = LightTexture.FULL_BRIGHT;
        if (pack) c = new Vec3(0.13, 0.17, 0.26).lerp(new Vec3(0.74, 0.88, 1), sun);
        // (rain clouds are near black from below: mist drawn out of them is paler)
        else c = c.lerp(new Vec3(1, 1, 1), 0.45 * sun);
        // what is cloud without turns to water on its way in
        Vec3 wet = pack ? c.multiply(0.7, 0.9, 1) : c.lerp(new Vec3(0.72, 0.88, 1), 0.25 + 0.55 * sun);
        for (int i = 0; i < LUMPS; i++) {
            float whole = 44 + 26 * hash(i, 1), f = (t - (-14 + (end - whole + 16) * hash(i, 2))) / whole;
            if (f <= 0 || f >= 1) continue;
            // slowly off its place, and ever faster in
            float in = f * f * (1.6f - 0.6f * f), far = Mth.lerp(in, 1.5f + 1.7f * hash(i, 3), 0.05f), deep = ease((in - 0.45f) / 0.55f);
            float a = way * (i % ARMS * Mth.TWO_PI / ARMS + (hash(i, 4) - 0.5f) * (0.9f - 0.5f * in) + hash(i % ARMS, 8) * 0.8f + 3.4f * in + 2.6f * in * in * in + t * 0.006f), r = far * wide;
            Vec3 middle = deep <= 0 ? top : top.lerp(e.place(1 + 9 * deep, now).subtract(now), deep);
            float size = (3.5f + 7.5f * hash(i, 5) * hash(i, 9)) * part * ease(f * 4) * (1 - 0.82f * ease(in * 1.1f)), high = size * (0.42f + 0.25f * hash(i, 6));
            float y = (float) middle.y + (hash(i, 7) - 0.5f) * 4 * (1 - in) + Mth.sin(t * 0.05f + i) * 0.5f * (1 - in);
            float warm = pack ? 0 : 0.3f * sun * ease(in * 1.3f - 0.5f);
            lump(out, m, (float) middle.x + Mth.cos(a) * r, y, (float) middle.z + Mth.sin(a) * r, a, size * 0.6f, high, size * (1 + 1.1f * in), c.lerp(wet, ease(in * 1.4f)), warm, 0.9f, light);
        }
    }

    /** A box of cloud turned with its way round, shaded side by side as vanilla's clouds are. */
    private static void lump(VertexConsumer out, PoseStack.Pose m, float x, float y, float z, float turn, float wide, float high, float deep, Vec3 c, float warm, float solid, int light) {
        float cos = Mth.cos(turn), sin = Mth.sin(turn);
        for (int f = 0; f < 6; f++) {
            float shade = PackDraws.on() ? 1 : switch (f) { case 0 -> 0.72f; case 1 -> 1; case 2, 3 -> 0.9f; default -> 0.82f; };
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
                out.addVertex(m, x + px * cos - pz * sin, y + py, z + px * sin + pz * cos).setColor(colour).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(m, 0, 1, 0);
            }
        }
    }

    /** Just before the clouds are drawn: the depth of the hole, so that none is drawn behind it. */
    public static void cut(Matrix4f view, Matrix4f projection, RenderTarget clouds, double x, double y, double z) {
        if (SEEN.isEmpty() || PackDraws.on()) return;
        ClientLevel level = Minecraft.getInstance().level;
        float high = level == null ? Float.NaN : level.effects().getCloudHeight();
        if (Float.isNaN(high)) return;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (Seen s : SEEN) {
            // it spreads as the clouds round it are drunk up
            float r = WIDE * (float) s.e.path().hole(s.t) * (1 + 1.5f * ease((s.t - 16) / 90));
            if (r < 2 || s.home.y > high) continue;
            // on the side of the clouds the eye is on
            float ox = (float) (s.home.x - x), oz = (float) (s.home.z - z), at = (float) (high - y) + (y > high + 2 ? 4.5f : 0.2f);
            // in steps of four blocks, as the clouds have steps of their own
            for (int k = -Mth.ceil(r / 4); k < Mth.ceil(r / 4); k++) {
                float mid = (k + 0.5f) * 4, half = r * r - mid * mid;
                if (half <= 0) continue;
                half = Math.max(4, Math.round(Mth.sqrt(half) / 4 - hash(k, 61) * r / 22) * 4);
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
            // (it is gone with the clouds: over a dragon that has drunk them it would look like one more)
            float left = 1 - ease((s.t - out(path) + 45) / 40);
            if (left > 0) glow(bb, same, top.add(0, 5, 0), wide * 1.15f * open, bright * 0.5f * left, sun);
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
