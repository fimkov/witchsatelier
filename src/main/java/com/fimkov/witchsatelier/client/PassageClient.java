package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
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
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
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
import java.util.function.ToDoubleFunction;

/**
 * The way into the labyrinth as it is seen. His glyph draws itself on the wall in light, its ring springs into an arch, and the arch
 * is dark and deep: its outline goes on inward, each copy smaller and fainter, placed as a real passage behind the wall would be
 * from where one stands, and he is seen running away down it. All of it lies on the wall like ink; there is nothing behind. Then the
 * dark before the eyes of whoever walks in, until the place she comes to is there, and the dark deep in the city's gates.
 */
public final class PassageClient {
    private PassageClient() {}

    /** The colour in which the lines of his great spell blaze up when it is undone (FallSky.tear), so that the two are seen to be one. */
    private static final int LIGHT = 0xC4B8FF, HOT = 0xFBF8FF;
    private static final int N = 56;
    private static final double MID = 1.42, RADIUS = 1.22;
    /** Half as wide, how high its straight sides, how high in all. */
    private static final double WIDE = 1.12, SIDES = 1.75, HIGH = 2.86;

    private static final class Arch {
        final Vec3 foot;
        final Direction face;
        long born;
        long shut = Long.MAX_VALUE, told;
        /** He who goes in, from the moment he does, and whether he has been seen off. */
        StrangerEntity he;
        boolean gone;

        Arch(Vec3 foot, Direction face) {
            this.foot = foot;
            this.face = face;
        }
    }

    private static final Map<Long, Arch> ARCHES = new HashMap<>();
    private static List<int[]> gates = List.of();
    private static long clock;
    private static int veil = -1, lifting = -1;
    /** How far she is into an arch she walks into, 0 to 1, now and a tick ago; and how far the rings have come that rush past her in the dark. */
    private static float near, nearWas, rush, rushWas;
    private static List<float[]> glyph;

    public static void register(IEventBus game, IEventBus modBus) {
        LabyrinthPayloads.arch = PassageClient::told;
        LabyrinthPayloads.gates = p -> gates = p.all();
        LabyrinthPayloads.rubble = com.fimkov.witchsatelier.client.fx.RubbleParticle::show;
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
    }

    /** How long ago a passage near there began to be drawn, for the hand that draws it; below 0 if there is none. */
    static float drawing(Vec3 near, float partial) {
        for (Arch a : ARCHES.values()) if (a.foot.distanceToSqr(near) < 81 && clock - a.born < 40) return clock - a.born + partial;
        return -1;
    }

