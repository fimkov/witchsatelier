package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The labyrinth dragon's measures in blocks, standing at rest, facing +z of its own frame with its feet at y 0. The drawn
 * body and the server's hit boxes are both laid out by these, so what is seen is what is struck.
 */
public final class DragonBody {
    private DragonBody() {}

    /** The box it walks with: narrower than the body with its legs apart, so it fits the labyrinth's wide streets. */
    public static final float WIDTH = 4.6f, HEIGHT = 6.2f;
    /** Height of the back's line over the ground at the shoulders and at the hips. */
    public static final float SHOULDER_Y = 5.4f, HIP_Y = 5.0f;
    /** Forelegs' and hind legs' distance from the middle, forward and back, and either side. */
    public static final float SHOULDER_Z = 2.6f, HIP_Z = -2.6f, FORE_X = 1.25f, HIND_X = 1.35f;
    /** Lengths: neck from the chest to the back of the head, head to the tip of the snout, tail from the hips to the fork's tips. */
    public static final float NECK = 6.6f, HEAD = 3.2f, TAIL = 13.5f;
    /** Where the head hangs when it stands and looks ahead: up and forward of the middle. */
    public static final float HEAD_Y = 8.2f, HEAD_Z = 7.2f;
    /** Each wing from the shoulder to its tip, spread. */
    public static final float WING = 13f;
    /** The highest step its legs take without a leap: a low wall, a flat roof beside a stair. */
    public static final float STEP = 3.1f;

    // ------------------------------------------------------------------------------------------------ the parts it is struck by

    /** What can be struck, each with its box's width and height and how much of a blow it takes. */
    public enum Part {
        HEAD(2.2f, 1.9f, 1.5f), NECK_HIGH(1.6f, 1.7f, 1), NECK_LOW(1.9f, 2, 1),
        CHEST(3.6f, 3.4f, 1), HIPS(3.3f, 3.2f, 1),
        TAIL_1(2, 1.8f, 0.6f), TAIL_2(1.7f, 1.4f, 0.6f), TAIL_3(1.5f, 1.2f, 0.6f), TAIL_FORK(2.6f, 1.2f, 0.6f),
        WING_LEFT(5.5f, 3, 0.4f), WING_RIGHT(5.5f, 3, 0.4f);

        public final float width, height, hurt;

        Part(float width, float height, float hurt) {
            this.width = width;
            this.height = height;
            this.hurt = hurt;
        }

        public static final Part[] ALL = values();
    }

    /** Links in the tail, and the length of each. */
    public static final int TAIL_LINKS = 4;
    private static final float LINK = 3.05f;
    /** How far the neck can throw the middle of the head from where it leaves the chest. */
    public static final float REACH = 9;
    /** Ticks the tail needs from one side to the other once it strikes, and how far to each side it goes, in degrees. */
    public static final int SWEEP_TICKS = 8;
    public static final float SWEEP = 115;

    /** Where the neck leaves the chest, from the feet, for a body turned to {@code yaw}. */
    public static Vec3 neckBase(float yaw) {
        return turned(new Vec3(0, 5.6, 2.9), yaw);
    }

    /** A point of the body's own frame (x to its left, z ahead) in the world's directions. */
    public static Vec3 turned(Vec3 own, float yaw) {
        float s = Mth.sin(yaw * Mth.DEG_TO_RAD), c = Mth.cos(yaw * Mth.DEG_TO_RAD);
        return new Vec3(own.x * c - own.z * s, own.y, own.x * s + own.z * c);
    }

    /** The other way round: a direction of the world in the body's own frame. */
    public static Vec3 own(Vec3 world, float yaw) {
        return turned(world, -yaw);
    }

    /** How far to either side of straight ahead the neck strikes, and how far the raised forefeet come down, in degrees. */
    public static final float SNAP_SIDE = 60, SMASH_SIDE = 45;

    /** A point of the body's own frame brought round to at most {@code most} degrees off straight ahead, as far away as before. */
    public static Vec3 before(Vec3 own, float most) {
        double at = Math.atan2(own.x, own.z), to = Mth.clamp(at, -most * Mth.DEG_TO_RAD, most * Mth.DEG_TO_RAD), flat = Math.hypot(own.x, own.z);
        return at == to ? own : new Vec3(Math.sin(to) * flat, own.y, Math.cos(to) * flat);
    }

    /** One tick of the tail trailing after the hips: each link turns after the one before it. {@code tail} holds the yaw of each. */
    public static void follow(float[] tail, float yaw) {
        float before = yaw;
        for (int i = 0; i < tail.length; i++) {
            float off = Mth.wrapDegrees(tail[i] - before);
            tail[i] = before + Mth.clamp(off * 0.8f, -42, 42);
            before = tail[i];
        }
    }

