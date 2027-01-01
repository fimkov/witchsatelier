package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.RegisterDimensionSpecialEffectsEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * How the labyrinth looks: a cold pale light on whatever lies open and blue dusk in every room, a haze in which the far houses
 * grow paler until they are only outlines, and shafts of light falling from cracks in the rock, with dust drifting in them.
 */
public final class LabyrinthAir {
    private LabyrinthAir() {}

    private static final float FOG_FROM = 34, FOG_TO = 235;
    /** The blue of the biome's fog colour, what vanilla begins with. */
    private static final float BIOME_BLUE = 0.69f;
    private static final float[] HAZE = {0.74f, 0.79f, 0.86f};

    private static List<float[]> shafts = List.of();
    /** How open the place of the eye is, 0 in a cellar to 1 in a street; it follows slowly, as eyes do. */
    private static float open = 1;
    private static long lastFrame;

    public static void init() {
        Labyrinths.clientSink = p -> shafts = List.copyOf(p.shafts());
        Events.on(RegisterDimensionSpecialEffectsEvent.class, e -> e.register(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "labyrinth"), new Look()));
        Events.on(ViewportEvent.RenderFog.class, LabyrinthAir::fog);
        Events.on(ViewportEvent.ComputeFogColor.class, LabyrinthAir::fogColour);
        Events.on(RenderLevelStageEvent.class, LabyrinthAir::render);
        Events.on(com.fimkov.witchsatelier.platform.event.RegisterShadersEvent.class, com.fimkov.witchsatelier.client.portal.PackDay::register);
        LabyrinthFall.init();
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> shafts = List.of());
    }

    static boolean here() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.dimension() == LabyrinthDragonEntity.LABYRINTH;
    }

    /** How much light a shader pack is to give everything in here: the pale light of the streets, and the dusk of a room. */
    public static float packLight() {
        return here() ? Mth.lerp(open, 0.12f, 0.5f) * (1 - 0.86f * LabyrinthFall.dark()) : 0;
    }

    private static final class Look extends DimensionSpecialEffects {
        Look() {
            super(Float.NaN, false, SkyType.NONE, false, false);
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 colour, float brightness) {
            return colour;
        }

        @Override
        public boolean isFoggyAt(int x, int y) {
            return false;
        }

        @Override
        public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, net.minecraft.client.renderer.LightTexture light, double x, double y, double z) {
            return true;
        }

        @Override
        public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
            return true;
        }

        /** The light that comes through the vault is cold, that of candles and fires stays warm. */
        @Override
        public void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float redFlicker, float skyLight, int block, int sky, Vector3f out) {
            lit(sky / 15f, block / 15f, redFlicker, out);
            if (!LabyrinthFall.running()) return;
            // whoever is in there while it falls stands in what light comes in
            FallLight.fade(out, LabyrinthFall.dark());
            FallLight.add(out, 0.82f, LabyrinthFall.open());
        }
    }

    static void lit(float s, float b, float redFlicker, Vector3f out) {
        s = (float) Math.pow(s, 2.1);
        b = b / (3.2f - 2.2f * b) * (0.93f + 0.05f * redFlicker);
        out.set(Mth.lerp(s, 0.080f, 0.85f), Mth.lerp(s, 0.100f, 0.88f), Mth.lerp(s, 0.150f, 0.92f));
        out.add(b * 0.98f, b * 0.70f, b * 0.42f);
    }

    private static void fog(ViewportEvent.RenderFog e) {
        if (!here() || e.getType() != FogType.NONE || e.getCamera().getEntity() instanceof net.minecraft.world.entity.LivingEntity l
                && (l.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || l.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return;
        float far = Minecraft.getInstance().gameRenderer.getRenderDistance();
        float light = LabyrinthFall.hides() ? LabyrinthFall.open() : 0;
        e.setNearPlaneDistance(Mth.lerp(light, Math.min(FOG_FROM, far * 0.18f), 46));
        e.setFarPlaneDistance(Mth.lerp(light, Math.min(FOG_TO, far), 300));
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }

    private static void fogColour(ViewportEvent.ComputeFogColor e) {
        if (!here() || e.getCamera().getFluidInCamera() != FogType.NONE) return;
        ClientLevel level = Minecraft.getInstance().level;
        float want = Mth.clamp((level.getBrightness(LightLayer.SKY, BlockPos.containing(e.getCamera().getPosition())) - 1) / 7f, 0, 1);
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        open += (want - open) * (1 - (float) Math.exp(-dt * 2.5));
        float k = 0.34f + 0.66f * open;
        // vanilla has already dimmed the colour for blindness and the like: that is kept
        float dim = Mth.clamp(e.getBlue() / BIOME_BLUE, 0, 1);
        float night = 1 - 0.86f * LabyrinthFall.dark(), light = LabyrinthFall.open();
        e.setRed(Mth.lerp(light, HAZE[0] * k * night, FallSky.HAZE[0]) * dim);
        e.setGreen(Mth.lerp(light, HAZE[1] * k * night, FallSky.HAZE[1]) * dim);
        e.setBlue(Mth.lerp(light, HAZE[2] * (0.4f + 0.6f * open) * night, FallSky.HAZE[2]) * dim);
    }

    // ------------------------------------------------------------------------------------------------ the shafts

    private static double hash(int a, int b) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        return ((h ^ h >>> 27) >>> 11 & 0xFFFFFFFFL) * 0x1.0p-32;
    }

    /**
     * A shader pack draws this world. It would gather what is only added light in a layer of its own, where it stands as black or
     * far too bright: then the shafts are drawn over what the pack made.
     */
    private static boolean byPack;
    /** A shader pack has drawn this frame of the labyrinth. */
    private static boolean dim;

    /** Its light and haze over what the pack made of them. As the city falls it is dark in earnest, and then the sky does the rest. */
    private static void day(RenderLevelStageEvent e) {
        if (com.fimkov.witchsatelier.client.portal.WindowwayClient.inPortalPass() || e.getCamera().getFluidInCamera() != FogType.NONE
                || e.getCamera().getEntity() instanceof net.minecraft.world.entity.LivingEntity l && (l.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || l.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return;
        float k = 0.34f + 0.66f * open, far = Minecraft.getInstance().gameRenderer.getRenderDistance();
        com.fimkov.witchsatelier.client.portal.PackDay.draw(e, new float[]{HAZE[0] * k, HAZE[1] * k, HAZE[2] * (0.4f + 0.6f * open)}, Math.min(FOG_FROM, far * 0.18f), Math.min(FOG_TO, far),
                Mth.lerp(open, 0.12f, 0.41f), (1 - LabyrinthFall.dark()) * (1 - LabyrinthFall.open()));
    }

    private static void render(RenderLevelStageEvent e) {
        if (PackDraws.shadow()) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) dim = here() && PackDraws.on();
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && dim) {
            dim = false;
            day(e);
        }
        boolean over = e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && byPack;
        if (over) byPack = false;
        if (!over && e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || shafts.isEmpty() || !here() || e.getCamera().getFluidInCamera() != FogType.NONE) return;
        if (!over && PackDraws.on()) {
            byPack = true;
            return;
        }
        float still = LabyrinthFall.shafts();
        if (still < 0.01f) return;
        Vec3 eye = e.getCamera().getPosition();
        double time = (Minecraft.getInstance().level.getGameTime() % 240000 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20.0;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = e.getModelViewMatrix();
        for (int i = 0; i < shafts.size(); i++) {
            float[] s = shafts.get(i);
            Vec3 foot = new Vec3(s[0], s[1], s[2]).subtract(eye), top = new Vec3(s[3], s[4], s[5]).subtract(eye);
            if (foot.lengthSqr() > 300 * 300) continue;
            beam(bb, m, foot, top, s[6], s[7], 0.24f * s[8] * still, 0);
            // within it narrower ones, each breathing for itself
            Vec3 axis = top.subtract(foot).normalize(), a = axis.cross(new Vec3(0, 0, 1)).normalize(), b = axis.cross(a);
            for (int k = 0; k < 5; k++) {
                double way = hash(i, k) * Math.PI * 2, off = Math.sqrt(hash(i, k + 9)) * 0.62, breath = 0.55 + 0.45 * Math.sin(time * (0.13 + 0.09 * hash(i, k + 17)) + k * 2.1);
                Vec3 to = a.scale(Math.cos(way) * off).add(b.scale(Math.sin(way) * off));
                float wide = (float) (0.16 + 0.2 * hash(i, k + 25));
                beam(bb, m, foot.add(to.scale(s[6])), top.add(to.scale(s[7])), s[6] * wide, s[7] * wide, (float) (0.25 * s[8] * breath * still), 1);
            }
            if (still > 0.5f && foot.lengthSqr() < 90 * 90) dust(bb, m, foot, top, a, b, s, i, time);
        }
        MeshData mesh = bb.build();
        if (mesh == null) return;
        // light over light, but never past white: where shafts cross before the bright haze their form is kept
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
        FxGlState.depthTested(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        // among the particles the game's own matrix holds the view already, and these points bring it along
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        BufferUploader.drawWithShader(mesh);
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        FxGlState.settle();
    }

    /** One beam as a ribbon that turns to the eye, bright in its middle and nothing at its edges, fading where it comes down. */
    static void beam(VertexConsumer bb, Matrix4f m, Vec3 foot, Vec3 top, float r0, float r1, float bright, int fine) {
        int n = 14;
        Vec3 axis = top.subtract(foot);
        Vec3 dir = axis.normalize();
        // its foot goes a little into what it falls on, or an edge would hang in the air
        Vec3 from = foot.subtract(dir.scale(5));
        axis = top.subtract(from);
        float[] prev = null;
        for (int i = 0; i <= n; i++) {
            double f = i / (double) n;
            Vec3 p = from.add(axis.scale(f)), side = dir.cross(p);
            double off = side.length();
            side = off < 1e-3 ? new Vec3(1, 0, 0) : side.scale(1 / off);
            double r = Mth.lerp(f, r0, r1), far = p.length();
            // from inside it is only a shimmer, and the haze takes it far away
            double near = Mth.clamp((off / r - 0.25) / 1.3, 0, 1), haze = Math.exp(-far / 210);
            double a = bright * (0.35 + 0.65 * Math.pow(f, 0.7)) * Math.min(1, i / 2.5) * (0.12 + 0.88 * near * near * (3 - 2 * near)) * haze;
            float[] cur = {(float) p.x, (float) p.y, (float) p.z, (float) (side.x * r), (float) (side.y * r), (float) (side.z * r), (float) a};
            if (prev != null) for (int k = -1; k <= 1; k += 2) {
                // two steps to each side make the edge soft
                quad(bb, m, prev, cur, 0, k * 0.45f, 1, 0.62f);
                quad(bb, m, prev, cur, k * 0.45f, k, 0.62f, 0);
            }
            prev = cur;
        }
    }

    private static void quad(VertexConsumer bb, Matrix4f m, float[] p, float[] q, float u0, float u1, float a0, float a1) {
        point(bb, m, p, u0, a0);
        point(bb, m, p, u1, a1);
        point(bb, m, q, u1, a1);
        point(bb, m, q, u0, a0);
    }

    private static void point(VertexConsumer bb, Matrix4f m, float[] p, float u, float a) {
        // warm in the core, cold at the edge
        float b = Mth.clamp(p[6] * a * 1.9f, 0, 1), warm = 1 - Math.abs(u);
        bb.addVertex(m, p[0] + p[3] * u, p[1] + p[4] * u, p[2] + p[5] * u).setColor(b * Mth.lerp(warm, 0.86f, 1f), b * Mth.lerp(warm, 0.92f, 0.93f), b * Mth.lerp(warm, 1f, 0.76f), 1f);
    }

    private static void dust(BufferBuilder bb, Matrix4f m, Vec3 foot, Vec3 top, Vec3 a, Vec3 b, float[] s, int i, double time) {
        for (int k = 0; k < 70; k++) {
            double f = ((hash(i, 100 + k) - time * (0.0016 + 0.002 * hash(i, 300 + k))) % 1 + 1) % 1 * 0.45, way = hash(i, 500 + k) * Math.PI * 2 + time * 0.05 * (hash(i, 700 + k) - 0.5);
            double off = Math.sqrt(hash(i, 900 + k)) * 0.8 * Mth.lerp(f, s[6], s[7]);
            Vec3 p = foot.add(top.subtract(foot).scale(f)).add(a.scale(Math.cos(way) * off)).add(b.scale(Math.sin(way) * off + 0.3 * Math.sin(time * 0.3 + k)));
            double far = p.length();
            if (far < 0.8 || far > 60) continue;
            float bright = (float) (0.55 * Math.sin(Math.PI * f / 0.45) * (1 - far / 60) * (0.6 + 0.4 * Math.sin(time * 0.7 + k * 1.7)));
            if (bright < 0.02f) continue;
            Vec3 side = p.cross(new Vec3(0, 1, 0)).normalize().scale(0.022 + 0.02 * hash(i, 1100 + k)), up = side.cross(p).normalize().scale(side.length());
            for (int c = 0; c < 4; c++) {
                double u = c == 0 || c == 3 ? -1 : 1, v = c < 2 ? -1 : 1;
                bb.addVertex(m, (float) (p.x + side.x * u + up.x * v), (float) (p.y + side.y * u + up.y * v), (float) (p.z + side.z * u + up.z * v)).setColor(bright, 0.96f * bright, 0.88f * bright, 1f);
            }
        }
    }
}
