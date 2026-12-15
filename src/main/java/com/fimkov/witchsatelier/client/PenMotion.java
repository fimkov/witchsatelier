package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.surface.LivePreview;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;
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

    /**
     * The look being tried (mock round): 1 a steady pen hand, 2 a lively one with more wind-up and follow-through and the
     * off hand joining in, 3 the pen held upright like a brush, arm well out.
     */
    public static int look = 1;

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
        final Spring pitch = new Spring(0), drop = new Spring(0);
        boolean down, wasDown;
        /** A point on the surface last drawn on, and when: between strokes the hand stays up over it, lifted. */
        Vector3f planePt;
        long lastDrawn;
        int lastSize;
        long lastGrow;
        // what the model posing and the pen drawing use this frame
        HumanoidArm penArm = HumanoidArm.RIGHT;
        ItemStack pen = ItemStack.EMPTY;
        Vector3f shoulder, hand, nibShown, penDir;
        float yaw;
        Vec3 origin;
        float bodyPitch, bodyDrop;
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    public static void init(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, PenMotion::onRenderHand);
        game.addListener(EventPriority.LOW, PenMotion::onPre);
        game.addListener(EventPriority.HIGH, PenMotion::onPost);
        game.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> { TRACKS.clear(); DrawStances.clear(); });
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
        boolean lively = look == 2;
        t.reach.step(drawing ? 1 : 0, dt, drawing ? 2.4f : 1.6f, lively ? 0.6f : 0.85f);
        // contact: lands with a small dip past the surface and settles; lifts briskly
        if (t.down && !t.wasDown && lively) t.contact.v -= 2.5f; // a wind-up: up a hair before coming down
        t.wasDown = t.down;
        t.contact.step(t.down ? 1 : 0, dt, t.down ? 4.5f : 6f, lively ? 0.42f : 0.65f);
        if (drawing) {
            if (t.prevTarget != null && dt > 0) {
                Vector3f v = new Vector3f(tgt).sub(t.prevTarget).div(dt);
                if (v.length() > 8) v.normalize(8);
                t.velNow = t.vel.step(v, dt, 3f, 1f);
            }
            t.prevTarget = new Vector3f(tgt);
            // on the surface the nib keeps to the line; lifted it trails a little behind the look
            float f = t.down ? (lively ? 9f : 14f) : (lively ? 3.5f : 5f);
            t.nibNow = t.nib.step(tgt, dt, f, lively ? 0.55f : 0.9f);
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
        float fx = -Mth.sin(yawRad), fz = Mth.cos(yawRad);
        return new Matrix4f().translate(fx * fwd, -drop, fz * fwd).translate(0, PIV, 0)
                .rotateY(-yawRad).rotateX(pitch).rotateY(yawRad).translate(0, -PIV, 0);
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

    /** The bend the floor asks for: the least of a few that brings the shoulder near enough to the nib. */
    private static float[] bendFor(float yawRad, Vector3f origin, Vector3f nib, Vector3f normal, HumanoidArm arm) {
        // only a floor low down asks for a bend: a wall or a ceiling is reached with the arm, never by leaning into it
        if (nib.y > origin.y + 0.85f || normal.y < 0.5f) return new float[]{0, 0};
        int steps = 6;
        float maxPitch = look == 3 ? 0.85f : 0.7f, maxDrop = look == 3 ? 0.5f : 0.4f;
        for (int i = 0; i <= steps; i++) {
            float k = i / (float) steps;
            float pitch = maxPitch * k, drop = maxDrop * k;
            Vector3f s = shoulder(modelMatrix(yawRad, bodyMatrix(yawRad, pitch, drop, 0)), arm).add(origin);
            if (s.distance(nib) <= ARM + 0.3f) return new float[]{pitch, drop};
        }
        // too far to reach: lean a little towards it, the more the lower it is
        Vector3f s = shoulder(modelMatrix(yawRad, bodyMatrix(yawRad, 0, 0, 0)), arm).add(origin);
        float below = Mth.clamp((s.y - nib.y - 0.6f) / 1.5f, 0, 1);
        return new float[]{maxPitch * 0.6f * below, maxDrop * 0.5f * below};
    }

    /** The pen's lean from the nib back to the fist, by the look: trailing the stroke, or upright like a brush. */
    private static Vector3f lean(Vector3f normal, Vector3f toBody, Vector3f side, Vector3f vel, float lift) {
        Vector3f u;
        Vector3f v = new Vector3f(vel);
        if (v.length() > 1) v.normalize();
        switch (look) {
            case 3 -> u = new Vector3f(normal).mul(1f).add(new Vector3f(toBody).mul(0.18f)).sub(new Vector3f(v).mul(0.12f));
            case 2 -> u = new Vector3f(normal).mul(0.6f).add(new Vector3f(toBody).mul(0.6f)).add(new Vector3f(side).mul(0.25f)).sub(new Vector3f(v).mul(0.45f));
            default -> u = new Vector3f(normal).mul(0.55f).add(new Vector3f(toBody).mul(0.65f)).add(new Vector3f(side).mul(0.2f)).sub(new Vector3f(v).mul(0.22f));
        }
        return u.normalize();
    }

    private static final float PEN_3P = 1.5f;

    /** Sets up this frame's pen arm for a player drawing on a block, and bends the body, before it is drawn. */
    private static void onPre(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof Player p)) return;
        float pt = e.getPartialTick();
        Track t = update(p, pt);
        DrawStances.Body st = DrawStances.update(p, pt);
        if (t == null && st == null) return;
        float yawDeg = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        float yaw = yawDeg * Mth.DEG_TO_RAD;
        Vec3 o = p.getPosition(pt);
        Vector3f origin = new Vector3f((float) o.x, (float) o.y, (float) o.z);
        float pitch = 0, drop = 0, fwd = 0;
        if (st != null) {
            pitch += st.pitch();
            drop += st.drop();
            fwd += st.fwd();
        }
        if (t != null) {
            float r = Mth.clamp(t.reach.x, 0, 1.2f);
            float[] bend = r > 0.01f && t.prevTarget != null ? bendFor(yaw, origin, t.nibNow, t.normal, t.penArm) : new float[]{0, 0};
            t.pitch.step(bend[0], t.dt, look == 2 ? 1.6f : 1.9f, look == 2 ? 0.55f : 0.8f);
            t.drop.step(bend[1], t.dt, look == 2 ? 1.6f : 1.9f, look == 2 ? 0.55f : 0.8f);
            t.bodyPitch = t.pitch.x * Mth.clamp(r, 0, 1);
            t.bodyDrop = t.drop.x * Mth.clamp(r, 0, 1);
            pitch += t.bodyPitch;
            drop += t.bodyDrop;
            Matrix4f model = modelMatrix(yaw, bodyMatrix(yaw, pitch, drop, fwd));
            t.yaw = yaw;
            t.origin = o;
            Vector3f s = shoulder(model, t.penArm).add(origin);
            Vector3f nib = new Vector3f(t.nibNow);
            float lift = 1 - Mth.clamp(t.contact.x, 0, 1.3f);
            nib.add(new Vector3f(t.normal).mul(lift * (look == 2 ? 0.14f : 0.09f)));
            // a press past the surface shows in the fist, not the nib: it stays on the line
            Vector3f toBody = new Vector3f(s).sub(nib);
            toBody.sub(new Vector3f(t.normal).mul(toBody.dot(t.normal)));
            if (toBody.lengthSquared() < 1e-5f) toBody.set(0, 1, 0);
            toBody.normalize();
            Vector3f side = new Vector3f(-Mth.cos(yaw), 0, -Mth.sin(yaw)).mul(t.penArm == HumanoidArm.RIGHT ? 1 : -1);
            Vector3f u = lean(t.normal, toBody, side, t.velNow, lift);
            float grip = BookPoses.PEN_GRIP * PEN_3P;
            float press = Math.max(0, t.contact.x - 1) * 0.25f;
            Vector3f h = handFor(s, new Vector3f(nib).sub(new Vector3f(t.normal).mul(press)), u, grip);
            t.shoulder = s;
            t.hand = h;
            Vector3f fromNib = new Vector3f(h).sub(nib);
            float len = fromNib.length();
            // the fist slides along the shaft within the pen's length; beyond, the pen points at the line, short of it
            if (len > BookPoses.PEN_LEN * PEN_3P * 0.9f) {
                Vector3f toward = new Vector3f(nib).sub(h).normalize();
                t.nibShown = new Vector3f(h).add(toward.mul(grip * 1.4f));
                t.penDir = new Vector3f(h).sub(t.nibShown).normalize();
            } else {
                t.nibShown = nib;
                t.penDir = fromNib.normalize();
            }
        }
        if (st == null && Math.abs(pitch) < 1e-4f && drop < 1e-4f && Math.abs(fwd) < 1e-4f) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.mulPose(bodyMatrix(yaw, pitch, drop, fwd));
        PUSHED.add(p.getId());
        FRAME.put(p.getId(), new float[]{yaw, pitch, drop, fwd});
    }

    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();
    /** This frame's body bend per player, for the model's own posing: {yaw, pitch, drop, forward}. */
    private static final Map<Integer, float[]> FRAME = new HashMap<>();

    static float[] frameOf(LivingEntity e) {
        return FRAME.get(e.getId());
    }

    private static void onPost(RenderLivingEvent.Post<?, ?> e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
        FRAME.remove(e.getEntity().getId());
        if (!(e.getEntity() instanceof Player p)) return;
        DrawStances.renderPlaced(p, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick());
        Track t = TRACKS.get(p.getId());
        if (t == null || t.nibShown == null || t.reach.x < 0.3f || t.pen.isEmpty()) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(t.nibShown.x - t.origin.x, t.nibShown.y - t.origin.y, t.nibShown.z - t.origin.z);
        ps.scale(PEN_3P, PEN_3P, PEN_3P);
        BookPoses.renderPen(ps, e.getMultiBufferSource(), e.getPackedLight(), p, t.pen, t.penDir);
        ps.popPose();
    }

    /** Whether the item layer should leave that arm empty: the pen is drawn on its own, nib on the line. */
    public static boolean hidesItem(LivingEntity e, HumanoidArm arm) {
        if (DrawStances.hidesItem(e, arm)) return true;
        Track t = TRACKS.get(e.getId());
        return t != null && t.reach.x >= 0.3f && t.penArm == arm && t.hand != null;
    }

    /**
     * The model's pose for a player drawing on a block, laid over what the model did: the pen arm aimed at its fist's
     * place, the other arm balancing, the legs and head kept upright under a bent body. Called at the end of the
     * player model's setup.
     */
    public static void pose(LivingEntity e, PlayerModel<?> m, float age) {
        if (age == 0 || !(e instanceof Player)) return;
        float[] f = FRAME.get(e.getId());
        DrawStances.pose(e, m, age, f);
        Track t = TRACKS.get(e.getId());
        if (t != null && t.hand != null && f != null) {
            float r = Mth.clamp(t.reach.x, 0, 1);
            Matrix4f model = modelMatrix(f[0], bodyMatrix(f[0], f[1], f[2], f[3]));
            Matrix4f inv = new Matrix4f(model).invert();
            Vector3f origin = new Vector3f((float) t.origin.x, (float) t.origin.y, (float) t.origin.z);
            Vector3f dirW = new Vector3f(t.hand).sub(t.shoulder);
            Vector3f dirM = inv.transformDirection(dirW).normalize();
            float[] a = aim(dirM);
            var arm = t.penArm == HumanoidArm.RIGHT ? m.rightArm : m.leftArm;
            var other = t.penArm == HumanoidArm.RIGHT ? m.leftArm : m.rightArm;
            float in = t.penArm == HumanoidArm.RIGHT ? 1 : -1;
            arm.xRot = Mth.lerp(r, arm.xRot, a[0]);
            arm.yRot = Mth.lerp(r, arm.yRot, 0);
            arm.zRot = Mth.lerp(r, arm.zRot, a[1]);
            // the other arm: a steadying hand by the body, out to balance as the body bends
            float bend = f[1];
            float breathe = Mth.sin(age * 0.08f) * 0.03f;
            float ox, oz;
            switch (look) {
                case 2 -> { ox = -0.55f - bend * 0.9f + breathe; oz = in * (0.35f + bend * 0.5f); }
                case 3 -> { ox = -bend * 1.1f + 0.1f + breathe; oz = in * (0.12f + bend * 0.3f); }
                default -> { ox = -0.35f - bend * 0.8f + breathe; oz = in * (0.18f + bend * 0.25f); }
            }
            if (!e.getItemInHand(t.penArm == e.getMainArm() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).isEmpty() && look != 3) {
                // something held in it (the palm quire): up and in, as if keeping it to hand
                ox = -0.75f - bend * 0.6f + breathe;
                oz = in * 0.1f;
            }
            other.xRot = Mth.lerp(r, other.xRot, ox);
            other.yRot = Mth.lerp(r, other.yRot, in * 0.1f);
            other.zRot = Mth.lerp(r, other.zRot, oz);
            // the head bows to the nib a little more than the look, in the lively look
            if (look == 2) m.head.xRot += 0.12f * r;
        }
        if (f != null) {
            // legs and head stay as they were in the world under a bent body: the head looks where it looked, the legs
            // splay to reach the ground below lowered hips
            float pitch = f[1], drop = f[2];
            if (DrawStances.ownsLegs(e)) {
                m.head.xRot -= pitch;
            } else {
                m.head.xRot -= pitch;
                float len = 12 * 0.9375f / 16;
                float alpha = (float) Math.acos(Mth.clamp((len - drop) / len, -1, 1));
                m.rightLeg.xRot = -pitch - alpha * 0.9f;
                m.leftLeg.xRot = -pitch + alpha * 1.1f;
                if (e.getMainArm() == HumanoidArm.LEFT) {
                    float s = m.rightLeg.xRot;
                    m.rightLeg.xRot = m.leftLeg.xRot;
                    m.leftLeg.xRot = s;
                }
            }
        }
        m.hat.copyFrom(m.head);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
        m.jacket.copyFrom(m.body);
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
        boolean lively = look == 2;
        // at rest the nib sits low at the side; drawing, on the crosshair, lifted off the surface between strokes
        Vector3f rest = new Vector3f(sx * 0.42f, -0.46f, -0.72f);
        Vector3f on = new Vector3f(0, 0, -depth)
                .add(new Vector3f(nCam).mul(lift * (lively ? 0.07f : 0.045f)))
                .add(sx * 0.01f * lift, 0.012f * lift, 0);
        // lifted, the nib lags the turning view a little and catches up (the stroke itself never lags)
        on.add(-ClientDrawing.swayX * 0.03f * lift, ClientDrawing.swayY * 0.03f * lift, 0);
        Vector3f nibT = new Vector3f(rest).lerp(on, Mth.clamp(r, 0, 1));
        Vector3f nib = FP_NIB.step(nibT, t.dt, t.down ? 30f : (lively ? 5f : 7f), lively ? 0.55f : 0.85f);
        if (t.down && r > 0.95f) nib = new Vector3f(on).lerp(nib, 0.15f);

        Vector3f toEye = new Vector3f(nib).negate().normalize();
        Vector3f side = new Vector3f(sx, 0, 0);
        Vector3f v = new Vector3f(velCam.x, velCam.y, 0);
        if (v.length() > 1) v.normalize();
        // the view's turning is the stroke's way across the screen
        v.add(ClientDrawing.swayX * 0.8f, -ClientDrawing.swayY * 0.8f, 0);
        Vector3f u;
        switch (look) {
            case 3 -> u = new Vector3f(nCam).mul(0.9f).add(new Vector3f(toEye).mul(0.35f)).add(side.mul(0.25f)).add(0, 0.2f, 0).sub(new Vector3f(v).mul(0.12f));
            case 2 -> u = new Vector3f(nCam).mul(0.35f).add(new Vector3f(toEye).mul(0.55f)).add(side.mul(0.5f)).add(0, 0.35f, 0).sub(new Vector3f(v).mul(0.45f));
            default -> u = new Vector3f(nCam).mul(0.3f).add(new Vector3f(toEye).mul(0.6f)).add(side.mul(0.45f)).add(0, 0.35f, 0).sub(new Vector3f(v).mul(0.2f));
        }
        u.normalize();
        Vector3f restDir = new Vector3f(sx * 0.15f, 1, 0.35f).normalize();
        Vector3f dir = new Vector3f(restDir).lerp(u, Mth.clamp(r, 0, 1)).normalize();
        float scale = 1.25f;
        Vector3f grip = new Vector3f(nib).add(new Vector3f(dir).mul(BookPoses.PEN_GRIP * scale * 1.2f));
        // a stroke's first touch shows in the hand: it sinks a hair and comes back
        grip.add(0, -press * 0.05f, -press * 0.02f);
        Vector3f hand = new Vector3f(grip).add(sx * 0.03f, -0.035f, -0.01f);
        // the wrist rolls a little with the stroke's way across
        float roll = FP_ROLL.step(Mth.clamp(v.x, -1, 1) * (lively ? 14 : 7), t.dt, 2.5f, lively ? 0.5f : 0.8f);
        twoBone(ps, e.getMultiBufferSource(), e.getPackedLight(), p, penArm, hand, roll);
        ps.pushPose();
        ps.translate(nib.x, nib.y, nib.z);
        ps.scale(scale, scale, scale);
        BookPoses.renderPen(ps, e.getMultiBufferSource(), e.getPackedLight(), p, t.pen, dir);
        ps.popPose();
        ps.popPose();
    }

    private static Track FP_TRACK;
    private static final Spring FP_OFF = new Spring(0);

    /** The other hand while drawing: a held thing brought in and steadied (lively look), or tucked lower out of the way. */
    private static void offHand(RenderHandEvent e, Track t, float r) {
        float k = FP_OFF.step(r > 0.05f ? 1 : 0, t.dt, 1.8f, 0.7f);
        if (k < 0.01f) return;
        PoseStack ps = e.getPoseStack();
        float sx = t.penArm == HumanoidArm.RIGHT ? -1 : 1;
        float breathe = Mth.sin((Minecraft.getInstance().player.tickCount + e.getPartialTick()) * 0.08f) * 0.006f;
        // no push: the hands' stack is popped by the game once both are drawn, and this hand is the last
        switch (look) {
            case 2 -> {
                ps.translate(-sx * 0.12f * k, (0.06f + breathe) * k, -0.04f * k);
                ps.mulPose(Axis.ZP.rotationDegrees(-sx * 10 * k));
                ps.mulPose(Axis.XP.rotationDegrees(-8 * k));
            }
            case 3 -> ps.translate(0, (-0.12f + breathe) * k, 0.04f * k);
            default -> ps.translate(-sx * 0.04f * k, (-0.05f + breathe) * k, 0);
        }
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
