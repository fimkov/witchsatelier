package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.windowway.FarRegion;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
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
 * <p>The blocks around the partner are meshed section by section, on a thread of its own, straight into the space
 * behind the near disc, and kept on the card. Each frame the disc punches a hole in the depth buffer (only where
 * nothing stands in front of it); the screen is cut to the disc's box and the rest of that box made nearer than
 * anything ({@link Opening}), and the sections in the cone through the rim are drawn with the ordinary block programs,
 * one call each. Nothing is cut or copied per face in the frame. Nothing of the level renderer is swapped or run
 * twice, so Sodium keeps its own section lists, and under an Iris shader pack the far side is lit, fogged and shaded
 * by the pack like everything else in the frame.</p>
 *
 * <p>The same meshes stand in for the place itself the moments after she steps through, until the level renderer has
 * built it ({@link #steppedThrough}).</p>
 */
final class FarSide {
    private FarSide() {}

    static final int RADIUS = FarRegion.RADIUS;
    /** A section that takes longer than this to mesh is looked at again less often. */
    private static final long REFRESH_NANOS = 1_000_000L;
    private static final int REFRESH_TICKS = 160;
    private static final int RIM_SEGMENTS = 32;
    static final int STRIDE = 10;
    /** At most this many faces a frame; the sections nearest the far disc come first, so a crowded view thins out at its far end. */
    private static final int MAX_QUADS = FarBudget.MAX_QUADS;
    private static final RenderType[] LAYERS = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent(), RenderType.tripwire()};

    private static final Map<Long, View> VIEWS = new HashMap<>();
    /** What the depth was in an opening's box before it was punched: of a far side, and of a window seen inside one. */
    private static final DepthCopy MAIN_DEPTH = new DepthCopy(), NESTED_DEPTH = new DepthCopy();

    /** A copy of part of the depth buffer: the whole of it is allocated, only the box asked for is copied. */
    static final class DepthCopy {
        int id = -1;
        private int w, h;

        /** Copies the box {@code x0..x1, y0..y1} of the viewport {@code vp} from the target bound for drawing. */
        void take(int[] vp, int x0, int y0, int x1, int y1) {
            if (id < 0) id = GlStateManager._genTexture();
            GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(id);
            int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
            if (vp[2] != w || vp[3] != h) {
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, vp[0], vp[1], vp[2], vp[3], 0);
                w = vp[2];
                h = vp[3];
            } else if (x1 > x0 && y1 > y0) {
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x0, y0, vp[0] + x0, vp[1] + y0, x1 - x0, y1 - y0);
            }
            if (read != draw) GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        }
    }
    private static long frame;

    /** A block changed on the client; any far side that shows it re-meshes the sections around it. */
    static void blockChanged(BlockPos pos) {
        if (VIEWS.isEmpty()) return;
        for (View v : allViews()) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Section s = v.sections.get(SectionPos.asLong(SectionPos.blockToSectionCoord(pos.getX() + dx),
                        SectionPos.blockToSectionCoord(pos.getY() + dy), SectionPos.blockToSectionCoord(pos.getZ() + dz)));
                if (s != null) s.dirty = true;
            }
        }
    }

    static void sectionChanged(int sx, int sy, int sz) {
        if (VIEWS.isEmpty()) return;
        for (View v : allViews()) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                Section s = v.sections.get(SectionPos.asLong(sx + dx, sy + dy, sz + dz));
                if (s != null) s.dirty = true;
            }
        }
    }

    /** No windows here any more. A landing, and the far side she just stepped into, stand in until they are done. */
    static void clear() {
        for (View v : VIEWS.values()) if (v != stepped) v.retire();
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
        for (int i = out.size() - 1; i >= 0; i--) if (out.get(i).air != null) out.add(out.get(i).air);
        return out;
    }

    /** Iris draws its shadow map with the level's own stage events; the far side stays out of it. */
    static boolean shadowPass() {
        return IrisHook.shadowPass();
    }

    /** With a shader pack, binds the target it draws blocks into and returns true; otherwise leaves the main one bound. */
    static boolean bindLevelTarget() {
        return IrisHook.bindBlockTarget();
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
        Matrix3f deck = deck(near);
        aboard(deck);
        try {
            return draw(near, near.kept(), far, e, open, snap, deck);
        } finally {
            ashore(deck);
        }
    }

    /**
     * How a ship has turned the window kept at {@code f.kept()}, or null for a window that is on none. Behind a window
     * aboard everything is meshed and placed as if the ship lay still where it is kept, and the eye were carried there;
     * the whole of it is then turned with the ship.
     */
    private static Matrix3f deck(PortalFrame f) {
        if (!f.aboard()) return null;
        Vec3 x = PortalFrame.movedDir(f.kept(), f, new Vec3(1, 0, 0)), y = PortalFrame.movedDir(f.kept(), f, new Vec3(0, 1, 0)),
                z = PortalFrame.movedDir(f.kept(), f, new Vec3(0, 0, 1));
        return new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z),
                new Vector3f((float) z.x, (float) z.y, (float) z.z));
    }

    private static void aboard(Matrix3f deck) {
        if (deck == null) return;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(new Matrix4f(deck));
        RenderSystem.applyModelViewMatrix();
    }

    private static void ashore(Matrix3f deck) {
        if (deck == null) return;
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static boolean draw(PortalFrame seenNear, PortalFrame near, PortalFrame seenFar, RenderLevelStageEvent e, double open, SnapshotLevel snap, Matrix3f deck) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return false;
        PortalFrame far = seenFar.kept();
        View view = VIEWS.get(near.id());
        if (view == null || !view.near.samePlace(near) || !view.far.samePlace(far) || view.snap != snap || (snap == null && view.level != level)) {
            View old = VIEWS.put(near.id(), view = new View(near, far, snap == null ? level : null, snap));
            if (old != null) old.retire();
        }
        view.usedAt = frame;
        view.deck = deck;
        long started = System.nanoTime();
        view.sail(seenFar, level);
        view.build(level);
        if (!view.anyBuilt) {
            if (TIMING) statNanos += System.nanoTime() - started;
            return false;
        }

        Vec3 cam = PortalFrame.moved(seenNear, near, e.getCamera().getPosition());
        Quaternionf look = new Quaternionf(e.getCamera().rotation());
        if (deck != null) look = new Matrix3f(deck).transpose().getNormalizedRotation(new Quaternionf()).mul(look);
        Vec3 c = near.center().subtract(cam);
        double r = near.discRadius() * Math.max(0.02, Math.min(1, open));
        // the view of this frame, as WindowwayClient builds it: Sodium leaves the event's own frustum stale
        Matrix4f viewProj = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        if (deck != null) viewProj.mul(new Matrix4f(deck));
        FarBudget.OnScreen seen = FarBudget.onScreen(near, c, r, viewProj);
        // none of the disc is on screen: there is nothing of its far side to draw, and nothing to fall back to
        if (seen == null) {
            if (TIMING) statNanos += System.nanoTime() - started;
            return true;
        }
        double size = r * Math.abs(e.getProjectionMatrix().m11()) / Math.max(c.length(), r);
        double area = size * size * Math.max(0.2, Math.abs(near.n().dot(c)) / Math.max(1e-6, c.length()));
        FarBudget.Share share = share(near.id(), area, size);
        Cone cone = new Cone(near, c, r, viewProj);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // a shader pack holds block entities and creatures back and draws them in one go later; whatever stands in
        // front of the opening (the wall's own stand-in blocks among it) has to be in the depth buffer first
        long flushStarted = System.nanoTime();
        buffers.endBatch();
        if (TIMING) statFirstFlushNanos += System.nanoTime() - flushStarted;
        // a disc wholly hidden last frame (behind a wall, a pillar, a crowd) is only asked again whether any of it shows
        view.poll();
        boolean hidden = view.hidden;
        long punchStarted = System.nanoTime();
        Opening hole = punch(near, cam, mc, r, view, seen, hidden);
        if (TIMING) statPunchNanos += System.nanoTime() - punchStarted;
        if (hidden || hole == null) {
            if (TIMING) statNanos += System.nanoTime() - started;
            return true;
        }

        // the meshes lie round a block corner near the far disc, not round the disc itself (see View#shift)
        Vec3 m = c.add(view.shift.x, view.shift.y, view.shift.z);
        float ox = (float) m.x, oy = (float) m.y, oz = (float) m.z;
        float[] lights = view.level != null ? view.toMesh(FarLights.around(level, seenNear, e.getPartialTick().getGameTimeDeltaPartialTick(false))) : null;
        List<Section> shown = view.visible(cone, ox, oy, oz, share, lights);
        // everything from here to the end of the opening is kept inside the disc by the card itself: the screen is cut
        // to the disc's box, and the rest of that box is made nearer than anything for as long as the far side draws
        double time = level.getGameTime() + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        // windows inside the far side that show their own far side (one level deep), the rest a plain disc
        List<PortalFrame> through = view.level != null && !seenFar.aboard() && c.length() < NESTED_REACH ? nestedWindows(view, cam) : List.of();
        if (view.air != null) view.air.pass(near, seenFar, cam, cone, share);
        List<Later> inner = new ArrayList<>();
        hole.open(mc);
        try {
            for (int l : OPAQUE) {
                drawLayer(view, shown, l, m, null, lights, ox, oy, oz, buffers);
                drawAir(view.air, l, buffers);
            }
            nestedDiscs(view, cone, cam, ox, oy, oz, time, through);
            // a snapshot holds no creatures and no block entities: through it only the blocks are seen
            if (view.level != null) {
                long thingsStarted = System.nanoTime();
                things(view, cone, cam, look, e, mc, buffers, share.reach());
                if (TIMING) statThingsNanos += System.nanoTime() - thingsStarted;
            }
            if (!through.isEmpty()) {
                long nestedStarted = System.nanoTime();
                drawNested(view, hole, through, cam, mc, buffers, inner, time, cone, ox, oy, oz);
                if (TIMING) statNestedNanos += System.nanoTime() - nestedStarted;
            }
        } finally {
            hole.close(mc);
        }
        Later later = new Later(view, cone, shown, m, ox, oy, oz, lights, cam, hole, size,
                look, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        later.inner().addAll(inner);
        LATER.add(later);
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
     * The far side of the window she just stepped through in this level, drawn where it lies until the level renderer
     * has built that place: it was in view only through the window, so nothing there may have been built yet, and the
     * first frames on the far side would show the sky, or what lies behind the far window's wall, through it.
     */
    private static View stepped;
    private static long steppedUntil;
    private static final long STEPPED_MS = 4000;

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
        if (landing == null || landing.snap != snap || !landing.far.samePlace(far.kept())) {
            if (landing != null) landing.retire();
            landing = new View(null, far.kept(), null, snap);
        }
        landing.sail(far, mc.level);
        return drawInPlace(landing, e, null);
    }

    /**
     * She is held at a disc while the server takes her to a far place or another dimension: the snapshot she will land
     * in is meshed now, off the frame, so it stands round her from the first frame there instead of coming up piece by piece.
     */
    static void prepareLanding(SnapshotLevel snap, PortalFrame far) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || snap == null) return;
        if (landing == null || landing.snap != snap || !landing.far.samePlace(far.kept())) {
            if (landing != null) landing.retire();
            landing = new View(null, far.kept(), null, snap);
        }
        landing.sail(far, mc.level);
        landing.usedAt = frame;
        landing.build(mc.level);
    }

    /**
     * She was stepped through {@code near} to {@code far} by this client: the far side she was looking at, meshed and on
     * the card already, stands in for that place until the level renderer has built it.
     */
    static void steppedThrough(PortalFrame near, PortalFrame far) {
        View v = VIEWS.get(near.id());
        if (v == null || v.retired || v.level == null || !v.far.samePlace(far.kept()) || !v.anyBuilt) return;
        v.sail(far, v.level);
        stepped = v;
        steppedUntil = System.currentTimeMillis() + STEPPED_MS;
    }

    /** Draws the far side she just stepped into where it lies, while some of it is not built yet. */
    static void drawStepped(RenderLevelStageEvent e) {
        View v = stepped;
        if (v == null) return;
        Minecraft mc = Minecraft.getInstance();
        PortalFrame now = WindowwayClient.frame(v.seen.id());
        if (now != null && now.samePlace(v.seen) && mc.level != null) v.sail(now, mc.level);
        if (v.retired || mc.level != v.level || System.currentTimeMillis() > steppedUntil
                // drawn in the far place itself: carried back from the space behind the near disc it was meshed into
                || !drawInPlace(v, e, new Matrix3f(v.normals).transpose())) {
            stepped = null;
            if (!VIEWS.containsValue(v)) v.retire();
        }
    }

    /**
     * Draws {@code view} where it lies, turned by {@code turn} (from the space it was meshed into back to the world's,
     * or null), but only its sections the level renderer has not built: where it has, the world itself shows.
     */
    private static boolean drawInPlace(View view, RenderLevelStageEvent e, Matrix3f turn) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return false;
        view.usedAt = frame;
        view.build(level);
        boolean round = view.air != null && drawInPlace(view.air, e, null);
        // a ship this client has is there already
        if (view.seen.aboard() && WindowwayClient.has(level, view.seen)) return round;
        // whatever is on the card already stands in: the rest comes in over the next frames
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = PortalFrame.moved(view.far, view.seen, view.origin).subtract(cam);
        Matrix3f deck = deck(view.seen);
        if (deck != null) turn = turn == null ? deck : deck.mul(turn);
        List<Section> shown = new ArrayList<>();
        boolean left = false;
        for (Section s : view.byDistance) {
            if (s.quads == 0 && s.installed) continue;
            if (built(mc, level, s.key)) continue;
            left = true;
            if (s.uploaded && s.quads > 0) shown.add(s);
        }
        if (!left) return round;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (int l : OPAQUE) drawLayer(view, shown, l, c, turn, null, 0, 0, 0, buffers);
        // the level renderer draws no creature in a section it has not built: those standing in one are drawn here
        // nor any chest or banner
        if (view.level != null) standingIn(mc, level, view, shown, cam, e.getPartialTick().getGameTimeDeltaPartialTick(false), buffers);
        LATER.add(new Later(view, null, shown, c, 0, 0, 0, null, cam, null, 0, new Quaternionf(), 0, turn));
        return true;
    }

    /** The creatures and block entities round a stand-in that stand where the level renderer has not built yet, drawn where they are. */
    private static void standingIn(Minecraft mc, ClientLevel level, View view, List<Section> shown, Vec3 cam, float pt, MultiBufferSource.BufferSource buffers) {
        var entities = mc.getEntityRenderDispatcher();
        PoseStack pose = new PoseStack();
        AABB region = new AABB(view.seen.center(), view.seen.center()).inflate(RADIUS);
        int left = MAX_CREATURES;
        boolean any = false;
        for (Entity en : level.getEntities((Entity) null, region, x -> !x.isRemoved() && x != mc.getCameraEntity())) {
            if (left <= 0) break;
            if (built(mc, level, SectionPos.asLong(en.blockPosition()))) continue;
            left--;
            Vec3 at = en.getPosition(pt).subtract(cam);
            try {
                entities.render(en, at.x, at.y, at.z, net.minecraft.util.Mth.lerp(pt, en.yRotO, en.getYRot()), pt, pose, buffers,
                        entities.getPackedLightCoords(en, pt));
                any = true;
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.debug("stand-in entity {} failed", en, t);
            }
        }
        var blockEntities = mc.getBlockEntityRenderDispatcher();
        int more = MAX_BLOCK_ENTITIES;
        for (Section s : shown) {
            if (s.blockEntities == null) continue;
            for (BlockPos p : s.blockEntities) {
                if (more-- <= 0) break;
                BlockEntity be = level.getBlockEntity(p);
                if (be == null) continue;
                pose.pushPose();
                pose.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
                blockEntities.render(be, pt, pose, buffers);
                pose.popPose();
                any = true;
            }
        }
        // they stand where they are: a shader pack draws them with the level's own creatures, later in the frame
        if (any && !IrisHook.packActive()) buffers.endBatch();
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
        if (landing != null) landing.retire();
        landing = null;
    }

    private static final boolean TIMING = System.getProperty("witchsatelier.visualcheck") != null;
    private static long spent, timed;
    /** What the far sides cost in the frames since the dev checks last asked: sections and faces looked at and drawn. */
    private static long statNanos, statMeshNanos, statPunchNanos, statFxNanos, statThingsNanos, statUploadNanos, statNestedNanos, statCreatureNanos, statFlushNanos, statFirstFlushNanos;
    private static int statSections, statSectionsDrawn, statQuads, statCalls, statDrawn, statMeshed, statUploaded;

    /** The counters since the last call, as one line for the dev checks' log; they start again from nothing. */
    static String stats() {
        String out = String.format("draw %.2f ms (flush %.2f, punch %.2f, nested %.2f, things %.2f [creatures %.2f, flush %.2f], magic %.2f: " + FarLook.stats() + ", upload %d in %.2f), mesh %d in %.2f ms off the frame, sections %d/%d, faces %d in %d calls",
                statNanos / 1e6, statFirstFlushNanos / 1e6, statPunchNanos / 1e6, statNestedNanos / 1e6, statThingsNanos / 1e6, statCreatureNanos / 1e6, statFlushNanos / 1e6, statFxNanos / 1e6, statUploaded, statUploadNanos / 1e6,
                statMeshed, statMeshNanos / 1e6, statSectionsDrawn, statSections, statDrawn, statCalls);
        statNanos = statMeshNanos = statPunchNanos = statFxNanos = statThingsNanos = statNestedNanos = statUploadNanos = statCreatureNanos = statFlushNanos = statFirstFlushNanos = 0;
        statSections = statSectionsDrawn = statQuads = statCalls = statDrawn = statMeshed = statUploaded = 0;
        return out;
    }

    private static final int[] OPAQUE = {0, 1, 2}, SEE_THROUGH = {3, 4};

    /**
     * What waits for the translucent part of the frame: water and glass panes are drawn after the world's own, and then
     * the magic round the far window ({@link FarLook}), seen by the eye at {@code cam} turned {@code look}. {@code c} is
     * where the meshes are drawn from, relative to the eye, turned by {@code turn}; {@code hole} is the opening the far
     * side is kept inside, null where it is drawn in place.
     */
    private record Later(View view, Cone cone, List<Section> shown, Vec3 c, float ox, float oy, float oz, float[] lights,
                         Vec3 cam, Opening hole, double size, Quaternionf look, float pt, Matrix3f turn, List<Later> inner) {
        Later(View view, Cone cone, List<Section> shown, Vec3 c, float ox, float oy, float oz, float[] lights, Vec3 cam, Opening hole,
              double size, Quaternionf look, float pt) {
            this(view, cone, shown, c, ox, oy, oz, lights, cam, hole, size, look, pt, null, new ArrayList<>());
        }

        Later(View view, Cone cone, List<Section> shown, Vec3 c, float ox, float oy, float oz, float[] lights, Vec3 cam, Opening hole,
              double size, Quaternionf look, float pt, Matrix3f turn) {
            this(view, cone, shown, c, ox, oy, oz, lights, cam, hole, size, look, pt, turn, new ArrayList<>());
        }
    }

    private static final List<Later> LATER = new ArrayList<>();

    /** A far side drawn this small on screen (its radius's part of half the screen's height) shows no magic: too small to see it. */
    private static final double FX_SIZE = 0.04;

    /**
     * The see-through layers of every far side drawn this frame. A shader pack draws translucent things in a pass
     * of their own after it has lit the solid world, so they have to come at the same point of the frame.
     */
    static void drawTranslucent() {
        if (LATER.isEmpty()) return;
        long started = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        int fx = 0;
        for (Later l : LATER) {
            View v = l.view();
            if (v.retired) continue;
            Opening hole = l.hole();
            Matrix3f deck = hole == null ? null : v.deck;
            aboard(deck);
            if (hole != null) hole.reopen(mc);
            try {
                for (int layer : SEE_THROUGH) {
                    drawLayer(v, l.shown(), layer, l.c(), l.turn(), l.lights(), l.ox(), l.oy(), l.oz(), buffers);
                    if (hole != null) drawAir(v.air, layer, buffers);
                }
                // the magic round the far window, for the two biggest far sides on screen at most
                if (l.cone() != null && v.near != null && v.level != null && l.size() >= FX_SIZE && fx++ < 2) {
                    long fxStarted = System.nanoTime();
                    try {
                        FarLook.draw(v.near, v.seen, l.cone(), l.cam(), l.look(), l.pt(), buffers);
                    } catch (Throwable t) {
                        WitchsAtelier.LOGGER.debug("far side magic failed", t);
                    }
                    if (TIMING) statFxNanos += System.nanoTime() - fxStarted;
                }
                // the windows seen inside this far side, each inside its own opening within this one
                for (Later in : l.inner()) {
                    if (in.view().retired) continue;
                    in.hole().reopen(mc);
                    try {
                        for (int layer : SEE_THROUGH) drawLayer(in.view(), in.shown(), layer, in.c(), in.turn(), null, 0, 0, 0, buffers);
                    } finally {
                        in.hole().close(mc);
                    }
                }
            } finally {
                if (hole != null) hole.close(mc);
                ashore(deck);
            }
            // a far side in another kind of dimension: its depth is kept for the destination's air over the finished frame
            FarAtmosphere.Look look = hole == null ? null : FarAtmosphere.of(v.snap, v.seen, IrisHook.packActive());
            if (look != null) {
                boolean packTarget = IrisHook.bindBlockTarget();
                FarAtmosphere.capture(hole, look);
                if (packTarget) mc.getMainRenderTarget().bindWrite(false);
            }
        }
        LATER.clear();
        if (TIMING) statNanos += System.nanoTime() - started;
    }

    private static final Matrix4f MV = new Matrix4f();

    /**
     * One block layer of the sections {@code shown}, from the card: one program set up, then one call a section. The
     * meshes lie round the near disc; they are drawn at {@code o} from the eye, turned by {@code turn} (null: as they
     * are). Sections lit by a held light ({@code lights}) are copied into the frame instead, with that light laid on.
     */
    private static void drawLayer(View v, List<Section> shown, int l, Vec3 o, Matrix3f turn, float[] lights, float ox, float oy, float oz,
                                  MultiBufferSource.BufferSource buffers) {
        boolean any = false, anyLit = false;
        for (Section s : shown) {
            if (s.vbo[l] == null) continue;
            if (s.lit) anyLit = true;
            else any = true;
        }
        // under a shader pack plain cutout blocks come out blank outside of terrain; the mipped kind draws the same
        RenderType type = l == 2 && IrisHook.packActive() ? LAYERS[1] : LAYERS[l];
        if (any) {
            type.setupRenderState();
            try {
                ShaderInstance shader = RenderSystem.getShader();
                if (shader != null) {
                    Matrix4f mv = MV.set(RenderSystem.getModelViewMatrix());
                    com.mojang.blaze3d.shaders.Uniform chunk = shader.CHUNK_OFFSET;
                    Vector3f off = new Vector3f((float) o.x, (float) o.y, (float) o.z);
                    if (chunk != null) {
                        // the plain block shaders take their fog from the position before the view: it has to be the
                        // position relative to the eye, as the level's own sections give it
                        if (turn != null) {
                            mv.mul(new Matrix4f(turn));
                            new Matrix3f(turn).transpose().transform(off);
                        }
                    } else {
                        mv.translate(off);
                        if (turn != null) mv.mul(new Matrix4f(turn));
                    }
                    shader.setDefaultUniforms(VertexFormat.Mode.QUADS, mv, RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
                    shader.apply();
                    if (chunk != null) {
                        chunk.set(off.x, off.y, off.z);
                        chunk.upload();
                    }
                    for (Section s : shown) {
                        VertexBuffer b = s.vbo[l];
                        if (b == null || s.lit) continue;
                        b.bind();
                        b.draw();
                        if (TIMING) statCalls++;
                    }
                    if (chunk != null) chunk.set(0f, 0f, 0f);
                    shader.clear();
                }
            } finally {
                VertexBuffer.unbind();
                type.clearRenderState();
            }
        }
        if (anyLit) {
            VertexConsumer out = buffers.getBuffer(type);
            for (Section s : shown) {
                if (!s.lit || s.counts == null || s.counts[l] == 0) continue;
                float[] d = s.data[l];
                for (int i = 0; i < s.counts[l]; i++) emit(out, d, i * STRIDE, ox, oy, oz, lights);
            }
            buffers.endBatch(type);
        }
    }

    /**
     * One layer of the world round a ship, as a window aboard looks out on it ({@link View#pass}). What the far disc's
     * plane cuts through is copied into the frame without the faces behind the plane, which would stand before the disc.
     */
    private static void drawAir(View air, int l, MultiBufferSource.BufferSource buffers) {
        if (air == null || air.cone == null) return;
        drawLayer(air, air.whole, l, air.at, air.turned, null, 0, 0, 0, buffers);
        VertexConsumer out = null;
        RenderType type = l == 2 && IrisHook.packActive() ? LAYERS[1] : LAYERS[l];
        float ox = (float) air.at.x, oy = (float) air.at.y, oz = (float) air.at.z;
        Vector3f v = new Vector3f();
        float[] q = new float[4 * STRIDE];
        for (Section s : air.cut) {
            if (s.counts == null || s.counts[l] == 0) continue;
            float[] d = s.data[l];
            for (int i = 0; i + 3 < s.counts[l]; i += 4) {
                System.arraycopy(d, i * STRIDE, q, 0, q.length);
                float x = 0, y = 0, z = 0;
                for (int k = 0; k < 4; k++) {
                    int o = k * STRIDE;
                    air.turned.transform(q[o], q[o + 1], q[o + 2], v);
                    q[o] = v.x; q[o + 1] = v.y; q[o + 2] = v.z;
                    air.turned.transform(q[o + 7], q[o + 8], q[o + 9], v);
                    q[o + 7] = v.x; q[o + 8] = v.y; q[o + 9] = v.z;
                    x += q[o] / 4; y += q[o + 1] / 4; z += q[o + 2] / 4;
                }
                if (air.cone.dist(air.cone.count - 1, x + ox, y + oy, z + oz) < 0) continue;
                if (out == null) out = buffers.getBuffer(type);
                for (int k = 0; k < 4; k++) emit(out, q, k * STRIDE, ox, oy, oz, null);
            }
        }
        if (out != null) buffers.endBatch(type);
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

    /** At most this many creatures and this many block entities are drawn into one far side a frame, the nearest to its disc first. */
    private static final int MAX_CREATURES = 24, MAX_BLOCK_ENTITIES = 64;

    /**
     * Creatures and block entities on the far side that can be seen through the opening, within {@code reach} of the
     * far disc, the nearest first and only so many of them.
     */
    private static void things(View view, Cone cone, Vec3 cam, Quaternionf look, RenderLevelStageEvent e, Minecraft mc, MultiBufferSource.BufferSource buffers, float reach) {
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PortalFrame near = view.near;
        PoseStack pose = new PoseStack();
        boolean any = creaturesSeen(view.seen, near, cone, cam, look, pt, pose, buffers, mc, e, reach);
        // pictures on a ship's walls, and whatever else is kept with its blocks
        if (view.seen.aboard()) any |= creaturesSeen(view.far, near, cone, cam, look, pt, pose, buffers, mc, e, reach);
        int[] left = {MAX_BLOCK_ENTITIES};
        any |= blockEntities(view, view.far, near, cone, cam, look, pt, pose, buffers, mc, reach, left);
        if (view.air != null) any |= blockEntities(view.air, view.seen, near, cone, cam, look, pt, pose, buffers, mc, reach, left);
        long flushStarted = System.nanoTime();
        if (any) buffers.endBatch();
        if (TIMING) statFlushNanos += System.nanoTime() - flushStarted;
    }

    private static boolean creaturesSeen(PortalFrame far, PortalFrame near, Cone cone, Vec3 cam, Quaternionf look, float pt, PoseStack pose,
                                         MultiBufferSource.BufferSource buffers, Minecraft mc, RenderLevelStageEvent e, float reach) {
        var entities = mc.getEntityRenderDispatcher();
        AABB region = new AABB(far.center(), far.center()).inflate(Math.min(RADIUS, reach));
        // the creatures are drawn for an eye looking out of the far window: name tags turn to it and show within its
        // reach, and not to the eye here, which may be a thousand blocks off and look another way
        THROUGH.place(PortalFrame.mapPoint(near, far, cam), PortalFrame.rotation(near, far).mul(new Quaternionf(look)));
        entities.prepare(mc.level, THROUGH, mc.crosshairPickEntity);
        long started = System.nanoTime();
        try {
            return creatures(far, near, cone, cam, PortalFrame.rotation(far, near), pt, region, pose, buffers, mc);
        } finally {
            entities.prepare(mc.level, e.getCamera(), mc.crosshairPickEntity);
            if (TIMING) statCreatureNanos += System.nanoTime() - started;
        }
    }

    /** The block entities {@code view} holds, carried from where they lie by {@code far} to behind the near disc. */
    private static boolean blockEntities(View view, PortalFrame far, PortalFrame near, Cone cone, Vec3 cam, Quaternionf look, float pt, PoseStack pose,
                                         MultiBufferSource.BufferSource buffers, Minecraft mc, float reach, int[] left) {
        var blockEntities = mc.getBlockEntityRenderDispatcher();
        // block entities too are drawn for the eye looking out of the far window: the wall round a window standing in
        // the far side shows its face toward that window only to an eye in front of it, and the eye here, a thousand
        // blocks off, is in front of it or not by chance
        var eye = blockEntities.camera;
        THROUGH.place(PortalFrame.mapPoint(near, far, cam), PortalFrame.rotation(near, far).mul(new Quaternionf(look)));
        blockEntities.camera = THROUGH;
        Quaternionf rot = PortalFrame.rotation(far, near);
        boolean any = false;
        try {
            for (Section s : view.byDistance) {
                if (left[0] <= 0 || s.order > reach + 14) break;
                if (s.blockEntities == null) continue;
                for (int i = 0; i < s.blockEntities.size() && left[0] > 0; i++) {
                    BlockPos p = s.blockEntities.get(i);
                    Vec3 mid = Vec3.atCenterOf(p);
                    // a block behind the plane of the disc would stand before it
                    if (view.round && far.side(mid) < 0.2) continue;
                    Vec3 at = PortalFrame.mapPoint(far, near, mid).subtract(cam);
                    if (!cone.touchesSphere((float) at.x, (float) at.y, (float) at.z, 1.6f)) continue;
                    BlockEntity be = mc.level.getBlockEntity(p);
                    if (be == null) continue;
                    @SuppressWarnings({"unchecked", "rawtypes"})
                    net.minecraft.client.renderer.blockentity.BlockEntityRenderer<BlockEntity> renderer =
                            (net.minecraft.client.renderer.blockentity.BlockEntityRenderer) blockEntities.getRenderer(be);
                    if (renderer == null) continue;
                    left[0]--;
                    Vec3 there = PortalFrame.mapPoint(far, near, Vec3.atLowerCornerOf(p)).subtract(cam);
                    pose.pushPose();
                    pose.translate(there.x, there.y, there.z);
                    pose.mulPose(rot);
                    try {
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
        return any;
    }

    // ---- windows inside a far side ----------------------------------------------------------------------------------

    /** At most this many windows a frame show their own far side inside a far side; the rest show the plain disc. */
    private static final int MAX_NESTED = 2;
    /** Only while the eye is this near the window it looks through: further off the window inside is a few pixels. */
    private static final double NESTED_REACH = 16;
    /** How deep a far side seen inside a far side is drawn, of {@link #RADIUS}, and how many faces it may take. */
    private static final double NESTED_DEPTH_SHARE = 0.6;
    private static final int NESTED_QUADS = 40_000;
    private static int nestedThisFrame;
    /** For the dev checks: {@code -Pfxoff=nonested} keeps the plain discs, to measure what the nested views cost. */
    private static final boolean NO_NESTED = System.getProperty("witchsatelier.fxoff", "").contains("nonested");

    /**
     * The windows in {@code view}'s far side that show their own far side there, the nearest to the far window first:
     * joined, open, leading somewhere this client has, and facing the eye carried through.
     */
    private static List<PortalFrame> nestedWindows(View view, Vec3 cam) {
        PortalFrame near = view.near, far = view.far;
        Minecraft mc = Minecraft.getInstance();
        if (near == null || mc.level == null || nestedThisFrame >= MAX_NESTED || NO_NESTED
                || !com.fimkov.witchsatelier.config.ClientConfig.nestedWindows()) return List.of();
        Vec3 eye = PortalFrame.mapPoint(near, far, cam);
        List<PortalFrame> out = new ArrayList<>();
        for (PortalFrame g : WindowwayClient.frames(mc.level)) {
            if (g.id() == far.id() || far.side(g.center()) < 0.2 || g.center().distanceTo(far.center()) > RADIUS * NESTED_DEPTH_SHARE
                    || g.side(eye) <= 0.01 || g.has(PortalFrame.SHUT)) continue;
            WindowwayClient.Dest d = WindowwayClient.dest(g);
            // on a ship: the plain disc
            if (d == null || !d.here() || g.aboard() || d.frame().aboard()) continue;
            Vec3 to = d.frame().center();
            if (!mc.level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(to.x), SectionPos.blockToSectionCoord(to.z))) continue;
            out.add(g);
        }
        out.sort(java.util.Comparator.comparingDouble(g -> g.center().distanceToSqr(far.center())));
        // only as many as are left of this frame's share (other windows drawn first took some): any one left out is
        // drawn by nestedDiscs as the plain disc, never left as a bare hole in its wall
        int room = MAX_NESTED - nestedThisFrame;
        return out.size() > room ? out.subList(0, room) : out;
    }

    /**
     * Draws the far sides of the windows {@code through} inside {@code view}'s, each in an opening of its own within
     * {@code hole}: the window's own view (as if she stood before it), carried twice, through that window and through
     * the one she looks through. Inside those, the windows there show the picture last seen through {@code hole}
     * (the endless corridor of two windows facing each other), or the plain disc.
     */
    private static void drawNested(View view, Opening hole, List<PortalFrame> through, Vec3 cam, Minecraft mc, MultiBufferSource.BufferSource buffers,
                                   List<Later> inner, double time, Cone cone, float ox, float oy, float oz) {
        PortalFrame near = view.near, far = view.far;
        ClientLevel level = mc.level;
        for (PortalFrame g : through) {
            WindowwayClient.Dest d = WindowwayClient.dest(g);
            if (nestedThisFrame >= MAX_NESTED || d == null) {
                // nestedDiscs left it out for this: the plain disc, so the hole in its wall never shows what is behind
                nestedDiscs(view, cone, cam, ox, oy, oz, time, others(level, g));
                continue;
            }
            PortalFrame to = d.frame();
            View gv = VIEWS.get(g.id());
            if (gv == null || gv.near == null || !gv.near.samePlace(g) || !gv.far.samePlace(to) || gv.snap != null || gv.level != level) {
                View old = VIEWS.put(g.id(), gv = new View(g, to, level, null));
                if (old != null) old.retire();
            }
            gv.usedAt = frame;
            gv.build(level);
            // the disc of g, carried into the near side
            Vec3 gc = PortalFrame.mapPoint(far, near, g.center().add(g.n().scale(0.004))).subtract(cam);
            Vec3 gn = PortalFrame.mapDir(far, near, g.n()), gu = PortalFrame.mapDir(far, near, g.u()), gw = PortalFrame.mapDir(far, near, g.v());
            Opening in = gv.anyBuilt ? nestedPunch(hole, gc, gn, gu, gw, g.discRadius(), mc) : null;
            if (in == null) {
                // nothing of it to show yet, or none of it on screen: the plain disc, as before
                nestedDiscs(view, cone, cam, ox, oy, oz, time, others(level, g));
                continue;
            }
            nestedThisFrame++;
            Matrix3f turn = view.normals;
            Vector3f rel = turn.transform(new Vector3f((float) (g.center().x + gv.shift.x - far.center().x),
                    (float) (g.center().y + gv.shift.y - far.center().y), (float) (g.center().z + gv.shift.z - far.center().z)));
            Vec3 o = near.center().subtract(cam).add(rel.x, rel.y, rel.z);
            List<Section> shown = gv.nestedShown();
            in.open(mc);
            try {
                for (int l : OPAQUE) drawLayer(gv, shown, l, o, turn, null, 0, 0, 0, buffers);
                innerDiscs(view, gv, cam, time, hole);
            } finally {
                in.close(mc);
            }
            inner.add(new Later(gv, null, shown, o, 0, 0, 0, null, cam, in, 0, new Quaternionf(), 0, turn));
        }
    }

    /** Every window of the level but {@code keep}: so {@link #nestedDiscs} draws the plain disc of that one alone. */
    private static List<PortalFrame> others(ClientLevel level, PortalFrame keep) {
        List<PortalFrame> out = new ArrayList<>(WindowwayClient.frames(level));
        out.removeIf(f -> f.id() == keep.id());
        return out;
    }

    /**
     * Opens a window seen inside a far side: its disc ({@code c}, {@code n}, {@code u}, {@code v}, relative to the eye)
     * punched where it is the nearest thing, within {@code parent}. Null when none of it is on screen inside the parent.
     */
    private static Opening nestedPunch(Opening parent, Vec3 c, Vec3 n, Vec3 u, Vec3 v, double r, Minecraft mc) {
        int[] vp = parent.vp;
        int w = vp[2], h = vp[3];
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4f viewProj = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(mv);
        int seg = 48;
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY, x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        boolean behind = false;
        org.joml.Vector4f q = new org.joml.Vector4f();
        for (int i = 0; i < seg; i++) {
            double a = i * Math.PI * 2 / seg;
            Vec3 p = c.add(u.scale(Math.cos(a) * r)).add(v.scale(Math.sin(a) * r));
            viewProj.transform(q.set((float) p.x, (float) p.y, (float) p.z, 1f));
            if (q.w <= 1e-4f) {
                behind = true;
                continue;
            }
            x0 = Math.min(x0, q.x / q.w); x1 = Math.max(x1, q.x / q.w);
            y0 = Math.min(y0, q.y / q.w); y1 = Math.max(y1, q.y / q.w);
        }
        int bx0, by0, bx1, by1;
        if (behind) {
            bx0 = parent.x0; by0 = parent.y0; bx1 = parent.x1; by1 = parent.y1;
        } else {
            bx0 = Math.max(parent.x0, (int) Math.floor((x0 * 0.5 + 0.5) * w) - 2);
            bx1 = Math.min(parent.x1, (int) Math.ceil((x1 * 0.5 + 0.5) * w) + 2);
            by0 = Math.max(parent.y0, (int) Math.floor((y0 * 0.5 + 0.5) * h) - 2);
            by1 = Math.min(parent.y1, (int) Math.ceil((y1 * 0.5 + 0.5) * h) + 2);
        }
        if (bx1 <= bx0 || by1 <= by0) return null;
        boolean packTarget = IrisHook.bindBlockTarget();
        NESTED_DEPTH.take(vp, bx0, by0, bx1, by1);
        Vec3 sky = mc.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), 1f);
        float[] fog = RenderSystem.getShaderFogColor();
        float[] verts = new float[seg * 3 * 7];
        int k = 0;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            k = skyVertex(verts, k, c, sky, fog);
            k = skyVertex(verts, k, c.add(u.scale(Math.cos(a0) * r)).add(v.scale(Math.sin(a0) * r)), sky, fog);
            k = skyVertex(verts, k, c.add(u.scale(Math.cos(a1) * r)).add(v.scale(Math.sin(a1) * r)), sky, fog);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        try {
            PunchProgram.draw(verts, seg * 3, RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), vp, NESTED_DEPTH.id,
                    IrisHook.packActive() ? 1.5f : 0.5f);
        } finally {
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
        }
        if (packTarget) mc.getMainRenderTarget().bindWrite(false);
        Matrix4f inv = new Matrix4f(viewProj).invert();
        Vector3f eye = new Matrix4f(mv).invert().transformPosition(new Vector3f());
        return new Opening(vp, bx0, by0, bx1, by1, inv, eye, c, n, (float) (r / Math.cos(Math.PI / seg)) + 0.002f, NESTED_DEPTH, parent);
    }

    /**
     * The windows inside a far side seen inside a far side ({@code gv}, through {@code outer}'s window). Two windows that
     * face each other show each other there, and so on without end: those show the picture last seen through
     * {@code top} (the opening she looks through), fitted into their disc and a little darker each time, so the
     * corridor goes on as far as the eye can tell. Any other window there shows the plain disc.
     */
    private static void innerDiscs(View outer, View gv, Vec3 cam, double time, Opening top) {
        PortalFrame near = outer.near, far = outer.far, g = gv.near, to = gv.far;
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = PortalFrame.mapPoint(g, to, PortalFrame.mapPoint(near, far, cam));
        int seg = 48;
        for (PortalFrame f : WindowwayClient.frames(mc.level)) {
            if (f.id() == to.id() || to.side(f.center()) < 0.2 || f.center().distanceTo(to.center()) > RADIUS * NESTED_DEPTH_SHARE
                    || f.side(eye) <= 0.01) continue;
            double r = f.discRadius();
            Vec3[] rim = new Vec3[seg];
            for (int i = 0; i < seg; i++) {
                double a = i * Math.PI * 2 / seg;
                Vec3 p = f.center().add(f.n().scale(0.004)).add(f.u().scale(Math.cos(a) * r)).add(f.v().scale(Math.sin(a) * r));
                rim[i] = PortalFrame.mapPoint(far, near, PortalFrame.mapPoint(to, g, p)).subtract(cam);
            }
            Vec3 c = PortalFrame.mapPoint(far, near, PortalFrame.mapPoint(to, g, f.center().add(f.n().scale(0.004)))).subtract(cam);
            // the corridor: a window of the same pair seen again, or the one she looks through
            boolean again = f.id() == g.id() || f.id() == near.id() || f.id() == far.id() || f.id() == to.id();
            if (again && FarTunnel.draw(c, rim, top)) continue;
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < seg; i++) {
                int j = (i + 1) % seg;
                int edge = WindowwayClient.plainEdge(f, i, i * Math.PI * 2 / seg, time);
                b.addVertex((float) rim[i].x, (float) rim[i].y, (float) rim[i].z).setColor((edge >> 16) & 255, (edge >> 8) & 255, edge & 255, 255);
                b.addVertex((float) rim[j].x, (float) rim[j].y, (float) rim[j].z).setColor((edge >> 16) & 255, (edge >> 8) & 255, edge & 255, 255);
                int dark = WindowwayClient.DARK;
                b.addVertex((float) c.x, (float) c.y, (float) c.z).setColor((dark >> 16) & 255, (dark >> 8) & 255, dark & 255, 255);
            }
            var mesh = b.build();
            if (mesh == null) continue;
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(mesh);
            RenderSystem.enableCull();
        }
    }

    /**
     * The windows standing in a far side. Their own far sides are not drawn there: each is drawn as the plain disc a
     * window shows where nothing is seen through it (as a picture seen through a window draws them), over the hole it
     * opened in its wall. Without it the hole showed what lies behind that wall, as far as the far side reaches: bands
     * of a place cut off at its edges, as if torn. Only windows of this level are known here, so a far side elsewhere
     * keeps its walls shut ({@link #wallFor}).
     */
    private static void nestedDiscs(View view, Cone cone, Vec3 cam, float ox, float oy, float oz, double time, List<PortalFrame> through) {
        PortalFrame near = view.near, far = view.seen;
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
                    || g.side(eye) <= 0.01 || through.contains(g)) continue;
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
        List<Entity> found = mc.level.getEntities((Entity) null, region, x -> !x.isRemoved() && inFront(far, x));
        if (found.size() > MAX_CREATURES) {
            Vec3 fc = far.center();
            found = new ArrayList<>(found);
            found.sort(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(fc)));
            found = found.subList(0, MAX_CREATURES);
        }
        for (Entity en : found) {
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
    private static Opening punch(PortalFrame f, Vec3 cam, Minecraft mc, double r, View view, FarBudget.OnScreen seen, boolean probe) {
        if (!PunchProgram.ready() || !MaskProgram.ready()) return null;
        boolean packTarget = IrisHook.bindBlockTarget();

        int[] vp = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
        int w = vp[2], h = vp[3];
        int x0 = Math.max(0, (int) Math.floor((seen.x0() * 0.5 + 0.5) * w) - 2), x1 = Math.min(w, (int) Math.ceil((seen.x1() * 0.5 + 0.5) * w) + 2);
        int y0 = Math.max(0, (int) Math.floor((seen.y0() * 0.5 + 0.5) * h) - 2), y1 = Math.min(h, (int) Math.ceil((seen.y1() * 0.5 + 0.5) * h) + 2);
        MAIN_DEPTH.take(vp, x0, y0, x1, y1);

        Vec3 sky = mc.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), 1f);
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
            PunchProgram.draw(verts, seg * 3, RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), vp, MAIN_DEPTH.id, IrisHook.packActive() ? 1.5f : 0.5f);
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
        if (x1 <= x0 || y1 <= y0) return null;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4f inv = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(mv).invert();
        Vector3f eye = new Matrix4f(mv).invert().transformPosition(new Vector3f());
        // the disc as the punch drew it: a polygon inside the circle; the mask keeps the circle round that polygon open
        return new Opening(vp, x0, y0, x1, y1, inv, eye, c, f.n(), (float) (r / Math.cos(Math.PI / seg)) + 0.002f, MAIN_DEPTH, null);
    }

    /**
     * The opening of one far side on screen: the box round its disc, and the disc itself. While it is open
     * ({@link #open}) the screen is cut to the box and the rest of the box is made nearer than anything, so whatever is
     * drawn shows only inside the disc; {@link #close} puts the depth outside the disc back as it was.
     */
    static final class Opening {
        final int[] vp;
        final int x0, y0, x1, y1;
        final Matrix4f invViewProj;
        final Vector3f eye, center, normal;
        final float radius;
        /** The depth as it was before the punch, put back outside the disc on {@link #close}. */
        final DepthCopy depth;
        /** The opening this one is seen through (a window inside a far side), or null: the screen stays cut to both. */
        final Opening parent;
        private boolean packTarget;

        Opening(int[] vp, int x0, int y0, int x1, int y1, Matrix4f invViewProj, Vector3f eye, Vec3 center, Vec3 normal, float radius,
                DepthCopy depth, Opening parent) {
            this.depth = depth;
            this.parent = parent;
            this.vp = vp;
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
            this.invViewProj = invViewProj;
            this.eye = eye;
            this.center = new Vector3f((float) center.x, (float) center.y, (float) center.z);
            this.normal = new Vector3f((float) normal.x, (float) normal.y, (float) normal.z);
            this.radius = radius;
        }

        /** Opens it, right after the punch: the depth of the box was copied by it. */
        void open(Minecraft mc) {
            mask(mc, false);
        }

        /** Opens it again later in the frame: the depth of the box is copied again first, as it is now. */
        void reopen(Minecraft mc) {
            mask(mc, true);
        }

        private void mask(Minecraft mc, boolean copy) {
            packTarget = IrisHook.bindBlockTarget();
            if (copy) depth.take(vp, x0, y0, x1, y1);
            MaskProgram.draw(this, false);
            if (packTarget) mc.getMainRenderTarget().bindWrite(false);
            scissor();
        }

        /** Cuts the screen to this box, and to the boxes of the openings it is seen through. */
        private void scissor() {
            int ax = x0, ay = y0, bx = x1, by = y1;
            for (Opening p = parent; p != null; p = p.parent) {
                ax = Math.max(ax, p.x0); ay = Math.max(ay, p.y0);
                bx = Math.min(bx, p.x1); by = Math.min(by, p.y1);
            }
            RenderSystem.enableScissor(vp[0] + ax, vp[1] + ay, Math.max(0, bx - ax), Math.max(0, by - ay));
        }

        void close(Minecraft mc) {
            RenderSystem.disableScissor();
            packTarget = IrisHook.bindBlockTarget();
            MaskProgram.draw(this, true);
            if (packTarget) mc.getMainRenderTarget().bindWrite(false);
            // back inside the opening this one was seen through
            if (parent != null) parent.scissor();
        }
    }

    /**
     * Makes the box of an opening, outside its disc, nearer than anything (or puts its depth back from the copy the punch
     * made). Whether a pixel is inside the disc is worked out from the ray through it, so the disc is exact at any
     * angle and as near as the eye may come.
     */
    static final class MaskProgram {
        private static RawShader shader;
        private static int vao, vbo;

        /** Built while the game loads its shaders (see {@link RawShader}). */
        static void register(RegisterShadersEvent e) {
            shader = RawShader.load(e.getResourceProvider(), shader, "windowway_mask", "Position");
        }

        static boolean ready() {
            if (shader == null) return false;
            if (vao == 0) {
                vao = GL30.glGenVertexArrays();
                vbo = GL15.glGenBuffers();
            }
            return true;
        }

        static void draw(Opening o, boolean restore) {
            int[] vp = o.vp;
            float w = vp[2], h = vp[3];
            float ax = o.x0 / w * 2 - 1, bx = o.x1 / w * 2 - 1, ay = o.y0 / h * 2 - 1, by = o.y1 / h * 2 - 1;
            float[] verts = {ax, ay, 0, bx, ay, 0, bx, by, 0, ax, ay, 0, bx, by, 0, ax, by, 0};
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.colorMask(false, false, false, false);
            BufferUploader.invalidate();
            shader.use();
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(shader.uniform("InvViewProj"), false, o.invViewProj.get(stack.mallocFloat(16)));
            }
            org.lwjgl.opengl.GL20.glUniform2f(shader.uniform("ScreenSize"), w, h);
            org.lwjgl.opengl.GL20.glUniform2f(shader.uniform("ScreenOrigin"), vp[0], vp[1]);
            org.lwjgl.opengl.GL20.glUniform3f(shader.uniform("Eye"), o.eye.x, o.eye.y, o.eye.z);
            org.lwjgl.opengl.GL20.glUniform3f(shader.uniform("Center"), o.center.x, o.center.y, o.center.z);
            org.lwjgl.opengl.GL20.glUniform3f(shader.uniform("Normal"), o.normal.x, o.normal.y, o.normal.z);
            org.lwjgl.opengl.GL20.glUniform1f(shader.uniform("Radius"), o.radius);
            org.lwjgl.opengl.GL20.glUniform1i(shader.uniform("Restore"), restore ? 1 : 0);
            org.lwjgl.opengl.GL20.glUniform1i(shader.uniform("Depth"), 0);
            GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(o.depth.id);
            GL30.glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STREAM_DRAW);
            org.lwjgl.opengl.GL20.glEnableVertexAttribArray(0);
            org.lwjgl.opengl.GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 12, 0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            GL30.glBindVertexArray(0);
            GlStateManager._glUseProgram(0);
            BufferUploader.invalidate();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableCull();
        }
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

    /**
     * The depth punch: a bare GL program ({@code shaders/core/windowway_punch}), so no shader pack skips it, built
     * while the game loads its own shaders ({@link RawShader}). It was once compiled the first time a window was drawn,
     * in the middle of a frame, and AMD's OpenGL driver crashed the game inside {@code glShaderSource} there; as a
     * {@code ShaderInstance} Iris skipped it, and every window showed its wall under the pack.
     */
    static final class PunchProgram {
        private static RawShader shader;
        private static int vao, vbo;

        /** Built while the game loads its shaders (see {@link RawShader}). */
        static void register(RegisterShadersEvent e) {
            shader = RawShader.load(e.getResourceProvider(), shader, "windowway_punch", "Position", "Color");
        }

        static boolean ready() {
            if (shader == null) return false;
            if (vao == 0) {
                vao = GL30.glGenVertexArrays();
                vbo = GL15.glGenBuffers();
            }
            return true;
        }

        static void draw(float[] verts, int count, Matrix4f proj, Matrix4f view, int[] vp, int depthTexture, float pixelSlack) {
            BufferUploader.invalidate();
            shader.use();
            Minecraft mc = Minecraft.getInstance();
            Vec3 sky = mc.level == null ? Vec3.ZERO : mc.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), 1f);
            float[] fog = RenderSystem.getShaderFogColor();
            org.lwjgl.opengl.GL20.glUniform3f(shader.uniform("SkyTop"), (float) sky.x, (float) sky.y, (float) sky.z);
            org.lwjgl.opengl.GL20.glUniform3f(shader.uniform("SkyLow"), fog[0], fog[1], fog[2]);
            try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(shader.uniform("ProjMat"), false, proj.get(stack.mallocFloat(16)));
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(shader.uniform("ModelViewMat"), false, view.get(stack.mallocFloat(16)));
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(shader.uniform("InvViewProj"), false,
                        new Matrix4f(proj).mul(view).invert().get(stack.mallocFloat(16)));
            }
            org.lwjgl.opengl.GL20.glUniform2f(shader.uniform("ScreenSize"), vp[2], vp[3]);
            org.lwjgl.opengl.GL20.glUniform2f(shader.uniform("ScreenOrigin"), vp[0], vp[1]);
            org.lwjgl.opengl.GL20.glUniform1i(shader.uniform("Depth"), 0);
            org.lwjgl.opengl.GL20.glUniform1f(shader.uniform("PixelSlack"), pixelSlack);
            GlStateManager._activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(depthTexture);
            GL30.glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, verts, GL15.GL_STREAM_DRAW);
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
        nestedThisFrame = 0;
        LATER.clear();
        SIZES_LAST.clear();
        SIZES_LAST.putAll(SIZES_NOW);
        SIZES_NOW.clear();
        for (int q : DEAD_QUERIES) GL15.glDeleteQueries(q);
        DEAD_QUERIES.clear();
        if (frame % 120 != 0) return;
        // a landing made ready for a crossing that never came
        if (landing != null && frame - landing.usedAt > 600) endLanding();
        Iterator<View> it = VIEWS.values().iterator();
        while (it.hasNext()) {
            View v = it.next();
            if (frame - v.usedAt <= 600 || v == stepped) continue;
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

        /** As {@link #classify(float, float, float, float, float, float)}, of a box that is turned, by its corners; 2: cut by the disc's own plane. */
        int classify(float[] corners) {
            boolean cut = false;
            for (int i = 0; i < all; i++) {
                int in = 0;
                for (int k = 0; k < corners.length; k += 3) if (dist(i, corners[k], corners[k + 1], corners[k + 2]) >= 0) in++;
                if (in == 0) return -1;
                if (i == count - 1 && in < 8) cut = true;
            }
            return cut ? 2 : 1;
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

        /** Whether any of the ball of radius {@code r} round a point (relative to the eye) can show through the opening. */
        boolean touchesSphere(float x, float y, float z, float r) {
            for (int i = 0; i < count; i++) if (dist(i, x, y, z) < -r) return false;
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
        double order;
        /** The faces of each layer, relative to the near disc, as last meshed; kept for a held light and for a shader pack switched on or off. */
        float[][] data;
        int[] counts;
        /** For each face of each layer: the block state it was drawn for (fluids as their fluid state), and where that block lies. */
        Object[][] blocks;
        int[][] places;
        int quads;
        List<BlockPos> blockEntities;
        float minX, minY, minZ, maxX, maxY, maxZ;
        boolean dirty = true;
        /** Out with the mesher now, and how many times it has been sent there. */
        boolean queued;
        int gen;
        /** Meshed at least once; its meshes wait to go to the card; they are on it, and whether for a shader pack. */
        boolean installed, needsUpload, uploaded, uploadedForPack;
        final VertexBuffer[] vbo = new VertexBuffer[LAYERS.length];
        /** This frame, under a held light: copied into the frame with the light laid on instead of drawn from the card. */
        boolean lit;
        /** When the level is looked at again for it, in game ticks; never yet meshed while it is the least there is. */
        long refreshAt = Long.MIN_VALUE;
        /** When it was last meshed, and how many ticks a change in it then waits: the longer meshing it took, the more. */
        long meshedAt;
        int calm;

        Section(long key, double order) {
            this.key = key;
            this.order = order;
        }

        void close() {
            for (int l = 0; l < vbo.length; l++) {
                if (vbo[l] != null) vbo[l].close();
                vbo[l] = null;
            }
            uploaded = false;
        }

        /** Whether a held light at one of {@code lights} (four floats each, relative to the near disc) reaches any of it. */
        boolean reachedBy(float[] lights) {
            for (int i = 0; i + 3 < lights.length; i += 4) {
                float dx = Math.max(0, Math.max(minX - lights[i], lights[i] - maxX));
                float dy = Math.max(0, Math.max(minY - lights[i + 1], lights[i + 1] - maxY));
                float dz = Math.max(0, Math.max(minZ - lights[i + 2], lights[i + 2] - maxZ));
                if (dx * dx + dy * dy + dz * dz < FarLights.RANGE * FarLights.RANGE) return true;
            }
            return false;
        }
    }

    // ---- meshing off the frame -----------------------------------------------------------------------------------

    /**
     * Far sides are meshed on a thread of their own, as the level renderer meshes its sections on its workers: from the
     * level as it is (or the snapshot), with the model data of the block entities copied out on the render thread first.
     * What comes back goes to the card a little each frame ({@link #UPLOAD_NANOS}).
     */
    private static final java.util.concurrent.ExecutorService MESHER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Witch's Atelier far side mesher");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private record Meshed(View view, Section section, int gen, float[][] data, int[] counts, Object[][] blocks, int[][] places, List<BlockPos> blockEntities,
                          long nanos, boolean failed) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Meshed> DONE = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** How many sections one far side may have out with the mesher at once; the nearest go first. */
    private static final int IN_FLIGHT = 8;
    /** What sending meshes to the card may take in one frame, over all far sides together; one section always goes. */
    private static final long UPLOAD_NANOS = 1_200_000L;
    private static long uploadFrame = -1, uploadSpent;
    private static ByteBufferBuilder scratch;

    /** Takes in the meshes the mesher has finished. */
    private static void takeMeshed() {
        Meshed m;
        while ((m = DONE.poll()) != null) {
            Section s = m.section();
            View v = m.view();
            if (v.retired) continue;
            v.inFlight--;
            s.queued = false;
            if (TIMING) {
                statMeshed++;
                statMeshNanos += m.nanos();
            }
            if (m.gen() != s.gen) continue;
            if (m.failed()) {
                s.dirty = true;
                continue;
            }
            v.install(s, m);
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
        /**
         * The meshes lie round {@link #origin}, the block corner at or below the far disc's middle, turned into the
         * near side: whole blocks then lie on whole coordinates, as a shader pack takes them to (the middle of the
         * block each corner belongs to). {@code shift} is where that corner lies from the near disc's middle.
         */
        final Vec3 origin;
        final Vector3f shift;
        final Map<Long, Section> sections = new HashMap<>();
        Section[] byDistance;
        /** The far window where it is seen now: {@link #far} itself, but for one aboard a ship, of which {@code far} is where it is kept. */
        PortalFrame seen;
        /** How the ship the near window is on lies, or null. */
        Matrix3f deck;
        /**
         * What the ship the far window is on passes by: meshed as it lies, {@code round} a place near the ship and
         * {@link #follow}ing it, and carried behind the near disc anew each frame. Null for a far window that is on none.
         */
        View air;
        final boolean round;
        private Vec3 station;
        /** Where that is drawn this frame: from the eye, how turned, kept inside what; the sections drawn whole and those the disc's plane cuts. */
        Vec3 at;
        Matrix3f turned;
        Cone cone;
        final List<Section> whole = new ArrayList<>(), cut = new ArrayList<>();
        final long createdAt = frame;
        long usedAt;
        boolean anyBuilt, retired;
        int inFlight;
        /** How many of its sections have yet to be meshed the first time. */
        private int unmeshed;
        /** Where translucent faces are sorted from: in front of the near disc, where every eye that sees them stands. */
        private final float sortX, sortY, sortZ;

        /** The occlusion query of the punch, whether one is out, when it was sent, and whether the last one saw nothing. */
        private int query;
        private boolean asking;
        private long askedAt = Long.MIN_VALUE / 2;
        boolean hidden;

        View(PortalFrame near, PortalFrame far, ClientLevel level, SnapshotLevel snap) {
            this(near, far, level, snap, false);
        }

        private View(PortalFrame near, PortalFrame far, ClientLevel level, SnapshotLevel snap, boolean round) {
            this.round = round;
            this.near = near;
            this.far = seen = far;
            this.level = level;
            this.snap = snap;
            if (near == null) {
                normals = new Matrix3f();
                sortX = sortY = sortZ = 0;
            } else {
                Vec3 x = PortalFrame.mapDir(far, near, new Vec3(1, 0, 0)), y = PortalFrame.mapDir(far, near, new Vec3(0, 1, 0)),
                        z = PortalFrame.mapDir(far, near, new Vec3(0, 0, 1));
                normals = new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z),
                        new Vector3f((float) z.x, (float) z.y, (float) z.z));
                sortX = (float) near.n().x * 2;
                sortY = (float) near.n().y * 2;
                sortZ = (float) near.n().z * 2;
            }
            origin = new Vec3(Math.floor(far.center().x), Math.floor(far.center().y), Math.floor(far.center().z));
            shift = normals.transform(new Vector3f((float) (origin.x - far.center().x), (float) (origin.y - far.center().y), (float) (origin.z - far.center().z)));
            toNear = new Matrix4f(normals).translate((float) -origin.x, (float) -origin.y, (float) -origin.z);

            List<FarRegion.Sec> region = round ? List.of() : FarRegion.sections(far);
            byDistance = new Section[region.size()];
            for (int i = 0; i < region.size(); i++) {
                FarRegion.Sec r = region.get(i);
                Section s = new Section(SectionPos.asLong(r.sx(), r.sy(), r.sz()), r.order());
                byDistance[i] = s;
                sections.put(s.key, s);
            }
            unmeshed = byDistance.length;
        }

        /** The far window is seen at {@code now}: for one aboard, the ship has gone on. */
        void sail(PortalFrame now, ClientLevel clock) {
            seen = now;
            if (!now.aboard()) return;
            if (air != null && air.origin.distanceToSqr(now.center()) > 1_000_000) {
                air.retire();
                air = null;
            }
            if (air == null) air = new View(null, now, level, snap, true);
            air.seen = PortalFrame.of(now.id(), now.center(), now.v(), now.n(), now.radius(), now.link());
            air.follow(now.center());
            air.usedAt = frame;
            air.build(clock);
        }

        /** Takes up the sections the ship has come near, and lets go of those it left behind. */
        private void follow(Vec3 center) {
            Vec3 to = FarRegion.station(center);
            if (to.equals(station)) return;
            station = to;
            List<FarRegion.Sec> region = FarRegion.passing(to, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2);
            Map<Long, Section> was = new HashMap<>(sections);
            sections.clear();
            byDistance = new Section[region.size()];
            unmeshed = 0;
            for (int i = 0; i < byDistance.length; i++) {
                FarRegion.Sec r = region.get(i);
                long key = SectionPos.asLong(r.sx(), r.sy(), r.sz());
                Section s = was.remove(key);
                if (s == null) s = new Section(key, r.order());
                s.order = r.order();
                if (!s.installed) unmeshed++;
                byDistance[i] = s;
                sections.put(key, s);
            }
            for (Section s : was.values()) {
                s.gen++;
                s.close();
            }
            if (snap != null) snap.leave(to, RADIUS + 48);
        }

        /** Works out how the world round the ship is drawn this frame, behind {@code near}, for the eye at {@code cam}. */
        void pass(PortalFrame near, PortalFrame far, Vec3 cam, Cone cone, FarBudget.Share share) {
            whole.clear();
            cut.clear();
            this.cone = cone;
            turned = new Matrix3f().rotation(PortalFrame.rotation(far, near));
            at = PortalFrame.mapPoint(far, near, origin).subtract(cam);
            int budget = share.quads();
            float[] corners = new float[24];
            Vector3f v = new Vector3f();
            for (Section s : byDistance) {
                if (!s.uploaded || s.quads == 0 || s.order > share.reach() + 18) continue;
                for (int k = 0; k < 8; k++) {
                    turned.transform((k & 1) == 0 ? s.minX : s.maxX, (k & 2) == 0 ? s.minY : s.maxY, (k & 4) == 0 ? s.minZ : s.maxZ, v);
                    corners[k * 3] = v.x + (float) at.x; corners[k * 3 + 1] = v.y + (float) at.y; corners[k * 3 + 2] = v.z + (float) at.z;
                }
                int in = cone.classify(corners);
                if (in < 0) continue;
                s.lit = false;
                (in == 2 ? cut : whole).add(s);
                budget -= s.quads;
                if (budget <= 0) break;
            }
        }

        /** Held lights given round the near disc's middle, made relative to the meshes' origin. */
        float[] toMesh(float[] lights) {
            if (lights == null) return null;
            Matrix3f back = deck == null ? null : new Matrix3f(deck).transpose();
            for (int i = 0; i + 3 < lights.length; i += 4) {
                if (back != null) {
                    Vector3f v = back.transform(new Vector3f(lights[i], lights[i + 1], lights[i + 2]));
                    lights[i] = v.x; lights[i + 1] = v.y; lights[i + 2] = v.z;
                }
                lights[i] -= shift.x;
                lights[i + 1] -= shift.y;
                lights[i + 2] -= shift.z;
            }
            return lights;
        }

        BlockAndTintGetter blocks() {
            return snap != null ? snap : level;
        }

        /**
         * The sections of this frame's far side: on the card, within {@code share}'s reach, and inside the cone through
         * the opening (or the view's sides), the nearest first, as many as its share of faces takes. Those a held light
         * reaches are marked to be copied with it.
         */
        List<Section> visible(Cone cone, float ox, float oy, float oz, FarBudget.Share share, float[] lights) {
            List<Section> out = new ArrayList<>();
            float reach = share.reach();
            boolean nearOnly = reach < RADIUS;
            int budget = share.quads();
            for (Section s : byDistance) {
                if (!s.uploaded || s.quads == 0) continue;
                // a section's blocks lie within 14 blocks of its middle
                if (nearOnly && s.order > reach + 14) continue;
                if (TIMING) statSections++;
                if (cone.classify(s.minX + ox, s.minY + oy, s.minZ + oz, s.maxX + ox, s.maxY + oy, s.maxZ + oz) < 0) continue;
                s.lit = lights != null && s.reachedBy(lights);
                out.add(s);
                if (TIMING) {
                    statSectionsDrawn++;
                    statDrawn += s.quads;
                }
                budget -= s.quads;
                if (budget <= 0) break;
            }
            return out;
        }

        /** The sections of this far side seen inside another one: on the card, near enough, nearest first, a few of them. */
        List<Section> nestedShown() {
            List<Section> out = new ArrayList<>();
            int budget = NESTED_QUADS;
            for (Section s : byDistance) {
                if (!s.uploaded || s.quads == 0) continue;
                if (s.order > RADIUS * NESTED_DEPTH_SHARE + 14) continue;
                out.add(s);
                budget -= s.quads;
                if (budget <= 0) break;
            }
            return out;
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

        /** The view is dropped: its meshes leave the card now, its query at the end of the frame. */
        void retire() {
            if (retired) return;
            retired = true;
            if (query != 0) DEAD_QUERIES.add(query);
            query = 0;
            asking = false;
            for (Section s : byDistance) s.close();
            if (air != null) air.retire();
            if (stepped == this) stepped = null;
        }

        /**
         * Sends the sections that need it to the mesher, takes in what came back, and sends some of that to the card.
         * Nothing is meshed in the frame itself.
         */
        void build(ClientLevel clock) {
            if (retired) return;
            takeMeshed();
            schedule(clock);
            upload();
            if (!anyBuilt && (unmeshed == 0 || frame - createdAt > 40)) {
                for (Section s : byDistance) anyBuilt |= s.uploaded || (s.installed && s.quads == 0);
            }
        }

        private void schedule(ClientLevel clock) {
            long now = clock.getGameTime();
            for (int i = 0; i < byDistance.length && inFlight < IN_FLIGHT; i++) {
                Section s = byDistance[i];
                if (s.queued) continue;
                // a snapshot changes only when a new part of it comes in; the level itself is looked at again now and then
                boolean refresh = !s.dirty;
                if (refresh && (snap != null || now < s.refreshAt || inFlight > 1)) continue;
                boolean first = s.refreshAt == Long.MIN_VALUE;
                // a section that changes all the time (leaves falling away, water, a farm) and is dear to mesh is meshed
                // again only now and then; until then it shows as it was
                if (!first && now < s.meshedAt + s.calm) continue;
                int sx = SectionPos.x(s.key), sy = SectionPos.y(s.key), sz = SectionPos.z(s.key);
                BlockAndTintGetter getter = blocks();
                if (getter.isOutsideBuildHeight(sy * 16) && getter.isOutsideBuildHeight(sy * 16 + 15)) {
                    s.dirty = false;
                    s.refreshAt = Long.MAX_VALUE;
                    install(s, new Meshed(this, s, s.gen, null, null, null, null, null, 0, false));
                    continue;
                }
                // (the chunks a ship is kept in are not among those the chunk source counts)
                boolean ready = snap != null ? snap.has(sx, sy, sz) : seen.aboard() || level.getChunkSource().hasChunk(sx, sz);
                if (!ready) continue;
                // the first meshes all come at once: their next looks are spread over a whole round, so that they
                // never come together again (all of them in one tick was a hitch every few seconds)
                s.refreshAt = now + REFRESH_TICKS + (first ? (long) i * REFRESH_TICKS / byDistance.length : 0);
                s.meshedAt = now;
                s.dirty = false;
                s.queued = true;
                int gen = ++s.gen;
                inFlight++;
                TerrainModels models = TerrainModels.near(level, sx, sy, sz);
                long key = s.key;
                try {
                    MESHER.execute(() -> DONE.add(meshOff(s, key, gen, models)));
                } catch (java.util.concurrent.RejectedExecutionException e) {
                    inFlight--;
                    s.queued = false;
                    s.dirty = true;
                    return;
                }
            }
        }

        /** On the mesher's thread: meshes one section into a result for {@link #install}. */
        private Meshed meshOff(Section s, long key, int gen, TerrainModels models) {
            long started = System.nanoTime();
            try {
                Sink sink = mesh(key, models);
                return new Meshed(this, s, gen, sink.data, sink.counts, sink.blocks, sink.places, sink.blockEntities, System.nanoTime() - started, false);
            } catch (Throwable t) {
                WitchsAtelier.LOGGER.debug("far side mesh of section {} failed", SectionPos.of(key), t);
                return new Meshed(this, s, gen, null, null, null, null, null, System.nanoTime() - started, true);
            }
        }

        /** On the render thread: what the mesher made of a section becomes the section's, to go to the card. */
        void install(Section s, Meshed m) {
            if (!s.installed) unmeshed--;
            s.installed = true;
            long cost = m.nanos();
            s.calm = (int) Math.min(20, cost / 2_000_000L);
            // a section that takes long to mesh (leaves, mostly) is looked at again less often
            if (cost > REFRESH_NANOS) s.refreshAt += REFRESH_TICKS * Math.min(7, cost / REFRESH_NANOS);
            s.blockEntities = m.blockEntities();
            int[] counts = m.counts();
            float[][] data = m.data();
            int quads = 0;
            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
            if (counts != null) {
                for (int l = 0; l < LAYERS.length; l++) {
                    counts[l] -= counts[l] % 4;
                    quads += counts[l] / 4;
                    float[] d = data[l];
                    for (int i = 0; i < counts[l]; i++) {
                        int o = i * STRIDE;
                        minX = Math.min(minX, d[o]); maxX = Math.max(maxX, d[o]);
                        minY = Math.min(minY, d[o + 1]); maxY = Math.max(maxY, d[o + 1]);
                        minZ = Math.min(minZ, d[o + 2]); maxZ = Math.max(maxZ, d[o + 2]);
                    }
                }
            }
            if (quads == 0) {
                s.data = null;
                s.counts = null;
                s.quads = 0;
                s.close();
                s.needsUpload = false;
                return;
            }
            s.data = data;
            s.counts = counts;
            s.blocks = m.blocks();
            s.places = m.places();
            s.quads = quads;
            s.minX = minX; s.minY = minY; s.minZ = minZ;
            s.maxX = maxX; s.maxY = maxY; s.maxZ = maxZ;
            s.needsUpload = true;
        }

        /** Sends meshes waiting for the card there, the nearest first, as long as this frame's time for it lasts. */
        private void upload() {
            if (uploadFrame != frame) {
                uploadFrame = frame;
                uploadSpent = 0;
            }
            boolean pack = IrisHook.packActive();
            for (Section s : byDistance) {
                // a shader pack takes its blocks with more to each corner: switched on or off, everything goes again
                if (s.uploaded && s.uploadedForPack != pack && s.data != null) s.needsUpload = true;
                if (!s.needsUpload) continue;
                // a landing goes to the card whole: she is standing in it now, and it is small
                if (uploadSpent > UPLOAD_NANOS && (near != null || round)) return;
                long started = System.nanoTime();
                upload(s, pack);
                long took = System.nanoTime() - started;
                uploadSpent += Math.max(took, 1);
                if (TIMING) {
                    statUploaded++;
                    statUploadNanos += took;
                }
            }
        }

        private void upload(Section s, boolean pack) {
            s.needsUpload = false;
            if (scratch == null) scratch = new ByteBufferBuilder(1 << 20);
            for (int l = 0; l < LAYERS.length; l++) {
                int n = s.counts == null ? 0 : s.counts[l];
                if (n == 0) {
                    if (s.vbo[l] != null) s.vbo[l].close();
                    s.vbo[l] = null;
                    continue;
                }
                // made on the render thread, so a shader pack widens it to the vertex its programs take, as it does
                // every block drawn outside of terrain
                BufferBuilder b = new BufferBuilder(scratch, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                float[] d = s.data[l];
                // a shader pack tells blocks apart by the ids its block.properties gives them (snow on leaves, waving
                // grass, glowing ores): each face is handed its block's, as the level's own sections are
                IrisHook.Blocks tags = pack ? IrisHook.blocks(b) : null;
                Object[] blocks = s.blocks == null ? null : s.blocks[l];
                int[] places = s.places == null ? null : s.places[l];
                for (int i = 0; i < n; i++) {
                    int o = i * STRIDE;
                    if (tags != null && blocks != null && (i & 3) == 0) {
                        if (i > 0) tags.end();
                        tags.begin(blocks[i >> 2], places[i >> 2]);
                    }
                    int color = Float.floatToRawIntBits(d[o + 3]);
                    b.addVertex(d[o], d[o + 1], d[o + 2])
                            .setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255)
                            .setUv(d[o + 4], d[o + 5])
                            .setLight(Float.floatToRawIntBits(d[o + 6]))
                            .setNormal(d[o + 7], d[o + 8], d[o + 9]);
                }
                if (tags != null && blocks != null && n > 0) tags.end();
                MeshData mesh = b.build();
                if (mesh == null) {
                    if (s.vbo[l] != null) s.vbo[l].close();
                    s.vbo[l] = null;
                    continue;
                }
                if (LAYERS[l].sortOnUpload()) mesh.sortQuads(scratch, VertexSorting.byDistance(sortX, sortY, sortZ));
                if (s.vbo[l] == null) s.vbo[l] = new VertexBuffer(VertexBuffer.Usage.STATIC);
                s.vbo[l].bind();
                s.vbo[l].upload(mesh);
            }
            VertexBuffer.unbind();
            s.uploaded = true;
            s.uploadedForPack = pack;
        }

        private Sink mesh(long key, TerrainModels models) {
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
            BlockAndTintGetter getter = blocks();
            // a far side ends at the far disc's plane: what lies behind it is not drawn, and must not hide the faces
            // of what is (the ground the plane cuts through would show holes into itself)
            BlockAndTintGetter source = near == null ? getter : new Cut(getter, far, models);
            Sink sink = new Sink(new Matrix4f(toNear).translate(sx * 16f, sy * 16f, sz * 16f), normals);
            PoseStack pose = new PoseStack();
            RandomSource random = RandomSource.create();
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            Vec3 c = far.center();
            BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
            // the light and shade of each block is looked up once, as the level renderer's own meshing does, and not
            // again for every corner of every face round it
            net.minecraft.client.renderer.block.ModelBlockRenderer.enableCaching();
            try {
                meshBlocks(sx, sy, sz, blocks, getter, source, sink, pose, random, p, c, models);
            } finally {
                net.minecraft.client.renderer.block.ModelBlockRenderer.clearCache();
            }
            return sink;
        }

        private void meshBlocks(int sx, int sy, int sz, BlockRenderDispatcher blocks, BlockAndTintGetter getter, BlockAndTintGetter source, Sink sink,
                                PoseStack pose, RandomSource random, BlockPos.MutableBlockPos p, Vec3 c,
                                TerrainModels models) {
            List<BlockPos> bes = null;
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                p.set(sx * 16 + x, sy * 16 + y, sz * 16 + z);
                double dx = p.getX() + 0.5 - c.x, dy = p.getY() + 0.5 - c.y, dz = p.getZ() + 0.5 - c.z;
                if (!round && dx * dx + dy * dy + dz * dz > (double) RADIUS * RADIUS) continue;
                // a landing is the place itself, all round the traveller; a far side only what lies in front of its disc
                if (near != null && !ahead(far, p)) continue;
                BlockState st = getter.getBlockState(p);
                if (st.isAir()) continue;
                // a snapshot holds no block entities, so the wall a window there opened has no block it stands in for:
                // the window is shut with the wall beside it, and what lies behind that wall does not show through
                if ((near != null || round) && snap != null && st.getBlock() instanceof WindowwayGapBlock) {
                    st = wallFor(getter, p, st.getValue(WindowwayGapBlock.FACING));
                    if (st == null) continue;
                }
                FluidState fluid = st.getFluidState();
                sink.at(toNear, p);
                if (!fluid.isEmpty()) {
                    sink.block = fluid;
                    sink.layer = layer(ItemBlockRenderTypes.getRenderLayer(fluid));
                    blocks.renderLiquid(p, source, sink, st, fluid);
                }
                if (st.hasBlockEntity() && snap == null) {
                    if (bes == null) bes = new ArrayList<>();
                    bes.add(p.immutable());
                }
                if (st.getRenderShape() != RenderShape.MODEL) continue;
                sink.block = st;
                pose.pushPose();
                pose.translate(x, y, z);
                models.draw(source, st, p, pose, random, type -> {
                    sink.layer = layer(type);
                    return sink;
                });
                pose.popPose();
            }
            sink.blockEntities = bes;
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
    private static final class Cut extends TerrainView {
        private final PortalFrame far;
        private final net.minecraft.core.Direction forward;

        Cut(BlockAndTintGetter real, PortalFrame far, TerrainModels models) {
            super(real, models);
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
        public float getShade(net.minecraft.core.Direction direction, boolean shade) {
            return real.getShade(direction, shade);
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
        private final Object[][] blocks = new Object[LAYERS.length][];
        private final int[][] places = new int[LAYERS.length][];
        List<BlockPos> blockEntities;
        int layer;
        /** The block (or fluid) the faces now coming belong to, and where it lies among the meshes, packed. */
        Object block;
        private int place;
        private final Vector3f middle = new Vector3f();

        /** The faces now coming belong to the block at {@code p}: the corner of its cube among the meshes. */
        void at(Matrix4f toNear, BlockPos p) {
            toNear.transformPosition(p.getX() + 0.5f, p.getY() + 0.5f, p.getZ() + 0.5f, middle);
            place = pack((int) Math.floor(middle.x), (int) Math.floor(middle.y), (int) Math.floor(middle.z));
        }

        static int pack(int x, int y, int z) {
            return ((x + 512) & 1023) << 20 | ((y + 512) & 1023) << 10 | ((z + 512) & 1023);
        }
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
            if ((c & 3) == 0) {
                int q = c >> 2;
                Object[] bl = blocks[layer];
                int[] pl = places[layer];
                if (bl == null) {
                    bl = blocks[layer] = new Object[64];
                    pl = places[layer] = new int[64];
                } else if (q >= bl.length) {
                    bl = blocks[layer] = Arrays.copyOf(bl, bl.length * 2);
                    pl = places[layer] = Arrays.copyOf(pl, pl.length * 2);
                }
                bl[q] = block;
                pl[q] = place;
            }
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
    }

    /** Iris, reached by name so the mod neither needs it nor breaks without it. */
    private static final class IrisHook {
        private static final java.lang.invoke.MethodHandle SHADOW;
        private static Class<?> sensitive;
        private static java.lang.invoke.MethodHandle begin, end, ids;
        private static boolean blocksLooked;

        /** Hands block ids to a builder a shader pack has widened, as it is filled face by face. */
        static final class Blocks {
            private final Object builder;
            private final it.unimi.dsi.fastutil.objects.Object2IntMap<?> map;

            private Blocks(Object builder, it.unimi.dsi.fastutil.objects.Object2IntMap<?> map) {
                this.builder = builder;
                this.map = map;
            }

            /** The faces now coming are of {@code block} (a block or fluid state), whose cube's corner is the packed {@code place}. */
            void begin(Object block, int place) {
                BlockState st = block instanceof FluidState f ? f.createLegacyBlock() : (BlockState) block;
                if (st == null) return;
                int id = map.containsKey(st) ? map.getInt(st) : -1;
                byte type = (byte) (block instanceof FluidState ? 1 : -1);
                int x = ((place >> 20) & 1023) - 512, y = ((place >> 10) & 1023) - 512, z = (place & 1023) - 512;
                try {
                    begin.invokeExact(builder, id, type, (byte) st.getLightEmission(), x, y, z);
                } catch (Throwable ignored) {
                }
            }

            void end() {
                try {
                    end.invokeExact(builder);
                } catch (Throwable ignored) {
                }
            }
        }

        /** The block-id hand for {@code builder}, or null when no shader pack widens it (or Iris is not there). */
        static Blocks blocks(Object builder) {
            if (!blocksLooked) {
                blocksLooked = true;
                try {
                    var lookup = java.lang.invoke.MethodHandles.publicLookup();
                    sensitive = Class.forName("net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder");
                    begin = lookup.findVirtual(sensitive, "beginBlock", java.lang.invoke.MethodType.methodType(void.class, int.class, byte.class, byte.class,
                            int.class, int.class, int.class)).asType(java.lang.invoke.MethodType.methodType(void.class, Object.class, int.class, byte.class,
                            byte.class, int.class, int.class, int.class));
                    end = lookup.findVirtual(sensitive, "endBlock", java.lang.invoke.MethodType.methodType(void.class))
                            .asType(java.lang.invoke.MethodType.methodType(void.class, Object.class));
                    Class<?> settings = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
                    Object instance = settings.getField("INSTANCE").get(null);
                    ids = lookup.findVirtual(settings, "getBlockStateIds", java.lang.invoke.MethodType.methodType(it.unimi.dsi.fastutil.objects.Object2IntMap.class))
                            .bindTo(instance);
                } catch (Throwable t) {
                    sensitive = null;
                }
            }
            if (sensitive == null || !sensitive.isInstance(builder)) return null;
            try {
                Object map = ids.invoke();
                return map instanceof it.unimi.dsi.fastutil.objects.Object2IntMap<?> m ? new Blocks(builder, m) : null;
            } catch (Throwable t) {
                return null;
            }
        }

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
