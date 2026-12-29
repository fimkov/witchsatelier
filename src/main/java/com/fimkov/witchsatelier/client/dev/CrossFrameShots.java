package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Every single frame round a crossing, as she sees it: a small picture of each, how long it took, and where the eye
 * was. A film at a fixed rate can miss a blink of one frame, and cannot tell a slow frame from a repeated one.
 */
final class CrossFrameShots {
    private CrossFrameShots() {}

    private static final int W = 640, H = 400, BEFORE = 14, AFTER = 70;

    private record Frame(NativeImage img, double ms, Vec3 eye, boolean elsewhere) {}

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("crossframes_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        Vec3 at = new Vec3(1.5, 222.62, 0.5);
        out.add(new VisualCheck.Shot("crossframes_back_lan", 320, WaymarkShots::crossNetherStage, at, 90, 0, true));
        out.add(new VisualCheck.Shot("crossframes_gate_lag", 320, CrossFrameShots::gateStage, at, 90, 0, true));
        for (String net : List.of("lan", "lag")) {
            out.add(new VisualCheck.Shot("crossframes_plain_" + net, 260, WaymarkShots::crossPlainStage, at, 90, 0, true));
            out.add(new VisualCheck.Shot("crossframes_near_" + net, 260, WaymarkShots::crossNearStage, at, 90, 0, true));
            out.add(new VisualCheck.Shot("crossframes_far_" + net, 260, CrossFrameShots::farStage, at, 90, 0, true));
            out.add(new VisualCheck.Shot("crossframes_nether_" + net, 320, WaymarkShots::crossNetherStage, at, 90, 0, true));
        }
        return out;
    }

    /** The far room without its spring: the water spreads to the wall and washes the ring away before the film begins. */
    private static void farStage(net.minecraft.server.level.ServerLevel l) {
        WaymarkShots.crossFarStage(l);
        l.setBlock(WaymarkShots.FAR1200.offset(-3, 1, -2), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
    }

    /** The window to the Nether behind closed gates: she walks at them on a slow line, and has to be stopped by them. */
    private static void gateStage(net.minecraft.server.level.ServerLevel l) {
        WaymarkShots.crossNetherStage(l);
        for (int y = 1; y <= 4; y++) for (int z = -3; z <= 3; z++) l.setBlock(new net.minecraft.core.BlockPos(-5, 220 + y, z),
                net.minecraft.world.level.block.Blocks.OAK_FENCE_GATE.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, net.minecraft.core.Direction.EAST), 3);
    }

