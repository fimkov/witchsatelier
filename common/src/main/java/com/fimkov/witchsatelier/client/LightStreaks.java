package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Thin streaks of light thrown up and falling back, drawn as lines along their own flight with a bright head and a
 * tail that fades: the sparks off the lit stones in the first episode, and the trail of the Stranger's carriage. Only
 * drawn; each lives a short while under a little gravity and drag.
 */
public final class LightStreaks {
    private static final class Streak {
        double x, y, z, vx, vy, vz, px, py, pz;
        final int color;
        final float life, gravity, width;
        float age;

        Streak(Vec3 at, Vec3 v, int color, float life, float gravity, float width) {
            x = px = at.x; y = py = at.y; z = pz = at.z;
            vx = v.x; vy = v.y; vz = v.z;
            this.color = color;
            this.life = life;
            this.gravity = gravity;
            this.width = width;
        }
    }

    private static final List<Streak> ALL = new ArrayList<>();

    private LightStreaks() {}

    /** One streak from {@code at} with velocity {@code v} (blocks a tick), in {@code rgb}, for {@code life} ticks. */
    public static void add(Vec3 at, Vec3 v, int rgb, float life, float gravity, float width) {
        if (ALL.size() < 600) ALL.add(new Streak(at, v, rgb, life, gravity, width));
    }

    static void tick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            ALL.clear();
            return;
        }
        ALL.removeIf(s -> {
            s.px = s.x; s.py = s.y; s.pz = s.z;
            s.x += s.vx; s.y += s.vy; s.z += s.vz;
            s.vx *= 0.9; s.vz *= 0.9;
            s.vy = s.vy * 0.9 - s.gravity;
            return ++s.age >= s.life;
        });
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ALL.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(WitchRenderTypes.GLOW);
        PoseStack.Pose pose = event.getPoseStack().last();
        for (Streak s : ALL) {
            Vec3 head = new Vec3(Mth.lerp(partial, s.px, s.x), Mth.lerp(partial, s.py, s.y), Mth.lerp(partial, s.pz, s.z));
            Vec3 v = new Vec3(s.vx, s.vy, s.vz);
            double speed = v.length();
            if (speed < 1e-4) continue;
            // the tail is as long as a few ticks of flight, so a fast streak is a long line and a slow one a dot
            Vec3 tail = head.subtract(v.scale(Math.min(3.2, 0.12 / speed + 2.2)));
            Vec3 dir = head.subtract(tail).normalize();
            Vec3 side = dir.cross(head.subtract(eye)).normalize().scale(s.width);
            if (Double.isNaN(side.x)) continue;
            float t = (s.age + partial) / s.life;
            float a = (1 - t * t) * Mth.clamp((s.age + partial) / 1.5f, 0, 1);
            int r = s.color >> 16 & 255, g = s.color >> 8 & 255, b = s.color & 255;
            Vec3 h = head.subtract(eye), tl = tail.subtract(eye);
            put(vc, pose, h.add(side), 255, 248, 225, a);
            put(vc, pose, h.subtract(side), 255, 248, 225, a);
            put(vc, pose, tl.subtract(side.scale(0.2)), r, g, b, 0);
            put(vc, pose, tl.add(side.scale(0.2)), r, g, b, 0);
        }
        buffers.endBatch(WitchRenderTypes.GLOW);
    }

    private static void put(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, int r, int g, int b, float a) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, Math.round(Mth.clamp(a, 0, 1) * 255));
    }
}
