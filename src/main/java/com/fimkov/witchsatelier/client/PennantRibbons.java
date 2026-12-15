package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.item.artifact.CapturePennantItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The capture pennant's binding as everyone near sees it: the pennant's own ribbon unspools from its head, flies to the
 * quarry in an arc, winds three times round them from the shoulders down and holds them; when the binding ends it winds
 * back onto the pennant. A shot that hits nothing flies out and winds back. While the ribbon is out the pennant in the
 * hand has none ({@link #out}).
 */
public final class PennantRibbons {
    private PennantRibbons() {}

    private static final int UNFURL = 7, REWIND = 10, MISS = 18;
    /** The ribbon's width: three texels. */
    private static final float WIDTH = 3 / 16f;

    private record Ribbon(int caster, int target, Vec3 end, int hold, long start, Vec3[] last) {}
    private static final List<Ribbon> RIBBONS = new ArrayList<>();

    public static void add(Payloads.PennantFx p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RIBBONS.add(new Ribbon(p.caster(), p.target(), new Vec3(p.x(), p.y(), p.z()), p.hold(), mc.level.getGameTime(), new Vec3[2]));
    }

    public static void clear() {
        RIBBONS.clear();
    }

    /** How much of this one's pennant ribbon is out (0 to 1) at {@code now} (game time with the partial tick). */
    public static float out(int caster, double now) {
        float most = 0;
        for (Ribbon r : RIBBONS) if (r.caster == caster) most = Math.max(most, (float) shown(r, now - r.start));
        return most;
    }

    /** The share of the ribbon's way that is out at this age: unspooling, held, winding back in. */
    private static double shown(Ribbon r, double age) {
        double life = r.target >= 0 ? r.hold : MISS;
        if (age < 0 || age > life) return 0;
        return Math.min(Mth.clamp(age / UNFURL, 0, 1), Mth.clamp((life - age) / REWIND, 0, 1));
    }

    static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || RIBBONS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { RIBBONS.clear(); return; }
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = mc.level.getGameTime() + pt;
        Vec3 cam = com.fimkov.witchsatelier.client.portal.WindowwayClient.eye(e.getCamera());
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(PennantItemRenderer.TEX);
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        RIBBONS.removeIf(r -> !draw(vc, ps, mc, r, now, pt, cam));
        ps.popPose();
        buffers.endBatch(type);
    }

    private static boolean draw(VertexConsumer vc, PoseStack ps, Minecraft mc, Ribbon r, double now, float pt, Vec3 cam) {
        double age = now - r.start;
        boolean hit = r.target >= 0;
        double life = hit ? r.hold : MISS;
        if (age > life || age < -5) return false;

        Entity caster = mc.level.getEntity(r.caster);
        Vec3 from = caster == null ? r.last[0] : PennantItemRenderer.head(caster, now);
        if (from == null && caster != null) from = tip(mc, caster, pt);
        if (from == null) from = r.end;
        r.last[0] = from;
        Entity target = hit ? mc.level.getEntity(r.target) : null;
        Vec3 at = target != null ? target.getPosition(pt) : r.last[1] != null ? r.last[1] : r.end;
        r.last[1] = at;
        float scale = caster instanceof LivingEntity le ? le.getScale() : 1;

        List<Vec3> path = new ArrayList<>();
        List<Vec3> across = new ArrayList<>();
        double tw = now * 0.35;
        if (hit) {
            float bw = target != null ? target.getBbWidth() : 0.6f, bh = target != null ? target.getBbHeight() : 1.8f;
            double rad = bw * 0.62 + 0.1;
            Vec3 toCaster = from.subtract(at).multiply(1, 0, 1);
            double a0 = Math.atan2(toCaster.z, toCaster.x);
            Vec3 first = at.add(Math.cos(a0) * rad, bh * 0.78, Math.sin(a0) * rad);
            stream(path, across, from, first, now, 34);
            int turns = 3, steps = 72;
            for (int i = 1; i <= steps; i++) {
                double s = (double) i / steps;
                double a = a0 + s * turns * Math.PI * 2;
                double y = bh * (0.78 - 0.62 * s) + 0.03 * Math.sin(a * 2 + tw);
                path.add(at.add(Math.cos(a) * rad, y, Math.sin(a) * rad));
                across.add(new Vec3(0, 1, 0));
            }
        } else {
            stream(path, across, from, r.end, now, 40);
        }

        double total = 0;
        for (int i = 1; i < path.size(); i++) total += path.get(i).distanceTo(path.get(i - 1));
        double head = total * shown(r, age);
        int packed = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, 1, 0)));
        int light = LightTexture.pack(Math.max(LightTexture.block(packed), 9), LightTexture.sky(packed));
        PennantItemRenderer.ribbonAlong(vc, ps, path, across, head, WIDTH * scale, cam, tint(caster), light);
        return true;
    }

    /** The pennant's dye (the black pennant of Sinsinger's Talons), or white. */
    private static int tint(Entity caster) {
        if (!(caster instanceof LivingEntity le)) return -1;
        for (net.minecraft.world.item.ItemStack s : new net.minecraft.world.item.ItemStack[] {le.getOffhandItem(), le.getMainHandItem()}) {
            if (!(s.getItem() instanceof CapturePennantItem)) continue;
            var dyed = s.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
            return dyed == null ? -1 : 0xFF000000 | dyed.rgb();
        }
        return -1;
    }

    private static void stream(List<Vec3> path, List<Vec3> across, Vec3 from, Vec3 to, double now, int steps) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        Vec3 dir = len < 1e-4 ? new Vec3(0, 0, 1) : d.scale(1 / len);
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        for (int i = 0; i <= steps; i++) {
            double s = (double) i / steps;
            double env = Math.sin(Math.PI * s);
            Vec3 p = from.add(d.scale(s))
                    .add(up.scale(env * Math.min(1.6, len * 0.12)))
                    .add(side.scale(env * 0.35 * Math.sin(s * 9 - now * 0.5)))
                    .add(up.scale(env * 0.18 * Math.sin(s * 13 - now * 0.7)));
            path.add(p);
            double turn = 1.1 * Math.sin(s * 5 - now * 0.3);
            across.add(side.scale(Math.cos(turn)).add(up.scale(Math.sin(turn))));
        }
    }

    private static Vec3 tip(Minecraft mc, Entity e, float pt) {
        if (e == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 eye = e.getEyePosition(pt), look = e.getViewVector(pt);
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
            return eye.add(look.scale(0.9)).add(right.scale(0.42)).add(0, 0.12, 0);
        }
        float yaw = (float) Math.toRadians(e instanceof LivingEntity le ? Mth.lerp(pt, le.yBodyRotO, le.yBodyRot) : e.getYRot());
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));

        if (e instanceof LivingEntity le) {
            boolean inMain = le.getMainHandItem().getItem() instanceof CapturePennantItem;
            boolean rightHand = (le.getMainArm() == HumanoidArm.RIGHT) == inMain;
            if (!rightHand) right = right.scale(-1);
        }
        return e.getPosition(pt).add(0, e.getBbHeight() * 0.62 + 0.9, 0).add(right.scale(0.4)).add(fwd.scale(0.9));
    }

}
