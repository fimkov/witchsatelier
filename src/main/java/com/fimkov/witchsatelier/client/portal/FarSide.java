package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.windowway.FarRegion;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The far side of a joined Windowway, drawn into the world itself instead of into a picture.
 *
 * <p>The blocks around the partner are meshed here, section by section, straight into the space behind the near
 * disc. Each frame the disc punches a hole in the depth buffer (only where nothing stands in front of it), and the
 * meshes are sent through the ordinary block render types, cut on the CPU to the cone from the eye through the rim.
 * Nothing of the level renderer is swapped or run twice, so Sodium keeps its own section lists, and under an Iris
 * shader pack the far side is lit, fogged and shaded by the pack like everything else in the frame.</p>
 */
final class FarSide {
    private FarSide() {}

    static final int RADIUS = FarRegion.RADIUS;
    /** What meshing may take in one frame, over all far sides together. */
    private static final long BUILD_NANOS = 3_000_000L;
    /** Of that, what looking again at sections nothing is known to have changed in may take. */
    private static final long REFRESH_NANOS = 1_000_000L;
    private static final int REFRESH_TICKS = 160;
    private static final int RIM_SEGMENTS = 32;
    static final int STRIDE = 10;
    /** At most this many faces a frame; the sections nearest the far disc come first, so a crowded view thins out at its far end. */
    private static final int MAX_QUADS = FarBudget.MAX_QUADS;
    private static final RenderType[] LAYERS = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent(), RenderType.tripwire()};

    private static final Map<Long, View> VIEWS = new HashMap<>();
    private static int depthCopy = -1, depthW, depthH;
    private static long frame;
    /** The frame meshing was last done in, and how many far sides were meshed in it and in the one before. */
    private static long buildFrame = -1;
    private static int buildViews, buildViewsLast = 1;

    /** A block changed on the client; any far side that shows it re-meshes the sections around it. */
    static void blockChanged(BlockPos pos) {
        if (VIEWS.isEmpty()) return;
        for (View v : VIEWS.values()) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Section s = v.sections.get(SectionPos.asLong(SectionPos.blockToSectionCoord(pos.getX() + dx),
                        SectionPos.blockToSectionCoord(pos.getY() + dy), SectionPos.blockToSectionCoord(pos.getZ() + dz)));
                if (s != null) s.dirty = true;
            }
        }
    }

    static void sectionChanged(int sx, int sy, int sz) {
        if (VIEWS.isEmpty()) return;
        for (View v : VIEWS.values()) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Section s = v.sections.get(SectionPos.asLong(sx + dx, sy + dy, sz + dz));
                if (s != null) s.dirty = true;
            }
        }
    }

    static void clear() {
        VIEWS.values().forEach(View::retire);
        VIEWS.clear();
        LATER.clear();
    }

    /** New sections of a snapshot came in: far sides drawn from it mesh them, and their neighbours, again. */
    static void snapshotChanged(SnapshotLevel snap, long[] keys) {
        for (View v : allViews()) {
            if (v.snap != snap) continue;
            for (long k : keys) {
                int sx = SectionPos.x(k), sy = SectionPos.y(k), sz = SectionPos.z(k);
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    Section s = v.sections.get(SectionPos.asLong(sx + dx, sy + dy, sz + dz));
                    if (s != null) s.dirty = true;
                }
            }
        }
    }

    /** A snapshot is gone: so are the far sides drawn from it (but not a landing, which keeps its own). */
    static void forget(SnapshotLevel snap) {
        VIEWS.values().removeIf(v -> {
            if (v.snap != snap) return false;
            v.retire();
            return true;
        });
    }

    private static List<View> allViews() {
        List<View> out = new ArrayList<>(VIEWS.values());
        if (landing != null) out.add(landing);
        return out;
    }

    /** Iris draws its shadow map with the level's own stage events; the far side stays out of it. */
    static boolean shadowPass() {
        return IrisHook.shadowPass();
    }

    /** Whether a shader pack is drawing the level right now. */
    static boolean packActive() {
        return IrisHook.packActive();
    }

    // ---- per frame --------------------------------------------------------------------------------------------

    /**
     * Draws the far side of {@code near} (whose partner is {@code far}) into the current frame, through an opening
     * {@code open} of the disc wide: while a window turns, its iris narrows the hole and the wall closes in round it.
     * Returns false when nothing could be drawn yet, so the caller falls back to the plain disc.
     */
    static boolean draw(PortalFrame near, PortalFrame far, RenderLevelStageEvent e, double open, SnapshotLevel snap) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return false;
        View view = VIEWS.get(near.id());
        if (view == null || !view.near.samePlace(near) || !view.far.samePlace(far) || view.snap != snap || (snap == null && view.level != level)) {
            view = new View(near, far, snap == null ? level : null, snap);
            VIEWS.put(near.id(), view);
        }
        view.usedAt = frame;
        view.build(level, mc.getBlockRenderer());
        if (!view.anyBuilt) return false;

        long started = System.nanoTime();
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = near.center().subtract(cam);
        double r = near.discRadius() * Math.max(0.02, Math.min(1, open));
        // the view of this frame, as WindowwayClient builds it: Sodium leaves the event's own frustum stale
        Matrix4f viewProj = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        FarBudget.OnScreen seen = FarBudget.onScreen(near, c, r, viewProj);
        // none of the disc is on screen: there is nothing of its far side to draw, and nothing to fall back to
        if (seen == null) return true;
        double size = r * Math.abs(e.getProjectionMatrix().m11()) / Math.max(c.length(), r);
        double area = size * size * Math.max(0.2, Math.abs(near.n().dot(c)) / Math.max(1e-6, c.length()));
        FarBudget.Share share = share(near.id(), area, size);
        Cone cone = new Cone(near, c, r, viewProj);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // a shader pack holds block entities and creatures back and draws them in one go later; whatever stands in
        // front of the opening (the wall's own stand-in blocks among it) has to be in the depth buffer first
        buffers.endBatch();
        // a disc wholly hidden last frame (behind a wall, a pillar, a crowd) is only asked again whether any of it shows
        view.poll();
        boolean hidden = view.hidden;
        long punchStarted = System.nanoTime();
        punch(near, cam, mc, r, view, seen, hidden);
        if (TIMING) statPunchNanos += System.nanoTime() - punchStarted;
        if (hidden) {
            if (TIMING) statNanos += System.nanoTime() - started;
            return true;
        }

        float ox = (float) c.x, oy = (float) c.y, oz = (float) c.z;
        boolean reuse = view.reusable(c, r, share, seen.whole());
        float[] lights = view.level != null ? FarLights.around(level, near, e.getPartialTick().getGameTimeDeltaPartialTick(false)) : null;
        int[] budget = {share.quads()};
        for (int l : OPAQUE) layer(view, cone, l, ox, oy, oz, buffers, budget, share.reach(), reuse, lights);
        nestedDiscs(view, cone, cam, ox, oy, oz, level.getGameTime() + e.getPartialTick().getGameTimeDeltaPartialTick(false));
        LATER.add(new Later(view, cone, ox, oy, oz, budget[0], share.reach(), reuse, lights, cam,
                new Quaternionf(e.getCamera().rotation()), e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        // a snapshot holds no creatures and no block entities: through it only the blocks are seen
        if (view.level != null) things(view, cone, cam, e, mc, buffers);
        if (TIMING) {
            statNanos += System.nanoTime() - started;
            spent += System.nanoTime() - started;
            if (++timed % 120 == 0) {
                WitchsAtelier.LOGGER.info("[visualcheck] far side: {} ms a frame over {} sections", String.format("%.2f", spent / 120e6), view.sections.size());
                spent = 0;
            }
        }
        return true;
    }

    /** The snapshot drawn where it lies, round a traveller just set down in a place her client has not drawn yet. */
    private static View landing;

    /**
     * Draws the snapshot of the place a traveller just came out at in the place itself, wherever the level renderer has
     * not yet built that part of the world: after a crossing to a far place or another dimension her client is only
     * then sent the chunks there, and until they are built she would stand in empty sky. Returns false once there is
     * nothing left to stand in for.
     */
    static boolean drawLanding(SnapshotLevel snap, PortalFrame far, RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || snap == null) return false;
        if (landing == null || landing.snap != snap || !landing.far.samePlace(far)) landing = new View(null, far, null, snap);
        View view = landing;
        view.build(level, mc.getBlockRenderer());
        if (!view.anyBuilt) return true;
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = far.center().subtract(cam);
        float ox = (float) c.x, oy = (float) c.y, oz = (float) c.z;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean left = false;
        for (Section s : view.byDistance) {
            s.hidden = built(mc, level, s.key);
            left |= !s.hidden && s.data != null;
        }
        if (!left) return false;
        int[] budget = {MAX_QUADS};
        for (int l : OPAQUE) layer(view, null, l, ox, oy, oz, buffers, budget, RADIUS, false, null);
        LATER.add(new Later(view, null, ox, oy, oz, budget[0], RADIUS, false, null, cam, new Quaternionf(), 0));
        return true;
    }

    /** Whether the level renderer has built a section by now (with Sodium, whatever it keeps for that). */
    private static boolean built(Minecraft mc, ClientLevel level, long key) {
        int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
        try {
            return mc.levelRenderer.isSectionCompiled(new BlockPos(sx * 16, sy * 16, sz * 16));
        } catch (RuntimeException e) {
            return level.getChunkSource().hasChunk(sx, sz);
        }
    }

    static void endLanding() {
        landing = null;
    }

    private static final boolean TIMING = System.getProperty("witchsatelier.visualcheck") != null;
    private static long spent, timed;
    /** What the far sides cost in the frames since the dev checks last asked: sections and faces looked at and drawn. */
    private static long statNanos, statMeshNanos, statPunchNanos, statFxNanos;
    private static int statSections, statSectionsDrawn, statQuads, statCut, statDrawn, statMeshed;

    /** The counters since the last call, as one line for the dev checks' log; they start again from nothing. */
    static String stats() {
        String out = String.format("draw %.2f ms (punch %.2f, magic %.2f: " + FarLook.stats() + "), mesh %d in %.2f ms, sections %d/%d, faces %d tested %d cut %d drawn",
                statNanos / 1e6, statPunchNanos / 1e6, statFxNanos / 1e6, statMeshed, statMeshNanos / 1e6, statSectionsDrawn, statSections, statQuads, statCut, statDrawn);
        statNanos = statMeshNanos = statPunchNanos = statFxNanos = 0;
        statSections = statSectionsDrawn = statQuads = statCut = statDrawn = statMeshed = 0;
        return out;
    }

    private static final int[] OPAQUE = {0, 1, 2}, SEE_THROUGH = {3, 4};

    /**
     * What waits for the translucent part of the frame: water and glass panes are drawn after the world's own, and then
     * the magic round the far window ({@link FarLook}), seen by the eye at {@code cam} turned {@code look}.
     */
    private record Later(View view, Cone cone, float ox, float oy, float oz, int budget, float reach, boolean reuse, float[] lights,
                         Vec3 cam, Quaternionf look, float pt) {}

    private static final List<Later> LATER = new ArrayList<>();

    /**
     * The see-through layers of every far side drawn this frame. A shader pack draws translucent things in a pass
     * of their own after it has lit the solid world, so they have to come at the same point of the frame.
     */
    static void drawTranslucent() {
        if (LATER.isEmpty()) return;
        long started = System.nanoTime();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (Later l : LATER) {
            int[] budget = {l.budget()};
            for (int layer : SEE_THROUGH) layer(l.view(), l.cone(), layer, l.ox(), l.oy(), l.oz(), buffers, budget, l.reach(), l.reuse(), l.lights());
            View v = l.view();
            if (l.cone() == null) continue;
            // every layer is cut for the eye of this frame now: while it stays put, the next frame draws them again as they are
            v.keptValid = true;
            if (v.near != null && v.level != null) {
                long fxStarted = System.nanoTime();
                try {
                    FarLook.draw(v.near, v.far, l.cone(), l.cam(), l.look(), l.pt(), buffers);
                } catch (Throwable t) {
                    WitchsAtelier.LOGGER.debug("far side magic failed", t);
                }
                if (TIMING) statFxNanos += System.nanoTime() - fxStarted;
            }
        }
        LATER.clear();
        if (TIMING) statNanos += System.nanoTime() - started;
    }

    /**
     * One block layer of a far side: the faces that show through the opening, cut at its rim, are worked out (unless
     * {@code reuse}, when those of the last frame still hold) and drawn, lit by {@code lights} as well.
     */
    private static void layer(View view, Cone cone, int l, float ox, float oy, float oz, MultiBufferSource.BufferSource buffers, int[] budget,
                              float reach, boolean reuse, float[] lights) {
        if (!reuse) cut(view, cone, l, ox, oy, oz, budget, reach);
        int n = view.keptCount[l];
        if (n == 0) return;
        // under a shader pack plain cutout blocks come out blank outside of terrain; the mipped kind draws the same
        RenderType type = l == 2 && IrisHook.packActive() ? LAYERS[1] : LAYERS[l];
        VertexConsumer out = buffers.getBuffer(type);
        float[] d = view.kept[l];
        for (int i = 0; i < n; i++) emit(out, d, i * STRIDE, ox, oy, oz, lights);
        buffers.endBatch(type);
    }

    /** Works out the faces of one layer that show through the opening into the view's kept faces, relative to the near disc. */
    private static void cut(View view, Cone cone, int l, float ox, float oy, float oz, int[] budget, float reach) {
        view.keptCount[l] = 0;
        float[] poly = new float[STRIDE * 64], scratch = new float[STRIDE * 64], extra = new float[STRIDE];
        float reach2 = reach * reach;
        boolean near = reach < RADIUS;
        for (Section s : view.byDistance) {
            if (budget[0] <= 0) break;
            if (s.data == null || s.counts[l] == 0 || s.hidden) continue;
            // a section's blocks lie within 14 blocks of its middle
            if (near && s.order > reach + 14) continue;
            if (TIMING) statSections++;
            int box = cone == null ? 1 : cone.classify(s.minX + ox, s.minY + oy, s.minZ + oz, s.maxX + ox, s.maxY + oy, s.maxZ + oz);
            if (box < 0) continue;
            if (TIMING) statSectionsDrawn++;
            float[] d = s.data[l];
            for (int q = 0; q < s.counts[l] && budget[0] > 0; q += 4) {
                int base = q * STRIDE;
                if (TIMING) statQuads++;
                if (near && d[base] * d[base] + d[base + 1] * d[base + 1] + d[base + 2] * d[base + 2] > reach2) continue;
                if (facesAway(d, base, ox, oy, oz)) continue;
                int at = box > 0 ? 1 : cone.classifyQuad(d, base, ox, oy, oz);
                if (at < 0) continue;
                budget[0]--;
                if (TIMING) statDrawn++;
                if (TIMING && at == 0) statCut++;
                if (at > 0) {
                    view.keep(l, d, base, 4);
                    continue;
                }
                System.arraycopy(d, base, poly, 0, 4 * STRIDE);
                int n = cone.clip(poly, 4, scratch, ox, oy, oz);
                if (n < 3) continue;
                if (!cone.cut) {
                    // only near the rim: the whole face is inside after all
                    view.keep(l, d, base, 4);
                    continue;
                }
                float mu = (d[base + 4] + d[base + STRIDE + 4] + d[base + 2 * STRIDE + 4] + d[base + 3 * STRIDE + 4]) * 0.25f;
                float mv = (d[base + 5] + d[base + STRIDE + 5] + d[base + 2 * STRIDE + 5] + d[base + 3 * STRIDE + 5]) * 0.25f;
                for (int i = 1; i + 1 < n; i++) cutTriangle(view, l, poly, i, mu, mv, extra);
            }
        }
    }

    /**
     * One triangle {@code 0, i, i+1} of a face cut at the rim, sent as a quad. A shader pack takes the middle of a
     * face's texture from the four corners of the quad it comes in, and looks round that middle for the rest of the
     * texture: from a corner of the cut face it would look past the edge of the block's texture into its neighbours
     * on the atlas (the missing texture's checks among them). So the fourth corner sits halfway along the edge back
     * to the first, where it draws nothing, with the texture coordinates that put the quad's middle at the whole
     * face's. Slivers the cut leaves with no area are dropped: they draw nothing, and a pack cannot shade them.
     */
    private static void cutTriangle(View view, int l, float[] p, int i, float mu, float mv, float[] extra) {
        int a = 0, b = i * STRIDE, c = (i + 1) * STRIDE;
        float abx = p[b] - p[a], aby = p[b + 1] - p[a + 1], abz = p[b + 2] - p[a + 2];
        float acx = p[c] - p[a], acy = p[c + 1] - p[a + 1], acz = p[c + 2] - p[a + 2];
        float cx = aby * acz - abz * acy, cy = abz * acx - abx * acz, cz = abx * acy - aby * acx;
        if (cx * cx + cy * cy + cz * cz < 1e-12f) return;
        Cone.lerp(p, c, a, 0.5f, extra, 0);
        extra[4] = 4 * mu - p[a + 4] - p[b + 4] - p[c + 4];
        extra[5] = 4 * mv - p[a + 5] - p[b + 5] - p[c + 5];
        view.keep(l, p, a, 1);
        view.keep(l, p, b, 1);
        view.keep(l, p, c, 1);
        view.keep(l, extra, 0, 1);
    }

    /** Back faces are culled by every block render type anyway; dropping them here halves the work of the cut. */
    private static boolean facesAway(float[] d, int b, float ox, float oy, float oz) {
        float x0 = d[b] + ox, y0 = d[b + 1] + oy, z0 = d[b + 2] + oz;
        float ax = d[b + STRIDE] - d[b], ay = d[b + STRIDE + 1] - d[b + 1], az = d[b + STRIDE + 2] - d[b + 2];
        float bx = d[b + 2 * STRIDE] - d[b], by = d[b + 2 * STRIDE + 1] - d[b + 1], bz = d[b + 2 * STRIDE + 2] - d[b + 2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        return nx * x0 + ny * y0 + nz * z0 > 1e-4f;
    }

    private static void emit(VertexConsumer out, float[] d, int i, float ox, float oy, float oz, float[] lights) {
        int color = Float.floatToRawIntBits(d[i + 3]);
        int light = Float.floatToRawIntBits(d[i + 6]);
        if (lights != null) light = FarLights.lit(light, lights, d[i], d[i + 1], d[i + 2]);
        out.addVertex(d[i] + ox, d[i + 1] + oy, d[i + 2] + oz)
                .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255)
                .setUv(d[i + 4], d[i + 5])
                .setLight(light)
                .setNormal(d[i + 7], d[i + 8], d[i + 9]);
    }

    /** Creatures and block entities on the far side that can be seen through the opening. */
    private static void things(View view, Cone cone, Vec3 cam, RenderLevelStageEvent e, Minecraft mc, MultiBufferSource.BufferSource buffers) {
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PortalFrame near = view.near, far = view.far;
        Quaternionf rot = PortalFrame.rotation(far, near);
        PoseStack pose = new PoseStack();
        var entities = mc.getEntityRenderDispatcher();
        AABB region = new AABB(far.center(), far.center()).inflate(RADIUS);
        boolean any;
        // the creatures are drawn for an eye looking out of the far window: name tags turn to it and show within its
        // reach, and not to the eye here, which may be a thousand blocks off and look another way
        var here = e.getCamera();
        THROUGH.place(PortalFrame.mapPoint(near, far, cam), PortalFrame.rotation(near, far).mul(new Quaternionf(here.rotation())));
        entities.prepare(mc.level, THROUGH, mc.crosshairPickEntity);
        try {
            any = creatures(far, near, cone, cam, rot, pt, region, pose, buffers, mc);
        } finally {
            entities.prepare(mc.level, here, mc.crosshairPickEntity);
        }
        var blockEntities = mc.getBlockEntityRenderDispatcher();
        // block entities too are drawn for the eye looking out of the far window: the wall round a window standing in
        // the far side shows its face toward that window only to an eye in front of it, and the eye here, a thousand
        // blocks off, is in front of it or not by chance
        var eye = blockEntities.camera;
        blockEntities.camera = THROUGH;
        try {
            for (Section s : view.sections.values()) {
                if (s.blockEntities == null) continue;
                for (BlockPos p : s.blockEntities) {
                    BlockEntity be = mc.level.getBlockEntity(p);
                    if (be == null || blockEntities.getRenderer(be) == null) continue;
                    if (!cone.touches(mapBox(far, near, new AABB(p), cam))) continue;
                    Vec3 there = PortalFrame.mapPoint(far, near, Vec3.atLowerCornerOf(p)).subtract(cam);
                    pose.pushPose();
                    pose.translate(there.x, there.y, there.z);
                    pose.mulPose(rot);
                    try {
                        @SuppressWarnings({"unchecked", "rawtypes"})
                        net.minecraft.client.renderer.blockentity.BlockEntityRenderer<BlockEntity> renderer =
                                (net.minecraft.client.renderer.blockentity.BlockEntityRenderer) blockEntities.getRenderer(be);
                        renderer.render(be, pt, pose, buffers, net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, p),
                                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                        any = true;
                    } catch (Throwable t) {
                        WitchsAtelier.LOGGER.debug("far side block entity at {} failed", p, t);
                    }
                    pose.popPose();
                }
            }
        } finally {
            blockEntities.camera = eye;
        }
        if (any) buffers.endBatch();
    }

    /**
     * The windows standing in a far side. Their own far sides are not drawn there: each is drawn as the plain disc a
     * window shows where nothing is seen through it (as a picture seen through a window draws them), over the hole it
     * opened in its wall. Without it the hole showed what lies behind that wall, as far as the far side reaches: bands
     * of a place cut off at its edges, as if torn. Only windows of this level are known here, so a far side elsewhere
     * keeps its walls shut ({@link #wallFor}).
     */
    private static void nestedDiscs(View view, Cone cone, Vec3 cam, float ox, float oy, float oz, double time) {
        PortalFrame near = view.near, far = view.far;
        Minecraft mc = Minecraft.getInstance();
        PortalFrame known = WindowwayClient.frame(far.id());
        if (near == null || mc.level == null || (view.level == null && (known == null || !known.samePlace(far)))) return;
        Vec3 eye = PortalFrame.mapPoint(near, far, cam);
        int seg = 48;
        float[] poly = new float[STRIDE * 64], scratch = new float[STRIDE * 64];
        Vec3[] rim = new Vec3[seg];
        int[] edge = new int[seg];
        BufferBuilder b = null;
        for (PortalFrame g : WindowwayClient.frames(mc.level)) {
            // the far window itself, a window on its wall (cut away with it), one too far off, or one seen from behind
            if (g.id() == far.id() || far.side(g.center()) < 0.2 || g.center().distanceTo(far.center()) > RADIUS + g.radius()
                    || g.side(eye) <= 0.01) continue;
            double r = g.discRadius();
            Vec3 c = PortalFrame.mapPoint(far, near, g.center().add(g.n().scale(0.004))).subtract(cam);
            for (int i = 0; i < seg; i++) {
                double a = i * Math.PI * 2 / seg;
                Vec3 p = g.center().add(g.n().scale(0.004)).add(g.u().scale(Math.cos(a) * r)).add(g.v().scale(Math.sin(a) * r));
                rim[i] = PortalFrame.mapPoint(far, near, p).subtract(cam);
                edge[i] = WindowwayClient.plainEdge(g, i, a, time);
            }
            for (int i = 0; i < seg; i++) {
                int j = (i + 1) % seg;
                // as the plain disc: the rim's colour at its edge, dark in its middle
                corner(poly, 0, rim[i], edge[i], ox, oy, oz);
                corner(poly, 1, rim[j], edge[i], ox, oy, oz);
                corner(poly, 2, c, WindowwayClient.DARK, ox, oy, oz);
                int n = cone.clip(poly, 3, scratch, ox, oy, oz);
                if (n < 3) continue;
                if (b == null) b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
                for (int k = 1; k + 1 < n; k++) {
                    discVertex(b, poly, 0, ox, oy, oz);
                    discVertex(b, poly, k, ox, oy, oz);
                    discVertex(b, poly, k + 1, ox, oy, oz);
                }
            }
        }
        if (b == null) return;
        var mesh = b.build();
        if (mesh == null) return;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
    }

    private static void corner(float[] poly, int i, Vec3 p, int rgb, float ox, float oy, float oz) {
        int o = i * STRIDE;
        Arrays.fill(poly, o, o + STRIDE, 0);
        poly[o] = (float) p.x - ox;
        poly[o + 1] = (float) p.y - oy;
        poly[o + 2] = (float) p.z - oz;
        poly[o + 3] = Float.intBitsToFloat(0xFF000000 | rgb);
    }

    private static void discVertex(BufferBuilder b, float[] poly, int i, float ox, float oy, float oz) {
        int o = i * STRIDE, col = Float.floatToRawIntBits(poly[o + 3]);
        b.addVertex(poly[o] + ox, poly[o + 1] + oy, poly[o + 2] + oz).setColor((col >> 16) & 255, (col >> 8) & 255, col & 255, 255);
    }

    /** The eye of the picture a far side shows: the eye here, carried out of the far window. */
    private static final PortalCamera THROUGH = new PortalCamera();

    /** Draws the creatures on the far side that can be seen through the opening; whether any were drawn. */
    private static boolean creatures(PortalFrame far, PortalFrame near, Cone cone, Vec3 cam, Quaternionf rot, float pt, AABB region,
                                     PoseStack pose, MultiBufferSource.BufferSource buffers, Minecraft mc) {
        var entities = mc.getEntityRenderDispatcher();
        boolean any = false;
        for (Entity en : mc.level.getEntities((Entity) null, region, x -> !x.isRemoved() && inFront(far, x))) {
            Vec3 at = en.getPosition(pt);
            AABB box = en.getBoundingBox().move(at.subtract(en.position()));
            if (!cone.touches(mapBox(far, near, box, cam))) continue;
            SeenThrough.seen(en);
            Vec3 there = PortalFrame.mapPoint(far, near, at).subtract(cam);
            pose.pushPose();
            pose.translate(there.x, there.y, there.z);
            pose.mulPose(rot);
            int light = entities.getPackedLightCoords(en, pt);
            try {
                entities.render(en, 0, 0, 0, net.minecraft.util.Mth.lerp(pt, en.yRotO, en.getYRot()), pt, pose, buffers, light);
                any = true;
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.debug("far side entity {} failed", en, t);
            }
            pose.popPose();
        }
        return any;
    }

    /**
     * Whether any of {@code e} is in front of the far window's plane. Someone half through it stands partly in its
     * hole; the rest of her, mapped across, comes out of the near window toward the eye, where she has yet to leave.
     */
    static boolean inFront(PortalFrame far, Entity e) {
        AABB b = e.getBoundingBox();
        Vec3 n = far.n();
        double reach = (Math.abs(n.x) * b.getXsize() + Math.abs(n.y) * b.getYsize() + Math.abs(n.z) * b.getZsize()) / 2;
        return far.side(b.getCenter()) > -reach;
    }

    /** The eight corners of a far-side box, mapped through the pair and made camera-relative. */
    static float[] mapBox(PortalFrame far, PortalFrame near, AABB b, Vec3 cam) {
        float[] out = new float[24];
        int k = 0;
        for (int i = 0; i < 8; i++) {
            Vec3 p = new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
            Vec3 m = PortalFrame.mapPoint(far, near, p).subtract(cam);
            out[k++] = (float) m.x; out[k++] = (float) m.y; out[k++] = (float) m.z;
        }
        return out;
    }

    /**
     * Clears the depth inside the disc to the far plane, but only where the disc itself is the nearest thing:
     * whatever stands in front of the opening keeps its depth and is not painted over. The colour left behind
     * is the sky, as seen from here.
     *
     * <p>This is drawn with a small GL program of its own rather than a {@link ShaderInstance}: a shader pack skips
     * every shader it does not know, and it draws the level into its own targets, so the pass binds the target the
     * pack draws blocks into, draws, and hands the main target back the way the pack itself does.</p>
     *
     * <p>Only the part of the screen the disc covers is copied. The pass also counts what of the disc it opened, and
     * the next frame reads the count ({@link View#poll}): a disc nothing of which showed is only asked again, with a
     * {@code probe} that counts without opening anything, until some of it shows.</p>
     */
    private static void punch(PortalFrame f, Vec3 cam, Minecraft mc, double r, View view, FarBudget.OnScreen seen, boolean probe) {
        if (!PunchProgram.ready()) return;
        boolean packTarget = IrisHook.bindBlockTarget();

        int[] vp = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
        int w = vp[2], h = vp[3];
        int x0 = Math.max(0, (int) Math.floor((seen.x0() * 0.5 + 0.5) * w) - 2), x1 = Math.min(w, (int) Math.ceil((seen.x1() * 0.5 + 0.5) * w) + 2);
        int y0 = Math.max(0, (int) Math.floor((seen.y0() * 0.5 + 0.5) * h) - 2), y1 = Math.min(h, (int) Math.ceil((seen.y1() * 0.5 + 0.5) * h) + 2);
        if (depthCopy < 0) depthCopy = GlStateManager._genTexture();
        GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(depthCopy);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
        if (w != depthW || h != depthH) {
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
            GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, vp[0], vp[1], w, h, 0);
            depthW = w;
            depthH = h;
        } else if (x1 > x0 && y1 > y0) {
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x0, y0, vp[0] + x0, vp[1] + y0, x1 - x0, y1 - y0);
        }
        if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);

        Vec3 sky = mc.level.getSkyColor(cam, 1f);
        float[] fog = RenderSystem.getShaderFogColor();
        Vec3 c = f.center().add(f.n().scale(f.side(cam) > 0 ? 0.004 : -0.004)).subtract(cam);
        int seg = 48;
        float[] verts = new float[seg * 3 * 7];
        int k = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            k = skyVertex(verts, k, c, sky, fog);
            k = skyVertex(verts, k, c.add(f.u().scale(Math.cos(a0) * r)).add(f.v().scale(Math.sin(a0) * r)), sky, fog);
            k = skyVertex(verts, k, c.add(f.u().scale(Math.cos(a1) * r)).add(f.v().scale(Math.sin(a1) * r)), sky, fog);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        if (probe) {
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);
        }
        boolean ask = view.startQuery();
        try {
            // a pack's frames are jittered by up to half a pixel each way; the plain renderer's are not
            PunchProgram.draw(verts, seg * 3, RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), vp, depthCopy, IrisHook.packActive() ? 1.5f : 0.5f);
        } finally {
            if (ask) view.endQuery();
            // ALWAYS left behind would let every later draw this frame show through walls
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
            if (probe) {
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.depthMask(true);
            }
        }
        if (packTarget) mc.getMainRenderTarget().bindWrite(false);
    }

    private static int skyVertex(float[] out, int k, Vec3 p, Vec3 sky, float[] fog) {
        double up = p.normalize().y;
        float t = (float) Math.max(0, Math.min(1, up * 2.2 + 0.15));
        out[k++] = (float) p.x; out[k++] = (float) p.y; out[k++] = (float) p.z;
        out[k++] = (float) (fog[0] + (sky.x - fog[0]) * t);
        out[k++] = (float) (fog[1] + (sky.y - fog[1]) * t);
        out[k++] = (float) (fog[2] + (sky.z - fog[2]) * t);
        out[k++] = 1f;
        return k;
    }

    /** The punch pass as a bare GL program, so nothing on the way can skip or replace it. */
    private static final class PunchProgram {
        private static int program = -2, vao, vbo, uProj, uView, uScreen, uOrigin, uDepth, uSlack;

        private static final String VERTEX = """
                #version 150
                in vec3 Position;
                in vec4 Color;
                uniform mat4 ProjMat;
                uniform mat4 ModelViewMat;
                out vec4 tint;
                void main() {
                    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
                    tint = Color;
                }
                """;

        // Wherever the disc is the nearest thing on screen, the depth goes back to the far plane and the colour to
        // the sky, so the far side can be drawn into the hole. Anything standing in front keeps its place. Depths are
        // compared as distances from the eye: what stands more than a little in front of the disc is kept, however far
        // off the disc is. The slack is a centimetre, a few steps of the depth buffer, and what the disc's own depth
        // changes over PixelSlack pixels: the stand-in blocks of the wall lie just behind the disc, in its plane, and
        // a shader pack that jitters its frames by part of a pixel draws them a little off from where the disc is.
        private static final String FRAGMENT = """
                #version 150
                uniform sampler2D Depth;
                uniform vec2 ScreenSize;
                uniform vec2 ScreenOrigin;
                uniform mat4 ProjMat;
                uniform float PixelSlack;
                in vec4 tint;
                out vec4 fragColor;
                float eyeDistance(float depth) {
                    // the game multiplies the hurt tilt, view bobbing and the nausea warp into this matrix: its depth
                    // row is the perspective's times the tilt, and the tilt's own share is undone by the w row
                    float a = -ProjMat[2][2] / ProjMat[2][3];
                    return ProjMat[3][2] / (depth * 2.0 - 1.0 + a);
                }
                void main() {
                    float stored = texture(Depth, (gl_FragCoord.xy - ScreenOrigin) / ScreenSize).r;
                    float disc = eyeDistance(gl_FragCoord.z);
                    float slack = 0.01 + PixelSlack * fwidth(disc) + 8.0 * disc * disc / abs(ProjMat[3][2]) / 16777216.0;
                    if (stored < gl_FragCoord.z && eyeDistance(stored) < disc - slack) discard;
                    fragColor = vec4(tint.rgb, 1.0);
                    gl_FragDepth = 1.0;
                }
                """;

        static boolean ready() {
            if (program == -2) {
                program = -1;
                try {
                    int vs = compile(org.lwjgl.opengl.GL20.GL_VERTEX_SHADER, VERTEX), fs = compile(org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER, FRAGMENT);
                    int p = org.lwjgl.opengl.GL20.glCreateProgram();
                    org.lwjgl.opengl.GL20.glAttachShader(p, vs);
                    org.lwjgl.opengl.GL20.glAttachShader(p, fs);
                    org.lwjgl.opengl.GL20.glBindAttribLocation(p, 0, "Position");
                    org.lwjgl.opengl.GL20.glBindAttribLocation(p, 1, "Color");
                    GL30.glBindFragDataLocation(p, 0, "fragColor");
                    org.lwjgl.opengl.GL20.glLinkProgram(p);
                    if (org.lwjgl.opengl.GL20.glGetProgrami(p, org.lwjgl.opengl.GL20.GL_LINK_STATUS) == 0)
                        throw new IllegalStateException(org.lwjgl.opengl.GL20.glGetProgramInfoLog(p));
                    org.lwjgl.opengl.GL20.glDeleteShader(vs);
                    org.lwjgl.opengl.GL20.glDeleteShader(fs);
                    uProj = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "ProjMat");
                    uView = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "ModelViewMat");
                    uScreen = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "ScreenSize");
                    uOrigin = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "ScreenOrigin");
                    uDepth = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "Depth");
                    uSlack = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "PixelSlack");
                    vao = GL30.glGenVertexArrays();
                    vbo = org.lwjgl.opengl.GL15.glGenBuffers();
                    program = p;
                } catch (Throwable t) {
                    WitchsAtelier.LOGGER.warn("windowway punch program failed; far sides stay closed", t);
                }
            }
            return program > 0;
        }

        private static int compile(int type, String src) {
            int s = org.lwjgl.opengl.GL20.glCreateShader(type);
            org.lwjgl.opengl.GL20.glShaderSource(s, src);
            org.lwjgl.opengl.GL20.glCompileShader(s);
            if (org.lwjgl.opengl.GL20.glGetShaderi(s, org.lwjgl.opengl.GL20.GL_COMPILE_STATUS) == 0)
                throw new IllegalStateException(org.lwjgl.opengl.GL20.glGetShaderInfoLog(s));
            return s;
        }

        static void draw(float[] verts, int count, Matrix4f proj, Matrix4f view, int[] vp, int depthTexture, float pixelSlack) {
            BufferUploader.invalidate();
            GlStateManager._glUseProgram(program);
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(uProj, false, proj.get(stack.mallocFloat(16)));
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(uView, false, view.get(stack.mallocFloat(16)));
            }
            org.lwjgl.opengl.GL20.glUniform2f(uScreen, vp[2], vp[3]);
            org.lwjgl.opengl.GL20.glUniform2f(uOrigin, vp[0], vp[1]);
            org.lwjgl.opengl.GL20.glUniform1i(uDepth, 0);
            org.lwjgl.opengl.GL20.glUniform1f(uSlack, pixelSlack);
            GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTexture);
            GL30.glBindVertexArray(vao);
            GlStateManager._glBindBuffer(org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER, vbo);
            org.lwjgl.opengl.GL15.glBufferData(org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER, verts, org.lwjgl.opengl.GL15.GL_STREAM_DRAW);
            org.lwjgl.opengl.GL20.glEnableVertexAttribArray(0);
            org.lwjgl.opengl.GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 28, 0);
            org.lwjgl.opengl.GL20.glEnableVertexAttribArray(1);
            org.lwjgl.opengl.GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, 28, 12);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count);
            GL30.glBindVertexArray(0);
            GlStateManager._glUseProgram(0);
            BufferUploader.invalidate();
        }
    }

    /** Forget views that have not been drawn for a while. */
    static void endFrame() {
        frame++;
        LATER.clear();
        SIZES_LAST.clear();
        SIZES_LAST.putAll(SIZES_NOW);
        SIZES_NOW.clear();
        for (int q : DEAD_QUERIES) GL15.glDeleteQueries(q);
        DEAD_QUERIES.clear();
        if (frame % 120 != 0) return;
        Iterator<View> it = VIEWS.values().iterator();
        while (it.hasNext()) {
            View v = it.next();
            if (frame - v.usedAt <= 600) continue;
            v.retire();
            it.remove();
        }
    }

    // ---- sharing the frame out -----------------------------------------------------------------------------------

    /** How much of the screen each far side drawn covered: in this frame so far, and in the whole last one. */
    private static final Map<Long, Double> SIZES_NOW = new HashMap<>(), SIZES_LAST = new HashMap<>();
    private static final List<Integer> DEAD_QUERIES = new ArrayList<>();

    /**
     * The share of the disc {@code id}, which covers {@code area} of the screen (its radius's part of half the
     * screen's height, squared, and less as it is seen edge on) and {@code size} across: the others are taken as
     * they were in the last frame, as the discs are drawn one after another.
     */
    private static FarBudget.Share share(long id, double area, double size) {
        SIZES_NOW.put(id, area);
        double others = 0;
        for (Map.Entry<Long, Double> e : SIZES_LAST.entrySet()) if (e.getKey() != id) others += e.getValue();
        return FarBudget.share(area, others, size);
    }

    // ---- the cone through the opening --------------------------------------------------------------------------

    /**
     * Planes through the eye and each edge of the disc, plus the disc's own plane; all camera-relative. After them come
     * the sides and the near plane of the view: what lies wholly outside those is left out, but nothing is cut to
     * them (the graphics card does that).
     */
    static final class Cone {
        /** The view's sides and its near plane; everything the far side draws lies well inside its far plane. */
        private static final int[] VIEW_PLANES = {Matrix4f.PLANE_NX, Matrix4f.PLANE_PX, Matrix4f.PLANE_NY, Matrix4f.PLANE_PY, Matrix4f.PLANE_NZ};
        final float[] nx, ny, nz, d;
        /** The cone's own planes; the view's follow up to {@code all}. */
        final int count, all;

        Cone(PortalFrame f, Vec3 c, double r, Matrix4f view) {
            int seg = RIM_SEGMENTS;
            count = seg + 1;
            all = count + VIEW_PLANES.length;
            nx = new float[all]; ny = new float[all]; nz = new float[all]; d = new float[all];
            org.joml.Vector4f plane = new org.joml.Vector4f();
            for (int i = 0; i < VIEW_PLANES.length; i++) {
                view.frustumPlane(VIEW_PLANES[i], plane);
                nx[count + i] = plane.x; ny[count + i] = plane.y; nz[count + i] = plane.z; d[count + i] = plane.w;
            }
            Vec3[] p = new Vec3[seg];
            for (int i = 0; i < seg; i++) {
                double a = (i + 0.5) * Math.PI * 2 / seg;
                // the polygon circumscribes the disc so the cut never shows inside the rim
                double rr = r / Math.cos(Math.PI / seg);
                p[i] = c.add(f.u().scale(Math.cos(a) * rr)).add(f.v().scale(Math.sin(a) * rr));
            }
            for (int i = 0; i < seg; i++) {
                Vec3 n = p[i].cross(p[(i + 1) % seg]);
                if (n.dot(c) < 0) n = n.scale(-1);
                n = n.normalize();
                nx[i] = (float) n.x; ny[i] = (float) n.y; nz[i] = (float) n.z; d[i] = 0;
            }
            // keep what lies behind the disc, as seen from the eye
            Vec3 back = f.side(f.center().subtract(c)) > 0 ? f.n().scale(-1) : f.n();
            nx[seg] = (float) back.x; ny[seg] = (float) back.y; nz[seg] = (float) back.z;
            d[seg] = (float) -back.dot(c);
        }

        private float dist(int i, float x, float y, float z) {
            return nx[i] * x + ny[i] * y + nz[i] * z + d[i];
        }

        /** One face, by the sphere around it: -1 entirely outside, 1 entirely inside, 0 to be cut. */
        int classifyQuad(float[] q, int b, float ox, float oy, float oz) {
            float cx = (q[b] + q[b + STRIDE] + q[b + 2 * STRIDE] + q[b + 3 * STRIDE]) * 0.25f + ox;
            float cy = (q[b + 1] + q[b + STRIDE + 1] + q[b + 2 * STRIDE + 1] + q[b + 3 * STRIDE + 1]) * 0.25f + oy;
            float cz = (q[b + 2] + q[b + STRIDE + 2] + q[b + 2 * STRIDE + 2] + q[b + 3 * STRIDE + 2]) * 0.25f + oz;
            float r2 = 0;
            for (int k = 0; k < 4; k++) {
                float dx = q[b + k * STRIDE] + ox - cx, dy = q[b + k * STRIDE + 1] + oy - cy, dz = q[b + k * STRIDE + 2] + oz - cz;
                r2 = Math.max(r2, dx * dx + dy * dy + dz * dz);
            }
            float r = (float) Math.sqrt(r2);
            for (int i = count; i < all; i++) if (dist(i, cx, cy, cz) < -r) return -1;
            int result = 1;
            for (int i = 0; i < count; i++) {
                float dd = dist(i, cx, cy, cz);
                if (dd < -r) return -1;
                if (dd < r) result = 0;
            }
            return result;
        }

        /**
         * -1 entirely outside the cone or the view, 1 entirely inside both, 0 crossing either: a box that sticks out of
         * the view has its faces looked at one by one, and those outside it are left out.
         */
        int classify(float x0, float y0, float z0, float x1, float y1, float z1) {
            boolean inside = true;
            for (int i = 0; i < all; i++) {
                int in = 0;
                for (int k = 0; k < 8; k++) {
                    float x = (k & 1) == 0 ? x0 : x1, y = (k & 2) == 0 ? y0 : y1, z = (k & 4) == 0 ? z0 : z1;
                    if (dist(i, x, y, z) >= 0) in++;
                }
                if (in == 0) return -1;
                if (in < 8) inside = false;
            }
            return inside ? 1 : 0;
        }

        /**
         * Whether any part of the box (given by its corners) can show through the opening. What sticks out past
         * the rim lies behind the wall the disc is drawn on, so the wall hides it.
         */
        boolean touches(float[] corners) {
            for (int i = 0; i < count; i++) {
                boolean any = false;
                for (int k = 0; k < corners.length && !any; k += 3) any = dist(i, corners[k], corners[k + 1], corners[k + 2]) >= 0;
                if (!any) return false;
            }
            return true;
        }

        /** Whether the last {@link #clip} cut anything off. */
        boolean cut;

        /** Sutherland-Hodgman in place; vertex positions in {@code poly} are relative to the disc centre. */
        int clip(float[] poly, int n, float[] tmp, float ox, float oy, float oz) {
            cut = false;
            for (int i = 0; i < count && n >= 3; i++) {
                int m = 0;
                for (int a = 0; a < n; a++) {
                    int b = (a + 1) % n;
                    int ia = a * STRIDE, ib = b * STRIDE;
                    float da = dist(i, poly[ia] + ox, poly[ia + 1] + oy, poly[ia + 2] + oz);
                    float db = dist(i, poly[ib] + ox, poly[ib + 1] + oy, poly[ib + 2] + oz);
                    if (da >= 0) {
                        if (m >= 60) return 0;
                        System.arraycopy(poly, ia, tmp, m++ * STRIDE, STRIDE);
                    }
                    if ((da >= 0) != (db >= 0)) {
                        if (m >= 60) return 0;
                        cut = true;
                        lerp(poly, ia, ib, da / (da - db), tmp, m++ * STRIDE);
                    }
                }
                System.arraycopy(tmp, 0, poly, 0, m * STRIDE);
                n = m;
            }
            return n;
        }

        private static void lerp(float[] s, int a, int b, float t, float[] out, int o) {
            for (int k = 0; k < 3; k++) out[o + k] = s[a + k] + (s[b + k] - s[a + k]) * t;
            int ca = Float.floatToRawIntBits(s[a + 3]), cb = Float.floatToRawIntBits(s[b + 3]);
            int col = 0;
            for (int sh = 0; sh < 32; sh += 8) {
                int x = (ca >>> sh) & 255, y = (cb >>> sh) & 255;
                col |= (Math.round(x + (y - x) * t) & 255) << sh;
            }
            out[o + 3] = Float.intBitsToFloat(col);
            out[o + 4] = s[a + 4] + (s[b + 4] - s[a + 4]) * t;
            out[o + 5] = s[a + 5] + (s[b + 5] - s[a + 5]) * t;
            int la = Float.floatToRawIntBits(s[a + 6]), lb = Float.floatToRawIntBits(s[b + 6]);
            int lu = Math.round((la & 0xFFFF) + ((lb & 0xFFFF) - (la & 0xFFFF)) * t);
            int lv = Math.round(((la >>> 16) & 0xFFFF) + (((lb >>> 16) & 0xFFFF) - ((la >>> 16) & 0xFFFF)) * t);
            out[o + 6] = Float.intBitsToFloat((lv << 16) | (lu & 0xFFFF));
            for (int k = 7; k < 10; k++) out[o + k] = s[a + k];
        }
    }

    // ---- meshes ------------------------------------------------------------------------------------------------

    private static final class Section {
        final long key;
        float[][] data;
        int[] counts;
        List<BlockPos> blockEntities;
        float minX, minY, minZ, maxX, maxY, maxZ;
        boolean dirty = true;
        /** A landing leaves out the sections the level renderer has built by now. */
        boolean hidden;
        /** When the level is looked at again for it, in game ticks; never yet meshed while it is the least there is. */
        long refreshAt = Long.MIN_VALUE;
        /** When it was last meshed, and how many ticks a change in it then waits: the longer meshing it took, the more. */
        long meshedAt;
        int calm;
        final double order;

        Section(long key, double order) {
            this.key = key;
            this.order = order;
        }
    }

    private static final class View {
        /** The window the far side is seen through, or null for a landing, drawn where it lies. */
        final PortalFrame near;
        final PortalFrame far;
        /** What it is meshed from: this client's own level, or a snapshot. */
        final ClientLevel level;
        final SnapshotLevel snap;
        final Matrix4f toNear;
        final Matrix3f normals;
        final Map<Long, Section> sections = new HashMap<>();
        final Section[] byDistance;
        long usedAt;
        boolean anyBuilt;
        /** Counts the meshes made, so faces cut from older ones are not drawn again. */
        int version;

        /**
         * The faces of each layer that showed through the opening the last time they were cut, relative to the near disc,
         * and what they were cut for: while the eye, the opening, the share and the meshes stay as they were, and all
         * the disc is on screen (so the sides of the view cut nothing off), the next frame draws them again uncut.
         */
        final float[][] kept = new float[LAYERS.length][];
        final int[] keptCount = new int[LAYERS.length];
        boolean keptValid;
        private double keptX, keptY, keptZ, keptR;
        private FarBudget.Share keptShare;
        private int keptVersion;

        /** The occlusion query of the punch, whether one is out, when it was sent, and whether the last one saw nothing. */
        private int query;
        private boolean asking;
        private long askedAt = Long.MIN_VALUE / 2;
        boolean hidden;

        View(PortalFrame near, PortalFrame far, ClientLevel level, SnapshotLevel snap) {
            this.near = near;
            this.far = far;
            this.level = level;
            this.snap = snap;
            if (near == null) {
                normals = new Matrix3f();
            } else {
                Vec3 x = PortalFrame.mapDir(far, near, new Vec3(1, 0, 0)), y = PortalFrame.mapDir(far, near, new Vec3(0, 1, 0)),
                        z = PortalFrame.mapDir(far, near, new Vec3(0, 0, 1));
                normals = new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z),
                        new Vector3f((float) z.x, (float) z.y, (float) z.z));
            }
            toNear = new Matrix4f(normals).translate((float) -far.center().x, (float) -far.center().y, (float) -far.center().z);

            List<FarRegion.Sec> region = FarRegion.sections(far);
            byDistance = new Section[region.size()];
            for (int i = 0; i < region.size(); i++) {
                FarRegion.Sec r = region.get(i);
                Section s = new Section(SectionPos.asLong(r.sx(), r.sy(), r.sz()), r.order());
                byDistance[i] = s;
                sections.put(s.key, s);
            }
        }

        BlockAndTintGetter blocks() {
            return snap != null ? snap : level;
        }

        /** Whether the faces cut last time still hold for an opening {@code r} wide at {@code c} from the eye; if not, they are forgotten. */
        boolean reusable(Vec3 c, double r, FarBudget.Share share, boolean whole) {
            boolean same = keptValid && whole && keptVersion == version && share.equals(keptShare) && Math.abs(keptR - r) < 1e-6
                    && Math.abs(keptX - c.x) < 1e-4 && Math.abs(keptY - c.y) < 1e-4 && Math.abs(keptZ - c.z) < 1e-4;
            if (same) return true;
            keptValid = false;
            keptX = c.x; keptY = c.y; keptZ = c.z; keptR = r;
            keptShare = share;
            keptVersion = version;
            return false;
        }

        /** Keeps {@code n} vertices of {@code src} from {@code at} among the faces of layer {@code l} drawn this frame. */
        void keep(int l, float[] src, int at, int n) {
            float[] d = kept[l];
            int need = (keptCount[l] + n) * STRIDE;
            if (d == null) d = kept[l] = new float[Math.max(STRIDE * 1024, need)];
            else if (need > d.length) d = kept[l] = Arrays.copyOf(d, Math.max(need, d.length * 2));
            System.arraycopy(src, at, d, keptCount[l] * STRIDE, n * STRIDE);
            keptCount[l] += n;
        }

        /** Reads what the last punch counted, once the card has it: whether nothing of the disc showed then. */
        void poll() {
            if (asking && GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
                asking = false;
                hidden = GL15.glGetQueryObjecti(query, GL15.GL_QUERY_RESULT) == 0 && frame - askedAt <= 3;
            } else if (frame - askedAt > 3) {
                // nothing heard of late (the disc was off screen, or the card is slow to answer): take it as seen
                hidden = false;
            }
        }

        /** Starts counting what the punch opens, unless the last count is still out; whether it did. */
        boolean startQuery() {
            if (asking) return false;
            if (query == 0) query = GL15.glGenQueries();
            GL15.glBeginQuery(GL15.GL_SAMPLES_PASSED, query);
            return true;
        }

        void endQuery() {
            GL15.glEndQuery(GL15.GL_SAMPLES_PASSED);
            asking = true;
            askedAt = frame;
        }

        /** The view is dropped: its query goes back to the card at the end of the frame. */
        void retire() {
            if (query != 0) DEAD_QUERIES.add(query);
            query = 0;
            asking = false;
        }

        void build(ClientLevel clock, BlockRenderDispatcher blocks) {
            if (buildFrame != frame) {
                buildFrame = frame;
                buildViewsLast = Math.max(1, buildViews);
                buildViews = 0;
            }
            buildViews++;
            // the meshing time of a frame is shared out among the far sides drawn in it, so the first one drawn cannot
            // keep the others from ever being meshed; each may always start one section
            long share = BUILD_NANOS / buildViewsLast;
            long now = clock.getGameTime();
            long started = System.nanoTime();
            int built = 0;
            for (int i = 0; i < byDistance.length; i++) {
                Section s = byDistance[i];
                // a snapshot changes only when a new part of it comes in; the level itself is looked at again now and then
                boolean refresh = !s.dirty;
                if (refresh && (snap != null || now < s.refreshAt)) continue;
                long spent = System.nanoTime() - started;
                if (spent > share) break;
                if (refresh && spent > share * REFRESH_NANOS / BUILD_NANOS) continue;
                boolean first = s.refreshAt == Long.MIN_VALUE;
                // a section that changes all the time (leaves falling away, water, a farm) and is dear to mesh is meshed
                // again only now and then; until then it shows as it was
                if (!first && now < s.meshedAt + s.calm) continue;
                long meshStarted = System.nanoTime();
                mesh(s, blocks);
                if (!s.dirty) {
                    // the first meshes all come at once: their next looks are spread over a whole round, so that they
                    // never come together again (all of them in one tick was a hitch every few seconds); a section
                    // that takes long to mesh (leaves, mostly) is looked at again less often, as one alone is a hitch
                    long cost = System.nanoTime() - meshStarted;
                    s.meshedAt = now;
                    s.calm = (int) Math.min(20, cost / 2_000_000L);
                    long every = REFRESH_TICKS * Math.max(1, Math.min(8, cost / REFRESH_NANOS));
                    s.refreshAt = now + every + (first ? (long) i * REFRESH_TICKS / byDistance.length : 0);
                    anyBuilt = true;
                    built++;
                }
            }
            if (TIMING) {
                statMeshed += built;
                statMeshNanos += System.nanoTime() - started;
            }
            if (TIMING && snap != null && built > 0)
                WitchsAtelier.LOGGER.info("[visualcheck] far view: meshed {} snapshot sections in {} ms", built, String.format("%.2f", (System.nanoTime() - started) / 1e6));
        }

        private void mesh(Section s, BlockRenderDispatcher blocks) {
            int sx = SectionPos.x(s.key), sy = SectionPos.y(s.key), sz = SectionPos.z(s.key);
            BlockAndTintGetter getter = blocks();
            s.dirty = false;
            version++;
            if (getter.isOutsideBuildHeight(sy * 16) && getter.isOutsideBuildHeight(sy * 16 + 15)) {
                s.data = null;
                return;
            }
            boolean ready = snap != null ? snap.has(sx, sy, sz) : level.getChunkSource().hasChunk(sx, sz);
            if (!ready) {
                s.dirty = true;
                return;
            }
            // a far side ends at the far disc's plane: what lies behind it is not drawn, and must not hide the faces
            // of what is (the ground the plane cuts through would show holes into itself)
            BlockAndTintGetter source = near == null ? getter : new Cut(getter, far);
            Sink sink = new Sink(new Matrix4f(toNear).translate(sx * 16f, sy * 16f, sz * 16f), normals);
            PoseStack pose = new PoseStack();
            RandomSource random = RandomSource.create();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            Vec3 c = far.center();
            // the light and shade of each block is looked up once, as the level renderer's own meshing does, and not
            // again for every corner of every face round it
            net.minecraft.client.renderer.block.ModelBlockRenderer.enableCaching();
            try {
                meshBlocks(s, blocks, getter, source, sink, pose, random, p, c);
            } finally {
                net.minecraft.client.renderer.block.ModelBlockRenderer.clearCache();
            }
            sink.finish(s);
        }

        private void meshBlocks(Section s, BlockRenderDispatcher blocks, BlockAndTintGetter getter, BlockAndTintGetter source, Sink sink,
                                PoseStack pose, RandomSource random, BlockPos.MutableBlockPos p, Vec3 c) {
            int sx = SectionPos.x(s.key), sy = SectionPos.y(s.key), sz = SectionPos.z(s.key);
            List<BlockPos> bes = null;
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                p.set(sx * 16 + x, sy * 16 + y, sz * 16 + z);
                double dx = p.getX() + 0.5 - c.x, dy = p.getY() + 0.5 - c.y, dz = p.getZ() + 0.5 - c.z;
                if (dx * dx + dy * dy + dz * dz > (double) RADIUS * RADIUS) continue;
                // a landing is the place itself, all round the traveller; a far side only what lies in front of its disc
                if (near != null && !ahead(far, p)) continue;
                BlockState st = getter.getBlockState(p);
                if (st.isAir()) continue;
                // a snapshot holds no block entities, so the wall a window there opened has no block it stands in for:
                // the window is shut with the wall beside it, and what lies behind that wall does not show through
                if (near != null && snap != null && st.getBlock() instanceof WindowwayGapBlock) {
                    st = wallFor(getter, p, st.getValue(WindowwayGapBlock.FACING));
                    if (st == null) continue;
                }
                FluidState fluid = st.getFluidState();
                if (!fluid.isEmpty()) {
                    sink.layer = layer(ItemBlockRenderTypes.getRenderLayer(fluid));
                    blocks.renderLiquid(p, source, sink, st, fluid);
                }
                if (st.hasBlockEntity() && snap == null) {
                    if (bes == null) bes = new ArrayList<>();
                    bes.add(p.immutable());
                }
                if (st.getRenderShape() != RenderShape.MODEL) continue;
                var model = blocks.getBlockModel(st);
                ModelData data = model.getModelData(source, p, st, snap == null ? level.getModelData(p) : ModelData.EMPTY);
                random.setSeed(st.getSeed(p));
                for (RenderType type : model.getRenderTypes(st, random, data)) {
                    sink.layer = layer(type);
                    pose.pushPose();
                    pose.translate(x, y, z);
                    try {
                        blocks.renderBatched(st, p, source, pose, sink, true, random, data, type);
                    } catch (Throwable t) {
                        WitchsAtelier.LOGGER.debug("far side mesh of {} failed", st, t);
                    }
                    pose.popPose();
                }
            }
            s.blockEntities = bes;
        }
    }

    /**
     * The block of wall nearest a block a window opened, in its wall beside the opening; null if there is none. Stands
     * in for it where the far side is drawn from a snapshot.
     */
    private static BlockState wallFor(BlockAndTintGetter getter, BlockPos p, net.minecraft.core.Direction front) {
        for (int d = 1; d <= 4; d++) {
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                if (side.getAxis() == front.getAxis()) continue;
                BlockPos q = p.relative(side, d);
                BlockState s = getter.getBlockState(q);
                if (!s.isAir() && !(s.getBlock() instanceof WindowwayGapBlock) && s.getRenderShape() == RenderShape.MODEL
                        && s.isSolidRender(getter, q)) return s;
            }
        }
        return null;
    }

    /** Whether a far side draws the block at {@code p}: it lies in front of the far disc's plane. */
    private static boolean ahead(PortalFrame far, BlockPos p) {
        Vec3 c = far.center(), n = far.n();
        return (p.getX() + 0.5 - c.x) * n.x + (p.getY() + 0.5 - c.y) * n.y + (p.getZ() + 0.5 - c.z) * n.z >= 0.2;
    }

    /**
     * The far place as its far side is meshed from it: blocks behind the far disc's plane, which the far side does not
     * draw, read as air there, so the faces of the ground the plane cuts through are drawn instead of culled against
     * them. Those faces would take the light of the solid ground behind them, which is none: instead they take the
     * light of the open spaces round the block they belong to, so the top of a floor cut open is lit like the floor
     * and the earth under it stays dark. Everything else (tint, shade, block entities, height) is the place's own.
     */
    private static final class Cut implements BlockAndTintGetter {
        private final BlockAndTintGetter real;
        private final PortalFrame far;
        private final net.minecraft.core.Direction forward;

        Cut(BlockAndTintGetter real, PortalFrame far) {
            this.real = real;
            this.far = far;
            this.forward = net.minecraft.core.Direction.getNearest(far.n().x, far.n().y, far.n().z);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return ahead(far, pos) ? real.getBlockState(pos) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return ahead(far, pos) ? real.getFluidState(pos) : net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return real.getBlockEntity(pos);
        }

        @Override
        public ModelData getModelData(BlockPos pos) {
            return real.getModelData(pos);
        }

        @Override
        public net.neoforged.neoforge.common.world.AuxiliaryLightManager getAuxLightManager(net.minecraft.world.level.ChunkPos pos) {
            return real.getAuxLightManager(pos);
        }

        @Override
        public float getShade(net.minecraft.core.Direction direction, boolean shade) {
            return real.getShade(direction, shade);
        }

        @Override
        public float getShade(float normalX, float normalY, float normalZ, boolean shade) {
            return real.getShade(normalX, normalY, normalZ, shade);
        }

        @Override
        public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() {
            return real.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, net.minecraft.world.level.ColorResolver resolver) {
            return real.getBlockTint(pos, resolver);
        }

        @Override
        public int getBrightness(net.minecraft.world.level.LightLayer layer, BlockPos pos) {
            if (ahead(far, pos)) return real.getBrightness(layer, pos);
            BlockPos front = pos.relative(forward);
            int best = 0;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos q = front.relative(d);
                if (!ahead(far, q) || real.getBlockState(q).isSolidRender(real, q)) continue;
                best = Math.max(best, real.getBrightness(layer, q));
            }
            return best;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int amount) {
            if (ahead(far, pos)) return real.getRawBrightness(pos, amount);
            return Math.max(getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) - amount, getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos));
        }

        @Override
        public boolean canSeeSky(BlockPos pos) {
            return ahead(far, pos) ? real.canSeeSky(pos) : getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) >= 15;
        }

        @Override
        public int getHeight() {
            return real.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return real.getMinBuildHeight();
        }
    }

    private static int layer(RenderType t) {
        for (int i = 0; i < LAYERS.length; i++) if (LAYERS[i] == t) return i;
        return t.sortOnUpload() ? 3 : 0;
    }

    /** Collects block vertices, already carried into the space behind the near disc (relative to its centre). */
    private static final class Sink implements VertexConsumer {
        private final Matrix4f m;
        private final Matrix3f n;
        private final float[][] data = new float[LAYERS.length][];
        private final int[] counts = new int[LAYERS.length];
        int layer;
        private float[] cur;
        private int at = -1;
        private final Vector3f v = new Vector3f();

        Sink(Matrix4f m, Matrix3f n) {
            this.m = m;
            this.n = n;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            float[] d = data[layer];
            int c = counts[layer];
            if (d == null) d = data[layer] = new float[STRIDE * 256];
            if ((c + 1) * STRIDE > d.length) d = data[layer] = Arrays.copyOf(d, d.length * 2);
            m.transformPosition(x, y, z, v);
            at = c * STRIDE;
            d[at] = v.x; d[at + 1] = v.y; d[at + 2] = v.z;
            d[at + 3] = Float.intBitsToFloat(0xFFFFFFFF);
            d[at + 4] = 0; d[at + 5] = 0;
            d[at + 6] = Float.intBitsToFloat(LightTexture.FULL_BRIGHT);
            d[at + 7] = 0; d[at + 8] = 1; d[at + 9] = 0;
            counts[layer] = c + 1;
            cur = d;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            cur[at + 3] = Float.intBitsToFloat((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            cur[at + 4] = u;
            cur[at + 5] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            cur[at + 6] = Float.intBitsToFloat((v & 0xFFFF) << 16 | (u & 0xFFFF));
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            n.transform(x, y, z, v);
            cur[at + 7] = v.x; cur[at + 8] = v.y; cur[at + 9] = v.z;
            return this;
        }

        void finish(Section s) {
            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
            boolean any = false;
            for (int l = 0; l < LAYERS.length; l++) {
                counts[l] -= counts[l] % 4;
                float[] d = data[l];
                for (int i = 0; i < counts[l]; i++) {
                    int o = i * STRIDE;
                    minX = Math.min(minX, d[o]); maxX = Math.max(maxX, d[o]);
                    minY = Math.min(minY, d[o + 1]); maxY = Math.max(maxY, d[o + 1]);
                    minZ = Math.min(minZ, d[o + 2]); maxZ = Math.max(maxZ, d[o + 2]);
                    any = true;
                }
            }
            if (!any) {
                s.data = null;
                s.counts = null;
                return;
            }
            s.data = data;
            s.counts = counts;
            s.minX = minX; s.minY = minY; s.minZ = minZ;
            s.maxX = maxX; s.maxY = maxY; s.maxZ = maxZ;
        }
    }

    /** Iris, reached by name so the mod neither needs it nor breaks without it. */
    private static final class IrisHook {
        private static final java.lang.invoke.MethodHandle SHADOW;

        static {
            java.lang.invoke.MethodHandle h = null;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object instance = api.getMethod("getInstance").invoke(null);
                h = java.lang.invoke.MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass",
                        java.lang.invoke.MethodType.methodType(boolean.class)).bindTo(instance);
            } catch (Throwable ignored) {
            }
            SHADOW = h;
        }

        private static java.lang.reflect.Field blockTarget;
        private static java.lang.reflect.Method bind;
        private static boolean looked;

        /**
         * With a pack running, binds the target its block programs draw into (before translucent things) and returns
         * true; otherwise leaves the main target bound and returns false.
         */
        static boolean bindBlockTarget() {
            ShaderInstance solid = net.minecraft.client.renderer.GameRenderer.getRendertypeSolidShader();
            if (solid == null || !solid.getClass().getName().startsWith("net.irisshaders.")) return false;
            try {
                if (!looked) {
                    looked = true;
                    for (Class<?> k = solid.getClass(); k != null && blockTarget == null; k = k.getSuperclass()) {
                        try {
                            blockTarget = k.getDeclaredField("writingToBeforeTranslucent");
                        } catch (NoSuchFieldException ignored) {
                        }
                    }
                    if (blockTarget != null) {
                        blockTarget.setAccessible(true);
                        Object fb = blockTarget.get(solid);
                        bind = fb == null ? null : fb.getClass().getMethod("bind");
                    }
                }
                if (blockTarget == null || bind == null) return false;
                Object fb = blockTarget.get(solid);
                if (fb == null) return false;
                bind.invoke(fb);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        /** Whether a shader pack is drawing the level right now. */
        static boolean packActive() {
            ShaderInstance solid = net.minecraft.client.renderer.GameRenderer.getRendertypeSolidShader();
            return solid != null && solid.getClass().getName().startsWith("net.irisshaders.");
        }

        static boolean shadowPass() {
            if (SHADOW == null) return false;
            try {
                return (boolean) SHADOW.invokeExact();
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
