package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.Passages;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The way into the labyrinth as it is seen. His glyph draws itself on the wall in light, its ring springs into an arch, and the arch
 * is dark and deep: its outline goes on inward, each copy smaller and fainter, placed as a real passage behind the wall would be
 * from where one stands, and he is seen running away down it. All of it lies on the wall like ink; there is nothing behind. Then the
 * dark before the eyes of whoever walks in, until the place she comes to is there, and the dark deep in the city's gates.
 */
public final class PassageClient {
    private PassageClient() {}

    private static final int LIGHT = 0xFFD98A, HOT = 0xFFF6DC;
    private static final int N = 56;
    private static final double MID = 1.42, RADIUS = 1.22;
    /** Half as wide, how high its straight sides, how high in all. */
    private static final double WIDE = 1.12, SIDES = 1.75, HIGH = 2.86;

    private static final class Arch {
        final Vec3 foot;
        final Direction face;
        long born;
        long shut = Long.MAX_VALUE, ran = -1, told;

        Arch(Vec3 foot, Direction face) {
            this.foot = foot;
            this.face = face;
        }
    }

    private static final Map<Long, Arch> ARCHES = new HashMap<>();
    private static List<int[]> gates = List.of();
    private static long clock;
    private static int veil = -1, lifting = -1;
    private static List<float[]> glyph;

