package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.CloudBlockEntity;
import com.fimkov.witchsatelier.spell.CloudBed;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws Tetia's Cloud as the anime does: solid plump lobes in cream with an ochre underside and a thin brown line round
 * each, the line being the same lobe a little larger, turned inside out. Everything it does is done to the lobes: they
 * spring up from the middle, breathe one after another, give way under a body and shrink off when the cloud thins.
 */
public final class CloudRenderer implements BlockEntityRenderer<CloudBlockEntity> {
    static final RenderType SKIN = RenderType.entitySolid(
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/tetias_cloud.png"));

    /** A ball of unit size, its top first; corners run round it in rows. */
    static final class Ball {
        final int round, rows;
        final float[] x, y, z;
        /** The way each patch faces. */
        final float[] qx, qy, qz;
        /** How far, as a cosine, a patch's corners may face from its middle, with something over for lumps and dents. */
        final float slack;
        /** Warmer the lower a corner is, as light sinks between the lobes. */
        final int[] tint;

        Ball(int round, int rows) {
            this.round = round;
            this.rows = rows;
            int n = (round + 1) * (rows + 1);
            x = new float[n];
            y = new float[n];
            z = new float[n];
            for (int i = 0; i <= rows; i++) for (int j = 0; j <= round; j++) {
                double t = Math.PI * i / rows, a = 2 * Math.PI * (j % round) / round;
                int v = i * (round + 1) + j;
                x[v] = (float) (Math.sin(t) * Math.cos(a));
                y[v] = (float) Math.cos(t);
                z[v] = (float) (Math.sin(t) * Math.sin(a));
            }
            qx = new float[quads()];
            qy = new float[quads()];
            qz = new float[quads()];
            for (int q = 0; q < quads(); q++) {
                double t = Math.PI * (q / round + 0.5) / rows, a = 2 * Math.PI * (q % round + 0.5) / round;
                qx[q] = (float) (Math.sin(t) * Math.cos(a));
                qy[q] = (float) Math.cos(t);
                qz[q] = (float) (Math.sin(t) * Math.sin(a));
            }
            tint = new int[n];
            for (int v = 0; v < n; v++) {
                float low = Mth.clamp((0.72f - y[v]) * 1.1f, 0, 1);
                tint[v] = 0xFFFF0000 | (int) (255 - 13 * low) << 8 | (int) (255 - 34 * low);
            }
            slack = (float) (Math.PI / rows) * 0.6f + 0.2f;
        }

        int quads() { return round * rows; }

        /** Corner {@code c} of patch {@code q}, in the order that faces out. */
        int corner(int q, int c) {
            int i = q / round + (c >= 2 ? 1 : 0), j = q % round + (c == 1 || c == 2 ? 1 : 0);
            return i * (round + 1) + j;
        }
    }

    static final Ball[] FINE = {new Ball(20, 11), new Ball(10, 7), new Ball(7, 5)};
    private static final int LINE = 0xFFFFFFFF;
    /** A plain brown spot of the texture. */
    private static final float LINE_U = 96 / 128f, LINE_V = 64 / 128f;

    private final float[] px = new float[21 * 12], py = new float[21 * 12], pz = new float[21 * 12];
    private int[] tint = new int[21 * 12];

    private CloudRenderer() {}

    public CloudRenderer(BlockEntityRendererProvider.Context ctx) {
        CloudLook.init();
    }

    @Override
    public AABB getRenderBoundingBox(CloudBlockEntity be) {
        double r = be.radius() + 1.2;
        return new AABB(-r, -0.6, -r, r, 3, r).move(be.centre()).move(Vec3.atLowerCornerOf(be.getBlockPos()));
    }

    @Override
    public int getViewDistance() {
        return 112;
    }

    /** From 0 to 1 with a little over and back, {@code t} in ticks. */
    private static float sprung(float t) {
        if (t <= 0) return 0;
        double z = 0.52, w = 0.3, d = w * Math.sqrt(1 - z * z);
        return (float) (1 - Math.exp(-z * w * t) * (Math.cos(d * t) + z * w / d * Math.sin(d * t)));
    }

    @Override
    public void render(CloudBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || !(be.look() instanceof CloudLook look) || look.lobes.isEmpty()) return;
        BlockPos o = be.getBlockPos();
        Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float ex = (float) (cam.x - o.getX()), ey = (float) (cam.y - o.getY()), ez = (float) (cam.z - o.getZ());
        float age = level.getGameTime() - be.since() + partial;
        boolean thin = be.phase() == CloudBlockEntity.THINNING, still = !thin && age > 70;
        float time = (float) ((level.getGameTime() + (be.seed() & 1023)) % 7200) + partial;
        float brush = Mth.lerp(partial, look.brushWas, look.brush);
        Matrix4f m = pose.last().pose();
        float away = Mth.sqrt((ex - look.midX) * (ex - look.midX) + (ey - look.midY) * (ey - look.midY) + (ez - look.midZ) * (ez - look.midZ)) - look.reach;
        // close by, each lobe breathes by itself; further off the cloud breathes as one, and rests on the graphics card
        float close = Mth.clamp((13 - away) / 4, 0, 1), whole = 1 + 0.014f * (1 - close) * Mth.sin(time * Mth.TWO_PI / 90 - 1);
        if (still && close == 0 && brush == 0 && look.dents.isEmpty() && CloudMesh.draw(look, m, whole, away)) return;
        VertexConsumer out = buffers.getBuffer(SKIN);

        for (CloudLook.Lobe l : look.lobes) {
            float size = 1, flat = 1, up = 0, spread = 1;
            if (thin) {
                // it draws a breath, then goes from its rim inwards
                float t = Mth.clamp((age - 2 - (1 - l.away) * 7) / (CloudBed.THIN_TICKS - 11f), 0, 1);
                size = (1 - t * t * (3 - 2 * t)) * (1 + 0.07f * Mth.sin(Math.min(1, age / 8) * Mth.PI));
                flat = 1 - 0.25f * t;
                // drawn in as it shrinks, so it stays one cloud to the last and leaves no loose balls about
                float all = Mth.clamp((age - 2) / (CloudBed.THIN_TICKS - 4f), 0, 1);
                spread = 1 - 0.72f * all * all * (3 - 2 * all);
                up = -l.y * 0.35f * t + 0.12f * t * l.phase;
                if (size < 0.03f) continue;
            } else if (!still) {
                float s = sprung(age - l.away * 7 - l.phase * 4);
                size = s;
                // it rises a little ahead of its width, as something puffed up from below
                flat = 1 + 0.35f * (sprung(age - l.away * 7 - l.phase * 4 + 1.5f) - s);
                spread = 0.35f + 0.65f * sprung(age - l.away * 4);
                if (size < 0.03f) continue;
            }
            // slow breath, passing from the middle to the rim
            float breath = close == 0 ? 0 : close * Mth.sin(time * Mth.TWO_PI / 90 - l.away * 1.5f - l.phase * 0.9f);
            size *= 1 + 0.018f * breath;
            float cx = look.midX + (l.x - look.midX) * spread * whole, cz = look.midZ + (l.z - look.midZ) * spread * whole;
            size *= whole;
            float r = l.r * size, h = l.h * size * flat, cy = look.midY + (l.y - look.midY) * Math.min(1, size) + up + 0.014f * breath;
            if (brush > 0) {
                float dx = cx - look.brushX, dz = cz - look.brushZ, d = Mth.sqrt(dx * dx + dz * dz);
                float k = brush * Mth.clamp(1.7f - d, 0, 1);
                if (k > 0) {
                    float to = 0.35f * k / Math.max(0.2f, d);
                    cx += dx * to;
                    cz += dz * to;
                    r *= 1 - 0.95f * k;
                    h *= 1 - 0.95f * k;
                    cy -= (cy - look.midY) * 0.8f * k;
                    if (k > 0.97f) continue;
                }
            }
            float gone = Mth.sqrt((ex - cx) * (ex - cx) + (ey - cy) * (ey - cy) + (ez - cz) * (ez - cz));
            // by how large it looks
            int fine = gone < 13 * l.r ? 0 : gone < 38 * l.r ? 1 : 2;
            Ball b = FINE[fine];
            long[] seen = null;
            float line = gone > 72 ? 0 : (0.012f + 0.0021f * gone) * Math.min(1, size * 1.3f);
            // from inside a lobe its line would be a brown wall
            float a1 = (ex - cx) / (r + line + 0.08f), a2 = (ey - cy) / (h + line + 0.08f), a3 = (ez - cz) / (r + line + 0.08f);
            if (a1 * a1 + a2 * a2 + a3 * a3 < 1) line = 0;
            if (l.skin[fine] == null) look.work(l, fine);
            if (still && brush == 0) seen = l.seen[fine];
            // the eye as the lobe sees it, were it a unit ball: patches that face away are left out, and of the line's
            // shell all but the band that shows past the lobe's edge
            float cos = Mth.cos(l.turn * Mth.TWO_PI), sin = Mth.sin(l.turn * Mth.TWO_PI);
            float fx = (ex - cx) / r, fy = (ey - cy) / h, fz = (ez - cz) / r, far = Math.max(1, Mth.sqrt(fx * fx + fy * fy + fz * fz));
            float vx = (fx * cos + fz * sin) / far, vy = fy / far, vz = (-fx * sin + fz * cos) / far, edge = 1 / far;
            place(look, l.skin[fine], b, cx, cy, cz, r, h, partial);
            emit(out, m, b, seen, l.face, l.light, false, vx, vy, vz, edge - b.slack, 2);
            if (line > 0) {
                float a = line / r, b2 = line / h, in = 1 / (1 + Math.max(a, b2));
                grow(l.skin[fine], b, line);
                emit(out, m, b, seen, l.face, l.light, true, vx, vy, vz, edge - b.slack - Mth.sqrt(1 - in * in), edge + b.slack);
            }
        }
    }

