package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.MantleCloth;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Walks the people of Kalhn up and down without a world round them and measures how far a panel of a cloak leaps from one frame to the next. */
final class ClothProbe {
    private ClothProbe() {}

    static void add(List<VisualCheck.Shot> out) {
        out.add(new VisualCheck.Shot("kalhn_cloth", 200, l -> VisualCheck.later(l, 100, () -> Minecraft.getInstance().execute(ClothProbe::run)), new Vec3(0, 200, 0), 0, 0, false));
    }

    @SuppressWarnings("unchecked")
    private static void run() {
        Minecraft mc = Minecraft.getInstance();
        Map<ModelPart, ModelPart[][][]> parts;
        try {
            var f = MantleCloth.class.getDeclaredField("PARTS");
            f.setAccessible(true);
            parts = (Map<ModelPart, ModelPart[][][]>) f.get(null);
        } catch (ReflectiveOperationException x) { throw new IllegalStateException(x); }
        Map<String, float[]> worst = new TreeMap<>();
        Map<String, Integer> done = new TreeMap<>();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (int seed = 1; seed < 400; seed++) for (int kin : new int[]{TownLook.GROWN, TownLook.CHILD}) for (int carry : new int[]{0, TownWitchEntity.BASKET, TownWitchEntity.BROOM, TownWitchEntity.POLE}) {
            TownLook look = TownLook.of(seed, kin, 0);
            String key = look.cloak() + (kin == TownLook.CHILD ? " child" : " grown") + (look.old() ? " old" : "") + " carries " + carry;
            if (done.merge(key, 1, Integer::sum) > 1) continue;
            TownWitchEntity e = ModEntities.TOWN_WITCH.get().create(mc.level);
            e.setLook(seed, kin, 0);
            e.carry(carry);
            Vec3 at = eye.add(3, 0, 0);
            e.setPos(at);
            e.xo = at.x; e.yo = at.y; e.zo = at.z;
            parts.clear();
            PoseStack pose = new PoseStack();
            Vector3f[] last = null;
            float[] most = {0, 0, 0, 0};
            float sum = 0;
            int n = 0;
            for (int t = 0; t < 160; t++) {
                e.tickCount++;
                e.xo = e.getX(); e.yo = e.getY(); e.zo = e.getZ();
                e.yBodyRotO = e.yBodyRot; e.yHeadRotO = e.yHeadRot;
                // one turn in the middle of the way
                if (t > 90 && t < 100) e.yBodyRot += 9;
                e.yHeadRot = e.yBodyRot;
                Vec3 go = Vec3.directionFromRotation(0, e.yBodyRot).scale(0.13);
                e.setPos(e.getX() + go.x, e.getY(), e.getZ() + go.z);
                e.walkAnimation.update(Math.min(0.13f * 4, 1), 0.4f);
                for (int k = 0; k < 3; k++) {
                    mc.getEntityRenderDispatcher().getRenderer(e).render(e, e.yBodyRot, k / 3f, pose, mc.renderBuffers().bufferSource(), 0xF000F0);
                    if (parts.isEmpty() || t < 30) continue;
                    ModelPart[][][] all = parts.values().iterator().next();
                    ModelPart[] flat = Arrays.stream(all).flatMap(Arrays::stream).flatMap(Arrays::stream).toArray(ModelPart[]::new);
                    Vector3f[] now = new Vector3f[flat.length];
                    for (int i = 0; i < flat.length; i++) now[i] = new Quaternionf().rotationZYX(flat[i].zRot, flat[i].yRot, flat[i].xRot).transform(new Vector3f(0, 1, 0));
                    if (last != null) for (int i = 0; i < now.length; i++) {
                        float d = (float) Math.toDegrees(Math.acos(Mth.clamp(now[i].dot(last[i]), -1, 1)));
                        sum += d; n++;
                        if (d > most[0]) { most[0] = d; most[1] = i; most[2] = t; }
                        if (d > 8) most[3]++;
                    }
                    last = now;
                }
            }
            worst.put(key, new float[]{most[0], sum / Math.max(1, n), most[1], most[2], most[3]});
        }
        mc.renderBuffers().bufferSource().endBatch();
        worst.forEach((k, v) -> WitchsAtelier.LOGGER.info("[cloth] {}: a leap of {} degrees (panel {}, tick {}), {} leaps over 8, {} on the whole", k, String.format("%.1f", v[0]), (int) v[2], (int) v[3], (int) v[4], String.format("%.2f", v[1])));
    }
}
