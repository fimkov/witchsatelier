package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.client.fx.WitchRenderTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The three wonders the Stranger describes, illustrated in light. */
final class FestivalVision {
    private static final RenderType WINGS = WitchRenderTypes.vision("stranger_wing");
    private static final RenderType LIGHT = WitchRenderTypes.vision("stranger_ribbon");
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int CREAM = 0xffe6ae, GOLD = 0xe7a85f, AMBER = 0x7d4227;
    private static final int MINT = 0xbafbf0, WATER = 0x75cddb, DEEP = 0x396476;

    private final Vec3 origin, forward, right;

    FestivalVision(Vec3 eye, Vec3 stranger, float yaw) {
        origin = eye;
        Vec3 delta = stranger.subtract(eye).multiply(1, 0, 1);
        forward = delta.lengthSqr() > 0.01 ? delta.normalize() : Vec3.directionFromRotation(0, yaw);
        right = forward.cross(UP);
    }

    void render(PoseStack.Pose pose, MultiBufferSource.BufferSource buffers, Vec3 eye, float t, float darkness) {
        float butterfly = window(t, 16, 77, 12) * darkness;
        float carriage = window(t, 40, 113, 15) * darkness;
        float spring = window(t, 102, 175, 15) * darkness;
        float path = window(t, 159, 231, 15) * darkness;

        VertexConsumer light = buffers.getBuffer(LIGHT);
        if (butterfly > 0.005f) butterflyWake(light, pose, eye, t, butterfly);
        if (carriage > 0.005f) carriage(light, pose, eye, t, carriage);
        if (spring > 0.005f) spring(light, pose, eye, t, spring);
        if (path > 0.005f) path(light, pose, eye, t, path);
        buffers.endBatch(LIGHT);

        if (butterfly > 0.005f) {
            butterfly(buffers.getBuffer(WINGS), pose, eye, t, butterfly);
            buffers.endBatch(WINGS);
        }
    }

    static void caption(GuiGraphics graphics, float time, float darkness) {
        int start, end;
        String subject;
        if (time >= 45 && time < 106) {
            start = 46; end = 106; subject = "carriage";
        } else if (time >= 107 && time < 169) {
            start = 108; end = 169; subject = "spring";
        } else if (time >= 170 && time < 226) {
            start = 170; end = 226; subject = "path";
        } else {
            return;
        }
        String text = Component.translatable("scene.witchsatelier.stranger." + subject).getString();
        float opacity = darkness * StrangerRenderer.smooth((end - time) / 10);
        RecruitScene.blockLine(graphics, Minecraft.getInstance().font, text, graphics.guiWidth() / 2f,
                graphics.guiHeight() * 0.83f, (time - start) / 20, opacity, time / 20);
    }

    private static float window(float t, int start, int end, int fade) {
        return StrangerRenderer.smooth((t - start) / fade) * StrangerRenderer.smooth((end - t) / fade);
    }

    private Vec3 place(double x, double y, double z) {
        return origin.add(right.scale(x)).add(0, y, 0).add(forward.scale(z));
    }

    private Vec3 butterflyPoint(float t) {
        double advance = Mth.clamp((t - 17) / 57, 0, 1);
        return place(-1.35 + advance * 3.05 + Math.sin(t * 0.16) * 0.18,
                -0.5 + advance * 1.53 + Math.sin(t * 0.19) * 0.13, 2.45 + advance * 4.3);
    }

    private void butterflyWake(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, float t, float alpha) {
        for (int i = 1; i < 13; i++) {
            Vec3 at = butterflyPoint(t - i * 1.36f).subtract(eye);
            spark(vc, pose, at, 0.041 * (1 - i / 14f), i % 3 == 0 ? 0xf6a291 : CREAM,
                    alpha * (1 - i / 14f) * 0.75f);
        }
    }

