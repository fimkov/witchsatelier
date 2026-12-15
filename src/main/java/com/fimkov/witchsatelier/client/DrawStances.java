package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How a player sits or stands to draw on a held thing (paper, the palm quire, a book, the shoes, an artifact, gear), seen
 * from outside. Each time the drawing screen opens one way is picked, at random among those the place allows: in the
 * hands, crouched with the thing laid on the ground, on the belly, pressing it to a wall ahead, at a table, sitting on a
 * ledge or cross-legged with it on the lap, on one knee, hunched against the rain, or leaning back on a wall. Everyone
 * picks the same, from the same blocks and the same thing held.
 * <p>
 * Getting down and up again is played as a run of held poses, one after another, each reached on springs: the weight
 * shifts, a foot steps, the knees bend, a hand goes down, the hips sink; the thing is set down by the hand as it goes,
 * and picked up again before getting up, which pushes off from a hand or a knee. The feet stay where they were put while
 * the hips go down over them (the legs bend at the knee, {@link StanceLegs}). It is a pose only: moving gets up quickly,
 * and nothing holds anyone in place.
 */
public final class DrawStances {
    private DrawStances() {}

    public enum Stance {
        HANDS, CROUCH, BELLY, WALL, TABLE, SIT_EDGE, KNEEL, CROSS_LEGGED, HUNCH, LEAN_BACK;
    }

    /** Where the thing drawn on lies, by the stance. */
    private enum Place { NONE, GROUND, WALL, TABLE, LAP }

    /** For the harness: the stance every opening takes, or null to choose. */
    public static Stance force;

    record Body(float pitch, float drop, float fwd, float roll) {}

    /** Half the hips' width: each leg's way out from the middle, in blocks. */
    private static final float HW = 1.9f * StanceLegs.PX;

    // ---- the poses gone through ------------------------------------------------------------------------------------

    /** What a hand does in a pose: as it was (holding), at a point, drawing on the laid thing, or holding its corner. */
    private enum HM { HOLD, AT, DRAW, CORNER }

    /**
     * One held pose: the hips (how far down, the lean forward, the way forward, the lean to the pen side), where each foot
     * is and which way its knee goes (0 the pen side, 1 the other, in blocks along the way faced, to the pen side and up
     * from where the player stood), what each hand does, and whether the thing is laid down. Reached over {@code dur}.
     */
    private static final class Key {
        float dur = 0.3f, drop, pitch, fwd, roll, place, lift = 0.07f;
        final Vector3f[] foot = {new Vector3f(0, HW, 0), new Vector3f(0, -HW, 0)};
        final Vector3f[] knee = {new Vector3f(1, 0.15f, 0.3f), new Vector3f(1, -0.15f, 0.3f)};
        final HM[] mode = {HM.HOLD, HM.HOLD};
        final Vector3f[] hand = {new Vector3f(), new Vector3f()};

        Key next(float d) {
            Key k = new Key();
            k.dur = d;
            k.drop = drop; k.pitch = pitch; k.fwd = fwd; k.roll = roll; k.place = place; k.lift = lift;
            for (int i = 0; i < 2; i++) {
                k.foot[i].set(foot[i]);
                k.knee[i].set(knee[i]);
                k.mode[i] = mode[i];
                k.hand[i].set(hand[i]);
            }
            return k;
        }

        Key root(float drop, float pitch, float fwd, float roll) {
            this.drop = drop; this.pitch = pitch; this.fwd = fwd; this.roll = roll;
            return this;
        }

        Key foot(int i, float f, float r, float u) { foot[i].set(f, r, u); return this; }
        Key knee(int i, float f, float r, float u) { knee[i].set(f, r, u); return this; }
        Key hand(int i, HM m) { mode[i] = m; return this; }
        Key hand(int i, float f, float r, float u) { mode[i] = HM.AT; hand[i].set(f, r, u); return this; }
        Key place(float p) { place = p; return this; }
        Key lift(float l) { lift = l; return this; }
    }

    private static Key stand(float dur) {
        return new Key().next(dur);
    }

