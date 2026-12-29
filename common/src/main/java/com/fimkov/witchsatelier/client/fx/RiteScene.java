package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.MovementInputUpdateEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.RenderLivingEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The rite of forgetting as a scene, after the anime's: the knights bind the witch with their pennants' ribbons and rise
 * with her into the air; the knight of the rite speaks, raises the seal of memory erasure between its fingers; she looks
 * up at it; it holds the seal out before her face, the seal's eye draws out, and fine threads of light run from it into
 * her eye. As she forgets, her sight goes out like an old television's ({@link TvOff}), and comes back when the knights
 * are gone.
 * <p>
 * Played from {@link Payloads.RiteScene} on every client near by. The taken witch sees it as a cutscene: her camera is
 * the scene's, her controls do nothing. Everyone else sees it from where they stand. The figures are the real ones, moved
 * and posed here every frame from the scene's clock (the witch herself, on her own client, only drawn where the scene
 * puts her); a pennant knight the scene needs and the server had none for is the client's own stand-in. The server holds
 * them all still and unharmed meanwhile ({@link com.fimkov.witchsatelier.entity.RiteSession}).
 * <p>
 * The scene is laid out in its own frame: the witch's feet at the origin, facing north, the knight of the rite before
 * her; the frame is turned and placed in the world where she was taken.
 */
public final class RiteScene {
    private RiteScene() {}

    /** For the film harness: the scene's clock in seconds, instead of the wall clock. */
    public static java.util.function.DoubleSupplier filmClock;

    /** Shots, in seconds of film: the rise, the knight's face, the seal shown, her face, the two of them, the seal at her mouth. */
    static final float S2 = 4.2f, S3 = 6.6f, S4 = 8.8f, S5 = 11.6f, S6 = 15.2f, S7 = 21.2f, END = 24.5f;

    /** The figures' parts in the scene; {@link #ids} holds the entity each is played by. */
    private static final int HER = 0, KNIGHT = 1, PENNANT_L = 2, PENNANT_R = 3;
    private static final int[] ids = new int[4];
    /** Stand-in pennant knights get ids from here down. */
    private static final int STAND_IN = -7_000_000;
    private static final float PX = 1 / 16f, KNIGHT_SCALE = 1.05f, HER_SCALE = 0.9375f;
    private static final float KNIGHT_ABOVE = 0.15f;
    /** The picture goes out (and the server runs the rite) at this second; the witch's controls come back at FREE. */
    public static final float ERASE = com.fimkov.witchsatelier.entity.RiteSession.ERASE_TICKS / 20f, FREE = com.fimkov.witchsatelier.entity.RiteSession.FREE_TICKS / 20f;
    /** After the scene the onlookers see her float back down over this long. */
    private static final float DESCENT = 2.0f;
    // the seal: an oval plate, a white ridged cap at its back; the round middle of its face draws out DEPTH towards her
    private static final double DEPTH = 0.075, RIM_LEN = 0.034, GAP = 0.1;
    // the plate's half width and half length, and its round middle: how far above the plate's centre, and how wide
    private static final double PLATE_A = 0.072, PLATE_B = 0.104, BULB_Y = 0.24 * PLATE_B * 0.86, BULB_R = 0.037;
    private static final int FACE_W = 256, FACE_H = 370;
    private static final float BIND_AT = 0.6f;

    private static final ResourceLocation FACE = tex("face"), RIM = tex("rim"), WHITE = tex("white");

    private static boolean listening, made, running;
    private static Vec3 origin = Vec3.ZERO;
    private static double reach = 1.08;
    /** The scene frame's turn from north (degrees), how high it rises, when it began, and whether this client is hers. */
    private static float turn, rise;
    private static long started;
    private static boolean mine;
    private static CameraType cameraBefore;
    private static boolean guiBefore;
    /** What the knight of the rite held, put back when the scene ends. */
    private static ItemStack keptMain = ItemStack.EMPTY, keptOff = ItemStack.EMPTY;

