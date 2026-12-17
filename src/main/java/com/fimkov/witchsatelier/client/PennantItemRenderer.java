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
 * The Silver-White Capture Pennant (manga chapter 26): a rigid gold staff and open triangular head with a
 * spring-driven silver-white ribbon. The fittings are extruded sprites on the same texel grid as the cloth.
 */
public final class PennantItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/capture_pennant.png");
    private static final float T = 1 / 64f;

    private static final float STAFF_TOP = 41, GRIP = 17;
    private static final float ARM_X = -1.02f, ARM_Z = 0.48f;
    private static final int SEGS = 7, SEG = 3, RIB_W = 3;
    private static final float RIB_X = 4, BAR_Y = 37, RIB_Y = BAR_Y - 3 * SEG;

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

    record Attachment(Vec3 position, Vec3 across, double time) {}

    private static final Map<Entity, Attachment> HEADS = new WeakHashMap<>();

    static Attachment attachment(Entity entity, double now) {
        Attachment head = HEADS.get(entity);
        return head == null || Math.abs(now - head.time) > 2 ? null : head;
    }

    /** The world position of the pennant's ribbon attachment, as last drawn. */
    public static Vec3 head(Entity entity, double now) {
        Attachment head = attachment(entity, now);
        return head == null ? null : head.position;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        LivingEntity who = ctx.firstPerson() ? mc.player : holder;
        float kept = who == null ? 1 : 1 - Math.max(PennantRibbons.out(who.getId(), time),
                com.fimkov.witchsatelier.client.fx.RiteScene.ribbonOut(who));
        double strips = SEGS * Mth.clamp(kept, 0, 1);
        int segs = (int) Math.ceil(strips);
        float o = left ? 1 : -1;

        ps.pushPose();
        // the pennant's own frame: its foot at the origin, the shaft up +y, +z the holder's forward, +x their left; in
        // texels. worldView turns the world (about the camera) into the frame's space where the ribbon is simulated in the
        // world: the world itself for a holder in the world, the view's turn in first person
        Matrix4f worldView = null;
        boolean onGround = false;
        if (ctx.firstPerson() && who != null) {
            firstPersonFrame(ps, mc, left, pt);
            worldView = new Matrix4f().rotation(new Quaternionf(mc.gameRenderer.getMainCamera().rotation()).conjugate());
        } else if (!ctx.firstPerson() && who != null && who.deathTime == 0 && worldFrame(ps, who, pt)) {
            worldView = new Matrix4f();
            onGround = true;
        } else {
            handFrame(ps, ctx, left);
        }
        PoseStack.Pose pose = ps.last();

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
        staff(vc, pose, 0, STAFF_TOP, light, overlay);
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        int tint = dyed == null ? -1 : 0xFF000000 | dyed.rgb();

        // The fixed fold and medallion stay on the head when the rest of the cloth unspools.
        ps.pushPose();
        ps.scale(o, 1, 1);
        extrude(vc, ps.last(), 8, 0, 8, 10, -0.5f, STAFF_TOP - 10, 1, light, overlay);
        Vec3 acrossBar = new Vec3(RIB_W / 2.0, 0, 0);
        for (int i = 0; i < 3; i++) {
            float y = BAR_Y - i * SEG;
            strip(vc, ps.last(), new Vec3(RIB_X, y, 0), new Vec3(RIB_X, y - SEG, 0),
                    acrossBar, acrossBar, new Vec3(0, 0, 1), i, 1, tint, light, overlay);
        }
        ps.translate(RIB_X, RIB_Y + SEG, 0);
        extrude(vc, ps.last(), 16, 0, 5, 5, -2.5f, -2.5f, 1, light, overlay);
        ps.popPose();

        if (worldView != null) {
            Vec3 cp = mc.gameRenderer.getMainCamera().getPosition();
            Matrix4f toWorld = new Matrix4f(worldView).invert().mul(pose.pose());
            Vec3 root = point(toWorld, o * RIB_X, RIB_Y, 0).add(cp);
            Vec3 out = dirOf(toWorld, o, 0, 0), fwd = dirOf(toWorld, 0, 0, 1);
            double len = toWorld.transformDirection(0, SEG, 0, new Vector3f()).length();
            HEADS.put(who, new Attachment(root, out, time));
            Rib r = rib(who, (ctx.firstPerson() ? 2 : 0) + (left ? 1 : 0));
            step(r, root, out, fwd, len, onGround ? who.level() : null, who, time, ctx.firstPerson() ? 0.35 : 1);
            if (segs > 0) {
                PoseStack wps = new PoseStack();
                wps.last().pose().set(worldView);
                wps.last().normal().set(new Matrix3f(worldView));
                Vec3[] at = new Vec3[segs + 1];
                for (int i = 0; i < segs; i++) at[i] = r.p[i].subtract(cp);
                at[segs] = r.p[segs - 1].lerp(r.p[segs], strips - segs + 1).subtract(cp);
                ribbon(vc, wps, at, segs, out, fwd, len / SEG, strips - segs + 1, Vec3.ZERO, tint, light, overlay);
            }
        } else if (segs > 0) {
            // drawn from the hand away from the world: the ribbon hangs straight down beside the shaft
            int n = segs;
            Vec3[] at = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) at[i] = new Vec3(o * RIB_X, RIB_Y - i * SEG, 0);
            ribbon(vc, ps, at, n, new Vec3(o, 0, 0), new Vec3(0, 0, 1), 1, 1, new Vec3(0, STAFF_TOP / 2, 64), tint, light, overlay);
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
     * ItemInHandLayer supplies the animated hand in render space. Undo the item centering and move one model
     * texel inward and up into the fist. Keep that point and the model scale while replacing the arm's rotation
     * with the holder's yaw and world up.
     */
    private static boolean worldFrame(PoseStack ps, LivingEntity who, float pt) {
        Matrix4f held = ps.last().pose();
        Vector3f grip = held.transformPosition(0.5f, 7 / 16f, 9 / 16f, new Vector3f());
        Vec3 expected = who.getPosition(pt).subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        if (grip.distanceSquared((float) expected.x, (float) expected.y + who.getBbHeight() * 0.6f,
                (float) expected.z) > 2.5f * 2.5f) return false;

        float yaw = Mth.rotLerp(pt, who.yBodyRotO, who.yBodyRot) * Mth.DEG_TO_RAD;
        float unit = held.transformDirection(0, 1, 0, new Vector3f()).length() / 16f;
        held.translation(grip).rotateY(-yaw).scale(unit).translate(0, -GRIP, 0);
        ps.last().normal().rotationY(-yaw);
        return true;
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
            arm.zRot = side == HumanoidArm.LEFT ? -ARM_Z : ARM_Z;
        }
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
        if (Double.isNaN(r.t) || time < r.t - 1 || time - r.t > 10 || Math.abs(r.len - len) > 1e-5 || r.lastRoot.distanceToSqr(root) > 9) {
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

    /** Draws the spring chain with shared edges, including when the cloth folds around a joint. */
    private static void ribbon(VertexConsumer vc, PoseStack ps, Vec3[] at, int n, Vec3 out, Vec3 fwd, double texel, double lastFraction, Vec3 eye,
                               int tint, int light, int overlay) {
        double half = RIB_W * texel / 2;
        Frame start = frame(at[0], at[1], out, fwd, eye);
        for (int i = 0; i < n; i++) {
            Frame end = frame(at[i], at[Math.min(n, i + 2)], start.w, fwd, eye);
            int tile = i == n - 1 ? TILE_CUFF : 1 + i % 2;
            double rows = i == n - 1 ? lastFraction : 1;
            Vec3 across = i == 0 ? out : start.w;
            strip(vc, ps.last(), at[i], at[i + 1], across.scale(half), end.w.scale(half), end.n, tile, rows, tint, light, overlay);
            start = end;
        }
        sprite(vc, ps, at[n], start, texel * Math.min(1, n - 1 + lastFraction), 24, 0, 5, 8, -2.5f, -8, 1, light, overlay);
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

    private static void strip(VertexConsumer vc, PoseStack.Pose p, Vec3 a, Vec3 b, Vec3 aw, Vec3 bw,
                              Vec3 n, int tile, double rows, int tint, int light, int overlay) {
        float u0 = RIB_U * T, u1 = (RIB_U + RIB_W) * T, v0 = tile * 3 * T, v1 = (float) ((tile + rows) * 3 * T);
        Vec3 al = a.subtract(aw), ar = a.add(aw), bl = b.subtract(bw), br = b.add(bw);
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
        if (upTo < 1e-5 || path.size() < 2) return;
        double texel = width / RIB_W;
        double cuff = Math.max(0, upTo - width);
        Vec3 previous = path.getFirst();
        Frame start = frame(previous, path.get(1), across.getFirst(), new Vec3(0, 1, 0), eye);
        double drawn = 0, run = 0;
        int i = 1;
        while (drawn < upTo && i < path.size()) {
            double next = drawn < cuff ? Math.min(cuff, drawn + width) : upTo;
            Vec3 a = path.get(i - 1), b = path.get(i);
            double length = a.distanceTo(b);
            if (length < 1e-8 || run + length < next - 1e-8) {
                run += length;
                i++;
                continue;
            }

            double u = Mth.clamp((next - run) / length, 0, 1);
            Vec3 at = a.lerp(b, u);
            Vec3 tangent = b.subtract(a);
            if (i + 1 < path.size()) tangent = tangent.lerp(path.get(i + 1).subtract(b), u);
            Vec3 acrossTip = across.get(i - 1).lerp(across.get(i), u);
            Frame end = frame(at, at.add(tangent), acrossTip, start.w, eye);
            int tile = drawn >= cuff ? TILE_CUFF : 1;
            Vec3 acrossStart = drawn == 0 ? across.getFirst().normalize() : start.w;
            if (end.w.dot(acrossStart) < 0) end = new Frame(end.d, end.w.reverse(), end.n);
            strip(vc, ps.last(), previous, at, acrossStart.scale(width / 2), end.w.scale(width / 2), end.n,
                    tile, (next - drawn) / width, tint, light, overlay);
            drawn = next;
            previous = at;
            start = end;
        }

        if (drawn > 0) {
            // Deploy the fittings smoothly while the first few rows come off the head.
            double extension = Math.min(1, drawn / width);
            sprite(vc, ps, previous, start, texel * extension, 24, 0, 5, 8, -2.5f, -8, 1, light, overlay);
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