    /** The poses down into a stance and up out of it: {down, up}. Numbers checked against the model's reach offline. */
    private static Key[][] keys(St s) {
        Key k0, k1, k2, k3, k4, k5, u0, u1, u2, u3, u4;
        switch (s.stance) {
            case CROUCH -> {
                // the weight onto the pen foot, the other out a little; the knees bend and the hips sink back behind the
                // heels; leaning well over, the other hand sets the thing down ahead; settled
                k0 = stand(0.25f).root(0.03f, 0.04f, 0, 0.03f).foot(1, 0.02f, -0.17f, 0).lift(0.06f);
                k1 = k0.next(0.4f).root(0.30f, 0.45f, -0.10f, 0).knee(0, 1, 0.35f, 0.6f).knee(1, 1, -0.35f, 0.6f);
                k2 = k1.next(0.45f).root(0.43f, 0.85f, -0.18f, 0).hand(1, HM.CORNER).place(1);
                k3 = k2.next(0.3f).root(0.44f, 0.82f, -0.18f, 0).hand(0, HM.DRAW);
                // picked up, a push off the pen hand's knuckles, up, the feet together
                u0 = k3.next(0.35f).root(0.43f, 0.88f, -0.18f, 0).hand(0, HM.HOLD).place(0);
                u1 = u0.next(0.3f).root(0.38f, 0.7f, -0.12f, 0).hand(1, HM.HOLD).hand(0, 0.12f, 0.12f, 0.55f);
                u2 = u1.next(0.5f).root(0.04f, 0.1f, 0, 0).hand(0, HM.HOLD);
                u3 = u2.next(0.3f).root(0, 0, 0, 0).foot(1, 0, -HW, 0);
                return new Key[][]{{k0, k1, k2, k3}, {u0, u1, u2, u3}};
            }
            case KNEEL -> {
                // the pen-side foot steps back; that knee goes down to the ground as the foot rolls onto its toes; settled
                k0 = stand(0.4f).root(0.10f, 0.04f, -0.2f, 0).foot(0, -0.55f, HW, 0).lift(0.08f);
                k1 = k0.next(0.6f).root(0.30f, 0.06f, -0.30f, 0).foot(0, -0.55f, HW, 0.06f).knee(0, 1, 0, -1).knee(1, 1, -0.1f, 0.4f).lift(0);
                k2 = k1.next(0.4f).root(0.31f, 0.12f, -0.30f, 0);
                // a hand on the raised knee, a push off it, the back foot brought in
                u0 = k2.next(0.35f).root(0.29f, 0.3f, -0.27f, 0).hand(0, 0.08f, -0.06f, 0.40f);
                u1 = u0.next(0.5f).root(0.08f, 0.12f, -0.2f, 0).foot(0, -0.55f, HW, 0).knee(0, 1, 0.15f, 0.3f);
                u2 = u1.next(0.4f).root(0, 0, 0, 0).foot(0, 0, HW, 0).hand(0, HM.HOLD).lift(0.08f);
                return new Key[][]{{k0, k1, k2}, {u0, u1, u2}};
            }
            case CROSS_LEGGED -> {
                // down into a crouch; a hand goes down behind; back onto the bottom, leaning on it; the legs swung in and
                // crossed; the hand off and the back up straight, the thing on the lap
                k0 = stand(0.3f).root(0.30f, 0.4f, -0.12f, 0).knee(0, 1, 0.3f, 0.6f).knee(1, 1, -0.3f, 0.6f);
                k1 = k0.next(0.25f).root(0.42f, 0.15f, -0.2f, 0.15f).hand(0, -0.45f, 0.42f, 0.02f);
                k2 = k1.next(0.4f).root(0.58f, -0.45f, -0.30f, 0.35f).knee(0, 0.6f, 0.5f, 1).knee(1, 0.6f, -0.5f, 1);
                k3 = k2.next(0.35f).root(0.58f, -0.35f, -0.30f, 0.3f).foot(0, -0.02f, -0.16f, 0.06f).foot(1, 0, 0.17f, 0.08f)
                        .knee(0, 0.3f, 1, 0.35f).knee(1, 0.3f, -1, 0.35f).lift(0.06f);
                k4 = k3.next(0.25f).root(0.58f, 0.18f, -0.30f, 0).hand(0, HM.HOLD).hand(1, HM.CORNER).place(1);
                k5 = k4.next(0.2f).root(0.58f, 0.2f, -0.30f, 0).hand(0, HM.DRAW);
                // the hand down behind again, the legs uncrossed, a lean in over the feet, up
                u0 = k5.next(0.3f).root(0.58f, -0.4f, -0.30f, 0.35f).hand(0, -0.45f, 0.42f, 0.02f).hand(1, HM.HOLD).place(0);
                u1 = u0.next(0.35f).root(0.58f, -0.3f, -0.30f, 0.3f).foot(0, 0.08f, 0.15f, 0).foot(1, 0.08f, -0.15f, 0)
                        .knee(0, 0.6f, 0.5f, 1).knee(1, 0.6f, -0.5f, 1);
                u2 = u1.next(0.35f).root(0.48f, 0.75f, -0.1f, 0).hand(0, 0.15f, 0.25f, 0.02f).lift(0);
                u3 = u2.next(0.45f).root(0.05f, 0.15f, 0.04f, 0).hand(0, HM.HOLD).knee(0, 1, 0.15f, 0.3f).knee(1, 1, -0.15f, 0.3f);
                u4 = u3.next(0.25f).root(0, 0, 0, 0).foot(0, 0, HW, 0).foot(1, 0, -HW, 0).lift(0.06f);
                return new Key[][]{{k0, k1, k2, k3, k4, k5}, {u0, u1, u2, u3, u4}};
            }
            case BELLY -> {
                // onto both knees, one foot and then the other; both hands down; the chest lowered as the legs stretch
                // back; up on the elbows, the thing laid ahead; the lower legs up
                k0 = stand(0.3f).root(0.08f, 0.05f, -0.05f, 0).foot(0, -0.40f, HW, 0).lift(0.08f);
                k1 = k0.next(0.4f).root(0.30f, 0.08f, -0.12f, 0).foot(1, -0.40f, -HW, 0.06f).foot(0, -0.40f, HW, 0.06f)
                        .knee(0, 1, 0, -0.6f).knee(1, 1, 0, -0.6f).lift(0.04f);
                k2 = k1.next(0.35f).root(0.34f, 1.0f, -0.12f, 0).hand(0, 0.42f, 0.28f, 0.02f).hand(1, 0.42f, -0.28f, 0.02f);
                k3 = k2.next(0.45f).root(0.50f, 1.38f, -0.30f, 0).hand(0, 0.62f, 0.28f, 0.02f).hand(1, 0.62f, -0.28f, 0.02f)
                        .foot(0, -0.95f, HW, 0.12f).foot(1, -0.95f, -HW, 0.12f).knee(0, 0, 0, -1).knee(1, 0, 0, -1).lift(0);
                k4 = k3.next(0.3f).root(0.50f, 1.22f, -0.30f, 0).hand(1, HM.CORNER).place(1);
                k5 = k4.next(0.25f).root(0.50f, 1.25f, -0.30f, 0).hand(0, HM.DRAW).foot(0, -0.85f, HW, 0.35f).foot(1, -0.9f, -HW, 0.3f);
                // picked up, the legs down, pushed up onto the knees, a foot up and then the other
                u0 = k5.next(0.3f).hand(0, 0.62f, 0.28f, 0.02f).place(0).foot(0, -0.95f, HW, 0.12f).foot(1, -0.95f, -HW, 0.12f);
                u1 = u0.next(0.4f).root(0.34f, 1.0f, -0.12f, 0).hand(1, 0.42f, -0.28f, 0.02f).hand(0, 0.42f, 0.28f, 0.02f)
                        .foot(0, -0.40f, HW, 0.06f).foot(1, -0.40f, -HW, 0.06f).knee(0, 1, 0, -0.6f).knee(1, 1, 0, -0.6f);
                u2 = u1.next(0.35f).root(0.30f, 0.1f, -0.12f, 0).hand(0, HM.HOLD).hand(1, HM.HOLD);
                u3 = u2.next(0.4f).root(0.12f, 0.08f, -0.05f, 0).foot(1, 0, -HW, 0).knee(1, 1, -0.15f, 0.3f).lift(0.08f);
                u4 = u3.next(0.35f).root(0, 0, 0, 0).foot(0, 0, HW, 0).knee(0, 1, 0.15f, 0.3f);
                return new Key[][]{{k0, k1, k2, k3, k4, k5}, {u0, u1, u2, u3, u4}};
            }
            case SIT_EDGE -> {
                float a = s.ahead;
                // a hand to the edge, down over the feet, then forward onto the bottom with the legs over; settled
                k0 = stand(0.3f).root(0.12f, 0.35f, 0.02f, 0.1f).hand(0, a - 0.05f, 0.38f, 0.02f).knee(0, 1, 0.2f, 0.5f).knee(1, 1, -0.2f, 0.5f);
                k1 = k0.next(0.4f).root(0.36f, 0.45f, 0, 0.22f);
                k2 = k1.next(0.45f).root(0.60f, 0.05f, a - 0.12f, 0.05f).foot(0, a + 0.22f, 0.13f, -0.32f).foot(1, a + 0.24f, -0.13f, -0.32f)
                        .knee(0, 1, 0.1f, 0.6f).knee(1, 1, -0.1f, 0.6f).lift(0.08f);
                k3 = k2.next(0.3f).root(0.61f, 0.12f, a - 0.12f, 0).hand(0, HM.DRAW).hand(1, HM.CORNER).place(1);
                // the hand to the edge again, back over the feet, pushed up
                u0 = k3.next(0.3f).root(0.60f, 0.25f, a - 0.12f, 0.12f).hand(0, a - 0.05f, 0.38f, 0.02f).hand(1, HM.HOLD).place(0);
                u1 = u0.next(0.45f).root(0.36f, 0.5f, 0, 0.15f).foot(0, 0.02f, 0.12f, 0).foot(1, 0.02f, -0.12f, 0).lift(0.1f);
                u2 = u1.next(0.45f).root(0.08f, 0.15f, 0.02f, 0).hand(0, HM.HOLD).knee(0, 1, 0.15f, 0.3f).knee(1, 1, -0.15f, 0.3f);
                u3 = u2.next(0.25f).root(0, 0, 0, 0).foot(0, 0, HW, 0).foot(1, 0, -HW, 0).lift(0.04f);
                return new Key[][]{{k0, k1, k2, k3}, {u0, u1, u2, u3}};
            }
            case TABLE -> {
                // a step up to it, foot by foot (none when already there), a lean in, the thing laid on the top
                float t = Math.max(0, s.ahead - 0.3f);
                k0 = stand(0.35f).root(0.02f, 0.04f, t * 0.5f, 0).foot(0, t, HW, 0).lift(0.08f);
                k1 = k0.next(0.3f).root(0, 0.06f, t, 0).foot(1, t, -HW, 0);
                k2 = k1.next(0.4f).root(0.03f, 0.3f, t, 0).hand(1, HM.CORNER).place(1);
                k3 = k2.next(0.25f).root(0.03f, 0.32f, t, 0).hand(0, HM.DRAW);
                u0 = k3.next(0.3f).root(0.03f, 0.3f, t, 0).hand(0, HM.HOLD).place(0);
                u1 = u0.next(0.35f).root(0, 0.04f, t, 0).hand(1, HM.HOLD);
                u2 = u1.next(0.35f).root(0, 0.02f, t * 0.5f, 0).foot(0, 0, HW, 0);
                u3 = u2.next(0.3f).root(0, 0, 0, 0).foot(1, 0, -HW, 0);
                return new Key[][]{{k0, k1, k2, k3}, {u0, u1, u2, u3}};
            }
            case WALL -> {
                // the weight onto a foot forward, the thing pressed to the wall at the shoulder
                k0 = stand(0.35f).root(0.02f, 0.05f, 0.05f, 0).foot(1, 0.12f, -HW, 0).lift(0.06f);
                k1 = k0.next(0.45f).root(0.03f, 0.1f, 0.1f, 0).hand(1, HM.CORNER).place(1);
                k2 = k1.next(0.25f).hand(0, HM.DRAW);
                u0 = k2.next(0.3f).root(0.02f, 0.08f, 0.08f, 0).hand(0, HM.HOLD).place(0);
                u1 = u0.next(0.35f).root(0, 0, 0, 0).hand(1, HM.HOLD).foot(1, 0, -HW, 0);
                return new Key[][]{{k0, k1, k2}, {u0, u1}};
            }
            case LEAN_BACK -> {
                // the feet out ahead a little, one and then the other, the hips forward and the shoulders to the wall
                k0 = stand(0.35f).root(0.02f, 0, 0.06f, 0).foot(1, 0.16f, -HW, 0).lift(0.06f);
                k1 = k0.next(0.35f).root(0.02f, 0, 0.12f, 0).foot(0, 0.18f, HW, 0);
                k2 = k1.next(0.45f).root(0.04f, -0.16f, 0.16f, 0);
                u0 = k2.next(0.4f).root(0.02f, 0.05f, 0.12f, 0);
                u1 = u0.next(0.35f).root(0, 0, 0.06f, 0).foot(0, 0, HW, 0);
                u2 = u1.next(0.3f).root(0, 0, 0, 0).foot(1, 0, -HW, 0);
                return new Key[][]{{k0, k1, k2}, {u0, u1, u2}};
            }
            case HUNCH -> {
                k0 = stand(0.35f).root(0.03f, 0.15f, 0, 0.03f).foot(1, 0.05f, -0.15f, 0).lift(0.05f);
                k1 = k0.next(0.5f).root(0.07f, 0.42f, 0, 0);
                u0 = k1.next(0.4f).root(0.02f, 0.1f, 0, 0);
                u1 = u0.next(0.3f).root(0, 0, 0, 0).foot(1, 0, -HW, 0);
                return new Key[][]{{k0, k1}, {u0, u1}};
            }
            default -> {
                return new Key[][]{{stand(0.3f)}, {stand(0.3f)}};
            }
        }
    }

