package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.TownWitchRenderer.Motion;
import com.fimkov.witchsatelier.client.model.Townsfolk;
import com.fimkov.witchsatelier.entity.TownGame;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.registry.ModParticles;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

import static com.fimkov.witchsatelier.entity.TownWitchEntity.*;

/**
 * What the people of Kalhn hold and touch. A thing is put where it belongs first: the twigs of a broom on the ground, the
 * notebook on the lap or the table and the nib on its page, the ball in its flight; then the arms reach for it. All in
 * pixels of the model: y down with the ground at 24, -z ahead, +x to their left.
 */
final class TownGrip {
    private TownGrip() {}

    static final int NONE = 0, SWEEP = 1, BROOM = 2, DRAW = 3, BOARD = 4, BALL = 5, ROPE = 6, EYES = 7, RING = 8, CLAP = 9, OAR = 10, OWN_HAT = 11, TEA = 12;

    /** A thing on its own: where its origin is, how it is turned and how large it is. */
    record Free(String part, Vector3f at, Quaternionf turn, float size) {}

    /** What this one's hands are at. */
    static int of(TownWitchEntity e) {
        if (e.isSleeping()) return NONE;
        if (e.act() == TownWitchEntity.DRAW) return DRAW;
        if (e.act() == TownWitchEntity.BOARD) return BOARD;
        if (e.act() == ASK) return OWN_HAT;
        if (e.ferry() != null && e.ferry().ferryman() == e && e.ferry().rowing(1) >= 0) return OAR;
        if (e.act() == COVER) return EYES;
        if (e.act() == DRINK) return TEA;
        if (e.gameStart() >= 0) switch (e.game()) {
            case TownGame.BALL -> { return BALL; }
            case TownGame.ROPE -> { return e.gameIndex() < 2 ? ROPE : e.gameIndex() > 2 ? CLAP : NONE; }
            case TownGame.RING -> { return RING; }
            default -> {}
        }
        if (e.carried() == TownWitchEntity.BROOM) return e.act() == TownWitchEntity.SWEEP ? SWEEP : BROOM;
        return NONE;
    }

    // ------------------------------------------------------------------------------------------------ arms and places

    /** From the elbow to the middle of the hand. */
    private static final float FOREARM = 4.6f;

    /** Where the middle of the hand is in an arm's own pixels, bent so far. */
    private static Vector3f hand(float c, float bend) {
        float cos = Mth.cos(bend), sin = Mth.sin(bend);
        return new Vector3f(c, Townsfolk.ELBOW_Y + FOREARM * cos - Townsfolk.ELBOW_Z * sin, Townsfolk.ELBOW_Z - FOREARM * sin - Townsfolk.ELBOW_Z * cos);
    }

    /** Bends an arm so that the middle of its hand is at a place, as far as {@code k} goes, and says where the hand is. */
    static Vector3f reach(ModelPart arm, boolean right, boolean slim, Vector3f to, float k) {
        float side = right ? -1 : 1;
        // behind the back the elbow stands out, over the shoulder it goes up with the hand a little, and else it hangs
        float high = ease(arm.y - to.y, 2, 9);
        Vector3f elbow = to.z > arm.z + 1.5f ? new Vector3f(side, 0, 0.35f) : new Vector3f(side * (0.55f + 0.5f * high), 1 - 0.55f * high, 0.25f);
        // what lies across the chest lies level
        float low = ease(to.y, 5.5f, 8);
        if (to.z < arm.z - 2) elbow.lerp(new Vector3f(side * (1 - 0.75f * low), 0.35f + 0.85f * low, 0.1f), ease(-side * to.x, -1, 0) * ease(to.y, 3, 5));
        return reach(arm, right, slim, to, k, elbow);
    }

