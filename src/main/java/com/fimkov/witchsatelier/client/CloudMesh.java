package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Clouds at rest a little way off, kept on the graphics card, so a village of cloud beds costs next to nothing. Each is
 * made again when its shape or light changes or the eye comes much nearer or goes much further. With a shader pack the
 * clouds are always drawn the plain way.
 */
final class CloudMesh {
    /** Where the mesh is changed for a coarser one with a thicker line, in blocks from the cloud's edge. */
    private static final float[] BANDS = {20, 32, 50, 72};
    private static final int KEEP = 200;
    private static final Map<CloudLook, CloudMesh> KEPT = new IdentityHashMap<>();
    private static boolean listening;
    private static int now;

    private VertexBuffer buffer;
    private int stamp = Integer.MIN_VALUE, band = -1, used;

    private CloudMesh() {}

    static void init() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            if (++now % 40 == 0) KEPT.values().removeIf(m -> {
                if (now - m.used < KEEP) return false;
                m.buffer.close();
                return true;
            });
        });
    }

    /** Draws the cloud from the card, scaled by {@code size} about its middle; false when it has to be drawn the plain way. */
    static boolean draw(CloudLook look, Matrix4f pose, float size, float away) {
        if (!InkCache.enabled || InkCache.shadowPass() || InkMesh.packDraws()) return false;
        int band = 0;
        while (band < BANDS.length && away > BANDS[band]) band++;
        CloudMesh k = KEPT.computeIfAbsent(look, l -> new CloudMesh());
        if (k.buffer == null) k.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        k.used = now;
        CloudRenderer.SKIN.setupRenderState();
        k.buffer.bind();
        if (k.stamp != look.stamp || k.band != band) {
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, CloudRenderer.SKIN.format());
                float mid = band == 0 ? 17 : band >= BANDS.length ? 0 : (BANDS[band - 1] + BANDS[band]) / 2;
                CloudRenderer.rest(look, b, band < 2 ? 1 : 2, mid == 0 ? 0 : 0.012f + 0.0021f * mid);
                MeshData mesh = b.build();
                if (mesh != null) k.buffer.upload(mesh);
            }
            k.stamp = look.stamp;
            k.band = band;
        }
        Matrix4f at = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose)
                .translate(look.midX, look.midY, look.midZ).scale(size).translate(-look.midX, -look.midY, -look.midZ);
        k.buffer.drawWithShader(at, RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        CloudRenderer.SKIN.clearRenderState();
        return true;
    }
}