    // ---- per player ------------------------------------------------------------------------------------------------

    private static final class St {
        Stance stance = Stance.HANDS;
        Place place = Place.NONE;
        boolean active, book, rising, quick;
        /** Where the player stood at the opening (feet), and the way the body faced, in degrees. */
        Vec3 at;
        float yaw;
        /** Distances read from the blocks at the opening: to a ledge, a table or a wall ahead; a table's top. */
        float ahead = 0.6f, top = 1;
        ItemStack item = ItemStack.EMPTY, pen = ItemStack.EMPTY;
        HumanoidArm penArm = HumanoidArm.RIGHT;
        boolean stroking;
        long last;
        float dt, age;

        Key[] down, up, seq;
        int idx;
        float t;
        final PenMotion.Spring drop = new PenMotion.Spring(0), pitch = new PenMotion.Spring(0), fwd = new PenMotion.Spring(0),
                roll = new PenMotion.Spring(0), lift = new PenMotion.Spring(1);
        /** Each foot: where it is now, where its step began and ends, how far through it is (local, see {@link Key}). */
        final Vector3f[] foot = {new Vector3f(0, HW, 0), new Vector3f(0, -HW, 0)};
        final Vector3f[] from = {new Vector3f(), new Vector3f()}, to = {new Vector3f(0, HW, 0), new Vector3f(0, -HW, 0)};
        final float[] stepT = {1, 1}, stepDur = {1, 1}, stepLift = {0, 0};
        final PenMotion.VSpring[] knee = {new PenMotion.VSpring(), new PenMotion.VSpring()};
        final Vector3f[] kneeNow = {new Vector3f(1, 0, 0.3f), new Vector3f(1, 0, 0.3f)};
        final PenMotion.Spring[] handW = {new PenMotion.Spring(0), new PenMotion.Spring(0)};
        final PenMotion.VSpring[] handP = {new PenMotion.VSpring(), new PenMotion.VSpring()};
        final Vector3f[] handNow = {new Vector3f(), new Vector3f()};
        float placeNow, placeFrom, placeTo;
        float pitchNow, dropNow, fwdNow, rollNow;
        StanceLegs.Leg legR, legL;
        Vector3f[] penAt;