    /** As above, with the way the elbow points. */
    static Vector3f reach(ModelPart arm, boolean right, boolean slim, Vector3f to, float k, Vector3f elbow) {
        float c = (slim ? 0.5f : 1) * (right ? -1 : 1);
        ModelPart fore = arm.getChild("fore");
        if (k > 0.001f) {
            Vector3f v = new Vector3f(to).sub(arm.x, arm.y, arm.z);
            float far = v.length();
            // the shoulder gives a little for what is far off
            if (far > 8.2f) {
                float give = Math.min(1.8f, far - 8.2f) * k;
                arm.x += v.x / far * give; arm.y += v.y / far * give; arm.z += v.z / far * give;
                v.set(to).sub(arm.x, arm.y, arm.z);
                far = v.length();
            }
            float lo = 0, hi = 2;
            for (int i = 0; i < 14; i++) { float mid = (lo + hi) / 2; if (hand(c, mid).length() > far) lo = mid; else hi = mid; }
            float bend = (lo + hi) / 2;
            Vector3f e1 = hand(c, bend).normalize(), e2 = new Vector3f(0, 0, 1).sub(new Vector3f(e1).mul(e1.z)).normalize(), e3 = new Vector3f(e1).cross(e2);
            Vector3f f1 = new Vector3f(v).normalize(), f2 = new Vector3f(elbow).sub(new Vector3f(f1).mul(f1.dot(elbow)));
            if (f2.lengthSquared() < 1e-4f) f2.set(0, 0, 1).sub(new Vector3f(f1).mul(f1.z));
            f2.normalize();
            Vector3f f3 = new Vector3f(f1).cross(f2);
            Quaternionf q = new Matrix3f(f1, f2, f3).mul(new Matrix3f(e1, e2, e3).transpose()).getNormalizedRotation(new Quaternionf());
            Vector3f a = Townsfolk.angles(new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).slerp(q, Math.min(1, k)));
            arm.setRotation(a.x, a.y, a.z);
            fore.xRot = Mth.lerp(Math.min(1, k), fore.xRot, -bend);
        }
        return new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(hand(c, -fore.xRot)).add(arm.x, arm.y, arm.z);
    }

    /** The place on a stick from {@code a} toward {@code b} that is an arm's length from this shoulder, or the nearest there is. */
    private static Vector3f along(ModelPart arm, Vector3f a, Vector3f b) {
        Vector3f d = new Vector3f(b).sub(a).normalize(), m = new Vector3f(a).sub(arm.x, arm.y, arm.z);
        float p = m.dot(d), q = p * p - m.lengthSquared() + 8.6f * 8.6f;
        return new Vector3f(a).add(d.mul(-p - (q > 0 ? Mth.sqrt(q) : 0)));
    }

    /** From the world into the model as it stands. */
    static Vector3f local(TownWitchEntity e, float partial, Vec3 w) {
        double a = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD, k = 16 / e.look().scale();
        double x = w.x - Mth.lerp(partial, e.xo, e.getX()), y = w.y - Mth.lerp(partial, e.yo, e.getY()), z = w.z - Mth.lerp(partial, e.zo, e.getZ());
        return new Vector3f((float) ((x * Math.cos(a) + z * Math.sin(a)) * k), (float) (24 - y * k), (float) ((x * Math.sin(a) - z * Math.cos(a)) * k));
    }

    static Vec3 world(TownWitchEntity e, float partial, Vector3f m) {
        double a = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD, k = e.look().scale() / 16;
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()) + (m.x * Math.cos(a) + m.z * Math.sin(a)) * k, Mth.lerp(partial, e.yo, e.getY()) + (24 - m.y) * k, Mth.lerp(partial, e.zo, e.getZ()) + (m.x * Math.sin(a) - m.z * Math.cos(a)) * k);
    }

    private static float ease(float t, float from, float to) { t = Mth.clamp((t - from) / (to - from), 0, 1); return t * t * (3 - 2 * t); }

    /** The head turns to look at a place, as far as {@code k} goes. */
    private static void look(ModelPart head, Vector3f at, float k) {
        float x = at.x - head.x, y = at.y - head.y + 4, z = at.z - head.z, h = Mth.sqrt(x * x + z * z);
        head.xRot = Mth.lerp(k, head.xRot, Mth.clamp((float) Math.atan2(y, h) * 0.8f, -0.9f, 0.72f));
        head.yRot = Mth.lerp(k, head.yRot, Mth.clamp((float) Math.atan2(-x, -z), -1.1f, 1.1f));
    }

    // ------------------------------------------------------------------------------------------------ what is held

    /** The page of the notebook: where its middle is and how it lies, by how the one with it sits. */
    static Vector3f page(TownWitchEntity e, ModelPart body) {
        return switch (e.posture()) {
            // the table is four pixels of the world higher than the stool
            case DESK -> new Vector3f(0, 24 - 4 / e.look().scale() - 1.15f, -11.4f);
            case SIT, GROUND, KNEEL -> new Vector3f(0, body.y + 7.6f, body.z - 7.6f);
            default -> new Vector3f(1, body.y + 9.4f, body.z - 8.2f);
        };
    }

    static Quaternionf slant(TownWitchEntity e) { return new Quaternionf().rotationX(e.posture() == DESK ? 0 : e.posture() == STAND ? 0.5f : 0.3f); }

    static void apply(TownWitchEntity e, TownWitchRenderer.Model b, Motion m, float partial) {
        m.free.clear();
        float k = Mth.clamp(m.v(Motion.HOLD), 0, 1), now = e.tickCount + partial, t = now - m.since, clock = e.level().getGameTime() - Math.max(0, e.gameStart()) + partial;
        boolean slim = Townsfolk.slim(e.look());
        if (k > 0.01f) switch (m.grip) {
            case SWEEP, BROOM -> broom(e, b, m, slim, k, m.grip == SWEEP ? now - m.gripAt : -1, partial);
            case OAR -> oar(e, b, m, slim, k, partial);
            case OWN_HAT -> {
                // the other hand open, there is nothing to be done
                float up = ease(t, 6, 20) - ease(t, 80, 94);
                if (up > 0.01f) reach(b.leftArm, false, slim, new Vector3f(8.4f, b.body.y + 8.6f - 1.4f * up, b.body.z - 4.6f - 1.2f * up), k * up);
                float tap = Math.max(0, Mth.sin((t - 26) * 0.42f)) * (t > 26 && t < 72 ? 1 : 0);
                Vector3f cuff = new Quaternionf().rotationZYX(b.head.zRot, b.head.yRot, b.head.xRot).transform(new Vector3f(-5.6f - 1.6f * tap, -8.4f * b.head.yScale, -1.6f)).add(b.head.x, b.head.y, b.head.z);
                reach(b.rightArm, true, slim, cuff, k * (ease(t, 10, 22) - ease(t, 80, 94)));
            }
            case DRAW -> {
                Vector3f c = page(e, b.body);
                Quaternionf q = slant(e);
                float drawn = Mth.clamp((now - m.glyphAt - 14) / DRAWN, 0, 1);
                float[] at = m.tip(drawn);
                float follow = 1 - (float) Math.exp(-m.dt * 22);
                m.tipX += (at[0] - m.tipX) * follow;
                m.tipY += (at[1] - m.tipY) * follow;
                // a last look, then the pen goes up and the light comes
                float off = ease(now - m.glyphAt, DRAWN + 14, DRAWN + 24) + 1 - ease(now - m.glyphAt, 4, 14);
                m.free.add(new Free("quire", c, q, k));
                reach(b.leftArm, false, slim, q.transform(new Vector3f(4.4f, 0.8f, 0.6f)).add(c), k);
                Vector3f nib = q.transform(new Vector3f(-m.tipX * PAGE, 0, -m.tipY * PAGE)).add(c);
                pen(b, m, slim, k, nib.lerp(new Vector3f(-7, c.y - 1.5f, -8), off));
                look(b.head, new Vector3f(c).add(-m.tipX * 2, -off * 3, 0), 0.85f * k);
            }
            case BOARD -> {
                float drawn = Mth.clamp((now - m.glyphAt - 14) / DRAWN, 0, 1);
                float[] at = m.tip(drawn);
                float follow = 1 - (float) Math.exp(-m.dt * 22);
                m.tipX += (at[0] - m.tipX) * follow;
                m.tipY += (at[1] - m.tipY) * follow;
                Vec3 on = m.onBoard(m.tipX, m.tipY);
                Vector3f nib = local(e, partial, on);
                float off = ease(now - m.glyphAt, DRAWN + 14, DRAWN + 26) + 1 - ease(now - m.glyphAt, 2, 14);
                pen(b, m, slim, k, nib.lerp(new Vector3f(-7, 9, -7), off));
                look(b.head, local(e, partial, m.onBoard(m.tipX * 0.5f, m.tipY * 0.5f)), 0.9f * k);
            }
            case TEA -> tea(e, b, m, slim, k, partial, e.act() == DRINK ? t % SIP : SIP, now);
            case EYES -> {
                float peek = Mth.sin(now * 0.1f + e.getId()) > 0.93f ? 1 : 0;
                reach(b.rightArm, true, slim, new Vector3f(b.head.x - 1.7f - 1.5f * peek, b.head.y - 4.2f + 2 * peek, b.head.z - 6.6f), k);
                reach(b.leftArm, false, slim, new Vector3f(b.head.x + 1.7f, b.head.y - 4.2f, b.head.z - 6.6f), k);
                // counting under the breath
                b.head.xRot = Mth.lerp(k, b.head.xRot, 0.22f + 0.05f * Mth.sin(now * 0.5f));
                b.head.yRot *= 1 - k;
            }
            case BALL -> {
                float near = TownGame.near(e.gameIndex(), e.gameCount(), clock);
                Vector3f held = new Vector3f(0, 10.5f, -8.4f), ball = local(e, partial, ball(e, partial, clock));
                Vector3f to = held.lerp(ball, near > 0 ? 1 : 0.28f);
                // one with empty hands keeps them ready
                float wide = near > 0 ? 3.5f : 5;
                reach(b.rightArm, true, slim, new Vector3f(to).add(-wide, 0, 0), k * (near > 0 ? 1 : 0.8f));
                reach(b.leftArm, false, slim, new Vector3f(to).add(wide, 0, 0), k * (near > 0 ? 1 : 0.8f));
                look(b.head, ball, 0.9f * k);
            }
            case ROPE -> {
                Vector3f hand = local(e, partial, end(e, e.gameIndex(), clock));
                reach(b.rightArm, true, slim, hand, k);
                look(b.head, local(e, partial, e.gameAt().add(0, 0.7, 0)), 0.6f * k);
            }
            case CLAP -> {
                float c = Math.max(0, Mth.cos(clock * Mth.TWO_PI / TownGame.TURN));
                reach(b.rightArm, true, slim, new Vector3f(-1.5f - 3 * (1 - c), 5.6f, -6.8f), k);
                reach(b.leftArm, false, slim, new Vector3f(1.5f + 3 * (1 - c), 5.6f, -6.8f), k);
            }
            case RING -> {
                for (int side = 0; side < 2; side++) {
                    TownWitchEntity n = mate(e, side == 0 ? -1 : 1);
                    if (n != null) reach(side == 0 ? b.rightArm : b.leftArm, side == 0, slim, local(e, partial, joint(e, n, partial, 0.5 + 0.34 * TownGame.lift(clock))), k);
                }
            }
            default -> {}
        }
        if (e.act() == SHAKE || e.act() == PATTY) pair(e, b, m, slim, partial, t);
        // between two pages the notebook lies where it is
        if ((e.posture() == DESK || e.posture() == GROUND) && (m.grip != DRAW || k < 0.99f)) {
            m.free.removeIf(f -> f.part().equals("quire"));
            m.free.add(new Free("quire", page(e, b.body), slant(e), 1));
        }
        // hand in hand: both reach for the same place between them
        if (e.hand() instanceof TownWitchEntity up) m.handK = Math.min(1, m.handK + m.dt * 5);
        else m.handK = 0;
        if (e.hand() instanceof TownWitchEntity up) reach(b.rightArm, true, slim, local(e, partial, joint(e, up, partial, 0.8 + (m.act == TUG ? 0.08 * Mth.sin(t * 0.5f) : 0))), m.handK);
        TownWitchEntity kid = m.ledBy != null && m.ledBy.hand() == e && !m.ledBy.isRemoved() ? m.ledBy : null;
        if (kid != null) reach(b.leftArm, false, slim, local(e, partial, joint(kid, e, partial, 0.8 + (Motion.of(kid).act == TUG ? 0.08 * Mth.sin((kid.tickCount + partial - Motion.of(kid).since) * 0.5f) : 0))), Motion.of(kid).handK);
    }

    /** Two who do a thing with each other: the hands of both go to the same place between them. */
    private static void pair(TownWitchEntity e, TownWitchRenderer.Model b, Motion m, boolean slim, float partial, float t) {
        TownWitchEntity o = null;
        for (TownWitchEntity n : e.level().getEntitiesOfClass(TownWitchEntity.class, e.getBoundingBox().inflate(1.3, 0.6, 1.3)))
            if (n != e && n.act() == e.act() && (o == null || n.distanceToSqr(e) < o.distanceToSqr(e))) o = n;
        if (o == null) return;
        double high = 1.02 * Math.min(e.look().scale(), o.look().scale());
        if (e.act() == SHAKE) {
            // the hands lie in each other: each comes from its own side and a little past the middle
            float k = ease(t, 4, 12) - ease(t, 30, 38);
            Vector3f at = local(e, partial, joint(e, o, partial, high + 0.055 * Mth.sin(t * 0.75f) * (ease(t, 11, 14) - ease(t, 26, 32))));
            reach(b.rightArm, true, slim, at.add(-0.8f, 0, 0.7f), k);
            return;
        }
        // one's own hands together, then the right ones across; own, the left ones; own, and both
        float beat = (e.level().getGameTime() % 24000 + partial) * Motion.BEAT / Mth.PI, k = ease(t, 2, 10) - ease(t, 118, 128), f = beat - Mth.floor(beat);
        // there quickly, a moment palm on palm, and back
        float on = ease(Mth.sin(f * Mth.PI), 0.15f, 0.75f), half = slim ? 1.5f : 2;
        int n = Math.floorMod(Mth.floor(beat), 6);
        Vector3f mid = local(e, partial, joint(e, o, partial, high + 0.2)).add(0, 0, 1.9f);
        for (int side = -1; side <= 1; side += 2) {
            Vector3f home = new Vector3f(side * (half + 2.4f), 6.6f, -4.9f), to = switch (n) {
                case 1 -> side < 0 ? mid : home;
                case 3 -> side > 0 ? mid : home;
                case 5 -> new Vector3f(mid).add(side * 3.1f, 0, 0);
                default -> new Vector3f(side * half, 6.0f, -5.3f);
            };
            reach(side < 0 ? b.rightArm : b.leftArm, side < 0, slim, new Vector3f(home).lerp(to, on), k);
        }
    }

    /** How long it takes to blow on the tea and drink of it once. */
    static final float SIP = 84;

    /** How far the cup is on its way from before the chest to the lips. */
    static float lips(float t) { return ease(t, 27, 37) - ease(t, 53, 64); }

    /** The cup stays level before the chest and goes to the lips with its rim; both hands lie round it and go where it goes. */
    private static void tea(TownWitchEntity e, TownWitchRenderer.Model b, Motion m, boolean slim, float k, float partial, float t, float now) {
        float up = lips(t), blow = ease(t, 9, 14) - ease(t, 23, 28), gulp = Math.max(0, Mth.sin((t - 38) / 7.5f * Mth.PI)) * (t > 38 && t < 53 ? 1 : 0);
        Quaternionf turn = new Quaternionf().rotationX(b.head.xRot * up - (0.28f + 0.16f * ease(t, 38, 50) + 0.07f * gulp) * up);
        Vector3f lip = new Quaternionf().rotationZYX(b.head.zRot, b.head.yRot, b.head.xRot).transform(new Vector3f(0, -1.35f * b.head.yScale, -4.15f * b.head.zScale)).add(b.head.x, b.head.y, b.head.z);
        // the near side of the rim is what touches them
        Vector3f drunk = turn.transform(new Vector3f(0, 0, 1.7f)).negate().add(lip);
        Vector3f rim = new Vector3f(b.body.x, b.body.y + 5.6f - 1.5f * blow + 0.25f * Mth.sin(now * 0.05f), b.body.z - (e.look().child() ? 8.4f : 7.2f)).lerp(drunk, up);
        // out on the way, so that it does not cut through the collar
        rim.z -= 1.2f * 4 * up * (1 - up);
        rim.y += 5 * (1 - k);
        for (int side = -1; side <= 1; side += 2) {
            ModelPart arm = side < 0 ? b.rightArm : b.leftArm;
            Vector3f hand = turn.transform(new Vector3f(side * (slim ? 2.9f : 3.3f), 1.7f, 0.2f)).add(rim);
            reach(arm, side < 0, slim, hand, k);
        }
        // gone before the hands part
        float there = ease(k, 0.72f, 0.97f);
        if (there > 0.01f) m.free.add(new Free("mug", rim, turn, there));
        if (k > 0.9f && up < 0.1f && blow < 0.5f && e.tickCount != m.swept && e.tickCount % 16 == 0) {
            m.swept = e.tickCount;
            Vec3 w = world(e, partial, new Vector3f(rim).add(0, -0.5f, 0));
            e.level().addParticle(ParticleTypes.WHITE_SMOKE, w.x, w.y, w.z, 0, 0.005, 0);
        }
    }

    /** How long a glyph takes to draw, and how far from the middle of the page its rim is. */
    static final float DRAWN = 150, PAGE = 3.1f;

    /** The nib is on its place, the hand an arm's length off on the way up from it. */
    private static void pen(TownWitchRenderer.Model b, Motion m, boolean slim, float k, Vector3f nib) {
        Vector3f hand = reach(b.rightArm, true, slim, new Vector3f(nib).add(-2.2f, -3.6f, 2.6f), k);
        Vector3f up = new Vector3f(hand).sub(nib);
        // a hand further off than the pen is long takes the pen with it
        if (up.length() > 6.5f) nib = new Vector3f(hand).sub(new Vector3f(up).normalize(6.5f));
        m.free.add(new Free("nib", nib, new Quaternionf().rotationTo(new Vector3f(0, -1, 0), up.normalize()), k));
    }

    /** How long the oar is, in pixels of the model. */
    static final float OAR_LONG = 78;

    /** The oar turns on the rail beside and behind them: forward with the hands while the blade is down, back with it lifted out. */
    private static void oar(TownWitchEntity e, TownWitchRenderer.Model b, Motion m, boolean slim, float k, float partial) {
        float t = e.ferry().rowing(partial), a = t / com.fimkov.witchsatelier.entity.FerryEntity.STROKE * Mth.TWO_PI, px = 16 / e.look().scale();
        Vector3f rail = new Vector3f(-1.42f * px, 24 - 0.57f * px, 0.35f * px);
        Vector3f hand = new Vector3f(-2.6f, 3.8f - 2.2f * Mth.sin(a), -7.4f + b.body.z * 0.5f + 3.6f * Mth.cos(a));
        Vector3f dir = new Vector3f(rail).sub(hand).normalize();
        Vector3f held = reach(b.leftArm, false, slim, hand, k);
        reach(b.rightArm, true, slim, new Vector3f(held).add(new Vector3f(dir).mul(6.5f)), k);
        m.free.add(new Free("oar", new Vector3f(dir).mul(OAR_LONG - 3).add(hand), new Quaternionf().rotationTo(new Vector3f(0, -1, 0), new Vector3f(dir).negate()), k * OAR_LONG / 74));
        // drops run from the blade as it comes up
        if (Mth.sin(a) < 0 && e.tickCount != m.swept && e.tickCount % 3 == 0) {
            m.swept = e.tickCount;
            Vec3 w = world(e, partial, new Vector3f(dir).mul(OAR_LONG - 8).add(hand));
            e.level().addParticle(ParticleTypes.SPLASH, w.x, w.y, w.z, 0, 0, 0);
        }
        look(b.head, new Vector3f(0, 2, -60), 0.6f * k);
    }

    private static final float STROKE = 38;

    /** Twigs on the ground, a stroke across from the right to the left, then up a little and back; both hands on the stave. */
    private static void broom(TownWitchEntity e, TownWitchRenderer.Model b, Motion m, boolean slim, float k, float t, float partial) {
        Vector3f tip, top;
        float bend = 0;
        if (t >= 0) {
            float w = t % STROKE / STROKE, on = ease(w, 0.04f, 0.56f), back = ease(w, 0.6f, 1), u = -1 + 2 * (on - back);
            float lift = w > 0.6f ? 3.2f * Mth.sin((w - 0.6f) / 0.4f * Mth.PI) : 0;
            tip = new Vector3f(8.5f * u, 23.8f - lift, -13.5f + 2.6f * u * u);
            top = new Vector3f(2.2f - 1.8f * u, b.body.y + 5.5f, b.body.z - 8.4f);
            float speed = w < 0.56f ? Mth.sin(Mth.clamp((w - 0.04f) / 0.52f, 0, 1) * Mth.PI) : 0;
            bend = -0.5f * speed + (w > 0.56f && w < 0.75f ? 0.25f * Mth.sin((w - 0.56f) / 0.19f * Mth.PI) : 0);
            if (speed > 0.55f && e.tickCount != m.swept && k > 0.8f) {
                m.swept = e.tickCount;
                Vec3 at = world(e, partial, new Vector3f(tip).add(2.5f, -0.4f, 0)), to = world(e, partial, new Vector3f(tip).add(6, -1.5f, -1)).subtract(at);
                var under = e.level().getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z));
                if (!under.isAir()) e.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.03, at.z, to.x * 0.4, 0.02, to.z * 0.4);
                if (e.tickCount % 4 == 0) e.level().addParticle(ParticleTypes.WHITE_ASH, at.x, at.y + 0.1, at.z, to.x * 0.1, 0.02, to.z * 0.1);
            }
            look(b.head, new Vector3f(tip).mul(0.7f, 0.8f, 1), 0.7f * k);
        } else {
            // it stands at their side while they rest, one hand on it
            tip = new Vector3f(-8.5f, 23.8f, -5.5f);
            top = new Vector3f(-7, b.body.y + 6, b.body.z - 7);
        }
        // from one way of holding it to the other without a jump
        float slow = 1 - (float) Math.exp(-m.dt * (t >= 0 && m.eased > 0.98f ? 60 : 9));
        if (m.broomTip == null || k < 0.1f) { m.broomTip = new Vector3f(tip); m.broomTop = new Vector3f(top); m.eased = 0; }
        m.eased = t >= 0 ? Math.min(1, m.eased + m.dt * 2.5f) : 0;
        m.broomTip.lerp(tip, slow);
        m.broomTop.lerp(top, slow);
        tip = new Vector3f(m.broomTip);
        Vector3f hand = t >= 0 ? reach(b.leftArm, false, slim, m.broomTop, k) : reach(b.rightArm, true, slim, m.broomTop, k);
        if (t >= 0) reach(b.rightArm, true, slim, along(b.rightArm, tip, hand), k);
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, -1, 0), new Vector3f(hand).sub(tip).normalize());
        // the twigs lie flat on the ground: the thing hangs from the hand and gives way below
        m.free.add(new Free("besom", tip, q, k));
        Vector3f neck = q.transform(new Vector3f(0, -4 * k, 0)).add(tip);
        m.free.add(new Free("besomtip", neck, new Quaternionf().rotationZ(bend).mul(q), k));
    }

    // ------------------------------------------------------------------------------------------------ games

    static TownWitchEntity mate(TownWitchEntity e, int by) {
        int n = e.gameCount(), i = Math.floorMod(e.gameIndex() + by, n);
        for (TownWitchEntity o : e.level().getEntitiesOfClass(TownWitchEntity.class, e.getBoundingBox().inflate(7, 2, 7)))
            if (o != e && o.game() == e.game() && o.gameIndex() == i && o.gameAt().equals(e.gameAt())) return o;
        return null;
    }

    /** Between the two of them, at a height above the lower one's feet. */
    private static Vec3 joint(TownWitchEntity a, TownWitchEntity b, float partial, double high) {
        Vec3 p = a.getPosition(partial), q = b.getPosition(partial);
        double k = a.look().scale() / (a.look().scale() + b.look().scale());
        return new Vec3(Mth.lerp(k, p.x, q.x), Math.min(p.y, q.y) + high, Mth.lerp(k, p.z, q.z));
    }

    /** Where the ball is: in somebody's hands or on its way between two. */
    static Vec3 ball(TownWitchEntity e, float partial, float clock) {
        int n = e.gameCount();
        int k = (int) Math.floor(clock / TownGame.THROW);
        float t = clock - k * TownGame.THROW;
        TownWitchEntity from = mate(e, TownGame.holder(k, n) - e.gameIndex()), to = mate(e, TownGame.holder(k + 1, n) - e.gameIndex());
        if (TownGame.holder(k, n) == e.gameIndex()) from = e;
        if (TownGame.holder(k + 1, n) == e.gameIndex()) to = e;
        if (from == null) from = e;
        if (to == null) to = from;
        // caught, it gives a little; before it leaves, it goes down and up again
        float dip = 1.6f * Mth.sin(ease(t, 0, 7) * Mth.PI) + 2.6f * Mth.sin(ease(t, TownGame.LEAVE - 11, TownGame.LEAVE - 2) * Mth.PI);
        Vector3f lap = new Vector3f(0, 10 + dip, -8.4f - 0.15f * dip);
        Vec3 a = world(from, partial, lap);
        if (t < TownGame.LEAVE) return a;
        float f = (t - TownGame.LEAVE) / (TownGame.THROW - TownGame.LEAVE);
        Vec3 z = world(to, partial, new Vector3f(0, 10, -8.4f));
        double high = n == 1 ? 1.7 : 0.9;
        return a.lerp(z, f).add(0, high * 4 * f * (1 - f), 0);
    }

    /** How far round the hands go that turn the rope. */
    private static final float WHEEL = 0.24f;

    /** The hand of one who turns the rope goes round a little ahead of it. */
    static Vec3 end(TownWitchEntity e, int index, float clock) {
        float a = (clock / TownGame.TURN) * Mth.TWO_PI + 0.35f;
        double s = index == 0 ? -1 : 1;
        return e.gameAt().add(s * (TownGame.SPAN - 0.5), TownGame.GRASP - WHEEL * Math.cos(a), -WHEEL * Math.sin(a));
    }

    /** The rope in so many places from one hand to the other: it hangs out from the line between them as it goes round. */
    static List<Vec3> rope(TownWitchEntity e, float clock) {
        List<Vec3> out = new java.util.ArrayList<>();
        Vec3 a = end(e, 0, clock), b = end(e, 1, clock);
        float turn = clock / TownGame.TURN * Mth.TWO_PI;
        for (int i = 0; i <= 18; i++) {
            float s = i / 18f, w = 2 * s - 1, lag = turn - 0.28f * (1 - w * w),
                    // just over the grass below, well over the head above
                    r = Mth.lerp(0.5f + 0.5f * Mth.cos(lag), 0.92f, TownGame.GRASP - WHEEL - 0.03f) * (1 - w * w * w * w);
            out.add(a.lerp(b, s).add(0, -r * Mth.cos(lag), -r * Mth.sin(lag)));
        }
        return out;
    }

    static void mote(TownWitchEntity e, Vec3 at, int colour, double up) {
        e.level().addParticle(ColorParticleOption.create(ModParticles.MOTE.get(), 0xFF000000 | colour), at.x, at.y, at.z, 0, up, 0);
    }
}
