package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.surface.LivePreview;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderLivingEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Drawing on blocks with a pen, as it looks: in first person the hand reaches out so the nib sits on the crosshair where
 * the ink comes out, the pen leaning back along the stroke, lifting between strokes and dipping onto the surface as a
 * stroke starts; seen from outside the pen arm reaches for the point being drawn, the body bending down to the floor
 * when it is far below, and the pen's nib on the line as it grows. Every motion runs on springs, so it eases in, follows
 * through and settles. The whole body bend of the stances drawn on a held page ({@link DrawStances}) is applied here too.
 */
public final class PenMotion {
    private PenMotion() {}

    /** For the harness: a still camera looking on from outside, or null for the game's own. */
    public static Vec3 debugCamAt;
    public static float debugCamYaw, debugCamPitch;

    // ---- springs --------------------------------------------------------------------------------------------------

    /** A damped spring: {@code freq} in cycles a second, {@code zeta} below 1 overshoots and settles. */
    static final class Spring {
        float x, v;

        Spring(float x) { this.x = x; }

        float step(float target, float dt, float freq, float zeta) {
            float w = Mth.TWO_PI * freq;
            // a few small steps keep a stiff spring steady at a slow frame
            int n = Math.max(1, (int) Math.ceil(dt * w / 0.25f));
            float h = dt / n;
            for (int i = 0; i < n; i++) {
                v += (w * w * (target - x) - 2 * zeta * w * v) * h;
                x += v * h;
            }
            if (!Float.isFinite(x) || !Float.isFinite(v)) {
                x = target;
                v = 0;
            }
            return x;
        }
    }

    static final class VSpring {
        final Spring x = new Spring(0), y = new Spring(0), z = new Spring(0);
        boolean set;

        Vector3f step(Vector3f target, float dt, float freq, float zeta) {
            if (!set) {
                x.x = target.x; y.x = target.y; z.x = target.z;
                set = true;
            }
            return new Vector3f(x.step(target.x, dt, freq, zeta), y.step(target.y, dt, freq, zeta), z.step(target.z, dt, freq, zeta));
        }
    }

    // ---- per player state -----------------------------------------------------------------------------------------

    static final class Track {
        long last;
        float dt;
        /** The point being drawn (world), eased; the surface's normal there. */
        final VSpring nib = new VSpring();
        Vector3f nibNow = new Vector3f(), normal = new Vector3f(0, 1, 0), prevTarget;
        final VSpring vel = new VSpring();
        Vector3f velNow = new Vector3f();
        /** 1 drawing, 0 at rest; 1 the nib on the surface, 0 lifted (above 1 it presses in). */
        final Spring reach = new Spring(0), contact = new Spring(0);
        final Spring pitch = new Spring(0), drop = new Spring(0), forward = new Spring(0), roll = new Spring(0);
        final Spring headPitch = new Spring(0), headYaw = new Spring(0);
        boolean gazeStarted;
        boolean down, wasDown;
        /** A point on the surface last drawn on, and when: between strokes the hand stays up over it, lifted. */
        Vector3f planePt;
        long lastDrawn;
        int lastSize;
        long lastGrow;
        // what the model posing and the pen drawing use this frame
        HumanoidArm penArm = HumanoidArm.RIGHT;
        ItemStack pen = ItemStack.EMPTY;
        Vector3f raisedNib, penModelDirection;
        BlockDrawingArm.Pose drawingArm;
        StanceLegs.Leg rightLeg, leftLeg;
        float feetYaw = Float.NaN;
        float floorPose, floorOffset, penScale;
        Vec3 origin;
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    public static void init() {
        Events.on(EventPriority.HIGHEST, RenderHandEvent.class, PenMotion::onRenderHand);
        Events.on(EventPriority.LOW, RenderLivingEvent.Pre.class, PenMotion::onPre);
        Events.on(EventPriority.HIGH, RenderLivingEvent.Post.class, PenMotion::onPost);
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> { TRACKS.clear(); DrawStances.clear(); });
    }

    private static float dtOf(Track t) {
        long now = System.nanoTime();
        float dt = t.last == 0 ? 0.016f : Math.min(0.1f, (now - t.last) / 1e9f);
        t.last = now;
        return dt;
    }

    /** The pen the player is drawing on a block with, by the hand it is used in, or empty. */
    private static ItemStack drawingPen(LivingEntity e) {
        if (!e.isUsingItem()) return ItemStack.EMPTY;
        ItemStack s = e.getUseItem();
        return s.getItem() instanceof InkPenItem ? s : ItemStack.EMPTY;
    }