        Key key() {
            return seq[idx];
        }

        /** The pen side, across, in the world. */
        Vector3f side() {
            float y = yaw * Mth.DEG_TO_RAD, k = penArm == HumanoidArm.RIGHT ? 1 : -1;
            return new Vector3f(-Mth.cos(y) * k, 0, -Mth.sin(y) * k);
        }

        Vector3f ahead() {
            float y = yaw * Mth.DEG_TO_RAD;
            return new Vector3f(-Mth.sin(y), 0, Mth.cos(y));
        }

        /** A point given in the stance's own frame, in the world. */
        Vector3f world(Vector3f l) {
            return new Vector3f((float) at.x, (float) at.y, (float) at.z).add(ahead().mul(l.x)).add(side().mul(l.y)).add(0, l.z, 0);
        }

        Vector3f worldDir(Vector3f l) {
            return ahead().mul(l.x).add(side().mul(l.y)).add(0, l.z, 0);
        }
    }

    private static final Map<Integer, St> STATES = new HashMap<>();

    static void clear() {
        STATES.clear();
    }

    /** What the player draws on, with the drawing hand's pen, or false when no drawing screen is open for it. */
    private static boolean drawingNow(Player p, St s) {
        PenPoses.Drawing d = PenPoses.of(p);
        if (d != null) {
            s.book = false;
            s.item = p.getItemInHand(d.pageHand());
            s.pen = d.pen();
            s.penArm = d.pageHand() == InteractionHand.OFF_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
            s.stroking = d.stroking();
            return true;
        }
        if (BookAnim.of(p) != null) {
            s.book = true;
            return true;
        }
        return false;
    }

    /** The way the body faces while in a stance (degrees), kept from the opening, or null. */
    static Float yaw(LivingEntity e) {
        St s = STATES.get(e.getId());
        return s == null || s.stance == Stance.HANDS ? null : s.yaw;
    }

    /** Steps a player's stance for this frame: the body's bend to draw it with, or null when there is none. */
    static Body update(Player p, float pt) {
        St s = STATES.get(p.getId());
        St probe = s != null ? s : new St();
        boolean on = drawingNow(p, probe);
        if (s == null) {
            if (!on) return null;
            s = probe;
            STATES.put(p.getId(), s);
        }
        long now = System.nanoTime();
        s.dt = s.last == 0 ? 0.016f : Math.min(0.1f, (now - s.last) / 1e9f);
        s.last = now;
        s.age = p.tickCount + pt;
        if (on && !s.active && (s.seq == null || s.rising && !s.quick)) open(p, s, pt);
        if (!on && s.active) {
            s.active = false;
            getUp(s, false);
        }
        if (s.stance == Stance.HANDS) {
            if (!on) STATES.remove(p.getId());
            return null;
        }
        Vec3 pos = p.getPosition(pt);
        if (!s.quick) {
            double moved = Math.hypot(pos.x - s.at.x, pos.z - s.at.z);
            // moving gets up, quickly: the pose never holds anyone in place
            if (moved > 0.2 || Math.abs(pos.y - s.at.y) > 0.4 || (!p.onGround() && s.stance != Stance.SIT_EDGE)) {
                s.active = s.active && on;
                getUp(s, true);
            }
        }
        // getting up quickly, the stance comes along with the player
        if (s.quick) s.at = pos;
        if (!advance(s)) {
            STATES.remove(p.getId());
            return null;
        }
        step(s);
        // the lean to the pen side, as a lean to the right or the left
        return new Body(s.pitchNow, s.dropNow, s.fwdNow, s.penArm == HumanoidArm.RIGHT ? s.rollNow : -s.rollNow);
    }

    /** A fresh opening: the stance picked from the place, and the poses down into it begun. */
    private static void open(Player p, St s, float pt) {
        boolean again = s.seq != null;
        s.active = true;
        s.rising = false;
        s.quick = false;
        if (!again) {
            s.at = p.getPosition(pt);
            s.yaw = p.yBodyRot;
            // the place is read even when the harness forces the stance: the distances to a wall, a table or a ledge
            Stance chosen = choose(p, s);
            s.stance = force != null ? force : chosen;
            s.place = placeOf(s);
            Key[][] k = keys(s);
            s.down = k[0];
            s.up = k[1];
        }
        // opened again while getting up: back down from wherever the body is
        s.seq = s.down;
        s.idx = 0;
        s.t = 0;
        enter(s);
    }

    private static void getUp(St s, boolean quick) {
        if (s.rising && (s.quick || !quick)) return;
        s.rising = true;
        s.quick = quick;
        s.seq = quick ? new Key[]{stand(0.3f)} : s.up;
        s.idx = 0;
        s.t = 0;
        enter(s);
    }

    /** Moves on through the poses; false once up and settled. */
    private static boolean advance(St s) {
        s.t += s.dt;
        while (s.t >= s.key().dur && s.idx < s.seq.length - 1) {
            s.t -= s.key().dur;
            s.idx++;
            enter(s);
        }
        return !(s.rising && s.idx == s.seq.length - 1 && s.t >= s.key().dur + (s.quick ? 0.1f : 0.3f));
    }

