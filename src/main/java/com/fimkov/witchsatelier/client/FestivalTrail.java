package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ornamental light left on the ground by the Stranger's gift. It does not change any blocks. */
final class FestivalTrail {
    private static final int FADE_TICKS = 30;
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/fx/festival_footprint.png"));
    private static final Map<Player, Trace> TRACES = new HashMap<>();

    private record Stamp(Vec3 centre, List<AABB> surfaces, long tick) {}

    private static final class Trace {
        final Deque<Stamp> steps = new ArrayDeque<>();
        boolean left;
    }

    private FestivalTrail() {}

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            TRACES.clear();
            return;
        }
        long now = mc.level.getGameTime();
        TRACES.entrySet().removeIf(entry -> {
            Player player = entry.getKey();
            var steps = entry.getValue().steps;
            steps.removeIf(step -> now - step.tick() >= FADE_TICKS);
            return player.isRemoved() || player.level() != mc.level
                    || (steps.isEmpty() && !player.hasEffect(ModEffects.FESTIVAL_LIGHT));
        });
        for (Player player : mc.level.players()) {
            if (!player.onGround() || player.isSpectator() || player.distanceToSqr(mc.player) > 32 * 32
                    || !player.hasEffect(ModEffects.FESTIVAL_LIGHT)) continue;
            Trace trace = TRACES.computeIfAbsent(player, p -> new Trace());
            Stamp previous = trace.steps.peekLast();
            Vec3 pos = player.position();
            boolean still = previous != null && previous.centre().distanceToSqr(pos) < 0.24;
            if (still && now - previous.tick() < 19) continue;
            if (!still) trace.left = !trace.left;
            float turn = player.yBodyRot * Mth.DEG_TO_RAD;
            double offset = trace.left ? 0.13 : -0.13;
            Vec3 foot = pos.add(Math.cos(turn) * offset, 0, Math.sin(turn) * offset);
            Stamp stamp = stamp(player, foot, now);
            if (stamp == null) continue;
            if (still || trace.steps.size() >= 12) {
                if (still) trace.steps.removeLast();
                else trace.steps.removeFirst();
            }
            trace.steps.addLast(stamp);
        }
    }

    private static Stamp stamp(Player player, Vec3 foot, long now) {
        var level = player.level();
        var hit = level.clip(new ClipContext(foot.add(0, 0.16, 0), foot.add(0, -0.54, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return null;
        var pos = hit.getBlockPos();
        double y = hit.getLocation().y;
        // A pool of light crosses the seams between neighboring cobbles with the same top height.
        List<AABB> surfaces = new ArrayList<>();
        for (var block : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            if (!level.hasChunkAt(block)) continue;
            for (AABB shape : level.getBlockState(block).getCollisionShape(level, block).toAabbs()) {
                AABB world = shape.move(block.getX(), block.getY(), block.getZ());
                if (Math.abs(world.maxY - y) < 0.002) surfaces.add(world);
            }
        }
        return surfaces.isEmpty() ? null : new Stamp(new Vec3(foot.x, y + 0.008, foot.z), surfaces, now);
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || TRACES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 eye = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(GLOW);
        double time = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Trace trace : TRACES.values()) {
            for (Stamp point : trace.steps) {
                float age = (float) (time - point.tick());
                float fade = StrangerRenderer.smooth((FADE_TICKS - age) / 17) * StrangerRenderer.smooth((age + 1) / 4);
                if (fade <= 0) continue;
                double radius = 0.31 + Math.max(0, age) * 0.008;
                for (AABB face : point.surfaces()) draw(vc, event.getPoseStack().last(), eye, point, face, radius, fade);
            }
        }
        buffers.endBatch(GLOW);
    }

    private static void draw(VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, Stamp stamp, AABB face, double radius, float fade) {
        Vec3 c = stamp.centre();
        double x0 = Math.max(c.x - radius, face.minX), x1 = Math.min(c.x + radius, face.maxX);
        double z0 = Math.max(c.z - radius, face.minZ), z1 = Math.min(c.z + radius, face.maxZ);
        if (x1 <= x0 || z1 <= z0) return;
        float u0 = uv(x0, c.x, radius), u1 = uv(x1, c.x, radius);
        float v0 = uv(z0, c.z, radius), v1 = uv(z1, c.z, radius);
        int color = (Math.round(fade * 245) << 24) | 0xFFFFFF;
        vertex(vc, pose, new Vec3(x0, c.y, z0).subtract(eye), u0, v0, color);
        vertex(vc, pose, new Vec3(x0, c.y, z1).subtract(eye), u0, v1, color);
        vertex(vc, pose, new Vec3(x1, c.y, z1).subtract(eye), u1, v1, color);
        vertex(vc, pose, new Vec3(x1, c.y, z0).subtract(eye), u1, v0, color);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 point, float u, float v, int color) {
        vc.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private static float uv(double value, double centre, double radius) {
        return (float) (0.5 + (value - centre) / (2 * radius));
    }
}