    public static void register(IEventBus game, IEventBus modBus) {
        LabyrinthPayloads.arch = PassageClient::told;
        LabyrinthPayloads.gates = p -> gates = p.all();
        LabyrinthPayloads.veil = () -> { veil = 0; lifting = -1; };
        game.addListener(PassageClient::tick);
        game.addListener(PassageClient::render);
        game.addListener(PassageClient::onScreen);
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { ARCHES.clear(); gates = List.of(); veil = lifting = -1; });
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerBelow(VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "labyrinth_dark"), PassageClient::dark));
    }

    private static void told(LabyrinthPayloads.Arch p) {
        Arch a = ARCHES.computeIfAbsent(p.id(), k -> {
            Arch n = new Arch(p.foot(), p.face());
            n.born = clock - p.age();
            return n;
        });
        a.told = clock;
        a.shut = p.left() == Integer.MAX_VALUE ? Long.MAX_VALUE : clock + p.left();
        if (p.ran() >= 0 && a.ran < 0) a.ran = clock - p.ran();
    }

    /** How long ago a passage near there began to be drawn, for the hand that draws it; below 0 if there is none. */
    static float drawing(Vec3 near, float partial) {
        for (Arch a : ARCHES.values()) if (a.foot.distanceToSqr(near) < 81 && clock - a.born < 40) return clock - a.born + partial;
        return -1;
    }

    // ------------------------------------------------------------------------------------------------ each tick

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        ARCHES.values().removeIf(a -> clock - a.told > 40 || clock > a.shut + Passages.SHUT);
        LocalPlayer p = mc.player;
        if (veil >= 0) {
            veil++;
            boolean here = p != null && veil > 8 && mc.level.getChunkSource().hasChunk(p.chunkPosition().x, p.chunkPosition().z) && mc.levelRenderer.isSectionCompiled(p.blockPosition());
            if (lifting < 0 && (here || veil > 200)) lifting = 0;
            if (lifting >= 0 && ++lifting > 28) veil = lifting = -1;
        }
        for (var en : ARCHES.entrySet()) {
            Arch a = en.getValue();
            long age = clock - a.born;
            if (p != null && age >= Passages.OPEN && clock < a.shut && veil < 0) push(p, en.getKey(), a);
            motes(a, age, mc.level.random);
        }
    }

    /** A body against the wall does not move any more, so the server is told that she walks on. */
    private static void push(LocalPlayer p, long id, Arch a) {
        Vec3 r = p.position().subtract(a.foot);
        double off = r.x * a.face.getStepX() + r.z * a.face.getStepZ(), aside = Math.abs(r.x * a.face.getStepZ() - r.z * a.face.getStepX());
        if (off > 0.45 || off < -0.7 || aside > Passages.HALF) return;
        float s = Mth.sin(p.getYRot() * Mth.DEG_TO_RAD), c = Mth.cos(p.getYRot() * Mth.DEG_TO_RAD);
        double x = p.input.leftImpulse * c - p.input.forwardImpulse * s, z = p.input.forwardImpulse * c + p.input.leftImpulse * s;
        if (-(x * a.face.getStepX() + z * a.face.getStepZ()) > 0.15) PacketDistributor.sendToServer(new LabyrinthPayloads.Push(id));
    }

    /** Light flies off the line while it is drawn, and drifts in once it is open: the dark in there draws breath. */
    private static void motes(Arch a, long age, RandomSource rnd) {
        if (age >= 0 && age < Passages.DRAWN) {
            double[] at = outline((float) StrangerRenderer.smooth((age + 0.5f) / Passages.DRAWN), 0);
            for (int i = 0; i < 2; i++)
                LightStreaks.add(on(a, at[0], at[1], 0.05), dir(a, (rnd.nextDouble() - 0.5) * 0.14, rnd.nextDouble() * 0.12, 0.03 + rnd.nextDouble() * 0.08), LIGHT, 9 + rnd.nextInt(8), 0.008f, 0.018f);
        } else if (age > Passages.OPEN && clock < a.shut && rnd.nextInt(3) == 0) {
            double[] at = outline(rnd.nextFloat(), 1);
            LightStreaks.add(on(a, at[0] * 1.3, at[1] * 1.05, 0.5 + rnd.nextDouble() * 0.5), dir(a, -at[0] * 0.05, (MID - at[1]) * 0.04, -0.055), LIGHT, 13, 0, 0.012f);
        }
    }

    private static Vec3 on(Arch a, double u, double v, double off) {
        return a.foot.add(dir(a, u, v, off));
    }

    private static Vec3 dir(Arch a, double u, double v, double off) {
        Direction s = a.face.getClockWise();
        return new Vec3(s.getStepX() * u + a.face.getStepX() * off, v, s.getStepZ() * u + a.face.getStepZ() * off);
    }

    // ------------------------------------------------------------------------------------------------ the arch

    /** A point of the outline, t once round from the middle of the bottom; m from the ring (0) to the arch (1), and a little past it. */
    private static double[] outline(float t, float m) {
        double w = t * Math.PI * 2, x = Math.sin(w), y = -Math.cos(w);
        double cu = x * RADIUS, cv = MID + y * RADIUS;
        double au, av;
        // the same turn, drawn out to an arch with a flat sill
        if (y > 0) {
            au = x * WIDE;
            av = SIDES + y * (HIGH - SIDES);
        } else {
            double k = Math.max(Math.abs(x), Math.abs(y));
            au = x / k * WIDE;
            av = SIDES + y / k * (SIDES - 0.03);
        }
        return new double[]{Mth.lerp(m, cu, au), Mth.lerp(m, cv, av)};
    }

    private static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || ARCHES.isEmpty() && gates.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        float partial = mc.isPaused() ? 0 : e.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = e.getPoseStack().last();
        gates(buffers.getBuffer(WitchRenderTypes.VEIL), pose, cam);
        buffers.endBatch(WitchRenderTypes.VEIL);
        for (Arch a : ARCHES.values()) if (a.foot.distanceToSqr(cam) < 96 * 96) arch(a, buffers, pose, cam, partial);
    }

    private static void arch(Arch a, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, PoseStack.Pose pose, Vec3 cam, float partial) {
        Vec3 to = cam.subtract(a.foot);
        Direction s = a.face.getClockWise();
        double eu = to.x * s.getStepX() + to.z * s.getStepZ(), ev = to.y, eo = to.x * a.face.getStepX() + to.z * a.face.getStepZ();
        // on a wall: from behind there is nothing to be seen
        if (eo < 0.02) return;
        float age = clock - a.born + partial, shut = a.shut == Long.MAX_VALUE ? 0 : Math.max(0, clock - a.shut + partial);
        float drawn = StrangerRenderer.smooth(age / Passages.DRAWN);
        float open = age < Passages.DRAWN ? 0 : StrangerRenderer.spring((age - Passages.DRAWN) / 24);
        float close = StrangerRenderer.smooth(shut / 14), gone = StrangerRenderer.smooth((shut - 11) / 14);
        float m = shut > 0 ? 1 - close : open;
        // closing, it draws itself together to a ring again, and the ring to a point
        double small = 1 - gone;
        float glow = (1 - StrangerRenderer.smooth((shut - 20) / 6)) * (0.88f + 0.12f * StrangerRenderer.drift(age * 2, 0.4f));
        double[][] line = new double[N][];
        for (int i = 0; i < N; i++) {
            double[] q = outline(i / (float) N, m);
            line[i] = new double[]{q[0] * small, MID + (q[1] - MID) * small};
        }
        float deep = Mth.clamp(shut > 0 ? 1 - StrangerRenderer.smooth((shut - 6) / 12) : open, 0, 1);
        Pen pen = new Pen(a, cam, pose);
        if (deep > 0) {
            VertexConsumer black = buffers.getBuffer(WitchRenderTypes.VEIL);
            for (int i = 0; i < N; i++) {
                double[] p = line[i], q = line[(i + 1) % N];
                pen.quad(black, 0, MID, p[0], p[1], q[0], q[1], 0, MID, 0.012, 0x05040A, deep, deep);
            }
            buffers.endBatch(WitchRenderTypes.VEIL);
            float ran = a.ran < 0 ? -1 : clock - a.ran + partial;
            double he = ran < 0 ? -1 : 0.8 + ran * 0.25;
            tunnel(pen, buffers, line, eu, ev, eo, age, deep, he, 60);
            if (he > 0 && he < 26) {
                him(pen, buffers, line, eu, ev, eo, he, ran, deep);
                tunnel(pen, buffers, line, eu, ev, eo, age, deep, -1, he);
            }
        }
        VertexConsumer light = buffers.getBuffer(WitchRenderTypes.GLOW);
        int upTo = Mth.ceil(drawn * N);
        for (int i = 0; i < upTo; i++) {
            double[] p = line[i], q = line[(i + 1) % N];
            // the part just drawn is white hot
            float hot = Mth.clamp(1 - (drawn * N - i) / 14f, 0, 1) * (age < Passages.DRAWN + 6 ? 1 : 0);
            pen.line(light, p, q, 0.2, 0.018, LIGHT, 0.17f * glow);
            pen.line(light, p, q, 0.075, 0.02, LIGHT, 0.5f * glow);
            pen.line(light, p, q, 0.03 + 0.03 * hot, 0.022, HOT, 0.95f * glow);
        }
        // the glyph inside it: drawn with the ring, and gone down into the dark ahead of him when it opens
        float in = age < Passages.DRAWN ? 0 : (age - Passages.DRAWN) * (age - Passages.DRAWN) * 0.035f;
        if (in < 14) {
            List<float[]> strokes = glyph();
            double k = eo / (eo + in), scale = RADIUS / GlyphLibrary.OUTER_RADIUS;
            float all = drawn * strokes.size(), fade = 1 / (1 + in * 0.35f);
            for (int i = 0; i < strokes.size() && i < all; i++) {
                float[] f = strokes.get(i);
                int n = Mth.floor(Math.min(1, all - i) * (f.length / 2 - 1));
                for (int j = 0; j < n; j++) {
                    double[] p = {eu + (f[j * 2] * scale - eu) * k, ev + (MID + f[j * 2 + 1] * scale - ev) * k}, q = {eu + (f[j * 2 + 2] * scale - eu) * k, ev + (MID + f[j * 2 + 3] * scale - ev) * k};
                    if (in > 0 && !clip(line, p, q)) continue;
                    pen.line(light, p, q, 0.09 * k, 0.018, LIGHT, 0.3f * fade);
                    pen.line(light, p, q, 0.032 * k, 0.02, HOT, 0.85f * fade);
                }
            }
        }
        // its light on the ground before it
        float spill = 0.16f * glow * drawn * (float) small;
        for (int i = 0; i < 12; i++) {
            double b = Math.PI * i / 12, c = Math.PI * (i + 1) / 12;
            pen.floor(light, Math.cos(b) * 1.9, Math.sin(b) * 1.7, Math.cos(c) * 1.9, Math.sin(c) * 1.7, spill);
        }
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    /** The outline again and again down the passage, drifting slowly inward, from depth {@code from} (or the wall) to {@code to}. */
    private static void tunnel(Pen pen, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, double[][] line, double eu, double ev, double eo, float age, float deep, double from, double to) {
        VertexConsumer light = buffers.getBuffer(WitchRenderTypes.GLOW);
        double drift = age * 0.022 % 1.6;
        for (int d = 9; d >= 0; d--) {
            double at = (d + drift / 1.6) * 1.6;
            if (at < 0.15 || at < from || at >= to) continue;
            double k = eo / (eo + at);
            float a = deep * 0.55f * (float) (Math.exp(-at * 0.2) * Mth.clamp((at - 0.15) / 1.2, 0, 1));
            for (int i = 0; i < N; i++) {
                double[] p = line[i], q = line[(i + 1) % N];
                double[] b = {eu + (p[0] - eu) * k, ev + (p[1] - ev) * k}, c = {eu + (q[0] - eu) * k, ev + (q[1] - ev) * k};
                if (!clip(line, b, c)) continue;
                pen.line(light, b, c, 0.16 * k, 0.015, LIGHT, a * 0.28f);
                pen.line(light, b, c, 0.045 * k, 0.016, LIGHT, a);
            }
        }
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    /** Him in there, from behind: the cone of the hat, its brim, and the cloak thrown from side to side as he runs. */
    private static final double[][] HAT = {{0, 2.62}, {0.2, 2.1}, {-0.2, 2.1}}, CLOAK = {{0.17, 1.8}, {0.34, 1.1}, {0.42, 0.42}, {-0.42, 0.42}, {-0.34, 1.1}, {-0.17, 1.8}};

    private static void him(Pen pen, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, double[][] line, double eu, double ev, double eo, double at, float ran, float deep) {
        double k = eo / (eo + at), step = ran * 0.55, bob = Math.abs(Math.sin(step)) * 0.08, sway = Math.sin(step) * 0.05, late = Math.sin(step - 0.9) * 0.16;
        List<double[][]> shapes = new ArrayList<>();
        shapes.add(moved(CLOAK, sway, bob, late));
        shapes.add(moved(new double[][]{{0.5, 2.1}, {0.42, 2.03}, {-0.42, 2.03}, {-0.5, 2.1}, {-0.2, 2.18}, {0.2, 2.18}}, sway, bob, late));
        shapes.add(moved(HAT, sway * 1.3, bob, late));
        // his feet, the one behind the other
        for (int f = -1; f <= 1; f += 2) {
            double lift = Math.max(0, Math.sin(step) * f) * 0.22;
            shapes.add(moved(new double[][]{{f * 0.13 + 0.07, 0.5}, {f * 0.13 + 0.07, lift}, {f * 0.13 - 0.07, lift}, {f * 0.13 - 0.07, 0.5}}, sway, bob, 0));
        }
        float there = deep * Mth.clamp((26 - (float) at) / 8, 0, 1);
        VertexConsumer black = buffers.getBuffer(WitchRenderTypes.VEIL);
        List<double[][]> seen = new ArrayList<>();
        for (double[][] shape : shapes) {
            double[][] flat = new double[shape.length][];
            for (int i = 0; i < shape.length; i++) flat[i] = new double[]{eu + (shape[i][0] - eu) * k, ev + (shape[i][1] - ev) * k};
            flat = within(flat, line);
            if (flat.length < 3) continue;
            seen.add(flat);
            for (int i = 1; i + 1 < flat.length; i++)
                pen.quad(black, flat[0][0], flat[0][1], flat[i][0], flat[i][1], flat[i + 1][0], flat[i + 1][1], flat[0][0], flat[0][1], 0.017, 0x020104, there, there);
        }
        buffers.endBatch(WitchRenderTypes.VEIL);
        VertexConsumer light = buffers.getBuffer(WitchRenderTypes.GLOW);
        for (double[][] flat : seen) for (int i = 0; i < flat.length; i++)
            pen.line(light, flat[i], flat[(i + 1) % flat.length], 0.03 * k, 0.018, LIGHT, 0.4f * there * (float) Math.exp(-at * 0.09));
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    private static double[][] moved(double[][] shape, double sway, double bob, double late) {
        double[][] out = new double[shape.length][];
        // what hangs lowest comes last
        for (int i = 0; i < shape.length; i++) out[i] = new double[]{shape[i][0] + sway + late * Mth.clamp((1.8 - shape[i][1]) / 1.4, 0, 1), shape[i][1] + bob};
        return out;
    }

    /** Cuts the line p to q to what lies inside the outline (which bulges outward everywhere); false if nothing does. */
    private static boolean clip(double[][] line, double[] p, double[] q) {
        double from = 0, to = 1, dx = q[0] - p[0], dy = q[1] - p[1];
        for (int i = 0; i < line.length; i++) {
            double[] a = line[i], b = line[(i + 1) % line.length];
            double nx = -(b[1] - a[1]), ny = b[0] - a[0];
            double here = (p[0] - a[0]) * nx + (p[1] - a[1]) * ny, by = dx * nx + dy * ny;
            if (Math.abs(by) < 1e-12) {
                if (here < 0) return false;
            } else if (by > 0) from = Math.max(from, -here / by);
            else to = Math.min(to, -here / by);
            if (from >= to) return false;
        }
        double px = p[0], py = p[1];
        p[0] = px + dx * from;
        p[1] = py + dy * from;
        q[0] = px + dx * to;
        q[1] = py + dy * to;
        return true;
    }

    /** The part of a shape that lies inside the outline. */
    private static double[][] within(double[][] shape, double[][] line) {
        List<double[]> now = List.of(shape);
        for (int i = 0; i < line.length && !now.isEmpty(); i++) {
            double[] a = line[i], b = line[(i + 1) % line.length];
            double nx = -(b[1] - a[1]), ny = b[0] - a[0];
            List<double[]> out = new ArrayList<>();
            for (int j = 0; j < now.size(); j++) {
                double[] p = now.get(j), q = now.get((j + 1) % now.size());
                double hp = (p[0] - a[0]) * nx + (p[1] - a[1]) * ny, hq = (q[0] - a[0]) * nx + (q[1] - a[1]) * ny;
                if (hp >= 0) out.add(p);
                if (hp >= 0 != hq >= 0) {
                    double t = hp / (hp - hq);
                    out.add(new double[]{p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t});
                }
            }
            now = out;
        }
        return now.toArray(double[][]::new);
    }

    /** The lines of his glyph but for its ring, which is the arch's own. */
    private static List<float[]> glyph() {
        if (glyph == null) {
            glyph = new ArrayList<>();
            for (var s : GlyphLibrary.draw(LabyrinthLives.SPELL, RandomSource.create(5), false, InkType.LASTING).strokes()) {
                boolean ring = true;
                float[] f = s.pts();
                for (int i = 0; i + 1 < f.length && ring; i += 2) ring = Math.hypot(f[i], f[i + 1]) > GlyphLibrary.OUTER_RADIUS * 0.9;
                if (!ring) glyph.add(f);
            }
        }
        return glyph;
    }

    private record Pen(Arch a, Vec3 cam, PoseStack.Pose pose) {
        private void put(VertexConsumer vc, double u, double v, double off, int rgb, float alpha) {
            Vec3 p = on(a, u, v, off).subtract(cam);
            vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(Mth.clamp(alpha, 0, 1) * 255));
        }

        void quad(VertexConsumer vc, double au, double av, double bu, double bv, double cu, double cv, double du, double dv, double off, int rgb, float in, float out) {
            put(vc, au, av, off, rgb, in);
            put(vc, bu, bv, off, rgb, out);
            put(vc, cu, cv, off, rgb, out);
            put(vc, du, dv, off, rgb, in);
        }

        /** A line that fades to both sides. */
        void line(VertexConsumer vc, double[] p, double[] q, double wide, double off, int rgb, float alpha) {
            double dx = q[0] - p[0], dy = q[1] - p[1], len = Math.hypot(dx, dy);
            if (len < 1e-6 || alpha < 0.004f) return;
            double nx = -dy / len * wide, ny = dx / len * wide;
            for (int side = -1; side <= 1; side += 2) {
                put(vc, p[0], p[1], off, rgb, alpha);
                put(vc, q[0], q[1], off, rgb, alpha);
                put(vc, q[0] + nx * side, q[1] + ny * side, off, rgb, 0);
                put(vc, p[0] + nx * side, p[1] + ny * side, off, rgb, 0);
            }
        }

        void floor(VertexConsumer vc, double u, double out, double u2, double out2, float alpha) {
            put(vc, 0, 0.02, 0.02, LIGHT, alpha);
            put(vc, u, 0.02, Math.max(0.02, out), LIGHT, 0);
            put(vc, u2, 0.02, Math.max(0.02, out2), LIGHT, 0);
            put(vc, 0, 0.02, 0.02, LIGHT, alpha);
        }
    }

    // ------------------------------------------------------------------------------------------------ the dark

    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private static double deep(int[] g, Vec3 at) {
        double aside = g[3] < 2 ? at.z - g[2] - 0.5 : at.x - g[0] - 0.5;
        if (Math.abs(aside) > g[4] / 2.0 + 0.5 || at.y < g[1] - 1 || at.y > g[1] + g[5] + 1) return -99;
        double d = (g[0] + 0.5 + DX[g[3]] * 0.5 - at.x) * DX[g[3]] + (g[2] + 0.5 + DZ[g[3]] * 0.5 - at.z) * DZ[g[3]];
        return d > 14 ? -99 : d;
    }

    /** The hollow of a gate darkens inward until nothing is seen: veil behind veil, the far one first. */
    private static void gates(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam) {
        for (int[] g : gates) {
            double x = g[0] + 0.5 + DX[g[3]] * 0.5, z = g[2] + 0.5 + DZ[g[3]] * 0.5;
            if (cam.distanceToSqr(x, cam.y, z) > 160 * 160) continue;
            double here = (x - cam.x) * DX[g[3]] + (z - cam.z) * DZ[g[3]];
            double sx = Math.abs(DZ[g[3]]) * (g[4] / 2.0 + 0.4), sz = Math.abs(DX[g[3]]) * (g[4] / 2.0 + 0.4);
            for (double d = 9; d >= 1.5; d -= 0.5) {
                // those behind her are not drawn: what is dark about her is dark before her eyes
                if (d < here + 0.6) break;
                float a = d == 9 ? 1 : 0.05f + 0.035f * (float) d;
                float px = (float) (x - DX[g[3]] * d - cam.x), pz = (float) (z - DZ[g[3]] * d - cam.z), y0 = (float) (g[1] - 0.2 - cam.y), y1 = (float) (g[1] + g[5] + 0.2 - cam.y);
                int al = Math.round(a * 255);
                vc.addVertex(pose, px - (float) sx, y0, pz - (float) sz).setColor(4, 3, 8, al);
                vc.addVertex(pose, px + (float) sx, y0, pz + (float) sz).setColor(4, 3, 8, al);
                vc.addVertex(pose, px + (float) sx, y1, pz + (float) sz).setColor(4, 3, 8, al);
                vc.addVertex(pose, px - (float) sx, y1, pz - (float) sz).setColor(4, 3, 8, al);
            }
        }
    }

    /** How dark it is before her eyes, 0 to 1: for the harness too. */
    public static float darkness(float partial) {
        float out = 0;
        if (veil >= 0) out = lifting < 0 ? 1 : 1 - StrangerRenderer.smooth((lifting + partial) / 28);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return out;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (int[] g : gates) {
            double d = deep(g, eye);
            if (d > 3) out = Math.max(out, StrangerRenderer.smooth((float) (d - 3) / 3.2f));
        }
        return out;
    }

    private static void dark(GuiGraphics g, DeltaTracker delta) {
        float k = darkness(delta.getGameTimeDeltaPartialTick(false));
        if (k > 0.003f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(k * 255) << 24 | 0x050409);
    }

    /** The dark stands in for the loading screen, which would let go of every key she holds. */
    private static void onScreen(ScreenEvent.Opening e) {
        if (veil < 0 || Minecraft.getInstance().options.hideGui || !(e.getNewScreen() instanceof ReceivingLevelScreen)) return;
        if (e.getCurrentScreen() != null) e.setNewScreen(null);
        else e.setCanceled(true);
    }
}
