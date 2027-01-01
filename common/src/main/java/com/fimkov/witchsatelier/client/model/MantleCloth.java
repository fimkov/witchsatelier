package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.client.model.MantleModels.Col;
import com.fimkov.witchsatelier.client.model.MantleModels.Group;
import com.fimkov.witchsatelier.client.model.MantleModels.Shape;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Moves a mantle's cloth. Every row of panels has its own angle on a soft spring: walking trails the cloth back, more
 * at the hem than at the shoulders, a fall lifts it and a jump presses it down, turning and side steps swing it the
 * other way, and when the wearer stops it swings once past and settles. The lower rows are slower and follow the
 * upper ones late, so a change runs down the cloth. Panels are then kept out of the arms, the legs and the body: a
 * panel that would go into a limb is turned out about its top edge just as far as it needs. A wing group
 * (none is worn now) gathers in a little as a glide starts, then opens with a pop into a fan over the back and stays spread
 * while the glide lasts.
 */
public final class MantleCloth {
    private MantleCloth() {}

    private static final int ROWS = 8, GROUPS = 4;

    private static final class State {
        final float[][] ang = new float[GROUPS][ROWS], vel = new float[GROUPS][ROWS];
        float side, sideV, open, openV;
        float vx, vy, vz, turn;
        double lastT = Double.NaN, lx, ly, lz;
        float lastYaw;
        boolean gliding;
        /** How far a Mirror Mantle is drawn round its wearer (see BorrowshadeClient): its sides come round to the front. */
        float wrap;
        /** Whether the wind blows this cloth, and whether the next step should take up the wearer's place afresh. */
        boolean windOn, resync;
        final float[] wind = new float[2];
        /** What the raised arms do to the shoulders of a town cloak, the right one and the left one. */
        final Drape[] drape = {new Drape(), new Drape()};
        /** How far each panel is turned out of a limb's way, how fast that changes, and what it was last asked to be. */
        float[][][] push, pushV, asked;
        final float[][] shared = new float[GROUPS][ROWS], sharedV = new float[GROUPS][ROWS];
        Shape worn;
        /** The seconds since the cloth was last drawn, and whether it is taken up afresh, with nothing to ease from. */
        float dt;
        boolean fresh;

        void wear(Shape shape) {
            worn = shape;
            Group[] of = shape.groups();
            push = new float[of.length][][]; pushV = new float[of.length][][]; asked = new float[of.length][][];
            for (int g = 0; g < of.length; g++) {
                push[g] = new float[of[g].cols().length][ROWS]; pushV[g] = new float[of[g].cols().length][ROWS]; asked[g] = new float[of[g].cols().length][ROWS];
            }
        }
    }

    /** What an eased value came to, and its speed; see {@link #ease}. */
    private static float speed;

    /** A value drawn to its goal without a jerk and without going past it, in about a fifth of a second. */
    private static float ease(float at, float v, float goal, float dt) {
        float w = 15, d = at - goal, k = (float) Math.exp(-w * dt), c = (v + w * d) * dt;
        speed = (v - w * c) * k;
        return goal + (d + c) * k;
    }

    /**
     * For the drop's scene, while it draws one who hangs senseless in water or air: how far the cloth spreads round her, how far it
     * hangs off her back, and the seconds it drifts by. Null for everybody else.
     */
    public static float[] adrift;

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final Map<ModelPart, ModelPart[][][]> PARTS = new WeakHashMap<>();
    private static final Map<ModelPart, Shape> SHAPE_OF = new WeakHashMap<>();

    /**
     * The shoulder of a cloak with an arm under it. An arm that comes forward parts the long front like a curtain; one that
     * goes up over the shoulder pushes the cloth of that shoulder back and gathers it behind itself.
     */
    private static final class Drape {
        static final float FRONT = -3.9f, BACK = 4.6f;
        /** The front edge of what lies on the shoulder, how far the arm lifts it, and how far the long front is open. */
        float edge = FRONT, lift, open;
        private float edgeV, liftV, openV;

