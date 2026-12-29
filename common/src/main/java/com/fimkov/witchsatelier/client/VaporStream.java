package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * The water poured from a Vapor Bubble: a stream that falls from the lower saucer's lip to where the holder points,
 * splashing where it lands. With nothing in reach below (the water goes into a bottle, or away) it falls a little way
 * and thins out.
 */
public final class VaporStream {
    private VaporStream() {}

    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final Map<Integer, Long> SPLASHED = new HashMap<>();
    /** The water colour of the stream being drawn (its holder's biome water). */
    private static int COLOUR = 0x3F76E4;

    static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = Sheets.translucentItemSheet();
        boolean any = false;
        for (Player p : mc.level.players()) {
            VaporBubble.Anim a = VaporBubble.peek(p.getId());
            if (a == null || Double.isNaN(a.bx)) continue;
            double head, tail;
            if (a.using && a.tipped > 3) {
                head = (a.tipped - 3) / 4;
                tail = 0;
            } else if (a.sinceStream < 6) {
                // the stream has been stopped (looked up, or let go): what was falling falls on
                head = 1 + a.sinceStream / 4;
                tail = a.sinceStream / 4;
            } else continue;
            head = Math.min(1, head);
            if (tail >= 1) continue;
            Vec3 s = new Vec3(a.bx, a.by, a.bz);
            // seen from her own eyes it would fall straight behind the saucers: there it is aimed further out
            boolean own = p == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            HitResult hit = p.pick(p.blockInteractionRange(), pt, false);
            boolean lands = hit.getType() == HitResult.Type.BLOCK;
            Vec3 t;
            if (lands) {
                // it falls from the lip, so it lands short of where she looks, on the way there
                Vec3 h = hit.getLocation();
                t = new Vec3(s.x, h.y, s.z).lerp(h, own ? 0.7 : 0.35);
            }
            else {
                Vec3 look = p.getViewVector(pt);
                Vec3 flat = new Vec3(look.x, 0, look.z);
                flat = flat.lengthSqr() < 1e-6 ? Vec3.ZERO : flat.normalize();
                t = s.add(flat.scale(own ? 0.7 : 0.25)).add(0, -0.9, 0);
            }
            if (t.y > s.y - 0.05) t = new Vec3(t.x, s.y - 0.05, t.z);
            PoseStack ps = e.getPoseStack();
            ps.pushPose();
            COLOUR = a.tint;
            draw(buffers.getBuffer(type), ps.last(), cam, s, t, tail, head, lands, mc.level.getGameTime() + pt,
                    LevelRenderer.getLightColor(mc.level, BlockPos.containing(s)));
            ps.popPose();
            any = true;
            if (lands && head >= 1 && tail < 0.6) {
                long now = mc.level.getGameTime();
                Long last = SPLASHED.get(p.getId());
                if (last == null || last != now) {
                    SPLASHED.put(p.getId(), now);
                    for (int i = 0; i < 2; i++)
                        mc.level.addParticle(ParticleTypes.SPLASH, t.x + (mc.level.random.nextDouble() - 0.5) * 0.2, t.y + 0.05,
                                t.z + (mc.level.random.nextDouble() - 0.5) * 0.2, 0, 0.1, 0);
                }
            }
        }
        if (any) buffers.endBatch(type);
        if (SPLASHED.size() > 32) SPLASHED.clear();
    }

    /** Where along the fall the stream is at {@code k} (0 at the lip, 1 where it lands): falling, and faster as it goes. */
    private static Vec3 at(Vec3 s, Vec3 t, double k) {
        return new Vec3(Mth.lerp(k, s.x, t.x), s.y + (t.y - s.y) * (0.45 * k + 0.55 * k * k), Mth.lerp(k, s.z, t.z));
    }

    private static void draw(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 s, Vec3 t, double tail, double head, boolean lands,
                             double time, int light) {
        TextureAtlasSprite sp = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WATER);
        Matrix4f m = pose.pose();
        int n = 18;
        Vec3 prevL = null, prevR = null;
        float prevA = 0;
        for (int i = 0; i <= n; i++) {
            double k = Mth.lerp(i / (double) n, tail, head);
            Vec3 p = at(s, t, k);
            Vec3 dir = at(s, t, Math.min(1, k + 0.02)).subtract(at(s, t, Math.max(0, k - 0.02)));
            Vec3 side = dir.cross(p.subtract(cam));
            side = side.lengthSqr() < 1e-9 ? new Vec3(0.05, 0, 0) : side.normalize();
            // narrow where it leaves the lip, wider as it falls; a slow swell runs down it
            double w = (0.022 + 0.03 * k) * (1 + 0.15 * Math.sin(k * 14 - time * 0.9));
            if (i == 0 && tail > 0) w *= 0.4;
            float alpha = (float) (0.8 * (lands ? 1 : 1 - k * 0.85));
            Vec3 l = p.subtract(side.scale(w)).subtract(cam), r = p.add(side.scale(w)).subtract(cam);
            if (prevL != null) {
                // each piece of the stream shows a quarter of the water picture, the quarters running down with time
                float q = (sp.getV1() - sp.getV0()) / 4;
                float v0 = sp.getV0() + q * (int) Math.floorMod(i - (long) (time / 2), 4);
                quad(vc, m, pose, prevL, prevR, r, l, sp.getU0(), sp.getU1(), v0, v0 + q, prevA, alpha, light);
            }
            prevL = l;
            prevR = r;
            prevA = alpha;
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float u1, float v0,
                             float v1, float alphaA, float alphaB, int light) {
        // both sides, so the stream shows whichever way it is seen
        vert(vc, m, pose, a, u0, v0, alphaA, light);
        vert(vc, m, pose, b, u1, v0, alphaA, light);
        vert(vc, m, pose, c, u1, v1, alphaB, light);
        vert(vc, m, pose, d, u0, v1, alphaB, light);
        vert(vc, m, pose, d, u0, v1, alphaB, light);
        vert(vc, m, pose, c, u1, v1, alphaB, light);
        vert(vc, m, pose, b, u1, v0, alphaA, light);
        vert(vc, m, pose, a, u0, v0, alphaA, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 p, float u, float v, float alpha, int light) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((COLOUR >> 16 & 255) / 255f, (COLOUR >> 8 & 255) / 255f, (COLOUR & 255) / 255f, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0, 1, 0);
    }
}