    private void butterfly(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, float t, float alpha) {
        Vec3 at = butterflyPoint(t).subtract(eye);
        double size = 0.27 + 0.025 * Math.sin(t * 0.17);
        double flap = 1.15 * Math.sin(t * 0.86);
        int color = color(0xffefd6, alpha);
        for (int wing : new int[]{-1, 1}) {
            Vec3 root = at.add(right.scale(0.012 * wing));
            Vec3 tip = root.add(right.scale(Math.cos(flap) * size * wing)).add(0, Math.sin(flap) * size * 0.4, 0);
            Vec3 top = UP.scale(size * 0.64);
            Vec3 bottom = UP.scale(-size * 0.46);
            vertex(vc, pose, root.add(top), 0, 0, color);
            vertex(vc, pose, root.add(bottom), 0, 1, color);
            vertex(vc, pose, tip.add(bottom), 1, 1, color);
            vertex(vc, pose, tip.add(top), 1, 0, color);
        }
    }

    private void carriage(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, float t, float alpha) {
        double travel = Mth.clamp((t - 40) / 73, 0, 1);
        Vec3 coach = place(-2.95 + 4.65 * travel, 0.79 + travel * 0.75 + Math.sin(t * 0.13) * 0.09, 7.3).subtract(eye);
        for (int i = 0; i < 6; i++) {
            Vec3 cloud = place(-3.8 + i * 1.52 - travel * 0.55, -0.5 + (i % 3) * 0.24, 8.6 + i % 2).subtract(eye);
            cloud(vc, pose, cloud, i, alpha * 0.54f);
        }
        Vec3 far = offset(coach, 1.85, 0.31).add(forward.scale(0.6));
        Vec3 near = offset(coach, 2.62, 0.03);
        for (int i = 0; i < 14; i++) {
            double u = i / 14.0, x = -0.85 - u * 2.45;
            Vec3 wake = offset(coach, x, -0.18 - u * 0.4 + Math.sin(t * 0.09 + i * 1.4) * 0.19);
            spark(vc, pose, wake, 0.025 + i % 4 * 0.017, i % 3 == 0 ? 0xf6b187 : CREAM,
                    alpha * (1 - (float) u) * 0.6f);
        }

        line(vc, pose, offset(coach, 0.48, 0.18), offset(far, 0.48, 0.32), 0.018, GOLD, alpha * 0.54f);
        line(vc, pose, offset(coach, 0.56, 0.12), offset(near, 0.5, 0.27), 0.018, CREAM, alpha * 0.72f);
        horse(vc, pose, far, t + 5, alpha * 0.62f);
        horse(vc, pose, near, t, alpha);

        // Wheels, lantern and cabin, layered like a little gilded book illustration.
        wheel(vc, pose, offset(coach, -0.48, -0.37), 0.30, t, alpha);
        wheel(vc, pose, offset(coach, 0.48, -0.36), 0.26, t, alpha);
        polygon(vc, pose, coach, AMBER, alpha, -0.8,-0.23, -0.56,-0.44, 0.50,-0.41, 0.79,-0.15);
        polygon(vc, pose, coach, GOLD, alpha, -0.65,-0.23, 0.65,-0.23, 0.51,0.46, -0.52,0.46);
        polygon(vc, pose, coach, 0x413143, alpha, -0.44,-0.17, 0.44,-0.17, 0.36,0.38, -0.37,0.38);
        polygon(vc, pose, coach, CREAM, alpha * 0.92f, -0.27,0.01, 0.23,0.01, 0.20,0.32, -0.25,0.32);
        line(vc, pose, offset(coach, -0.02, 0.01), offset(coach, -0.02, 0.32), 0.015, AMBER, alpha);
        polygon(vc, pose, coach, GOLD, alpha, -0.78,0.42, 0.69,0.42, 0.48,0.62, -0.49,0.65);
        line(vc, pose, offset(coach, -0.81, 0.43), offset(coach, 0.71, 0.43), 0.026, CREAM, alpha);
        spark(vc, pose, offset(coach, 0.69, 0.14), 0.10, CREAM, alpha);
    }