        /** As {@link #find}, but the cloth takes its time to follow the arm. */
        void follow(Colliders col, int arm, float sign, float dt, boolean fresh) {
            float e = edge, l = lift, o = open;
            find(col, arm, sign);
            if (fresh) { edgeV = liftV = openV = 0; return; }
            edge = ease(e, edgeV, edge, dt); edgeV = speed;
            lift = ease(l, liftV, lift, dt); liftV = speed;
            open = ease(o, openV, open, dt); openV = speed;
        }

        /** How much of the shoulder is bare, 0 to 1. */
        float bare() { return Mth.clamp((edge - FRONT) / 6.2f, 0, 1); }

        void find(Colliders col, int arm, float sign) {
            float top = FRONT;
            for (float z = 3; z > FRONT; z -= 0.2f) if (across(col, arm, sign, z, -1.3)) { top = z + 0.35f; break; }
            edge = top;
            lift = 0;
            for (float up = 0; up <= 1.01f; up += 0.1f) {
                lift = up;
                boolean hit = false;
                for (float z = edge + 0.2f; z < 3 && !hit; z += 0.5f) hit = across(col, arm, sign, z, -0.3 - up);
                if (!hit) break;
            }
            // where the hand is before the chest: at the end of the forearm, if the arm has an elbow
            int low = col.n > 5 ? arm + 4 : arm;
            double[] r = col.rot[low], o = col.pos[low];
            float before = (float) -(o[2] + (low == arm ? r[7] * 10 : r[7] * 6 - r[8] * 2)) - 2.4f;
            float k = Mth.clamp(before / 3.2f, 0, 1);
            // and it stays open while the arm is up
            open = Math.max(k * k * (3 - 2 * k), Math.min(1, bare() * 1.6f));
        }

        private static boolean across(Colliders col, int arm, float sign, double z, double y) {
            for (double x = 4.6; x < 10.6; x += 0.8) { PT[0] = sign * x; PT[1] = y; PT[2] = z; if (col.inside(PT, arm, 0.05) || col.n > 5 && col.inside(PT, arm + 4, 0.05)) return true; }
            return false;
        }
    }

    public static void apply(HumanoidModel<?> m, Shape shape, LivingEntity e, float limbSwing, float amount, float partialTick, float age) {
        apply(m, shape, e, limbSwing, amount, partialTick, age, false);
    }

    /** As above; with wind, the cloth also streams with the wind where the wearer stands (as the hats do, see HatSway). */
    public static void apply(HumanoidModel<?> m, Shape shape, LivingEntity e, float limbSwing, float amount, float partialTick, float age,
                             boolean wind) {
        if (e == null) return;
        // from far off nobody sees how closely a panel lies on an arm
        double off = wind ? net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(e.position()) : 0;
        care = off < 20 * 20 ? 9 : off < 36 * 36 ? 4 : 0;
        ModelPart[][][] parts = parts(m, shape);
        State s = STATES.computeIfAbsent(e, k -> new State());
        s.windOn = wind;
        s.dt = 0;
        s.fresh = s.worn != shape;
        if (s.fresh) s.wear(shape);
        step(s, m, shape, e, limbSwing, amount, partialTick, age);

        boolean cowl = shape.hasCowl() && e.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        m.head.visible = cowl;
        if (m.body.hasChild("hood")) {
            ModelPart hood = m.body.getChild("hood");
            hood.visible = !cowl;
            hood.xRot = 0.12f + 0.4f * s.ang[0][0] - 0.25f * Math.max(0, Math.min(1, s.open));
            hood.zRot = s.side * 0.3f;
        }

        s.wrap = Mth.clamp(com.fimkov.witchsatelier.client.BorrowshadeClient.wrap(e, partialTick), -0.3f, 1.15f);
        lay(m, shape, s, parts, age);
    }

    /** A town cloak on nobody, as it hangs when all is still. */
    static void hang(HumanoidModel<?> m, Shape shape) {
        State s = new State();
        s.windOn = s.fresh = true;
        s.wear(shape);
        for (float[] a : s.ang) for (int i = 0; i < ROWS; i++) a[i] = rest(i);
        care = 9;
        lay(m, shape, s, parts(m, shape), 0);
    }

