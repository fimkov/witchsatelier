package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

/**
 * The faint prints of a Brushbuddy with ink on its tail: a foot, a foot, now and then a stroke of the tail. They are a
 * picture on this client alone: no stroke, no block, nothing a glyph or a pen could meet, and they fade within the minute.
 */
final class BrushbuddyPrints {
    private static final ResourceLocation TEXTURE = BrushbuddyRenderer.texture("prints");
    private static final int LIFE = 700, MOST = 240;

    private record Print(Level level, double x, double y, double z, float yaw, int kind, int color, long born) {}

    private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();

    private BrushbuddyPrints() {}

    static void init() {
        BrushbuddyEntity.clientPrints = BrushbuddyPrints::walk;
        Events.on(RenderLevelStageEvent.class, BrushbuddyPrints::render);
        Events.on(LevelEvent.Unload.class, e -> { if (e.getLevel().isClientSide()) PRINTS.clear(); });
    }

    private static void walk(BrushbuddyEntity q) {
        if (!q.onGround() || !ClientConfig.brushbuddyPrints() || q.position().distanceToSqr(q.lastPrint) < 0.055) return;
        q.lastPrint = q.position();
        BlockPos under = BlockPos.containing(q.getX(), q.getY() - 0.05, q.getZ());
        Level level = q.level();
        // only on a whole flat top, and not on a ship, which would sail out from under them
        if (!level.getBlockState(under).isFaceSturdy(level, under, Direction.UP) || Math.abs(q.getY() - under.getY() - 1) > 0.01
                || Ships.onShip(level, under)) return;
        int n = q.prints++;
        float yaw = q.yBodyRot * Mth.DEG_TO_RAD;
        double side = n % 2 == 0 ? 0.09 : -0.09;
        add(level, q.getX() + Mth.cos(yaw) * side, q.getY(), q.getZ() + Mth.sin(yaw) * side, yaw, n % 2, q.ink());
        if (n % 9 == 4) add(level, q.getX() + Mth.sin(yaw) * 0.4, q.getY(), q.getZ() - Mth.cos(yaw) * 0.4, yaw + 0.3f, 2, q.ink());
    }

    private static void add(Level level, double x, double y, double z, float yaw, int kind, int color) {
        while (PRINTS.size() >= MOST) PRINTS.removeFirst();
        PRINTS.addLast(new Print(level, x, y, z, yaw, kind, color, level.getGameTime()));
    }

    private static void render(RenderLevelStageEvent e) {
        if (PRINTS.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        PRINTS.removeIf(p -> p.level != mc.level || now - p.born > LIFE || now < p.born);
        if (PRINTS.isEmpty()) return;
        Vec3 eye = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucentCull(TEXTURE);
        VertexConsumer out = buffers.getBuffer(type);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Print p : PRINTS) {
            double dx = p.x - eye.x, dy = p.y - eye.y, dz = p.z - eye.z;
            if (dx * dx + dz * dz > 32 * 32 || dy > 0 || !e.getFrustum().isVisible(new net.minecraft.world.phys.AABB(p.x - 0.2, p.y, p.z - 0.2, p.x + 0.2, p.y + 0.1, p.z + 0.2))) continue;
            float age = now - p.born + partial;
            float a = Math.min(1, age / 5) * (1 - Mth.clamp((age - LIFE * 0.35f) / (LIFE * 0.65f), 0, 1)) * 0.62f * (p.color >>> 24) / 255f;
            int argb = (int) (a * 255) << 24 | p.color & 0xFFFFFF;
            if (argb >>> 24 < 4) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.2, p.z));
            float h = p.kind == 2 ? 0.15f : 0.062f, u = p.kind / 3f, c = Mth.cos(p.yaw), s = Mth.sin(p.yaw);
            pose.pushPose();
            pose.translate(dx, dy + 0.004 + p.kind * 0.0004, dz);
            var at = pose.last();
            // wound to face up: the render type drops what faces away
            float[][] q = {{-h, -h, 1, 1}, {-h, h, 1, 0}, {h, h, 0, 0}, {h, -h, 0, 1}};
            for (int i = 0; i < 4; i++) {
                float side = q[i][0], ahead = q[i][1];
                out.addVertex(at, side * c - ahead * s, 0, side * s + ahead * c).setColor(argb).setUv(u + q[i][2] / 3f, q[i][3])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, 0, 1, 0);
            }
            pose.popPose();
        }
        buffers.endBatch(type);
    }
}
