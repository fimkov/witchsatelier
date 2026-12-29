package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/** What is behind the falling city: a sky of white gold, clouds in it, and a deep of the same light below; and before it, the spell tearing. */
final class FallSky {
    private FallSky() {}

    private static final ResourceLocation CLOUD = ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "textures/fx/lift_cloud.png");
    /** From straight below to straight above: height as the sine, and the colour there. */
    private static final float[][] DOME = {
            {-1, 1, 0.99f, 0.93f}, {-0.7f, 1, 0.975f, 0.85f}, {-0.35f, 1, 0.945f, 0.75f}, {-0.1f, 0.995f, 0.93f, 0.76f}, {0.06f, 0.97f, 0.94f, 0.85f},
            {0.25f, 0.86f, 0.92f, 0.93f}, {0.55f, 0.62f, 0.81f, 0.94f}, {1, 0.42f, 0.67f, 0.91f}};
    /** How bright it is by then: the light first stands over the vault, and only later under the city. */
    private static float shown(float dy, float t) {
        float high = LabyrinthFall.up(t, 3.0f, 4.2f), low = LabyrinthFall.up(t, 5.8f, 10.5f);
        return Mth.lerp(LabyrinthFall.up(dy, 0.32f, 0.72f), low, high);
    }

    /** The same where the far things of the city go. */
    static final float[] HAZE = {1, 0.945f, 0.79f};

    static void dome(RenderLevelStageEvent e, float t, float high) {
        Matrix4f m = e.getModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int n = 24;
        float r = 120;
        // until there is light it is the haze of the city itself
        float[] dark = RenderSystem.getShaderFogColor().clone();
        for (int k = 0; k + 1 < DOME.length; k++) for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            corner(b, m, DOME[k], a0, r, t, dark);
            corner(b, m, DOME[k], a1, r, t, dark);
            corner(b, m, DOME[k + 1], a1, r, t, dark);
            corner(b, m, DOME[k + 1], a0, r, t, dark);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        float there = LabyrinthFall.up(t, 8, 12);
        if (there > 0) clouds(m, t, high, there);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** While he is with her: gold, white in the depth. */
    private static final float[][] GOLD = {{1, 0.995f, 0.95f}, {1, 0.99f, 0.92f}, {1, 0.98f, 0.86f}, {1, 0.965f, 0.78f}, {1, 0.94f, 0.68f}, {0.98f, 0.87f, 0.55f}, {0.90f, 0.74f, 0.40f}, {0.76f, 0.57f, 0.27f}};

    private static void corner(BufferBuilder b, Matrix4f m, float[] d, float a, float r, float t, float[] dark) {
        if (DropScene.directing()) for (int i = 0; i < DOME.length; i++) if (DOME[i] == d) {
            float[] g = GOLD[DropScene.above() ? 7 - i : Math.min(7, i + 1)];
            d = new float[]{d[0], g[0], g[1], g[2]};
            break;
        }
        float how = shown(d[0], t);
        float flat = Mth.sqrt(Math.max(0, 1 - d[0] * d[0]));
        b.addVertex(m, Mth.cos(a) * flat * r, d[0] * r, Mth.sin(a) * flat * r).setColor(dawn(how, dark[0], d[1], 0.44f), dawn(how, dark[1], d[2], 0.50f), dawn(how, dark[2], d[3], 0.60f), 1);
    }

    /** From the dark to the light by way of a cold grey, as before a sunrise. */
    private static float dawn(float how, float dark, float light, float cold) {
        return Mth.lerp(how, Mth.lerp(how, dark, cold), Mth.lerp(how, cold, light));
    }

    /** Banks of cloud far out all round, one behind the other, that come up over the edge of the city as she rises. */
    private static void clouds(Matrix4f m, float t, float high, float there) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderTexture(0, CLOUD);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        RandomSource rnd = RandomSource.create(77);
        boolean gold = DropScene.directing();
        for (int ring = 0; ring < 4; ring++) {
            int n = 26 - ring * 3;
            float far = 520 - ring * 85, level = 118 - ring * 14;
            for (int i = 0; i < n; i++) {
                float a = (i + rnd.nextFloat()) / n * Mth.TWO_PI + t * 0.0035f * (1 + ring * 0.4f), size = (70 + 60 * rnd.nextFloat()) * (1 - ring * 0.08f), y = level + 26 * (rnd.nextFloat() - 0.5f) - high;
                Vec3 at = new Vec3(Mth.cos(a) * far, y, Mth.sin(a) * far), side = new Vec3(-Mth.sin(a), 0, Mth.cos(a)), up = at.cross(side).normalize();
                if (up.y < 0) up = up.scale(-1);
                float lit = 0.95f + 0.05f * rnd.nextFloat(), alpha = (0.34f + 0.12f * ring) * there;
                float warm = 0.92f - ring * 0.03f + 0.08f * rnd.nextFloat();
                quad(b, m, at, side.scale(size * 1.6), up.scale(size * 0.62), lit, lit * (gold ? 0.90f : 0.975f), lit * warm * (gold ? 0.66f : 1), alpha * (gold ? 0.6f : 1));
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** The sea of cloud the city sinks into: puffs lying about in the depth, bright where the light comes up between them. */
    static void sea(RenderLevelStageEvent e, float t, Vec3 middle) {
        float there = LabyrinthFall.up(t, 10, 17);
        if (there < 0.01f) return;
        Vec3 eye = e.getCamera().getPosition();
        FxGlState.depthTested(false);
        FxGlState.translucent();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShaderTexture(0, CLOUD);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 190; i++) {
            float h = Mth.frac(i * 0.7548777f + 0.1f), g = Mth.frac(i * 0.5698403f + 0.4f), k = Mth.frac(i * 0.381966f), a = h * Mth.TWO_PI + t * 0.004f, far = 340 * Mth.sqrt(g);
            Vec3 at = middle.add(Mth.cos(a) * far, 62 + 26 * k - 20 * (1 - there) + 1.5f * Mth.sin(t * 0.3f + i), Mth.sin(a) * far).subtract(eye);
            float size = 26 + 26 * Mth.frac(i * 0.217f), alpha = there * (0.30f + 0.25f * k) * Mth.clamp(((float) at.length() - size) / 40, 0, 1);
            if (alpha < 0.01f) continue;
            // turned to the eye, but lying down
            Vec3 side = at.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3 up = side.cross(at).normalize();
            float shade = 0.93f + 0.07f * k;
            quad(b, e.getModelViewMatrix(), at, side.scale(size * 1.35), up.scale(size * 0.8), shade, shade * 0.98f, shade * (0.90f + 0.08f * h), alpha);
        }
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    static void quad(BufferBuilder b, Matrix4f m, Vec3 at, Vec3 side, Vec3 up, float red, float green, float blue, float alpha) {
        for (int c = 0; c < 4; c++) {
            float u = c == 0 || c == 3 ? -1 : 1, v = c < 2 ? -1 : 1;
            b.addVertex(m, (float) (at.x + side.x * u + up.x * v), (float) (at.y + side.y * u + up.y * v), (float) (at.z + side.z * u + up.z * v))
                    .setUv(u * 0.5f + 0.5f, 0.5f - v * 0.5f).setColor(Mth.clamp(red, 0, 1), Mth.clamp(green, 0, 1), Mth.clamp(blue, 0, 1), Mth.clamp(alpha, 0, 1));
        }
    }

    // ------------------------------------------------------------------------------------------------ the spell

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    /** The side of its pillar, seen from the eye: so far round to the right from the drawing's middle, so far up, so far out from the stone. */
    private record Round(Vec3 middle, int side) {
        Vec3 at(double u, double v, double off) {
            double a = u / LabyrinthSeal.PILLAR, c = Math.cos(a), s = Math.sin(a), r = LabyrinthSeal.PILLAR + off;
            return middle.add((c * DX[side] + s * LabyrinthSeal.rightX(side)) * r, v, (c * DZ[side] + s * LabyrinthSeal.rightZ(side)) * r);
        }

        double along(double x, double z) {
            return LabyrinthSeal.PILLAR * Math.atan2(x * LabyrinthSeal.rightX(side) + z * LabyrinthSeal.rightZ(side), x * DX[side] + z * DZ[side]);
        }
    }

    /** Its lines blaze up, a rent goes through them from top to bottom, and they come off the wall in threads and go out one after the other. */
    static void tear(RenderLevelStageEvent e, LabyrinthPayloads.Fall f, float t) {
        float torn = LabyrinthEnd.TORN / 20f;
        if (t > 5) return;
        int[] in = LabyrinthSeal.middle(f.face());
        Round wall = new Round(Vec3.atCenterOf(f.corner().offset(in[0], in[1], in[2])).subtract(e.getCamera().getPosition()), f.face().side());
        if (wall.middle.lengthSqr() > 260 * 260) return;
        List<LabyrinthSeal.Piece> strokes = LabyrinthSeal.pieces(wall.side);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = e.getModelViewMatrix();
        float blaze = LabyrinthFall.up(t, 0, 0.35f);
        for (int s = 0; s < strokes.size(); s++) {
            double[] p = strokes.get(s).p();
            Vec3 was = null;
            float wasA = 0;
            for (int i = 0; i + 2 < p.length; i += 3) {
                double x = p[i] - 0.5, z = p[i + 2] - 0.5;
                float u = (float) wall.along(x, z), v = (float) p[i + 1] - 0.5f, rent = rent(v), off = u - rent;
                // it comes off beginning at the rent
                float free = Math.max(0, t - torn - Math.abs(off) * 0.055f - 0.03f * (s % 5)), soft = free * free / (0.5f + free);
                float gone = 1 - LabyrinthFall.up(free, 0.5f, 1.9f);
                float wave = Mth.sin((u + v) * 1.6f + t * 2.2f);
                Vec3 at = wall.at(u + Math.signum(off) * (0.35f * LabyrinthFall.up(t, torn, torn + 0.25f) + soft * 1.1f) + wave * soft * 0.25f,
                        v - soft * 0.5f - soft * soft * 0.35f + wave * soft * 0.18f, Math.hypot(x, z) - LabyrinthSeal.PILLAR + 0.03 + soft * (1.6f + 0.5f * wave));
                float a = (0.55f + 0.45f * blaze) * gone;
                if (was != null && Math.abs(off) > 0.05f && was.distanceToSqr(at) < 4) {
                    line(b, m, was, at, 0.1f, wasA, a, 1f, 0.96f, 0.82f);
                    line(b, m, was, at, 0.3f + 0.4f * blaze * gone, wasA * 0.32f, a * 0.32f, 1f, 0.80f, 0.46f);
                }
                was = at;
                wasA = a;
            }
        }
        // the rent itself, and the light that runs out of it down the wall
        float crack = LabyrinthFall.up(t, torn - 0.25f, torn + 0.1f) * (1 - LabyrinthFall.up(t, torn + 0.5f, 2.0f));
        if (crack > 0.01f) {
            Vec3 was = null;
            for (int i = 0; i <= 26; i++) {
                float v = 7 - 14f * i / 26 * Math.min(1, LabyrinthFall.up(t, torn - 0.25f, torn + 0.05f) * 1.02f);
                Vec3 at = wall.at(rent(v), v, 0.05);
                if (was != null) {
                    line(b, m, was, at, 0.10f, crack, crack, 1, 0.98f, 0.9f);
                    line(b, m, was, at, 1.5f, crack * 0.35f, crack * 0.35f, 1, 0.84f, 0.5f);
                }
                was = at;
            }
        }
        for (int i = 0; i < 34; i++) {
            float h = Mth.frac(i * 0.618f), g = Mth.frac(i * 0.377f + 0.2f), begins = torn + 0.05f + 0.35f * g, u = t - begins;
            if (u <= 0) continue;
            float x = (h - 0.5f) * 12, top = 6 * (g * 2 - 1), run = 9 * u * u + 1.2f * u, tail = Math.min(run, 2.2f + 3 * u), a = 0.8f * (1 - LabyrinthFall.up(u, 0.35f, 1.35f));
            if (a < 0.01f) continue;
            Vec3 from = wall.at(x, top - run + tail, 0.06), to = wall.at(x + 0.1f * Mth.sin(i), top - run, 0.06);
            line(b, m, from, to, 0.05f, 0, a, 1, 0.95f, 0.78f);
            line(b, m, from, to, 0.28f, 0, a * 0.3f, 1, 0.8f, 0.45f);
        }
        MeshData mesh = b.build();
        if (mesh == null) return;
        FxGlState.depthTested(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    private static float rent(float v) {
        return 0.9f * Mth.sin(v * 0.55f + 0.4f) + 0.35f * (Math.abs(Mth.frac(v * 0.37f) - 0.5f) * 2 - 0.5f) + v * 0.12f;
    }

    /** The evening behind the hole, from the side where the sun went down to the other; and round it the glow of its rim on the vault: how far out, and how much is seen of it. */
    private static final float[][] EVENING = {{1, 0.80f, 0.46f}, {0.99f, 0.62f, 0.36f}, {0.90f, 0.50f, 0.44f}, {0.62f, 0.44f, 0.62f}, {0.44f, 0.38f, 0.66f}};
    private static final float[][] RIM = {{1, 1}, {1.012f, 1}, {1.045f, 0.30f}, {1.22f, 0}};
    /** Its radius; and the vault is so thick there that the sky stands this far up in it, in a round narrower by that much: between them one sees the white wall of the hole. */
    private static final float WIDE = 15, THICK = 7, SKY = 0.84f;

    /** With the spell gone a round hole springs open in the vault before its pillar, with the evening behind it, until the vault itself goes. */
    static void hole(RenderLevelStageEvent e, LabyrinthPayloads.Fall f, float t) {
        float s = t - LabyrinthEnd.DARK / 20f + 0.25f, there = 1 - LabyrinthFall.up(t, 5.4f, 7.4f);
        if (s <= 0 || there <= 0) return;
        float wide = WIDE * (1 - (float) Math.exp(-3.4f * s) * Mth.cos(4.2f * s));
        int x = f.face().x() + DX[f.face().side()] * 26, z = f.face().z() + DZ[f.face().side()] * 26;
        if (over != f) {
            int high = vault(f.corner().offset(x, 0, z));
            // she is too far off to have that part of the vault at all
            if (high < 0) return;
            over = f;
            vault = high;
        }
        Vec3 at = Vec3.atLowerCornerOf(f.corner()).add(x, vault - 1.2, z).subtract(e.getCamera().getPosition());
        Matrix4f m = e.getModelViewMatrix();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // from over it there is nothing to see
        if (at.y < 1) return;
        int n = 144, rings = 16;
        for (int k = 0; k < rings; k++) for (int i = 0; i < n; i++) {
            evening(b, m, at, k / (float) rings, i, n, wide, there);
            evening(b, m, at, k / (float) rings, i + 1, n, wide, there);
            evening(b, m, at, (k + 1f) / rings, i + 1, n, wide, there);
            evening(b, m, at, (k + 1f) / rings, i, n, wide, there);
        }
        // the wall of the hole, brightest below, with a breath of the evening where it meets the sky
        for (int i = 0; i < n; i++) for (int k = 0; k < 2; k++) for (int c = 0; c < 4; c++) {
            int j = c == 0 || c == 3 ? i : i + 1;
            float down = (c < 2 ? k : k + 1) == 0 ? 0 : (c < 2 ? k : k + 1) == 1 ? 0.12f : 1;
            Vec3 up = sky(at, 1, j, n, wide), low = rim(at, 1, j, n, wide), p = up.lerp(low, down);
            b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(down == 0 ? 0.98f : Mth.lerp(down, 0.93f, 1), down == 0 ? 0.62f : Mth.lerp(down, 0.91f, 0.99f), down == 0 ? 0.70f : Mth.lerp(down, 0.92f, 0.97f), there);
        }
        for (int k = 0; k + 1 < RIM.length; k++) for (int i = 0; i < n; i++) for (int c = 0; c < 4; c++) {
            float[] h = RIM[c < 2 ? k : k + 1];
            Vec3 p = rim(at, h[0], c == 0 || c == 3 ? i : i + 1, n, wide);
            b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(1, 0.99f, 0.97f, h[1] * there);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        FxGlState.depthTested(false);
        FxGlState.translucent();
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(b.buildOrThrow());
        // and its light stands under it in the dust
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float light = 0.028f * there * LabyrinthFall.up(s, 0.1f, 1.2f);
        for (int k = 1; k <= 8; k++) for (int i = 0; i < n; i++) {
            float r = wide * k / 8.2f;
            for (int c = 0; c < 4; c++) {
                float a = (c == 0 || c == 3 ? i : i + 1) * Mth.TWO_PI / n, low = c < 2 ? 0 : 1;
                b.addVertex(m, (float) at.x + Mth.cos(a) * r * (1 + 0.12f * low), (float) at.y - 62 * low, (float) at.z + Mth.sin(a) * r * (1 + 0.12f * low)).setColor(1, 0.86f, 0.70f, light * (1 - low));
            }
        }
        FxGlState.additive();
        BufferUploader.drawWithShader(b.buildOrThrow());
        FxGlState.settle();
    }

    /** The end whose vault has been measured, and how high that is over the hole. */
    private static LabyrinthPayloads.Fall over;
    private static int vault;

    /** The lowest of the vault's underside round there, or -1 where the client has nothing of it; it is asked of the world, which stands behind the pieces to the end. */
    private static int vault(BlockPos mid) {
        var level = Minecraft.getInstance().level;
        int low = Integer.MAX_VALUE;
        for (int x = -16; x <= 16; x += 2) for (int z = -16; z <= 16; z += 2) {
            if (x * x + z * z > 17 * 17 || !level.hasChunk(mid.getX() + x >> 4, mid.getZ() + z >> 4)) continue;
            int y = LabyrinthPlan.TOP - 3;
            while (y > 96 && !level.getBlockState(mid.offset(x, y, z)).isAir()) y--;
            // not what a leaning pillar leaves under itself
            if (y > 112) low = Math.min(low, y + 1);
        }
        return low == Integer.MAX_VALUE ? -1 : low;
    }

    private static void evening(BufferBuilder b, Matrix4f m, Vec3 at, float out, int i, int n, float wide, float there) {
        float a = i % n * Mth.TWO_PI / n, u = out * Mth.cos(a - 0.7f), v = out * Mth.sin(a - 0.7f);
        // the light lies along one side
        float over = Mth.clamp((0.5f + 0.5f * u + 0.05f * Mth.sin(9 * v + 11 * u)) * (EVENING.length - 1), 0, EVENING.length - 1.001f);
        float[] c = EVENING[(int) over], d = EVENING[(int) over + 1];
        float k = over - (int) over;
        // and banks of dark cloud lie across it, ragged along their upper edge
        float bank = Mth.sin(5.2f * u + 1.1f * Mth.sin(3.1f * v + 0.6f) + 0.8f) + 0.55f * Mth.sin(4.3f * v + 2.6f * u) + 0.28f * Mth.sin(13 * v + 7 * u) + 0.2f * Mth.sin(19 * v - 11 * u);
        float cloud = 0.62f * LabyrinthFall.up(bank, 0.25f, 0.95f);
        Vec3 p = sky(at, out, i, n, wide);
        b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(Mth.lerp(cloud, Mth.lerp(k, c[0], d[0]), 0.56f), Mth.lerp(cloud, Mth.lerp(k, c[1], d[1]), 0.25f), Mth.lerp(cloud, Mth.lerp(k, c[2], d[2]), 0.27f), there);
    }

    /** A place on the hole's edge, or so much farther out. */
    private static Vec3 rim(Vec3 at, float out, int i, int n, float wide) {
        float a = i % n * Mth.TWO_PI / n, r = wide * out * (1 + 0.018f * Mth.sin(3 * a + 1) + 0.006f * Mth.sin(8 * a) + 0.007f * Mth.sin(17 * a + 2));
        return at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
    }

    /**
     * A place on the sky over the hole, drawn just under the vault, whose blocks would hide it. It is as much smaller as it is farther off, and set off
     * from the middle away from the eye, so that the white is broadest at the top of what she sees, as in the anime; what the edge hides ends at the edge.
     */
    private static Vec3 sky(Vec3 at, float out, int i, int n, float wide) {
        float a = i % n * Mth.TWO_PI / n, r = wide * SKY * out;
        double near = at.y / (at.y + THICK), x = Mth.cos(a) * r * near + at.x * (1 - near), z = Mth.sin(a) * r * near + at.z * (1 - near), far = Math.hypot(x, z), most = wide * 0.93;
        if (far > most) { x *= most / far; z *= most / far; }
        return at.add(x, 0, z);
    }

    static void line(BufferBuilder b, Matrix4f m, Vec3 p, Vec3 q, float wide, float a, float c, float red, float green, float blue) {
        Vec3 side = q.subtract(p).cross(p);
        if (side.lengthSqr() < 1e-9) return;
        side = side.normalize().scale(wide);
        for (int k = -1; k <= 1; k += 2) {
            b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(red, green, blue, Mth.clamp(a, 0, 1));
            b.addVertex(m, (float) q.x, (float) q.y, (float) q.z).setColor(red, green, blue, Mth.clamp(c, 0, 1));
            b.addVertex(m, (float) (q.x + side.x * k), (float) (q.y + side.y * k), (float) (q.z + side.z * k)).setColor(red, green, blue, 0);
            b.addVertex(m, (float) (p.x + side.x * k), (float) (p.y + side.y * k), (float) (p.z + side.z * k)).setColor(red, green, blue, 0);
        }
    }
}
