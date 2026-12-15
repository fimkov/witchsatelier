package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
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
 * picks the same, from the same blocks. It is a pose only: the body settles into it on springs, breathes and shifts a
 * little while drawing, and gets up smoothly when the screen closes or the player moves.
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

    record Body(float pitch, float drop, float fwd) {}

    private static final class St {
        Stance stance;
        Place place = Place.NONE;
        final PenMotion.Spring w = new PenMotion.Spring(0);
        final PenMotion.Spring lift = new PenMotion.Spring(1);
        boolean active, stood, book;
        Vec3 at;
        float yaw;
        /** Distances read from the blocks at the opening: to a wall or table ahead, a ledge, and a table's top. */
        float ahead = 0.6f, top = 1;
        ItemStack item = ItemStack.EMPTY, pen = ItemStack.EMPTY;
        HumanoidArm penArm = HumanoidArm.RIGHT;
        boolean stroking;
        long last;
        float dt, age;
        float pitch, drop, fwd;
    }

    private static final Map<Integer, St> STATES = new HashMap<>();

    static void clear() {
        STATES.clear();
    }

    /** What the player draws on, with the drawing hand's pen, or null when no drawing screen is open for it. */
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

    /** Steps a player's stance for this frame: the body bend to draw it with, or null when there is none. */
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
        if (on && !s.active) {
            // a fresh opening: the stance is picked once, from the place
            s.active = true;
            s.stood = false;
            s.at = p.position();
            s.yaw = p.yBodyRot;
            // the place is read even when the harness forces the stance: the distances to a wall, a table or a ledge
            Stance chosen = choose(p, s);
            s.stance = force != null ? force : chosen;
            s.place = placeOf(s);
        }
        if (!on) s.active = false;
        if (s.active && s.stance != Stance.HANDS) {
            Vec3 pos = p.position();
            double moved = Math.hypot(pos.x - s.at.x, pos.z - s.at.z);
            // moving stands the pose up: it never holds anyone in place
            if (moved > 0.2 || Math.abs(pos.y - s.at.y) > 0.4 || (!p.onGround() && s.stance != Stance.SIT_EDGE)) s.stood = true;
        }
        boolean hold = s.active && !s.stood && s.stance != Stance.HANDS;
        // settling in, with a little give at the bottom; getting up a touch slower
        s.w.step(hold ? 1 : 0, s.dt, hold ? 1.1f : 0.9f, 0.72f);
        s.lift.step(s.stroking ? 0 : 1, s.dt, 4f, 0.6f);
        if (!s.active && Math.abs(s.w.x) < 0.004f && Math.abs(s.w.v) < 0.01f) {
            STATES.remove(p.getId());
            return null;
        }
        if (s.stance == Stance.HANDS) return null;
        float w = s.w.x;
        float[] b = bodyOf(s);
        // breathing, and a slow shift of weight every few seconds; never quick
        float breathe = Mth.sin(s.age * 0.08f) * 0.012f;
        float shift = Mth.sin(s.age * 0.021f) * 0.6f + Mth.sin(s.age * 0.013f + 2) * 0.4f;
        s.pitch = (b[0] + breathe * 0.8f + shift * 0.025f) * w;
        s.drop = Math.max(0, (b[1] - breathe * 0.4f) * w);
        s.fwd = b[2] * w;
        return new Body(s.pitch, s.drop, s.fwd);
    }

    /** {pitch, drop, forward} of each stance's body, fully in it. */
    private static float[] bodyOf(St s) {
        return switch (s.stance) {
            case CROUCH -> new float[]{0.5f, 0.42f, 0};
            case BELLY -> new float[]{1.42f, 0.52f, -0.25f};
            case TABLE -> new float[]{0.32f, 0.02f, 0};
            case SIT_EDGE -> new float[]{0.1f, 0.6f, Math.max(0, s.ahead - 0.12f)};
            case KNEEL -> new float[]{0.06f, 0.3f, 0};
            case CROSS_LEGGED -> new float[]{0.16f, 0.6f, 0};
            case HUNCH -> new float[]{0.42f, 0.06f, 0};
            case LEAN_BACK -> new float[]{-0.16f, 0.02f, 0.16f};
            default -> new float[]{0, 0, 0};
        };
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
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        Direction facing = Direction.fromYRot(p.yBodyRot);
        BlockPos front = feet.relative(facing), back = feet.relative(facing.getOpposite());
        // in the rain: hunched over the page to shield it (in water no one draws at all, by canon: no pose for it)
        boolean wet = !p.isInWater() && p.level().isRainingAt(BlockPos.containing(p.getEyePosition()));
        boolean bigItem = !s.book && big(s.item);
        boolean hazard = hazardNear(l, feet) || hazardNear(l, front);
        boolean headroom = free(l, feet.above(1));
        List<Stance> pool = new ArrayList<>();
        List<Integer> weight = new ArrayList<>();
        java.util.function.BiConsumer<Stance, Integer> add = (st, wt) -> { pool.add(st); weight.add(wt); };
        add.accept(Stance.HANDS, 2);
        if (wet) add.accept(Stance.HUNCH, 6);
        if (p.isInWater()) return Stance.HANDS;
        if (!headroom) return pick(p, pool, weight);
        float dAhead = toFace(p, front, facing);
        boolean floor = solid(l, feet.below(), Direction.UP);
        // a table ahead: the thing laid on its top
        BlockState fs = l.getBlockState(front);
        if (!s.book && table(fs.getBlock()) && free(l, front.above()) && dAhead < 1.0f) {
            s.ahead = dAhead;
            s.top = (float) (front.getY() + fs.getShape(l, front).max(Direction.Axis.Y) - p.getY());
            add.accept(Stance.TABLE, 8);
        }
        // a wall ahead at the chest: the thing pressed to it
        if (!s.book && !bigItem && solid(l, front.above(), facing.getOpposite()) && dAhead < 0.9f) {
            s.ahead = dAhead;
            add.accept(Stance.WALL, 4);
        }
        // a wall behind to lean on
        if (solid(l, back.above(), facing) && toFace(p, back, facing.getOpposite()) < 0.75f) add.accept(Stance.LEAN_BACK, 3);
        // a ledge ahead: sit on it, legs over the drop
        if (floor && free(l, front) && free(l, front.above()) && free(l, front.below()) && !hazard && dAhead < 0.75f) {
            s.ahead = dAhead;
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
        return pick(p, pool, weight);
    }

    /** The same pick on every client: seeded by who, where, and the few seconds the opening falls in. */
    private static Stance pick(Player p, List<Stance> pool, List<Integer> weight) {
        long seed = p.getId() * 31L + p.blockPosition().asLong() * 17L + p.level().getGameTime() / 100;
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

    static boolean ownsLegs(LivingEntity e) {
        St s = STATES.get(e.getId());
        if (s == null || s.w.x < 0.01f) return false;
        return switch (s.stance) {
            case CROUCH, BELLY, SIT_EDGE, KNEEL, CROSS_LEGGED -> true;
            default -> false;
        };
    }

    /** Whether the arm's item is drawn elsewhere: the thing laid down, and the pen drawn on its own over it. */
    static boolean hidesItem(LivingEntity e, HumanoidArm arm) {
        St s = STATES.get(e.getId());
        if (s == null || s.place == Place.NONE || !s.active || s.w.x < 0.5f) return false;
        return true;
    }

    /** The point on the laid thing, its normal, and its across and up ways, in the world. */
    private static Vector3f[] placed(St s) {
        float yaw = s.yaw * Mth.DEG_TO_RAD;
        Vector3f f = new Vector3f(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = new Vector3f(Mth.cos(yaw), 0, Mth.sin(yaw));
        Vector3f o = new Vector3f((float) s.at.x, (float) s.at.y, (float) s.at.z);
        Vector3f c, n, up;
        switch (s.place) {
            case GROUND -> {
                c = new Vector3f(o).add(new Vector3f(f).mul(s.stance == Stance.BELLY ? 1.12f : 0.62f)).add(0, 0.015f, 0);
                n = new Vector3f(0, 1, 0);
                up = new Vector3f(f);
            }
            case TABLE -> {
                c = new Vector3f(o).add(new Vector3f(f).mul(s.ahead + 0.3f)).add(0, s.top + 0.015f, 0);
                n = new Vector3f(0, 1, 0);
                up = new Vector3f(f);
            }
            case WALL -> {
                c = new Vector3f(o).add(new Vector3f(f).mul(s.ahead - 0.03f)).add(0, 1.25f, 0);
                n = new Vector3f(f).negate();
                up = new Vector3f(0, 1, 0);
            }
            default -> {
                // on the lap, tipped up towards the face
                float fwd = s.stance == Stance.SIT_EDGE ? Math.max(0, s.ahead - 0.12f) + 0.3f : 0.3f;
                c = new Vector3f(o).add(new Vector3f(f).mul(fwd)).add(0, 0.27f, 0);
                float tip = 0.95f;
                n = new Vector3f(f).mul(-Mth.sin(tip)).add(0, Mth.cos(tip), 0);
                up = new Vector3f(f).mul(Mth.cos(tip)).add(0, Mth.sin(tip), 0);
            }
        }
        return new Vector3f[]{c, n, side, up};
    }

    /** Where the nib is on the laid thing: wandering over it slowly while a stroke goes down, lifted between. */
    private static Vector3f nibOn(St s, Vector3f[] pl) {
        float t = s.age;
        float a = 0.07f * Mth.sin(t * 0.045f) + 0.03f * Mth.sin(t * 0.11f + 1);
        float b = 0.05f * Mth.sin(t * 0.032f + 2) + 0.02f * Mth.sin(t * 0.09f);
        return new Vector3f(pl[0]).add(new Vector3f(pl[2]).mul(a)).add(new Vector3f(pl[3]).mul(b))
                .add(new Vector3f(pl[1]).mul(0.012f + Mth.clamp(s.lift.x, 0, 1.2f) * 0.06f));
    }

    static void pose(LivingEntity e, PlayerModel<?> m, float age, float[] frame) {
        St s = STATES.get(e.getId());
        if (s == null || s.stance == Stance.HANDS || frame == null) return;
        float w = Mth.clamp(s.w.x, 0, 1.1f);
        float pitch = frame[1];
        float sway = Mth.sin(age * 0.05f);
        boolean leftMain = e.getMainArm() == HumanoidArm.LEFT;
        // legs, set as angles in the world and turned back by the body's bend
        switch (s.stance) {
            case CROUCH -> {
                legs(m, w, -1.15f - pitch, -1.15f - pitch);
                m.rightLeg.zRot = Mth.lerp(w, m.rightLeg.zRot, 0.32f);
                m.leftLeg.zRot = Mth.lerp(w, m.leftLeg.zRot, -0.32f);
            }
            case BELLY -> {
                // lying, the lower legs idly up and swinging in turn, slow
                legs(m, w, 0.35f + 0.25f * sway, 0.35f - 0.25f * sway);
                m.rightLeg.zRot = Mth.lerp(w, m.rightLeg.zRot, 0.06f);
                m.leftLeg.zRot = Mth.lerp(w, m.leftLeg.zRot, -0.06f);
            }
            case SIT_EDGE -> legs(m, w, -1.1f - pitch + 0.1f * sway, -1.1f - pitch - 0.1f * sway);
            case KNEEL -> {
                float front = -1.25f - pitch, knee = 1.0f - pitch;
                if (leftMain) legs(m, w, knee, front);
                else legs(m, w, front, knee);
            }
            case CROSS_LEGGED -> {
                legs(m, w, -1.4f - pitch, -1.4f - pitch);
                m.rightLeg.yRot = Mth.lerp(w, m.rightLeg.yRot, 0.55f);
                m.leftLeg.yRot = Mth.lerp(w, m.leftLeg.yRot, -0.55f);
            }
            default -> {}
        }
        if (s.place == Place.NONE || s.book) {
            // held: the arms keep their writing pose, the head bows to it a little more when hunched
            if (s.stance == Stance.HUNCH) m.head.xRot += 0.25f * w;
            return;
        }
        // laid down: both arms reach for it, one with the pen, one holding the near corner; the head looks at it
        Vector3f[] pl = placed(s);
        Matrix4f model = PenMotion.modelMatrix(frame[0], PenMotion.bodyMatrix(frame[0], frame[1], frame[2], frame[3]));
        Matrix4f inv = new Matrix4f(model).invert();
        Vec3 o = e.getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        Vector3f origin = new Vector3f((float) o.x, (float) o.y, (float) o.z);
        HumanoidArm pageArm = s.penArm.getOpposite();
        Vector3f nib = nibOn(s, pl);
        Vector3f penS = PenMotion.shoulder(model, s.penArm).add(origin);
        Vector3f u = new Vector3f(pl[1]).mul(0.7f).add(new Vector3f(penS).sub(nib).normalize().mul(0.5f)).normalize();
        Vector3f penHand = PenMotion.handFor(penS, nib, u, BookPoses.PEN_GRIP * 1.5f);
        S_PEN.put(e.getId(), new Vector3f[]{nib, new Vector3f(penHand).sub(nib).normalize(), penHand});
        float sideSign = pageArm == HumanoidArm.RIGHT ? -1 : 1;
        Vector3f corner = new Vector3f(pl[0]).add(new Vector3f(pl[2]).mul(sideSign * -0.17f)).add(new Vector3f(pl[3]).mul(-0.12f)).add(new Vector3f(pl[1]).mul(0.03f));
        Vector3f pageS = PenMotion.shoulder(model, pageArm).add(origin);
        armAt(m, s.penArm, inv, new Vector3f(penHand).sub(penS), w);
        armAt(m, pageArm, inv, new Vector3f(corner).sub(pageS), w);
        // the head turns down to the page
        Vector3f neck = model.transformPosition(new Vector3f(0, 0, 0)).add(origin);
        Vector3f look = new Vector3f(pl[0]).sub(neck);
        float gaze = (float) Math.atan2(-look.y, Math.hypot(look.x, look.z));
        m.head.xRot = Mth.lerp(w, m.head.xRot, Mth.clamp(gaze, -0.3f, 1.3f));
        m.head.yRot = Mth.lerp(w, m.head.yRot, 0);
    }

    private static final Map<Integer, Vector3f[]> S_PEN = new HashMap<>();

    private static void legs(PlayerModel<?> m, float w, float right, float left) {
        m.rightLeg.xRot = Mth.lerp(w, m.rightLeg.xRot, right);
        m.leftLeg.xRot = Mth.lerp(w, m.leftLeg.xRot, left);
        m.rightLeg.yRot = Mth.lerp(w, m.rightLeg.yRot, 0);
        m.leftLeg.yRot = Mth.lerp(w, m.leftLeg.yRot, 0);
    }

    private static void armAt(PlayerModel<?> m, HumanoidArm arm, Matrix4f inv, Vector3f dirWorld, float w) {
        float[] a = PenMotion.aim(inv.transformDirection(new Vector3f(dirWorld)).normalize());
        var part = arm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
        part.xRot = Mth.lerp(w, part.xRot, a[0]);
        part.yRot = Mth.lerp(w, part.yRot, 0);
        part.zRot = Mth.lerp(w, part.zRot, a[1]);
    }

    /** Draws the laid thing where it lies, and the pen over it, once the player itself is drawn. */
    static void renderPlaced(Player p, PoseStack ps, MultiBufferSource buf, int light, float pt) {
        St s = STATES.get(p.getId());
        if (s == null || s.place == Place.NONE || !s.active || s.w.x < 0.5f || s.item.isEmpty()) return;
        Vec3 o = p.getPosition(pt);
        Vector3f[] pl = placed(s);
        ps.pushPose();
        ps.translate(pl[0].x - o.x, pl[0].y - o.y, pl[0].z - o.z);
        // the thing's face along the normal, its top along "up"
        Vector3f z = new Vector3f(pl[1]), y = new Vector3f(pl[3]), x = new Vector3f(y).cross(z).normalize();
        ps.mulPose(new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z)));
        float k = s.place == Place.WALL ? 0.5f : 0.55f;
        ps.scale(k, k, k);
        Minecraft.getInstance().getItemRenderer().renderStatic(p, s.item, ItemDisplayContext.FIXED, false, ps, buf, p.level(), light,
                OverlayTexture.NO_OVERLAY, p.getId());
        ps.popPose();
        Vector3f[] pen = S_PEN.get(p.getId());
        if (pen == null || s.pen.isEmpty()) return;
        ps.pushPose();
        ps.translate(pen[0].x - o.x, pen[0].y - o.y, pen[0].z - o.z);
        ps.scale(1.5f, 1.5f, 1.5f);
        BookPoses.renderPen(ps, buf, light, p, s.pen, pen[1]);
        ps.popPose();
    }

    /** For the harness's log. */
    public static String debug(LivingEntity e) {
        St s = STATES.get(e.getId());
        return s == null ? "none" : s.stance + " w=" + String.format(java.util.Locale.ROOT, "%.2f", s.w.x) + " place=" + s.place;
    }
}