    /** The cloud at rest, in one piece from the heart's corner, for {@link CloudMesh}. */
    static void rest(CloudLook look, VertexConsumer out, int fine, float line) {
        CloudRenderer me = new CloudRenderer();
        Matrix4f same = new Matrix4f();
        Ball b = FINE[fine];
        for (CloudLook.Lobe l : look.lobes) {
            if (l.skin[fine] == null) look.work(l, fine);
            me.place(look, l.skin[fine], b, l.x, l.y, l.z, l.r, l.h, 1);
            me.emit(out, same, b, l.seen[fine], l.face, l.light, false, 0, 0, 0, -1, 1);
            if (line <= 0) continue;
            me.grow(l.skin[fine], b, line);
            me.emit(out, same, b, l.seen[fine], l.face, l.light, true, 0, 0, 0, -1, 1);
        }
    }

    /** Moves the corners out by the line's width. */
    private void grow(float[] skin, Ball b, float line) {
        for (int v = 0, n = b.x.length; v < n; v++) {
            px[v] += skin[v * 3] * line;
            py[v] += skin[v * 3 + 1] * line;
            pz[v] += skin[v * 3 + 2] * line;
        }
    }

    /** Sets a lobe's corners where they are now, dents and all, and tints those that lie low between lobes. */
    private void place(CloudLook look, float[] skin, Ball b, float cx, float cy, float cz, float r, float h, float partial) {
        for (int v = 0, n = b.x.length; v < n; v++) {
            float x = cx + skin[v * 3] * r, y = cy + skin[v * 3 + 1] * h, z = cz + skin[v * 3 + 2] * r;
            tint[v] = b.tint[v];
            float over = y - look.midY;
            if (over > 0) for (CloudLook.Dent d : look.dents) {
                float deep = Mth.lerp(partial, d.was, d.depth);
                float dx = x - d.x, dz = z - d.z;
                float a = (dx * d.dirX + dz * d.dirZ) / d.along, c = (-dx * d.dirZ + dz * d.dirX) / d.wide, q = a * a + c * c;
                if (q > 9) continue;
                // hollow under the body, a soft swelling round it
                float e = (float) Math.exp(-q), ring = Mth.sqrt(q) - 1.65f;
                y -= deep * (e * 1.15f - 0.36f * (float) Math.exp(-ring * ring * 5)) * Math.min(1, over * 2.2f);
            }
            px[v] = x;
            py[v] = y;
            pz[v] = z;
        }
    }

    private void emit(VertexConsumer out, Matrix4f m, Ball b, long[] seen, int face, int light, boolean line,
                      float vx, float vy, float vz, float from, float to) {
        for (int q = 0, n = b.quads(); q < n; q++) {
            if (seen != null && (seen[q >> 6] >> (q & 63) & 1) == 0) continue;
            float faces = b.qx[q] * vx + b.qy[q] * vy + b.qz[q] * vz;
            if (faces < from || faces > to) continue;
            for (int k = 0; k < 4; k++) {
                int c = line ? 3 - k : k, v = b.corner(q, c);
                float x = px[v], y = py[v], z = pz[v];
                float wx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
                float wy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
                float wz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
                float u = line ? LINE_U : (q % b.round + (c == 1 || c == 2 ? 1 : 0)) / (float) b.round * 0.5f;
                float w = line ? LINE_V : (face + Mth.clamp((q / b.round + (c >= 2 ? 1 : 0)) / (float) b.rows, 0.002f, 0.998f)) * 0.25f;
                out.addVertex(wx, wy, wz, line ? LINE : tint[v], u, w, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
            }
        }
    }
}