    /** A new pose begins: the feet that move set off on their steps, and the laying down or picking up begins. */
    private static void enter(St s) {
        Key k = s.key();
        for (int i = 0; i < 2; i++) {
            if (k.foot[i].distance(s.to[i]) > 0.003f) {
                s.from[i].set(s.foot[i]);
                s.to[i].set(k.foot[i]);
                s.stepT[i] = 0;
                s.stepDur[i] = Math.max(0.12f, k.dur * 0.85f);
                s.stepLift[i] = k.lift;
            }
        }
        s.placeFrom = s.placeNow;
        s.placeTo = s.place == Place.NONE ? 0 : k.place;
    }

    private static HM mode(St s, int i) {
        HM m = s.key().mode[i];
        if ((m == HM.DRAW || m == HM.CORNER) && (s.place == Place.NONE || s.book)) return HM.HOLD;
        if (m == HM.DRAW && s.pen.isEmpty()) return HM.HOLD;
        return m;
    }

    /** Steps the springs towards the pose: the hips, the feet along their steps, the knees' ways, the hands. */
    private static void step(St s) {
        Key k = s.key();
        float speed = s.quick ? 2.2f : 1;
        float freq = Mth.clamp(0.55f / k.dur, 0.8f, 3.5f) * speed, zeta = 0.78f;
        boolean held = !s.rising && s.idx == s.seq.length - 1;
        // breathing, and a slow shift of weight every few seconds, once settled; never quick
        float breathe = held ? Mth.sin(s.age * 0.08f) * 0.012f : 0;
        float shift = held ? Mth.sin(s.age * 0.021f) * 0.6f + Mth.sin(s.age * 0.013f + 2) * 0.4f : 0;
        s.pitchNow = s.pitch.step(k.pitch + breathe * 0.8f + shift * 0.02f, s.dt, freq, zeta);
        s.dropNow = s.drop.step(k.drop - breathe * 0.3f, s.dt, freq, zeta);
        s.fwdNow = s.fwd.step(k.fwd, s.dt, freq, zeta);
        s.rollNow = s.roll.step(k.roll + shift * 0.012f, s.dt, freq, zeta);
        for (int i = 0; i < 2; i++) {
            if (s.stepT[i] < s.stepDur[i]) s.stepT[i] += s.dt * speed;
            float u = Mth.clamp(s.stepT[i] / s.stepDur[i], 0, 1), e = u * u * (3 - 2 * u);
            s.foot[i].set(s.from[i]).lerp(s.to[i], e).add(0, 0, Mth.sin(u * Mth.PI) * s.stepLift[i]);
            s.kneeNow[i] = s.knee[i].step(k.knee[i], s.dt, 2.2f * speed, 0.9f);
            HM m = mode(s, i);
            s.handW[i].step(m == HM.HOLD ? 0 : 1, s.dt, Mth.clamp(0.7f / k.dur, 1.2f, 4f) * speed, 0.8f);
            Vector3f want = switch (m) {
                case AT -> s.world(k.hand[i]);
                case DRAW -> nibOn(s, placed(s));
                case CORNER -> corner(s, placed(s));
                default -> s.handNow[i];
            };
            if (s.handW[i].x < 0.01f && m != HM.HOLD) s.handP[i].set = false;
            s.handNow[i] = s.handP[i].step(want, s.dt, 2.6f * speed, 0.85f);
        }
        // the thing goes down (or comes up) in the hand's last stretch of the pose, once the hand is there
        float u = Mth.clamp((s.t / k.dur - 0.35f) / 0.65f, 0, 1);
        if (s.quick) u = Mth.clamp(s.t / k.dur * 2, 0, 1);
        s.placeNow = Mth.lerp(u * u * (3 - 2 * u), s.placeFrom, s.placeTo);
        s.lift.step(s.stroking ? 0 : 1, s.dt, 4f, 0.6f);
    }

    private static Place placeOf(St s) {
        if (s.book) return Place.NONE;
        return switch (s.stance) {
            case CROUCH, BELLY -> Place.GROUND;
            case WALL -> Place.WALL;
            case TABLE -> Place.TABLE;
            case SIT_EDGE, CROSS_LEGGED -> Place.LAP;
            default -> Place.NONE;
        };
    }

    // ---- the choice ------------------------------------------------------------------------------------------------

