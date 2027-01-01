package com.fimkov.witchsatelier.client.portal;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.windowway.ExitCheck;
import com.fimkov.witchsatelier.windowway.FarFrame;
import com.fimkov.witchsatelier.windowway.GapSide;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.ThrownThrough;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.MovementInputUpdateEvent;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class WindowwayClient {
    private WindowwayClient() {}

    private static final Map<Long, PortalFrame> PORTALS = new HashMap<>();
    /** The far ends of windows here that look somewhere not among {@link #PORTALS}, keyed by the window they belong to. */
    private static final Map<Long, FarFrame> FAR = new HashMap<>();
    /** How each window has turned of late, and when it last turned someone away. */
    private static final Map<Long, Look> LOOKS = new HashMap<>();

    /** Ticks a marked window takes to close before it turns, and as many again to open onto the new place. */
    private static final double IRIS_TICKS = 4;
    /** A marked window is only stepped through ahead of the server once it has looked the same way this long. */
    private static final long SETTLED_TICKS = WindowwayService.SETTLE_TICKS;
    private static final double FLICKER_TICKS = 12;

    /** Where a window leads, as this client can see it; {@code here} when that is in this client's own dimension. */
    record Dest(PortalFrame frame, boolean here) {}

    private static final class Look {
        long since = Long.MIN_VALUE / 4;
        double turnedAt = -1e9;
        Dest before;
        double refusedAt = -1e9;
    }

    /**
     * There are two ways to show the far side of a joined Windowway. With the plain level renderer it is drawn as a
     * picture: the renderer runs a second time from the matching eye with its section graph swapped out. Mods that
     * replace the level renderer keep section lists of their own, which a second pass scrambles, and a shader pack
     * cannot run its pipeline twice a frame; with one of them installed the far side is meshed and drawn into the
     * world itself instead (see {@link FarSide}), where the pack lights it like everything else.
     */
    private static final List<String> OWN_RENDERERS = List.of("sodium", "embeddium", "rubidium", "iris", "oculus", "nvidium");
    private static Boolean inline;

    /** Whether the far side is drawn into the world itself rather than as a picture from a second level pass. */
    static boolean inline() {
        String off = System.getProperty("witchsatelier.fxoff", "");
        if (off.contains("forcepass")) return false;
        if (off.contains("inline")) return true;
        if (inline == null) {
            String other = OWN_RENDERERS.stream().filter(Platform.INSTANCE::loaded).findFirst().orElse(null);
            inline = other != null;
            if (other != null) WitchsAtelier.LOGGER.info("{} draws the world itself; Windowways draw their far side into it", other);
        }
        return inline;
    }

    private static ShaderInstance viewShader;

    private static final int MAX_VIEWS = 2;
    private static final RenderTarget[] VIEWS = new RenderTarget[MAX_VIEWS];
    private static final PortalCamera CAMERA = new PortalCamera();

    private static final long[] VIEWING = new long[MAX_VIEWS];

    private static long viewPartner = -1;
    /** The window a picture is being drawn out of, while it is drawn. */
    private static PortalFrame viewPartnerFrame;
    private static boolean inPortalPass;
    private static Matrix4f lastProjection;
    private static Frustum lastFrustum;

    /** Which pair of windows a section graph was built for. */
    private record Pair(long near, long far) {}

    /**
     * The section graphs of the pictures, one for each pair of windows seen of late, the least lately used first. A
     * graph is kept with its pair rather than with a picture slot, so two windows trading places in the sort order,
     * or one leaving sight for a frame, does not throw away what was seen through them.
     */
    private static final int MAX_GRAPHS = MAX_VIEWS * 2;
    private static final LinkedHashMap<Pair, Graph> GRAPHS = new LinkedHashMap<>(8, 0.75f, true);

    private static Graph graphFor(PortalFrame near, PortalFrame far) {
        Pair key = new Pair(near.id(), far.id());
        Graph g = GRAPHS.get(key);
        if (g != null) return g;
        if (GRAPHS.size() >= MAX_GRAPHS) {
            var eldest = GRAPHS.entrySet().iterator().next();
            g = eldest.getValue();
            GRAPHS.remove(eldest.getKey());
            g.reset();
        } else {
            g = new Graph();
        }
        GRAPHS.put(key, g);
        return g;
    }

    public static void accept(List<PortalFrame> frames, List<FarFrame> far) {
        long now = now();
        Map<Long, Dest> before = new HashMap<>();
        Map<Long, PortalFrame> old = new HashMap<>(PORTALS);
        for (PortalFrame f : frames) {
            PortalFrame was = old.get(f.id());
            if (was != null && was.link() != f.link()) before.put(f.id(), dest(was));
        }
        PORTALS.clear();
        FAR.clear();
        if (frames.isEmpty()) {
            FarSide.clear();
            LOOKS.clear();
        }
        for (PortalFrame f : frames) PORTALS.put(f.id(), f);
        FarSnapshots.retain(PORTALS.keySet());
        for (FarFrame f : far) FAR.put(f.id(), f);
        LOOKS.keySet().retainAll(PORTALS.keySet());
        if (frames.isEmpty()) DRIFTS.clear();
        sail(Minecraft.getInstance(), 1);
        for (PortalFrame f : frames) {
            PortalFrame was = old.get(f.id());
            if (was != null && was.link() != f.link()) turned(f, before.get(f.id()), now, 0);
        }
    }

    /** One window turned; those near it hear of it at once. */
    public static void link(Payloads.WindowwayLink p) {
        PortalFrame f = PORTALS.get(p.id());
        if (f == null) return;
        Dest before = dest(f);
        boolean changed = f.link() != p.link();
        PortalFrame turnedTo = f.withLink(p.link()).withLook(f.tint(), p.flags());
        PORTALS.put(turnedTo.id(), turnedTo);
        if (p.far().isPresent()) FAR.put(turnedTo.id(), p.far().get());
        else FAR.remove(turnedTo.id());
        if (changed) turned(turnedTo, before, now(), p.age());
    }

    /** A part of the far-view snapshot of a window's far side came in. */
    public static void farView(Payloads.FarViewData p) {
        FarSnapshots.accept(p);
    }

    // ---- windows on ships ---------------------------------------------------------------------------------------

    /** Where a window on a ship this client does not have was last told to be, and a tick before; when. */
    private record Drift(PortalFrame.Place was, PortalFrame.Place is, long at) {
        PortalFrame.Place now(long tick, float pt) {
            double k = Math.max(0, Math.min(1, tick - at + pt));
            return new PortalFrame.Place(was.center().lerp(is.center(), k), was.v().lerp(is.v(), k).normalize(), was.n().lerp(is.n(), k).normalize());
        }
    }

    private static final Map<Long, Drift> DRIFTS = new HashMap<>();

    /** A ship this client does not have has gone on; its window is seen to go there over the next tick. */
    public static void drift(long frame, PortalFrame.Place at) {
        long now = now();
        Drift d = DRIFTS.get(frame);
        PortalFrame.Place was = d == null ? at : d.now(now, 0);
        DRIFTS.put(frame, new Drift(was.center().distanceToSqr(at.center()) > 64 ? at : was, at, now));
    }

    /**
     * Puts every window on a ship where the ship is at {@code pt} of this tick: by the ship itself, as it is drawn, or
     * by what the server tells of one this client does not have. Without Sable there is nothing to do.
     */
    private static void sail(Minecraft mc, float pt) {
        if (Ships.frames == null || mc.level == null) return;
        PORTALS.replaceAll((id, f) -> seen(mc, f, mc.level.dimension(), pt));
        FAR.replaceAll((id, f) -> {
            PortalFrame at = seen(mc, f.frame(), f.dim(), pt);
            return at == f.frame() ? f : new FarFrame(f.id(), f.dim(), at);
        });
    }

    private static PortalFrame seen(Minecraft mc, PortalFrame f, ResourceKey<Level> dim, float pt) {
        PortalFrame at = dim.equals(mc.level.dimension()) ? Ships.seen(mc.level, f, pt) : f;
        if (at != f || !f.aboard()) return at;
        Drift d = DRIFTS.get(f.id());
        return d == null ? f : f.kept().seenAt(d.now(now(), pt));
    }

    /** Whether this client has the ship a window is on; any other window lies in the world itself. */
    static boolean has(Level level, PortalFrame f) {
        return !f.aboard() || Ships.onShip(level, Ships.blockOf(f));
    }

    public static void farViewDrop(long window) {
        FarSnapshots.drop(window);
    }

    /** A window would not take someone: it dims and flickers for a moment. */
    public static void refused(long id, int who, boolean quiet) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && me.getId() == who) {
            // only her own refusal lets go of her; and she does not ask ahead again at once, at every step
            if (hold != null && hold.window == id && !hold.changing) hold = null;
            refusedMe = id;
            refusedMeAt = now();
        }
        if (quiet) return;
        if (!PORTALS.containsKey(id)) return;
        LOOKS.computeIfAbsent(id, k -> new Look()).refusedAt = now();
    }

    private static void turned(PortalFrame f, Dest before, long now, int age) {
        Look l = LOOKS.computeIfAbsent(f.id(), k -> new Look());
        l.since = now - age;
        if (!f.marked()) return;
        l.before = before;
        // with nothing to close over, the iris only opens
        l.turnedAt = before == null ? now - IRIS_TICKS : now;
    }

    private static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** The windows full of the labyrinth's mist within {@code reach} of that place, nearest first. */
    public static List<PortalFrame> misty(Vec3 at, double reach) {
        if (PORTALS.isEmpty()) return List.of();
        return PORTALS.values().stream().filter(f -> f.has(PortalFrame.MIST) && f.link() >= 0 && f.center().closerThan(at, reach))
                .sorted(java.util.Comparator.comparingDouble(f -> f.center().distanceToSqr(at))).limit(4).toList();
    }

    /** A window of this client's level, by its id; null if it knows of none. */
    static PortalFrame frame(long id) {
        return PORTALS.get(id);
    }

    /** Where a window leads: one of the windows here, else the far end the server told of. */
    static Dest dest(PortalFrame f) {
        if (f == null || f.link() < 0) return null;
        PortalFrame to = PORTALS.get(f.link());
        if (to != null) return new Dest(to, true);
        FarFrame far = FAR.get(f.id());
        if (far == null || far.frame().id() != f.link()) return null;
        Minecraft mc = Minecraft.getInstance();
        return new Dest(far.frame(), mc.level != null && far.dim().equals(mc.level.dimension()));
    }

    /** What a window shows at time {@code t}: while its iris closes, still the place it looked at before. */
    private static Dest shown(PortalFrame f, double t) {
        Look l = LOOKS.get(f.id());
        if (l != null && t - l.turnedAt < IRIS_TICKS) return l.before;
        return dest(f);
    }

    /** How far open a window's iris is, from 0 (shut) to 1. */
    static double open(PortalFrame f, double t) {
        Look l = LOOKS.get(f.id());
        if (l == null) return 1;
        double x = t - l.turnedAt;
        if (x >= 2 * IRIS_TICKS || x < 0) return 1;
        double k = x < IRIS_TICKS ? 1 - x / IRIS_TICKS : (x - IRIS_TICKS) / IRIS_TICKS;
        return k * k * (3 - 2 * k);
    }

    /** How dim a window is from turning someone away, flickering as it fades; 0 when it is not. */
    private static double dim(PortalFrame f, double t) {
        Look l = LOOKS.get(f.id());
        if (l == null) return 0;
        double x = t - l.refusedAt;
        if (x < 0 || x >= FLICKER_TICKS) return 0;
        double fade = 1 - x / FLICKER_TICKS;
        return fade * (((int) (x * 1.5) & 1) == 0 ? 0.7 : 0.35);
    }

    private static boolean settled(PortalFrame f, long now) {
        if (!f.marked()) return true;
        Look l = LOOKS.get(f.id());
        return l == null || now - l.since >= SETTLED_TICKS;
    }

    /**
     * Whether the far side can be shown as it is: it lies in this dimension, its blocks are here on this client,
     * the window would take someone in, and its iris is not shut.
     */
    private static boolean live(Minecraft mc, PortalFrame f, Dest to, double t) {
        if (to == null || !to.here() || f.has(PortalFrame.SHUT) || mc.level == null || open(f, t) <= 0.02) return false;
        // the server sends a snapshot only when this client lacks some of the far side: then the snapshot is what shows
        if (FarSnapshots.get(f.id(), to.frame().id()) != null || !has(mc.level, to.frame())) return false;
        BlockPos at = BlockPos.containing(to.frame().center());
        return mc.level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(at.getX()), SectionPos.blockToSectionCoord(at.getZ()));
    }

    public static net.minecraft.client.renderer.SectionOcclusionGraph mainGraphDuringPass() {
        return Graph.mainDuringPass;
    }

    /** What a disc shows this frame, drawn into the world: the far window, and the snapshot it is drawn from (null for the level itself). */
    private record Shown(PortalFrame far, SnapshotLevel snap) {}

    /**
     * Whether the eye stands in a window's hole: behind its plane, within its disc, coming out of that window. For the
     * moments after stepping through the eye is still carried out of the far window's hole, and one who stops half way
     * out stands in it as long as she likes; its disc, seen from behind, may not be drawn then, or she would look at
     * the back of the window as from inside the wall. Anyone else behind a window's plane is behind its wall, and sees
     * the wall.
     */
    static boolean inTunnel(PortalFrame f, Vec3 eye) {
        if (f.id() != tunnelWindow) return false;
        double side = f.side(eye);
        return side <= 0.01 && side > -TUNNEL && f.inPlane(eye) < f.discRadius();
    }

    private static final double TUNNEL = 1.8;
    /**
     * The window this client last stepped her out of (or the server set her down in, a step short of out), while her
     * eye is still in its hole; and until when it counts as in there whatever the eye's place, the frames after a
     * crossing that still go on from where she was.
     */
    private static long tunnelWindow = -1, tunnelUntil = Long.MIN_VALUE;
    /** Where her eye was at the end of the last tick, to tell being set down in a window's hole from stepping into it. */
    private static Vec3 lastEye;

    /**
     * Keeps the eye's window while she is still in its hole, however long she stands there half way out, and lets go
     * once she is out. Set down in a hole by the server (a crossing her client could not make itself, a step short of
     * out), she is in that window's hole as well; one who walks into a hole from the front is not.
     */
    private static void trackTunnel(LocalPlayer p) {
        Vec3 eye = p.getEyePosition();
        PortalFrame t = tunnelWindow < 0 ? null : PORTALS.get(tunnelWindow);
        // the frames of the coming tick go from where the eye was to where it is: out of the hole only once both are
        if (t == null || (now() > tunnelUntil && !GapSide.inHole(t, eye) && (lastEye == null || !GapSide.inHole(t, Ships.along(p.level(), t, lastEye))))) tunnelWindow = -1;
        if (tunnelWindow < 0) {
            for (PortalFrame f : PORTALS.values()) {
                if (!GapSide.setDownIn(f, Ships.along(p.level(), f, lastEye), eye)) continue;
                tunnelWindow = f.id();
                tunnelUntil = now();
                break;
            }
        }
        lastEye = eye;
    }

    /**
     * How deep in the far window's hole the eye may start the frames after a crossing: within the opened block. From
     * deeper in, the back of the wall the hole was opened in would stand between her eye and the way out.
     */
    private static final double HOLE_DEPTH = 0.9;

    /** A disc whose far side was drawn into the world, and how far its iris was open. */
    private record Opened(PortalFrame frame, double open) {}

    /** Discs whose far side was drawn into the world in the last frame. */
    private static List<Opened> openedLast = List.of();

    /**
     * Ink lying wholly inside an opened disc is on wall that is not there any more: the far side shows instead. The
     * ring itself runs outside the opening and stays.
     */
    /** Whether a point lies on the face of a window whose far side, picture or fog shows now (with some slack). */
    public static boolean openedAt(Vec3 p) {
        PortalFrame partner = inPortalPass ? viewPartnerFrame : null;
        if (partner != null && Math.abs(partner.side(p)) < 0.2 && partner.inPlane(p) < 0.25) return true;
        for (Opened o : openedLast) if (Math.abs(o.frame().side(p)) < 0.2 && o.frame().inPlane(p) < 0.25) return true;
        PortalFrame hole = hole();
        return hole != null && Math.abs(hole.side(p)) < 0.2 && hole.inPlane(p) < 0.25;
    }

    /**
     * The window whose hole the eye of the level's own view stands in, just come out of it; null when none. Its disc
     * is not drawn then, but neither is the wall it opened: what is drawn on that wall inside the disc (the ink of its
     * glyph, a spell's inner ring) would lie right before her eyes, seen from behind, the frames after a crossing.
     */
    private static PortalFrame hole() {
        if (inPortalPass || tunnelWindow < 0) return null;
        PortalFrame t = PORTALS.get(tunnelWindow);
        return t != null && inTunnel(t, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) ? t : null;
    }

    /**
     * The crosshair's target, carried through an opened window: past its disc the eye sees the far side, while the
     * game would pick the near side's wall or ground behind it (outlined over the picture, and breakable unseen). A
     * look through a disc drawn open last frame picks on into the far side where that is drawn from this client's own
     * level ({@link FarPick}), with what is left of her reach; elsewhere (a snapshot, fog) it is a miss at the disc,
     * a snapshot's block picked behind it for {@link FarHandsClient}.
     */
    public static net.minecraft.world.phys.HitResult pickThrough(Entity camera, float pt, net.minecraft.world.phys.HitResult hit) {
        FarPick.clear();
        Minecraft mc = Minecraft.getInstance();
        if (hit == null || openedLast.isEmpty() || mc.player == null || mc.level == null) return hit;
        Vec3 eye = camera.getEyePosition(pt), look = camera.getViewVector(pt);
        double blockReach = mc.player.blockInteractionRange(), entityReach = mc.player.entityInteractionRange();
        Vec3 end = eye.add(look.scale(Math.max(blockReach, entityReach)));
        Opened through = null;
        Vec3 at = null;
        for (Opened o : openedLast) {
            Vec3 c = o.frame().crossing(eye, end, Math.min(1.0, o.open()));
            if (c != null && (at == null || c.distanceToSqr(eye) < at.distanceToSqr(eye))) {
                through = o;
                at = c;
            }
        }
        // the look meets something before the disc, or in its face (a block the window could not open)
        if (through == null || (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && through.frame().side(Ships.hitPoint(mc.level, hit, eye, end)) > -0.01)) return hit;
        PortalFrame f = through.frame();
        double t = mc.level.getGameTime() + pt;
        Dest to = shown(f, t);
        if (camera.level() == mc.level && live(mc, f, to, t)) {
            double d = at.distanceTo(eye);
            var far = FarPick.pick(mc.level, camera, f, to.frame(), at, look, blockReach - d, entityReach - d);
            if (far != null) return far;
        }
        // a far side drawn from a snapshot: its blocks are picked among the snapshot's, and broken or used by payloads
        // of our own; the game itself is shown a miss at the disc, its blocks being none of this level's
        SnapshotLevel snap = to == null || f.has(PortalFrame.SHUT) || camera != mc.player ? null : FarSnapshots.get(f.id(), to.frame().id());
        if (snap != null) FarPick.pickSnapshot(snap, camera, f, to.frame(), at, look, blockReach - at.distanceTo(eye));
        net.minecraft.core.Direction face = net.minecraft.core.Direction.getNearest(f.n().x, f.n().y, f.n().z);
        return net.minecraft.world.phys.BlockHitResult.miss(at, face, BlockPos.containing(at));
    }

    /**
     * The pair of windows {@code hit} was picked through, when it is the crosshair's target this frame and lies on a
     * window's far side ({@link FarPick}); null otherwise.
     */
    public static com.fimkov.witchsatelier.windowway.ReachThrough.Turn pickedThrough(net.minecraft.world.phys.HitResult hit) {
        return hit != null && hit == Minecraft.getInstance().hitResult ? FarPick.turn() : null;
    }

    public static boolean hidesInk(com.fimkov.witchsatelier.glyph.surface.SurfacePlane plane, double[] uv, int n) {
        if (n <= 0) return false;
        if (inPortalPass) {
            // a picture is drawn from behind the window it looks out of: that window's ink faces away from the eye
            // and would lie over the picture, mirrored, wherever it is drawn inside the opening
            PortalFrame p = viewPartnerFrame;
            if (p == null) return false;
            double r = p.discRadius();
            for (int i = 0; i < n; i++) {
                Vec3 q = com.fimkov.witchsatelier.client.GlyphRenderer.seen(plane, uv[i * 2], uv[i * 2 + 1], 0);
                if (Math.abs(p.side(q)) < 0.1 && p.inPlane(q) < r) return true;
            }
            return false;
        }
        PortalFrame hole = hole();
        if (hole != null) {
            double r = hole.discRadius() * 0.97;
            boolean all = true;
            for (int i = 0; i < n && all; i++) {
                Vec3 p = com.fimkov.witchsatelier.client.GlyphRenderer.seen(plane, uv[i * 2], uv[i * 2 + 1], 0);
                all = Math.abs(hole.side(p)) < 0.1 && hole.inPlane(p) < r;
            }
            if (all) return true;
        }
        if (openedLast.isEmpty()) return false;
        // ink behind an opened window, seen through its disc: the far side stands there now, but ink is drawn after
        // it and only its depth would hide the ink, so a glyph a few blocks behind the wall showed over a far side
        // further off, as if it stood in that place
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Opened o : openedLast) {
            PortalFrame f = o.frame();
            if (f.side(eye) <= 0) continue;
            double open = Math.min(1.0, o.open());
            for (int i = 0; i < n; i++) {
                if (f.crossing(eye, com.fimkov.witchsatelier.client.GlyphRenderer.seen(plane, uv[i * 2], uv[i * 2 + 1], 0), open) != null) return true;
            }
        }
        for (Opened o : openedLast) {
            PortalFrame f = o.frame();
            double r = f.discRadius() * o.open() * 0.97;
            boolean all = true;
            for (int i = 0; i < n && all; i++) {
                Vec3 p = com.fimkov.witchsatelier.client.GlyphRenderer.seen(plane, uv[i * 2], uv[i * 2 + 1], 0);
                all = Math.abs(f.side(p)) < 0.1 && f.inPlane(p) < r;
            }
            if (all) return true;
        }
        return false;
    }

    public static void blockChanged(net.minecraft.core.BlockPos pos) {
        FarSide.blockChanged(pos);
    }

    public static void sectionChanged(int x, int y, int z) {
        FarSide.sectionChanged(x, y, z);
    }

    /** For the dev checks: what the far sides drawn into the world cost since they last asked. */
    public static String farSideStats() {
        return FarSide.stats();
    }

    public static boolean inPortalPass() {
        return inPortalPass;
    }

    /**
     * Where the eye of the level pass being drawn stands. The stages that follow a block layer (translucent blocks
     * among them) are handed the main camera even while a picture is drawn from another, so whatever is drawn there
     * by the event's camera would be set off by the distance between the two.
     */
    public static Vec3 eye(net.minecraft.client.Camera given) {
        return inPortalPass ? CAMERA.getPosition() : given.getPosition();
    }

    /** With a shader pack the frame is finished only after its last pass: the far side's air goes on before the gui. */
    public static void onGuiPre(RenderGuiEvent.Pre e) {
        if (!FarAtmosphere.afterPack()) return;
        finishPicture();
        FarTunnel.capture();
    }

    /** The same with the gui hidden, when nothing is drawn after the frame. */
    public static void onFramePost(RenderFrameEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (hold != null && hold.changing) {
            CrossBlend.freeze();
            return;
        }
        if (FarAtmosphere.afterPack()) finishPicture();
        if (hold != null && mc.player != null) {
            hold.note(mc.player, mc.getTimer().getGameTimeDeltaPartialTick(true));
            CrossBlend.keepWhole();
        }
        if (!FarAtmosphere.afterPack()) return;
        // with the gui shown the picture was taken before it; taken now it would hold the gui
        if (Minecraft.getInstance().options.hideGui) FarTunnel.capture();
    }

    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "portal_view"), DefaultVertexFormat.POSITION_COLOR, s -> viewShader = s);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
        FarSide.PunchProgram.register(e);
        FarSide.MaskProgram.register(e);
        FarAtmosphere.register(e);
        FarTunnel.register(e);
        CrossBlend.register(e);
    }

    /** How near the eye may come to a wall window's disc before she is stepped through: past the camera's near plane. */
    private static final double EARLY = 0.1;

    public static void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        sail(mc, 1);
        carryThrown(mc);
        trackTunnel(p);
        if (settleHold(mc)) return;
        if (PORTALS.isEmpty() || p.isPassenger()) return;
        double h = p.getBbHeight() / 2;
        Vec3 prev = new Vec3(p.xo, p.yo + h, p.zo), cur = p.position().add(0, h, 0);
        if (prev.distanceToSqr(cur) > 25 && Ships.frames == null) return;
        Vec3 eyePrev = new Vec3(p.xo, p.yo + p.getEyeHeight(), p.zo), eyeCur = p.getEyePosition();
        long now = now();
        for (PortalFrame f : PORTALS.values()) {
            if (f.link() < 0) continue;
            // on a ship under way she and the window went along together: what is left of her step is her own
            Vec3 from = Ships.along(mc.level, f, prev);
            if (from.distanceToSqr(cur) > 25) continue;
            boolean crossed = WindowwayService.crossed(f, from, cur);
            if (!crossed && !aboutToCross(f, Ships.along(mc.level, f, eyePrev), eyeCur, cur)) continue;
            Dest to = dest(f);
            if (to == null && !f.marked()) continue;
            boolean open = to != null && !f.has(PortalFrame.SHUT) && settled(f, now);
            // stepping through ahead of the server wherever the far side is here, loaded and has room for her; then
            // the server only follows, and nothing of the crossing shows but the far side coming up round her
            Vec3 feet = open && to.here() ? landingSpot(mc, p, f, to.frame(), cur) : null;
            if (!crossed && feet == null) continue;
            Net.toServer(new Payloads.PortalCross(f.id(), f.link(), feet != null, false, Optional.of(PortalFrame.moved(f, f.kept(), cur)),
                    Optional.of(Ships.speedAt(mc.level, f, p, p.getDeltaMovement())),
                    Optional.ofNullable(feet == null ? null : PortalFrame.movedFeet(to.frame(), to.frame().kept(), feet, p.getBbHeight()))));
            if (feet != null) {
                carry(p, f, to.frame(), feet);
                FarSide.steppedThrough(f, to.frame());
                CrossBlend.start(f, to.frame(), false);
                hold = null;
            }
            // whatever keeps this client from stepping her through itself (a marked window that turned back toward
            // where she came from a moment ago, no room to land, the far side not here), she is held at the disc until
            // the server takes her or turns her away: left to walk on, her eye went through the opened wall for a tick
            // and showed the street behind it before the server moved her
            else if (to != null && !f.has(PortalFrame.SHUT)) startHold(mc, p, f, to);
            return;
        }
        askAhead(mc, p, prev, cur, now);
    }

    /** The windows of this client's own level, as it knows them, for {@link ThrownThrough}. */
    public static Collection<PortalFrame> frames(Level level) {
        Minecraft mc = Minecraft.getInstance();
        return level == mc.level && !PORTALS.isEmpty() ? List.copyOf(PORTALS.values()) : List.of();
    }

    /** How far past a window's plane a thing in flight may be found the tick it went in: as far as anyone falls. */
    private static final double THROWN_REACH = 5;

    /**
     * Arrows, thrown things and dropped items this client moves itself go through a window here ahead of the server,
     * as she does, and fly on out of the far one. Left to the server they would hang in the wall behind the hole until
     * its word of the crossing came in, and an arrow there sticks fast. The server carries them all the same and puts
     * right whatever this client guessed wrong.
     */
    private static void carryThrown(Minecraft mc) {
        if (mc.level == null || PORTALS.isEmpty()) return;
        long now = now();
        for (PortalFrame f : List.copyOf(PORTALS.values())) {
            if (f.link() < 0 || f.has(PortalFrame.SHUT) || !settled(f, now)) continue;
            Dest to = dest(f);
            if (to == null || !to.here()) continue;
            AABB box = new AABB(f.center(), f.center()).inflate(f.radius() + 2 + THROWN_REACH);
            for (Entity e : mc.level.getEntities((Entity) null, box, x -> (x instanceof Projectile || x instanceof ItemEntity)
                    && x.isAlive() && !x.isPassenger() && !x.getType().is(WindowwayService.BLOCKED))) {
                double h = e.getBbHeight() / 2;
                Vec3 prev = Ships.along(mc.level, f, new Vec3(e.xo, e.yo + h, e.zo)), cur = e.position().add(0, h, 0);
                if (!WindowwayService.crossed(f, prev, cur)) continue;
                Vec3 feet = ExitCheck.find(mc.level, e, ExitCheck.arrival(f, to.frame(), cur, e.getBbHeight()), to.frame());
                if (feet == null) continue;
                Vec3 old = PortalFrame.mapPoint(f, to.frame(), prev).subtract(0, h, 0);
                Vec3 speed = PortalFrame.mapDir(f, to.frame(), Ships.speedAt(mc.level, f, e, e.getDeltaMovement()));
                old = old.subtract(Ships.pace(mc.level, to.frame(), old));
                e.setPos(feet);
                Vec3 vel = Ships.out(mc.level, to.frame(), e, speed);
                e.xo = old.x; e.yo = old.y; e.zo = old.z;
                e.xOld = old.x; e.yOld = old.y; e.zOld = old.z;
                e.setDeltaMovement(vel);
                if (e instanceof Projectile && vel.lengthSqr() > 1e-8) {
                    float[] r = ThrownThrough.flightRot(vel);
                    e.setYRot(r[0]);
                    e.setXRot(r[1]);
                    e.yRotO = r[0];
                    e.xRotO = r[1];
                }
            }
        }
    }

    /**
     * Whether her eye is about to reach a wall window's disc: in front of it, nearer than the camera's near plane will
     * let it be drawn, and coming closer. She is stepped through a tick early then, or the disc would be cut away by the
     * near plane for a frame and show the inside of the wall.
     */
    private static boolean aboutToCross(PortalFrame f, Vec3 eyePrev, Vec3 eyeCur, Vec3 mid) {
        if (Math.abs(f.n().y) > 0.5) return false;
        double a = f.side(eyePrev), b = f.side(eyeCur);
        if (!(b >= 0 && b < EARLY && b < a)) return false;
        double side = f.side(mid);
        return side >= 0 && side < WindowwayService.EARLY && f.inPlane(eyeCur) < f.discRadius() - 0.1
                && f.inOpening(mid.subtract(f.n().scale(side)));
    }

    /**
     * Where stepping through would set her down, worked out as the server does, or null where this client cannot tell:
     * the far side not loaded here, or no room. Where it is null the server finds her a place, or turns her away.
     */
    private static Vec3 landingSpot(Minecraft mc, LocalPlayer p, PortalFrame from, PortalFrame to, Vec3 mid) {
        Vec3 arrival = ExitCheck.arrival(from, to, mid, p.getBbHeight());
        var chunks = p.level().getChunkSource();
        if (!chunks.hasChunk(SectionPos.blockToSectionCoord(arrival.x), SectionPos.blockToSectionCoord(arrival.z))) return null;
        if (!has(p.level(), to)) return null;
        BlockPos c = BlockPos.containing(to.center());
        if (!chunks.hasChunk(SectionPos.blockToSectionCoord(c.getX()), SectionPos.blockToSectionCoord(c.getZ()))) return null;
        return ExitCheck.find(p.level(), p, arrival, to);
    }

    /**
     * Steps her through: set down at {@code feet}, where the server will set her down. Her last position is carried
     * along too, so the frames until the next tick go on from where she was, through the far window's hole and out; her
     * look and speed turn with the window. It is carried as it is, without the lift onto the far floor or the step out
     * in front that {@code feet} may hold: those are made over the tick, the way a step up a stair is, and not all at
     * once in the frame she goes through.
     */
    private static void carry(LocalPlayer p, PortalFrame from, PortalFrame to, Vec3 feet) {
        double h = p.getBbHeight() / 2;
        Vec3 old = PortalFrame.mapPoint(from, to, Ships.along(p.level(), from, new Vec3(p.xo, p.yo + h, p.zo))).subtract(0, h, 0);
        double deep = -to.side(old.add(0, p.getEyeHeight(), 0)) - HOLE_DEPTH;
        if (deep > 0) old = old.add(to.n().scale(deep));
        old = old.subtract(Ships.pace(p.level(), to, old));
        tunnelWindow = to.id();
        tunnelUntil = now() + 2;
        float[] yp = PortalFrame.look(from, to, p.getViewVector(1));
        float[] ypOld = PortalFrame.look(from, to, p.getViewVector(0));
        float dYaw = yp[0] - p.getYRot();
        Vec3 speed = PortalFrame.mapDir(from, to, Ships.speedAt(p.level(), from, p, p.getDeltaMovement()));
        p.setPos(feet);
        p.xo = old.x; p.yo = old.y; p.zo = old.z;
        p.xOld = old.x; p.yOld = old.y; p.zOld = old.z;
        p.setYRot(yp[0]);
        p.setXRot(yp[1]);
        p.yRotO = ypOld[0];
        p.xRotO = ypOld[1];
        p.yHeadRot += dYaw; p.yHeadRotO += dYaw;
        p.yBodyRot += dYaw; p.yBodyRotO += dYaw;
        p.yBob += dYaw; p.yBobO += dYaw;
        p.setDeltaMovement(Ships.out(p.level(), to, p, speed));
        p.resetFallDistance();
    }

    // ---- crossings the server makes ---------------------------------------------------------------------------

    /**
     * A crossing this client cannot make itself (the far side is in another dimension, or not loaded here). The server
     * is asked for it a little before she reaches the disc, by as much as its answer takes to come, so it sets her down
     * there just as she steps in. Until it does she walks on, and once at the disc ({@code pinned}) she is held in front
     * of it, the far side filling her view. Then the snapshot she was looking at is drawn round her where it lies
     * ({@link Landing}) until her client has built that place.
     */
    private static final class Hold {
        final long window;
        PortalFrame near, far;
        /** The dimension she goes from, and the one she goes to. */
        final ResourceKey<Level> dim, target;
        final SnapshotLevel snap;
        long sinceMs = System.currentTimeMillis();
        boolean pinned;
        /** Where she is held, once she is (by the window as it is kept, which a ship does not carry off). */
        Vec3 at;
        /** Where she stood and looked in the last frame on this side, and how fast she went. */
        Vec3 feet, vel = Vec3.ZERO, look;
        /** The level is being changed under her, since when, and whether the new one has its player yet. */
        boolean changing, reborn;
        /** Where the new level's player stands before the server says where she is. */
        Vec3 nowhere;
        long changedMs;

        Hold(PortalFrame near, PortalFrame far, ResourceKey<Level> dim, ResourceKey<Level> target, SnapshotLevel snap) {
            this.window = near.id();
            this.near = near;
            this.far = far;
            this.dim = dim;
            this.target = target;
            this.snap = snap;
        }

        /** Where she is held at this moment. */
        Vec3 place(LocalPlayer p) {
            return PortalFrame.movedFeet(near.kept(), near, at, p.getBbHeight());
        }

        /** Ships at either end go on meanwhile. */
        void sail() {
            if (Ships.frames == null) return;
            PortalFrame n = PORTALS.get(near.id()), f = PORTALS.get(far.id());
            if (f == null && FAR.get(near.id()) != null) f = FAR.get(near.id()).frame();
            if (n != null && n.samePlace(near)) near = n;
            if (f != null && f.samePlace(far)) far = f;
        }

        void note(LocalPlayer p, float pt) {
            feet = p.getPosition(pt);
            look = p.getViewVector(pt);
            if (p.getDeltaMovement().lengthSqr() > 1e-6) vel = p.getDeltaMovement();
        }
    }

    private record Landing(SnapshotLevel snap, PortalFrame far, ResourceKey<Level> dim, long startedMs) {}

    private static Hold hold;
    /** The window that turned her away last, and when: she is not asked for ahead there again for a while. */
    private static long refusedMe, refusedMeAt = Long.MIN_VALUE / 4;
    private static final int REFUSED_TICKS = 40;
    private static Landing landing;
    /** How far in front of the disc she is held: her eye clear of the camera's near plane. */
    private static final double HOLD_GAP = 0.12;
    private static final long HOLD_MS = 1500, LANDING_MS = 10_000;
    /** The server takes her from no further off than this, and is asked no more ticks ahead than this. */
    private static final double AHEAD_REACH = 1.6, AHEAD_TICKS = 4;
    /** How near a window between far places she must be for the way to the server to be timed, and the far side made ready. */
    private static final double READY_REACH = 8;

    private static Hold holdFor(Minecraft mc, LocalPlayer p, PortalFrame f, Dest to) {
        if (hold == null || hold.window != f.id() || !hold.far.samePlace(to.frame()) || hold.dim != p.level().dimension()) {
            FarFrame beyond = FAR.get(f.id());
            hold = new Hold(f, to.frame(), p.level().dimension(), to.here() || beyond == null ? p.level().dimension() : beyond.dim(), FarSnapshots.get(f.id(), to.frame().id()));
            hold.note(p, 1);
        }
        return hold;
    }

    private static void startHold(Minecraft mc, LocalPlayer p, PortalFrame f, Dest to) {
        double h = p.getBbHeight() / 2;
        Vec3 mid = p.position().add(0, h, 0);
        Hold h0 = holdFor(mc, p, f, to);
        h0.pinned = true;
        h0.sinceMs = System.currentTimeMillis();
        h0.at = PortalFrame.movedFeet(f, f.kept(), mid.add(f.n().scale(HOLD_GAP - f.side(mid))).subtract(0, h, 0), p.getBbHeight());
        if (p.getDeltaMovement().lengthSqr() > 1e-6) h0.vel = p.getDeltaMovement();
        keepHeld(p);
    }

    private static void keepHeld(LocalPlayer p) {
        Vec3 at = hold.place(p);
        p.setPos(at);
        p.xo = at.x; p.yo = at.y; p.zo = at.z;
        p.xOld = at.x; p.yOld = at.y; p.zOld = at.z;
        p.setDeltaMovement(Vec3.ZERO);
    }

    /** How long a word to the server and its answer take, in ticks: the slowest of the last few that were timed. */
    private static double roundTrip(Minecraft mc) {
        var pings = mc.getDebugOverlay().getPingLogger();
        long ms = 0;
        for (int i = Math.max(0, pings.size() - 3); i < pings.size(); i++) ms = Math.max(ms, pings.get(i));
        return ms / 50.0;
    }

    /** Whether going through {@code f} is for the server to do: the far side is not among the chunks of this client. */
    private static boolean serversToMake(Minecraft mc, Dest to) {
        if (!to.here() || !has(mc.level, to.frame())) return true;
        BlockPos c = BlockPos.containing(to.frame().center());
        return !mc.level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(c.getX()), SectionPos.blockToSectionCoord(c.getZ()));
    }

    /** Whether something solid, such as a closed gate or a pane, stops her on the {@code way} before she touches the disc. */
    private static boolean barred(Minecraft mc, LocalPlayer p, PortalFrame f, Vec3 way) {
        AABB b = p.getBoundingBox();
        double half = (Math.abs(f.n().x) * b.getXsize() + Math.abs(f.n().y) * b.getYsize() + Math.abs(f.n().z) * b.getZsize()) / 2;
        double closing = -way.dot(f.n()), free = f.side(b.getCenter()) - half;
        if (closing < 1e-4 || free <= 0) return false;
        Vec3 reach = way.scale(Math.min(1, free / closing));
        // what she steps over or brushes along does not stop her
        AABB body = new AABB(b.minX + 0.05, b.minY + Math.min(p.maxUpStep(), b.getYsize() / 2), b.minZ + 0.05, b.maxX - 0.05, b.maxY - 0.05, b.maxZ - 0.05);
        int steps = Math.max(1, (int) Math.ceil(reach.length() / 0.1));
        for (int i = 1; i <= steps; i++) if (!mc.level.noCollision(p, body.move(reach.scale((double) i / steps)))) return true;
        return false;
    }

    /** Asks the server for a crossing she is about to walk into, so its answer comes as she reaches the disc. */
    private static void askAhead(Minecraft mc, LocalPlayer p, Vec3 prev, Vec3 cur, long now) {
        if (hold != null) return;
        for (PortalFrame f : PORTALS.values()) {
            if (f.link() < 0 || f.has(PortalFrame.SHUT) || f.center().distanceToSqr(cur) > READY_REACH * READY_REACH || f.side(cur) < 0) continue;
            if (f.id() == refusedMe && now >= refusedMeAt && now - refusedMeAt < REFUSED_TICKS) continue;
            Dest to = dest(f);
            if (to == null || !settled(f, now) || !serversToMake(mc, to)) continue;
            if (p.tickCount % 10 == 0) mc.getConnection().send(new net.minecraft.network.protocol.ping.ServerboundPingRequestPacket(net.minecraft.Util.getMillis()));
            SnapshotLevel snap = FarSnapshots.get(f.id(), to.frame().id());
            if (snap != null && landing == null) FarSide.prepareLanding(snap, to.frame());
            Vec3 from = Ships.along(mc.level, f, prev);
            double left = f.side(cur) - EARLY, step = f.side(from) - f.side(cur);
            if (step < 0.04 || left > AHEAD_REACH || left / step > Math.min(AHEAD_TICKS, roundTrip(mc) + 0.4)) continue;
            Vec3 hit = cur.add(cur.subtract(from).scale(f.side(cur) / step));
            if (f.inPlane(hit) > f.discRadius() - 0.1 || barred(mc, p, f, hit.subtract(cur))) continue;
            holdFor(mc, p, f, to);
            Net.toServer(new Payloads.PortalCross(f.id(), f.link(), false, true, Optional.of(PortalFrame.moved(f, f.kept(), cur)),
                    Optional.of(Ships.speedAt(mc.level, f, p, p.getDeltaMovement())), Optional.empty()));
            return;
        }
    }

    /**
     * Keeps a held player where she is, or, once the server has set her down elsewhere, lets go of her and starts the
     * landing. Returns true while she is held.
     */
    private static boolean settleHold(Minecraft mc) {
        long ms = System.currentTimeMillis();
        if (landing != null && (mc.level == null || mc.level.dimension() != landing.dim() || ms - landing.startedMs() > LANDING_MS)) {
            landing = null;
            FarSide.endLanding();
        }
        if (hold == null) return false;
        hold.sail();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            hold = null;
            ShaderKeep.crossing(false);
            CrossBlend.clear();
            return false;
        }
        if (mc.level.dimension() != hold.dim) {
            // the new level is up while the player is still the old one, or the new one not yet told where she is
            if (!hold.reborn || !cameOut(p, hold.far)) {
                boolean elsewhere = hold.reborn && p.position().distanceTo(hold.nowhere) > 3;
                if (!elsewhere && ms - hold.changedMs < HOLD_MS) return false;
                hold = null;
                CrossBlend.clear();
                return false;
            }
            arrive(mc, p);
            return false;
        }
        double moved = p.position().distanceTo(hold.pinned ? hold.place(p) : Ships.along(mc.level, hold.near, hold.feet));
        if (moved > 2.5 && (hold.pinned || p.position().distanceTo(hold.far.center()) < 6)) {
            arrive(mc, p);
            return false;
        }
        if (!hold.pinned) {
            // asked for, and she walked off, or the server did not hear of it
            if (ms - hold.sinceMs > HOLD_MS || hold.near.side(p.position().add(0, p.getBbHeight() / 2, 0)) > AHEAD_REACH + 1) hold = null;
            return false;
        }
        // set back a little by the server (turned away, or set down close by): she is let go where it put her
        if (moved > 0.3 || ms - hold.sinceMs > HOLD_MS) {
            hold = null;
            return false;
        }
        keepHeld(p);
        return true;
    }

    private static boolean cameOut(LocalPlayer p, PortalFrame far) {
        return p.position().distanceTo(far.center()) <= far.radius() + 8;
    }

    /**
     * The server has set her down on the far side. She goes on from where she was in the last frame on this side, carried
     * across: her step, the way she looks (she may have looked round since the server heard of her) and her speed.
     */
    private static void arrive(Minecraft mc, LocalPlayer p) {
        Hold h = hold;
        hold = null;
        PortalFrame from = h.near, to = h.far;
        if (!cameOut(p, to)) {
            // somewhere else altogether: no crossing of ours
            CrossBlend.clear();
            return;
        }
        double half = p.getBbHeight() / 2;
        Vec3 old = PortalFrame.mapPoint(from, to, h.feet.add(0, half, 0)).subtract(0, half, 0);
        double deep = -to.side(old.add(0, p.getEyeHeight(), 0)) - HOLE_DEPTH;
        if (deep > 0) old = old.add(to.n().scale(deep));
        p.xo = old.x; p.yo = old.y; p.zo = old.z;
        p.xOld = old.x; p.yOld = old.y; p.zOld = old.z;
        float[] yp = PortalFrame.look(from, to, h.look);
        p.setYRot(yp[0]);
        p.setXRot(yp[1]);
        p.yRotO = yp[0];
        p.xRotO = yp[1];
        p.yHeadRot = p.yHeadRotO = p.yBodyRot = p.yBodyRotO = p.yBob = p.yBobO = yp[0];
        p.xBob = p.xBobO = yp[1];
        p.setDeltaMovement(PortalFrame.mapDir(from, to, h.vel));
        tunnelWindow = to.id();
        tunnelUntil = now() + 2;
        if (h.snap != null) landing = new Landing(h.snap, to, mc.level.dimension(), System.currentTimeMillis());
        CrossBlend.start(from, to, true);
    }

    /** At the start of a tick: a crossing the server made since the last one is taken up before she moves on. */
    public static void onClientTickPre(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (hold != null) settleHold(mc);
        if (mc.player != null && mc.level != null) buildAhead(mc);
    }

    private static int stillFor;

    /** Builds the shader pack for a dimension seen through a window while she stands still or has a screen open. */
    private static void buildAhead(Minecraft mc) {
        LocalPlayer p = mc.player;
        stillFor = p.getX() == p.xOld && p.getZ() == p.zOld && p.getYRot() == p.yRotO ? stillFor + 1 : 0;
        if (FAR.isEmpty() || hold != null || landing != null || (stillFor < 10 && mc.screen == null) || p.tickCount % 5 != 0) return;
        for (FarFrame f : FAR.values()) {
            PortalFrame near = PORTALS.get(f.id());
            if (near == null || f.dim() == mc.level.dimension() || near.link() < 0) continue;
            SnapshotLevel snap = FarSnapshots.get(f.id(), f.frame().id());
            if (snap == null || snap.dimType == null || !ShaderKeep.missing(f.dim(), snap.dimType)) continue;
            ShaderKeep.build(f.dim(), snap.dimType);
            return;
        }
    }

    /** The level is being changed: going through a window, the last frame stays on screen until she stands in the new one. */
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (!e.getLevel().isClientSide()) return;
        // the connection has the new level already; leaving the game, or taken to some third place, it is no crossing of ours
        var connection = Minecraft.getInstance().getConnection();
        net.minecraft.client.multiplayer.ClientLevel next = connection == null ? null : connection.getLevel();
        boolean crossing = hold != null && next != null && next != e.getLevel() && next.dimension() == hold.target && next.dimension() != hold.dim;
        // nor is the pack taken apart when the mist takes her
        ShaderKeep.crossing(crossing || com.fimkov.witchsatelier.client.MistClient.crossing());
        if (crossing) {
            hold.changing = true;
            hold.changedMs = System.currentTimeMillis();
        }
        else {
            hold = null;
            CrossBlend.clear();
        }
    }

    /** She leaves the game: nothing of a crossing is left for the next one. */
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        hold = null;
        landing = null;
        FarSide.endLanding();
        ShaderKeep.crossing(false);
        CrossBlend.release();
    }

    /** The new level's player goes on where the old one stopped: the hands stay up, the step does not start anew. */
    public static void onClone(ClientPlayerNetworkEvent.Clone e) {
        ShaderKeep.crossing(false);
        if (hold == null || !hold.changing) return;
        LocalPlayer was = e.getOldPlayer(), is = e.getNewPlayer();
        hold.reborn = true;
        hold.nowhere = is.position();
        is.getInventory().replaceWith(was.getInventory());
        ((com.fimkov.witchsatelier.mixin.client.AttackStrengthAccess) is).witchsatelier$attackStrength(
                ((com.fimkov.witchsatelier.mixin.client.AttackStrengthAccess) was).witchsatelier$attackStrength());
        ((com.fimkov.witchsatelier.mixin.client.LastHeldAccess) is).witchsatelier$lastHeld(
                ((com.fimkov.witchsatelier.mixin.client.LastHeldAccess) was).witchsatelier$lastHeld());
        is.walkDist = was.walkDist;
        is.walkDistO = was.walkDistO;
        is.bob = was.bob;
        is.oBob = was.oBob;
    }

    /** The loading screen is not opened by a crossing: it would let go of every key she holds, and stop her. */
    public static void onScreenOpening(ScreenEvent.Opening e) {
        if (hold != null && hold.changing && e.getNewScreen() instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) {
            // an open bag or menu belongs to the player left behind, and closes as it would for the loading screen
            if (e.getCurrentScreen() != null) e.setNewScreen(null);
            else e.setCanceled(true);
        }
    }

    /** The light her hands are drawn in, {@code light} but for the first moments after a crossing. */
    public static int handLight(int light) {
        return CrossBlend.handLight(light);
    }

    /** Whether she is near enough to a window for the picture of this frame to be the last one before a crossing. */
    private static boolean nearWindow(Vec3 eye) {
        if (hold != null) return true;
        for (PortalFrame f : PORTALS.values()) {
            if (f.link() < 0 || f.has(PortalFrame.SHUT)) continue;
            double side = f.side(eye);
            if (side > -0.5 && side < 5 && f.inPlane(eye) < f.radius() + 2) return true;
        }
        return false;
    }

    /** The place round her is here: its chunk, and her own section built (or stood in for). */
    private static boolean placeIsHere(Minecraft mc) {
        LocalPlayer p = mc.player;
        return p != null && mc.level != null && mc.level.getChunkSource().hasChunk(p.chunkPosition().x, p.chunkPosition().z)
                && mc.levelRenderer.isSectionCompiled(p.blockPosition());
    }

    /** Whether she is between two levels, with no place in the new one yet: what is drawn then is no picture of anything. */
    private static boolean nowhere() {
        return hold != null && hold.changing;
    }

    private static void finishPicture() {
        Minecraft mc = Minecraft.getInstance();
        FarAtmosphere.draw();
        if (CrossBlend.active() && placeIsHere(mc)) CrossBlend.arrived();
        CrossBlend.finish(nearWindow(mc.gameRenderer.getMainCamera().getPosition()));
    }

    /** While she is held she does not walk on into the wall. */
    public static void onMovementInput(MovementInputUpdateEvent e) {
        if (hold == null || !hold.pinned) return;
        var in = e.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.jumping = false;
        in.up = in.down = in.left = in.right = false;
    }

    /**
     * The screen a dimension change puts up is not drawn after a crossing: the far side she was looking at stays on
     * screen, drawn where it lies in the new level, until the level has been built round her.
     */
    public static void onScreenRender(ScreenEvent.Rendering e) {
        if (!(e.getScreen() instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen)) return;
        if ((hold != null && hold.changing) || (landing != null && System.currentTimeMillis() - landing.startedMs() < LANDING_MS)) e.setCanceled(true);
    }

    /** Draws the landing, if there is one. */
    private static void land(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        try {
            FarSide.drawStepped(e);
        } catch (Throwable ex) {
            WitchsAtelier.LOGGER.warn("windowway stand-in failed", ex);
        }
        settleHold(mc);
        if (hold != null && hold.snap != null) FarSide.prepareLanding(hold.snap, hold.far);
        if (landing == null) return;
        boolean more;
        try {
            PortalFrame at = PORTALS.get(landing.far().id());
            more = FarSide.drawLanding(landing.snap(), at != null && at.samePlace(landing.far()) ? at : landing.far(), e);
        } catch (Throwable ex) {
            WitchsAtelier.LOGGER.warn("windowway landing failed", ex);
            more = false;
        }
        if (!more) {
            landing = null;
            FarSide.endLanding();
        }
    }

    private record Seen(PortalFrame near, PortalFrame far) {}

    public static void onFramePre(RenderFrameEvent.Pre e) {
        Arrays.fill(VIEWING, -1);
        // lips left over from a pass that stopped short would otherwise be drawn with the next pass' camera
        LIPS.clear();
        FarSide.endFrame();
        FarAtmosphere.beginFrame();
        Minecraft mc = Minecraft.getInstance();
        sail(mc, e.getPartialTick().getGameTimeDeltaPartialTick(true));
        if (hold != null) settleHold(mc);
        if (mc.level == null || mc.player == null || PORTALS.isEmpty() || lastProjection == null || mc.noRender) return;
        if (System.getProperty("witchsatelier.fxoff", "").contains("portalpass") || inline()) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        var type = mc.options.getCameraType();

        PortalCamera.copyEyeHeight(mc.gameRenderer.getMainCamera(), CAMERA);
        CAMERA.setup(mc.level, mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity(), !type.isFirstPerson(), type.isMirrored(), pt);
        Vec3 eye = CAMERA.getPosition();
        Quaternionf rot = new Quaternionf(CAMERA.rotation());

        double reach = mc.options.getEffectiveRenderDistance() * 16 - 24;
        double t = mc.level.getGameTime() + pt;
        List<Seen> seen = new ArrayList<>();
        for (PortalFrame f : PORTALS.values()) {
            if (f.side(eye) <= 0.01) continue;
            Dest to = shown(f, t);
            if (!live(mc, f, to, t)) continue;
            if (f.center().distanceTo(eye) >= 48 || to.frame().center().distanceTo(mc.player.position()) > reach) continue;
            if (lastFrustum != null && !lastFrustum.isVisible(new AABB(f.center(), f.center()).inflate(f.radius()))) continue;
            seen.add(new Seen(f, to.frame()));
        }
        seen.sort(Comparator.comparingDouble(s -> s.near().center().distanceTo(eye)));
        for (int k = 0; k < Math.min(MAX_VIEWS, seen.size()); k++) {
            Seen s = seen.get(k);
            if (picture(mc, e, pt, eye, rot, s.near(), s.far(), k, graphFor(s.near(), s.far()))) VIEWING[k] = s.near().id();
        }
    }

    private static boolean picture(Minecraft mc, RenderFrameEvent.Pre e, float pt, Vec3 eye, Quaternionf rot, PortalFrame best, PortalFrame partner, int k, Graph graph) {
        viewPartner = partner.id();
        viewPartnerFrame = partner;

        Vec3 vEye = PortalFrame.mapPoint(best, partner, eye);
        Quaternionf vRot = PortalFrame.rotation(best, partner).mul(rot);
        CAMERA.setup(mc.level, mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity(), true, false, pt);
        CAMERA.place(vEye, vRot);
        Matrix4f modelView = new Matrix4f().rotation(new Quaternionf(vRot).conjugate());
        if (!cullable(modelView, lastProjection, vEye)) {
            if (WARNED.size() > 64) WARNED.clear();
            if (WARNED.add(best.id() ^ (partner.id() * 31))) WitchsAtelier.LOGGER.warn("windowway view skipped, its camera cannot be culled: eye {} from {} through {} to {}",
                    vEye, eye, best, partner);
            viewPartner = -1;
            viewPartnerFrame = null;
            return false;
        }
        Matrix4f projection = oblique(lastProjection, modelView, partner, vEye);

        RenderTarget main = mc.getMainRenderTarget();
        LevelRenderer lr = mc.levelRenderer;
        inPortalPass = true;
        try {
            if (!System.getProperty("witchsatelier.fxoff", "").contains("noswap")) graph.swapIn(lr);
            lr.prepareCullFrustum(vEye, modelView, lastProjection);
            SeenThrough.around(mc.level, partner, FarSide.RADIUS);
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            if (!System.getProperty("witchsatelier.fxoff", "").contains("portalrender"))
                lr.renderLevel(e.getPartialTick(), FarPick.active() && !mc.options.hideGui, CAMERA, mc.gameRenderer, mc.gameRenderer.lightTexture(), modelView, projection);
        } catch (Throwable t) {
            WitchsAtelier.LOGGER.warn("windowway view failed", t);
        } finally {
            graph.swapOut(lr);
            inPortalPass = false;
            viewPartner = -1;
            viewPartnerFrame = null;
            LIPS.clear();
        }

        RenderTarget view = VIEWS[k];
        if (view == null) {
            view = VIEWS[k] = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            view.setClearColor(0, 0, 0, 0);
        }
        if (view.width != main.width || view.height != main.height) view.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, view.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, view.width, view.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        return true;
    }

    private static final java.util.Set<Long> WARNED = new java.util.HashSet<>();

    /** Iris lips waiting for the block entities to be drawn, with the plain renderer. */
    private static final List<Runnable> LIPS = new ArrayList<>();

    /**
     * Whether the level renderer can cull from this camera. It steps a frustum back along its view until the cube
     * round the eye lies wholly inside, with no end to the stepping: a camera that is not a number, or one that never
     * gets there, would hang the game. The same steps are taken here, a bounded number of times.
     */
    private static boolean cullable(Matrix4f modelView, Matrix4f projection, Vec3 eye) {
        if (!Double.isFinite(eye.x) || !Double.isFinite(eye.y) || !Double.isFinite(eye.z) || !modelView.isFinite() || !projection.isFinite()) return false;
        Matrix4f m = new Matrix4f(projection).mul(modelView);
        org.joml.FrustumIntersection in = new org.joml.FrustumIntersection(m);
        Vector4f view = m.transformTranspose(new Vector4f(0, 0, 1, 0));
        double x0 = Math.floor(eye.x / 8) * 8, y0 = Math.floor(eye.y / 8) * 8, z0 = Math.floor(eye.z / 8) * 8;
        double x1 = Math.ceil(eye.x / 8) * 8, y1 = Math.ceil(eye.y / 8) * 8, z1 = Math.ceil(eye.z / 8) * 8;
        double cx = eye.x, cy = eye.y, cz = eye.z;
        for (int i = 0; i < 256; i++) {
            if (in.intersectAab((float) (x0 - cx), (float) (y0 - cy), (float) (z0 - cz), (float) (x1 - cx), (float) (y1 - cy), (float) (z1 - cz))
                    == org.joml.FrustumIntersection.INSIDE) return true;
            cx -= view.x * 4f;
            cy -= view.y * 4f;
            cz -= view.z * 4f;
        }
        return false;
    }

    /**
     * How far past the partner's plane the picture starts: just enough to leave out the wall the partner is drawn on.
     * More than that cut away the first stretch of a floor running up to the window, and showed what lay under it.
     */
    private static final double CUT = 0.005;

    private static Matrix4f oblique(Matrix4f proj, Matrix4f modelView, PortalFrame at, Vec3 eye) {
        Vec3 n = at.n();
        Vec3 rel = at.center().subtract(eye);
        Vector3f nv = modelView.transformDirection(new Vector3f((float) n.x, (float) n.y, (float) n.z));
        Vector4f c = new Vector4f(nv.x, nv.y, nv.z, (float) -(n.dot(rel) + CUT));
        if (c.w > -0.01f) return new Matrix4f(proj);
        Matrix4f inv = new Matrix4f(proj).invert();

        Vector4f cc = new Matrix4f(inv).transpose().transform(new Vector4f(c));
        Vector4f q = inv.transform(new Vector4f(Math.signum(cc.x), Math.signum(cc.y), 1f, 1f));
        Matrix4f m = new Matrix4f(proj);
        Vector4f row3 = new Vector4f(m.m03(), m.m13(), m.m23(), m.m33());
        float a = 2f * row3.dot(q) / c.dot(q);
        m.m02(a * c.x - row3.x);
        m.m12(a * c.y - row3.y);
        m.m22(a * c.z - row3.z);
        m.m32(a * c.w - row3.w);
        return m;
    }

    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            // without a shader pack the frame is finished here, before the hand
            if (!inPortalPass && !nowhere()) CrossBlend.depth(e, nearWindow(e.getCamera().getPosition()));
            if (!inPortalPass && !FarAtmosphere.afterPack()) {
                finishPicture();
                FarTunnel.capture();
            }
            return;
        }
        boolean inline = inline();
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            if (!FarSide.shadowPass() && !inPortalPass) {
                try {
                    FarSide.drawTranslucent();
                    // a far block picked through a disc, outlined where it shows behind the disc; a picture draws its own
                    if (inline) FarPick.draw(e);
                    FarPick.drawSnapshot(e);
                } catch (Throwable ex) {
                    WitchsAtelier.LOGGER.warn("windowway far side failed", ex);
                }
            }
            return;
        }
        if (e.getStage() == (inline ? RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES : RenderLevelStageEvent.Stage.AFTER_ENTITIES)
                && !inPortalPass && !FarSide.shadowPass()) land(e);
        if (!inline && e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            // the lips of turning irises go over the wall's stand-in blocks, which are drawn after the discs
            List<Runnable> lips = List.copyOf(LIPS);
            LIPS.clear();
            for (Runnable r : lips) r.run();
            return;
        }
        if (e.getStage() != (inline ? RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES : RenderLevelStageEvent.Stage.AFTER_ENTITIES) || PORTALS.isEmpty()) return;
        if (inline && FarSide.shadowPass()) return;
        if (!inPortalPass) {
            lastProjection = new Matrix4f(e.getProjectionMatrix());
            lastFrustum = e.getFrustum();
        }
        Vec3 cam = e.getCamera().getPosition();
        Minecraft mc = Minecraft.getInstance();
        long time = mc.level == null ? 0 : mc.level.getGameTime();
        double t = time + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Frustum onScreen = inPortalPass ? null : viewFrustum(e, cam);
        Map<Long, Shown> open = inPortalPass ? Map.of() : opened(mc, cam, onScreen, t, inline);
        List<Opened> drawnNow = new ArrayList<>();

        for (PortalFrame f : PORTALS.values()) {
            if (f.center().distanceTo(cam) > 128) continue;
            // off screen: nothing of it shows, its lip and rim among it (a hall of windows behind her cost as much as in front)
            if (onScreen != null && !onScreen.isVisible(new AABB(f.center(), f.center()).inflate(f.radius() + 0.5))) continue;
            boolean front = f.side(cam) > 0;

            if (inPortalPass && f.id() == viewPartner) continue;
            if (!inPortalPass && inTunnel(f, cam)) continue;
            double iris = open(f, t), dim = dim(f, t);
            if (f.marked() && iris < 0.05) {
                // all but shut: only the lip shows, closing to a point, with no sliver of a face behind it
                if (inline) lip(f, cam, dim, iris);
                else LIPS.add(() -> lip(f, cam, dim, iris));
                continue;
            }
            Shown far = open.get(f.id());
            if (far != null) {
                boolean drawn = false;
                try {
                    drawn = FarSide.draw(f, far.far(), e, iris, far.snap());
                } catch (Throwable ex) {
                    WitchsAtelier.LOGGER.warn("windowway far side failed", ex);
                }
                if (drawn) {
                    drawnNow.add(new Opened(f, iris));
                    rim(f, cam, t, dim, iris);
                    continue;
                }
            }
            int k = inPortalPass || !front || viewShader == null ? -1 : pictureOf(f.id());
            Dest to = shown(f, t);
            // a marked window that looks somewhere this client is not told of shows fog, as it does for any far place
            Face face = k >= 0 ? Face.PICTURE : to == null ? (f.marked() && f.link() >= 0 ? Face.FOG : Face.IDLE)
                    : f.marked() && !live(mc, f, to, t) ? Face.FOG : Face.JOINED;
            if (face == Face.FOG) fog(f, to, cam, t, iris, dim);
            else disc(f, to, cam, k, face, t, iris, dim);
            // the wall is not there inside a picture or a fog: the ink drawn on it hides, as it does where the far
            // side is drawn into the world
            if (face == Face.PICTURE || face == Face.FOG) drawnNow.add(new Opened(f, iris));
            if (inline) lip(f, cam, dim, iris);
            else if (iris < 0.999 && f.marked()) LIPS.add(() -> lip(f, cam, dim, iris));
        }
        if (!inPortalPass) openedLast = drawnNow;
    }

    /**
     * The view of this frame as a frustum of our own: Sodium culls with its own and leaves the level renderer's
     * stale, so the event's frustum cannot be trusted with one installed.
     */
    private static Frustum viewFrustum(RenderLevelStageEvent e, Vec3 cam) {
        Frustum f = new Frustum(e.getModelViewMatrix(), e.getProjectionMatrix());
        f.prepare(cam.x, cam.y, cam.z);
        return f;
    }

    /**
     * The joined discs, nearest first, whose far side is drawn into the world this frame, each with what it shows: its
     * far side in this client's own level (only when {@code inline}; otherwise those are pictures), or a snapshot of it
     * when the server sent one, in either way of drawing.
     */
    private static Map<Long, Shown> opened(Minecraft mc, Vec3 eye, Frustum frustum, double t, boolean inline) {
        if (mc.player == null) return Map.of();
        double reach = mc.options.getEffectiveRenderDistance() * 16 - 24;
        List<Seen> seen = new ArrayList<>();
        Map<Long, SnapshotLevel> snaps = new HashMap<>();
        for (PortalFrame f : PORTALS.values()) {
            if (f.side(eye) <= 0.01) continue;
            Dest to = shown(f, t);
            if (to == null || open(f, t) < 0.05 || f.center().distanceTo(eye) >= 64) continue;
            SnapshotLevel snap = f.has(PortalFrame.SHUT) ? null : FarSnapshots.get(f.id(), to.frame().id());
            if (snap == null && (!inline || !live(mc, f, to, t) || to.frame().center().distanceTo(mc.player.position()) > reach)) continue;
            if (frustum != null && !frustum.isVisible(new AABB(f.center(), f.center()).inflate(f.radius()))) continue;
            seen.add(new Seen(f, to.frame()));
            if (snap != null) snaps.put(f.id(), snap);
        }
        seen.sort(Comparator.comparingDouble(s -> s.near().center().distanceTo(eye)));
        Map<Long, Shown> out = new LinkedHashMap<>();
        for (int i = 0; i < Math.min(3, seen.size()); i++) out.put(seen.get(i).near().id(), new Shown(seen.get(i).far(), snaps.get(seen.get(i).near().id())));
        return out;
    }

    /** The glowing edge of an opened disc, in the colour the pair shares; drawn as light, so shader packs keep it. */
    private static void rim(PortalFrame f, Vec3 cam, double time, double dim, double open) {
        if (System.getProperty("witchsatelier.fxoff", "").contains("norim")) return;
        int seg = 96;
        double r = f.discRadius();
        Vec3 c = f.center().add(f.n().scale(f.side(cam) > 0 ? 0.006 : -0.006)).subtract(cam);
        int pair = pairColour(f);
        // a marked window wears its mark's colour more boldly, so it is told from a plain one across a hall, where
        // the ink ring round both would otherwise look alike
        boolean marked = f.marked();
        double inner = marked ? 0.74 : 0.9;
        int base = marked ? 85 : 40, swing = marked ? 85 : 70;
        int edge = lerp(pair, 0xFFFFFF, marked ? 0.3 : 0.5);
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var b = buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning());
        int flash = lerp(pair, 0xFFFFFF, 0.55);
        // stepping up to the disc (from two and a half blocks) its glow thins out: up close it would fill the view
        // with a haze that is gone the frame she is through, a flash at every crossing
        double k = Math.max(0, Math.min(1, (Math.abs(f.side(cam)) - 0.3) / 2.2));
        k = k * k * (3 - 2 * k);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            double sw0 = Math.sin(time * 0.08 + i * 0.35) * 0.5 + 0.5, sw1 = Math.sin(time * 0.08 + (i + 1) * 0.35) * 0.5 + 0.5;
            ring(b, c, f, a0, a1, r * inner, r * 1.0, lerp(pair, 0xFFFFFF, 0.25), (int) ((base + swing * sw0) * k), (int) ((base + swing * sw1) * k), 0);
            ring(b, c, f, a0, a1, r * 1.0, r * 1.06, edge, (int) ((150 + 100 * sw0) * k), (int) ((150 + 100 * sw1) * k), 1);
            if (marked) ring(b, c, f, a0, a1, r * 1.06, r * 1.16, pair, (int) ((60 + 40 * sw0) * k), (int) ((60 + 40 * sw1) * k), 1);
            if (dim > 0) {
                // turning someone away, the window flashes pale from its edge inward, over the far side
                band(b, c, f, a0, a1, 0, r * 0.45, flash, (int) (70 * dim), (int) (110 * dim));
                band(b, c, f, a0, a1, r * 0.45, r, flash, (int) (110 * dim), (int) (230 * dim));
            }
        }
        buffers.endBatch(net.minecraft.client.renderer.RenderType.lightning());
        lip(f, cam, dim, open);
    }

    /**
     * The bright lip of a turning window's iris: a thin band of light just inside the edge where the wall closes in,
     * and a soft glow spilling out over the wall from it. Drawn as light, so shader packs keep it.
     */
    private static void lip(PortalFrame f, Vec3 cam, double dim, double open) {
        if (open >= 0.999 || !f.marked()) return;
        double r = f.discRadius() * open;
        double strength = Math.min(1, (1 - open) * 6) * (1 - dim);
        if (strength <= 0.01) return;
        Vec3 c = f.center().add(f.n().scale(f.side(cam) > 0 ? 0.007 : -0.007)).subtract(cam);
        int pair = pairColour(f);
        int band = lerp(pair, 0xFFFFFF, 0.6), glow = lerp(pair, 0xFFFFFF, 0.35);
        int seg = 96;
        // with the plain renderer this comes before the block entities, among them the wall's stand-in blocks round
        // the opening: light that wrote depth would keep them from being drawn behind it, so it is laid on by hand
        boolean byHand = !inline();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        com.mojang.blaze3d.vertex.VertexConsumer b = byHand ? Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR)
                : buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning());
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            int in = (int) (235 * strength), out = (int) (150 * strength);
            ring(b, c, f, a0, a1, Math.max(0, r - 0.07), r, band, in, in, 0);
            ring(b, c, f, a0, a1, r, r + 0.22, glow, out, out, 1);
        }
        if (!byHand) {
            buffers.endBatch(net.minecraft.client.renderer.RenderType.lightning());
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(((BufferBuilder) b).buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    /** One slice of a band from radius {@code r0} to {@code r1}, its alpha running from {@code alphaIn} to {@code alphaOut}. */
    private static void band(com.mojang.blaze3d.vertex.VertexConsumer b, Vec3 c, PortalFrame f, double a0, double a1, double r0, double r1, int rgb, int alphaIn, int alphaOut) {
        Vec3 i0 = c.add(f.u().scale(Math.cos(a0) * r0)).add(f.v().scale(Math.sin(a0) * r0));
        Vec3 i1 = c.add(f.u().scale(Math.cos(a1) * r0)).add(f.v().scale(Math.sin(a1) * r0));
        Vec3 o0 = c.add(f.u().scale(Math.cos(a0) * r1)).add(f.v().scale(Math.sin(a0) * r1));
        Vec3 o1 = c.add(f.u().scale(Math.cos(a1) * r1)).add(f.v().scale(Math.sin(a1) * r1));
        quad(b, i0, rgb, alphaIn); quad(b, o0, rgb, alphaOut); quad(b, o1, rgb, alphaOut); quad(b, i1, rgb, alphaIn);
    }

    /** One slice of a band from radius {@code r0} to {@code r1}; the glow fades towards the inside or the outside. */
    private static void ring(com.mojang.blaze3d.vertex.VertexConsumer b, Vec3 c, PortalFrame f, double a0, double a1, double r0, double r1, int rgb, int alpha0, int alpha1, int fadeIn) {
        Vec3 i0 = c.add(f.u().scale(Math.cos(a0) * r0)).add(f.v().scale(Math.sin(a0) * r0));
        Vec3 i1 = c.add(f.u().scale(Math.cos(a1) * r0)).add(f.v().scale(Math.sin(a1) * r0));
        Vec3 o0 = c.add(f.u().scale(Math.cos(a0) * r1)).add(f.v().scale(Math.sin(a0) * r1));
        Vec3 o1 = c.add(f.u().scale(Math.cos(a1) * r1)).add(f.v().scale(Math.sin(a1) * r1));
        int in0 = fadeIn == 0 ? 0 : alpha0, in1 = fadeIn == 0 ? 0 : alpha1, out0 = fadeIn == 0 ? alpha0 : 0, out1 = fadeIn == 0 ? alpha1 : 0;
        quad(b, i0, rgb, in0); quad(b, o0, rgb, out0); quad(b, o1, rgb, out1); quad(b, i1, rgb, in1);
    }

    /** A marked window shows its mark's colour; a plain one the colour of its pair, or grey while it waits. */
    static int pairColour(PortalFrame f) {
        if (f.marked()) return f.tint() & 0xFFFFFF;
        if (f.link() < 0) return 0x8A8898;
        long key = Math.min(f.id(), f.link()) * 0x9E3779B97F4A7C15L;
        float hue = ((key >>> 40) & 0xFFFF) / 65536f;
        return java.awt.Color.HSBtoRGB(hue, 0.55f, 1f) & 0xFFFFFF;
    }

    private static int pictureOf(long id) {
        for (int k = 0; k < MAX_VIEWS; k++) if (VIEWING[k] == id && VIEWS[k] != null) return k;
        return -1;
    }

    /**
     * What a disc shows when nothing is drawn through it: a picture of the far side; a plain dark opening with a
     * glowing rim; a slow fog in the window's colour, when the far side is too far off to be seen; or the quiet rim
     * of a window that looks nowhere.
     */
    private enum Face { PICTURE, JOINED, FOG, IDLE }

    /**
     * The fog of a window whose far side cannot be seen from here: a dark recess, evenly deep and darkest at its very
     * edge, where the mist thins, with slow banks of mist in the colour of the place it looks at drifting across it. The mist is laid on as
     * light rather than painted, so it glows the same with a shader pack as without one (a pack lights plain coloured
     * shapes as surfaces, by the sun, which turned painted mist into a pastel ball by day and black by night). A
     * window that turns someone away flashes pale through its fog, from the edge inward.
     */
    private static void fog(PortalFrame f, Dest to, Vec3 cam, double time, double open, double dim) {
        double r = f.discRadius() * open;
        if (r < 0.01) return;
        double side = f.side(cam) > 0 ? 1 : -1;
        Vec3 c = f.center().add(f.n().scale(0.004 * side)).subtract(cam);
        // the colour of the place the window looks at, so a retuned window shows where it looks now
        int tone = to != null && to.frame().tint() >= 0 ? to.frame().tint() & 0xFFFFFF : pairColour(f);
        boolean shut = f.has(PortalFrame.SHUT);
        boolean near = c.length() < 24;
        int seg = near ? 64 : 32, rings = near ? 14 : 7;

        // the recess: opaque, so nothing of the wall shows through, and of one colour, as a shader pack shades plain
        // shapes flat; it darkens toward the edge only where the mist thins out over it
        // one that leads into the labyrinth's mist is full of it, right to its rim
        boolean misty = f.has(PortalFrame.MIST);
        int deep = misty ? com.fimkov.witchsatelier.client.MistClient.colour(0.95) : lerp(0x030207, tone, 0.06);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            vtx(b, c, deep, 255); vtx(b, at(c, f, a0, r), deep, 255); vtx(b, at(c, f, a1, r), deep, 255);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        if (misty) return;

        // the mist, worked out once for each corner of the mesh (neighbouring cells share them), across the disc
        // rather than round it so the middle has no seam or spokes
        int lo = brightest(tone, 120), hi = lerp(brightest(tone, 200), 0xFFFFFF, 0.2);
        if (shut) {
            lo = lerp(lo, grey(lo), 0.6);
            hi = lerp(hi, grey(hi), 0.6);
        }
        int flashTone = lerp(brightest(tone, 230), 0xFFFFFF, 0.6);
        int[] col = new int[(rings + 1) * seg], alpha = new int[(rings + 1) * seg];
        double s = time * 0.03;
        for (int j = 0; j <= rings; j++) {
            double q = (double) j / rings;
            double edge = 1 - 0.8 * smooth(0.7, 1.0, q);
            for (int i = 0; i < seg; i++) {
                double a = i * Math.PI * 2 / seg;
                double k = smooth(0.25, 0.85, mist(Math.cos(a) * q, Math.sin(a) * q, s));
                double al = (0.16 + 0.62 * k) * edge * (shut ? 0.3 : 1);
                int cc = lerp(lo, hi, k);
                if (dim > 0) {
                    double fl = dim * (0.35 + 0.65 * q);
                    cc = lerp(cc, flashTone, Math.min(1, fl * 1.2));
                    al = Math.min(1, al + 0.85 * fl);
                }
                col[j * seg + i] = cc;
                alpha[j * seg + i] = (int) (255 * al);
            }
        }
        Vec3 cm = f.center().add(f.n().scale(0.005 * side)).subtract(cam);
        boolean byHand = !inline();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        com.mojang.blaze3d.vertex.VertexConsumer m = byHand ? Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR)
                : buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning());
        for (int j = 0; j < rings; j++) {
            double r0 = r * j / rings, r1 = r * (j + 1) / rings;
            for (int i = 0; i < seg; i++) {
                int i1 = (i + 1) % seg;
                double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
                int p00 = j * seg + i, p01 = j * seg + i1, p10 = (j + 1) * seg + i, p11 = (j + 1) * seg + i1;
                quad(m, at(cm, f, a0, r0), col[p00], alpha[p00]);
                quad(m, at(cm, f, a0, r1), col[p10], alpha[p10]);
                quad(m, at(cm, f, a1, r1), col[p11], alpha[p11]);
                quad(m, at(cm, f, a1, r0), col[p01], alpha[p01]);
            }
        }
        if (!byHand) {
            buffers.endBatch(net.minecraft.client.renderer.RenderType.lightning());
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(((BufferBuilder) m).buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    /** How thick the mist is at a point of the disc ({@code x}, {@code y} within the unit circle), from about 0 to 1. */
    private static double mist(double x, double y, double s) {
        double wx = x + 0.25 * Math.sin(2.6 * y + 0.6 * s + 0.4), wy = y + 0.25 * Math.sin(2.3 * x - 0.5 * s + 2.1);
        double banks = Math.sin(3.4 * wx + 1.5 * wy + s) + Math.sin(-2.1 * wx + 3.2 * wy - 0.7 * s + 1.7);
        double wisps = Math.sin(7.1 * wx - 3.4 * wy - 0.4 * s + 0.8) + Math.sin(2.9 * wx + 6.6 * wy + 0.3 * s + 2.6);
        return 0.5 + 0.2 * banks + 0.13 * wisps;
    }

    private static Vec3 at(Vec3 c, PortalFrame f, double a, double r) {
        return c.add(f.u().scale(Math.cos(a) * r)).add(f.v().scale(Math.sin(a) * r));
    }

    /** {@code rgb} scaled so its brightest channel is {@code max}. */
    private static int brightest(int rgb, int max) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int m = Math.max(r, Math.max(g, b));
        if (m == 0) return (max << 16) | (max << 8) | max;
        double k = max / (double) m;
        return ((int) Math.min(255, r * k) << 16) | ((int) Math.min(255, g * k) << 8) | (int) Math.min(255, b * k);
    }

    private static int grey(int rgb) {
        int y = (int) (0.3 * ((rgb >> 16) & 255) + 0.59 * ((rgb >> 8) & 255) + 0.11 * (rgb & 255));
        return (y << 16) | (y << 8) | y;
    }

    static final int DARK = 0x07050F;

    /**
     * The colour at the edge of the plain disc of {@code f} (segment {@code i}, at angle {@code a}), as a window shows
     * it where nothing is seen through it; its middle is {@link #DARK}. For a window standing in a far side.
     */
    static int plainEdge(PortalFrame f, int i, double a, double time) {
        Face face = dest(f) != null ? Face.JOINED : Face.IDLE;
        return shade(face, f, pairColour(f), f.has(PortalFrame.SHUT), i, a, 1, time, 1);
    }

    /**
     * Draws a disc whose iris is {@code open} of the way open: past the iris the wall itself shows, with a bright lip
     * at the iris' edge. {@code dim} darkens the whole while the window turns someone away.
     */
    private static void disc(PortalFrame f, Dest to, Vec3 cam, int k, Face face, double time, double open, double dim) {
        boolean picture = face == Face.PICTURE;
        int seg = 64, rings = 1;
        double full = f.discRadius();
        double r = picture ? full : full * open;
        if (r < 0.01) return;
        Vec3 c = f.center().add(f.n().scale(f.side(cam) > 0 ? 0.004 : -0.004)).subtract(cam);
        int pair = pairColour(f);
        double lit = 1 - dim;
        boolean shut = f.has(PortalFrame.SHUT);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        if (!picture && rings == 1) {
            plainDisc(b, f, c, r, face, pair, shut, time, lit, open, cam);
        } else for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            if (picture) {
                Vec3 p0 = c.add(f.u().scale(Math.cos(a0) * r)).add(f.v().scale(Math.sin(a0) * r));
                Vec3 p1 = c.add(f.u().scale(Math.cos(a1) * r)).add(f.v().scale(Math.sin(a1) * r));
                vtx(b, c, pair, 0);
                vtx(b, p0, pair, 120);
                vtx(b, p1, pair, 120);
                continue;
            }
            for (int j = 0; j < rings; j++) {
                double r0 = r * j / rings, r1 = r * (j + 1) / rings;
                double q0 = (double) j / rings, q1 = (double) (j + 1) / rings;
                Vec3 i0 = c.add(f.u().scale(Math.cos(a0) * r0)).add(f.v().scale(Math.sin(a0) * r0));
                Vec3 i1 = c.add(f.u().scale(Math.cos(a1) * r0)).add(f.v().scale(Math.sin(a1) * r0));
                Vec3 o0 = c.add(f.u().scale(Math.cos(a0) * r1)).add(f.v().scale(Math.sin(a0) * r1));
                Vec3 o1 = c.add(f.u().scale(Math.cos(a1) * r1)).add(f.v().scale(Math.sin(a1) * r1));
                int ci0 = shade(face, f, pair, shut, i, a0, q0, time, lit), ci1 = shade(face, f, pair, shut, i, a1, q0, time, lit);
                int co0 = shade(face, f, pair, shut, i, a0, q1, time, lit), co1 = shade(face, f, pair, shut, i, a1, q1, time, lit);
                vtx(b, o0, co0, 255); vtx(b, o1, co1, 255); vtx(b, i1, ci1, 255);
                if (j > 0) { vtx(b, o0, co0, 255); vtx(b, i1, ci1, 255); vtx(b, i0, ci0, 255); }
            }
            if (open < 0.999) {
                // the lip of the iris
                int lip = scale(lerp(pair, 0xFFFFFF, 0.6), lit);
                double l0 = Math.max(0, r - Math.min(0.08, r * 0.5));
                Vec3 cl = c.add(f.n().scale(f.side(cam) > 0 ? 0.001 : -0.001));
                Vec3 i0 = cl.add(f.u().scale(Math.cos(a0) * l0)).add(f.v().scale(Math.sin(a0) * l0));
                Vec3 i1 = cl.add(f.u().scale(Math.cos(a1) * l0)).add(f.v().scale(Math.sin(a1) * l0));
                Vec3 o0 = cl.add(f.u().scale(Math.cos(a0) * r)).add(f.v().scale(Math.sin(a0) * r));
                Vec3 o1 = cl.add(f.u().scale(Math.cos(a1) * r)).add(f.v().scale(Math.sin(a1) * r));
                vtx(b, o0, lip, 255); vtx(b, o1, lip, 255); vtx(b, i1, lip, 255);
                vtx(b, o0, lip, 255); vtx(b, i1, lip, 255); vtx(b, i0, lip, 255);
            }
        }
        if (picture) {
            RenderSystem.setShader(() -> viewShader);
            RenderSystem.setShaderTexture(0, VIEWS[k].getColorTextureId());
            viewShader.safeGetUniform("Iris").set((float) open);
            viewShader.safeGetUniform("Dim").set((float) dim);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
    }

    private static final int DISC_SEG = 64;
    private static final float[] DISC_COS = new float[DISC_SEG + 1], DISC_SIN = new float[DISC_SEG + 1];

    static {
        for (int i = 0; i <= DISC_SEG; i++) {
            DISC_COS[i] = (float) Math.cos(i * Math.PI * 2 / DISC_SEG);
            DISC_SIN[i] = (float) Math.sin(i * Math.PI * 2 / DISC_SEG);
        }
    }

    /**
     * The plain disc, one ring from a dark middle out to the rim's colour, and the lip of a turning iris: the colour of
     * each piece of rim is worked out once (it changes round the rim, not across it), the corners from a table.
     */
    private static void plainDisc(BufferBuilder b, PortalFrame f, Vec3 c, double r, Face face, int pair, boolean shut, double time, double lit,
                                  double open, Vec3 cam) {
        float cx = (float) c.x, cy = (float) c.y, cz = (float) c.z;
        float ux = (float) f.u().x, uy = (float) f.u().y, uz = (float) f.u().z, vx = (float) f.v().x, vy = (float) f.v().y, vz = (float) f.v().z;
        float rr = (float) r;
        int middle = shade(face, f, pair, shut, 0, 0, 0, time, lit);
        boolean lip = open < 0.999;
        int lipColour = scale(lerp(pair, 0xFFFFFF, 0.6), lit);
        float l0 = (float) Math.max(0, r - Math.min(0.08, r * 0.5));
        float lift = f.side(cam) > 0 ? 0.001f : -0.001f;
        float nx = (float) f.n().x * lift, ny = (float) f.n().y * lift, nz = (float) f.n().z * lift;
        for (int i = 0; i < DISC_SEG; i++) {
            int edge = shade(face, f, pair, shut, i, 0, 1, time, lit);
            float c0 = DISC_COS[i], s0 = DISC_SIN[i], c1 = DISC_COS[i + 1], s1 = DISC_SIN[i + 1];
            float o0x = cx + (ux * c0 + vx * s0) * rr, o0y = cy + (uy * c0 + vy * s0) * rr, o0z = cz + (uz * c0 + vz * s0) * rr;
            float o1x = cx + (ux * c1 + vx * s1) * rr, o1y = cy + (uy * c1 + vy * s1) * rr, o1z = cz + (uz * c1 + vz * s1) * rr;
            colour(b.addVertex(o0x, o0y, o0z), edge);
            colour(b.addVertex(o1x, o1y, o1z), edge);
            colour(b.addVertex(cx, cy, cz), middle);
            if (!lip) continue;
            // the lip of the iris
            float i0x = cx + nx + (ux * c0 + vx * s0) * l0, i0y = cy + ny + (uy * c0 + vy * s0) * l0, i0z = cz + nz + (uz * c0 + vz * s0) * l0;
            float i1x = cx + nx + (ux * c1 + vx * s1) * l0, i1y = cy + ny + (uy * c1 + vy * s1) * l0, i1z = cz + nz + (uz * c1 + vz * s1) * l0;
            colour(b.addVertex(o0x + nx, o0y + ny, o0z + nz), lipColour);
            colour(b.addVertex(o1x + nx, o1y + ny, o1z + nz), lipColour);
            colour(b.addVertex(i1x, i1y, i1z), lipColour);
            colour(b.addVertex(o0x + nx, o0y + ny, o0z + nz), lipColour);
            colour(b.addVertex(i1x, i1y, i1z), lipColour);
            colour(b.addVertex(i0x, i0y, i0z), lipColour);
        }
    }

    private static void colour(com.mojang.blaze3d.vertex.VertexConsumer v, int rgb) {
        v.setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 255);
    }

    /** The colour of a disc at angle {@code a} and {@code q} of the way out from its centre. */
    private static int shade(Face face, PortalFrame f, int pair, boolean shut, int i, double a, double q, double time, double lit) {
        int rim;
        switch (face) {
            case JOINED -> {
                double sw = Math.sin(time * 0.05 + i * 0.4) * 0.5 + 0.5;
                rim = lerp(lerp(DARK, pair, 0.35), pair, sw);
                if (shut) rim = lerp(DARK, rim, 0.45);
            }
            default -> {
                double sw = Math.sin(time * 0.025 + i * 0.4) * 0.5 + 0.5;
                rim = f.marked() ? lerp(0x18161F, lerp(0x18161F, pair, 0.6), sw) : lerp(0x18161F, 0x4A4858, sw);
            }
        }
        return scale(lerp(DARK, rim, q), lit);
    }

    private static double smooth(double e0, double e1, double x) {
        double t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static int scale(int rgb, double k) {
        return lerp(0, rgb, Math.max(0, Math.min(1, k)));
    }

    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer b, Vec3 p, int rgb, int a) {
        b.addVertex((float) p.x, (float) p.y, (float) p.z).setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a);
    }

    private static void vtx(BufferBuilder b, Vec3 p, int rgb, int a) {
        b.addVertex((float) p.x, (float) p.y, (float) p.z).setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a);
    }

    private static int lerp(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
