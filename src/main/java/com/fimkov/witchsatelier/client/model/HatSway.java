package com.fimkov.witchsatelier.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Moves the pointed hats on springs. The crown's tiers trail behind when you walk and lean downwind; a jump presses the
 * hat down first, in the air it floats a little off the head, and a landing slaps it down so it squashes and springs
 * back while the tip whips. Turning flings the tip outward, and the tassel's cord hangs straight down and swings late.
 * The wind is Living Wind's where that mod is loaded (direction and strength at the wearer), else a soft breeze;
 * under a roof there is none.
 */
public final class HatSway {
    private HatSway() {}

    /** For the dev films: a wind to use instead of the world's, or null. */
    public static Vec3 testWind;

    private static final class State {
        float pitch, pitchV, roll, rollV, flop, flopV, fwd, swingX, swingXV, swingZ, swingZV, lift, liftV, squash, squashV;
        double lastT = Double.NaN, lx, ly, lz, lvy;
        float lastYaw;
        float windFwd, windSide;
        int windTick = -1;
        boolean sheltered;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final Map<ModelPart, float[]> REST = new WeakHashMap<>();

    public static void apply(HumanoidModel<?> m, LivingEntity e, float partialTick, float age) {
        apply(m, e, partialTick, age, 0, 9);
    }

    /** As above, for a head turned so many degrees further round than the wearer's own, on a crown that bends no further than {@code most}. */
    public static void apply(HumanoidModel<?> m, LivingEntity e, float partialTick, float age, float turned, float most) {
        if (e == null || !m.head.hasChild("hat_root")) return;
        State s = STATES.computeIfAbsent(e, k -> new State());
        step(s, e, partialTick, age, turned);

        ModelPart root = m.head.getChild("hat_root");
        float[] r0 = REST.computeIfAbsent(root, p -> new float[]{p.y});
        root.y = r0[0] - s.lift;
        root.yScale = 1 - s.squash;
        root.xScale = root.zScale = 1 + s.squash * 0.55f;

        // a wide brim is soft: its four flaps droop under their own weight, the windward edge lifts and the lee one
        // sags, going forward tips the front up, a landing slaps them all down and they spring back, and in any wind
        // they stir a little, each out of step
        if (root.hasChild("brim_ring")) {
            ModelPart ring = root.getChild("brim_ring");
            float[] r = REST.computeIfAbsent(ring, q -> new float[]{q.y, q.xRot, q.zRot});
            ring.y = r[0] + s.squash * 1.2f;
            ring.xRot = r[1] - s.pitch * 0.1f;
            ring.zRot = r[2] - s.roll * 0.1f;
            float gust = 0.75f + 0.25f * Mth.sin(age * 0.05f) * Mth.sin(age * 0.021f + 1.3f);
            float wind = Math.min(1, (Math.abs(s.windFwd) + Math.abs(s.windSide)) * 1.6f);
            // flop > 0 throws the edges down (rising, landing), < 0 lifts them (falling)
            float sag = 0.1f + s.flop;
            float go = Mth.clamp(s.fwd * 0.03f, -0.25f, 0.25f);
            float flut = 0.03f + 0.07f * wind;
            flap(ring, "brim_front", true, sag - s.windFwd * 0.4f * gust - go + flut * Mth.sin(age * 0.17f), m.head, s, age);
            flap(ring, "brim_back", true, -(sag + s.windFwd * 0.4f * gust + go * 0.5f + flut * Mth.sin(age * 0.15f + 2.1f)), m.head, s, age);
            flap(ring, "brim_left", false, sag + s.windSide * 0.4f * gust + flut * Mth.sin(age * 0.16f + 4.2f), m.head, s, age);
            flap(ring, "brim_right", false, -(sag - s.windSide * 0.4f * gust + flut * Mth.sin(age * 0.14f + 1.0f)), m.head, s, age);
        }

        int n = 0;
        ModelPart part = root;
        while (part.hasChild("crown_" + n)) { part = part.getChild("crown_" + n); n++; }
        part = root;
        float sumX = m.head.xRot, sumZ = m.head.zRot;
        for (int i = 0; i < n; i++) {
            part = part.getChild("crown_" + i);
            float[] r = REST.computeIfAbsent(part, p -> new float[]{p.xRot, p.zRot});
            // the tiers near the top give most, the bottom one sits on the head
            float k = i == 0 ? 0 : 0.6f * i / n;
            part.xRot = r[0] - Mth.clamp(s.pitch, -most, most) * k;
            part.zRot = r[1] + s.roll * k;
            sumX += part.xRot;
            sumZ += part.zRot;
        }
        if (part.hasChild("cord")) {
            ModelPart cord = part.getChild("cord");
            // it hangs down the back of the cone from the tip, never through it: it may swing further back and to
            // the sides, but forward only as far as the cone's back
            cord.xRot = -sumX + 0.62f + Mth.clamp(s.swingX * 0.5f, -0.15f, 0.7f);
            cord.zRot = -sumZ + Mth.clamp(s.swingZ * 0.5f, -0.5f, 0.5f);
        }
    }