    private void cloud(VertexConsumer vc, PoseStack.Pose pose, Vec3 at, int seed, float alpha) {
        double span = 0.8 + (seed % 3) * 0.27;
        for (int strand = 0; strand < 4; strand++) {
            double y = strand * 0.075;
            Vec3 prev = offset(at, -span, y);
            for (int i = 1; i <= 20; i++) {
                double u = i / 20.0;
                double hump = Math.sin(u * Math.PI) * (0.12 + 0.035 * Math.sin(u * 18 + seed));
                Vec3 next = offset(at, (u * 2 - 1) * span, y + hump);
                float soft = (float) Math.sin(u * Math.PI) * (0.56f + strand * 0.12f);
                line(vc, pose, prev, next, 0.075, strand == 3 ? 0xdaba9c : 0x976f77, alpha * soft);
                prev = next;
            }
        }
    }

    private void horse(VertexConsumer vc, PoseStack.Pose pose, Vec3 at, float t, float alpha) {
        float beat = Mth.sin(t * 0.58f);
        double step = beat * 0.15;
        // Jointed forelegs and hindlegs catch the light as the horses pull the coach.
        leg(vc, pose, at, -0.43, -0.17, -0.22 + step, -0.40, -0.57 + step, -0.64, alpha);
        leg(vc, pose, at, 0.31, -0.15, 0.45 - step, -0.45, 0.17 - step, -0.62, alpha);
        leg(vc, pose, at, 0.39, -0.14, 0.65 + step, -0.37, 0.57, -0.48, alpha * 0.64f);

        Vec3 wing = offset(at, -0.09, 0.12);
        double lift = 0.58 + 0.39 * beat;
        polygon(vc, pose, wing, 0xf5c184, alpha * 0.81f, 0,0, -0.17,0.42, -1.02,lift+0.69, -0.92,lift+0.35);
        for (int i = 0; i < 6; i++) {
            double u = i / 6.0;
            polygon(vc, pose, wing, (i % 2 == 0 ? CREAM : 0xf4c998), alpha * (0.91f - i * 0.045f),
                    -0.08,-0.04, -0.23-u*0.52,0.34+(1-u)*0.46*lift, -0.77-u*0.42,lift+0.7-u*0.82, -0.68-u*0.25,lift+0.45-u*0.75);
        }
        polygon(vc, pose, at, 0xe9a673, alpha, -0.63,0.14, -0.50,-0.23, 0.34,-0.22, 0.53,0.12);
        polygon(vc, pose, at, CREAM, alpha, -0.63,0.14, 0.39,0.23, 0.54,0.09, -0.47,-0.14);
        polygon(vc, pose, at, 0xffd69a, alpha, 0.23,0.04, 0.47,-0.09, 0.67,0.61, 0.44,0.60);
        polygon(vc, pose, at, CREAM, alpha, 0.48,0.63, 0.66,0.48, 0.95,0.50, 0.91,0.64);
        polygon(vc, pose, at, CREAM, alpha, 0.52,0.59, 0.58,0.83, 0.66,0.62);
        polygon(vc, pose, at, GOLD, alpha, -0.59,0.15, -0.69,0.04, -1.05,0.06 + step, -0.98,0.17 + step);
        spark(vc, pose, offset(at, 0.72, 0.59), 0.025, AMBER, alpha);
    }

    private void leg(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, double x1, double y1, double x2, double y2,
                     double x3, double y3, float a) {
        line(vc, pose, offset(p,x1,y1), offset(p,x2,y2), 0.055, CREAM, a);
        line(vc, pose, offset(p,x2,y2), offset(p,x3,y3), 0.034, GOLD, a);
    }