    /** Where the tail points in a TAIL act, in degrees from straight behind, to its left if positive: drawn to one side, then thrown over to the other. */
    public static float sweep(float t, boolean left) {
        float side = left ? 1 : -1;
        if (t < Act.TAIL.hit) return side * SWEEP * ease(t / (Act.TAIL.hit - 4));
        if (t < Act.TAIL.hit + SWEEP_TICKS) return side * SWEEP * (1 - 2 * (t - Act.TAIL.hit) / SWEEP_TICKS);
        return -side * SWEEP * (1 - ease((t - Act.TAIL.hit - SWEEP_TICKS) / (Act.TAIL.ticks - Act.TAIL.hit - SWEEP_TICKS)));
    }

    /**
     * The middle of each {@link Part}, from the feet and in the world's directions.
     *
     * @param yaw  the way the body stands
     * @param look what it looks at, from its feet, or null
     * @param t    ticks into the act; for the acts that last it only has to grow
     * @param tail the yaw each link of the tail trails at, see {@link #follow}
     */
    public static Vec3[] place(float yaw, Vec3 look, Act act, float t, boolean left, float[] tail) {
        Vec3[] out = new Vec3[Part.ALL.length];
        float side = left ? 1 : -1, done = act.ticks == 0 ? 1 : Mth.clamp(t / act.ticks, 0, 1);
        Vec3 chest = new Vec3(0, SHOULDER_Y - 0.7, 1.9), hips = new Vec3(0, HIP_Y - 0.7, HIP_Z);
        // how far it lies down, by the acts that lay it down
        float down = switch (act) {
            case SETTLE -> ease((done - 0.35f) / 0.6f);
            case SLEEP -> 1;
            case WAKE -> 1 - ease(done / 0.7f);
            case DIE -> ease(done / 0.6f);
            case CROUCH -> 0.4f * ease(done);
            case BRACE, BARGE -> 0.3f * ease(t / 12);
            case RISE -> 0.35f * ease(t / 12) * (1 - ease((t - 14) / 12));
            case LAND -> 0.45f * (1 - ease(done));
            default -> 0;
        };
        float rear = act != Act.SMASH ? 0 : t < act.hit - 3 ? ease(t / (act.hit - 6)) : Math.max(0, (act.hit - t) / 3);
        chest = chest.add(0, 2.4 * rear - 2.9 * down, -0.8 * rear);
        hips = hips.add(0, -2.6 * down, 0);

        Vec3 from = new Vec3(0, 5.6 + 2.2 * rear - 3 * down, 2.9 - rear);
        Vec3 gaze = look == null ? null : own(look, yaw).subtract(from);
        if (gaze != null && (act == Act.SNAP || act == Act.SNATCH)) gaze = before(gaze, SNAP_SIDE);
        // the head at rest, turned to what it looks at as far as the neck allows
        Vec3 head = new Vec3(0, HEAD_Y, HEAD_Z);
        if (gaze != null) {
            double flat = Math.hypot(gaze.x, gaze.z), turn = Mth.clamp(Math.atan2(gaze.x, gaze.z), -1.35, 1.35);
            double lift = Mth.clamp(Math.atan2(gaze.y - 2.6, flat), -0.9, 0.7);
            Vec3 arm = head.subtract(from);
            head = from.add(arm.z * Math.sin(turn) * Math.cos(lift), arm.y + arm.z * Math.sin(lift), arm.z * Math.cos(turn) * Math.cos(lift));
        }
        Vec3 there = gaze == null ? new Vec3(0, 2, HEAD_Z + 2) : from.add(gaze.length() > REACH ? gaze.normalize().scale(REACH) : gaze);
        switch (act) {
            case SNIFF -> head = new Vec3(head.x * 0.4 + 1.6 * Math.sin(t * 0.09), 1.6, 7.6);
            case PEER -> { if (gaze != null) head = head.lerp(there.subtract(gaze.normalize().scale(1.8)), ease(t / 14)); }
            case ROAR -> head = head.lerp(new Vec3(0, 9.6, 6), ease(t / 14) * (1 - ease((done - 0.75f) / 0.25f)));
            case SNAP -> {
                Vec3 back = new Vec3(head.x * 0.5, 7.6, 4.8);
                if (t < act.hit - 4) head = head.lerp(back, ease(t / (act.hit - 5)));
                else if (t < act.hit) head = back.lerp(there, Mth.square((t - act.hit + 4) / 4));
                else head = there.lerp(head, ease((t - act.hit - 7) / (act.ticks - act.hit - 7)));
            }
            case SMASH -> head = t < act.hit ? head.lerp(new Vec3(0, 10.6, 5), rear) : new Vec3(0, 5.2, 7.6).lerp(head, ease((t - act.hit - 6) / 14));
            case CLAW -> head = head.add(-side * 0.8 * Math.sin(done * Math.PI), -0.8 * Math.sin(done * Math.PI), 0);
            case LEAP, GLIDE, FLY -> head = new Vec3(head.x * 0.5, 6.4, 8.6);
            case DIVE -> head = new Vec3(head.x * 0.4, 5.2, 9.2);
            case SNATCH -> {
                Vec3 far = new Vec3(head.x * 0.5, 6.4, 8.6), back = new Vec3(head.x * 0.4, 7.8, 5.2);
                if (t < act.hit - 4) head = far.lerp(back, ease(t / (act.hit - 5)));
                else if (t < act.hit) head = back.lerp(there, Mth.square((t - act.hit + 4) / 4));
                else head = there.lerp(far, ease((t - act.hit - 5) / 12));
            }
            case STAGGER -> head = head.add(side * 2.2 * Math.sin(done * Math.PI), -2.6 * Math.sin(done * Math.PI), -0.6);
            default -> {}
        }
        // asleep it lies curled, head by its flank
        Vec3 lying = act == Act.DIE ? new Vec3(1.5, 1, 7.4) : act == Act.CROUCH || act == Act.LAND || act == Act.RISE || act == Act.BRACE || act == Act.BARGE ? new Vec3(0, 3.4, 7.6) : new Vec3(3.4, 1.1, 3.2);
        head = head.lerp(lying, act == Act.CROUCH || act == Act.LAND || act == Act.RISE || act == Act.BRACE || act == Act.BARGE ? Math.min(1, down * 2) : down);
        Vec3 arch = new Vec3(0, 0.6 * (1 - down), 0);
        out[Part.HEAD.ordinal()] = head;
        out[Part.NECK_LOW.ordinal()] = from.lerp(head, 0.28).add(arch);
        out[Part.NECK_HIGH.ordinal()] = from.lerp(head, 0.66).add(arch);
        out[Part.CHEST.ordinal()] = chest;
        out[Part.HIPS.ordinal()] = hips;

        float bend = act == Act.TAIL ? sweep(t, left) : 0, low = act == Act.TAIL ? Math.min(1, t / 12) : down;
        Vec3 link = hips.add(0, 0.2, -1.2);
        for (int i = 0; i < TAIL_LINKS; i++) {
            double lag = Mth.wrapDegrees((tail == null ? yaw : tail[i]) - yaw), a = lag;
            // thrown, the whole tail swings from its root; asleep it lies round the body
            if (act == Act.TAIL) a = bend * (0.55 + 0.15 * i);
            else if (down > 0 && act != Act.CROUCH && act != Act.LAND && act != Act.RISE && act != Act.BRACE && act != Act.BARGE) a = Mth.lerp(down, lag, act == Act.DIE ? -12 * i : -34 * (i + 1));
            // in the air it trails straight behind
            double y = act == Act.FLY || act == Act.DIVE ? 4.2 - 0.25 * i : Mth.lerp(low, 4.1 - 0.95 * i, 1.1), r = a * Mth.DEG_TO_RAD;
            Vec3 end = new Vec3(link.x + Math.sin(r) * LINK, y - 0.5, link.z - Math.cos(r) * LINK);
            out[Part.TAIL_1.ordinal() + i] = i == TAIL_LINKS - 1 ? link.lerp(end, 0.75) : link.lerp(end, 0.5);
            link = end;
        }

        float open = spread(act, t);
        for (int s = 0; s < 2; s++) {
            float way = s == 0 ? 1 : -1;
            out[Part.WING_LEFT.ordinal() + s] = new Vec3(way * Mth.lerp(open, 1.2f, 6), Mth.lerp(open, 5.6f, 7) - 3 * down, Mth.lerp(open, -0.6f, 0.6f));
        }
        for (int i = 0; i < out.length; i++) out[i] = turned(out[i], yaw);
        return out;
    }

    /** How far the wings are open, 0 folded on the back to 1 spread; folded ones cannot be struck apart from the body. */
    public static float spread(Act act, float t) {
        return switch (act) {
            case GLIDE, FLY -> ease(t / 6);
            case DIVE -> 1 - 0.55f * ease(t / 10);
            case RISE -> 0.9f * ease(t / 14);
            case SNATCH -> 1;
            case LEAP -> 0.55f * ease(t / 6);
            case ROAR -> 0.8f * ease(t / 16) * (1 - ease((t - 50) / 20));
            case SMASH -> 0.7f * ease(t / 14) * (1 - ease((t - 28) / 16));
            case LAND -> 0.6f * (1 - ease(t / 16));
            default -> 0;
        };
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