    /**
     * Where the player's pen is at, for this frame: the point being drawn, whether ink is going down, and the surface's
     * normal. The local player's comes from its own drawing; another's from its live stroke and where it looks.
     */
    private static boolean target(Player p, Track t, float pt, Vector3f out) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player) {
            SurfacePlane plane = ClientDrawing.plane();
            if (plane == null || ClientDrawing.erasingNow()) return false;
            var hover = ClientDrawing.hover();
            Vec3 n = plane.normal();
            t.normal.set((float) n.x, (float) n.y, (float) n.z);
            if (hover != null) {
                Vec3 w = plane.toWorld(hover, 0);
                out.set((float) w.x, (float) w.y, (float) w.z);
                t.down = true;
                return true;
            }
            Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt);
            Vec3 w = plane.intersect(eye, look);
            if (w == null || w.distanceTo(eye) > 6) w = eye.add(look.scale(4));
            out.set((float) w.x, (float) w.y, (float) w.z);
            t.down = false;
            return true;
        }
        LivePreview live = LiveStrokes.of(p.getId());
        Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt);
        Vec3 w = null;
        if (live != null) {
            Vec3 n = live.plane().normal();
            t.normal.set((float) n.x, (float) n.y, (float) n.z);
            w = live.plane().intersect(eye, look);
            long now = System.currentTimeMillis();
            if (live.size() != t.lastSize) {
                t.lastSize = live.size();
                t.lastGrow = now;
            }
            t.down = now - t.lastGrow < 250;
        } else t.down = false;
        if (w == null) {
            HitResult hit = p.pick(6, pt, false);
            if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
                var d = bh.getDirection();
                t.normal.set(d.getStepX(), d.getStepY(), d.getStepZ());
                w = hit.getLocation();
            } else w = eye.add(look.scale(3));
        }
        out.set((float) w.x, (float) w.y, (float) w.z);
        return true;
    }

    /** How long after a stroke the hand stays up for the next one. */
    private static final long BETWEEN_MS = 1500;

    private static ItemStack heldPen(Player p) {
        if (p.getMainHandItem().getItem() instanceof InkPenItem) return p.getMainHandItem();
        if (p.getOffhandItem().getItem() instanceof InkPenItem) return p.getOffhandItem();
        return null;
    }

    /** Steps a player's pen springs for this frame; null if it is not drawing and has settled. */
    private static Track update(Player p, float pt) {
        Track t = TRACKS.get(p.getId());
        ItemStack pen = drawingPen(p);
        if (t == null && pen.isEmpty()) return null;
        if (t == null) TRACKS.put(p.getId(), t = new Track());
        float dt = dtOf(t);
        t.dt = dt;
        Vector3f tgt = new Vector3f();
        boolean drawing = !pen.isEmpty() && target(p, t, pt, tgt);
        long nowMs = System.currentTimeMillis();
        if (drawing) {
            t.planePt = new Vector3f(tgt);
            t.lastDrawn = nowMs;
        } else if (t.planePt != null && nowMs - t.lastDrawn < BETWEEN_MS && heldPen(p) != null) {
            // between strokes, the use let go: the pen hovers over the surface where the look meets it
            Vec3 eye = p.getEyePosition(pt), look = p.getViewVector(pt);
            Vector3f n = t.normal;
            double den = look.x * n.x + look.y * n.y + look.z * n.z;
            double k = Math.abs(den) < 1e-4 ? -1 : ((t.planePt.x - eye.x) * n.x + (t.planePt.y - eye.y) * n.y + (t.planePt.z - eye.z) * n.z) / den;
            if (k > 0 && k < 6) tgt.set((float) (eye.x + look.x * k), (float) (eye.y + look.y * k), (float) (eye.z + look.z * k));
            else tgt.set(t.nibNow);
            drawing = true;
            t.down = false;
        }
        if (!pen.isEmpty()) {
            t.pen = pen;
            t.penArm = p.getUsedItemHand() == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
        }
        if (!drawing || pen.isEmpty()) t.down = false;
        t.reach.step(drawing ? 1 : 0, dt, drawing ? 2.4f : 1.6f, 0.6f);
        // contact: lands with a small dip past the surface and settles; lifts briskly
        if (t.down && !t.wasDown) t.contact.v -= 2.5f; // a wind-up: up a hair before coming down
        t.wasDown = t.down;
        t.contact.step(t.down ? 1 : 0, dt, t.down ? 4.5f : 6f, 0.42f);
        if (drawing) {
            if (t.prevTarget != null && dt > 0) {
                Vector3f v = new Vector3f(tgt).sub(t.prevTarget).div(dt);
                if (v.length() > 8) v.normalize(8);
                t.velNow = t.vel.step(v, dt, 3f, 1f);
            }
            t.prevTarget = new Vector3f(tgt);
            // on the surface the nib keeps to the line; lifted it trails a little behind the look
            float f = t.down ? 9f : 3.5f;
            t.nibNow = t.nib.step(tgt, dt, f, 0.55f);
            if (t.down) {
                // the ink is where the nib is: never let the eased point fall far behind it
                Vector3f lag = new Vector3f(t.nibNow).sub(tgt);
                if (lag.length() > 0.02f) t.nibNow = new Vector3f(tgt).add(lag.normalize(0.02f));
            }
        } else {
            t.velNow = t.vel.step(new Vector3f(), dt, 2f, 1f);
            t.prevTarget = null;
            t.nib.set = drawing;
        }
        if (t.reach.x < 0.004f && !drawing) {
            TRACKS.remove(p.getId());
            return null;
        }
        return t;
    }

    // ---- the body, seen from outside ------------------------------------------------------------------------------

    /** The height the body bends about (the hips), and the player model's arm length to the fist, in blocks. */
    static final float PIV = 0.70f, ARM = 9.5f / 16 * 0.9375f;

    static Matrix4f bodyMatrix(float yawRad, float pitch, float drop, float fwd) {
        return bodyMatrix(yawRad, pitch, drop, fwd, 0);
    }

    /** The body bent at the hips: lowered, moved forward, leaning forward and to the right (roll), about the hips. */
    static Matrix4f bodyMatrix(float yawRad, float pitch, float drop, float fwd, float roll) {
        float fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        return new Matrix4f().translate(fx * fwd, -drop, fz * fwd).translate(0, PIV, 0)
                .rotateY(-yawRad).rotateX(pitch).rotateZ(roll).rotateY(yawRad).translate(0, -PIV, 0);
    }

    /** Model space to the world round the feet for this frame's bend: {yaw, pitch, drop, forward, roll}. */
    static Matrix4f frameModel(float[] f) {
        return modelMatrix(f[0], bodyMatrix(f[0], f[1], f[2], f[3], f.length > 4 ? f[4] : 0));
    }

    /** Model space (pixels, as the parts are laid out) to the world round the entity's feet, as the renderer draws it. */
    static Matrix4f modelMatrix(float yawRad, Matrix4f body) {
        return new Matrix4f(body).rotateY(Mth.PI - yawRad).scale(-0.9375f / 16, -0.9375f / 16, 0.9375f / 16).translate(0, -1.501f * 16, 0);
    }

    /** Arm angles (x, z) that point a model part's length (its +y) along {@code d}, a direction in model space. */
    static float[] aim(Vector3f d) {
        d = new Vector3f(d).normalize();
        return new float[]{(float) Math.asin(Mth.clamp(d.z, -1, 1)), (float) Mth.atan2(-d.x, d.y)};
    }

    /** The shoulder of that arm in the world, by the model's own pivots, for a body bent so. */
    static Vector3f shoulder(Matrix4f model, HumanoidArm arm) {
        return model.transformPosition(new Vector3f(arm == HumanoidArm.RIGHT ? -5 : 5, 2, 0));
    }

    /**
     * Where the fist goes for a nib at {@code nib} with the pen leaning back along {@code u}: on the arm's reach round
     * the shoulder, as near the nib as the pen allows. Out of reach, the arm points at the nib.
     */
    static Vector3f handFor(Vector3f shoulder, Vector3f nib, Vector3f u, float grip) {
        Vector3f w = new Vector3f(nib).sub(shoulder);
        float b = u.dot(w), c = w.lengthSquared() - ARM * ARM;
        float disc = b * b - c;
        if (disc >= 0) {
            float r = (float) Math.sqrt(disc);
            float s0 = -b - r, s1 = -b + r;
            float s = s0 >= grip * 0.6f ? s0 : s1;
            if (s >= grip * 0.6f && s <= grip * 2.6f) return new Vector3f(nib).add(new Vector3f(u).mul(s));
        }
        Vector3f want = new Vector3f(nib).add(new Vector3f(u).mul(grip)).sub(shoulder);
        return new Vector3f(shoulder).add(want.normalize(ARM));
    }

    private record ReachBend(float pitch, float drop, float forward, float roll) {
        static final ReachBend REST = new ReachBend(0, 0, 0, 0);
    }

    /** Choose a stable stance for the surface; the arm supplies most of the motion within it. */
    private static ReachBend bendFor(float yaw, Vector3f origin, Track t, float time) {
        float fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        Vector3f delta = new Vector3f(t.nibNow).sub(origin);
        float forward = Mth.clamp(delta.x * fx + delta.z * fz, 0, 1.5f);
        float lateral = delta.x * fz - delta.z * fx;
        float floor = t.floorPose;
        float low = Mth.clampedLerp(0, 1, (1.32f - delta.y) / 0.59f);
        float distance = Mth.clamp((forward - 0.70f) / 0.65f, 0, 1);
        float breathing = Mth.sin(time * 0.19f) * 0.009f;
        float pitch = Mth.lerp(floor, 0.09f + distance * 0.15f + low * 0.035f, 0.86f + distance * 0.30f);
        float drop = Mth.lerp(floor, 0.018f + low * 0.12f, 0.43f + distance * 0.08f);
        float push = Mth.lerp(floor, 0.035f + distance * 0.095f, 0.16f + distance * 0.12f);
        float roll = Mth.clamp(-lateral * 0.17f, -0.10f, 0.10f);
        return new ReachBend(pitch + breathing, drop + breathing * 0.3f, push, roll);
    }

    /** Aim for a fixed point on the pen's shaft. Arm and pen meet even if the nib falls short of a distant target. */
    static Vector3f reachHand(Vector3f shoulder, Vector3f nib, Vector3f penBack, Vector3f armSide) {
        Vector3f axis = new Vector3f(nib).sub(shoulder);
        float distance = axis.length();
        if (distance < 1e-4f) return new Vector3f(shoulder).add(new Vector3f(armSide).mul(ARM));
        axis.div(distance);
        float along = Mth.clamp((ARM * ARM + distance * distance - WORLD_GRIP * WORLD_GRIP) / (2 * distance), 0, ARM);
        float sideways = Mth.sqrt(Math.max(0, ARM * ARM - along * along));
        Vector3f bend = new Vector3f(penBack).sub(new Vector3f(axis).mul(penBack.dot(axis)));
        if (bend.lengthSquared() < 1e-5f) bend.set(armSide).sub(new Vector3f(axis).mul(armSide.dot(axis)));
        if (bend.lengthSquared() < 1e-5f) return new Vector3f(shoulder).add(axis.mul(ARM));
        return new Vector3f(shoulder).add(axis.mul(along)).add(bend.normalize(sideways));
    }

    /** The pen trails the stroke while leaning out of the surface towards the hand. */
    private static Vector3f lean(Vector3f normal, Vector3f toBody, Vector3f side, Vector3f vel) {
        Vector3f v = new Vector3f(vel);
        if (v.lengthSquared() > 1) v.normalize();
        return new Vector3f(normal).mul(0.65f).add(new Vector3f(toBody).mul(0.55f))
                .add(new Vector3f(side).mul(0.30f)).sub(v.mul(0.37f)).normalize();
    }

    private static final float PEN_3P = 1.5f;
    private static final float WORLD_GRIP = BookPoses.PEN_GRIP * PEN_3P;
    private static final float DRAWING_REACH = BlockDrawingArm.REACH * StanceLegs.PX;

    /** Sets up this frame's pen arm for a player drawing on a block, and bends the body, before it is drawn. */
    private static void onPre(RenderLivingEvent.Pre e) {
        if (!(e.getEntity() instanceof Player p)) return;
        float pt = e.getPartialTick();
        Track t = update(p, pt);
        DrawStances.Body st = DrawStances.update(p, pt);
        if (t == null && st == null) return;
        float yawDeg = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        // in a stance the body keeps the way it faced when it sat down, whatever the body's own turning does meanwhile
        Float locked = st != null ? DrawStances.yaw(p) : null;
        float turn = locked != null ? Mth.wrapDegrees(yawDeg - locked) : 0;
        if (locked != null) yawDeg = locked;
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 o = p.getPosition(pt);
        float pitch = 0, drop = 0, fwd = 0, roll = 0;
        if (st != null) {
            pitch += st.pitch();
            drop += st.drop();
            fwd += st.fwd();
            roll = st.roll();
        }
        if (t != null) {
            Vec3 renderOrigin = e.getRenderer() instanceof PlayerRenderer renderer && p instanceof AbstractClientPlayer client
                    ? o.add(renderer.getRenderOffset(client, pt)) : o;
            Vector3f origin = new Vector3f((float) renderOrigin.x, (float) renderOrigin.y, (float) renderOrigin.z);
            t.floorPose = Mth.clamp(t.normal.y, 0, 1);
            if (t.prevTarget != null && Float.isNaN(t.feetYaw)) t.feetYaw = yaw;
            ReachBend bend = t.prevTarget == null ? ReachBend.REST : bendFor(yaw, origin, t, p.tickCount + pt);
            float r = Mth.clamp(t.reach.x, 0, 1);
            pitch += t.pitch.step(bend.pitch, t.dt, 1.55f, 0.92f) * r;
            drop += t.drop.step(bend.drop, t.dt, 1.65f, 0.94f) * r;
            fwd += t.forward.step(bend.forward, t.dt, 1.65f, 0.94f) * r;
            roll += t.roll.step(bend.roll, t.dt, 1.9f, 0.88f) * r;
            t.floorOffset = (float) (o.y - renderOrigin.y);
            t.origin = renderOrigin;
            float lift = 1 - Mth.clamp(t.contact.x, 0, 1);
            t.raisedNib = new Vector3f(t.nibNow).add(new Vector3f(t.normal).mul(lift * 0.13f + 0.007f));
            t.penModelDirection = null;
            t.drawingArm = null;
            t.leftLeg = t.rightLeg = null;
        }
        // Upright poses still need a frame: the arm and pen use it even when the torso transform is the identity.
        FRAME.put(p.getId(), new float[]{yaw, pitch, drop, fwd, roll});
        if (st == null && Math.abs(pitch) + Math.abs(drop) + Math.abs(fwd) + Math.abs(roll) < 1e-4f) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.mulPose(bodyMatrix(yaw, pitch, drop, fwd, roll).rotateY(turn * Mth.DEG_TO_RAD));
        PUSHED.add(p.getId());
    }

    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();
    /** This frame's body bend per player, for the model's own posing: {yaw, pitch, drop, forward, roll}. */
    private static final Map<Integer, float[]> FRAME = new HashMap<>();

    /** This frame's whole-body bend of a player drawing, {yaw, pitch, drop, forward, roll}, or null: for what hangs off it. */
    public static float[] bend(LivingEntity e) {
        return FRAME.get(e.getId());
    }

    static float[] frameOf(LivingEntity e) {
        return FRAME.get(e.getId());
    }

    private static void onPost(RenderLivingEvent.Post e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
        float[] frame = FRAME.remove(e.getEntity().getId());
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getRenderer().getModel() instanceof PlayerModel<?> pm) {
            if (p instanceof AbstractClientPlayer client) drawSkin(client, pm, frame, e.getPoseStack(),
                    e.getMultiBufferSource(), e.getPackedLight());
            DrawStances.render(p, pm, frame, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick());
        }
    }

    public static boolean hidesItem(LivingEntity e, HumanoidArm arm) {
        return DrawStances.hidesItem(e, arm);
    }

    private static Quaternionf armRotation(ModelPart arm) {
        return new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot);
    }

    /** The held pen is placed at the same grip the forearm was solved to reach. */
    public static boolean renderHeldPen(LivingEntity e, ItemStack stack, HumanoidArm side, PoseStack ps,
                                        MultiBufferSource buffers, int light) {
        Track t = TRACKS.get(e.getId());
        if (t == null || t.penArm != side || t.penModelDirection == null || !(stack.getItem() instanceof InkPenItem)) return false;
        Vector3f dir = t.penModelDirection;
        Vector3f grip = t.drawingArm.grip();
        float scale = t.penScale;
        float nibOffset = BookPoses.PEN_GRIP * scale;
        ps.pushPose();
        ps.translate(grip.x / 16 - dir.x * nibOffset, grip.y / 16 - dir.y * nibOffset, grip.z / 16 - dir.z * nibOffset);
        ps.scale(scale, scale, scale);
        BookPoses.renderPen(ps, buffers, light, e, stack, dir);
        ps.popPose();
        return true;
    }

    private static void drawSkin(AbstractClientPlayer player, PlayerModel<?> model, float[] frame, PoseStack ps,
                                 MultiBufferSource buffers, int light) {
        Track t = TRACKS.get(player.getId());
        if (frame == null || t == null || player.isInvisible() || player.isSpectator()
                || (t.drawingArm == null && t.rightLeg == null)) return;
        ps.pushPose();
        ps.mulPose(frameModel(frame).scale(16));
        var vertices = buffers.getBuffer(model.renderType(player.getSkin().texture()));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        if (t.drawingArm != null) {
            boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
            boolean right = t.penArm == HumanoidArm.RIGHT;
            BlockDrawingArm.render(ps, vertices, light, overlay, t.drawingArm, t.penArm, slim,
                    player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE));
        }
        if (t.rightLeg != null) StanceLegs.render(ps, vertices, light, overlay, t.rightLeg, t.leftLeg,
                player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG), player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
        ps.popPose();
    }

    /**
     * The model's pose for a player drawing on a block, laid over what the model did: the pen arm aimed at its fist's
     * place, the other arm balancing, the legs and head kept upright under a bent body. Called at the end of the
     * player model's setup.
     */
    public static void pose(LivingEntity e, PlayerModel<?> m, float age) {
        if (age == 0 || !(e instanceof AbstractClientPlayer player)) return;
        float[] f = FRAME.get(e.getId());
        DrawStances.pose(e, m, age, f);
        Track t = TRACKS.get(e.getId());
        if (t != null && t.raisedNib != null && f != null) {
            float r = Mth.clamp(t.reach.x, 0, 1);
            Matrix4f model = frameModel(f);
            Matrix4f inv = new Matrix4f(model).invert();
            Vector3f origin = new Vector3f((float) t.origin.x, (float) t.origin.y, (float) t.origin.z);
            ModelPart arm = t.penArm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
            ModelPart other = t.penArm == HumanoidArm.RIGHT ? m.leftArm : m.rightArm;
            float in = t.penArm == HumanoidArm.RIGHT ? 1 : -1;
            boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
            Quaternionf rest = armRotation(arm);
            Vector3f shoulderModel = rest.transform(new Vector3f(-in * (slim ? 0.5f : 1), 0, 0)).add(arm.x, arm.y, arm.z);
            Vector3f shoulder = model.transformPosition(new Vector3f(shoulderModel)).add(origin);
            Vector3f toBody = new Vector3f(shoulder).sub(t.raisedNib);
            toBody.sub(new Vector3f(t.normal).mul(toBody.dot(t.normal)));
            if (toBody.lengthSquared() < 1e-5f) toBody.set(0, 1, 0);
            Vector3f side = new Vector3f(-Mth.cos(f[0]) * in, 0, -Mth.sin(f[0]) * in);
            Vector3f back = lean(t.normal, toBody.normalize(), side, t.velNow);
            Vector3f hand = new Vector3f(t.raisedNib).add(new Vector3f(back).mul(WORLD_GRIP));
            if (hand.distanceSquared(shoulder) > DRAWING_REACH * DRAWING_REACH) hand = reachHand(shoulder, t.raisedNib, back, side);
            Vector3f handModel = inv.transformPosition(hand.sub(origin));
            Vector3f restGrip = rest.transform(new Vector3f(0, BlockDrawingArm.REACH, 0)).add(shoulderModel);
            restGrip.lerp(handModel, r);
            Vector3f elbowPole = new Vector3f(side).mul(Mth.lerp(t.floorPose, 0.48f, 1.0f));
            elbowPole.y -= Mth.lerp(t.floorPose, 1.0f, 0.20f);
            elbowPole.add(new Vector3f(t.normal).mul(0.20f));
            if (r > 0.006f && !player.isInvisible() && !player.isSpectator()) {
                t.drawingArm = BlockDrawingArm.solve(shoulderModel, restGrip, inv.transformDirection(elbowPole), rest);
                Vector3f direction = new Vector3f(t.drawingArm.grip())
                        .sub(inv.transformPosition(new Vector3f(t.raisedNib).sub(origin)));
                if (direction.lengthSquared() < 1e-5f) direction = inv.transformDirection(back);
                float gripTurn = Mth.clamp(r / 0.8f, 0, 1);
                gripTurn = gripTurn * gripTurn * (3 - 2 * gripTurn);
                Vector3f restDirection = rest.transform(new Vector3f(in * 0.02f, -0.17f, 0.985f)).normalize();
                direction.normalize();
                // Turn the quill from the carried grip as the arm comes up, then back as it settles.
                Quaternionf turn = new Quaternionf().rotationTo(restDirection, direction);
                t.penModelDirection = new Quaternionf().slerp(turn, gripTurn).transform(restDirection);
                t.penScale = Mth.lerp(gripTurn, 0.85f / BookPoses.PEN_SCALE, PEN_3P / 0.9375f);
                float[] upper = aim(new Vector3f(t.drawingArm.elbow()).sub(shoulderModel));
                arm.xRot = upper[0];
                arm.yRot = 0;
                arm.zRot = upper[1];
                arm.visible = false;
                (t.penArm == HumanoidArm.RIGHT ? m.rightSleeve : m.leftSleeve).visible = false;
            }
            if (!DrawStances.ownsLegs(e) && r > 0.006f && !Float.isNaN(t.feetYaw)
                    && player.onGround() && !player.isInvisible() && !player.isSpectator()) {
                t.rightLeg = drawingLeg(t, inv, StanceLegs.HIP_R, 1, r);
                t.leftLeg = drawingLeg(t, inv, StanceLegs.HIP_L, -1, r);
                StanceLegs.hide(m, t.rightLeg, t.leftLeg);
            }
            // the other arm: a steadying hand by the body, out to balance as the body bends
            float bend = f[1];
            float breathe = Mth.sin(age * 0.08f) * 0.03f;
            float ox = -0.25f - bend * 0.70f + breathe, oz = in * (0.18f + bend * 0.22f);
            if (!e.getItemInHand(t.penArm == e.getMainArm() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty()) {
                // something held in it (the palm quire): up and in, as if keeping it to hand
                ox = -0.53f - bend * 0.42f + breathe;
                oz = in * 0.1f;
            }
            other.xRot = Mth.lerp(r, other.xRot, ox);
            other.yRot = Mth.lerp(r, other.yRot, in * 0.1f);
            other.zRot = Mth.lerp(r, other.zRot, oz);
            // The eyes follow the stroke while the head and hat settle a little behind it.
            if (!t.gazeStarted) {
                t.headPitch.x = m.head.xRot;
                t.headYaw.x = m.head.yRot;
                t.gazeStarted = true;
            }
            float headPitch = Mth.lerp(t.floorPose, m.head.xRot + 0.05f, Math.min(m.head.xRot, 0.98f));
            float headYaw = m.head.yRot * Mth.lerp(t.floorPose, 0.90f, 0.72f);
            m.head.xRot = Mth.lerp(r, m.head.xRot, t.headPitch.step(headPitch, t.dt, 3.1f, 0.90f));
            m.head.yRot = Mth.lerp(r, m.head.yRot, t.headYaw.step(headYaw, t.dt, 2.8f, 0.89f));
        }
        if (f != null) m.head.xRot -= f[1];
        m.hat.copyFrom(m.head);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.jacket.copyFrom(m.body);
    }

    /** Feet take their place as the player lowers, then stay there as the weight shifts. */
    private static StanceLegs.Leg drawingLeg(Track t, Matrix4f inverse, Vector3f hip, float side, float reach) {
        float fx = -Mth.sin(t.feetYaw), fz = Mth.cos(t.feetYaw);
        float lead = t.penArm == HumanoidArm.RIGHT ? side : -side;
        float stride = (lead > 0 ? Mth.lerp(t.floorPose, 0.09f, 0.43f) : Mth.lerp(t.floorPose, -0.11f, -0.27f)) * reach;
        float width = side * (0.111f + Mth.lerp(t.floorPose, 0.025f, 0.13f) * reach);
        Vector3f foot = new Vector3f(fx * stride - fz * width, t.floorOffset + 0.024f * reach, fz * stride + fx * width);
        Vector3f knee = new Vector3f(fx - fz * side * 0.24f, 0, fz + fx * side * 0.24f);
        return StanceLegs.solve(hip, inverse.transformPosition(foot), inverse.transformDirection(knee));
    }

    // ---- first person ---------------------------------------------------------------------------------------------

    private static final Vector3f SHOULDER_R = new Vector3f(0.62f, -0.72f, -0.18f);
    private static final float BONE = 0.75f * 0.72f;
    private static final VSpring FP_NIB = new VSpring();
    private static final Spring FP_ROLL = new Spring(0);

    /**
     * The drawing hand in first person: the nib on the crosshair (where the line grows), the hand on two bones from a
     * shoulder below the view, the pen leaning along the stroke; lifted between strokes, eased back to rest after.
     */
    private static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible()) return;
        Track t;
        if (e.getHand() == InteractionHand.MAIN_HAND) {
            t = update(p, e.getPartialTick());
            FP_TRACK = t;
        } else t = FP_TRACK;
        if (t == null || t.pen.isEmpty()) return;
        HumanoidArm penArm = t.penArm;
        boolean thisArm = (e.getHand() == InteractionHand.MAIN_HAND) == (penArm == p.getMainArm());
        PoseStack ps = e.getPoseStack();
        float r = Mth.clamp(t.reach.x, 0, 1.15f);
        if (!thisArm) {
            offHand(e, t, r);
            return;
        }
        if (r < 0.02f) return;
        e.setCanceled(true);
        float pt = e.getPartialTick();
        float sx = penArm == HumanoidArm.RIGHT ? 1 : -1;
        ps.pushPose();
        // undo the hands' own lag behind the view: the nib keeps to the crosshair exactly
        float xb = Mth.lerp(pt, p.xBobO, p.xBob), yb = Mth.lerp(pt, p.yBobO, p.yBob);
        ps.mulPose(Axis.YP.rotationDegrees(-(p.getViewYRot(pt) - yb) * 0.1f));
        ps.mulPose(Axis.XP.rotationDegrees(-(p.getViewXRot(pt) - xb) * 0.1f));

        var cam = mc.gameRenderer.getMainCamera();
        org.joml.Quaternionf toView = new org.joml.Quaternionf(cam.rotation()).conjugate();
        Vector3f nCam = toView.transform(new Vector3f(t.normal));
        Vector3f velCam = toView.transform(new Vector3f(t.velNow));
        Vec3 eye = p.getEyePosition(pt);
        float dist = (float) new Vec3(t.nibNow.x, t.nibNow.y, t.nibNow.z).distanceTo(eye);
        float depth = Mth.clamp(0.58f + 0.07f * dist, 0.62f, 0.86f);
        float lift = 1 - Mth.clamp(t.contact.x, 0, 1);
        float press = Math.max(0, t.contact.x - 1);
        // at rest the nib sits low at the side; drawing, on the crosshair, lifted off the surface between strokes
        Vector3f rest = new Vector3f(sx * 0.42f, -0.46f, -0.72f);
        Vector3f on = new Vector3f(0, 0, -depth)
                .add(new Vector3f(nCam).mul(lift * 0.07f))
                .add(sx * 0.01f * lift, 0.012f * lift, 0);
        // lifted, the nib lags the turning view a little and catches up (the stroke itself never lags)
        on.add(-ClientDrawing.swayX * 0.03f * lift, ClientDrawing.swayY * 0.03f * lift, 0);
        Vector3f nibT = new Vector3f(rest).lerp(on, Mth.clamp(r, 0, 1));
        Vector3f nib = FP_NIB.step(nibT, t.dt, t.down ? 30f : 5f, 0.55f);
        if (t.down && r > 0.95f) nib = new Vector3f(on).lerp(nib, 0.15f);

        Vector3f toEye = new Vector3f(nib).negate().normalize();
        Vector3f side = new Vector3f(sx, 0, 0);
        Vector3f v = new Vector3f(velCam.x, velCam.y, 0);
        if (v.length() > 1) v.normalize();
        // the view's turning is the stroke's way across the screen
        v.add(ClientDrawing.swayX * 0.8f, -ClientDrawing.swayY * 0.8f, 0);
        Vector3f u;
        u = new Vector3f(nCam).mul(0.35f).add(new Vector3f(toEye).mul(0.55f)).add(side.mul(0.5f)).add(0, 0.35f, 0).sub(new Vector3f(v).mul(0.45f));
        u.normalize();
        Vector3f restDir = new Vector3f(sx * 0.15f, 1, 0.35f).normalize();
        Vector3f dir = new Vector3f(restDir).lerp(u, Mth.clamp(r, 0, 1)).normalize();
        float scale = 1.25f;
        Vector3f grip = new Vector3f(nib).add(new Vector3f(dir).mul(BookPoses.PEN_GRIP * scale * 1.2f));
        // a stroke's first touch shows in the hand: it sinks a hair and comes back
        grip.add(0, -press * 0.05f, -press * 0.02f);
        Vector3f hand = new Vector3f(grip).add(sx * 0.03f, -0.035f, -0.01f);
        // the wrist rolls a little with the stroke's way across
        float roll = FP_ROLL.step(Mth.clamp(v.x, -1, 1) * 14, t.dt, 2.5f, 0.5f);
        ps.pushPose();
        ps.translate(nib.x, nib.y, nib.z);
        ps.scale(scale, scale, scale);
        BookPoses.renderPen(ps, e.getMultiBufferSource(), e.getPackedLight(), p, t.pen, dir);
        ps.popPose();
        // the pen first, so that it shows through the hand; the hand clears as the pen comes to the surface
        if (e.getMultiBufferSource() instanceof MultiBufferSource.BufferSource now) now.endBatch();
        MultiBufferSource buffers = HandFade.over(e.getMultiBufferSource(), p, ps.last().pose().transformPosition(new Vector3f(hand)),
                Mth.clamp(r, 0, 1), com.fimkov.witchsatelier.config.ClientConfig.handOpacity());
        twoBone(ps, buffers, e.getPackedLight(), p, penArm, hand, roll);
        ps.popPose();
    }

    private static Track FP_TRACK;
    private static final Spring FP_OFF = new Spring(0);

    /** The other hand while drawing: a held thing brought in and steadied. */
    private static void offHand(RenderHandEvent e, Track t, float r) {
        float k = FP_OFF.step(r > 0.05f ? 1 : 0, t.dt, 1.8f, 0.7f);
        if (k < 0.01f) return;
        PoseStack ps = e.getPoseStack();
        float sx = t.penArm == HumanoidArm.RIGHT ? -1 : 1;
        float breathe = Mth.sin((Minecraft.getInstance().player.tickCount + e.getPartialTick()) * 0.08f) * 0.006f;
        // no push: the hands' stack is popped by the game once both are drawn, and this hand is the last
        ps.translate(-sx * 0.12f * k, (0.06f + breathe) * k, -0.04f * k);
        ps.mulPose(Axis.ZP.rotationDegrees(-sx * 10 * k));
        ps.mulPose(Axis.XP.rotationDegrees(-8 * k));
    }

    /** The arm in two bones (see {@link DrawArms}): the forearm to the hand from an elbow bent down and out. */
    private static void twoBone(PoseStack base, MultiBufferSource buf, int light, LocalPlayer p, HumanoidArm side, Vector3f hand, float roll) {
        Vector3f s = new Vector3f(SHOULDER_R);
        if (side == HumanoidArm.LEFT) s.x = -s.x;
        Vector3f d = new Vector3f(hand).sub(s);
        float dist = d.length();
        d.normalize();
        Vector3f elbow;
        if (dist >= 2 * BONE * 0.98f) {
            elbow = new Vector3f(hand).sub(new Vector3f(d).mul(BONE));
        } else {
            float along = dist / 2, out = (float) Math.sqrt(Math.max(0, BONE * BONE - along * along));
            Vector3f pole = new Vector3f(Math.signum(s.x) * 0.6f, -1, 0.2f);
            pole.sub(new Vector3f(d).mul(pole.dot(d))).normalize();
            elbow = new Vector3f(s).add(new Vector3f(d).mul(along)).add(pole.mul(out));
        }
        float reachLen = new Vector3f(s).distance(elbow) + 0.04f;
        upperArm(base, buf, light, p, side, s, elbow, reachLen / BONE);
        BookHands.arm(base, buf, light, p, side, hand, elbow, roll);
    }

    private static void upperArm(PoseStack ps, MultiBufferSource buf, int light, LocalPlayer p, HumanoidArm side, Vector3f end, Vector3f from, float stretch) {
        Vector3f d = new Vector3f(end).sub(from).normalize();
        Vector3f toEye = new Vector3f(end).negate().normalize();
        Vector3f z = new Vector3f(toEye).sub(new Vector3f(d).mul(toEye.dot(d)));
        if (z.lengthSquared() < 1e-6f) z.set(0, 0, 1);
        z.normalize();
        Vector3f x = new Vector3f(d).cross(z).normalize();
        boolean slim = p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        boolean right = side == HumanoidArm.RIGHT;
        float cx = (right ? -1 : 1) * (slim ? 5.5f : 6f) / 16f;
        ps.pushPose();
        ps.translate(end.x, end.y, end.z);
        ps.mulPose(new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, d, z)));
        ps.scale(0.72f * 0.98f, 0.72f * stretch, 0.72f * 0.98f);
        ps.translate(-cx, -0.72f, 0);
        var pr = (net.minecraft.client.renderer.entity.player.PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher()
                .<AbstractClientPlayer>getRenderer(p);
        if (right) pr.renderRightHand(ps, buf, light, p);
        else pr.renderLeftHand(ps, buf, light, p);
        ps.popPose();
    }
}