    private static void lay(HumanoidModel<?> m, Shape shape, State s, ModelPart[][][] parts, float age) {
        Colliders col = Colliders.of(m);
        if (s.windOn) for (int i = 0; i < 2; i++) {
            Drape d = s.drape[i];
            d.follow(col, i + 1, i == 0 ? -1 : 1, s.dt, s.fresh);
            String name = i == 0 ? "roof_r" : "roof_l";
            if (!m.body.hasChild(name)) continue;
            ModelPart roof = m.body.getChild(name);
            roof.zScale = (Drape.BACK - d.edge) / (Drape.BACK - Drape.FRONT);
            roof.z = Drape.BACK * (1 - roof.zScale);
            roof.y = -d.lift;
        }
        for (int g = 0; g < shape.groups().length; g++) pose(parts[g], shape.groups()[g], s, g, col, age);
    }

    /**
     * Throws a wearer's cloth up and out at once, as when it steps out of the air somewhere else: every row is given a push
     * that the springs then let down, the lower rows most. The jump in place itself is not taken as speed.
     */
    public static void kick(LivingEntity e, float lift) {
        State s = STATES.get(e);
        if (s == null) return;
        s.resync = true;
        for (int g = 0; g < GROUPS; g++)
            for (int i = 0; i < ROWS; i++) s.vel[g][i] += lift * (0.6f + 0.15f * i);
        s.sideV += lift * 0.4f;
    }

    private static ModelPart[][][] parts(HumanoidModel<?> m, Shape shape) {
        if (SHAPE_OF.get(m.body) != shape) PARTS.remove(m.body);
        return PARTS.computeIfAbsent(m.body, b -> {
            SHAPE_OF.put(b, shape);
            ModelPart[][][] out = new ModelPart[shape.groups().length][][];
            for (int g = 0; g < out.length; g++) {
                Group gr = shape.groups()[g];
                out[g] = new ModelPart[gr.cols().length][];
                for (int c = 0; c < gr.cols().length; c++) {
                    out[g][c] = new ModelPart[gr.cols()[c].widths().length];
                    for (int r = 0; r < out[g][c].length; r++) out[g][c][r] = b.getChild(MantleModels.panel(g, c, r));
                }
            }
            return out;
        });
    }

    // ------------------------------------------------------------------------------------------------- springs

