package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.fimkov.witchsatelier.client.fx.FlightTrail;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A soaring witch's whole body tips with her speed: past her flying pace she leans into the rush, the more the faster,
 * and when she brakes hard she throws herself back, heels first, and swings upright again on a spring. Worked out
 * from how each witch moves, so everyone sees it, not just she.
 */
public final class FlightTilt {
    private FlightTilt() {}

    /** {tilt, tilt speed, last age, last tick, speed last tick, speed this tick, brake, heading}. */
    private static final Map<Entity, float[]> STATE = new WeakHashMap<>();
    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();

    /** Speed (blocks a tick) from which she starts to lean in, and how far she leans at most each way (radians). */
    private static final float LEAN_FROM = 0.32f, LEAN_MAX = 1.2f, BACK_MAX = 0.75f;

    public static void onPre(RenderLivingEvent.Pre<?, ?> e) {
        Entity en = e.getEntity();
        if (!(en instanceof Player player) || !SpellFxClient.soaring(en)) {
            STATE.remove(en);
            return;
        }
        float age = en.tickCount + e.getPartialTick();
        float[] s = step(player, age);
        if (Math.abs(s[0]) < 0.003f) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        // she tips along the way she is going, whichever way she looks
        float y = s[7];
        ps.translate(0, 0.9, 0);
        ps.mulPose(Axis.YP.rotation(-y));
        ps.mulPose(Axis.XP.rotation(s[0]));
        ps.mulPose(Axis.YP.rotation(y));
        ps.translate(0, -0.9, 0);
        PUSHED.add(en.getId());
    }

    public static void onPost(RenderLivingEvent.Post<?, ?> e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }

    /** How far she is thrown back braking, 0 to 1, for the legs and arms. */
    public static float braking(Entity en) {
        float[] s = STATE.get(en);
        return s == null ? 0 : Mth.clamp(-s[0] / BACK_MAX, 0, 1);
    }

    /** How far her whole body is tipped (radians, forward positive) and the way she is going (radians, as a yaw). */
    public static float tilt(Entity en) {
        float[] s = STATE.get(en);
        return s == null ? 0 : s[0];
    }

    public static float heading(Entity en) {
        float[] s = STATE.get(en);
        return s == null ? 0 : s[7];
    }

    /** How far she is stretched out flat against the rush, 0 to 1, for the arms and legs. */
    public static float streamline(Entity en) {
        return Mth.clamp(tilt(en) / LEAN_MAX, 0, 1);
    }

    /** For the harness's log. */
    public static String debug(Entity en) {
        float[] s = STATE.get(en);
        return s == null ? "none" : String.format(java.util.Locale.ROOT, "tilt %.2f v %.3f brake %.2f spd %.2f", s[0], s[1], s[6], s[5]);
    }

    private static float[] step(Player en, float age) {
        float[] s = STATE.computeIfAbsent(en, q -> new float[]{0, 0, age, -1, 0, 0, 0, 0});
        if (en.tickCount != (int) s[3]) {
            // once a tick: her speed across the air, the way she is going, and how fast the speed fell
            double dx = en.getX() - en.xo, dz = en.getZ() - en.zo;
            float fwd = (float) Math.sqrt(dx * dx + dz * dz);
            if (fwd > 0.05f) s[7] = (float) Math.atan2(-dx, dz);
            s[4] = s[5];
            s[5] = fwd;
            s[3] = en.tickCount;
            float fell = s[4] - s[5];
            // a hard brake from speed throws her back; it fades as she slows
            // (a push's own easing-off sheds under an eighth a tick, a brake near a fifth)
            if (en != net.minecraft.client.Minecraft.getInstance().player) {
                boolean braking = s[4] > 0.4f && fell > 0.15f * s[4];
                if (braking && s[6] < 0.15f && s[4] > 0.55f && fwd > 0.05f && !en.horizontalCollision && !SpellFxClient.soarHover(en))
                    FlightTrail.brake(en, new Vec3(-Math.sin(s[7]), 0, Math.cos(s[7])).scale(s[4]), fell, true);
                s[6] = braking ? Math.min(1, s[6] + 0.4f) : s[6] * 0.8f;
            }
        }
        // her own client knows when she brakes
        if (en == net.minecraft.client.Minecraft.getInstance().player) s[6] = SoaringClient.braking();
        float dt = age - s[2];
        if (dt > 0) {
            dt = Math.min(dt, 10);
            float forward = Mth.clamp((s[5] - LEAN_FROM) * 1.35f, 0, LEAN_MAX);
            float aim = Mth.lerp(s[6], forward, -BACK_MAX);
            // a soft spring, a little under-damped: she swings past upright once and settles
            int n = Math.max(1, (int) Math.ceil(dt / 0.25f));
            float h = dt / n;
            for (int i = 0; i < n; i++) {
                s[1] += (0.16f * (aim - s[0]) - 0.42f * s[1]) * h;
                s[0] += s[1] * h;
            }
            s[0] = Mth.clamp(s[0], -BACK_MAX, LEAN_MAX);
        }
        if (dt != 0) s[2] = age;
        return s;
    }
}
