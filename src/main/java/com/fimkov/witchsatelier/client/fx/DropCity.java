package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * This very labyrinth as he shows it to her: its houses as plain small blocks, its pillars, and the same again on all sides as far as
 * one sees. In the colour lies no colour but how bright a face is: red seen along the roofs, blue for pillars; {@code drop_city}
 * makes gold of it.
 */
final class DropCity {
    private static final int N = LabyrinthPlan.SIZE;
    private VertexBuffer mesh;
    /** Over the middle of the city, clear of its roofs. */
    final Vector3f over;
    private final List<LabyrinthPlan.Box> boxes;
    private final List<LabyrinthPlan.Post> posts;
    /** It is put together beside the game and only carried to the card by it. */
    private final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 20);
    private final CompletableFuture<MeshData> work;
    private boolean taken;
    private BufferBuilder b;

    DropCity(List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts) {
        float roofs = 40, n = 0;
        this.boxes = boxes;
        this.posts = posts;
        for (LabyrinthPlan.Box x : boxes) if (x.tower() == 0) roofs += (x.roof() - roofs) / ++n;
        over = new Vector3f(N / 2f, roofs + 24, N / 2f);
        float r = roofs;
        work = CompletableFuture.supplyAsync(() -> build(r), Util.backgroundExecutor());
    }

    private MeshData build(float roofs) {
        b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int tx = -2; tx <= 2; tx++) for (int tz = -4; tz <= 1; tz++) {
            // every other one mirrored, so that street meets street
            boolean mx = (tx & 1) != 0, mz = (tz & 1) != 0;
            float ox = tx * N, oz = tz * N;
            int far = Math.max(Math.abs(tx), Math.abs(tz));
            face(ox, roofs - 13, oz, ox + N, roofs - 13, oz, ox + N, roofs - 13, oz + N, ox, roofs - 13, oz + N, 0.02f, 0.06f, 0);
            for (int i = 0; i < boxes.size(); i++) {
                LabyrinthPlan.Box x = boxes.get(i);
                float x0 = mx ? N - 1 - x.x1() : x.x0(), x1 = mx ? N - x.x0() : x.x1() + 1, z0 = mz ? N - 1 - x.z1() : x.z0(), z1 = mz ? N - x.z0() : x.z1() + 1;
                house(ox + x0, oz + z0, ox + x1, oz + z1, x.floor(), Math.min(x.roof(), over.y - 9), x.tower() != 0 ? 99 : far > 1 ? 11 : 4.6f, i * 31 + tx * 7 + tz * 131);
            }
            for (int i = 0; i < posts.size(); i++) {
                // far fewer than there are: between them one is to see into the light
                if (hash(i * 7 + tx * 13 + tz * 29, 11) < (far > 1 ? 0.88f : 0.70f)) continue;
                LabyrinthPlan.Post p = posts.get(i);
                float x = ox + (mx ? N - p.x() : p.x()), z = oz + (mz ? N - p.z() : p.z());
                // none in the eye, and none behind the two of them, who hang sixty off, but what the light has already taken
                float off = over.z - 60 - z;
                if (Math.abs(x - over.x) < (off < 0 ? 16 : 13 + 0.62f * off) && z > over.z - 290 && z < over.z + 60) continue;
                if (Math.hypot(x - over.x, z - over.z) < 34) continue;
                post(x, Math.min(p.from(), roofs), z, mx ? -p.leanX() : p.leanX(), mz ? -p.leanZ() : p.leanZ(), p.thick(), p.square() != 0);
            }
        }
        // those that frame the picture
        post(over.x + 15.5f, roofs, over.z - 72, -0.10f, 0.02f, 2.6f, false);
        post(over.x + 13.2f, roofs, over.z - 74, 0.03f, 0, 1.8f, false);
        post(over.x - 19, roofs, over.z - 72, 0.22f, 0.02f, 2.5f, false);
        return b.build();
    }

    /** Carries it to the card as soon as it is done; {@code now} waits for it. */
    void take(boolean now) {
        if (taken || !now && !work.isDone()) return;
        taken = true;
        MeshData data = work.join();
        if (data == null) return;
        mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(data);
        VertexBuffer.unbind();
        bytes.close();
    }

    void draw(Matrix4f view, Matrix4f lens) {
        take(true);
        if (mesh == null) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        mesh.bind();
        mesh.drawWithShader(view, lens, GameRenderer.getPositionColorShader());
        VertexBuffer.unbind();
    }

    void close() {
        if (mesh != null) mesh.close();
        mesh = null;
        if (taken) return;
        taken = true;
        work.whenComplete((data, bad) -> {
            if (data != null) data.close();
            bytes.close();
        });
    }

    private static float hash(int a, int c) {
        int h = a * 374761393 + c * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFFFF) / (float) 0x1000000;
    }

    /** One house as a cluster of small blocks of uneven height. */
    private void house(float x0, float z0, float x1, float z1, float floor, float roof, float cell, int seed) {
        int nx = Math.max(1, Math.round((x1 - x0) / cell)), nz = Math.max(1, Math.round((z1 - z0) / cell));
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
            int id = seed * 57 + i * 13 + k * 101;
            float gap = 0.35f + 0.5f * hash(id, 9), ax = Mth.lerp(i / (float) nx, x0, x1) + gap, bx = Mth.lerp((i + 1) / (float) nx, x0, x1) - gap, az = Mth.lerp(k / (float) nz, z0, z1) + gap, bz = Mth.lerp((k + 1) / (float) nz, z0, z1) - gap;
            float top = roof - 4.5f * hash(id, 1), low = Math.max(floor - 2, top - 14), tone = 0.02f + 0.16f * hash(id, 2), over = 0.42f + 0.55f * hash(id, 3);
            if (hash(id, 4) < 0.08f) over = 0.18f;
            face(ax, top, az, bx, top, az, bx, top, bz, ax, top, bz, tone, over, 0);
            // some walls catch the light along their upper edge
            side(ax, bz, bx, bz, low, top, hash(id, 5) < 0.66f, id + 1);
            boolean l = hash(id, 6) < 0.36f;
            side(ax, az, ax, bz, low, top, l, id + 2);
            side(bx, az, bx, bz, low, top, l, id + 3);
        }
    }

    private void side(float x0, float z0, float x1, float z1, float low, float top, boolean lit, int id) {
        float dark = 0.03f + 0.12f * hash(id, 7), band = lit ? 0.7f + 1.3f * hash(id, 8) : 0;
        if (lit) face(x0, top, z0, x1, top, z1, x1, top - band, z1, x0, top - band, z0, 0.62f + 0.36f * hash(id, 10), 0.5f, 0);
        face(x0, top - band, z0, x1, top - band, z1, x1, low, z1, x0, low, z0, dark, 0.07f, 0);
    }

    private void post(float x, float from, float z, float lx, float lz, float r, boolean square) {
        int n = square ? 4 : 12;
        float high = 330, foot = from - 14;
        for (int i = 0; i < n; i++) {
            float a = (i + 0.5f) * Mth.TWO_PI / n, c = (i + 1.5f) * Mth.TWO_PI / n, q = square ? r * 1.35f : r;
            float x0 = x + Mth.cos(a) * q, z0 = z + Mth.sin(a) * q, x1 = x + Mth.cos(c) * q, z1 = z + Mth.sin(c) * q;
            // the light lies along their sides
            float s0 = shade(a), s1 = shade(c);
            vertex(x0 - lx * 14, foot, z0 - lz * 14, s0, 0.10f + 0.3f * s0, 1);
            vertex(x1 - lx * 14, foot, z1 - lz * 14, s1, 0.10f + 0.3f * s1, 1);
            vertex(x1 + lx * high, from + high, z1 + lz * high, s1 + 0.12f, 0.10f + 0.3f * s1, 1);
            vertex(x0 + lx * high, from + high, z0 + lz * high, s0 + 0.12f, 0.10f + 0.3f * s0, 1);
        }
    }

    private static float shade(float a) {
        float side = Mth.cos(a);
        return 0.13f + 0.50f * (float) Math.pow(Math.max(0, -side), 5) + 0.22f * (float) Math.pow(Math.max(0, side), 5);
    }

    private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float along, float over, float post) {
        vertex(ax, ay, az, along, over, post);
        vertex(bx, by, bz, along, over, post);
        vertex(cx, cy, cz, along, over, post);
        vertex(dx, dy, dz, along, over, post);
    }

    private void vertex(float x, float y, float z, float along, float over, float post) {
        b.addVertex(x, y, z).setColor(Mth.clamp(along, 0, 1), Mth.clamp(over, 0, 1), post, 1);
    }
}