    private static void step(State s, HumanoidModel<?> m, Shape shape, LivingEntity e, float limbSwing, float amount, float partialTick, float t) {
        double x = Mth.lerp(partialTick, e.xo, e.getX()), y = Mth.lerp(partialTick, e.yo, e.getY()), z = Mth.lerp(partialTick, e.zo, e.getZ());
        float yaw = Mth.rotLerp(partialTick, e.yBodyRotO, e.yBodyRot);
        if (Double.isNaN(s.lastT) || t - s.lastT > 10 || t < s.lastT) {
            s.fresh = true;
            s.lastT = t; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw;
            for (int g = 0; g < shape.groups().length; g++)
                for (int i = 0; i < shape.groups()[g].lengths().length; i++) s.ang[g][i] = rest(i);
            return;
        }
        if (s.resync) {
            s.resync = false;
            s.lastT = t; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw;
            return;
        }
        double dtTicks = t - s.lastT;
        if (dtTicks <= 1e-4) return;
        float dt = (float) Math.min(dtTicks, 4) / 20f;
        s.dt = dt;
        // speeds in blocks a second, smoothed so a tick's step does not jerk the cloth
        float k = 1 - (float) Math.exp(-dt / 0.09f);
        s.vx += ((float) ((x - s.lx) / dtTicks * 20) - s.vx) * k;
        s.vy += ((float) ((y - s.ly) / dtTicks * 20) - s.vy) * k;
        s.vz += ((float) ((z - s.lz) / dtTicks * 20) - s.vz) * k;
        s.turn += (Mth.wrapDegrees(yaw - s.lastYaw) / (float) dtTicks * 20 - s.turn) * k;
        s.lastT = t; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw;

        float r = yaw * Mth.DEG_TO_RAD;
        float fwd = -s.vx * Mth.sin(r) + s.vz * Mth.cos(r);
        float side = s.vx * Mth.cos(r) + s.vz * Mth.sin(r);
        boolean glide = e.isFallFlying();
        if (glide && !s.gliding) s.openV = -2.6f;    // the cloak gathers in before it opens
        s.gliding = glide;

        float windBack = 0, windSide = 0;
        if (s.windOn) {
            HatSway.wind(e, r, t, s.wind);
            float gust = 0.75f + 0.25f * Mth.sin(t * 0.05f) * Mth.sin(t * 0.021f + 1.3f);
            windBack = s.wind[0] * gust;
            windSide = s.wind[1] * gust;
        }

        int sub = Math.max(1, (int) Math.ceil(dt / 0.01f));
        float h = dt / sub;
        // a body bent over whole (drawing, see PenMotion) hangs its cloth from where the shoulders now are
        float[] bend = com.fimkov.witchsatelier.client.PenMotion.bend(e);
        float bp = bend == null ? 0 : bend[1], bd = bend == null ? 0 : bend[2];
        float grav = glide ? 0 : -m.body.xRot - bp;
        // one who sneaks brings the shoulders down, and a long town cloak lies down on the ground too
        boolean low = bend == null && s.windOn && e.isCrouching();
        float over = low ? m.body.xRot : bp;
        for (int g = 0; g < shape.groups().length; g++) {
            Group gr = shape.groups()[g];
            int n = gr.lengths().length;
            float[] a = s.ang[g], v = s.vel[g];
            float prevGoal = 0;
            // how high each row's top is over the ground, for a hem that lies down on it rather than through it
            float px = 0.9375f / 16, hy = (0.70f - bd) + ((24 - gr.hingeY()) * px - 0.70f) * Mth.cos(bp) - (low ? (m.body.y + 2) * px : 0);
            for (int i = 0; i < n; i++) {
                float depth = n == 1 ? 1 : i / (float) (n - 1);
                float reach = 0.45f + 0.55f * depth;
                float dyn;
                if (glide) {
                    // the air holds it along the back; a slow ripple runs down it
                    dyn = 0.1f + 0.05f * Mth.sin(t * 0.13f - i * 0.9f) * reach;
                } else {
                    dyn = Mth.clamp(fwd, -2, 9) * 0.04f * reach
                            + (s.vy < 0 ? Math.min(1.1f, -s.vy * 0.075f) * reach : -Math.min(0.22f, s.vy * 0.035f))
                            + Mth.sin(t * 0.05f + i) * 0.008f
                            + windBack * 0.9f * reach + Math.abs(windSide) * 0.25f * reach
                            + (windBack != 0 ? Mth.sin(t * 0.17f - i * 0.8f) * 0.03f * reach : 0);
                }
                float goal = rest(i) + grav + dyn * gr.resp();
                if (i > 0) goal += 0.5f * (a[i - 1] - prevGoal);
                prevGoal = goal;
                float len = gr.lengths()[i] * px;
                if ((bend != null || low) && hy - 0.03f < len) goal = Math.max(goal, (float) Math.acos(Mth.clamp((hy - 0.03f) / len, -1, 1)) - over);
                hy -= len * Mth.cos(a[i] + over);
                float w = Mth.TWO_PI * (1.8f - 0.75f * depth), zeta = 0.5f;
                for (int j = 0; j < sub; j++) {
                    v[i] += (w * w * (goal - a[i]) - 2 * zeta * w * v[i]) * h;
                    a[i] += v[i] * h;
                }
                a[i] = Mth.clamp(a[i], -0.8f - bp, 1.5f);
            }
        }
        float sideGoal = Mth.clamp(-side * 0.06f - s.turn * 0.0018f - windSide * 0.6f, -0.35f, 0.35f) + Mth.sin(limbSwing * 0.6662f) * 0.04f * Math.min(1, amount);
        float ws = Mth.TWO_PI * 1.2f;
        float openGoal = glide ? 1 : 0, wo = Mth.TWO_PI * 1.5f;
        for (int j = 0; j < sub; j++) {
            s.sideV += (ws * ws * (sideGoal - s.side) - 2 * 0.55f * ws * s.sideV) * h;
            s.side += s.sideV * h;
            s.openV += (wo * wo * (openGoal - s.open) - 2 * 0.32f * wo * s.openV) * h;
            s.open += s.openV * h;
        }
    }