    private void wheel(VertexConsumer vc, PoseStack.Pose pose, Vec3 at, double r, float t, float alpha) {
        Vec3 before = offset(at, r, 0);
        for (int i = 1; i <= 20; i++) {
            double a = i * Math.PI / 10;
            Vec3 next = offset(at, Math.cos(a) * r, Math.sin(a) * r);
            line(vc, pose, before, next, 0.023, GOLD, alpha);
            before = next;
            if (i % 4 == 0) line(vc, pose, at, offset(at, r * Math.cos(a - t * 0.066), r * Math.sin(a - t * 0.066)),
                    0.013, CREAM, alpha * 0.57f);
        }
    }

    private void spring(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, float time, float alpha) {
        Vec3 centre = place(0.12, -0.65, 6.15).subtract(eye);
        float age = time - 102;
        for (int i = 0; i < 38; i++) {
            double a = i * Math.PI / 19, b = (i + 1) * Math.PI / 19;
            Vec3 rimA = bank(centre, a), rimB = bank(centre, b);
            Vec3 nearBank = rimA.lerp(centre, -0.15 - (i % 4) * 0.038).add(0, 0.11 + (i % 3) * 0.038, 0);
            Vec3 farBank = rimB.lerp(centre, -0.12 - (i % 5) * 0.036).add(0, 0.01 + (i % 4) * 0.041, 0);
            shape(vc, pose, nearBank, farBank, rimB, rimA,
                    color(i % 4 == 0 ? 0x769079 : i % 3 == 0 ? 0x4b6c66 : 0x52636c, alpha * 0.85f));
            shape(vc, pose, rimA, rimB, oval(centre,b,0.02,0.02), oval(centre,a,0.02,0.02), color(DEEP, alpha * 0.72f));
            line(vc, pose, rimA, rimB, 0.018, MINT, alpha * 0.43f);
            if (i % 5 == 0) {
                Vec3 reed = nearBank.lerp(farBank, 0.42);
                line(vc, pose, reed, offset(reed, 0.12, 0.19), 0.017, 0x94b393, alpha * 0.8f);
                line(vc, pose, reed, offset(reed, -0.09, 0.22), 0.015, 0x94b393, alpha * 0.72f);
            }
        }
        for (int ripple = 0; ripple < 4; ripple++) {
            float shift = (age / 38 + ripple / 4f) % 1;
            float a = alpha * (float) Math.sin(shift * Math.PI) * 0.75f;
            for (int i = 0; i < 32; i++) {
                double angle = i * Math.PI / 16, next = (i + 1) * Math.PI / 16;
                line(vc, pose, oval(centre,angle,2.06*shift,0.79*shift), oval(centre,next,2.06*shift,0.79*shift), 0.021, MINT, a);
            }
        }
        for (int jet = -2; jet <= 2; jet++) {
            Vec3 prev = centre;
            for (int i = 1; i <= 24; i++) {
                double u = i / 24.0;
                Vec3 at = offset(centre, jet * u * 0.58 + 0.08 * Math.sin(u * 8 + time * 0.14) * u,
                        Math.sin(u * Math.PI) * (1.42 - Math.abs(jet) * 0.16)).add(forward.scale(0.3 - u * 0.61));
                line(vc, pose, prev, at, 0.038 - 0.019 * u, i % 4 == 0 ? MINT : WATER, alpha * (0.58f + 0.26f * Mth.sin(time * 0.27f + i)));
                if (i % 6 == 0) spark(vc, pose, at.add(0, 0.06, 0), 0.037, MINT, alpha * 0.78f);
                prev = at;
            }
        }
    }

    private Vec3 bank(Vec3 centre, double a) {
        double uneven = 1 + 0.07 * Math.cos(a * 3) + 0.05 * Math.sin(a * 7);
        return oval(centre, a, 2.13 * uneven, 0.88 * uneven);
    }

    private Vec3 oval(Vec3 centre, double a, double width, double depth) {
        return centre.add(right.scale(Math.cos(a) * width)).add(forward.scale(Math.sin(a) * depth))
                .add(0, 0.24 * Math.sin(a) * depth, 0);
    }

