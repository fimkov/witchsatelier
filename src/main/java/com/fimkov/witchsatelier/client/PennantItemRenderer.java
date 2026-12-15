package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Silver-White Capture Pennant, as the Knights Moralis carry it (manga ch. 11, the anime's Easthies): a thin plain
 * gold shaft; at its top an open gold triangle on one side, a short bar straight out and a diagonal back down to the
 * shaft; over the bar one long narrow silver-white ribbon with a small round glyph disc just under it, ending in a white
 * cuff and a gold ring with a short spike through it.
 * <p>
 * Built like a vanilla item on a 16-texel grid from {@code textures/entity/capture_pennant.png}: the shaft a 1x1 texel
 * rod, the head, the disc and the ring extruded from their pixels. The ribbon is a chain of rigid 3-texel strips. Each
 * strip in the air turns toward where gravity and the air the holder moves through would hang it, a critically damped
 * spring, so it hangs, trails and settles without swinging. Where it reaches the ground it lies there and is dragged
 * after its holder, never through the ground.
 * <p>
 * In someone's hand in the world the shaft stands plumb beside them, gripped a third of the way down. In flight it is
 * held loosely, angled down at a fixed slant, the ribbon streaming behind. In first person it stands at the side of the
 * view. In the inventory, on the ground and in frames the item is its flat 16x16 icon.
 */
public final class PennantItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/capture_pennant.png");
    private static final float T = 1 / 64f;

    /** The shaft from its foot (0) to its top, in texels: as tall as a knight with its hat; gripped a third of the way down. */
    static final float STAFF_TOP = 40, GRIP = 27;
    /**
     * The holding arm, raised out to the side and a little forward until its hand (9 texels down the arm from the
     * shoulder, which is 22 up and 5 out) is at the grip: the staff stands clear of the face, beside the shoulder.
     */
    private static final double REACH_UP = GRIP - 22, REACH_FLAT = Math.sqrt(81 - REACH_UP * REACH_UP), REACH_FWD_ANGLE = Math.toRadians(31);
    private static final float HAND_SIDE = (float) (5.5 + REACH_FLAT * Math.cos(REACH_FWD_ANGLE)), HAND_FWD = (float) (REACH_FLAT * Math.sin(REACH_FWD_ANGLE));
    /** The arm's turns (model space: y down, forward -z): first about x, then about z, outward for the left arm. */
    public static final float ARM_X = (float) Math.asin(-REACH_FLAT * Math.sin(REACH_FWD_ANGLE) / 9);
    private static final float ARM_Z_LEFT = (float) Math.atan2(-(REACH_FLAT * Math.cos(REACH_FWD_ANGLE) / 9) / Math.cos(ARM_X), (-REACH_UP / 9) / Math.cos(ARM_X));

    /** The z turn of the holding arm: outward, so negative for the left arm and positive for the right. */
    public static float armZ(boolean leftArm) {
        return leftArm ? ARM_Z_LEFT : -ARM_Z_LEFT;
    }

    /** How far the shaft slants in flight, its foot forward and its head back. */
    static final float FLY_TILT = 32 * Mth.DEG_TO_RAD;
    /** The ribbon: strips of SEG texels, RIB_W wide, hung over the bar RIB_X out from the shaft and just before the head. */
    static final int SEGS = 24, SEG = 3, RIB_W = 3;
    private static final float RIB_X = 3, RIB_Z = 0.6f;
    /** The ribbon's texture: a 3-wide column, 3-row tiles: the fold over the bar, two of the body, the cuff. */
    private static final int RIB_U = 40, TILE_FOLD = 0, TILE_CUFF = 3;
    /** How hard the air pulls the hanging ribbon back: per block a tick of motion against it. */
    private static final double AIR = 4;

    /** The living thing whose render is under way (its held items are drawn within it), or null. */
    private static LivingEntity holder;

    public static void onPre(RenderLivingEvent.Pre<?, ?> e) {
        holder = e.getEntity();
    }

    public static void onPost(RenderLivingEvent.Post<?, ?> e) {
        if (holder == e.getEntity()) holder = null;
    }

    public PennantItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    /** For the visual check: log the staff's angle from the vertical once each tick of {@link #debugTick}. */
    public static volatile boolean debugLog;
    public static volatile int debugTick;
    private static final Map<String, Integer> LOGGED = new java.util.HashMap<>();

    /** Where each holder's pennant head (the bar the ribbon hangs from) was last drawn, in the world, and when. */
    private static final Map<Entity, double[]> HEADS = new WeakHashMap<>();

    /** The world position of this holder's pennant head as last drawn, if it was drawn within the last two ticks. */
    public static Vec3 head(Entity e, double now) {
        double[] h = HEADS.get(e);
        return h == null || Math.abs(now - h[3]) > 2 ? null : new Vec3(h[0], h[1], h[2]);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        LivingEntity who = ctx.firstPerson() ? mc.player : holder;
        // how much of the ribbon is on the pennant: none while it is out binding someone, coming back as it winds in
        float kept = 1;
        if (mc.player != null && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack))
            kept = 1 - mc.player.getCooldowns().getCooldownPercent(stack.getItem(), pt);
        if (who != null) kept = Math.min(kept, 1 - Math.max(PennantRibbons.out(who.getId(), time), com.fimkov.witchsatelier.client.fx.RiteScene.ribbonOut(who)));
        int segs = Math.round(SEGS * Mth.clamp(kept, 0, 1));
        float o = left ? 1 : -1;

        ps.pushPose();
        // the pennant's own frame: its foot at the origin, the shaft up +y, +z the holder's forward, +x their left; in
        // texels. worldView turns the world (about the camera) into the frame's space where the ribbon is simulated in the
        // world: the world itself for a holder in the world, the view's turn in first person
        String where;
        Matrix4f worldView = null;
        boolean onGround = false;
        if (ctx.firstPerson() && who != null) {
            firstPersonFrame(ps, mc, left, pt);
            worldView = new Matrix4f().rotation(new Quaternionf(mc.gameRenderer.getMainCamera().rotation()).conjugate());
            where = "1p";
        } else if (!ctx.firstPerson() && who != null && who.deathTime == 0 && worldFrame(ps, who, left, pt, time)) {
            worldView = new Matrix4f();
            onGround = true;
            where = who instanceof Player ? "3p" : "knight";
        } else {
            handFrame(ps, ctx, left);
            where = "hand";
        }
        PoseStack.Pose pose = ps.last();
        if (debugLog) logAngle(pose, where, who);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
        staff(vc, pose, 0, STAFF_TOP, light, overlay);
        // the head: the open triangle on the outer side, its bar level with the shaft's top
        ps.pushPose();
        ps.scale(o, 1, 1);
        extrude(vc, ps.last(), 8, 0, 5, 8, 0.5f, STAFF_TOP - 8, 1, light, overlay);
        ps.popPose();

        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        int tint = dyed == null ? -1 : 0xFF000000 | dyed.rgb();
        if (worldView != null) {
            Vec3 cp = mc.gameRenderer.getMainCamera().getPosition();
            Matrix4f toWorld = new Matrix4f(worldView).invert().mul(pose.pose());
            Vec3 root = point(toWorld, o * RIB_X, STAFF_TOP, RIB_Z).add(cp);
            Vec3 out = dirOf(toWorld, o, 0, 0), fwd = dirOf(toWorld, 0, 0, 1);
            double len = toWorld.transformDirection(0, SEG, 0, new Vector3f()).length();
            HEADS.put(who, new double[]{root.x, root.y, root.z, time});
            Rib r = rib(who, (ctx.firstPerson() ? 2 : 0) + (left ? 1 : 0));
            step(r, root, out, fwd, len, onGround ? who.level() : null, who, time, ctx.firstPerson() ? 0.35 : 1);
            if (segs > 0) {
                PoseStack wps = new PoseStack();
                wps.last().pose().set(worldView);
                wps.last().normal().set(new Matrix3f(worldView));
                Vec3[] at = new Vec3[segs + 1];
                for (int i = 0; i <= segs; i++) at[i] = r.p[i].subtract(cp);
                ribbon(vc, wps, at, segs, out, fwd, len / SEG, Vec3.ZERO, tint, light, overlay);
            }
        } else if (segs > 0) {
            // drawn from the hand away from the world: the ribbon hangs straight down beside the shaft
            int n = Math.min(segs, (int) (STAFF_TOP / SEG));
            Vec3[] at = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) at[i] = new Vec3(o * RIB_X, STAFF_TOP - i * SEG, RIB_Z);
            ribbon(vc, ps, at, n, new Vec3(o, 0, 0), new Vec3(0, 0, 1), 1, new Vec3(0, STAFF_TOP / 2, 64), tint, light, overlay);
        }
        ps.popPose();
    }

    private static Vec3 point(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f());
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vec3 dirOf(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformDirection(x, y, z, new Vector3f()).normalize();
        return new Vec3(v.x, v.y, v.z);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // where it stands

    /**
     * Stands the pennant in the world beside its holder, as a standard bearer holds a staff: plumb, its foot level
     * with their feet, at their side, as far forward as the raised arm reaches, turned with their body. In flight it
     * slants about the grip ({@link #FLY_TILT}), eased in and out without overshoot. The pose given is thrown away (it
     * follows the swinging arm); the arm is posed to reach the grip instead ({@link #poseArms}). False where the pose
     * given is not in the world about the camera (a figure in a screen), so the caller keeps to the hand.
     */
    private static boolean worldFrame(PoseStack ps, LivingEntity who, boolean left, float pt, double time) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 at = who.getPosition(pt);
        float yaw = Mth.rotLerp(pt, who.yBodyRotO, who.yBodyRot) * Mth.DEG_TO_RAD;
        float scale = who.getScale();
        double side = (left ? HAND_SIDE : -HAND_SIDE) / 16.0 * scale, fwd = HAND_FWD / 16.0 * scale;
        double lx = Mth.cos(yaw), lz = Mth.sin(yaw), fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        float rx = (float) (at.x + lx * side + fx * fwd - cam.x), ry = (float) (at.y - cam.y), rz = (float) (at.z + lz * side + fz * fwd - cam.z);
        Vector3f hand = ps.last().pose().transformPosition(0.5f, 0.5f, 0.5f, new Vector3f());
        if (hand.distanceSquared(rx, ry + GRIP / 16f * scale, rz) > 2.5f * 2.5f) return false;
        float tilt = tilt(who, time);
        ps.last().pose().identity().translate(rx, ry, rz).rotateY(-yaw).scale(scale / 16f)
                .translate(0, GRIP, 0).rotateX(-tilt).translate(0, -GRIP, 0);
        ps.last().normal().identity().rotateY(-yaw).rotateX(-tilt);
        return true;
    }

    /** Whether the holder is up in the air of their own accord: flying, gliding, or a knight on its sylph shoes. */
    private static boolean flying(LivingEntity e) {
        if (e instanceof Player p) return p.getAbilities().flying || p.isFallFlying();
        return KnightMotion.flying(e);
    }

    private static final Map<LivingEntity, double[]> TILTS = new WeakHashMap<>();

    /** The slant of the holder's pennant: a critically damped spring toward {@link #FLY_TILT} in flight, 0 otherwise. */
    private static float tilt(LivingEntity who, double time) {
        double goal = flying(who) ? FLY_TILT : 0;
        double[] s = TILTS.get(who);
        if (s == null || time < s[2] || time - s[2] > 20) {
            TILTS.put(who, new double[]{goal, 0, time});
            return (float) goal;
        }
        double dt = time - s[2];
        int n = (int) Math.min(40, Math.ceil(dt / 0.25));
        double h = n == 0 ? 0 : dt / n, om = 0.2;
        for (int i = 0; i < n; i++) {
            s[1] += (om * om * (goal - s[0]) - 2 * om * s[1]) * h;
            s[0] += s[1] * h;
        }
        s[2] = time;
        return (float) s[0];
    }

    /**
     * First person: upright at the side of the view, a quarter of the way in from its edge, from below the bottom up to
     * the head in the middle of the view's height, square to the screen. It moves with the view's bob as vanilla's
     * held items do, and with nothing else.
     */
    private static void firstPersonFrame(PoseStack ps, Minecraft mc, boolean left, float pt) {
        Matrix4f m = new Matrix4f();
        if (mc.options.bobView().get() && mc.getCameraEntity() instanceof Player player) {
            float f = player.walkDist - player.walkDistO;
            float f1 = -(player.walkDist + f * pt);
            float f2 = Mth.lerp(pt, player.oBob, player.bob);
            m.translate(Mth.sin(f1 * Mth.PI) * f2 * 0.5f, -Math.abs(Mth.cos(f1 * Mth.PI) * f2), 0);
            m.rotateZ(Mth.sin(f1 * Mth.PI) * f2 * 3.0f * Mth.DEG_TO_RAD);
            m.rotateX(Math.abs(Mth.cos(f1 * Mth.PI - 0.2f) * f2) * 5.0f * Mth.DEG_TO_RAD);
        }
        float k = 0.020f;
        m.translate(left ? -0.56f : 0.56f, -0.95f, -1.0f);
        m.rotateY(Mth.PI + (left ? 1 : -1) * 22 * Mth.DEG_TO_RAD);
        Matrix4f full = new Matrix4f(m).scale(k);
        ps.last().pose().set(full);
        ps.last().normal().set(new Matrix3f(m).normal());
    }

    /** Anywhere else drawn from the hand (a screen's figure, a falling body): the staff along the item's diagonal. */
    private static void handFrame(PoseStack ps, ItemDisplayContext ctx, boolean left) {
        if (left) {
            ps.translate(1, 0, 0);
            ps.scale(-1, 1, 1);
        }
        ps.translate(0.22, 0.22, 0.5);
        if (ctx.firstPerson()) {
            ps.mulPose(Axis.ZP.rotationDegrees(55));
            ps.scale(0.45f, 0.45f, 0.45f);
        }
        ps.mulPose(Axis.ZP.rotationDegrees(-45));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
        ps.translate(0, -GRIP, 0);
    }

    /** Poses the arm that holds a pennant to reach its grip, and keeps it there however its holder walks. */
    public static void poseArms(LivingEntity e, ModelPart right, ModelPart left) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (!(e.getItemInHand(hand).getItem() instanceof com.fimkov.witchsatelier.item.artifact.CapturePennantItem)) continue;
            HumanoidArm side = hand == InteractionHand.MAIN_HAND ? e.getMainArm() : e.getMainArm().getOpposite();
            ModelPart arm = side == HumanoidArm.LEFT ? left : right;
            arm.xRot = ARM_X;
            arm.yRot = 0;
            arm.zRot = armZ(side == HumanoidArm.LEFT);
        }
    }

    private static void logAngle(PoseStack.Pose pose, String where, LivingEntity who) {
        int tick = debugTick;
        String key = where + (who == null ? "" : who.getId());
        Integer last = LOGGED.get(key);
        if (last != null && last == tick) return;
        LOGGED.put(key, tick);
        Vector3f d = pose.pose().transformDirection(0, 1, 0, new Vector3f()).normalize();
        double deg = Math.toDegrees(Math.acos(Mth.clamp(d.y, -1, 1)));
        WitchsAtelier.LOGGER.info("[pennantdbg] t={} where={} angle={}", tick, where, String.format(java.util.Locale.ROOT, "%.2f", deg));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the ribbon: a chain of rigid strips in the world

    private static final class Rib {
        final Vec3[] p = new Vec3[SEGS + 1], d = new Vec3[SEGS], dv = new Vec3[SEGS];
        final boolean[] down = new boolean[SEGS + 1];
        double t = Double.NaN, len, vx, vy, vz;
        Vec3 lastRoot;
    }

    private static final Map<LivingEntity, Rib[]> RIBS = new WeakHashMap<>();

    private static Rib rib(LivingEntity who, int slot) {
        Rib[] all = RIBS.computeIfAbsent(who, k -> new Rib[4]);
        if (all[slot] == null) all[slot] = new Rib();
        return all[slot];
    }

    /** A hair over the ground, so the lying ribbon never flickers into it. */
    private static final double LIFT = 0.012;

    /**
     * Moves the ribbon on to {@code time}. Each strip in the air turns toward the way gravity and the air would hang it
     * (a critically damped spring on its direction, the lower strips a little slower and further back), and the strips
     * are laid end to end from the bar, so none stretches. A strip that would go into the ground lies on it instead;
     * a strip on the ground stays where it lies until the one before it pulls it along, and rises again once the one
     * before it is more than a strip above the ground. Without a level (first person) it only hangs; there the air pulls
     * it back less ({@code airScale}), so it trails calmly beside the view rather than sweeping across it.
     */
    private static void step(Rib r, Vec3 root, Vec3 out, Vec3 fwd, double len, Level level, LivingEntity who, double time, double airScale) {
        Vec3 behind = new Vec3(-fwd.x, 0, -fwd.z);
        behind = behind.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : behind.normalize();
        if (Double.isNaN(r.t) || time < r.t || time - r.t > 10 || Math.abs(r.len - len) > 1e-5 || r.lastRoot.distanceToSqr(root) > 9) {
            r.t = time;
            r.len = len;
            r.lastRoot = root;
            r.vx = r.vy = r.vz = 0;
            r.p[0] = root;
            r.down[0] = false;
            for (int i = 0; i < SEGS; i++) {
                r.dv[i] = Vec3.ZERO;
                Vec3 q = r.p[i];
                Vec3 c = r.down[i] ? lie(level, q, behind, len) : q.add(0, -len, 0);
                r.down[i + 1] = r.down[i];
                if (!r.down[i] && level != null && c.y < groundAt(level, c) + LIFT) {
                    c = lie(level, q, behind, len);
                    r.down[i + 1] = true;
                }
                r.p[i + 1] = c;
                r.d[i] = c.subtract(q).normalize();
            }
            return;
        }
        double dt = time - r.t;
        if (dt > 0) {
            double k = 1 - Math.exp(-dt / 2);
            r.vx += ((root.x - r.lastRoot.x) / dt - r.vx) * k;
            r.vy += ((root.y - r.lastRoot.y) / dt - r.vy) * k;
            r.vz += ((root.z - r.lastRoot.z) / dt - r.vz) * k;
            r.lastRoot = root;
            double[] w = wind(who, time);
            // the air on the ribbon: the way it is carried, less the wind; it trails the other way
            Vec3 air = new Vec3(r.vx - w[0], r.vy, r.vz - w[2]);
            int n = (int) Math.min(40, Math.ceil(dt / 0.25));
            double h = dt / n;
            for (int i = 0; i < SEGS; i++) {
                if (r.down[i + 1]) continue;
                double pull = AIR * airScale * (1 + 0.5 * i / SEGS);
                Vec3 trail = air.scale(-pull);
                double flat = Math.hypot(trail.x, trail.z);
                if (flat > 4) trail = new Vec3(trail.x * 4 / flat, trail.y, trail.z * 4 / flat);
                Vec3 goal = new Vec3(trail.x, -1 + Mth.clamp(trail.y, -0.9, 0.9), trail.z).normalize();
                double om = 0.42 - 0.006 * i;
                Vec3 d = r.d[i], v = r.dv[i];
                for (int s = 0; s < n; s++) {
                    Vec3 acc = goal.subtract(d).scale(om * om).subtract(v.scale(2 * om));
                    v = v.add(acc.scale(h));
                    d = d.add(v.scale(h));
                    double l = d.length();
                    d = l < 1e-6 ? goal : d.scale(1 / l);
                }
                r.d[i] = d;
                r.dv[i] = v;
            }
            r.t = time;
        }
        // lay the strips end to end from the bar
        r.p[0] = root;
        for (int i = 0; i < SEGS; i++) {
            Vec3 q = r.p[i];
            if (!r.down[i + 1]) {
                Vec3 c = q.add(r.d[i].scale(len));
                if (level != null && c.y < groundAt(level, c) + LIFT) {
                    // it lies down the way it was hanging, else the way it trails, else behind its holder
                    Vec3 hd = Math.hypot(r.d[i].x, r.d[i].z) > 0.08 ? flat(r.d[i]) : null;
                    if (hd == null && Math.hypot(r.vx, r.vz) > 0.005) hd = flat(new Vec3(-r.vx, 0, -r.vz));
                    if (hd == null) hd = behind;
                    c = lie(level, q, hd, len);
                    r.down[i + 1] = true;
                    r.dv[i] = Vec3.ZERO;
                    r.d[i] = c.subtract(q).normalize();
                }
                r.p[i + 1] = c;
            } else {
                Vec3 was = r.p[i + 1];
                double gy = level == null ? Double.NEGATIVE_INFINITY : groundAt(level, was);
                if (level == null || q.y - gy > len * 0.98) {
                    // the strip before it has risen: it hangs again, from where it lay
                    r.down[i + 1] = false;
                    Vec3 d = was.subtract(q);
                    r.d[i] = d.lengthSqr() < 1e-9 ? new Vec3(0, -1, 0) : d.normalize();
                    r.dv[i] = Vec3.ZERO;
                    r.p[i + 1] = q.add(r.d[i].scale(len));
                    continue;
                }
                Vec3 c;
                if (was.distanceToSqr(q) > len * len) {
                    // pulled along after the one before it
                    Vec3 hd = flat(was.subtract(q));
                    c = lie(level, q, hd == null ? behind : hd, len);
                } else {
                    c = new Vec3(was.x, Math.max(was.y, gy + LIFT), was.z);
                }
                r.p[i + 1] = c;
                Vec3 d = c.subtract(q);
                r.d[i] = d.lengthSqr() < 1e-9 ? behind : d.normalize();
            }
        }
    }

    private static Vec3 flat(Vec3 v) {
        double l = Math.hypot(v.x, v.z);
        return l < 1e-4 ? null : new Vec3(v.x / l, 0, v.z / l);
    }

    /** A strip from {@code q} laid along the ground the way {@code hd} goes, its far end on the ground, its length kept. */
    private static Vec3 lie(Level level, Vec3 q, Vec3 hd, double len) {
        Vec3 c = q.add(hd.scale(len));
        double gy = level == null ? q.y : groundAt(level, c) + LIFT;
        double dy = gy - q.y;
        if (Math.abs(dy) >= len) return q.add(0, Math.signum(dy) * len, 0);
        return q.add(hd.scale(Math.sqrt(len * len - dy * dy))).add(0, dy, 0);
    }

    /** The top of the ground at this point: of the block it is in, or the one under it; far below if neither. */
    private static double groundAt(Level level, Vec3 c) {
        BlockPos bp = BlockPos.containing(c);
        for (int dy = 0; dy >= -1; dy--) {
            BlockPos b = bp.offset(0, dy, 0);
            VoxelShape shape = level.getBlockState(b).getCollisionShape(level, b);
            if (shape.isEmpty()) continue;
            double top = b.getY() + shape.max(Direction.Axis.Y);
            if (dy == 0 || top <= c.y + 0.5) return top;
        }
        return Double.NEGATIVE_INFINITY;
    }

    /** The wind at the holder, in blocks a tick: the films' own, Living Wind's, or a soft breeze; none under a roof. */
    private static double[] wind(LivingEntity e, double time) {
        double wx, wz;
        if (HatSway.testWind != null) { wx = HatSway.testWind.x; wz = HatSway.testWind.z; }
        else {
            if (!e.level().canSeeSky(BlockPos.containing(e.getEyePosition()).above())) return new double[]{0, 0, 0};
            double[] lw = HatSway.windAt(e);
            if (lw != null) { wx = lw[0]; wz = lw[1]; }
            else {
                float dirn = Mth.sin((float) (time * 0.00011)) * 3.0f;
                float strength = 0.18f + (e.level().isRaining() ? 0.25f : 0) + Mth.clamp((float) (e.getY() - 90) / 200f, 0, 0.3f);
                wx = Mth.cos(dirn) * strength; wz = Mth.sin(dirn) * strength;
            }
        }
        // slow gusts, never a flutter
        double gust = 0.75 + 0.25 * Math.sin(time * 0.05) * Math.sin(time * 0.031 + 1.3);
        return new double[]{wx * 0.05 * gust, 0, wz * 0.05 * gust};
    }

    /**
     * Draws the ribbon through the points {@code at} (in the pose's space): {@code n} rigid strips, each its own three
     * texel rows, the width kept along {@code out} (or {@code fwd} where a strip runs along {@code out}), the face lit
     * from the side {@code eye} sees; the glyph disc on the first strip and the end ring after the last.
     */
    private static void ribbon(VertexConsumer vc, PoseStack ps, Vec3[] at, int n, Vec3 out, Vec3 fwd, double texel, Vec3 eye,
                               int tint, int light, int overlay) {
        for (int i = 0; i < n; i++) {
            int tile = i == 0 ? TILE_FOLD : i == n - 1 ? TILE_CUFF : 1 + i % 2;
            Frame f = frame(at[i], at[i + 1], out, fwd, eye);
            strip(vc, ps.last(), at[i], at[i + 1], f.w.scale(RIB_W / 2.0 * texel), f.n, tile, tint, light, overlay);
            if (i == 0) {
                // the glyph disc, a little under the bar
                sprite(vc, ps, at[i].add(f.d.scale(4.5 * texel)), f, texel, 16, 0, 4, 4, -2, -2, 0.5f, light, overlay);
            }
            if (i == n - 1) {
                // the end: the ring and its spike, hanging on from the cuff
                sprite(vc, ps, at[i + 1], f, texel, 24, 0, 7, 10, -3.5f, -10, 1, light, overlay);
            }
        }
    }

    /** A strip's own axes: along it, across it (its width), and its face toward the eye. */
    record Frame(Vec3 d, Vec3 w, Vec3 n) {}

    static Frame frame(Vec3 a, Vec3 b, Vec3 out, Vec3 fwd, Vec3 eye) {
        Vec3 d = b.subtract(a);
        d = d.lengthSqr() < 1e-12 ? new Vec3(0, -1, 0) : d.normalize();
        Vec3 w = out.subtract(d.scale(out.dot(d)));
        if (w.lengthSqr() < 0.01) w = fwd.subtract(d.scale(fwd.dot(d)));
        if (w.lengthSqr() < 1e-6) w = d.cross(new Vec3(0, 1, 0));
        if (w.lengthSqr() < 1e-6) w = new Vec3(1, 0, 0);
        w = w.normalize();
        Vec3 nn = d.cross(w).normalize();
        if (nn.dot(eye.subtract(a)) < 0) nn = nn.reverse();
        return new Frame(d, w, nn);
    }

    private static void strip(VertexConsumer vc, PoseStack.Pose p, Vec3 a, Vec3 b, Vec3 hw, Vec3 n, int tile, int tint, int light, int overlay) {
        float u0 = RIB_U * T, u1 = (RIB_U + RIB_W) * T, v0 = tile * 3 * T, v1 = (tile * 3 + 3) * T;
        Vec3 al = a.subtract(hw), ar = a.add(hw), bl = b.subtract(hw), br = b.add(hw);
        float nx = (float) n.x, ny = (float) n.y, nz = (float) n.z;
        vc.addVertex(p, (float) al.x, (float) al.y, (float) al.z).setColor(tint).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, (float) bl.x, (float) bl.y, (float) bl.z).setColor(tint).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, (float) br.x, (float) br.y, (float) br.z).setColor(tint).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, (float) ar.x, (float) ar.y, (float) ar.z).setColor(tint).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }

    /**
     * One of the pennant's small sprites (the disc, the end ring) extruded at {@code c} in a strip's frame: its x across
     * the strip, its up back along the strip, a texel being {@code texel} in the pose's space.
     */
    private static void sprite(VertexConsumer vc, PoseStack ps, Vec3 c, Frame f, double texel, int tx, int ty, int w, int h,
                               float ox, float oy, float depth, int light, int overlay) {
        float k = (float) texel;
        Matrix4f m = new Matrix4f(
                (float) f.w.x * k, (float) f.w.y * k, (float) f.w.z * k, 0,
                (float) -f.d.x * k, (float) -f.d.y * k, (float) -f.d.z * k, 0,
                (float) f.n.x * k, (float) f.n.y * k, (float) f.n.z * k, 0,
                (float) c.x, (float) c.y, (float) c.z, 1);
        ps.pushPose();
        ps.mulPose(m);
        extrude(vc, ps.last(), tx, ty, w, h, ox, oy, depth, light, overlay);
        ps.popPose();
    }

    /**
     * A ribbon shot from the pennant (binding, the rite's binding): drawn along {@code path} (points in the pose's
     * space, {@code across} the way its width lies at each), from its start up to {@code upTo} of its length, in the
     * pennant's own cloth, the cuff and the end ring at its leading end. {@code eye} is the camera in the same space.
     */
    public static void ribbonAlong(VertexConsumer vc, PoseStack ps, List<Vec3> path, List<Vec3> across, double upTo, double width,
                                   Vec3 eye, int tint, int light) {
        int overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        double run = 0;
        int last = -1;
        for (int i = 1; i < path.size(); i++) {
            double seg = path.get(i).distanceTo(path.get(i - 1));
            if (run + seg > upTo) break;
            run += seg;
            last = i;
        }
        if (last < 1) return;
        double texel = width / RIB_W;
        // each point's own width direction (square to the path there), so neighbouring strips share their edges
        Vec3[] hw = new Vec3[last + 1];
        Vec3[] tg = new Vec3[last + 1];
        for (int i = 0; i <= last; i++) {
            Vec3 t = path.get(Math.min(last, i + 1)).subtract(path.get(Math.max(0, i - 1)));
            t = t.lengthSqr() < 1e-12 ? new Vec3(0, -1, 0) : t.normalize();
            Vec3 w = across.get(i).subtract(t.scale(across.get(i).dot(t)));
            if (w.lengthSqr() < 1e-6) w = t.cross(new Vec3(0, 1, 0));
            if (w.lengthSqr() < 1e-6) w = new Vec3(1, 0, 0);
            tg[i] = t;
            hw[i] = w.normalize().scale(width / 2);
        }
        for (int i = 1; i <= last; i++) {
            Vec3 a = path.get(i - 1), b = path.get(i);
            Vec3 n = tg[i].cross(hw[i]).normalize();
            if (n.dot(eye.subtract(b)) < 0) n = n.reverse();
            int tile = i == last ? TILE_CUFF : 1 + (i / 2) % 2;
            float u0 = RIB_U * T, u1 = (RIB_U + RIB_W) * T, v0 = tile * 3 * T, v1 = (tile * 3 + 3) * T;
            PoseStack.Pose p = ps.last();
            float nx = (float) n.x, ny = (float) n.y, nz = (float) n.z;
            Vec3 al = a.subtract(hw[i - 1]), ar = a.add(hw[i - 1]), bl = b.subtract(hw[i]), br = b.add(hw[i]);
            vc.addVertex(p, (float) al.x, (float) al.y, (float) al.z).setColor(tint).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
            vc.addVertex(p, (float) bl.x, (float) bl.y, (float) bl.z).setColor(tint).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
            vc.addVertex(p, (float) br.x, (float) br.y, (float) br.z).setColor(tint).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
            vc.addVertex(p, (float) ar.x, (float) ar.y, (float) ar.z).setColor(tint).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
            if (i == last) sprite(vc, ps, b, new Frame(tg[i], hw[i].normalize(), n), texel, 24, 0, 7, 10, -3.5f, -10, 1, light, overlay);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the solid parts

    /** The shaft: a 1x1 texel rod from {@code y0} to {@code y1}, each face its own 1-texel column of the texture. */
    private static void staff(VertexConsumer vc, PoseStack.Pose p, float y0, float y1, int light, int overlay) {
        float h = 0.5f, v1 = (y1 - y0) * T;
        quad(vc, p, -h, y0, h, h, y0, h, h, y1, h, -h, y1, h, 0, T, v1, 0, 0, 0, 1, -1, light, overlay);
        quad(vc, p, h, y0, h, h, y0, -h, h, y1, -h, h, y1, h, T, 2 * T, v1, 0, 1, 0, 0, -1, light, overlay);
        quad(vc, p, h, y0, -h, -h, y0, -h, -h, y1, -h, h, y1, -h, 2 * T, 3 * T, v1, 0, 0, 0, -1, -1, light, overlay);
        quad(vc, p, -h, y0, -h, -h, y0, h, -h, y1, h, -h, y1, -h, 3 * T, 4 * T, v1, 0, -1, 0, 0, -1, light, overlay);
        quad(vc, p, -h, y1, h, h, y1, h, h, y1, -h, -h, y1, -h, 4 * T, 5 * T, T, 0, 0, 1, 0, -1, light, overlay);
        quad(vc, p, -h, y0, -h, h, y0, -h, h, y0, h, -h, y0, h, 4 * T, 5 * T, T, 0, 0, -1, 0, -1, light, overlay);
    }

    private static NativeImage pixels;
    private static boolean loaded;

    private static boolean opaque(int x, int y) {
        if (!loaded) {
            loaded = true;
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(TEX)) {
                pixels = NativeImage.read(in);
            } catch (Exception ignored) {
                pixels = null;
            }
        }
        if (pixels == null || x < 0 || y < 0 || x >= pixels.getWidth() || y >= pixels.getHeight()) return false;
        return (pixels.getPixelRGBA(x, y) >>> 24) > 16;
    }

    /**
     * Extrudes the texture's {@code w x h} pixels at ({@code tx}, {@code ty}) the way vanilla makes an item's model from
     * its sprite: a face front and back, and the side of every pixel at the sprite's edge. Placed with its lower left
     * corner at ({@code ox}, {@code oy}), {@code depth} texels thick about z = 0.
     */
    private static void extrude(VertexConsumer vc, PoseStack.Pose p, int tx, int ty, int w, int h, float ox, float oy, float depth,
                                int light, int overlay) {
        float z = depth / 2, u0 = tx * T, u1 = (tx + w) * T, v0 = ty * T, v1 = (ty + h) * T;
        quad(vc, p, ox, oy, z, ox + w, oy, z, ox + w, oy + h, z, ox, oy + h, z, u0, u1, v1, v0, 0, 0, 1, -1, light, overlay);
        quad(vc, p, ox + w, oy, -z, ox, oy, -z, ox, oy + h, -z, ox + w, oy + h, -z, u1, u0, v1, v0, 0, 0, -1, -1, light, overlay);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                if (!opaque(tx + i, ty + j)) continue;
                float x0 = ox + i, x1 = x0 + 1, y1 = oy + h - j, y0 = y1 - 1;
                // a sliver of the pixel's own colour for its sides
                float su0 = (tx + i + 0.25f) * T, su1 = (tx + i + 0.75f) * T, sv0 = (ty + j + 0.25f) * T, sv1 = (ty + j + 0.75f) * T;
                if (!opaque(tx + i - 1, ty + j))
                    quad(vc, p, x0, y0, -z, x0, y0, z, x0, y1, z, x0, y1, -z, su0, su1, sv1, sv0, -1, 0, 0, -1, light, overlay);
                if (!opaque(tx + i + 1, ty + j))
                    quad(vc, p, x1, y0, z, x1, y0, -z, x1, y1, -z, x1, y1, z, su0, su1, sv1, sv0, 1, 0, 0, -1, light, overlay);
                if (!opaque(tx + i, ty + j - 1))
                    quad(vc, p, x0, y1, z, x1, y1, z, x1, y1, -z, x0, y1, -z, su0, su1, sv1, sv0, 0, 1, 0, -1, light, overlay);
                if (!opaque(tx + i, ty + j + 1))
                    quad(vc, p, x0, y0, -z, x1, y0, -z, x1, y0, z, x0, y0, z, su0, su1, sv1, sv0, 0, -1, 0, -1, light, overlay);
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float u1, float v0, float v1, float nx, float ny, float nz, int color, int light, int overlay) {
        vc.addVertex(p, ax, ay, az).setColor(color).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, bx, by, bz).setColor(color).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, cx, cy, cz).setColor(color).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, dx, dy, dz).setColor(color).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }
}
