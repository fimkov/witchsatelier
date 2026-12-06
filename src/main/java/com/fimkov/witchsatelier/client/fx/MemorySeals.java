package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The knights' memory erasure as onlookers see it, as in the manga: the knight holds a small black seal, its white
 * glyph and knotted tassels, up against the witch's face for a moment before the rite takes her memory. The taken witch
 * herself sees it on her own screen instead ({@link ForgettingFade}).
 */
public final class MemorySeals {
    private MemorySeals() {}

    static final ResourceLocation SEAL = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/misc/memory_seal.png");
    /** How long the seal is held up, in ticks. */
    private static final double HOLD = 32;
    /** Size of the seal in blocks (the texture is 256 by 352: the disc and its tassels). */
    private static final float WIDE = 0.42f, TALL = WIDE * 352 / 256f;

    private record Seal(int knight, int target, double start) {}
    private static final List<Seal> SEALS = new ArrayList<>();

    public static void add(Payloads.MemorySeal p) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SEALS.add(new Seal(p.knight(), p.target(), mc.level.getGameTime()));
    }

    /**
     * How far the knight {@code knight} has its arm raised with the seal, from 0 (down) to 1 (held out): up over the
     * first few ticks, down again at the end.
     */
    public static float raised(int knight, float partialTick) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || SEALS.isEmpty()) return 0;
        double now = mc.level.getGameTime() + partialTick;
        float best = 0;
        for (Seal s : SEALS) {
            if (s.knight() != knight) continue;
            double age = now - s.start();
            if (age < 0 || age > HOLD) continue;
            best = Math.max(best, (float) Math.min(1, Math.min(age / 5, (HOLD - age) / 5)));
        }
        return best;
    }

    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || SEALS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { SEALS.clear(); return; }
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = mc.level.getGameTime() + pt;
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(SEAL);
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        SEALS.removeIf(s -> !draw(vc, m, ps.last(), mc, s, now, pt));
        ps.popPose();
        buffers.endBatch(type);
    }

    private static boolean draw(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Minecraft mc, Seal s, double now, float pt) {
        double age = now - s.start();
        if (age > HOLD || age < -5) return false;
        Entity target = mc.level.getEntity(s.target());
        if (target == null) return false;
        // the taken witch sees the seal on her own screen, not in the world before her eyes
        if (target == mc.player && mc.options.getCameraType().isFirstPerson()) return true;
        Entity knight = mc.level.getEntity(s.knight());
        Vec3 face = target.getEyePosition(pt);
        Vec3 toward = knight != null ? knight.getEyePosition(pt).subtract(face) : target.getViewVector(pt);
        toward = new Vec3(toward.x, 0, toward.z);
        if (toward.lengthSqr() < 1e-4) toward = target.getViewVector(pt);
        toward = toward.normalize();
        // held out at the end of the knight's raised arm and brought up before her eyes over the first few ticks:
        // as close to her face as the knight's reach allows, never pressed into it
        double apart = knight != null ? Math.sqrt(Math.pow(knight.getX() - target.getX(), 2) + Math.pow(knight.getZ() - target.getZ(), 2)) : 1;
        double held = Mth.clamp(apart - 0.8, 0.32, 0.6);
        double reach = age < 8 ? held + 0.35 * (1 - age / 8) : held;
        Vec3 c = face.add(toward.scale(reach)).add(0, -TALL * 0.32, 0);
        Vec3 right = new Vec3(-toward.z, 0, toward.x).scale(WIDE / 2);
        Vec3 up = new Vec3(0, TALL / 2, 0);
        int light = LightTexture.FULL_BRIGHT;
        quad(vc, m, pose, c.subtract(right).subtract(up), c.add(right).subtract(up), c.add(right).add(up), c.subtract(right).add(up), light, toward);
        return true;
    }

    private static void quad(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int light, Vec3 n) {
        vertex(vc, m, pose, a, 0, 1, light, n);
        vertex(vc, m, pose, b, 1, 1, light, n);
        vertex(vc, m, pose, c, 1, 0, light, n);
        vertex(vc, m, pose, d, 0, 0, light, n);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 p, float u, float v, int light, Vec3 n) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }

    public static void clear() {
        SEALS.clear();
    }
}