    private void path(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, float time, float alpha) {
        for (int row = 10; row >= 0; row--) {
            float elapsed = time - 163 - row * 3.4f;
            float wake = StrangerRenderer.smooth(elapsed / 6);
            float light = wake * (0.28f + 0.72f * (1 - StrangerRenderer.smooth((elapsed - 10) / 24)));
            double drift = Math.sin(row * 0.31) * 1.35;
            for (int column = -2; column <= 2; column++) {
                double z = 2.35 + row * 0.47, x = drift + column * 0.47 + (row % 2) * 0.15;
                Vec3 stone = place(x, -1.53 + row * 0.056, z).subtract(eye);
                float brightness = light * (column == row % 2 ? 1 : (0.64f - Math.abs(column) * 0.12f));
                int tint = color(0x9e7251, alpha * (0.33f + brightness * 0.67f));
                var a = stone.add(right.scale(-0.19)).add(forward.scale(-0.19));
                var b = stone.add(right.scale(0.20)).add(forward.scale(-0.17));
                var c = stone.add(right.scale(0.19)).add(forward.scale(0.20));
                var d = stone.add(right.scale(-0.21)).add(forward.scale(0.18));
                shape(vc, pose, a,b,c,d, tint);
                if (brightness <= 0.01f) continue;
                line(vc, pose, a,b,0.021,CREAM,alpha*brightness);
                line(vc, pose, b,c,0.021,GOLD,alpha*brightness);
                line(vc, pose, c,d,0.021,CREAM,alpha*brightness);
                line(vc, pose, d,a,0.021,GOLD,alpha*brightness);
                if (column == row % 2) {
                    spark(vc, pose, stone.add(0,0.15 + 0.018 * Math.max(elapsed, 0),0), 0.075 * brightness, CREAM, alpha * brightness);
                }
            }
        }
    }

    private Vec3 offset(Vec3 p, double x, double y) {
        return p.add(right.scale(x)).add(0, y, 0);
    }

    /** The shapes of the illustration are convex and are drawn as a fan. */
    private void polygon(VertexConsumer vc, PoseStack.Pose pose, Vec3 at, int rgb, float alpha, double... points) {
        Vec3 first = offset(at, points[0], points[1]);
        int color = color(rgb, alpha);
        for (int i = 2; i < points.length - 2; i += 2) {
            Vec3 a = offset(at, points[i], points[i+1]), b = offset(at, points[i+2], points[i+3]);
            shape(vc, pose, first, a, b, b, color);
        }
    }

    private void spark(VertexConsumer vc, PoseStack.Pose pose, Vec3 at, double size, int rgb, float alpha) {
        shape(vc, pose, offset(at,-size,0), offset(at,0,size*1.6), offset(at,size,0), offset(at,0,-size*1.6),
                color(rgb, alpha));
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, double width, int rgb, float alpha) {
        Vec3 edge = b.subtract(a).cross(a).normalize().scale(width);
        int tint = color(rgb, alpha);
        vertex(vc, pose, a.subtract(edge), 0, 0, tint);
        vertex(vc, pose, b.subtract(edge), 0, 1, tint);
        vertex(vc, pose, b.add(edge), 1, 1, tint);
        vertex(vc, pose, a.add(edge), 1, 0, tint);
    }

    private static void shape(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        vertex(vc, pose, a, 0.5f, 0.5f, color);
        vertex(vc, pose, b, 0.5f, 0.5f, color);
        vertex(vc, pose, c, 0.5f, 0.5f, color);
        vertex(vc, pose, d, 0.5f, 0.5f, color);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, int color) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setUv(u, v).setColor(color);
    }

    private static int color(int rgb, float alpha) {
        return (Math.round(255 * Mth.clamp(alpha, 0, 1)) << 24) | rgb;
    }
}