    private static float rest(int row) {
        return 0.04f + 0.02f * row;
    }

    // ------------------------------------------------------------------------------------------------- posing

    private static final double[] R = new double[9], T = new double[9];
    private static final double[] PT = new double[3];
    /** How often the angle that clears a limb is halved; 0: limbs do not push the cloth. */
    private static int care = 9;

    private static final float[] SHARED = new float[ROWS];

    /**
     * Poses one group. A first pass finds how far the limbs push each row of the back columns; the back then moves out
     * as one sheet (each column at least most of the hardest push in its row) and the side columns swing back with it
     * a little, so a stride lifts the whole back of the cloak instead of flicking single strips out.
     */
    private static void pose(ModelPart[][] parts, Group gr, State s, int g, Colliders col, float age) {
        java.util.Arrays.fill(SHARED, 0);
        if (gr.collide() && care > 0) for (int c = 0; c < gr.cols().length; c++)
            if (gr.cols()[c].kind() == Col.BACK) column(parts, gr, s, g, col, c, false);
        for (int i = 0; i < ROWS; i++) {
            s.shared[g][i] = s.fresh ? SHARED[i] : ease(s.shared[g][i], s.sharedV[g][i], SHARED[i], s.dt);
            s.sharedV[g][i] = s.fresh ? 0 : speed;
            SHARED[i] = s.shared[g][i];
        }
        for (int c = 0; c < gr.cols().length; c++) column(parts, gr, s, g, col, c, true);
    }

