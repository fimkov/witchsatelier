package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Ink in the world kept on the graphics card, per stroke: its lines (and those of its glow) are built once and drawn
 * again every frame (from the graphics card in the eye's own view, else copied into the frame's buffer); the colour of a
 * breathing or pulsing stroke is given at draw time. Worn ink keeps its smears and drips built in, rebuilt when it wears
 * further. Ink on ships, lighting up, and worn ink that shines are worked out per frame as before.
 */
final class InkMeshes {
    private InkMeshes() {}

    /** Builds a layer's quads into {@code out} (positions relative to {@code origin}, identity pose). */
    interface Build {
        void build(VertexConsumer out, Matrix4f identity, Vec3 origin);
    }

    private static final class Kept {
        final Map<Long, InkMesh> layers = new java.util.HashMap<>();
        InkMesh worn;
        long wornKey;
        long lastUsed;

        void close() {
            for (InkMesh m : layers.values()) if (m != null) m.close();
            layers.clear();
            if (worn != null) worn.close();
            worn = null;
        }
    }

    private static final Map<double[], Kept> KEPT = new IdentityHashMap<>();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static long frame;

    private record Draw(InkMesh mesh, int argb, boolean under) {}

    private static final List<Draw> DRAWS = new ArrayList<>();

    /** Where this frame's kept ink goes: queued for the graphics card ({@code card}), or copied into {@code vc}. */
    record Out(VertexConsumer vc, Matrix4f pose, Vec3 cam, boolean card) {}

    /**
     * A layer of a stroke (by width and lift), white, drawn this frame in {@code argb}; on the card, {@code under}
     * draws before the rest.
     */
    static void layer(Out out, double[] uv, Vec3 origin, float width, double offset, int argb, boolean under, Build build) {
        Kept k = kept(uv);
        long key = ((long) Float.floatToIntBits(width) << 32) ^ Double.doubleToLongBits(offset);
        InkMesh m = k.layers.get(key);
        if (m == null && !k.layers.containsKey(key)) {
            k.layers.put(key, m = make(origin, build));
        }
        if (m != null) put(out, m, argb, under);
    }

    /** A worn stroke's lines with their own colours, rebuilt when {@code key} (its wear and colour) changes. */
    static void worn(Out out, double[] uv, Vec3 origin, long key, Build build) {
        Kept k = kept(uv);
        if (k.worn == null || k.wornKey != key) {
            if (k.worn != null) k.worn.close();
            k.worn = make(origin, build);
            k.wornKey = key;
        }
        if (k.worn != null) put(out, k.worn, 0xFFFFFFFF, false);
    }

    private static void put(Out out, InkMesh m, int argb, boolean under) {
        if (!out.card()) {
            m.emit(out.vc(), out.pose(), (float) (m.ox - out.cam().x), (float) (m.oy - out.cam().y), (float) (m.oz - out.cam().z), argb);
        } else if (argb >>> 24 != 0) {
            // (fully clear per-frame quads were thrown away by the shader, depth and all)
            DRAWS.add(new Draw(m, argb, under));
        }
    }

    private static Kept kept(double[] uv) {
        Kept k = KEPT.get(uv);
        if (k == null) KEPT.put(uv, k = new Kept());
        k.lastUsed = frame;
        return k;
    }

    private static InkMesh make(Vec3 origin, Build build) {
        InkMesh.Builder b = InkMesh.builder(origin.x, origin.y, origin.z);
        build.build(b, IDENTITY, origin);
        return b.finish();
    }

    private static final Matrix4f MV = new Matrix4f();

    /** Draws this frame's kept ink: glows first, then the lines over them, as the sorted per-frame quads came out. */
    static void draw(Matrix4f pose, Vec3 cam) {
        if (DRAWS.isEmpty()) return;
        try {
            MV.set(RenderSystem.getModelViewMatrix()).mul(pose);
            Matrix4f proj = RenderSystem.getProjectionMatrix();
            InkMesh.begin();
            try {
                for (int pass = 0; pass < 2; pass++) {
                    for (Draw d : DRAWS) {
                        if (d.under() != (pass == 0)) continue;
                        InkMesh m = d.mesh();
                        m.draw(MV, proj, (float) (m.ox - cam.x), (float) (m.oy - cam.y), (float) (m.oz - cam.z), d.argb());
                    }
                }
            } finally {
                InkMesh.end();
            }
        } finally {
            DRAWS.clear();
        }
    }

    static void endFrame() {
        DRAWS.clear();
        frame++;
        if ((frame & 255) == 0) {
            Iterator<Kept> it = KEPT.values().iterator();
            while (it.hasNext()) {
                Kept k = it.next();
                if (frame - k.lastUsed > 600) {
                    k.close();
                    it.remove();
                }
            }
        }
    }
}
