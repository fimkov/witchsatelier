package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.client.ClientPlatform;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.windowway.FarRegion;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The magic round the far window of a Windowway, drawn into its far side. Glyph glow, spell visuals and particles are
 * not blocks, so the far side's meshes do not hold them: whatever draws them where they are draws them a second time
 * here, for an eye carried out of the far window ({@link #eye()}, {@link #camera()}), into {@link #buffers()}. Those
 * turn what they are given round into the space behind the near disc; the card keeps it inside the opening, as it
 * keeps the far side's own faces. Particles are drawn by the particle engine itself, each whole or not at all.
 */
public final class FarLook {
    /** Something drawn round the far window as well as where it is. */
    public interface Layer {
        void draw(FarLook look);
    }

    private static final List<Layer> LAYERS = new ArrayList<>();
    private static final boolean PARTICLES = !System.getProperty("witchsatelier.fxoff", "").contains("farparticles");
    private static boolean particlesFailed;

    /** Adds a layer drawn into every far side drawn from this client's own level. */
    public static void add(Layer layer) {
        LAYERS.add(layer);
    }

    private final PortalFrame near, far;
    private final Vec3 eye;
    private final PortalCamera camera;
    private final float partialTick;
    private final Clipped buffers;

    private FarLook(PortalFrame near, PortalFrame far, Vec3 eye, PortalCamera camera, float partialTick, Clipped buffers) {
        this.near = near;
        this.far = far;
        this.eye = eye;
        this.camera = camera;
        this.partialTick = partialTick;
        this.buffers = buffers;
    }

    /** Where the eye stands for this drawing: the eye here, carried out of the far window. Draw relative to it. */
    public Vec3 eye() {
        return eye;
    }

    /** The camera of that eye, for whatever turns to face it. */
    public Camera camera() {
        return camera;
    }

    public float partialTick() {
        return partialTick;
    }

    /** Buffers that carry what is drawn into them (relative to {@link #eye()}, with no pose) through the pair. */
    public MultiBufferSource.BufferSource buffers() {
        return buffers;
    }

    /** The window looked out of. */
    public PortalFrame far() {
        return far;
    }

    /** Whether a point may show in this far side: near enough to the far window, and in front of it. */
    public boolean shows(Vec3 p) {
        return shows(far, p);
    }

    static boolean shows(PortalFrame far, Vec3 p) {
        double reach = FarRegion.RADIUS + 2;
        return p.distanceToSqr(far.center()) <= reach * reach && far.side(p) > -0.5;
    }

    /** Whether a point lies on the far window's own disc, where the wall is open: the window's glyph, say. */
    public boolean onWindow(Vec3 p) {
        return Math.abs(far.side(p)) < 0.2 && far.inPlane(p) < far.discRadius();
    }

    /**
     * Whether ink lies on the far window's own disc: on the wall the far side is seen out of, which is open there. It
     * would lie over the opening here, as if on glass.
     */
    public boolean hidesInk(SurfacePlane plane, double[] uv, int n) {
        double r = far.discRadius();
        for (int i = 0; i < n; i++) {
            Vec3 q = com.fimkov.witchsatelier.client.GlyphRenderer.seen(plane, uv[i * 2], uv[i * 2 + 1], 0);
            if (Math.abs(far.side(q)) < 0.1 && far.inPlane(q) < r) return true;
        }
        return false;
    }

    // ---- the pass ---------------------------------------------------------------------------------------------

    private static final PortalCamera THROUGH = new PortalCamera();
    private static Clipped clipped;

    /**
     * Draws every layer, and the particles, into the far side of {@code near}: {@code cone} is the opening as the far
     * side's faces were cut to it, {@code cam} the eye here and {@code look} its turn.
     */
    static void draw(PortalFrame near, PortalFrame far, FarSide.Cone cone, Vec3 cam, Quaternionf look, float pt, MultiBufferSource.BufferSource real) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (LAYERS.isEmpty() && !PARTICLES)) return;
        Vec3 eye = PortalFrame.mapPoint(near, far, cam);
        Quaternionf turn = PortalFrame.rotation(near, far).mul(new Quaternionf(look));
        THROUGH.setup(mc.level, mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity(), true, false, pt);
        THROUGH.place(eye, turn);
        Matrix3f rot = rotation(far, near);
        if (clipped == null) clipped = new Clipped();
        clipped.begin(real, rot, cone);
        FarLook pass = new FarLook(near, far, eye, THROUGH, pt, clipped);
        try {
            for (int i = 0; i < LAYERS.size(); i++) {
                long started = System.nanoTime();
                try {
                    LAYERS.get(i).draw(pass);
                } catch (Throwable t) {
                    WitchsAtelier.LOGGER.debug("far side layer failed", t);
                }
                if (i < spent.length - 1) spent[i] += System.nanoTime() - started;
            }
            clipped.endBatch();
        } finally {
            clipped.end();
        }
        long started = System.nanoTime();
        if (PARTICLES && !particlesFailed && com.fimkov.witchsatelier.config.ClientConfig.farParticles()) particles(mc, near, far, cone, cam, rot, pt);
        spent[spent.length - 1] += System.nanoTime() - started;
    }

    /** For the dev checks: what each layer, and the particles last, took since they last asked. */
    private static final long[] spent = new long[4];

    static String stats() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < spent.length; i++) {
            out.append(i == 0 ? "" : "/").append(String.format("%.2f", spent[i] / 1e6));
            spent[i] = 0;
        }
        return out.toString();
    }

    /** The turn that carries directions on the far side to the near side. */
    static Matrix3f rotation(PortalFrame far, PortalFrame near) {
        Vec3 x = PortalFrame.mapDir(far, near, new Vec3(1, 0, 0)), y = PortalFrame.mapDir(far, near, new Vec3(0, 1, 0)),
                z = PortalFrame.mapDir(far, near, new Vec3(0, 0, 1));
        return new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z),
                new Vector3f((float) z.x, (float) z.y, (float) z.z));
    }

    /**
     * The particles round the far window, by the particle engine itself, for the eye carried out of the far window and
     * turned back round on the way to the screen. Each one is drawn whole, if any of it shows through the opening; the
     * wall round the disc hides what sticks out past its rim.
     */
    /** At most this many particles are drawn into one far side a frame. */
    private static final int MAX_PARTICLES = 384;

    private static void particles(Minecraft mc, PortalFrame near, PortalFrame far, FarSide.Cone cone, Vec3 cam, Matrix3f rot, float pt) {
        int[] left = {MAX_PARTICLES};
        Frustum through = new Frustum(new Matrix4f(), new Matrix4f()) {
            @Override
            public boolean isVisible(AABB box) {
                if (left[0] <= 0) return false;
                Vec3 c = box.getCenter();
                if (!Double.isFinite(c.x) || !Double.isFinite(c.y) || !Double.isFinite(c.z) || !shows(far, c)) return false;
                // the ball round the particle, carried through: the card keeps what shows of it inside the disc
                Vec3 m = PortalFrame.mapPoint(far, near, c);
                float r = (float) Math.min(4, box.getSize() * 0.87 + 0.05);
                if (!cone.touchesSphere((float) (m.x - cam.x), (float) (m.y - cam.y), (float) (m.z - cam.z), r)) return false;
                left[0]--;
                return true;
            }
        };
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(new Matrix4f(rot));
        RenderSystem.applyModelViewMatrix();
        try {
            ClientPlatform.INSTANCE.particles(mc.gameRenderer.lightTexture(), THROUGH, pt, through);
        } catch (Throwable t) {
            particlesFailed = true;
            WitchsAtelier.LOGGER.warn("windowway far side particles failed; they stay off", t);
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** Buffers that turn quads round through the pair and hand them on; the card keeps them inside the opening. */
    private static final class Clipped extends MultiBufferSource.BufferSource {
        private MultiBufferSource.BufferSource real;
        private Matrix3f rot;
        private FarSide.Cone cone;
        private final Map<RenderType, Clipper> open = new LinkedHashMap<>();

        Clipped() {
            super(new ByteBufferBuilder(256), new LinkedHashMap<>());
        }

        void begin(MultiBufferSource.BufferSource real, Matrix3f rot, FarSide.Cone cone) {
            this.real = real;
            this.rot = rot;
            this.cone = cone;
            open.clear();
        }

        void end() {
            open.clear();
            real = null;
        }

        private void flush() {
            for (Clipper c : open.values()) c.flush();
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            flush();
            // only quads can be cut here; anything else stays on its own side
            if (type.mode() != VertexFormat.Mode.QUADS) return Clipper.NOWHERE;
            VertexConsumer target = real.getBuffer(type);
            Clipper c = open.get(type);
            if (c == null || c.out != target) {
                c = new Clipper(target, rot, cone);
                open.put(type, c);
            }
            return c;
        }

        @Override
        public void endLastBatch() {
            flush();
            real.endLastBatch();
        }

        @Override
        public void endBatch() {
            flush();
            real.endBatch();
        }

        @Override
        public void endBatch(RenderType type) {
            flush();
            real.endBatch(type);
        }
    }

    /**
     * Takes quads drawn on the far side relative to the far eye, turns them round into the near side (where they are then
     * relative to the eye here) and hands on what of them lies inside the opening (the card cuts it at the rim).
     */
    static final class Clipper implements VertexConsumer {
        static final int S = FarSide.STRIDE;
        /** Takes whatever cannot be drawn through a window, and drops it. */
        static final VertexConsumer NOWHERE = new Clipper(null, new Matrix3f(), null);

        final VertexConsumer out;
        private final Matrix3f rot;
        private final FarSide.Cone cone;
        private final float[] quad = new float[4 * S];
        private final Vector3f v = new Vector3f();
        private int held, at, overlay = OverlayTexture.NO_OVERLAY;

        Clipper(VertexConsumer out, Matrix3f rot, FarSide.Cone cone) {
            this.out = out;
            this.rot = rot;
            this.cone = cone;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (held == 4) quad();
            at = held++ * S;
            rot.transform(x, y, z, v);
            quad[at] = v.x; quad[at + 1] = v.y; quad[at + 2] = v.z;
            quad[at + 3] = Float.intBitsToFloat(0xFFFFFFFF);
            quad[at + 4] = 0; quad[at + 5] = 0;
            quad[at + 6] = Float.intBitsToFloat(LightTexture.FULL_BRIGHT);
            quad[at + 7] = 0; quad[at + 8] = 1; quad[at + 9] = 0;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            quad[at + 3] = Float.intBitsToFloat((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            quad[at + 4] = u;
            quad[at + 5] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            overlay = (v & 0xFFFF) << 16 | (u & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            quad[at + 6] = Float.intBitsToFloat((v & 0xFFFF) << 16 | (u & 0xFFFF));
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            rot.transform(x, y, z, v);
            quad[at + 7] = v.x; quad[at + 8] = v.y; quad[at + 9] = v.z;
            return this;
        }

        /** Hands on the quad held, if it is whole. */
        void flush() {
            if (held == 4) quad();
            held = 0;
        }

        private void quad() {
            held = 0;
            if (out == null) return;
            // what lies wholly outside the opening is left out; the card keeps the rest inside the disc
            if (cone.classifyQuad(quad, 0, 0, 0, 0) < 0) return;
            for (int i = 0; i < 4; i++) emit(quad, i * S);
        }

        private void emit(float[] d, int i) {
            int color = Float.floatToRawIntBits(d[i + 3]);
            int light = Float.floatToRawIntBits(d[i + 6]);
            out.addVertex(d[i], d[i + 1], d[i + 2])
                    .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255)
                    .setUv(d[i + 4], d[i + 5])
                    .setUv1(overlay & 0xFFFF, overlay >>> 16)
                    .setUv2(light & 0xFFFF, light >>> 16)
                    .setNormal(d[i + 7], d[i + 8], d[i + 9]);
        }
    }
}