    /** Sets one flap's droop (about x for front and back, about z for the sides) and hangs its tassels straight down. */
    private static void flap(ModelPart ring, String name, boolean aboutX, float droop, ModelPart head, State s, float age) {
        if (!ring.hasChild(name)) return;
        ModelPart f = ring.getChild(name);
        float d = aboutX ? Mth.clamp(droop, name.endsWith("front") ? -0.35f : -0.6f, name.endsWith("front") ? 0.6f : 0.35f)
                : Mth.clamp(droop, name.endsWith("left") ? -0.35f : -0.6f, name.endsWith("left") ? 0.6f : 0.35f);
        if (aboutX) { f.xRot = d; f.zRot = 0; } else { f.zRot = d; f.xRot = 0; }
        float wind = Math.min(1, (Math.abs(s.windFwd) + Math.abs(s.windSide)) * 1.6f);
        for (int i = 0; i < 64; i++) {
            if (!f.hasChild("fringe_" + i)) continue;
            ModelPart p = f.getChild("fringe_" + i);
            float stir = (0.05f + 0.25f * wind) * Mth.sin(age * 0.12f + i * 0.9f);
            p.xRot = -head.xRot - ring.xRot - f.xRot + Mth.clamp(s.swingX * 0.45f + stir, -0.8f, 0.8f);
            p.zRot = -head.zRot - ring.zRot - f.zRot + Mth.clamp(s.swingZ * 0.45f + stir * 0.6f, -0.8f, 0.8f);
        }
    }

    private static void brim(ModelPart root, String name, float dx, float dz) {
        if (!root.hasChild(name)) return;
        ModelPart p = root.getChild(name);
        float[] r = REST.computeIfAbsent(p, q -> new float[]{q.xRot, q.zRot});
        p.xRot = r[0] + dx;
        p.zRot = r[1] + dz;
    }

    private static void step(State s, LivingEntity e, float partialTick, float t, float turned) {
        double x = Mth.lerp(partialTick, e.xo, e.getX()), y = Mth.lerp(partialTick, e.yo, e.getY()), z = Mth.lerp(partialTick, e.zo, e.getZ());
        float yaw = Mth.rotLerp(partialTick, e.yHeadRotO, e.yHeadRot) + turned;
        if (Double.isNaN(s.lastT) || t - s.lastT > 10 || t < s.lastT) {
            s.lastT = t; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw; s.lvy = 0;
            return;
        }
        double dt = t - s.lastT;
        if (dt <= 1e-4) return;
        float secs = (float) Math.min(dt, 4) / 20f;
        // speeds in blocks a second
        double vx = (x - s.lx) / dt * 20, vy = (y - s.ly) / dt * 20, vz = (z - s.lz) / dt * 20;
        float ay = (float) ((vy - s.lvy) / Math.max(secs, 1e-3));
        float turn = Mth.wrapDegrees(yaw - s.lastYaw) / (float) dt;
        s.lastT = t; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw; s.lvy = vy;

        float r = yaw * Mth.DEG_TO_RAD;
        float fwd = (float) (-vx * Mth.sin(r) + vz * Mth.cos(r));
        float side = (float) (vx * Mth.cos(r) + vz * Mth.sin(r));
        wind(s, e, r, t);
        float gust = 0.75f + 0.25f * Mth.sin(t * 0.05f) * Mth.sin(t * 0.021f + 1.3f);

        boolean air = !e.onGround() && !e.isPassenger();
        float pitchGoal = Mth.clamp(fwd * 0.085f + (float) vy * 0.03f + s.windFwd * gust, -0.6f, 0.9f);
        float rollGoal = Mth.clamp(side * 0.075f + turn * 0.012f + s.windSide * gust, -0.7f, 0.7f);
        float swingGoalX = Mth.clamp(fwd * 0.11f + (float) vy * 0.06f + s.windFwd * gust * 1.4f, -1.1f, 1.1f);
        float swingGoalZ = Mth.clamp(side * 0.11f + turn * 0.02f + s.windSide * gust * 1.4f, -1.1f, 1.1f);
        // in the air the hat floats off the head as the head drops away from under it
        float liftGoal = air ? Mth.clamp((float) -vy * 0.12f, 0, 1.4f) : 0;

        s.fwd = fwd;
        // a brim lags behind the head: rising it trails down, falling the air lifts it, a landing slaps it down
        float flopGoal = Mth.clamp((float) vy * 0.045f, -0.45f, 0.45f);
        // a sudden push up (the jump, the landing) kicks the springs: the tip whips down, the hat squashes
        float kick = Math.max(0, ay);
        if (kick > 40) {
            s.pitchV += kick * 0.012f;
            s.squashV += kick * 0.0016f;
            s.flopV += kick * 0.012f;
            s.swingXV += kick * 0.01f;
        }

        int steps = Math.max(1, (int) Math.ceil(secs * 120));
        float h = secs / steps;
        for (int i = 0; i < steps; i++) {
            s.pitchV += (-40f * (s.pitch - pitchGoal) - 4.5f * s.pitchV) * h; s.pitch += s.pitchV * h;
            s.rollV += (-40f * (s.roll - rollGoal) - 4.5f * s.rollV) * h; s.roll += s.rollV * h;
            s.swingXV += (-24f * (s.swingX - swingGoalX) - 4.2f * s.swingXV) * h; s.swingX += s.swingXV * h;
            s.swingZV += (-24f * (s.swingZ - swingGoalZ) - 4.2f * s.swingZV) * h; s.swingZ += s.swingZV * h;
            s.liftV += (-90f * (s.lift - liftGoal) - 9f * s.liftV) * h; s.lift += s.liftV * h;
            if (s.lift < -0.4f) { s.lift = -0.4f; s.liftV = Math.abs(s.liftV) * 0.4f; }
            s.squashV += (-140f * s.squash - 8f * s.squashV) * h; s.squash += s.squashV * h;
            s.flopV += (-70f * (s.flop - flopGoal) - 9f * s.flopV) * h; s.flop += s.flopV * h;
        }
        s.pitch = Mth.clamp(s.pitch, -0.9f, 1.3f);
        s.squash = Mth.clamp(s.squash, -0.2f, 0.3f);
        s.flop = Mth.clamp(s.flop, -0.5f, 0.6f);
    }