    private static void column(ModelPart[][] parts, Group gr, State s, int g, Colliders col, int c, boolean write) {
        int n = gr.lengths().length;
        float open = gr.wing() ? s.open : 0;
        float oc = Mth.clamp(open, 0, 1);
        Col cl = gr.cols()[c];
        boolean spreads = gr.wing() && cl.kind() != Col.FRONT;
        float o = spreads ? oc : 0;
        double theta = Mth.lerp(o, cl.theta(), 0);
        double px = Mth.lerp(o, cl.x(), cl.fx()), py = gr.hingeY(), pz = Mth.lerp(o, cl.z(), Math.max(cl.z(), 3.0f));
        // drawn round her: the side panels swing round to the front and their tops come forward, and every hem tucks in
        float wr = s.wrap;
        if (wr != 0 && cl.kind() == Col.SIDE) {
            float wc = Mth.clamp(wr, 0, 1);
            theta += Math.signum(cl.theta()) * Mth.HALF_PI * wr;
            px = Mth.lerp(wc, px, Math.signum(cl.x()) * 3.6);
            pz = Mth.lerp(wc, pz, -2.7);
        }
        // a town cloak gives way to the arms
        Drape d = !s.windOn || Math.abs(cl.x()) < 1 || cl.kind() == Col.BACK ? null : s.drape[cl.x() < 0 ? 0 : 1];
        boolean cape = gr.resp() < 1 && py < 0, curtain = d != null && cl.kind() == Col.FRONT && n > 2;
        float wide = 1, tall = 1, most = 0.6f;
        if (d != null) {
            float bare = d.bare(), sign = Math.signum(cl.x());
            // under an arm that is up nothing holds the side any more, and it hangs
            most = cl.kind() == Col.FRONT ? 2.6f : Math.max(0.3f, 1.7f - 3.4f * bare);
            if (curtain) {
                px = Mth.lerp(d.open, px, sign * 9.6);
                pz = Mth.lerp(d.open, pz, -2.4);
                theta -= sign * d.open * Mth.HALF_PI;
                most = 0.6f;
            } else if (cl.kind() == Col.FRONT) {
                py -= d.lift;
                pz = Math.max(pz, d.edge + 0.4);
                tall = 1 - 0.85f * bare;
            } else {
                if (cape) py -= d.lift;
                float k = cape ? bare : 0.6f * bare;
                wide = 1 - 0.75f * k;
                pz += 3.2f * k;
            }
        }
        double fan = spreads ? -cl.fan() * open : 0;
        float push = 0;
        for (int r = 0; r < parts[c].length; r++) {
            int ri = Math.min(r, ROWS - 1);
            float depth = n == 1 ? 1 : r / (float) (n - 1);
            double stream = s.ang[g][ri];
            if (write && cl.kind() == Col.SIDE) stream += 0.6 * SHARED[ri] * (1 - o);
            double roll = s.side * (0.35 + 0.65 * depth) * (gr.resp() < 1 ? 0.15 : 1) + fan;
            double flare = cl.flare() * (1 - o) + 0.03 * r;
            flare -= 0.32 * wr * depth;
            if (adrift != null) {
                stream += adrift[1] * (0.25 + 0.55 * depth) + 0.16 * depth * Math.sin(adrift[2] * 0.9 - depth * 2.0 + c * 0.35);
                flare += adrift[0] * (0.10 + 0.70 * depth) + 0.13 * depth * Math.sin(adrift[2] * 1.05 - depth * 2.2 + c * 1.3);
            }
            float w = cl.widths()[r] * wide, len = gr.lengths()[r] * tall;
            float need = gr.collide() && care > 0 ? clearance(col, px, py, pz, roll, stream, theta, flare, w, len, most) : 0;
            // a limb it cannot get out of the way of does not throw it about: it stays as it was
            if (need < 0) need = s.fresh ? 0 : s.asked[g][c][ri];
            if (write) s.asked[g][c][ri] = need;
            // a pushed row keeps some of the push below it so the cloth curves out rather than folding back in
            push = Math.max(need, push * 0.6f);
            if (!write) SHARED[ri] = Math.max(SHARED[ri], push);
            else if (cl.kind() == Col.BACK) push = Math.max(push, 0.8f * SHARED[ri]);
            if (write) {
                s.push[g][c][ri] = s.fresh ? push : ease(s.push[g][c][ri], s.pushV[g][c][ri], push, s.dt);
                s.pushV[g][c][ri] = s.fresh ? 0 : speed;
                push = s.push[g][c][ri];
            }
            rotation(R, roll, stream, theta, flare + push);
            if (write) {
                ModelPart p = parts[c][r];
                if (s.windOn) { p.xScale = wide; p.yScale = tall; }
                p.x = (float) px; p.y = (float) py; p.z = (float) pz;
                euler(R, p);
            }
            px += R[1] * len; py += R[4] * len; pz += R[7] * len;
        }
    }

    /** How far a panel must turn out about its top edge to clear the limbs, 0 when it is clear already, less than 0 when no angle will do. */
    private static float clearance(Colliders col, double px, double py, double pz, double roll, double stream, double theta,
                                   double flare, float w, float len, float most) {
        if (!hits(col, px, py, pz, roll, stream, theta, flare, w, len)) return 0;
        float lo = 0, hi = most;
        if (hits(col, px, py, pz, roll, stream, theta, flare + hi, w, len)) return -1;
        for (int i = 0; i < care; i++) {
            float mid = (lo + hi) / 2;
            if (hits(col, px, py, pz, roll, stream, theta, flare + mid, w, len)) lo = mid; else hi = mid;
        }
        return hi;
    }

    private static final float[][] PROBES = {{0, 1}, {-0.45f, 1}, {0.45f, 1}, {0, 0.5f}, {-0.5f, 0.5f}, {0.5f, 0.5f}};