    /** Where on the wall the line is growing just then. */
    static Vec3 tip(Vec3 near, float partial) {
        for (Arch a : ARCHES.values()) if (a.foot.distanceToSqr(near) < 81 && clock - a.born < 40) {
            double[] at = outline(StrangerRenderer.smooth((clock - a.born + partial) / Passages.DRAWN), 0);
            return on(a, at[0], at[1], 0);
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------------ each tick

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        ARCHES.values().removeIf(a -> clock - a.told > 40 || clock > a.shut + Passages.SHUT);
        LocalPlayer p = mc.player;
        nearWas = near;
        rushWas = rush;
        float in = 0;
        if (veil >= 0) {
            veil++;
            boolean here = p != null && veil > 12 && mc.level.getChunkSource().hasChunk(p.chunkPosition().x, p.chunkPosition().z) && mc.levelRenderer.isSectionCompiled(p.blockPosition());
            if (lifting < 0 && (here || veil > 200)) lifting = 0;
            if (lifting >= 0 && ++lifting > 28) veil = lifting = -1;
        }
        for (var en : ARCHES.entrySet()) {
            Arch a = en.getValue();
            long age = clock - a.born;
            if (p != null && age >= Passages.OPEN && clock < a.shut && veil < 0) in = Math.max(in, push(p, en.getKey(), a));
            motes(a, age, mc.level.random);
            if (!a.gone) follow(a, mc);
        }
        near = Mth.approach(near, in, in > near ? 0.3f : 0.15f);
        rush = near > 0 || veil >= 0 ? rush + 0.02f + 0.05f * Math.max(near, veil >= 0 ? 1 : 0) : 0;
        if (p != null) signs(mc, mc.level.random);
    }

    /** A body against the wall does not move any more, so the server is told that she walks on. Gives how far in she is, by her own steps. */
    private static float push(LocalPlayer p, long id, Arch a) {
        Vec3 r = p.position().subtract(a.foot);
        double off = r.x * a.face.getStepX() + r.z * a.face.getStepZ(), aside = Math.abs(r.x * a.face.getStepZ() - r.z * a.face.getStepX());
        if (off > 1.9 || off < -0.7 || aside > Passages.HALF + 0.2 || Math.abs(r.y) > 1.4) return 0;
        float s = Mth.sin(p.getYRot() * Mth.DEG_TO_RAD), c = Mth.cos(p.getYRot() * Mth.DEG_TO_RAD);
        double x = p.input.leftImpulse * c - p.input.forwardImpulse * s, z = p.input.forwardImpulse * c + p.input.leftImpulse * s;
        if (-(x * a.face.getStepX() + z * a.face.getStepZ()) <= 0.15) return 0;
        if (off <= 0.45 && aside <= Passages.HALF) PacketDistributor.sendToServer(new LabyrinthPayloads.Push(id));
        return StrangerRenderer.smooth((float) (1.9 - off) / 1.5f);
    }

    /** Light flies off the line while it is drawn, and drifts in once it is open: the dark in there draws breath. */
    private static void motes(Arch a, long age, RandomSource rnd) {
        if (age >= 0 && age < Passages.DRAWN) {
            Vec3 tip = tip(a.foot, 0.5f);
            for (StrangerEntity e : Minecraft.getInstance().level.getEntitiesOfClass(StrangerEntity.class, AABB.ofSize(a.foot, 9, 5, 9))) if (tip != null && e.runPhase() == StrangerRun.Phase.DRAW) {
                Vec3 to = tip.subtract(e.position().add(0, 1.15, 0)), hand = e.position().add(0, 1.15, 0).add(to.normalize().scale(0.7));
                LightStreaks.add(hand, tip.subtract(hand).scale(0.16), HOT, 8, 0, 0.022f);
            }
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
        for (Arch a : ARCHES.values()) if (a.foot.distanceToSqr(cam) < 96 * 96) arch(a, buffers.getBuffer(WitchRenderTypes.LAYERS), pose, cam, partial);
        buffers.endBatch(WitchRenderTypes.LAYERS);
    }

    private static void arch(Arch a, VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, float partial) {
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
            for (int i = 0; i < N; i++) {
                double[] p = line[i], q = line[(i + 1) % N];
                pen.quad(vc, 0, MID, p[0], p[1], q[0], q[1], 0, MID, 0.012, 0x05040A, deep, deep);
            }
            double he = a.he == null || shut > 0 ? -1 : Math.max(0, depth(a, a.he.getPosition(partial)));
            tunnel(pen, vc, line, eu, ev, eo, age, deep, he, 60, 0.015);
            if (he >= 0) {
                var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                buffers.endBatch(WitchRenderTypes.LAYERS);
                him(a, pose, cam, line, eu, ev, eo, partial);
                vc = buffers.getBuffer(WitchRenderTypes.LAYERS);
                tunnel(pen, vc, line, eu, ev, eo, age, deep, -1, he, 0.085);
            }
        }
        int upTo = Mth.ceil(drawn * N);
        for (int i = 0; i < upTo; i++) {
            double[] p = line[i], q = line[(i + 1) % N];
            // the part just drawn is white hot
            float hot = Mth.clamp(1 - (drawn * N - i) / 14f, 0, 1) * (age < Passages.DRAWN + 6 ? 1 : 0);
            pen.line(vc, p, q, 0.2, 0.018, LIGHT, 0.17f * glow);
            pen.line(vc, p, q, 0.075, 0.02, LIGHT, 0.5f * glow);
            pen.line(vc, p, q, 0.03 + 0.03 * hot, 0.022, HOT, 0.95f * glow);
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
                    pen.line(vc, p, q, 0.09 * k, 0.018, LIGHT, 0.3f * fade);
                    pen.line(vc, p, q, 0.032 * k, 0.02, HOT, 0.85f * fade);
                }
            }
        }
        // its light on the ground before it
        float spill = 0.16f * glow * drawn * (float) small;
        for (int i = 0; i < 12; i++) {
            double b = Math.PI * i / 12, c = Math.PI * (i + 1) / 12;
            pen.floor(vc, Math.cos(b) * 1.9, Math.sin(b) * 1.7, Math.cos(c) * 1.9, Math.sin(c) * 1.7, spill);
        }
    }

    /** The outline again and again down the passage, drifting slowly inward, from depth {@code from} (or the wall) to {@code to}. */
    private static void tunnel(Pen pen, VertexConsumer vc, double[][] line, double eu, double ev, double eo, float age, float deep, double from, double to, double off) {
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
                pen.line(vc, b, c, 0.16 * k, off, LIGHT, a * 0.28f);
                pen.line(vc, b, c, 0.045 * k, off + 0.001, LIGHT, a);
            }
        }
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

    // ------------------------------------------------------------------------------------------------ him in there

    /**
     * He himself runs on in the dark behind the wall: what is drawn of him is laid on the wall as it would be seen through the arch from
     * where one stands, cut to the arch and darker the deeper he is. Of him only what is behind the wall; the rest is where it is.
     */
    private static void him(Arch a, PoseStack.Pose pose, Vec3 cam, double[][] line, double eu, double ev, double eo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        StrangerEntity e = a.he;
        Vec3 at = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
        double deep = depth(a, at);
        if (deep < -1.6) return;
        var buffers = mc.renderBuffers().bufferSource();
        var how = mc.getEntityRenderDispatcher().getRenderer(e);
        // it is the light of the arch that falls on his back
        BlockPos before = BlockPos.containing(a.foot.add(dir(a, 0, 1, 0.5)));
        int light = LightTexture.pack(Math.max(6, mc.level.getBrightness(LightLayer.BLOCK, before)), mc.level.getBrightness(LightLayer.SKY, before));
        float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        PoseStack to = new PoseStack();
        to.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        // gone from the world already, but not yet all through the wall
        if (e.isRemoved() && deep < 1) {
            how.render(e, yaw, partial, to, buffers, light);
            buffers.endBatch();
        }
        how.render(e, yaw, partial, to, type -> new OnWall(buffers.getBuffer(type), a, pose, cam, line, eu, ev, eo, deep), light);
        buffers.endBatch();
    }

    /** How far behind the wall that place is. */
    private static double depth(Arch a, Vec3 at) {
        Vec3 r = at.subtract(a.foot);
        return -(r.x * a.face.getStepX() + r.z * a.face.getStepZ());
    }

    /** Takes the four-cornered faces of a model and gives on what is seen of them through the arch. */
    private static final class OnWall implements VertexConsumer {
        private final VertexConsumer to;
        private final Arch a;
        private final PoseStack.Pose pose;
        private final Vec3 cam;
        private final double[][] line;
        private final double eu, ev, eo, mid;
        /** Of each corner: along the wall, up, how deep, then u, v, colour, overlay, light and normal. */
        private final double[][] face = new double[4][];
        private int n = -1;

        OnWall(VertexConsumer to, Arch a, PoseStack.Pose pose, Vec3 cam, double[][] line, double eu, double ev, double eo, double mid) {
            this.to = to;
            this.a = a;
            this.pose = pose;
            this.cam = cam;
            this.line = line;
            this.eu = eu;
            this.ev = ev;
            this.eo = eo;
            this.mid = mid;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            Vec3 r = new Vec3(x, y, z).add(cam).subtract(a.foot);
            Direction s = a.face.getClockWise();
            face[++n] = new double[]{r.x * s.getStepX() + r.z * s.getStepZ(), r.y, -(r.x * a.face.getStepX() + r.z * a.face.getStepZ()), 0, 0, 255, 255, 255, 255, 0, 0, 0, 0, 0, 0, 0};
            return this;
        }

        private VertexConsumer put(int at, double... of) {
            System.arraycopy(of, 0, face[n], at, of.length);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int alpha) {
            return put(5, r, g, b, alpha);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return put(3, u, v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return put(9, u, v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return put(11, u, v);
        }

        /** The last thing told of a corner. */
        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            put(13, x, y, z);
            if (n == 3) {
                n = -1;
                give();
            }
            return this;
        }

        private void give() {
            List<double[]> now = List.of(face[0].clone(), face[1].clone(), face[2].clone(), face[3].clone());
            now = cut(now, p -> p[2] - 0.01);
            for (double[] p : now) {
                double k = eo / (eo + p[2]);
                p[0] = eu + (p[0] - eu) * k;
                p[1] = ev + (p[1] - ev) * k;
            }
            for (int i = 0; i < line.length && now.size() > 2; i++) {
                double[] b = line[i], c = line[(i + 1) % line.length];
                double nx = -(c[1] - b[1]), ny = c[0] - b[0];
                now = cut(now, p -> (p[0] - b[0]) * nx + (p[1] - b[1]) * ny);
            }
            for (int i = 1; i + 1 < now.size(); i++) {
                out(now.get(0));
                out(now.get(i));
                out(now.get(i + 1));
                out(now.get(i + 1));
            }
        }

        private void out(double[] p) {
            // his near side lies over his far side, by a hair
            Vec3 at = on(a, p[0], p[1], 0.05 - 0.028 * Mth.clamp((p[2] - mid) / 1.6, -1, 1)).subtract(cam);
            double dark = Math.exp(-p[2] * 0.2) * Mth.clamp((13 - p[2]) / 5, 0, 1);
            to.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor((int) (p[5] * dark), (int) (p[6] * dark), (int) (p[7] * dark), (int) p[8])
                    .setUv((float) p[3], (float) p[4]).setUv1((int) p[9], (int) p[10]).setUv2((int) p[11], (int) p[12]).setNormal((float) p[13], (float) p[14], (float) p[15]);
        }

        private static List<double[]> cut(List<double[]> shape, ToDoubleFunction<double[]> in) {
            List<double[]> out = new ArrayList<>();
            for (int j = 0; j < shape.size(); j++) {
                double[] p = shape.get(j), q = shape.get((j + 1) % shape.size());
                double hp = in.applyAsDouble(p), hq = in.applyAsDouble(q);
                if (hp >= 0) out.add(p);
                if (hp >= 0 != hq >= 0) {
                    double[] m = p.clone();
                    for (int k = 0; k < 5; k++) m[k] += (q[k] - p[k]) * hp / (hp - hq);
                    out.add(m);
                }
            }
            return out;
        }
    }

    /** Keeps hold of him who goes in, and once he is gone from the world lets him run on until the dark has him. */
    private static void follow(Arch a, Minecraft mc) {
        if (a.he == null) {
            for (StrangerEntity e : mc.level.getEntitiesOfClass(StrangerEntity.class, AABB.ofSize(a.foot, 8, 6, 8))) if (e.runPhase() == StrangerRun.Phase.GO) a.he = e;
            return;
        }
        StrangerEntity e = a.he;
        if (!e.isRemoved()) return;
        double deep = depth(a, e.position());
        if (deep > 13) {
            a.he = null;
            a.gone = true;
            return;
        }
        e.setOldPosAndRot();
        e.yBodyRotO = e.yBodyRot;
        e.yHeadRotO = e.yHeadRot;
        e.tickCount++;
        Vec3 r = e.position().subtract(a.foot);
        Direction s = a.face.getClockWise();
        double u = r.x * s.getStepX() + r.z * s.getStepZ();
        e.setPos(e.position().add(dir(a, -u * 0.25, -r.y * 0.3, -0.31)));
        float in = a.face.getOpposite().toYRot();
        e.setYRot(Mth.approachDegrees(e.getYRot(), in, 20));
        e.yBodyRot = e.getYRot();
        e.yHeadRot = Mth.approachDegrees(e.yHeadRot, in, 20);
        e.walkAnimation.update(1, 0.4f);
    }

    /** His own small signs: a glint on the mask's eye while he stands and looks, and light shaken off as he runs, that shows which way he went. */
    private static void signs(Minecraft mc, RandomSource rnd) {
        for (StrangerEntity e : mc.level.getEntitiesOfClass(StrangerEntity.class, mc.player.getBoundingBox().inflate(48))) {
            var phase = e.runPhase();
            if (phase == StrangerRun.Phase.RUN && clock % 2 == 0)
                LightStreaks.add(e.position().add((rnd.nextDouble() - 0.5) * 0.5, 0.3 + rnd.nextDouble() * 1.1, (rnd.nextDouble() - 0.5) * 0.5),
                        e.getDeltaMovement().scale(0.2).add(0, 0.01, 0), LIGHT, 34 + rnd.nextInt(16), 0.0006f, 0.02f);
            if (phase == StrangerRun.Phase.LOOK && e.tickCount % 60 == 20) {
                Vec3 eye = e.getEyePosition().add(e.getViewVector(1).scale(0.36)), side = e.getViewVector(1).cross(new Vec3(0, 1, 0)).normalize();
                for (int i = 0; i < 4; i++) LightStreaks.add(eye, side.scale(i < 2 ? (i * 2 - 1) * 0.07 : 0).add(0, i < 2 ? 0 : (i * 2 - 5) * 0.07, 0), HOT, 9, 0, 0.03f);
            }
        }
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
            // from afar the haze of the city lies over it, and it is only another shadow
            float near = 1 - StrangerRenderer.smooth((float) (Math.sqrt(cam.distanceToSqr(x, cam.y, z)) - 45) / 50);
            if (near <= 0) continue;
            double here = (x - cam.x) * DX[g[3]] + (z - cam.z) * DZ[g[3]];
            double sx = Math.abs(DZ[g[3]]) * (g[4] / 2.0 + 0.4), sz = Math.abs(DX[g[3]]) * (g[4] / 2.0 + 0.4);
            for (double d = 9; d >= 1.5; d -= 0.5) {
                // those behind her are not drawn: what is dark about her is dark before her eyes
                if (d < here + 0.6) break;
                float a = d == 9 ? 1 : 0.05f + 0.035f * (float) d;
                float px = (float) (x - DX[g[3]] * d - cam.x), pz = (float) (z - DZ[g[3]] * d - cam.z), y0 = (float) (g[1] - 0.2 - cam.y), y1 = (float) (g[1] + g[5] + 0.2 - cam.y);
                int al = Math.round(a * near * 255);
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
        else out = 0.96f * Mth.lerp(partial, nearWas, near);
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
        float partial = delta.getGameTimeDeltaPartialTick(false), go = Mth.lerp(partial, rushWas, rush);
        if (rush <= 0) return;
        // the arch's own line, again and again, comes towards her and past her: it goes on into the first moment over there
        float bright = veil >= 0 ? lifting < 0 ? 1 : 1 - StrangerRenderer.smooth((lifting + partial - 10) / 18) : StrangerRenderer.smooth(Mth.lerp(partial, nearWas, near) * 1.4f - 0.3f);
        var vc = g.bufferSource().getBuffer(RenderType.gui());
        float unit = g.guiHeight() / 3.4f;
        for (int j = 0; j < 5; j++) {
            float at = (go + j / 5f) % 1, size = 0.06f * (float) Math.exp(at * 4.6f), lit = bright * 0.75f * StrangerRenderer.smooth(at / 0.35f) * (1 - StrangerRenderer.smooth((at - 0.8f) / 0.2f));
            if (lit < 0.01f) continue;
            for (int i = 0; i < N; i++) {
                double[] p = outline(i / (float) N, 1), q = outline((i + 1) / (float) N, 1);
                band(vc, g, p, q, size * unit, 0.99f, 1.01f, HOT, lit, lit);
                band(vc, g, p, q, size * unit, 1.01f, 1.09f, LIGHT, lit * 0.6f, 0);
                band(vc, g, p, q, size * unit, 0.92f, 0.99f, LIGHT, 0, lit * 0.6f);
            }
        }
        g.flush();
    }

    private static void band(VertexConsumer vc, GuiGraphics g, double[] p, double[] q, float size, float in, float out, int rgb, float a, float b) {
        int ai = Math.round(a * 255) << 24 | rgb, bi = Math.round(b * 255) << 24 | rgb;
        double[][] at = {{p[0], p[1], in}, {q[0], q[1], in}, {q[0], q[1], out}, {p[0], p[1], out}};
        for (int i = 3; i >= 0; i--)
            vc.addVertex(g.pose().last(), (float) (g.guiWidth() / 2f + at[i][0] * size * at[i][2]), (float) (g.guiHeight() / 2f - (at[i][1] - MID) * size * at[i][2]), 0).setColor(i < 2 ? ai : bi);
    }

    /** The dark stands in for the loading screen, which would let go of every key she holds. */
    private static void onScreen(ScreenEvent.Opening e) {
        if (veil < 0 || Minecraft.getInstance().options.hideGui || !(e.getNewScreen() instanceof ReceivingLevelScreen)) return;
        if (e.getCurrentScreen() != null) e.setNewScreen(null);
        else e.setCanceled(true);
    }
}
