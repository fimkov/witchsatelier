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

        ps.pushPose();
        // drawn in code, so the left hand needs its own mirror: the display transform only mirrors a model's pose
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
        if (!ctx.firstPerson() && holder instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity knight) {
            // a knight holds it upright at its side whatever its arm does (most of the way: a little of the arm's
            // swing shows), except when it points the pennant to bind; and it stands taller than they do
            float bind = Mth.clamp(KnightMotion.of(knight).pos[KnightMotion.BIND], 0, 1);
            upright(ps, 0.8f * (1 - bind));
            ps.translate(0, 0.1, 0);
            ps.scale(1.15f, 1.15f, 1.15f);
            ps.translate(0, -0.1, 0);
        }
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEX));
        PoseStack.Pose pose = ps.last();
        staff(vc, pose, -7, 24, light, overlay);
        // the ring at the foot, and the finial
        extrude(vc, pose, 16, 14, 5, 5, -2.5f, -12, 1, light, overlay);
        switch (st) {
            case 1 -> {
                extrude(vc, pose, 16, 0, 7, 11, -3.5f, 24, 1, light, overlay);
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(90));
                extrude(vc, ps.last(), 16, 0, 7, 11, -3.5f, 24, 1, light, overlay);
                ps.popPose();
            }
            case 2 -> extrude(vc, pose, 24, 0, 9, 13, -4.5f, 22, 1, light, overlay);
            default -> extrude(vc, pose, 34, 0, 13, 7, -6.5f, 20, 2, light, overlay);
        }

        if (unfurled > 0.04f) {
            DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
            int tint = dyed == null ? -1 : 0xFF000000 | dyed.rgb();
            int slot = (ctx.firstPerson() ? 2 : 0) + (left ? 1 : 0);
            LivingEntity who = ctx.firstPerson() ? mc.player : holder;
            List<Cloth> cloths = CLOTHS[st - 1];
            for (int i = 0; i < cloths.size(); i++)
                cloth(vc, pose, cloths.get(i), who, slot * 4 + i, ctx.firstPerson(), time, unfurled, tint, light, overlay);
        }
        ps.popPose();
    }

    /**
     * Turns the staff toward the world's up about its grip, by {@code amount} (0 to 1). In third person the pose is in
     * world axes about the camera, so the staff's direction there is its direction in the world.
     */
    private static void upright(PoseStack ps, float amount) {
        if (amount <= 0) return;
        PoseStack.Pose p = ps.last();
        Vector3f grip = p.pose().transformPosition(0, 0.1f, 0, new Vector3f());
        Vector3f dir = p.pose().transformDirection(0, 1, 0, new Vector3f());
        if (dir.lengthSquared() < 1e-8f) return;
        dir.normalize();
        Quaternionf q = new Quaternionf().rotationTo(dir, new Vector3f(0, 1, 0));
        q = new Quaternionf().slerp(q, amount);
        Matrix4f turn = new Matrix4f().translation(grip).rotate(q).translate(-grip.x, -grip.y, -grip.z);
        p.pose().mulLocal(turn);
        p.normal().mulLocal(new org.joml.Matrix3f().set(q));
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