    private static boolean hits(Colliders col, double px, double py, double pz, double roll, double stream, double theta,
                                double flare, float w, float len) {
        rotation(T, roll, stream, theta, flare);
        for (float[] pr : PROBES) {
            double lx = pr[0] * w, ly = pr[1] * len;
            PT[0] = px + T[0] * lx + T[1] * ly;
            PT[1] = py + T[3] * lx + T[4] * ly;
            PT[2] = pz + T[6] * lx + T[7] * ly;
            if (col.inside(PT)) return true;
        }
        return false;
    }

    /** out = Rz(roll) Rx(stream) Ry(theta) Rx(flare), row-major. */
    private static void rotation(double[] out, double roll, double stream, double theta, double flare) {
        double cz = Math.cos(roll), sz = Math.sin(roll), cs = Math.cos(stream), ss = Math.sin(stream);
        double ct = Math.cos(theta), st = Math.sin(theta), cf = Math.cos(flare), sf = Math.sin(flare);
        // A = Rz Rx(stream)
        double a00 = cz, a01 = -sz * cs, a02 = sz * ss;
        double a10 = sz, a11 = cz * cs, a12 = -cz * ss;
        double a20 = 0, a21 = ss, a22 = cs;
        // B = Ry(theta) Rx(flare)
        double b00 = ct, b01 = st * sf, b02 = st * cf;
        double b10 = 0, b11 = cf, b12 = -sf;
        double b20 = -st, b21 = ct * sf, b22 = ct * cf;
        out[0] = a00 * b00 + a01 * b10 + a02 * b20; out[1] = a00 * b01 + a01 * b11 + a02 * b21; out[2] = a00 * b02 + a01 * b12 + a02 * b22;
        out[3] = a10 * b00 + a11 * b10 + a12 * b20; out[4] = a10 * b01 + a11 * b11 + a12 * b21; out[5] = a10 * b02 + a11 * b12 + a12 * b22;
        out[6] = a20 * b00 + a21 * b10 + a22 * b20; out[7] = a20 * b01 + a21 * b11 + a22 * b21; out[8] = a20 * b02 + a21 * b12 + a22 * b22;
    }

    /** Sets a part's angles to the rotation m = Rz Ry Rx, the order ModelPart turns in. */
    private static void euler(double[] m, ModelPart p) {
        double sy = -m[6];
        if (sy > 0.99999) {
            p.yRot = Mth.HALF_PI; p.zRot = 0; p.xRot = (float) Math.atan2(m[1], m[4]);
        } else if (sy < -0.99999) {
            p.yRot = -Mth.HALF_PI; p.zRot = 0; p.xRot = (float) Math.atan2(-m[1], m[4]);
        } else {
            p.yRot = (float) Math.asin(sy);
            p.xRot = (float) Math.atan2(m[7], m[8]);
            p.zRot = (float) Math.atan2(m[3], m[0]);
        }
    }

    // ------------------------------------------------------------------------------------------------- colliders

    /** The body, the arms and the legs as boxes, in the body's own frame, a little fattened for the cloth's thickness. */
    private static final class Colliders {
        static final Colliders INSTANCE = new Colliders();
        /** The body, two arms, two legs; then, if the arms have elbows, the two forearms. */
        int n = 5;
        final double[][] rot = new double[7][9], pos = new double[7][3];
        final double[][] box = new double[7][6];
        static final double M = 0.55;