    private static final Map<Integer, Actor> ACTORS = new HashMap<>();
    private static final Set<Integer> TILTED = new HashSet<>();
    private static final Scene S = new Scene();

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "rite/" + name);
    }

    /** One figure: where it is, which way it faces, how its body leans, and its limbs, as the model takes them. */
    static final class Actor {
        final float scale;
        Vec3 pos = Vec3.ZERO;
        float yaw, tiltP, tiltR;
        boolean visible = true, air;
        /** Where its figure stood when the scene began. */
        Vec3 home;
        /** How hard the air pulls on it as it rises or settles, -1 to 1: for the cape. */
        float drag;
        final float[] head = new float[3], rArm = new float[3], lArm = new float[3], rLeg = new float[3], lLeg = new float[3];

        Actor(float scale) {
            this.scale = scale;
        }

        /** World to the body, with its lean (about the hips) and the turn, flip and scale the renderer gives it. */
        public Matrix4f model() {
            float y = yaw * Mth.DEG_TO_RAD;
            return new Matrix4f().translate((float) pos.x, (float) pos.y, (float) pos.z)
                    .translate(0, 0.9f, 0).rotateY(-y).rotateX(tiltP).rotateZ(tiltR).rotateY(y).translate(0, -0.9f, 0)
                    .rotateY((180 - yaw) * Mth.DEG_TO_RAD).scale(-1, -1, 1).scale(scale).translate(0, -1.501f, 0);
        }

        /** A point of a model part: its pivot and rotation, and the point in it, in model pixels. */
        public Vec3 at(float px, float py, float pz, float[] rot, float lx, float ly, float lz) {
            Matrix4f m = model().translate(px * PX, py * PX, pz * PX).rotate(new Quaternionf().rotationZYX(rot[2], rot[1], rot[0]));
            Vector3f v = m.transformPosition(new Vector3f(lx * PX, ly * PX, lz * PX));
            return new Vec3(v.x, v.y, v.z);
        }

        /** An arm (by its pivot) turned so that it points at {@code target}. */
        float[] aim(float px, float py, float pz, Vec3 target) {
            Matrix4f inv = model().translate(px * PX, py * PX, pz * PX).invert();
            Vector3f d = inv.transformPosition(new Vector3f((float) target.x, (float) target.y, (float) target.z)).normalize();
            float a = -(float) Math.acos(Mth.clamp(d.y, -1, 1));
            float sa = Mth.sin(a);
            if (Math.abs(sa) < 1e-4f) return new float[] {a, 0, 0};
            return new float[] {a, (float) Math.atan2(d.x / sa, d.z / sa), 0};
        }

        /** World to the body upright in the world (x across, y up, z the way it faces), lean included: for the ribbons' wrap. */
        Matrix4f upright() {
            float y = yaw * Mth.DEG_TO_RAD;
            return new Matrix4f().translate((float) pos.x, (float) pos.y, (float) pos.z)
                    .translate(0, 0.9f, 0).rotateY(-y).rotateX(tiltP).rotateZ(tiltR).rotateY(y).translate(0, -0.9f, 0).rotateY(-y);
        }
    }

    /** What the frame shows: the camera, what is hidden, where the seal is, where the threads leave her. */
    private static final class Scene {
        Vec3 cam = Vec3.ZERO;
        float yaw, pitch, roll, fov = 70;
        boolean ribbons = true;
        boolean seal;
        float extend;
        /** How lit the seal's glyph is: dark in the hand, lighting as it is held before her face, going out once she has forgotten. */
        float glow;
        Vec3 sealBack = Vec3.ZERO, sealAxis = new Vec3(0, 0, 1), mouth = Vec3.ZERO, nose = Vec3.ZERO, aim = Vec3.ZERO, eyeR = Vec3.ZERO, eyeL = Vec3.ZERO;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the scene's clock

    /** Plays the scene this payload describes, from now; one at a time, a new one ends the last. */
    public static void play(Payloads.RiteScene p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (running) finish();
        if (!listening) {
            listening = true;
            Events.on(RenderFrameEvent.Pre.class, RiteScene::onFrame);
            Events.on(RenderLevelStageEvent.class, RiteScene::onRenderLevel);
            Events.on(RenderLivingEvent.Pre.class, RiteScene::onLivingPre);
            Events.on(RenderLivingEvent.Post.class, RiteScene::onLivingPost);
            Events.on(ViewportEvent.ComputeFov.class, RiteScene::onFov);
            Events.on(ViewportEvent.ComputeCameraAngles.class, RiteScene::onAngles);
            Events.on(MovementInputUpdateEvent.class, RiteScene::onMoveInput);
            Events.on(InputEvent.InteractionKeyMappingTriggered.class, RiteScene::onInteract);
            Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> { if (running) finish(); });
        }
        origin = new Vec3(p.x(), p.y(), p.z());
        // the frame faces north with the knight before her; turned so the knight is on its own side of her
        turn = p.yaw() - 180;
        rise = p.rise();
        mine = p.victim() == mc.player.getId();
        focus = null;
        ACTORS.clear();
        SPRINGS.clear();
        ACTORS.put(HER, new Actor(HER_SCALE));
        ACTORS.put(KNIGHT, new Actor(KNIGHT_SCALE));
        ACTORS.put(PENNANT_L, new Actor(KNIGHT_SCALE));
        ACTORS.put(PENNANT_R, new Actor(KNIGHT_SCALE));
        ids[HER] = p.victim();
        ids[KNIGHT] = p.knight();
        ids[PENNANT_L] = p.pennantL() != 0 ? p.pennantL() : standIn(STAND_IN - 1);
        ids[PENNANT_R] = p.pennantR() != 0 ? p.pennantR() : standIn(STAND_IN - 2);
        // the knight of the rite holds nothing but the seal
        if (mc.level.getEntity(ids[KNIGHT]) instanceof LivingEntity k) {
            keptMain = k.getMainHandItem().copy();
            keptOff = k.getOffhandItem().copy();
            k.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            k.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        // a pennant knight holds its pennant out in the left hand
        for (int role : new int[] {PENNANT_L, PENNANT_R})
            if (mc.level.getEntity(ids[role]) instanceof LivingEntity k && !k.getOffhandItem().is(ModItems.CAPTURE_PENNANT.get()))
                k.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        for (int i : ids) if (mc.level.getEntity(i) != null) mc.level.getEntity(i).noCulling = true;

        // how far before her the knight stands, so that its arm held out puts the seal just before her face
        reach = 1.08;
        for (int i = 0; i < 40; i++) {
            springT = -1;
            pose(18f);
            Actor k = ACTORS.get(KNIGHT);
            double want = k.at(-5, 2, 0, k.rArm, 0, 0, 0).distanceTo(k.at(-5, 2, 0, k.rArm, -1, 10, 0)) + 0.01 + RIM_LEN + DEPTH + GAP;
            double have = k.at(-5, 2, 0, k.rArm, 0, 0, 0).distanceTo(S.aim);
            reach -= (have - want) * 0.8;
        }
        springT = -1;
        PoseOverride.hook = RiteScene::poseModel;
        started = System.nanoTime();
        filmStart = filmClock != null ? filmClock.getAsDouble() : 0;
        running = true;
        if (mine) {
            cameraBefore = mc.options.getCameraType();
            guiBefore = mc.options.hideGui;
            mc.options.hideGui = true;
            if (mc.screen != null) mc.setScreen(null);
        }
    }

    private static int standIn(int id) {
        Minecraft mc = Minecraft.getInstance();
        KnightMoralisEntity k = ModEntities.KNIGHT_MORALIS.get().create(mc.level);
        if (k == null) return 0;
        k.setId(id);
        k.setNoAi(true);
        k.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        k.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
        k.setPos(origin.x, origin.y, origin.z);
        mc.level.addEntity(k);
        return id;
    }

    private static double filmStart;

    /** Seconds into the scene. */
    public static float clock() {
        if (filmClock != null) return (float) (filmClock.getAsDouble() - filmStart);
        return (System.nanoTime() - started) / 1e9f;
    }

    /** Whether the scene is playing on this client. */
    public static boolean running() {
        return running;
    }

    /** Whether this client's camera and controls are the scene's now. */
    public static boolean directing() {
        return running && mine && clock() < ERASE + TvOff.OFF;
    }

    private static void finish() {
        Minecraft mc = Minecraft.getInstance();
        running = false;
        PoseOverride.hook = null;
        if (mc.level != null) {
            for (int role = 0; role < 4; role++) {
                Entity e = mc.level.getEntity(ids[role]);
                if (e == null) continue;
                e.noCulling = false;
                if (ids[role] <= STAND_IN) mc.level.removeEntity(ids[role], Entity.RemovalReason.DISCARDED);
            }
            if (mc.level.getEntity(ids[KNIGHT]) instanceof LivingEntity k && k.isAlive()) {
                k.setItemSlot(EquipmentSlot.MAINHAND, keptMain);
                k.setItemSlot(EquipmentSlot.OFFHAND, keptOff);
            }
        }
        keptMain = keptOff = ItemStack.EMPTY;
        ACTORS.clear();
        if (mine) {
            mc.options.hideGui = guiBefore;
            if (cameraBefore != null) mc.options.setCameraType(cameraBefore);
        }
        mine = false;
    }

    /** How hard the air pulls on a knight in the scene, -1 to 1, for its cape; 0 for any other. */
    public static float drag(Entity e) {
        if (!running) return 0;
        for (int role = 0; role < 4; role++) if (ids[role] == e.getId() && ACTORS.get(role) != null) return ACTORS.get(role).drag;
        return 0;
    }

    /** Whether this figure is played by the scene now (its pose and place are the scene's). */
    public static boolean acting(Entity e) {
        return running && roleOf(e.getId()) >= 0;
    }

    private static int roleOf(int id) {
        for (int role = 0; role < 4; role++) if (ids[role] == id) return role;
        return -1;
    }

    /** A point of the scene's frame in the world. */
    static Vec3 world(Vec3 v) {
        double a = turn * Mth.DEG_TO_RAD, c = Math.cos(a), sn = Math.sin(a);
        return origin.add(v.x * c - v.z * sn, v.y, v.z * c + v.x * sn);
    }

    /** A point of the world in the scene's frame. */
    static Vec3 local(Vec3 w) {
        Vec3 v = w.subtract(origin);
        double a = -turn * Mth.DEG_TO_RAD, c = Math.cos(a), sn = Math.sin(a);
        return new Vec3(v.x * c - v.z * sn, v.y, v.z * c + v.x * sn);
    }

    /** Where the scene ends for this client: hers when her picture is out; the others' once she is down again. */
    private static float end() {
        return mine ? ERASE + TvOff.OFF : FREE;
    }

    private static void onFrame(RenderFrameEvent.Pre e) {
        if (!running) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float t = clock();
        if (t >= end()) {
            finish();
            return;
        }
        pose(t);
        // the onlookers see her and the knights float back down after the rite
        if (t > ERASE + 0.9f) {
            float down = smoother(seg(t, ERASE + 0.9f, ERASE + 0.9f + DESCENT));
            for (Actor a : ACTORS.values()) a.pos = new Vec3(a.pos.x, Mth.lerp(down, a.pos.y, 0), a.pos.z);
        }
        if (mine) {
            camera(t);
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (t >= ERASE) TvOff.start(t - ERASE);
        } else {
            for (Actor a : ACTORS.values()) a.visible = true;
            S.ribbons = true;
        }
        // from where they stood into the scene's places, over its first second
        float into = smoother(seg(t, 0, 1.2f));
        for (int role = 0; role < 4; role++) {
            Entity en = mc.level.getEntity(ids[role]);
            Actor a = ACTORS.get(role);
            if (en == null || a == null) continue;
            if (into < 1) {
                Vec3 was = local(a.home == null ? (a.home = en.position()) : a.home);
                a.pos = was.lerp(a.pos, into);
            }
            en.noCulling = true;
            // her own body on her own client is only drawn where the scene puts her; moving it would move her
            if (en == mc.player) continue;
            place(en, world(a.pos), a.yaw + turn);
            if (en instanceof LivingEntity le) le.setOnGround(!a.air);
        }
        if (mc.player != null && ids[HER] == mc.player.getId()) {
            Actor her = ACTORS.get(HER);
            mc.player.yBodyRot = mc.player.yBodyRotO = her.yaw + turn;
            mc.player.yHeadRot = mc.player.yHeadRotO = her.yaw + turn;
        }
    }

    private static void place(Entity e, Vec3 at, float yaw) {
        e.setPos(at.x, at.y, at.z);
        e.xo = e.xOld = at.x;
        e.yo = e.yOld = at.y;
        e.zo = e.zOld = at.z;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setDeltaMovement(Vec3.ZERO);
        if (e instanceof LivingEntity le) {
            le.yBodyRot = le.yBodyRotO = yaw;
            le.yHeadRot = le.yHeadRotO = yaw;
            le.setXRot(0);
            le.xRotO = 0;
        }
    }

    private static void onFov(ViewportEvent.ComputeFov e) {
        if (directing()) e.setFOV(S.fov);
    }

    private static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!directing()) return;
        e.setYaw(S.yaw + turn);
        e.setPitch(S.pitch);
        e.setRoll(S.roll);
    }

    /** Where her camera is, while the scene has it: for the camera mixin. */
    public static Vec3 cameraAt() {
        return world(S.cam);
    }

    public static float cameraYaw() {
        return S.yaw + turn;
    }

    public static float cameraPitch() {
        return S.pitch;
    }

    /** Her controls do nothing while she is held in the scene. */
    private static void onMoveInput(MovementInputUpdateEvent e) {
        if (!running || !mine || clock() >= FREE) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    private static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running || !mine || clock() >= FREE) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    private static void poseModel(LivingEntity e, HumanoidModel<?> m) {
        int role = running ? roleOf(e.getId()) : -1;
        Actor a = role >= 0 ? ACTORS.get(role) : null;
        if (a == null) return;
        set(m.head, a.head);
        m.hat.copyFrom(m.head);
        set(m.rightArm, a.rArm);
        set(m.leftArm, a.lArm);
        set(m.rightLeg, a.rLeg);
        set(m.leftLeg, a.lLeg);
        m.body.xRot = m.body.yRot = m.body.zRot = 0;
    }

    private static void set(ModelPart p, float[] r) {
        p.xRot = r[0];
        p.yRot = r[1];
        p.zRot = r[2];
    }

    private static void onLivingPre(RenderLivingEvent.Pre e) {
        int role = running ? roleOf(e.getEntity().getId()) : -1;
        Actor a = role >= 0 ? ACTORS.get(role) : null;
        if (a == null) return;
        if (!a.visible) {
            e.setCanceled(true);
            return;
        }
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        // her own body on her own client: drawn where the scene puts her, not where she stands
        if (e.getEntity() == Minecraft.getInstance().player) {
            Vec3 drawn = e.getEntity().getPosition(e.getPartialTick());
            Vec3 d = world(a.pos).subtract(drawn);
            ps.translate(d.x, d.y, d.z);
        }
        float y = (a.yaw + turn) * Mth.DEG_TO_RAD;
        ps.translate(0, 0.9, 0);
        ps.mulPose(Axis.YP.rotation(-y));
        ps.mulPose(Axis.XP.rotation(a.tiltP));
        ps.mulPose(Axis.ZP.rotation(a.tiltR));
        ps.mulPose(Axis.YP.rotation(y));
        ps.translate(0, -0.9, 0);
        TILTED.add(e.getEntity().getId());
    }

    private static void onLivingPost(RenderLivingEvent.Post e) {
        if (TILTED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the figures

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float smoother(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    /** Eased with a little overshoot that settles, for a quick deliberate move. */
    private static float backOut(float x) {
        x = Mth.clamp(x, 0, 1);
        float c = 1.4f;
        float u = x - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    private static float seg(float t, float a, float b) {
        return Mth.clamp((t - a) / (b - a), 0, 1);
    }

    /** Smooth wandering noise of about unit size. */
    private static float wander(float t, float seed) {
        return (Mth.sin(t * 1.13f + seed) * 0.5f + Mth.sin(t * 2.31f + seed * 2.7f) * 0.3f + Mth.sin(t * 3.77f + seed * 5.1f) * 0.2f);
    }

    private static void lerp3(float[] out, float[] a, float[] b, float k) {
        for (int i = 0; i < 3; i++) out[i] = Mth.lerp(k, a[i], b[i]);
    }

    /** Every figure's place and pose at film time {@code t}, and the seal and her mouth with them. */
    private static void pose(float t) {
        stepSprings(t);
        Actor her = ACTORS.get(HER), k = ACTORS.get(KNIGHT), pl = ACTORS.get(PENNANT_L), pr = ACTORS.get(PENNANT_R);

        // the rise: the knight first, she pulled up after it by the ribbons, the pennant knights below
        float hK = rise * smoother(seg(t, 1.45f, 4.1f));
        float hHer = rise * smoother(seg(t, 1.6f, 4.4f));
        float hPen = Math.max(0, rise - 2) * smoother(seg(t, 1.5f, 4.2f));
        float airHer = ease(seg(hHer, 0.02f, 1.2f)), airK = ease(seg(hK, 0.02f, 1.2f)), airPen = ease(seg(hPen, 0.02f, 1.2f));
        // one slow float for the two of them, so the seal stays where it is held
        float bob = 0.035f * Mth.sin(t * Mth.TWO_PI / 3.1f);

        her.pos = Vec3.ZERO.add(0, hHer + bob * airHer, 0);
        her.yaw = 180;
        her.air = airHer > 0.5f;
        k.pos = Vec3.ZERO.add(0, hK + KNIGHT_ABOVE * airK + bob * airK, -reach);
        k.yaw = 0;
        k.air = airK > 0.5f;
        pl.pos = Vec3.ZERO.add(-1.4, hPen + 0.04f * Mth.sin(t * 0.9f + 1), 5.4);
        pr.pos = Vec3.ZERO.add(1.6, hPen - 0.4f + 0.04f * Mth.sin(t * 0.8f + 2), 6.8);
        for (Actor p : new Actor[] {pl, pr}) {
            Vec3 d = her.pos.subtract(p.pos);
            p.yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            p.air = airPen > 0.5f;
        }

        // she: bound arms, kicking while she is lifted, then hanging, looking up at the knight; at the end her head drops
        float struggle = smoother(seg(t, 0.7f, 1.4f)) * (1 - smoother(seg(t, 2.6f, 4.2f)));
        float sag = smoother(seg(t, 21.6f, 23.2f));
        her.tiltP = -0.07f * struggle - 0.025f * airHer + 0.07f * sag;
        her.tiltR = 0.03f * Mth.sin(t * 0.9f) * airHer;
        float lookUp = t < S6 ? -0.34f : Mth.lerp(ease(seg(t, S6, S6 + 0.6f)), -0.34f, -0.12f);
        float tremble = (t >= S4 && t < S5 ? 0.012f : 0.004f) * wander(t * 1.6f, 1);
        her.head[0] = Mth.lerp(sag, lookUp + tremble, 0.42f);
        her.head[1] = 0.05f * wander(t * 0.5f, 3) + 0.06f * struggle * wander(t * 1.4f, 13);
        her.head[2] = 0.14f * sag + 0.015f * wander(t * 0.45f, 5);
        float wiggle = 0.05f * struggle;
        her.rArm[0] = 0.03f + wiggle * Mth.sin(t * 3.1f);
        her.rArm[1] = 0;
        her.rArm[2] = 0.02f + wiggle * Mth.sin(t * 2.6f);
        her.lArm[0] = 0.03f - wiggle * Mth.sin(t * 3.1f + 0.7f);
        her.lArm[1] = 0;
        her.lArm[2] = -0.02f - wiggle * Mth.sin(t * 2.6f + 1.1f);
        float kick = 0.3f * struggle;
        her.rLeg[0] = airHer * (0.14f + 0.05f * Mth.sin(t * 1.1f)) + kick * Mth.sin(t * 3.4f) + 0.08f * sag;
        her.rLeg[1] = 0;
        her.rLeg[2] = airHer * 0.05f;
        her.lLeg[0] = airHer * (0.10f + 0.05f * Mth.sin(t * 1.1f + 1.3f)) - kick * Mth.sin(t * 3.4f) + 0.08f * sag;
        her.lLeg[1] = 0;
        her.lLeg[2] = -airHer * 0.05f;

        S.mouth = her.at(0, 0, 0, her.head, 0, -2.0f, -4.1f);
        S.nose = her.at(0, 0, 0, her.head, 0, -3.2f, -4.1f);
        // the seal is held before her face between eyes and mouth; the threads go into her eye
        S.aim = her.at(0, 0, 0, her.head, 0, -3.0f, -4.1f);
        S.eyeR = her.at(0, 0, 0, her.head, -2.5f, -3.6f, -4.12f);
        S.eyeL = her.at(0, 0, 0, her.head, 2.5f, -3.6f, -4.12f);
        Vec3 herFace = her.at(0, 0, 0, her.head, 0, -4, -4);

        // how the air pulls on each as it rises: its height followed by a lagging spring; the lag swings legs and capes
        // and leans the body, and overshoots a little when the rise stops
        float dragK = Mth.clamp((hK - spring(KNIGHT, 0, hK, 0.8f, 0.5f)) / 1.6f, -1, 1);
        float dragPen = Mth.clamp((hPen - spring(PENNANT_L, 0, hPen, 0.75f, 0.5f)) / 1.6f, -1, 1);
        k.drag = dragK;
        pl.drag = pr.drag = dragPen;
        float breath = Mth.sin(t * Mth.TWO_PI / 3.6f);

        // the knight of the rite: speaks, nodding on its words; dips, then raises the seal between its fingers and looks
        // at it; holds it out to her, leaning in after its arm; watches, head cocked; lowers it
        float extend = smoother(seg(t, 12.0f, 14.0f));
        float lower = smoother(seg(t, 21.8f, 23.8f));
        float holding = t >= 12.0f && t < 21.8f ? 1 : 0;
        k.tiltP = 0.06f * dragK + spring(KNIGHT, 1, 0.06f * holding, 0.6f, 0.75f);
        k.tiltR = spring(KNIGHT, 2, 0.03f * wander(t * 0.2f, 31), 0.5f, 0.8f);
        Vec3 kEye = k.at(0, 0, 0, new float[3], 0, -4, 0);
        double horiz = Math.hypot(kEye.x - herFace.x, kEye.z - herFace.z);
        float lookDown = (float) Math.atan2(kEye.y - herFace.y, horiz);
        float nods = 0;
        for (float beat : new float[] {4.55f, 5.05f, 5.5f, 6.05f}) nods += 0.07f * bump(t, beat, 0.32f);
        float glance = bump(t, 6.75f, 1.1f);
        k.head[0] = spring(KNIGHT, 3, lookDown - 0.04f * extend + nods + 0.1f * glance + 0.008f * breath, 2.0f, 0.6f);
        k.head[1] = spring(KNIGHT, 4, 0.025f * wander(t * 0.3f, 9) - 0.3f * glance, 1.6f, 0.7f);
        k.head[2] = spring(KNIGHT, 5, 0.08f * holding * smoother(seg(t, 15.8f, 16.8f)), 0.9f, 0.7f);

        float[] arm;
        if (t < 6.3f) arm = new float[] {0.03f + 0.02f * breath, 0, 0.07f};
        else if (t < 6.65f) arm = new float[] {0.28f, 0.05f, 0.14f};
        else if (t < 12.0f) arm = new float[] {-1.95f + 0.012f * breath, -0.2f, 0.78f};
        else if (t < 21.8f) arm = k.aim(-5, 2, 0, S.aim);
        else arm = new float[] {-0.55f, -0.1f, 0.06f};
        float armZeta = t < 12.0f ? 0.6f : 0.9f, armHz = t < 6.65f ? 2.4f : t < 12.0f ? 1.5f : 1.0f;
        for (int i = 0; i < 3; i++) k.rArm[i] = spring(KNIGHT, 6 + i, arm[i], armHz, armZeta);
        k.lArm[0] = spring(KNIGHT, 9, 0.02f + 0.15f * dragK + 0.16f * holding + 0.02f * breath, 1.2f, 0.45f);
        k.lArm[1] = 0;
        k.lArm[2] = spring(KNIGHT, 10, -0.08f - 0.1f * Math.abs(dragK) - 0.1f * holding - 0.012f * breath, 1.2f, 0.45f);
        k.rLeg[0] = spring(KNIGHT, 11, airK * 0.07f + 0.28f * dragK + 0.03f * wander(t * 0.3f, 41), 1.1f, 0.3f);
        k.rLeg[1] = 0;
        k.rLeg[2] = airK * 0.04f;
        k.lLeg[0] = spring(KNIGHT, 12, airK * 0.03f + 0.22f * dragK + 0.03f * wander(t * 0.28f, 43), 0.9f, 0.28f);
        k.lLeg[1] = 0;
        k.lLeg[2] = -airK * 0.04f;

        // the seal: hidden in the hand until raised, then held up facing her, then along the arm to her mouth
        Vec3 pivot = k.at(-5, 2, 0, k.rArm, 0, 0, 0), tip = k.at(-5, 2, 0, k.rArm, -1, 10, 0);
        Vec3 armDir = tip.subtract(pivot).normalize();
        Vec3 toHer = new Vec3(0, 0, 1);
        float along = extend * (1 - lower);
        S.seal = t >= 6.9f;
        S.extend = smoother(seg(t, 15.6f, 16.9f));
        S.glow = smoother(seg(t, 12.6f, 14.4f)) * (1 - smoother(seg(t, 20.6f, 22.0f)));
        S.sealAxis = toHer.lerp(armDir, along).normalize();
        S.sealBack = tip.add(armDir.scale(Mth.lerp(along, 0.075f, 0.01f))).add(toHer.scale(0.02 * (1 - along)));

        // the pennant knights: each winds up and throws its pennant at her as it binds her, follows through and settles;
        // then holds the ribbon taut, leaning back against it, now and then taking up the slack with a tug
        float[][] tugs = {{5.2f, 10.4f, 17.0f}, {7.6f, 13.3f, 19.4f}};
        for (Actor p : new Actor[] {pl, pr}) {
            boolean left = p == pl;
            int id = left ? PENNANT_L : PENNANT_R;
            float bind = left ? BIND_AT : BIND_AT + 0.25f, ph = left ? 0 : 1.7f;
            Vec3 chest = her.pos.add(0, 1.0, 0);
            float tug = 0;
            for (float at : tugs[left ? 0 : 1]) tug += bump(t, at, 0.9f);
            float[] held = p.aim(5, 2, 0, chest);
            float[] want;
            float lean;
            if (t < bind - 0.42f) { want = new float[] {0.05f, 0, -0.08f}; lean = 0; }
            else if (t < bind - 0.04f) { want = new float[] {-2.75f, held[1] * 0.4f, -0.1f}; lean = -0.1f; }
            else if (t < bind + 0.45f) { want = new float[] {held[0] + 0.12f, held[1], 0}; lean = 0.14f; }
            else { want = new float[] {held[0] + 0.32f * tug + 0.01f * breath, held[1], 0}; lean = 0.03f - 0.08f * tug; }
            for (int i = 0; i < 3; i++) p.lArm[i] = spring(id, 1 + i, want[i], 2.6f, 0.42f);
            p.tiltP = spring(id, 4, lean - 0.06f * dragPen, 1.3f, 0.5f);
            p.tiltR = spring(id, 5, 0.025f * wander(t * 0.22f, 51 + ph), 0.5f, 0.8f);
            p.rArm[0] = spring(id, 6, 0.04f + 0.12f * dragPen + 0.2f * bump(t, bind - 0.2f, 0.7f) + 0.015f * breath, 1.3f, 0.45f);
            p.rArm[1] = 0;
            p.rArm[2] = spring(id, 7, 0.08f + 0.08f * Math.abs(dragPen) + 0.01f * breath, 1.3f, 0.45f);
            Vec3 eye = p.at(0, 0, 0, new float[3], 0, -4, 0);
            p.head[0] = spring(id, 8, (float) Math.atan2(eye.y - chest.y, Math.hypot(eye.x - chest.x, eye.z - chest.z)) - 0.06f * tug, 1.6f, 0.7f);
            p.head[1] = spring(id, 9, 0.04f * wander(t * 0.25f, 61 + ph), 1.2f, 0.7f);
            p.head[2] = 0;
            p.rLeg[0] = spring(id, 10, airPen * 0.07f + 0.28f * dragPen + 0.18f * bump(t, bind, 0.6f), 1.05f, 0.3f);
            p.rLeg[1] = 0;
            p.rLeg[2] = airPen * 0.04f;
            p.lLeg[0] = spring(id, 11, airPen * 0.03f + 0.22f * dragPen - 0.12f * bump(t, bind, 0.6f), 0.85f, 0.28f);
            p.lLeg[1] = 0;
            p.lLeg[2] = -airPen * 0.04f;
        }
    }

    /** A soft hump from 0 up to 1 and back over {@code len} seconds from {@code at}. */
    private static float bump(float t, float at, float len) {
        float s = Mth.sin(Mth.PI * seg(t, at, at + len));
        return s * s;
    }

    // springs: each part of a figure follows where it is meant to be with a little lag and give, so moves start softly,
    // carry on past and settle. Stepped once per film frame; any jump in the clock sets them where they are meant to be.
    private static final Map<Integer, float[]> SPRINGS = new HashMap<>();
    private static float springT = -1, springDt;

    private static void stepSprings(float t) {
        float dt = t - springT;
        springDt = dt < 0 || dt > 0.25f ? -1 : dt;
        springT = t;
    }

    private static float spring(int id, int slot, float target, float hz, float zeta) {
        float[] st = SPRINGS.computeIfAbsent(id * 32 + slot, k -> new float[] {target, 0});
        if (springDt < 0) {
            st[0] = target;
            st[1] = 0;
            return target;
        }
        float w = Mth.TWO_PI * hz;
        int n = 4;
        float h = springDt / n;
        for (int i = 0; i < n; i++) {
            st[1] += (w * w * (target - st[0]) - 2 * zeta * w * st[1]) * h;
            st[0] += st[1] * h;
        }
        return st[0];
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the camera

    private static Vec3 shake(float t, float size) {
        return new Vec3(wander(t * 0.35f, 21) * size, wander(t * 0.3f, 23) * size * 0.7f, wander(t * 0.33f, 27) * size);
    }

    private static void look(Vec3 from, Vec3 at, float fov) {
        // the world is real: a camera that would stand in a hill or a wall comes in before it
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            Vec3 wa = world(at), wf = world(from);
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(wa, wf, net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                Vec3 back = wa.subtract(wf).normalize().scale(0.25);
                from = local(hit.getLocation().add(back));
            }
        }
        Vec3 d = at.subtract(from);
        S.cam = from;
        S.yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        S.pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        S.roll = 0;
        S.fov = fov;
    }

    private static Vec3 focus;
    /** The camera in the scene's frame, for the ribbons' faces. */
    private static Vec3 camLocal = Vec3.ZERO;

    private static void camera(float t) {
        Actor her = ACTORS.get(HER), k = ACTORS.get(KNIGHT), pl = ACTORS.get(PENNANT_L), pr = ACTORS.get(PENNANT_R);
        for (Actor a : ACTORS.values()) a.visible = true;
        S.ribbons = true;
        Vec3 kFace = k.at(0, 0, 0, k.head, 0, -4, -4);
        Vec3 hFace = her.at(0, 0, 0, her.head, 0, -4, -4);
        if (t < S2) {
            // the rise, from the side: the camera climbs slower than they do, and looks up after them
            float u = t / S2;
            Vec3 pens = pl.pos.add(pr.pos).scale(0.5).add(0, 1.2, 0);
            Vec3 at = pens.lerp(her.pos.add(0, 1.0, 0), 0.6);
            Vec3 from = new Vec3(10.5 - 1.2 * u, 1.6 + 0.62 * her.pos.y, 3.6 - 1.4 * u);
            look(from.add(shake(t, 0.03f)), at, 52 - 5 * smoother(u));
        } else if (t < S3) {
            // the knight's face against the clouds, close, as it speaks
            float u = seg(t, S2, S3);
            her.visible = false;
            S.ribbons = false;
            look(kFace.add(0.38, 0.08, 1.95 - 0.2 * u).add(shake(t, 0.008f)), kFace.add(0, 0.12, 0), 38);
        } else if (t < S4) {
            // a little further back: the seal raised beside its face
            float u = seg(t, S3, S4);
            her.visible = false;
            S.ribbons = false;
            look(kFace.add(0.32, 0.06, 2.2 - 0.12 * u).add(shake(t, 0.008f)), kFace.add(-0.26, 0.06, 0), 38);
        } else if (t < S5) {
            // her face from below, looking up
            float u = seg(t, S4, S5);
            k.visible = false;
            look(hFace.add(new Vec3(0.36, -0.14, -1.3).scale(1 - 0.1 * u)).add(shake(t, 0.008f)), hFace.add(0, -0.08, 0), 36);
        } else if (t < S6) {
            // the two of them in the sky, the ribbons streaming in from below; the knight reaches out
            float u = seg(t, S5, S6);
            Vec3 mid = hFace.add(kFace).scale(0.5).add(0, -0.3, 0);
            look(mid.add(4.9 - 0.4 * u, -1.25, 0.45 - 0.3 * u).add(shake(t, 0.03f)), mid.add(0, -0.05, 0), 38);
        } else if (t >= S7) {
            // the two of them again, she hanging limp in the ribbons, the knight lowering the seal; the camera draws back
            float u = seg(t, S7, END);
            Vec3 mid = hFace.add(kFace).scale(0.5).add(0, -0.35, 0);
            look(mid.add(4.6 + 1.6 * u, -0.9 - 0.3 * u, 0.2 + 0.5 * u).add(shake(t, 0.03f)), mid.add(0, -0.15, 0), 38);
        } else {
            // close on her mouth and the seal, in profile
            float u = seg(t, S6, END);
            // held on the spot before her mouth, from a little in front of her side, so her face and the seal both show
            if (focus == null) focus = S.aim.add(0, 0.01, -GAP * 0.6);
            Vec3 off = new Vec3(0.78, 0.05, -0.22).scale(1 - 0.08 * u);
            look(focus.add(off).add(shake(t, 0.004f)), focus.add(0, -0.01, 0), 40);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // drawing: the sky, the ribbons, the seal, the threads

    private static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !running || ACTORS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        makeTextures();
        float t = clock();
        Vec3 camWorld = e.getCamera().getPosition();
        Vec3 cam = local(camWorld);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(origin.x - camWorld.x, origin.y - camWorld.y, origin.z - camWorld.z);
        ps.mulPose(Axis.YP.rotationDegrees(-turn));
        Matrix4f m = ps.last().pose();
        // the ribbons and the seal belong to the scene until the rite is done
        if (t < ERASE + 0.6f) {
            camLocal = cam;
            if (S.ribbons) ribbons(buffers, ps, t);
            if (S.seal && ACTORS.get(KNIGHT).visible) {
                seal(buffers, m, ps.last(), S.sealBack, S.sealAxis);
                if (t > 16.6f) threads(buffers, m, ps.last(), S.sealBack.add(S.sealAxis.scale(RIM_LEN + DEPTH * S.extend + 0.004)), t, cam);
            }
        }
        ps.popPose();
    }

    /**
     * The binding, as a knight's pennant binds in the game ({@link com.fimkov.witchsatelier.client.PennantRibbons}): each
     * pennant's own ribbon unspools from its head, winds three times round her from the shoulders down and holds her
     * from the pennant the whole time; once the rite is done it winds back onto the pennant.
     */
    private static void ribbons(MultiBufferSource.BufferSource buffers, PoseStack ps, float t) {
        RenderType type = RenderType.entityCutoutNoCull(com.fimkov.witchsatelier.client.PennantItemRenderer.TEX);
        VertexConsumer vc = buffers.getBuffer(type);
        ribbon(vc, ps, PENNANT_L, t, BIND_AT, 1.0);
        ribbon(vc, ps, PENNANT_R, t, BIND_AT + 0.25f, 1.05);
        buffers.endBatch(type);
    }

    /** How much of a pennant's ribbon is out of it at film time {@code t}: unspooled, held, wound back in after the rite. */
    private static float ribbonShown(float t, float from0) {
        float age = (t - from0) * 20;
        if (age <= 0) return 0;
        return smoother(age / 10f) * (1 - smoother(seg(t, ERASE + 0.05f, ERASE + 0.55f)));
    }

    /** How much of this figure's pennant ribbon the scene has out (0 to 1): its pennant in the hand shows the rest. */
    public static float ribbonOut(Entity e) {
        if (!running || ACTORS.isEmpty()) return 0;
        int role = roleOf(e.getId());
        if (role != PENNANT_L && role != PENNANT_R) return 0;
        return ribbonShown(clock(), role == PENNANT_L ? BIND_AT : BIND_AT + 0.25f);
    }

    /** One pennant's ribbon: shot and wound round her as the game's, and held from the pennant's head to her. */
    private static void ribbon(VertexConsumer vc, PoseStack ps, int role, float t, float from0, double wider) {
        Actor her = ACTORS.get(HER), p = ACTORS.get(role);
        float shown = ribbonShown(t, from0);
        if (shown <= 0 || p == null) return;
        double now = t * 20 * 0.3;
        Minecraft mc = Minecraft.getInstance();
        Entity holder = mc.level == null ? null : mc.level.getEntity(ids[role]);
        Vec3 head = holder == null ? null : com.fimkov.witchsatelier.client.PennantItemRenderer.head(holder, mc.level.getGameTime() + 1);
        Vec3 from = head != null ? local(head) : pennantTip(p);
        Matrix4f body = her.upright();
        Matrix4f inv = new Matrix4f(body).invert();
        Vector3f src = inv.transformPosition(new Vector3f((float) from.x, (float) from.y, (float) from.z));
        double rad = (0.6 * 0.62 + 0.1) * wider, bh = 1.8;
        double a0 = Math.atan2(src.z, src.x);
        Vec3 bodyUp = dir(body, 0, 1, 0);
        List<Vec3> path = new ArrayList<>(), across = new ArrayList<>();
        Vec3 first = point(body, Math.cos(a0) * rad, bh * 0.78, Math.sin(a0) * rad);
        stream(path, across, from, first, now, 34);
        double tw = now * 0.35;
        int turns = 3, steps = 72;
        for (int i = 1; i <= steps; i++) {
            double s = (double) i / steps;
            double a = a0 + s * turns * Math.PI * 2;
            double y = bh * (0.78 - 0.62 * s) + 0.03 * Math.sin(a * 2 + tw);
            double rr = rad * (1 + 0.04 * Math.sin(now * 0.2 + s * 9));
            path.add(point(body, Math.cos(a) * rr, y, Math.sin(a) * rr));
            across.add(bodyUp);
        }
        double total = 0;
        for (int i = 1; i < path.size(); i++) total += path.get(i).distanceTo(path.get(i - 1));
        com.fimkov.witchsatelier.client.PennantItemRenderer.ribbonAlong(vc, ps, path, across, total * shown, 3 / 16.0 * KNIGHT_SCALE,
                camLocal, -1, LightTexture.FULL_BRIGHT);
    }

    /** The game's stream from the pennant to her: an arc up, rippling and turning as it goes. */
    private static void stream(List<Vec3> path, List<Vec3> across, Vec3 from, Vec3 to, double now, int steps) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        Vec3 dir = len < 1e-4 ? new Vec3(0, 0, 1) : d.scale(1 / len);
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        for (int i = 0; i <= steps; i++) {
            double s = (double) i / steps;
            double env = Math.sin(Math.PI * s);
            path.add(from.add(d.scale(s)).add(up.scale(env * Math.min(0.9, len * 0.07)))
                    .add(side.scale(env * 0.16 * Math.sin(s * 6 - now * 0.5))).add(up.scale(env * 0.08 * Math.sin(s * 9 - now * 0.7))));
            double turn = 1.1 * Math.sin(s * 5 - now * 0.3);
            across.add(side.scale(Math.cos(turn)).add(up.scale(Math.sin(turn))));
        }
    }

    private static Vec3 pennantTip(Actor p) {
        Vec3 pivot = p.at(5, 2, 0, p.lArm, 0, 0, 0), hand = p.at(5, 2, 0, p.lArm, 1, 10, 0);
        return hand.add(hand.subtract(pivot).normalize().scale(0.75));
    }

    private static Vec3 point(Matrix4f m, double x, double y, double z) {
        Vector3f v = m.transformPosition(new Vector3f((float) x, (float) y, (float) z));
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vec3 dir(Matrix4f m, double x, double y, double z) {
        Vector3f v = m.transformDirection(new Vector3f((float) x, (float) y, (float) z));
        return new Vec3(v.x, v.y, v.z).normalize();
    }

    /**
     * The seal, as the knights carry it: an oval plate with a white ridged cap at its back, which the knight's fingers
     * pinch, and a black face bearing the glyph of forgetting stretched long. Only the glyph's round middle, the eye of
     * rings, draws out: into a short black drum with a round dome, the rings riding up onto it; the rest of the face stays
     * flat round its foot. The drum's axis is {@code back} along {@code n}.
     */
    private static void seal(MultiBufferSource.BufferSource buffers, Matrix4f m, PoseStack.Pose pose, Vec3 back, Vec3 n) {
        Vec3 a = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 b = n.cross(a).normalize();
        if (b.y < 0) { b = b.reverse(); a = a.reverse(); }
        // the plate's centre: below the drum, so the glyph's eye sits over it
        Vec3 plate = back.subtract(b.scale(BULB_Y));
        // the cap: a low white dome at the back, swelling to the ridged oval edge round the face
        double[][] cap = {{-0.022, 0}, {-0.019, 0.4}, {-0.011, 0.74}, {0, 0.9}, {0.012, 1.02}, {0.026, 1.03}, {0.034, 0.97}};
        capOval(buffers, m, pose, plate, n, a, b, cap);
        double c = RIM_LEN;
        flatFace(buffers, m, pose, plate.add(n.scale(c)), n, a, b);
        // the eye: a drum, then a dome; drawn out by extend
        double l = DEPTH * Math.max(0.002, S.extend), r0 = BULB_R, r1 = BULB_R * 0.93;
        int domeSteps = 10;
        double[][] bulb = new double[3 + domeSteps][];
        bulb[0] = new double[] {c, r0};
        bulb[1] = new double[] {c + 0.25 * l, r0 * (1 + 0.04 * S.extend)};
        bulb[2] = new double[] {c + 0.5 * l, r1 + (r0 - r1) * (1 - S.extend)};
        double rd = bulb[2][1], dd = 0.5 * l;
        for (int i = 1; i <= domeSteps; i++) {
            double th = Math.PI / 2 * i / domeSteps;
            bulb[2 + i] = new double[] {c + 0.5 * l + dd * Math.sin(th), i == domeSteps ? 0 : rd * Math.cos(th)};
        }
        polarLathe(buffers, m, pose, back, n, a, b, bulb);

        // the fingers: a thumb under the plate, two fingers over it, reaching back to the hand
        RenderType type = RenderType.entityCutoutNoCull(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        int[] skin = {240, 211, 184};
        double lo = -PLATE_B - 0.012, hi = PLATE_B + 0.01;
        fingerBox(vc, m, pose, plate.add(n.scale(0.012)).add(b.scale(lo)), n, a, b, 0.06, 0.024, 0.02, skin);
        fingerBox(vc, m, pose, plate.add(n.scale(0.01)).add(b.scale(hi)).add(a.scale(0.024)), n, a, b, 0.06, 0.02, 0.019, skin);
        fingerBox(vc, m, pose, plate.add(n.scale(0.002)).add(b.scale(hi - 0.002)).add(a.scale(-0.022)), n, a, b, 0.055, 0.02, 0.019, skin);
        buffers.endBatch(type);
    }

    private static Vec3 oval(Vec3 c, Vec3 a, Vec3 b, double k, double ang) {
        return c.add(a.scale(Math.cos(ang) * PLATE_A * k)).add(b.scale(Math.sin(ang) * PLATE_B * k));
    }

    /** The cap: an oval surface of revolution, {distance along, size of the oval} from the back. */
    private static void capOval(MultiBufferSource.BufferSource buffers, Matrix4f m, PoseStack.Pose pose, Vec3 c, Vec3 n, Vec3 a, Vec3 b, double[][] prof) {
        RenderType type = RenderType.entityCutoutNoCull(RIM);
        VertexConsumer vc = buffers.getBuffer(type);
        int seg = 56, full = LightTexture.FULL_BRIGHT;
        double len0 = prof[0][0], len1 = prof[prof.length - 1][0];
        for (int j = 0; j + 1 < prof.length; j++)
            for (int i = 0; i < seg; i++) {
                double a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                Vec3 out = normal(a, b, n, new double[] {prof[j][0], prof[j][1] * PLATE_A}, new double[] {prof[j + 1][0], prof[j + 1][1] * PLATE_A}, (a0 + a1) / 2);
                double[][] pts = {{a0, j}, {a1, j}, {a1, j + 1}, {a0, j + 1}};
                for (double[] q : pts) {
                    double[] pr = prof[(int) q[1]];
                    Vec3 p = oval(c.add(n.scale(pr[0])), a, b, pr[1], q[0]);
                    vertex(vc, m, pose, p, (float) (10 * q[0] / Mth.TWO_PI), (float) ((pr[0] - len0) / (len1 - len0)), 255, full, out);
                }
            }
        buffers.endBatch(type);
    }

    /** Where a point of the plate's face (across, along, from the plate's centre) falls on the face texture. */
    private static float faceU(double x) {
        return (float) (0.5 + x / (2 * PLATE_A));
    }

    private static float faceV(double y) {
        return (float) (0.5 - y / (2 * PLATE_B));
    }

    /** The flat face round the drum's foot, out to the cap's edge: rings of quads about the eye. */
    private static void flatFace(MultiBufferSource.BufferSource buffers, Matrix4f m, PoseStack.Pose pose, Vec3 c, Vec3 n, Vec3 a, Vec3 b) {
        RenderType type = RenderType.entityCutoutNoCull(FACE);
        VertexConsumer vc = buffers.getBuffer(type);
        int seg = 56, rings = 6, full = LightTexture.FULL_BRIGHT;
        double edge = 0.97;
        for (int i = 0; i < seg; i++) {
            double[] angs = {Mth.TWO_PI * i / seg, Mth.TWO_PI * (i + 1) / seg};
            double[][] in = new double[2][], out = new double[2][];
            for (int k = 0; k < 2; k++) {
                double ca = Math.cos(angs[k]), sa = Math.sin(angs[k]);
                in[k] = new double[] {BULB_R * ca, BULB_Y + BULB_R * sa};
                // from the eye along the ray to the oval's edge: (t ca / A')^2 + ((Y + t sa) / B')^2 = 1
                double A = PLATE_A * edge, B = PLATE_B * edge;
                double qa = ca * ca / (A * A) + sa * sa / (B * B), qb = 2 * BULB_Y * sa / (B * B), qc = BULB_Y * BULB_Y / (B * B) - 1;
                double tt = (-qb + Math.sqrt(qb * qb - 4 * qa * qc)) / (2 * qa);
                out[k] = new double[] {tt * ca, BULB_Y + tt * sa};
            }
            for (int r = 0; r < rings; r++) {
                double f0 = (double) r / rings, f1 = (double) (r + 1) / rings;
                double[][] q = {lerp2(in[0], out[0], f0), lerp2(in[1], out[1], f0), lerp2(in[1], out[1], f1), lerp2(in[0], out[0], f1)};
                for (double[] p : q)
                    faceVertex(vc, m, pose, c.add(a.scale(p[0])).add(b.scale(p[1])), faceU(p[0]), faceV(p[1]), full, n);
            }
        }
        buffers.endBatch(type);
    }

    private static double[] lerp2(double[] p, double[] q, double f) {
        return new double[] {p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f};
    }

    /** The drawn-out eye: the glyph's round middle laid over it by distance from its top, so its rings ride up the dome. */
    private static void polarLathe(MultiBufferSource.BufferSource buffers, Matrix4f m, PoseStack.Pose pose, Vec3 back, Vec3 n,
                                   Vec3 a, Vec3 b, double[][] prof) {
        RenderType type = RenderType.entityCutoutNoCull(FACE);
        VertexConsumer vc = buffers.getBuffer(type);
        int seg = 48, full = LightTexture.FULL_BRIGHT;
        double[] d = new double[prof.length];
        for (int j = prof.length - 2; j >= 0; j--)
            d[j] = d[j + 1] + Math.hypot(prof[j][0] - prof[j + 1][0], prof[j][1] - prof[j + 1][1]);
        double edge = Math.max(1e-5, d[0]);
        for (int j = 0; j + 1 < prof.length; j++) {
            for (int i = 0; i < seg; i++) {
                double a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
                Vec3 out = normal(a, b, n, prof[j], prof[j + 1], (a0 + a1) / 2);
                double[][] pts = {{a0, j}, {a1, j}, {a1, j + 1}, {a0, j + 1}};
                for (double[] q : pts) {
                    int k = (int) q[1];
                    Vec3 p = ring(back.add(n.scale(prof[k][0])), a, b, prof[k][1], q[0]);
                    double rr = BULB_R * d[k] / edge;
                    faceVertex(vc, m, pose, p, faceU(rr * Math.cos(q[0])), faceV(BULB_Y + rr * Math.sin(q[0])), full, out);
                }
            }
        }
        buffers.endBatch(type);
    }

    private static Vec3 normal(Vec3 a, Vec3 b, Vec3 n, double[] p0, double[] p1, double ang) {
        double dl = p1[0] - p0[0], dr = p1[1] - p0[1];
        // outward in the profile plane: perpendicular to (dl along n, dr out)
        Vec3 radial = ring(Vec3.ZERO, a, b, 1, ang);
        Vec3 nn = radial.scale(dl).add(n.scale(-dr));
        return nn.lengthSqr() < 1e-12 ? n : nn.normalize();
    }

    private static Vec3 ring(Vec3 c, Vec3 a, Vec3 b, double r, double ang) {
        return c.add(a.scale(Math.cos(ang) * r)).add(b.scale(Math.sin(ang) * r));
    }

    private static void fingerBox(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 c, Vec3 n, Vec3 a, Vec3 b,
                                  double ln, double wa, double wb, int[] rgb) {
        // the box runs from c back along -n by ln, wa wide across and wb thick
        Vec3[] k = new Vec3[8];
        for (int i = 0; i < 8; i++)
            k[i] = c.add(n.scale((i & 1) == 0 ? 0.012 : -ln)).add(a.scale((i & 2) == 0 ? -wa / 2 : wa / 2)).add(b.scale((i & 4) == 0 ? -wb / 2 : wb / 2));
        Vec3 mid = c.add(n.scale(-ln / 2));
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
        for (int[] f : faces) {
            Vec3 p0 = k[f[0]], p1 = k[f[1]], p2 = k[f[2]], p3 = k[f[3]];
            Vec3 nn = p1.subtract(p0).cross(p3.subtract(p0)).normalize();
            if (nn.dot(p0.add(p2).scale(0.5).subtract(mid)) < 0) nn = nn.reverse();
            for (Vec3 p : new Vec3[] {p0, p1, p2, p3})
                vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(rgb[0], rgb[1], rgb[2], 255).setUv(0.5f, 0.5f)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, (float) nn.x, (float) nn.y, (float) nn.z);
        }
    }

    /**
     * Thin white threads drawn out of her mouth and nose into the seal's face: one after another each leaves her, curls on
     * its way with little forks along it, and slides into the seal; the stream thins and stops at the end.
     */
    private static void threads(MultiBufferSource.BufferSource buffers, Matrix4f m, PoseStack.Pose pose, Vec3 into, float t, Vec3 cam) {
        RenderType type = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        Vec3 eye = S.eyeR.distanceToSqr(cam) < S.eyeL.distanceToSqr(cam) ? S.eyeR : S.eyeL;
        Vec3 axis = eye.subtract(into);
        Vec3 side = axis.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(axis).normalize();
        float first = 16.7f, last = 20.6f, life = 1.7f, every = 0.22f;
        for (int i = 0; ; i++) {
            float born = first + i * every;
            if (born > last) break;
            float age = t - born;
            if (age < 0 || age > life) continue;
            // out of the seal's nose, into her eye
            Vec3 from = into.add(up.scale(((i * 3) % 5 - 2) * 0.008)).add(side.scale(((i * 7) % 5 - 2) * 0.008));
            Vec3 to = eye.add(up.scale(((i * 5) % 3 - 1) * 0.006)).add(side.scale(((i * 5) % 7 - 3) * 0.004));
            float headU = smoother(age / (life * 0.7f)) * 1.0f;
            float tailU = ease(seg(age, life * 0.35f, life));
            float fade = 1 - seg(t, 20.4f, 21.4f);
            int alpha = (int) (240 * fade * Math.min(1, age * 6));
            if (alpha <= 2) continue;
            float curl = 0.009f + 0.005f * ((i * 11) % 3);
            float phase = i * 1.9f;
            int steps = 26;
            Vec3 prev = null;
            for (int s = 0; s <= steps; s++) {
                float f = s / (float) steps;
                if (f > headU) break;
                Vec3 p = threadAt(from, to, side, up, f, curl, phase, t);
                if (f >= tailU && prev != null) strip(vc, m, pose, prev, p, 0.0024, alpha, cam);
                prev = p;
            }
            // the leading end feels its way forward like a root: it splays into three or four fine prongs ahead of it,
            // which close up into the thread once it is in her eye
            if (prev != null) {
                float open = 1 - smoother(seg(headU, 0.85f, 1));
                Vec3 tg = threadAt(from, to, side, up, Math.min(1, headU + 0.03f), curl, phase, t).subtract(prev);
                if (tg.lengthSqr() < 1e-10) tg = to.subtract(from);
                tg = tg.normalize();
                Vec3 sp = up.subtract(tg.scale(up.dot(tg))).normalize();
                int prongs = 3 + i % 2;
                for (int k = 0; k < prongs; k++) {
                    double fan = (k - (prongs - 1) / 2.0) / ((prongs - 1) / 2.0);
                    double len = (0.011 + 0.004 * ((i + k) % 3)) * open;
                    if (len < 0.001) continue;
                    // each prong bends a little outward as it goes, and wavers
                    Vec3 q0 = prev, q1 = null;
                    for (int st = 1; st <= 4; st++) {
                        double g = st / 4.0;
                        double wv = 0.0015 * Math.sin(t * 2.2 + k * 2.1 + i + g * 4);
                        q1 = prev.add(tg.scale(len * g)).add(sp.scale(fan * 0.007 * open * (0.4 * g + 0.6 * g * g) + wv))
                                .add(side.scale(0.002 * fan * g));
                        strip(vc, m, pose, q0, q1, 0.0016 * (1 - 0.5 * g), alpha, cam);
                        q0 = q1;
                    }
                }
            }
        }
        buffers.endBatch(type);
    }

    private static Vec3 threadAt(Vec3 from, Vec3 to, Vec3 side, Vec3 up, float f, float curl, float phase, float t) {
        double env = Math.sin(Math.PI * f);
        double a = f * Math.PI * 2.4 + phase + t * 1.3;
        return from.add(to.subtract(from).scale(f))
                .add(up.scale(env * curl * Math.sin(a)))
                .add(side.scale(env * curl * 0.8 * Math.cos(a * 0.8 + 1)));
    }

    /** A thin camera-facing strip from a to b. */
    private static void strip(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 a, Vec3 b, double w, int alpha, Vec3 cam) {
        Vec3 d = b.subtract(a);
        Vec3 off = d.cross(cam.subtract(a)).normalize().scale(w);
        Vec3 n = new Vec3(0, 1, 0);
        int full = LightTexture.FULL_BRIGHT;
        vertex(vc, m, pose, a.subtract(off), 0, 1, alpha, full, n);
        vertex(vc, m, pose, b.subtract(off), 1, 1, alpha, full, n);
        vertex(vc, m, pose, b.add(off), 1, 0, alpha, full, n);
        vertex(vc, m, pose, a.add(off), 0, 0, alpha, full, n);
    }

    /** A vertex of the seal's face: its white glyph as lit as {@link Scene#glow} (the black between stays black). */
    private static void faceVertex(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 p, float u, float v, int light, Vec3 n) {
        int g = (int) (255 * (0.22f + 0.78f * S.glow));
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(g, g, g, 255).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Vec3 p, float u, float v, int alpha, int light, Vec3 n) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // textures

    // ABGR
    private static final int INK = 0xFF141010, BONE = 0xFFE6EEF2, BONE_DARK = 0xFF9AA4AA;

    private static void makeTextures() {
        if (made) return;
        made = true;
        var tm = Minecraft.getInstance().getTextureManager();

        // the face: the glyph of forgetting as the knights carry it, the canon round glyph drawn long over the oval. In
        // the glyph's own measure (its ring of radius 1, y up): an eye of rings above the middle; a line from it up to the
        // ring; dots in an arc over each side of the eye; a feathered arrow down each side; five roots from the eye's
        // foot, each ending in a cup turned back towards it. Positions stretch with the oval; circles stay round.
        NativeImage face = new NativeImage(FACE_W, FACE_H, false);
        fill(face, INK);
        Glyph g = new Glyph(face);
        double ey = 0.24;
        g.ring(0, 0, 0.92, 2.6f);
        // the eye, round: the drum's foot is its outer ring
        g.circleRound(0, ey, BULB_R * 0.93, 2.6f);
        g.circleRound(0, ey, BULB_R * 0.6, 2.4f);
        g.circleRound(0, ey, BULB_R * 0.3, 2.2f);
        g.dotRound(0, ey, BULB_R * 0.1);
        g.lineFromRound(0, ey, BULB_R * 0.93, 0, 0.92, 2.4f);
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            for (double deg : new double[] {107, 124, 141, 156, 170}) {
                double an = Math.toRadians(sgn < 0 ? deg : 180 - deg);
                g.dot(0.63 * Math.cos(an), ey + 0.63 * Math.sin(an), 3.2f);
            }
            // the feathered arrow: a shaft curving down the side, barbs swept back from it, a head at its foot
            double[][] shaft = new double[9][];
            for (int k = 0; k < 9; k++) {
                double f = k / 8.0;
                shaft[k] = new double[] {sgn * (0.77 - 0.17 * f * f), 0.21 - 0.8 * f};
            }
            for (int k = 0; k < 8; k++) g.line(shaft[k][0], shaft[k][1], shaft[k + 1][0], shaft[k + 1][1], 2.3f);
            for (double f : new double[] {0.3, 0.5, 0.7}) {
                int k = (int) Math.round(f * 8);
                g.line(shaft[k][0], shaft[k][1], shaft[k][0] + sgn * 0.11, shaft[k][1] + 0.1, 2.1f);
            }
            double[] tipP = shaft[8];
            g.line(tipP[0], tipP[1], tipP[0] - sgn * 0.11, tipP[1] + 0.03, 2.3f);
            g.line(tipP[0], tipP[1], tipP[0] + sgn * 0.02, tipP[1] + 0.12, 2.3f);
        }
        // the roots: straight from the eye's foot, each through a cup turned back towards the eye
        double[][] roots = {{0, 0.97}, {27, 0.8}, {-27, 0.8}, {54, 0.63}, {-54, 0.63}};
        for (double[] rt : roots) {
            double an = Math.toRadians(rt[0]);
            double dx = Math.sin(an), dy = -Math.cos(an);
            double cx = dx * rt[1], cy = ey + dy * rt[1];
            g.lineFromRound(0, ey, BULB_R * 0.93, cx + dx * 0.12, cy + dy * 0.12, 2.3f);
            g.cup(cx, cy, dx, dy, 0.13, 2.3f);
            // the cup is a palm: three fingers reach on outward from it
            for (int f = -1; f <= 1; f++) {
                double fx = cx + -dy * 0.07 * f, fy = cy + dx * 0.07 * f;
                g.line(fx, fy, fx + dx * (0.1 - 0.025 * Math.abs(f)), fy + dy * (0.1 - 0.025 * Math.abs(f)), 1.9f);
            }
        }
        tm.register(FACE, new DynamicTexture(face));

        // the cap: pale, in segments that run from the back to the edge, like a husk
        NativeImage rim = new NativeImage(64, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 64; x++) {
            int shade = 0xFF000000 | (0xC4 + Math.min(y, 15 - y) * 4) * 0x010101;
            rim.setPixelRGBA(x, y, x % 8 == 0 ? BONE_DARK : shade);
        }
        tm.register(RIM, new DynamicTexture(rim));

        NativeImage white = new NativeImage(4, 4, false);
        fill(white, 0xFFFFFFFF);
        tm.register(WHITE, new DynamicTexture(white));

    }

    /** Draws the glyph on the face texture: positions in the glyph's measure stretched to the oval, round things kept round. */
    private static final class Glyph {
        final NativeImage img;
        // the glyph's ring of radius 1 fills 0.86 of the plate
        static final double K = 0.86;

        Glyph(NativeImage img) {
            this.img = img;
        }

        float px(double gx) {
            return faceU(gx * PLATE_A * K) * FACE_W;
        }

        float py(double gy) {
            return faceV(gy * PLATE_B * K) * FACE_H;
        }

        /** Texture pixels per metre on the plate (alike both ways, as FACE_W / FACE_H is PLATE_A / PLATE_B). */
        float ppm() {
            return (float) (FACE_W / (2 * PLATE_A));
        }

        void line(double x0, double y0, double x1, double y1, float w) {
            RiteScene.line(img, px(x0), py(y0), px(x1), py(y1), BONE, w * 0.65f + 0.3f);
        }

        void dot(double x, double y, float r) {
            disc(img, px(x), py(y), r, BONE);
        }

        /** The outer ring: the oval itself, stretched. */
        void ring(double x, double y, double r, float w) {
            int n = 400;
            for (int i = 0; i < n; i++) {
                double an = Mth.TWO_PI * i / n;
                disc(img, px(x + r * Math.cos(an)), py(y + r * Math.sin(an)), w * 0.65f + 0.3f, BONE);
            }
        }

        /** A circle kept round, its centre in the glyph's measure, its radius in metres on the plate. */
        void circleRound(double x, double y, double rm, float w) {
            circle(img, px(x), py(y), (float) (rm * ppm()), BONE, w * 0.65f + 0.3f);
        }

        void dotRound(double x, double y, double rm) {
            disc(img, px(x), py(y), (float) (rm * ppm()), BONE);
        }

        /** A line from the edge of a round circle (radius in metres) to a point. */
        void lineFromRound(double x, double y, double rm, double x1, double y1, float w) {
            float cx = px(x), cy = py(y), ex = px(x1), ey = py(y1);
            float dx = ex - cx, dy = ey - cy, len = Mth.sqrt(dx * dx + dy * dy), r = (float) (rm * ppm());
            RiteScene.line(img, cx + dx / len * r, cy + dy / len * r, ex, ey, BONE, w * 0.65f + 0.3f);
        }

        /** A cup at (x, y) on a root running (dx, dy): a half circle bulging back towards the root's start. */
        void cup(double x, double y, double dx, double dy, double r, float w) {
            int n = 60;
            for (int i = 0; i <= n; i++) {
                double ph = Math.PI * i / n;
                double ox = Math.cos(ph) * -dy - Math.sin(ph) * dx, oy = Math.cos(ph) * dx - Math.sin(ph) * dy;
                disc(img, px(x + r * ox), py(y + r * oy), w * 0.65f + 0.3f, BONE);
            }
        }
    }

    private static void ellipse(NativeImage img, float cx, float cy, float rx, float ry, int col, float w) {
        int n = Math.max(16, (int) (Math.max(rx, ry) * 8));
        for (int i = 0; i <= n; i++) {
            float a = Mth.TWO_PI * i / n;
            disc(img, cx + Mth.cos(a) * rx, cy + Mth.sin(a) * ry, w / 2 + 0.3f, col);
        }
    }

    /** A line from (x0, y0) to (x1, y1) with an arrowhead at (x1, y1). */
    private static void arrow(NativeImage img, float x0, float y0, float x1, float y1, float w) {
        line(img, x0, y0, x1, y1, BONE, w / 2 + 0.3f);
        float dx = x0 - x1, dy = y0 - y1, l = (float) Math.hypot(dx, dy);
        dx /= l;
        dy /= l;
        for (int k = -1; k <= 1; k += 2) {
            float c = Mth.cos(0.6f * k), sn = Mth.sin(0.6f * k);
            line(img, x1, y1, x1 + (dx * c - dy * sn) * 7, y1 + (dx * sn + dy * c) * 7, BONE, w / 2 + 0.3f);
        }
    }

    /** A trident at the end of a root: a crossbar and three prongs downwards. */
    private static void trident(NativeImage img, float x, float y, float w) {
        line(img, x - 7, y, x + 7, y, BONE, w / 2 + 0.3f);
        for (int k = -1; k <= 1; k++) line(img, x + k * 7, y, x + k * 7, y + 10, BONE, w / 2 + 0.3f);
    }

    private static void fill(NativeImage img, int col) {
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) img.setPixelRGBA(x, y, col);
    }

    private static void circle(NativeImage img, float cx, float cy, float r, int col, float w) {
        int n = Math.max(16, (int) (r * 8));
        for (int i = 0; i <= n; i++) {
            float a = Mth.TWO_PI * i / n;
            disc(img, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, w, col);
        }
    }

    private static void line(NativeImage img, float x0, float y0, float x1, float y1, int col, float w) {
        int n = (int) (Math.hypot(x1 - x0, y1 - y0) * 2) + 1;
        for (int i = 0; i <= n; i++) disc(img, x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, w, col);
    }

    private static void disc(NativeImage img, float x, float y, float r, int col) {
        for (int yy = (int) (y - r) - 1; yy <= (int) (y + r) + 1; yy++)
            for (int xx = (int) (x - r) - 1; xx <= (int) (x + r) + 1; xx++)
                if (xx >= 0 && yy >= 0 && xx < img.getWidth() && yy < img.getHeight() && Math.hypot(xx - x, yy - y) <= r)
                    img.setPixelRGBA(xx, yy, col);
    }
}