    private static boolean big(ItemStack item) {
        if (item.getItem() instanceof ArmorItem || item.getItem() instanceof BlockItem) return true;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem());
        return id.getPath().contains("barrel");
    }

    /** Nothing to bump into there, and nothing that hurts. */
    private static boolean free(Level l, BlockPos pos) {
        BlockState st = l.getBlockState(pos);
        return st.getCollisionShape(l, pos).isEmpty() && st.getFluidState().isEmpty() && !(st.getBlock() instanceof BaseFireBlock)
                && !st.is(Blocks.SWEET_BERRY_BUSH) && !st.is(Blocks.WITHER_ROSE) && !st.is(Blocks.POWDER_SNOW) && !st.is(Blocks.COBWEB);
    }

    /** A full face to lie on or lean on, and not a hot one. */
    private static boolean solid(Level l, BlockPos pos, Direction face) {
        BlockState st = l.getBlockState(pos);
        return st.isFaceSturdy(l, pos, face) && !(st.getBlock() instanceof MagmaBlock) && !st.is(Blocks.CAMPFIRE) && !st.is(Blocks.SOUL_CAMPFIRE);
    }

    private static boolean hazardNear(Level l, BlockPos c) {
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-1, -1, -1), c.offset(1, 1, 1))) {
            BlockState st = l.getBlockState(q);
            if (st.getFluidState().is(FluidTags.LAVA) || st.getBlock() instanceof BaseFireBlock || st.getBlock() instanceof MagmaBlock) return true;
        }
        return false;
    }

    private static boolean table(Block b) {
        return b instanceof CraftingTableBlock || b instanceof LecternBlock || b instanceof EnchantingTableBlock
                || b == Blocks.BARREL || b instanceof com.fimkov.witchsatelier.block.DrawingSheetBlock;
    }

    /** Distance from the player to the near side of the block ahead, along where it faces. */
    private static float toFace(Player p, BlockPos ahead, Direction facing) {
        double edge = facing.getAxis() == Direction.Axis.X
                ? (facing.getStepX() > 0 ? ahead.getX() : ahead.getX() + 1) : (facing.getStepZ() > 0 ? ahead.getZ() : ahead.getZ() + 1);
        double from = facing.getAxis() == Direction.Axis.X ? p.getX() : p.getZ();
        return (float) Math.abs(edge - from);
    }

    private static Stance choose(Player p, St s) {
        Level l = p.level();
        if (SpellFxClient.soaring(p) || p.isFallFlying() || p.getAbilities().flying || !p.onGround() || p.isPassenger()) return Stance.HANDS;
        // on the move: drawing in the hands, until it is opened again standing still
        if (p.getDeltaMovement().horizontalDistanceSqr() > 1e-4) return Stance.HANDS;
        // no one draws with their eyes under water, by canon: there is no pose for it (the screen does not open)
        if (p.isInWater()) return Stance.HANDS;
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        Direction facing = Direction.fromYRot(p.yBodyRot);
        BlockPos front = feet.relative(facing), back = feet.relative(facing.getOpposite());
        // in the rain: hunched over the page to shield it
        boolean wet = p.level().isRainingAt(BlockPos.containing(p.getEyePosition()));
        boolean bigItem = !s.book && big(s.item);
        boolean hazard = hazardNear(l, feet) || hazardNear(l, front);
        boolean headroom = free(l, feet.above(1));
        List<Stance> pool = new ArrayList<>();
        List<Integer> weight = new ArrayList<>();
        java.util.function.BiConsumer<Stance, Integer> add = (st, wt) -> { pool.add(st); weight.add(wt); };
        add.accept(Stance.HANDS, 2);
        if (wet) add.accept(Stance.HUNCH, 6);
        if (!headroom) return pick(p, s, pool, weight);
        float dAhead = toFace(p, front, facing);
        boolean floor = solid(l, feet.below(), Direction.UP);
        float tableAt = -1, wallAt = -1, ledgeAt = -1;
        // a table ahead: the thing laid on its top
        BlockState fs = l.getBlockState(front);
        if (!s.book && table(fs.getBlock()) && free(l, front.above()) && dAhead < 1.0f) {
            tableAt = dAhead;
            s.top = (float) (front.getY() + fs.getShape(l, front).max(Direction.Axis.Y) - p.getY());
            add.accept(Stance.TABLE, 8);
        }
        // a wall ahead at the chest: the thing pressed to it
        if (!s.book && !bigItem && solid(l, front.above(), facing.getOpposite()) && dAhead < 0.9f) {
            wallAt = dAhead;
            add.accept(Stance.WALL, 4);
        }
        // a wall behind to lean on
        if (solid(l, back.above(), facing) && toFace(p, back, facing.getOpposite()) < 0.75f) add.accept(Stance.LEAN_BACK, 3);
        // a ledge ahead: sit on it, legs over the drop
        if (floor && free(l, front) && free(l, front.above()) && free(l, front.below()) && !hazard && dAhead < 0.75f) {
            ledgeAt = dAhead;
            add.accept(Stance.SIT_EDGE, 4);
        }
        if (floor && !hazard) {
            add.accept(Stance.KNEEL, 2);
            if (free(l, front) || !solid(l, front, facing.getOpposite())) add.accept(Stance.CROSS_LEGGED, 2);
            boolean roomAhead = free(l, front) && solid(l, front.below(), Direction.UP);
            if (!s.book && roomAhead) add.accept(Stance.CROUCH, 3);
            BlockPos front2 = front.relative(facing);
            if (!s.book && !bigItem && roomAhead && free(l, front2) && solid(l, front2.below(), Direction.UP)
                    && free(l, back) && !hazardNear(l, front2) && !wet) add.accept(Stance.BELLY, 3);
        }
        Stance st = pick(p, s, pool, weight);
        Stance as = force != null ? force : st;
        s.ahead = as == Stance.TABLE && tableAt >= 0 ? tableAt : as == Stance.WALL && wallAt >= 0 ? wallAt
                : as == Stance.SIT_EDGE && ledgeAt >= 0 ? ledgeAt : Math.max(0, dAhead);
        return st;
    }

    /**
     * The same pick on every client, with no clock in it: who, where, which way, and the thing drawn on as it is now (it
     * changes with every stroke, so the next opening after drawing may well pick again).
     */
    private static Stance pick(Player p, St s, List<Stance> pool, List<Integer> weight) {
        long seed = p.getUUID().getLeastSignificantBits() * 31L + p.blockPosition().asLong() * 17L
                + Direction.fromYRot(p.yBodyRot).ordinal() * 7L + (s.book ? 0 : ItemStack.hashItemAndComponents(s.item)) * 13L;
        RandomSource r = RandomSource.create(seed);
        int sum = 0;
        for (int w : weight) sum += w;
        int k = r.nextInt(Math.max(1, sum));
        for (int i = 0; i < pool.size(); i++) {
            k -= weight.get(i);
            if (k < 0) return pool.get(i);
        }
        return Stance.HANDS;
    }

    // ---- the pose --------------------------------------------------------------------------------------------------

    /** Whether the stance has the legs: then the model's own are hidden and the bent ones drawn instead. */
    static boolean ownsLegs(LivingEntity e) {
        St s = STATES.get(e.getId());
        return s != null && s.stance != Stance.HANDS && s.seq != null;
    }

    private static HumanoidArm pageArm(St s) {
        return s.penArm.getOpposite();
    }

    /** Whether the arm's item is drawn here rather than by the item layer: the thing to be laid down, and the pen over it. */
    static boolean hidesItem(LivingEntity e, HumanoidArm arm) {
        St s = STATES.get(e.getId());
        if (s == null || s.stance == Stance.HANDS || s.place == Place.NONE || s.book) return false;
        return arm == pageArm(s) ? !s.item.isEmpty() : !s.pen.isEmpty();
    }

    /** The point on the laid thing, its normal, and its across and up ways, in the world. */
    private static Vector3f[] placed(St s) {
        Vector3f f = s.ahead(), side = s.side();
        Vector3f up, n, c;
        Key last = s.down[s.down.length - 1];
        switch (s.place) {
            case GROUND -> {
                c = s.world(new Vector3f(s.stance == Stance.BELLY ? 0.70f : 0.40f, 0, 0.015f));
                n = new Vector3f(0, 1, 0);
                up = new Vector3f(f);
            }
            case TABLE -> {
                c = s.world(new Vector3f(s.ahead + 0.3f, 0, s.top + 0.015f));
                n = new Vector3f(0, 1, 0);
                up = new Vector3f(f);
            }
            case WALL -> {
                // to the pen side, at the shoulder: where the arm reaches it and nothing worn hangs over it
                c = s.world(new Vector3f(s.ahead - 0.03f, 0.2f, 1.3f));
                n = new Vector3f(f).negate();
                up = new Vector3f(0, 1, 0);
            }
            default -> {
                // on the lap, tipped up towards the face
                c = s.world(new Vector3f(last.fwd + 0.32f, 0, 0.27f));
                float tip = 0.95f;
                n = new Vector3f(f).mul(-Mth.sin(tip)).add(0, Mth.cos(tip), 0);
                up = new Vector3f(f).mul(Mth.cos(tip)).add(0, Mth.sin(tip), 0);
            }
        }
        // across from the reader's left to right
        Vector3f across = new Vector3f(side).mul(s.penArm == HumanoidArm.RIGHT ? 1 : -1);
        return new Vector3f[]{c, n, across, up};
    }

    /** Where the nib is on the laid thing: wandering over it slowly while a stroke goes down, lifted between. */
    private static Vector3f nibOn(St s, Vector3f[] pl) {
        float t = s.age;
        float a = 0.07f * Mth.sin(t * 0.045f) + 0.03f * Mth.sin(t * 0.11f + 1);
        float b = 0.05f * Mth.sin(t * 0.032f + 2) + 0.02f * Mth.sin(t * 0.09f);
        return new Vector3f(pl[0]).add(new Vector3f(pl[2]).mul(a)).add(new Vector3f(pl[3]).mul(b))
                .add(new Vector3f(pl[1]).mul(0.012f + Mth.clamp(s.lift.x, 0, 1.2f) * 0.06f));
    }

    /** The near corner of the laid thing on the page hand's side, where that hand holds it down. */
    private static Vector3f corner(St s, Vector3f[] pl) {
        Vector3f toPage = new Vector3f(s.side()).negate();
        return new Vector3f(pl[0]).add(toPage.mul(0.17f)).add(new Vector3f(pl[3]).mul(-0.12f)).add(new Vector3f(pl[1]).mul(0.03f));
    }

    static void pose(LivingEntity e, PlayerModel<?> m, float age, float[] frame) {
        St s = STATES.get(e.getId());
        if (s == null || s.stance == Stance.HANDS || frame == null || s.seq == null) return;
        Matrix4f model = PenMotion.frameModel(frame);
        Matrix4f inv = new Matrix4f(model).invert();
        Vec3 o = e.getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        Vector3f origin = new Vector3f((float) o.x, (float) o.y, (float) o.z);
        // the legs, from the hips to where the feet are put
        boolean penRight = s.penArm == HumanoidArm.RIGHT;
        StanceLegs.Leg[] legs = new StanceLegs.Leg[2];
        for (int i = 0; i < 2; i++) {
            Vector3f footM = inv.transformPosition(s.world(s.foot[i]).sub(origin));
            Vector3f kneeM = inv.transformDirection(s.worldDir(s.kneeNow[i]));
            boolean right = (i == 0) == penRight;
            legs[i] = StanceLegs.solve(right ? StanceLegs.HIP_R : StanceLegs.HIP_L, footM, kneeM);
        }
        s.legR = penRight ? legs[0] : legs[1];
        s.legL = penRight ? legs[1] : legs[0];
        StanceLegs.hide(m, s.legR, s.legL);
        // the hands: each to its point, the pen on the laid thing, the other on its corner
        s.penAt = null;
        float groundY = (float) s.at.y;
        for (int i = 0; i < 2; i++) {
            float w = Mth.clamp(s.handW[i].x, 0, 1);
            if (w < 0.002f) continue;
            HumanoidArm arm = i == 0 ? s.penArm : s.penArm.getOpposite();
            Vector3f sh = PenMotion.shoulder(model, arm).add(origin);
            Vector3f target = new Vector3f(s.handNow[i]);
            HM mode = mode(s, i);
            if (mode == HM.DRAW) {
                Vector3f[] pl = placed(s);
                Vector3f nib = nibOn(s, pl);
                Vector3f u = new Vector3f(pl[1]).mul(0.7f).add(new Vector3f(sh).sub(nib).normalize().mul(0.5f)).normalize();
                target = PenMotion.handFor(sh, nib, u, BookPoses.PEN_GRIP * 1.5f);
                s.penAt = new Vector3f[]{nib, new Vector3f(target).sub(nib).normalize()};
            } else if (mode == HM.AT && s.key().hand[i].z <= 0.06f) {
                target = onGround(sh, target, groundY + s.key().hand[i].z);
            }
            armAt(m, arm, inv, new Vector3f(target).sub(sh), w);
        }
        // the head down to the laid thing as it goes down
        if (s.place != Place.NONE && s.placeNow > 0.01f) {
            Vector3f neck = model.transformPosition(new Vector3f(0, 0, 0)).add(origin);
            Vector3f look = placed(s)[0].sub(neck);
            float gaze = (float) Math.atan2(-look.y, Math.hypot(look.x, look.z)) - frame[1];
            float k = Mth.clamp(s.placeNow, 0, 1);
            m.head.xRot = Mth.lerp(k, m.head.xRot, Mth.clamp(gaze, -0.6f, 1.0f) + frame[1]);
            m.head.yRot = Mth.lerp(k, m.head.yRot, 0);
        }
        if (s.stance == Stance.HUNCH) m.head.xRot += 0.25f * Mth.clamp(s.pitchNow / 0.42f, 0, 1);
    }

    /**
     * A hand put down on the ground: where the arm's length meets the ground on the way to the wanted point, so the fist
     * neither floats short nor sinks in; out of reach, it reaches for it.
     */
    private static Vector3f onGround(Vector3f sh, Vector3f want, float y) {
        float dy = sh.y - y;
        if (dy >= PenMotion.ARM) return want;
        float r = (float) Math.sqrt(PenMotion.ARM * PenMotion.ARM - dy * dy);
        Vector3f h = new Vector3f(want.x - sh.x, 0, want.z - sh.z);
        float d = h.length();
        if (d > r) return new Vector3f(want.x, y, want.z);
        if (d < 1e-4f) h.set(0, 0, 1); else h.div(d);
        return new Vector3f(sh.x + h.x * r, y, sh.z + h.z * r);
    }

    private static void armAt(PlayerModel<?> m, HumanoidArm arm, Matrix4f inv, Vector3f dirWorld, float w) {
        float[] a = PenMotion.aim(inv.transformDirection(new Vector3f(dirWorld)).normalize());
        var part = arm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
        part.xRot = Mth.lerp(w, part.xRot, a[0]);
        part.yRot = Mth.lerp(w, part.yRot, 0);
        part.zRot = Mth.lerp(w, part.zRot, a[1]);
    }

    // ---- drawn after the player ------------------------------------------------------------------------------------

    /**
     * Draws what the stance shows itself, once the player is drawn (the pose stack at the player's feet): the bent legs,
     * the thing held or laid down (it goes from the hand to where it lies along the way), and the pen.
     */
    static void render(Player p, PlayerModel<?> m, float[] frame, PoseStack ps, MultiBufferSource buf, int light, float pt) {
        St s = STATES.get(p.getId());
        if (s == null || s.stance == Stance.HANDS || frame == null || s.legR == null) return;
        Matrix4f model16 = PenMotion.frameModel(frame).scale(16);
        Vec3 o = p.getPosition(pt);
        if (!p.isInvisible() && p instanceof AbstractClientPlayer cp) {
            ps.pushPose();
            ps.mulPose(model16);
            var vc = buf.getBuffer(m.renderType(cp.getSkin().texture()));
            StanceLegs.render(ps, vc, light, LivingEntityRenderer.getOverlayCoords(p, 0), s.legR, s.legL,
                    p.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG), p.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
            ps.popPose();
        }
        if (s.place == Place.NONE || s.book) return;
        var ir = Minecraft.getInstance().getItemRenderer();
        // the thing: from the page hand to where it lies
        if (!s.item.isEmpty()) {
            HumanoidArm arm = pageArm(s);
            PoseStack held = inHand(m, arm, model16);
            boolean left = arm == HumanoidArm.LEFT;
            ItemDisplayContext ctx = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            BakedModel hm = net.neoforged.neoforge.client.ClientHooks.handleCameraTransforms(held,
                    ir.getModel(s.item, p.level(), p, p.getId() + ctx.ordinal()), ctx, left);
            PoseStack laid = new PoseStack();
            Vector3f[] pl = placed(s);
            laid.translate(pl[0].x - o.x, pl[0].y - o.y, pl[0].z - o.z);
            Vector3f z = new Vector3f(pl[1]), y = new Vector3f(pl[3]), x = new Vector3f(y).cross(z).normalize();
            laid.mulPose(new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z)));
            float k = s.place == Place.WALL ? 0.5f : 0.55f;
            laid.scale(k, k, k);
            BakedModel lm = net.neoforged.neoforge.client.ClientHooks.handleCameraTransforms(laid,
                    ir.getModel(s.item, p.level(), p, p.getId()), ItemDisplayContext.FIXED, false);
            float e = Mth.clamp(s.placeNow, 0, 1);
            drawBlended(ps, buf, light, s.item, held.last().pose(), laid.last().pose(), e, e < 0.5f ? hm : lm);
        }
        // the pen: from its place in the fist to its nib on the laid thing
        if (!s.pen.isEmpty()) {
            PoseStack held = inHand(m, s.penArm, model16);
            boolean left = s.penArm == HumanoidArm.LEFT;
            ItemDisplayContext ctx = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            BakedModel hm = net.neoforged.neoforge.client.ClientHooks.handleCameraTransforms(held,
                    ir.getModel(s.pen, p.level(), p, p.getId() + ctx.ordinal()), ctx, left);
            float w = s.penAt == null ? 0 : Mth.clamp(s.handW[0].x, 0, 1);
            Matrix4f nibM = held.last().pose();
            if (s.penAt != null) {
                PoseStack nib = new PoseStack();
                nib.translate(s.penAt[0].x - o.x, s.penAt[0].y - o.y, s.penAt[0].z - o.z);
                nib.scale(1.5f, 1.5f, 1.5f);
                Vector3f d = s.penAt[1];
                nib.mulPose(new Quaternionf().rotationTo(0, 1, 0, d.x, d.y, d.z));
                nib.mulPose(Axis.YP.rotationDegrees(35));
                nib.scale(BookPoses.PEN_SCALE, BookPoses.PEN_SCALE, BookPoses.PEN_SCALE);
                nib.translate(0, 0.569f, 0);
                nibM = nib.last().pose();
            }
            BakedModel nm = ir.getModel(s.pen, p.level(), p, p.getId());
            drawBlended(ps, buf, light, s.pen, held.last().pose(), nibM, w, w < 0.5f ? hm : nm);
        }
    }

    /** The pose an item has held in that hand, as the item layer puts it there. */
    private static PoseStack inHand(PlayerModel<?> m, HumanoidArm arm, Matrix4f model16) {
        PoseStack t = new PoseStack();
        t.mulPose(model16);
        m.translateToHand(arm, t);
        t.mulPose(Axis.XP.rotationDegrees(-90));
        t.mulPose(Axis.YP.rotationDegrees(180));
        t.translate((arm == HumanoidArm.LEFT ? -1 : 1) / 16f, 0.125f, -0.625f);
        return t;
    }

    /** An item drawn part way between two poses, each with its own display already in it. */
    private static void drawBlended(PoseStack ps, MultiBufferSource buf, int light, ItemStack stack, Matrix4f a, Matrix4f b, float k, BakedModel bm) {
        Vector3f ta = a.getTranslation(new Vector3f()), tb = b.getTranslation(new Vector3f());
        Quaternionf qa = a.getNormalizedRotation(new Quaternionf()), qb = b.getNormalizedRotation(new Quaternionf());
        Vector3f sa = a.getScale(new Vector3f()), sb = b.getScale(new Vector3f());
        Matrix4f mm = new Matrix4f().translation(ta.lerp(tb, k)).rotate(qa.slerp(qb, k)).scale(sa.lerp(sb, k));
        ps.pushPose();
        ps.mulPose(mm);
        Minecraft.getInstance().getItemRenderer().render(stack, ItemDisplayContext.NONE, false, ps, buf, light, OverlayTexture.NO_OVERLAY, bm);
        ps.popPose();
    }

    /** For the harness's log. */
    public static String debug(LivingEntity e) {
        St s = STATES.get(e.getId());
        if (s == null) return "none";
        return s.stance + (s.rising ? " up " : " down ") + s.idx + (s.quick ? " quick" : "")
                + String.format(java.util.Locale.ROOT, " drop=%.2f pitch=%.2f place=%.2f", s.dropNow, s.pitchNow, s.placeNow);
    }
}
