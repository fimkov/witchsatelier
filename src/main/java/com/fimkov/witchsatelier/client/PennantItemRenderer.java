package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The Silver-White Capture Pennant in the hand, as the Knights Moralis carry it: a tall gold staff with a ring at its
 * foot and a white banner off its top. Built like a vanilla item on a 16-texel grid: the staff a 2x2 texel rod, the
 * finial and the foot ring extruded from their pixels, every face mapped texel for texel from
 * {@code textures/entity/capture_pennant.png}. The banner is cloth: a grid of points kept in the world, pinned to the
 * staff, pulled by gravity, the wind and the air the holder moves through, and a little starch toward its shape, so it
 * trails in flight, sways as the holder walks and settles when they stand. In the inventory, on the ground and in
 * frames the item is its flat 16x16 icon.
 * <p>
 * Three pennants for the user to choose between ({@link #style}): a spear head over a swallowtail banner; an open ring
 * with two long ribbons; a crossbar with a banner hung from it.
 */
public final class PennantItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/capture_pennant.png");
    private static final float T = 1 / 64f;

    /** Which pennant, 1 to 3 (for the visual check's variants). */
    public static int style = 1;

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

    /**
     * The staff: its foot at 0, its top at {@code STAFF_TOP} (texels), tall enough that the banner flies above the
     * holder's head (so it never hides their face from the side); the hand grips it about a quarter of the way up.
     */
    private static final float STAFF_FOOT = 2, STAFF_TOP = 54, GRIP = 13;

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double time = (mc.level != null ? mc.level.getGameTime() : 0) + pt;
        float unfurled = 1;
        if (mc.player != null && (mc.player.getMainHandItem() == stack || mc.player.getOffhandItem() == stack))
            unfurled = 1 - mc.player.getCooldowns().getCooldownPercent(stack.getItem(), pt);
        int st = Mth.clamp(style, 1, 3);
        boolean left = ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        LivingEntity who = ctx.firstPerson() ? mc.player : holder;

        ps.pushPose();
        // the pennant's own frame: its foot at the origin, the staff up +y, +z the holder's forward, +x their left;
        // in texels. In the hand of someone in the world it stands in the world, plumb, beside them; in first person
        // it stands upright at the side of the view
        String where;
        if (ctx.firstPerson() && who != null) {
            firstPersonFrame(ps, mc, left, pt);
            where = "1p";
        } else if (!ctx.firstPerson() && who != null && who.deathTime == 0 && worldFrame(ps, who, left, pt)) {
            where = who instanceof net.minecraft.world.entity.player.Player ? "3p" : "knight";
        } else {
            handFrame(ps, ctx, left);
            where = "hand";
        }
        PoseStack.Pose pose = ps.last();
        if (debugLog) logAngle(pose, where, who);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
        // the texture's staff is 32 texels long: the lower part and the upper part each take their own run of it
        staff(vc, pose, STAFF_FOOT, STAFF_FOOT + 24, light, overlay);
        staff(vc, pose, STAFF_FOOT + 24, STAFF_TOP, light, overlay);
        // the ring at the foot, standing across the staff's foot
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(90));
        extrude(vc, ps.last(), 16, 14, 5, 5, -2.5f, -0.5f, 1, light, overlay);
        ps.popPose();

        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        int tint = dyed == null ? -1 : 0xFF000000 | dyed.rgb();
        float outer = left ? 1 : -1;
        if (st == 3) {
            // the crossbar along the holder's forward, the banner hanging from it on the outer side, edge-on to them
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(90));
            extrude(vc, ps.last(), 34, 0, 13, 7, -6.5f, STAFF_TOP - 4, 2, light, overlay);
            ps.popPose();
            if (unfurled > 0.04f)
                gonfalon(vc, pose, who, ctx.firstPerson(), left, outer * 1.6f, STAFF_TOP - 2, time, pt, unfurled, tint, light, overlay);
        } else {
            // the first two styles keep their earlier cloth, turned to stream behind
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(90));
            ps.translate(0, STAFF_TOP - 24, 0);
            PoseStack.Pose p2 = ps.last();
            if (st == 1) {
                extrude(vc, p2, 16, 0, 7, 11, -3.5f, 24, 1, light, overlay);
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(90));
                extrude(vc, ps.last(), 16, 0, 7, 11, -3.5f, 24, 1, light, overlay);
                ps.popPose();
            } else {
                extrude(vc, p2, 24, 0, 9, 13, -4.5f, 22, 1, light, overlay);
            }
            if (unfurled > 0.04f) {
                int slot = (ctx.firstPerson() ? 2 : 0) + (left ? 1 : 0);
                List<Cloth> cloths = CLOTHS[st - 1];
                for (int i = 0; i < cloths.size(); i++)
                    cloth(vc, p2, cloths.get(i), who, slot * 4 + i, ctx.firstPerson(), time, unfurled, tint, light, overlay);
            }
            ps.popPose();
        }
        ps.popPose();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // where it stands

    /**
     * Stands the pennant in the world beside its holder, as a standard bearer holds a staff: plumb, its foot level
     * with their feet, at their side a hand's width forward, turned with their body. The pose given is thrown away
     * (it follows the swinging arm); the arm is posed to reach the staff instead ({@link #poseArms}). False where the
     * pose given is not in the world about the camera (a figure in a screen), so the caller keeps to the hand.
     */
    private static boolean worldFrame(PoseStack ps, LivingEntity who, boolean left, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 at = who.getPosition(pt);
        float yaw = Mth.rotLerp(pt, who.yBodyRotO, who.yBodyRot) * Mth.DEG_TO_RAD;
        float scale = who.getScale();
        double side = (left ? 6 : -6) / 16.0 * scale, fwd = 2 / 16.0 * scale;
        double lx = Mth.cos(yaw), lz = Mth.sin(yaw), fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        float rx = (float) (at.x + lx * side + fx * fwd - cam.x), ry = (float) (at.y - cam.y), rz = (float) (at.z + lz * side + fz * fwd - cam.z);
        Vector3f hand = ps.last().pose().transformPosition(0.5f, 0.5f, 0.5f, new Vector3f());
        if (hand.distanceSquared(rx, ry + GRIP / 16f * scale, rz) > 2.5f * 2.5f) return false;
        ps.last().pose().identity().translate(rx, ry, rz).rotateY(-yaw).scale(scale / 16f);
        ps.last().normal().identity().rotateY(-yaw);
        return true;
    }

    /**
     * First person: upright at the side of the view, a quarter of the way in from its edge, from below the bottom up to
     * the finial in the top third, square to the screen, turned a little so the banner shows nearly edge-on. It moves
     * with the view's bob as vanilla's held items do, and with nothing else.
     */
    private static void firstPersonFrame(PoseStack ps, Minecraft mc, boolean left, float pt) {
        Matrix4f m = new Matrix4f();
        if (mc.options.bobView().get() && mc.getCameraEntity() instanceof net.minecraft.world.entity.player.Player player) {
            float f = player.walkDist - player.walkDistO;
            float f1 = -(player.walkDist + f * pt);
            float f2 = Mth.lerp(pt, player.oBob, player.bob);
            m.translate(Mth.sin(f1 * Mth.PI) * f2 * 0.5f, -Math.abs(Mth.cos(f1 * Mth.PI) * f2), 0);
            m.rotateZ(Mth.sin(f1 * Mth.PI) * f2 * 3.0f * Mth.DEG_TO_RAD);
            m.rotateX(Math.abs(Mth.cos(f1 * Mth.PI - 0.2f) * f2) * 5.0f * Mth.DEG_TO_RAD);
        }
        float k = 0.020f;
        m.translate(left ? -0.56f : 0.56f, -0.95f, -1.0f);
        // edge-on is along the line of sight to it (about 29 degrees off straight ahead); turned 7 degrees from that
        m.rotateY(Mth.PI + (left ? 1 : -1) * 22 * Mth.DEG_TO_RAD);
        Matrix4f full = new Matrix4f(m).scale(k);
        ps.last().pose().set(full);
        ps.last().normal().set(new org.joml.Matrix3f(m).normal());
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

    /** Poses the arm that holds a pennant to reach its staff, and keeps it there however its holder walks. */
    public static void poseArms(LivingEntity e, net.minecraft.client.model.geom.ModelPart right, net.minecraft.client.model.geom.ModelPart left) {
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            if (!(e.getItemInHand(hand).getItem() instanceof com.fimkov.witchsatelier.item.artifact.CapturePennantItem)) continue;
            net.minecraft.world.entity.HumanoidArm side = hand == net.minecraft.world.InteractionHand.MAIN_HAND ? e.getMainArm() : e.getMainArm().getOpposite();
            net.minecraft.client.model.geom.ModelPart arm = side == net.minecraft.world.entity.HumanoidArm.LEFT ? left : right;
            arm.xRot = -0.2f;
            arm.yRot = 0;
            arm.zRot = 0;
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
    // the banner from the crossbar (style 3): rigid strips of whole texel rows, hinged one under the next

    private static final int ROWS = 9, ROW_TEXELS = 2, BANNER_W = 12;

    private static final class Banner {
        final float[] phi = new float[ROWS], vel = new float[ROWS];
        double t = Double.NaN, lx, lz, vx, vz;
    }

    private static final Map<LivingEntity, Banner[]> BANNERS = new WeakHashMap<>();

    /**
     * The banner hangs down from the crossbar in its own plane (the holder's forward and up) and only ever swings in that
     * plane, so it never turns its face round. Its rows trail back by the air the holder moves through, against the
     * wind: a little at a walk, up to about 60 degrees in fast flight, each row a critically damped spring, the lower
     * rows a little slower and trailing a little further, so it curves as it goes and settles without swinging back.
     */
    private static void gonfalon(VertexConsumer vc, PoseStack.Pose p, LivingEntity who, boolean firstPerson, boolean left, float x,
                                 float top, double time, float pt, float unfurled, int tint, int light, int overlay) {
        float[] phi = new float[ROWS];
        if (who != null) {
            Banner[] all = BANNERS.computeIfAbsent(who, k -> new Banner[4]);
            int slot = (firstPerson ? 2 : 0) + (left ? 1 : 0);
            if (all[slot] == null) all[slot] = new Banner();
            Banner b = all[slot];
            Vec3 at = who.getPosition(pt);
            if (Double.isNaN(b.t) || time < b.t || time - b.t > 10) {
                b.t = time; b.lx = at.x; b.lz = at.z; b.vx = b.vz = 0;
            } else if (time > b.t) {
                double dt = time - b.t;
                double k = 1 - Math.exp(-dt / 3);
                b.vx += ((at.x - b.lx) / dt - b.vx) * k;
                b.vz += ((at.z - b.lz) / dt - b.vz) * k;
                b.lx = at.x; b.lz = at.z;
                float yaw = (firstPerson ? who.getViewYRot(pt) : Mth.rotLerp(pt, who.yBodyRotO, who.yBodyRot)) * Mth.DEG_TO_RAD;
                double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
                double[] w = wind(who, time);
                double back = (b.vx - w[0]) * fx + (b.vz - w[2]) * fz;
                double target = Math.signum(back) * Math.toRadians(62) * (1 - Math.exp(-Math.abs(back) / 0.6));
                int steps = (int) Math.min(40, Math.ceil(dt / 0.25));
                double h = dt / steps;
                for (int n = 0; n < steps; n++) {
                    for (int i = 1; i < ROWS; i++) {
                        double om = (9 - 0.45 * i) / 20.0;
                        double goal = target * (0.6 + 0.4 * i / (ROWS - 1.0));
                        double acc = om * om * (goal - b.phi[i]) - 2 * om * b.vel[i];
                        b.vel[i] += (float) (acc * h);
                        b.phi[i] += (float) (b.vel[i] * h);
                    }
                }
                b.t = time;
            }
            System.arraycopy(b.phi, 0, phi, 0, ROWS);
        }
        int rows = Math.max(1, Math.min(ROWS, (int) Math.ceil(ROWS * unfurled)));
        // the pivot of each row is the middle of its top edge; a row swings about the line across the banner's face
        float py = top, pz = 0;
        for (int i = 0; i < rows; i++) {
            float c = Mth.cos(phi[i]), s = Mth.sin(phi[i]);
            // down the row and across it, in the banner's plane (y up, z forward); trailing swings the foot back (-z)
            float dy = -c * ROW_TEXELS, dz = -s * ROW_TEXELS, ay = -s, az = c;
            float hw = BANNER_W / 2f;
            float v0 = (32 + i * ROW_TEXELS) * T, v1 = (32 + (i + 1) * ROW_TEXELS) * T, u0 = 32 * T, u1 = (32 + BANNER_W) * T;
            float tly = py - ay * hw, tlz = pz - az * hw, try_ = py + ay * hw, trz = pz + az * hw;
            float bly = tly + dy, blz = tlz + dz, bry = try_ + dy, brz = trz + dz;
            float nx = left ? 1 : -1;
            quad(vc, p, x, bly, blz, x, bry, brz, x, try_, trz, x, tly, tlz, u0, u1, v1, v0, nx, 0, 0, tint, light, overlay);
            py += dy;
            pz += dz;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the solid parts

    /** The staff: a 2x2 texel rod from {@code y0} to {@code y1}, each face its own 2-texel column of the texture. */
    private static void staff(VertexConsumer vc, PoseStack.Pose p, float y0, float y1, int light, int overlay) {
        float h = 1, v1 = (y1 - y0) * T;
        quad(vc, p, -h, y0, h, h, y0, h, h, y1, h, -h, y1, h, 0, 2 * T, v1, 0, 0, 0, 1, -1, light, overlay);
        quad(vc, p, h, y0, h, h, y0, -h, h, y1, -h, h, y1, h, 2 * T, 4 * T, v1, 0, 1, 0, 0, -1, light, overlay);
        quad(vc, p, h, y0, -h, -h, y0, -h, -h, y1, -h, h, y1, -h, 4 * T, 6 * T, v1, 0, 0, 0, -1, -1, light, overlay);
        quad(vc, p, -h, y0, -h, -h, y0, h, -h, y1, h, -h, y1, -h, 6 * T, 8 * T, v1, 0, -1, 0, 0, -1, light, overlay);
        quad(vc, p, -h, y1, h, h, y1, h, h, y1, -h, -h, y1, -h, 8 * T, 10 * T, 2 * T, 0, 0, 1, 0, -1, light, overlay);
        quad(vc, p, -h, y0, -h, h, y0, -h, h, y0, h, -h, y0, h, 8 * T, 10 * T, 2 * T, 0, 0, -1, 0, -1, light, overlay);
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

    // ---------------------------------------------------------------------------------------------------------------
    // the cloth

    /** A piece of cloth: {@code nu x nv} points, their place on the staff at rest (texels) and on the texture. */
    private record Cloth(int nu, int nv, float[] rest, float[] uv, boolean[] pin, int[] links, float starch) {}

    /**
     * Cloth laid out from a corner {@code o} along {@code a} (its length, {@code nu} points) and {@code b} (its width,
     * {@code nv} points), the texture's matching rectangle starting at ({@code tx}, {@code ty}) and running along u
     * with {@code a} (or along v when {@code alongV}); pinned where {@code pinA} (the first column) or else the first row.
     */
    private static Cloth cloth(int nu, int nv, float[] o, float[] a, float[] b, int tx, int ty, float lenA, float lenB,
                               boolean alongV, boolean pinFirstColumn, float starch) {
        int n = nu * nv;
        float[] rest = new float[n * 3], uv = new float[n * 2];
        boolean[] pin = new boolean[n];
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                int k = j * nu + i;
                float s = (float) i / (nu - 1), t = (float) j / (nv - 1);
                for (int c = 0; c < 3; c++) rest[k * 3 + c] = o[c] + a[c] * s * lenA + b[c] * t * lenB;
                uv[k * 2] = (tx + (alongV ? t * lenB : s * lenA)) * T;
                uv[k * 2 + 1] = (ty + (alongV ? s * lenA : t * lenB)) * T;
                pin[k] = pinFirstColumn ? i == 0 : j == 0;
            }
        }
        List<Integer> l = new ArrayList<>();
        for (int j = 0; j < nv; j++) {
            for (int i = 0; i < nu; i++) {
                int k = j * nu + i;
                if (i + 1 < nu) { l.add(k); l.add(k + 1); }
                if (j + 1 < nv) { l.add(k); l.add(k + nu); }
                if (i + 1 < nu && j + 1 < nv) { l.add(k); l.add(k + nu + 1); l.add(k + 1); l.add(k + nu); }
                if (i + 2 < nu) { l.add(k); l.add(k + 2); }
                if (j + 2 < nv) { l.add(k); l.add(k + 2 * nu); }
            }
        }
        return new Cloth(nu, nv, rest, uv, pin, l.stream().mapToInt(Integer::intValue).toArray(), starch);
    }

    private static float[] dir(float deg) {
        float r = deg * Mth.DEG_TO_RAD;
        return new float[]{Mth.cos(r), Mth.sin(r), 0};
    }

    @SuppressWarnings("unchecked")
    private static final List<Cloth>[] CLOTHS = new List[]{
            // 1: a swallowtail banner off the staff under the spear's collar, along u from the staff
            List.of(cloth(11, 3, new float[]{1, 23, 0}, dir(-4), new float[]{0, -1, 0}, 0, 32, 20, 8, false, true, 0.05f)),
            // 2: two long ribbons tied under the ring, falling away to the side and behind (the ribbon runs along v)
            List.of(cloth(15, 2, new float[]{1, 25, 0.2f}, dir(-28), new float[]{0.47f, 0.88f, 0}, 24, 32, 28, 3, true, true, 0.035f),
                    cloth(15, 2, new float[]{1, 24, -0.4f}, new float[]{0.72f, -0.62f, -0.31f}, new float[]{0.62f, 0.78f, 0}, 24, 32, 28, 3, true, true, 0.035f)),
            // 3: a banner hung from the crossbar, in front of the staff, its top along the bar
            List.of(cloth(4, 10, new float[]{-6, 23, 1.5f}, new float[]{1, 0, 0}, new float[]{0, -1, 0}, 32, 32, 12, 18, false, false, 0.06f)),
    };

    private static final class Sim {
        double[] x, xp, w, wp;
        double t = Double.NaN;
        Cloth cloth;
    }

    private static final Map<LivingEntity, Sim[]> SIMS = new WeakHashMap<>();

    /** Gravity on the cloth, the air's pull, the starch toward its shape: per tick and tick squared, in blocks. */
    private static final double GRAVITY = 0.012, DRAG = 0.35, STEP = 0.25;

    private static void cloth(VertexConsumer vc, PoseStack.Pose p, Cloth c, LivingEntity who, int slot, boolean firstPerson,
                              double time, float unfurled, int tint, int light, int overlay) {
        int n = c.nu * c.nv;
        float[] rest = c.rest.clone();
        if (unfurled < 1) {
            // furled back toward where it is pinned while the pennant recovers
            for (int k = 0; k < n; k++) {
                int k0 = c.pin[k] ? k : (c.pin[(k / c.nu) * c.nu] ? (k / c.nu) * c.nu : k % c.nu);
                for (int d = 0; d < 3; d++) rest[k * 3 + d] = c.rest[k0 * 3 + d] + (c.rest[k * 3 + d] - c.rest[k0 * 3 + d]) * unfurled;
            }
        }
        float[] at = rest;
        Sim s = sim(c, who, slot);
        if (s != null) {
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Matrix4f m = new Matrix4f(p.pose());
            Quaternionf q = firstPerson ? new Quaternionf(cam.rotation()) : new Quaternionf();
            Vec3 cp = cam.getPosition();
            double[] w = new double[n * 3];
            Vector3f v = new Vector3f();
            for (int k = 0; k < n; k++) {
                m.transformPosition(rest[k * 3], rest[k * 3 + 1], rest[k * 3 + 2], v);
                q.transform(v);
                w[k * 3] = v.x + cp.x; w[k * 3 + 1] = v.y + cp.y; w[k * 3 + 2] = v.z + cp.z;
            }
            // a pennant drawn away from its holder (the inventory's figure, a preview) keeps its shape
            double dx = w[0] - who.getX(), dy = w[1] - who.getY() - who.getBbHeight() / 2, dz = w[2] - who.getZ();
            if (dx * dx + dy * dy + dz * dz < 16) {
                step(s, w, wind(who, time), time);
                Matrix4f inv = new Matrix4f(m).invert();
                Quaternionf qi = new Quaternionf(q).conjugate();
                at = new float[n * 3];
                for (int k = 0; k < n; k++) {
                    v.set((float) (s.x[k * 3] - cp.x), (float) (s.x[k * 3 + 1] - cp.y), (float) (s.x[k * 3 + 2] - cp.z));
                    qi.transform(v);
                    inv.transformPosition(v);
                    at[k * 3] = v.x; at[k * 3 + 1] = v.y; at[k * 3 + 2] = v.z;
                }
            }
        }
        for (int j = 0; j + 1 < c.nv; j++) {
            for (int i = 0; i + 1 < c.nu; i++) {
                int a = j * c.nu + i, b = a + 1, d = a + c.nu, e = d + 1;
                float ux = at[b * 3] - at[a * 3], uy = at[b * 3 + 1] - at[a * 3 + 1], uz = at[b * 3 + 2] - at[a * 3 + 2];
                float wx = at[d * 3] - at[a * 3], wy = at[d * 3 + 1] - at[a * 3 + 1], wz = at[d * 3 + 2] - at[a * 3 + 2];
                float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
                float l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1e-6f) { nx = 0; ny = 0; nz = 1; } else { nx /= l; ny /= l; nz /= l; }
                // facing up or toward the light the same from both sides
                if (nz < 0) { nx = -nx; ny = -ny; nz = -nz; }
                vertex(vc, p, at, c.uv, a, nx, ny, nz, tint, light, overlay);
                vertex(vc, p, at, c.uv, d, nx, ny, nz, tint, light, overlay);
                vertex(vc, p, at, c.uv, e, nx, ny, nz, tint, light, overlay);
                vertex(vc, p, at, c.uv, b, nx, ny, nz, tint, light, overlay);
            }
        }
    }

    private static Sim sim(Cloth c, LivingEntity who, int slot) {
        if (who == null) return null;
        Sim[] all = SIMS.computeIfAbsent(who, k -> new Sim[16]);
        if (all[slot] == null || all[slot].cloth != c) {
            all[slot] = new Sim();
            all[slot].cloth = c;
        }
        return all[slot];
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
        return new double[]{wx * 0.12 * gust, 0, wz * 0.12 * gust};
    }

    /** Moves the cloth on to {@code time}: verlet steps of a quarter tick, the pinned points led along the staff. */
    private static void step(Sim s, double[] w, double[] wind, double time) {
        Cloth c = s.cloth;
        int n = c.nu * c.nv;
        if (s.x == null || Double.isNaN(s.t) || time < s.t || time - s.t > 10 || far(s.x, w)) {
            s.x = w.clone(); s.xp = w.clone(); s.wp = w.clone(); s.t = time;
            return;
        }
        double span = time - s.t;
        int steps = (int) Math.min(12, Math.ceil(span / STEP));
        if (steps <= 0) return;
        double h = span / steps;
        double[] r = new double[n * 3], len = new double[c.links.length / 2];
        for (int i = 0; i < len.length; i++) {
            int a = c.links[i * 2], b = c.links[i * 2 + 1];
            len[i] = dist(w, a, w, b);
        }
        for (int st = 1; st <= steps; st++) {
            double f = (double) st / steps;
            for (int k = 0; k < n * 3; k++) r[k] = s.wp[k] + (w[k] - s.wp[k]) * f;
            for (int k = 0; k < n; k++) {
                if (c.pin[k]) {
                    for (int d = 0; d < 3; d++) { s.xp[k * 3 + d] = s.x[k * 3 + d]; s.x[k * 3 + d] = r[k * 3 + d]; }
                    continue;
                }
                for (int d = 0; d < 3; d++) {
                    int i = k * 3 + d;
                    double vel = (s.x[i] - s.xp[i]) / h;
                    double acc = DRAG * (wind[d] - vel) + c.starch * (r[i] - s.x[i]) - (d == 1 ? GRAVITY : 0);
                    double nx = s.x[i] + vel * h + acc * h * h;
                    s.xp[i] = s.x[i];
                    s.x[i] = nx;
                }
            }
            for (int it = 0; it < 4; it++) {
                for (int i = 0; i < len.length; i++) {
                    int a = c.links[i * 2], b = c.links[i * 2 + 1];
                    double d = dist(s.x, a, s.x, b);
                    if (d < 1e-9) continue;
                    double wa = c.pin[a] ? 0 : 1, wb = c.pin[b] ? 0 : 1;
                    if (wa + wb == 0) continue;
                    double k = (d - len[i]) / d / (wa + wb);
                    for (int e = 0; e < 3; e++) {
                        double delta = (s.x[b * 3 + e] - s.x[a * 3 + e]) * k;
                        s.x[a * 3 + e] += delta * wa;
                        s.x[b * 3 + e] -= delta * wb;
                    }
                }
            }
        }
        s.wp = w.clone();
        s.t = time;
    }

    private static boolean far(double[] x, double[] w) {
        return Math.abs(x[0] - w[0]) + Math.abs(x[1] - w[1]) + Math.abs(x[2] - w[2]) > 3;
    }

    private static double dist(double[] p, int a, double[] q, int b) {
        double dx = p[a * 3] - q[b * 3], dy = p[a * 3 + 1] - q[b * 3 + 1], dz = p[a * 3 + 2] - q[b * 3 + 2];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float[] at, float[] uv, int k, float nx, float ny, float nz,
                               int color, int light, int overlay) {
        vc.addVertex(p, at[k * 3], at[k * 3 + 1], at[k * 3 + 2]).setColor(color).setUv(uv[k * 2], uv[k * 2 + 1])
                .setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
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