        static Colliders of(HumanoidModel<?> m) {
            Colliders c = INSTANCE;
            double[] bodyR = new double[9];
            zyx(bodyR, m.body.zRot, m.body.yRot, m.body.xRot);
            ModelPart[] limbs = {m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
            double[][] boxes = {{-3.3, -2.3, -2.3, 1.3, 10.3, 2.3}, {-1.3, -2.3, -2.3, 3.3, 10.3, 2.3},
                    {-2.3, 0, -2.3, 2.3, 6.0, 2.3}, {-2.3, 0, -2.3, 2.3, 6.0, 2.3}};
            // the body itself, already in its own frame
            identity(c.rot[0]);
            c.pos[0][0] = c.pos[0][1] = c.pos[0][2] = 0;
            c.box[0] = new double[]{-4.3, -0.5, -2.3, 4.3, 12.3, 2.3};
            double[] lr = new double[9], tmp = new double[9];
            for (int i = 0; i < 4; i++) {
                ModelPart l = limbs[i];
                zyx(lr, l.zRot, l.yRot, l.xRot);
                // limb frame in body frame: Rb^T (pl - pb), Rb^T Rl
                double dx = l.x - m.body.x, dy = l.y - m.body.y, dz = l.z - m.body.z;
                c.pos[i + 1][0] = bodyR[0] * dx + bodyR[3] * dy + bodyR[6] * dz;
                c.pos[i + 1][1] = bodyR[1] * dx + bodyR[4] * dy + bodyR[7] * dz;
                c.pos[i + 1][2] = bodyR[2] * dx + bodyR[5] * dy + bodyR[8] * dz;
                for (int r = 0; r < 3; r++)
                    for (int k = 0; k < 3; k++)
                        tmp[r * 3 + k] = bodyR[r] * lr[k] + bodyR[3 + r] * lr[3 + k] + bodyR[6 + r] * lr[6 + k];
                System.arraycopy(tmp, 0, c.rot[i + 1], 0, 9);
                c.box[i + 1] = boxes[i];
            }
            c.n = m.rightArm.hasChild("fore") ? 7 : 5;
            for (int i = 1; i < 3 && c.n > 5; i++) {
                ModelPart fore = limbs[i - 1].getChild("fore");
                double[] r = c.rot[i], o = c.pos[i], f = c.rot[i + 4], b = boxes[i - 1];
                double cos = Math.cos(fore.xRot), sin = Math.sin(fore.xRot);
                for (int k = 0; k < 3; k++) {
                    c.pos[i + 4][k] = o[k] + r[3 * k] * fore.x + r[3 * k + 1] * fore.y + r[3 * k + 2] * fore.z;
                    f[3 * k] = r[3 * k];
                    f[3 * k + 1] = r[3 * k + 1] * cos + r[3 * k + 2] * sin;
                    f[3 * k + 2] = -r[3 * k + 1] * sin + r[3 * k + 2] * cos;
                }
                c.box[i] = new double[]{b[0], b[1], b[2], b[3], 4.3, b[5]};
                c.box[i + 4] = new double[]{b[0], -0.3, -4.3, b[3], 6.3, 0.3};
            }
            return c;
        }

        boolean inside(double[] p) {
            for (int i = 0; i < n; i++) if (inside(p, i, M)) return true;
            return false;
        }

        boolean inside(double[] p, int i, double more) {
            double[] r = rot[i], o = pos[i], b = box[i];
            double dx = p[0] - o[0], dy = p[1] - o[1], dz = p[2] - o[2];
            double lx = r[0] * dx + r[3] * dy + r[6] * dz;
            double ly = r[1] * dx + r[4] * dy + r[7] * dz;
            double lz = r[2] * dx + r[5] * dy + r[8] * dz;
            return lx > b[0] - more && lx < b[3] + more && ly > b[1] - more && ly < b[4] + more && lz > b[2] - more && lz < b[5] + more;
        }

        private static void identity(double[] m) {
            for (int i = 0; i < 9; i++) m[i] = i % 4 == 0 ? 1 : 0;
        }

        private static void zyx(double[] out, double z, double y, double x) {
            double cz = Math.cos(z), sz = Math.sin(z), cy = Math.cos(y), sy = Math.sin(y), cx = Math.cos(x), sx = Math.sin(x);
            out[0] = cz * cy; out[1] = cz * sy * sx - sz * cx; out[2] = cz * sy * cx + sz * sx;
            out[3] = sz * cy; out[4] = sz * sy * sx + cz * cx; out[5] = sz * sy * cx - cz * sx;
            out[6] = -sy; out[7] = cy * sx; out[8] = cy * cx;
        }
    }
}