    // ---- wind ----

    private static final Map<LivingEntity, State> WIND = new WeakHashMap<>();

    /**
     * The wind at someone, in their frame, for other cloth to follow (see MantleCloth): out[0] how far it would lean the
     * cloth back (a wind in the face is positive), out[1] how far to the side. The same wind the hats feel.
     */
    public static void wind(LivingEntity e, float yawRad, float t, float[] out) {
        State s = WIND.computeIfAbsent(e, k -> new State());
        wind(s, e, yawRad, t);
        out[0] = s.windFwd;
        out[1] = s.windSide;
    }

    private static MethodHandle windX, windZ;
    private static boolean looked;

    /** Living Wind's wind at {@code e} as {x, z} (about 0 to 1), or null where that mod is not loaded. */
    public static double[] windAt(LivingEntity e) {
        return livingWind(e);
    }

    /** The wind in the wearer's frame, as radians of lean: back (downwind from the face) and to the side. */
    private static void wind(State s, LivingEntity e, float yawRad, float t) {
        int tick = e.tickCount;
        if (tick == s.windTick) return;
        s.windTick = tick;
        if (tick % 20 == 0 || s.windTick < 0) s.sheltered = !e.level().canSeeSky(BlockPos.containing(e.getEyePosition()).above());
        if (s.sheltered && testWind == null) { s.windFwd = s.windSide = 0; return; }
        double wx, wz;
        if (testWind != null) { wx = testWind.x; wz = testWind.z; }
        else {
            double[] w = livingWind(e);
            if (w != null) { wx = w[0]; wz = w[1]; }
            else {
                // a soft breeze that turns slowly, stronger in rain and up high
                float dir = Mth.sin(e.level().getGameTime() * 0.00011f) * 3.0f;
                float strength = 0.18f + (e.level().isRaining() ? 0.25f : 0) + (e.level().isThundering() ? 0.25f : 0)
                        + Mth.clamp((float) (e.getY() - 90) / 200f, 0, 0.3f);
                wx = Mth.cos(dir) * strength; wz = Mth.sin(dir) * strength;
            }
        }
        double m = Math.sqrt(wx * wx + wz * wz);
        if (m > 1) { wx /= m; wz /= m; }
        // the tip leans the way the wind blows: against the face is backwards
        float fwd = (float) (-wx * Mth.sin(yawRad) + wz * Mth.cos(yawRad));
        float side = (float) (wx * Mth.cos(yawRad) + wz * Mth.sin(yawRad));
        s.windFwd = -fwd * 0.55f;
        s.windSide = side * 0.55f;
    }

    /** Living Wind's wind at the wearer's eye (its client API), or null where the mod is not there. */
    private static double[] livingWind(LivingEntity e) {
        if (!looked) {
            looked = true;
            if (ModList.get() != null && ModList.get().isLoaded("livingwind")) {
                try {
                    Class<?> api = Class.forName("com.macatmovie.livingwind.api.ClientWindApi");
                    MethodType at = MethodType.methodType(float.class, double.class, double.class, double.class);
                    windX = MethodHandles.publicLookup().findStatic(api, "windXAt", at);
                    windZ = MethodHandles.publicLookup().findStatic(api, "windZAt", at);
                } catch (ReflectiveOperationException | LinkageError ex) {
                    windX = windZ = null;
                }
            }
        }
        if (windX == null) return null;
        try {
            Vec3 p = e.getEyePosition();
            return new double[]{(float) windX.invokeExact(p.x, p.y, p.z), (float) windZ.invokeExact(p.x, p.y, p.z)};
        } catch (Throwable ex) {
            windX = windZ = null;
            return null;
        }
    }
}