    private static final ArrayDeque<Frame> FRAMES = new ArrayDeque<>();
    private static RenderTarget small;
    private static long last;
    private static int since = -1;
    private static boolean running, saved;
    private static Vec3 lastEye;
    private static Object firstLevel, lastLevel;
    private static String name = "";

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.player == null || mc.getConnection() == null) return;
        CrossSpeedShots.slow(mc, now.name().contains("_gate") ? 100 : now.name().endsWith("lag") ? 40 : 0, 0);
        if (mc.getSingleplayerServer() != null) WaymarkShots.runDue(mc.getSingleplayerServer());
        if (!now.name().equals(name)) {
            name = now.name();
            drop();
            saved = running = false;
            since = -1;
            lastEye = null;
        }
        if (name.contains("_gate")) {
            int walk = Math.max(-1, 220 - timer);
            if (walk == 0) firstLevel = mc.level;
            WaymarkShots.crossTick(mc, walk);
            // at a run
            if (walk >= 20 && walk < 60) mc.player.setDeltaMovement(-0.28, mc.player.getDeltaMovement().y, 0);
            if (walk == 90) WitchsAtelier.LOGGER.info("[crossframes] gate: eye {} {}", mc.player.getX(), mc.level == firstLevel ? "held by the gates" : "TAKEN THROUGH THEM");
            return;
        }
        if (name.contains("_back")) {
            backTick(mc, Math.max(-1, 220 - timer));
            return;
        }
        int film = Math.max(-1, 150 - timer);
        if (film == 0) firstLevel = mc.level;
        if (now.name().contains("_plain")) WaymarkShots.plainTick(mc, film, 150, 0.22);
        else WaymarkShots.crossTick(mc, film);
        running = film >= 15 && !saved;
    }

    /** What the render thread was at during the frame being drawn, sampled every few milliseconds. */
    private static final java.util.concurrent.ConcurrentLinkedQueue<StackTraceElement[]> SAMPLES = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static Thread sampler;

    private static void sample(Thread render) {
        if (sampler != null) return;
        sampler = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(4);
                } catch (InterruptedException e) {
                    return;
                }
                if (running) SAMPLES.add(render.getStackTrace());
            }
        }, "crossframes sampler");
        sampler.setDaemon(true);
        sampler.start();
    }

    /** Logs where a long frame went: the calls most samples had in common, outermost first. */
    private static void explain(double ms) {
        java.util.Map<String, Integer> n = new java.util.HashMap<>();
        int all = 0;
        for (StackTraceElement[] st; (st = SAMPLES.poll()) != null; all++) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (StackTraceElement el : st) {
                String c = el.getClassName();
                if (seen.add(c.substring(c.lastIndexOf('.') + 1) + "." + el.getMethodName())) n.merge(c.substring(c.lastIndexOf('.') + 1) + "." + el.getMethodName(), 1, Integer::sum);
            }
        }
        if (ms < 45 || all == 0) return;
        StringBuilder b = new StringBuilder();
        int total = all;
        n.entrySet().stream().filter(e -> e.getValue() * 10 >= total && e.getValue() < total).sorted((x, y) -> y.getValue() - x.getValue()).limit(70)
                .forEach(e -> b.append(' ').append(e.getKey()).append('=').append(e.getValue()));
        WitchsAtelier.LOGGER.info("[cfslow] {} frame {} {} ms, {} samples:{}", name, since, String.format(Locale.ROOT, "%.0f", ms), all, b);
    }

    private static int backAt = -1;

    /** Through to the Nether, round, and back through the same pair: the way back is filmed. */
    private static void backTick(Minecraft mc, int film) {
        if (film <= 0) {
            firstLevel = mc.level;
            backAt = -1;
        }
        if (backAt < 0 && film > 0 && mc.level != firstLevel) backAt = film;
        int on = backAt < 0 ? -1 : film - backAt;
        if (on < 20) WaymarkShots.crossTick(mc, film);
        if (on == 30) {
            mc.player.setYRot(90);
            mc.player.yRotO = 90;
        }
        if (on >= 45 && on < 90) mc.player.setDeltaMovement(-0.22, mc.player.getDeltaMovement().y, 0);
        running = on >= 40 && !saved;
    }

    /** After each frame drawn. */
    static void frame(Minecraft mc) {
        long t = System.nanoTime();
        double ms = (t - last) / 1e6;
        last = t;
        sample(Thread.currentThread());
        if (since >= 0 && since < 25 || running && lastLevel != null && mc.level != lastLevel) explain(ms);
        else SAMPLES.clear();
        if (!running || mc.level == null) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        FRAMES.add(new Frame(grab(mc), ms, eye, mc.level != firstLevel));
        // the picture itself takes time: it is not part of the next frame
        last = System.nanoTime();
        if (since < 0 && lastEye != null && (mc.level != lastLevel || eye.distanceTo(lastEye) > 4)) since = 0;
        lastEye = eye;
        lastLevel = mc.level;
        if (since < 0) {
            while (FRAMES.size() > BEFORE) FRAMES.poll().img().close();
        } else if (++since > AFTER) {
            save(mc);
        }
    }

    private static NativeImage grab(Minecraft mc) {
        if (small == null) small = new TextureTarget(W, H, false, Minecraft.ON_OSX);
        RenderTarget main = mc.getMainRenderTarget();
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, small.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, W, H, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        NativeImage img = net.minecraft.client.Screenshot.takeScreenshot(small);
        main.bindWrite(true);
        return img;
    }

    private static void save(Minecraft mc) {
        saved = true;
        running = false;
        File dir = new File(mc.gameDirectory, "crossframes/" + name);
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (f.getName().endsWith(".png")) f.delete();
        int i = 0, at = FRAMES.size() - since;
        StringBuilder line = new StringBuilder();
        for (Frame f : FRAMES) {
            try {
                f.img().writeToFile(new File(dir, String.format(Locale.ROOT, "%03d.png", i)));
            } catch (Exception e) {
                WitchsAtelier.LOGGER.warn("[crossframes] {}", e.toString());
            }
            line.append(String.format(Locale.ROOT, "%n[cf] %s %d %.1f %.3f %.3f %.3f %s", name, i - at, f.ms(), f.eye().x, f.eye().y, f.eye().z, f.elsewhere() ? "far" : "here"));
            i++;
        }
        WitchsAtelier.LOGGER.info("[crossframes] {} frames, she is through at {}{}", FRAMES.size(), at, line);
        drop();
    }

    private static void drop() {
        for (Frame f : FRAMES) f.img().close();
        FRAMES.clear();
    }
}
