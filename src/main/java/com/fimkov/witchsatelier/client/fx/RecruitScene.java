package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.Recruitment;
import com.fimkov.witchsatelier.network.RecruitPayloads;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * A Brimhat asking the witch it caught to join them ({@link Recruitment}), as she sees it: the world goes dark around
 * them from the edges in, the Brimhat alone stays in the light and slowly looms; under him his words come up in pale
 * letters that waver like wet ink, and two answers, Yes and No, to take with the mouse or the keys.
 * <p>
 * A no, and he asks again; a second no, and he says she is not ready and steps back into the dark, and the world comes
 * back. A yes, and the cutscene: an ink pool runs from his feet to hers, ink tendrils rise out of it and take her hat,
 * which goes up and comes apart, his hat is drawn onto her head stroke by stroke, the brim snaps shut with a click, and
 * he gives her the means to draw what the Pact forbids.
 * <p>
 * Only her client plays it; the others nearby see her held still and the Brimhat facing her in its dark haze (the
 * server's particles). The server keeps the stages and the times; this side only draws.
 */
public final class RecruitScene {
    private RecruitScene() {}

    /** How the words are written: 1 a centred block under him, 2 a ribbon of ink curving under him, 3 a line that writes itself. */
    public static int look = 1;

    // for the harness
    /** When set, the payloads are not played: this client watches from aside, as another player would. */
    public static boolean onlooker;
    /** When set, the camera stands here (the onlooker's view in the harness). */
    public static Vec3 debugCam;
    public static float debugYaw, debugPitch;
    /** When at or over 0, the scene's clock stands at this second, for still shots. */
    public static double frozen = -1;
    /** When set, the scene's clock is the film's. */
    public static java.util.function.DoubleSupplier filmClock;

    private static boolean listening, running, ending, answered;
    private static int brimhatId, stage = -1;
    private static double sceneStart, stageStart, endStart, lastFrame, nextWhisper;
    private static boolean guiBefore, gravityBefore;
    /** Her hat when the yes came: it goes up and comes apart in the cutscene. */
    private static ItemStack oldHat = ItemStack.EMPTY;
    /** Which answer the keys have picked (0 yes, 1 no, -1 none), and how far each answer is lit, eased. */
    private static int picked = -1;
    private static final float[] lit = new float[2];
    /** Where under him the words begin, in GUI pixels, from the last frame. */
    private static float anchorX = -1, anchorY = -1;
    /** For the camera of the cutscene: where it stood when it began. */
    private static Vec3 eyeAtYes = Vec3.ZERO;
    private static Hum hum;

    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "recruit/white");
    private static boolean madeWhite;

    private static final int IVORY = 0xEDE3CF, BLOOD = 0x7A0E1A, BRIGHT_BLOOD = 0xC02234;
    private static final ResourceLocation UNIFORM = ResourceLocation.withDefaultNamespace("uniform");

    // ---------------------------------------------------------------------------------------------------------------
    // the clock and the stages

    static double now() {
        if (frozen >= 0) return frozen;
        if (filmClock != null) return filmClock.getAsDouble();
        return System.nanoTime() / 1e9;
    }

    private static float sceneT() {
        return (float) (now() - sceneStart);
    }

    private static float stageT() {
        return (float) (now() - stageStart);
    }

    public static boolean running() {
        return running;
    }

    public static int stage() {
        return running ? stage : -1;
    }

    /** A stage from the server. */
    public static void accept(RecruitPayloads.Stage p) {
        if (onlooker) return;
        play(p.brimhat(), p.stage());
    }

    /** Plays the scene at this stage, from now (the server's word, or the harness's). */
    public static void play(int brimhat, int newStage) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (newStage == Recruitment.END) {
            if (running && !ending) {
                ending = true;
                endStart = now();
            }
            return;
        }
        if (!running || ending) start(brimhat);
        brimhatId = brimhat;
        stage = newStage;
        stageStart = now();
        answered = false;
        picked = -1;
        lit[0] = lit[1] = 0;
        if (newStage == Recruitment.BINDING) {
            eyeAtYes = mc.player.getEyePosition();
            ItemStack head = mc.player.getItemBySlot(EquipmentSlot.HEAD);
            oldHat = head.copy();
        }
        if (newStage != Recruitment.ASK) ui(SoundEvents.BOOK_PAGE_TURN, 0.6f, 0.7f);
        if (!(mc.screen instanceof Words)) mc.setScreen(new Words());
    }

    private static void start(int brimhat) {
        Minecraft mc = Minecraft.getInstance();
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(RecruitScene::onFrame);
            NeoForge.EVENT_BUS.addListener(RecruitScene::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(RecruitScene::onHand);
            NeoForge.EVENT_BUS.addListener(RecruitScene::onMoveInput);
            NeoForge.EVENT_BUS.addListener(RecruitScene::onInteract);
            NeoForge.EVENT_BUS.addListener(RecruitScene::onFov);
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> { if (running) finish(); });
        }
        if (!running) {
            guiBefore = mc.options.hideGui;
            gravityBefore = mc.player.isNoGravity();
        }
        running = true;
        ending = false;
        brimhatId = brimhat;
        sceneStart = now();
        lastFrame = now();
        nextWhisper = now() + 1.5;
        anchorX = anchorY = -1;
        oldHat = ItemStack.EMPTY;
        mc.options.hideGui = true;
        if (hum == null || hum.isStopped()) {
            hum = new Hum();
            mc.getSoundManager().play(hum);
        }
        ui(SoundEvents.ILLUSIONER_PREPARE_MIRROR, 0.6f, 0.8f);
    }

    /** Ends the scene on this client at once. */
    public static void finish() {
        Minecraft mc = Minecraft.getInstance();
        running = false;
        ending = false;
        stage = -1;
        mc.options.hideGui = guiBefore;
        if (mc.player != null) mc.player.setNoGravity(gravityBefore);
        if (mc.screen instanceof Words) mc.setScreen(null);
        if (hum != null) hum.end();
        oldHat = ItemStack.EMPTY;
    }

    /** How dark the world is, 0 to 1: in from the edges over the first second, out again once it is over. */
    static float darkness() {
        if (!running) return 0;
        float in = smoother(sceneT() / 1.1f);
        if (!ending) return in;
        return in * (1 - smoother((float) (now() - endStart) / 1.2f));
    }

    /** Whether the cutscene's camera has her view now. */
    public static boolean directing() {
        return debugCam != null || (running && stage == Recruitment.BINDING && !(ending && now() - endStart > 0.05));
    }

    private static boolean choosing() {
        return running && !ending && !answered && (stage == Recruitment.ASK || stage == Recruitment.ASK_AGAIN) && stageT() > choicesAt();
    }

    /** She answers. */
    static void choose(boolean yes) {
        if (!choosing()) return;
        answered = true;
        ui(SoundEvents.BOOK_PUT, 0.8f, yes ? 0.7f : 0.9f);
        if (Minecraft.getInstance().getConnection() != null && !onlooker) PacketDistributor.sendToServer(new RecruitPayloads.Answer(yes));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // each frame

    private static void onFrame(RenderFrameEvent.Pre e) {
        if (!running) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            finish();
            return;
        }
        double t = now();
        float dt = (float) Mth.clamp(t - lastFrame, 0, 0.1);
        lastFrame = t;
        if (ending && t - endStart > 1.3) {
            finish();
            return;
        }
        // she is held: no falling away from where the server keeps her
        mc.player.setNoGravity(true);
        mc.player.setDeltaMovement(Vec3.ZERO);
        Entity b = brimhat();
        if (b != null && stage != Recruitment.BINDING && frozen < 0) {
            // her eyes are drawn to him, slowly
            Vec3 eye = mc.player.getEyePosition();
            Vec3 to = b.position().add(0, 1.05, 0).subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
            float k = 1 - (float) Math.exp(-dt / 0.45f);
            float ny = mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()) * k;
            float np = Mth.lerp(k, mc.player.getXRot(), pitch);
            mc.player.setYRot(ny);
            mc.player.yRotO = ny;
            mc.player.setXRot(np);
            mc.player.xRotO = np;
        }
        if (t > nextWhisper && darkness() > 0.6f) {
            nextWhisper = t + 2.6 + mc.player.getRandom().nextFloat() * 1.8;
            if (mc.player.getRandom().nextBoolean()) ui(SoundEvents.SOUL_ESCAPE.value(), 0.5f + mc.player.getRandom().nextFloat() * 0.25f, 0.7f);
            else ui(SoundEvents.BOOK_PAGE_TURN, 0.45f + mc.player.getRandom().nextFloat() * 0.2f, 0.35f);
        }
        if (stage == Recruitment.BINDING) cues(stageT(), dt);
        for (int i = 0; i < 2; i++) {
            float want = i == hovered ? 1 : 0;
            lit[i] = frozen >= 0 ? want : lit[i] + (want - lit[i]) * (1 - (float) Math.exp(-dt / 0.12f));
        }
        if (stage == Recruitment.BINDING && b != null) {
            // she faces him through the binding, head and body
            Vec3 to = b.position().subtract(mc.player.position());
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            mc.player.yBodyRot = mc.player.yBodyRotO = yaw;
            mc.player.yHeadRot = mc.player.yHeadRotO = yaw;
            mc.player.setYRot(yaw);
            mc.player.yRotO = yaw;
            mc.player.setXRot(0);
            mc.player.xRotO = 0;
        }
    }

    private static float lastCue = -1;

    /** The cutscene's sounds, each once as its moment passes. */
    private static void cues(float s, float dt) {
        float was = lastCue;
        lastCue = s;
        if (was > s) was = -1;
        if (passed(was, s, 0.25f)) ui(SoundEvents.HONEY_BLOCK_SLIDE, 0.5f, 0.8f);
        if (passed(was, s, 1.0f)) ui(SoundEvents.SCULK_VEIN_PLACE, 0.6f, 0.9f);
        if (passed(was, s, 1.8f)) ui(SoundEvents.SCULK_VEIN_PLACE, 0.5f, 0.8f);
        if (passed(was, s, 2.5f)) ui(SoundEvents.INK_SAC_USE, 0.6f, 0.9f);
        if (passed(was, s, 3.1f)) ui(SoundEvents.WOOL_BREAK, 0.6f, 0.8f);
        if (passed(was, s, STROKES)) ui(SoundEvents.BOOK_PAGE_TURN, 0.7f, 0.6f);
        if (passed(was, s, STROKES + 1.2f)) ui(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.5f);
        if (passed(was, s, SNAP)) {
            ui(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.5f, 0.5f);
            ui(SoundEvents.CHAIN_PLACE, 0.7f, 0.7f);
        }
    }

    private static boolean passed(float was, float now, float at) {
        return was < at && now >= at;
    }

    private static void ui(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static Entity brimhat() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? null : mc.level.getEntity(brimhatId);
    }

    private static void onHand(RenderHandEvent e) {
        if (running) e.setCanceled(true);
    }

    private static void onMoveInput(MovementInputUpdateEvent e) {
        if (!running) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    private static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    private static void onFov(ViewportEvent.ComputeFov e) {
        if (running && directing()) e.setFOV(55);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the cutscene's camera

    /** Seconds into the yes: the pool, the tendrils, her hat off, the strokes, the snap (the server's HAT_ON), the gift. */
    static final float STROKES = 3.9f, SNAP = Recruitment.HAT_ON / 20f, GIFT = Recruitment.GIFT / 20f;

    /** Where the cutscene's camera is: from her eyes out to one side of the two of them, and back to her eyes at the end. */
    public static Vec3 cameraAt() {
        if (debugCam != null) return debugCam;
        Vec3[] v = sideView();
        return eyeAtYes.lerp(v[0], away());
    }

    public static float cameraYaw() {
        if (debugCam != null) return debugYaw;
        Vec3 d = look().subtract(cameraAt());
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    public static float cameraPitch() {
        if (debugCam != null) return debugPitch;
        Vec3 d = look().subtract(cameraAt());
        return (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
    }

    /** Out from her eyes over the first second and a half; it stays out, and goes back to her eyes while the world is still dark at the end. */
    private static float away() {
        return smoother(stageT() / 1.4f);
    }

    private static Vec3 look() {
        Minecraft mc = Minecraft.getInstance();
        Vec3[] v = sideView();
        Entity b = brimhat();
        Vec3 straight = b == null ? eyeAtYes.add(mc.player.getLookAngle()) : b.position().add(0, 1.05, 0);
        return straight.lerp(v[1], away());
    }

    /** The side view: the camera, and where it looks (between them, nearer her head). */
    private static Vec3[] sideView() {
        Minecraft mc = Minecraft.getInstance();
        Vec3 her = mc.player.position();
        Entity b = brimhat();
        Vec3 him = b == null ? her.add(mc.player.getLookAngle().multiply(1, 0, 1).normalize().scale(2.4)) : b.position();
        Vec3 line = him.subtract(her).multiply(1, 0, 1);
        if (line.lengthSqr() < 1e-4) line = new Vec3(0, 0, 1);
        line = line.normalize();
        Vec3 side = new Vec3(-line.z, 0, line.x);
        Vec3 at = her.lerp(him, 0.4).add(0, 1.45, 0);
        return new Vec3[] {at.add(side.scale(3.3)).add(0, 0.55, 0).subtract(line.scale(0.3)), at};
    }

    // ---------------------------------------------------------------------------------------------------------------
    // drawing the world: dark all round, him (and in the yes, her and the ink) alone in the light

    private static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !running) return;
        float d = darkness();
        if (d <= 0.001f) return;
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getMainRenderTarget().width, h = mc.getMainRenderTarget().height;
        dark(w, h, d);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        Vec3 cam = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = new PoseStack();

        Entity b = brimhat();
        float s = stageT();
        if (b != null) {
            Vec3 at = b.getPosition(partial);
            Vec3 toHer = mc.player.position().subtract(at).multiply(1, 0, 1);
            toHer = toHer.lengthSqr() < 1e-4 ? Vec3.ZERO : toHer.normalize();
            // he looms: grows a little and leans nearer, breathing slowly; in the no he steps back into the dark
            float loom = smoother((sceneT() - 0.3f) / 3.0f);
            if (stage == Recruitment.BINDING) loom += 0.6f * smoother(s / 1.6f) * (1 - smoother((s - GIFT) / 1.5f));
            float scale = 1 + 0.09f * loom + 0.012f * Mth.sin((float) now() * 1.3f);
            float back = stage == Recruitment.REFUSED ? smoother((s - 2.6f) / 1.8f) : 0;
            Vec3 pos = at.add(toHer.scale(0.3 * loom - 1.8 * back));
            int light = back > 0 ? LightTexture.pack((int) (15 * (1 - back)), (int) (15 * (1 - back))) : LightTexture.FULL_BRIGHT;
            if (back < 0.97f) figure(mc, b, pos, cam, scale, partial, ps, buffers, light);
            anchor(e, pos, cam, mc);
        }
        // her and the ink only while the cutscene's camera has her view: once it is back at her eyes, nothing of hers is drawn
        if (stage == Recruitment.BINDING && directing()) {
            Vec3 her = mc.player.getPosition(partial);
            figure(mc, mc.player, her, cam, 1, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
            makeWhite();
            Vec3 him = b == null ? her.add(0, 0, 2.4) : b.getPosition(partial);
            ink(buffers, ps, cam, her, him, s);
            oldHatGoing(mc, buffers, ps, cam, her, s);
        }
        buffers.endBatch();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void figure(Minecraft mc, Entity e, Vec3 at, Vec3 cam, float scale, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers, int light) {
        ps.pushPose();
        ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        ps.scale(scale, scale, scale);
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean shadows = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        try {
            dispatcher.render(e, 0, 0, 0, Mth.lerp(partial, e.yRotO, e.getYRot()), partial, ps, buffers, light);
        } finally {
            mc.options.entityShadows().set(shadows);
        }
        ps.popPose();
        buffers.endBatch();
    }

    /** Where the words go: just under his feet on the screen. */
    private static void anchor(RenderLevelStageEvent e, Vec3 feet, Vec3 cam, Minecraft mc) {
        Vector4f v = new Vector4f((float) (feet.x - cam.x), (float) (feet.y - cam.y), (float) (feet.z - cam.z), 1);
        new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).transform(v);
        if (v.w <= 0.01f) return;
        float nx = v.x / v.w, ny = v.y / v.w;
        anchorX = (nx * 0.5f + 0.5f) * mc.getWindow().getGuiScaledWidth();
        anchorY = (1 - (ny * 0.5f + 0.5f)) * mc.getWindow().getGuiScaledHeight();
    }

    /** The world going dark: from the edges in first, then all of it. */
    private static void dark(int w, int h, float d) {
        Matrix4f projBefore = RenderSystem.getProjectionMatrix();
        VertexSorting sortBefore = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -1, 1), VertexSorting.ORTHOGRAPHIC_Z);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        float mid = Mth.clamp(d * 1.5f - 0.5f, 0, 1), edge = Mth.clamp(d * 2.6f, 0, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(w / 2f, h / 2f, 0).setColor(0, 0, 0, mid);
        int n = 48;
        for (int i = 0; i <= n; i++) {
            float a = i * Mth.TWO_PI / n;
            // out to past the corners, so the ring of the edge colour covers them
            float x = w / 2f + Mth.cos(a) * w * 0.75f, y = h / 2f + Mth.sin(a) * h * 0.75f;
            b.addVertex(x, y, 0).setColor(0, 0, 0, edge);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projBefore, sortBefore);
    }

    private static void makeWhite() {
        if (madeWhite) return;
        madeWhite = true;
        NativeImage img = new NativeImage(4, 4, false);
        img.fillRect(0, 0, 4, 4, 0xFFFFFFFF);
        Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(img));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the ink of the yes

    private static final int TENDRILS = 6;

    /** The pool from his feet to hers, the tendrils out of it, and the hat drawn on her head. */
    private static void ink(MultiBufferSource.BufferSource buffers, PoseStack ps, Vec3 cam, Vec3 her, Vec3 him, float s) {
        RenderType type = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        PoseStack.Pose pose = ps.last();
        float t = (float) now();
        float sink = smoother((s - (SNAP + 0.3f)) / 1.4f);

        // the pool: runs out from under him to under her, and stays while the tendrils are up
        float spread = smoother((s - 0.2f) / 1.6f) * (1 - smoother((s - GIFT - 0.4f) / 1.6f));
        if (spread > 0) {
            Vec3 c = him.lerp(her, 0.5 * spread + 0.1);
            double r = (him.distanceTo(her) * 0.5 + 0.9) * spread;
            Vec3 base = new Vec3(c.x, her.y + 0.02, c.z);
            int n = 40;
            for (int i = 0; i < n; i++) {
                float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
                double r0 = r * (1 + 0.07 * Mth.sin(a0 * 5 + t * 0.7f) + 0.04 * Mth.sin(a0 * 3 - t * 0.5f));
                double r1 = r * (1 + 0.07 * Mth.sin(a1 * 5 + t * 0.7f) + 0.04 * Mth.sin(a1 * 3 - t * 0.5f));
                Vec3 p0 = base.add(Mth.cos(a0) * r0, 0, Mth.sin(a0) * r0), p1 = base.add(Mth.cos(a1) * r1, 0, Mth.sin(a1) * r1);
                Vec3 q0 = base.add(Mth.cos(a0) * r0 * 0.86, 0, Mth.sin(a0) * r0 * 0.86), q1 = base.add(Mth.cos(a1) * r1 * 0.86, 0, Mth.sin(a1) * r1 * 0.86);
                // a dark middle, a dull red sheen at the rim
                quad(vc, pose, cam, base, base, q1, q0, 0x120207, 0x120207, 0x2A050C, 0x2A050C, 0.96f);
                quad(vc, pose, cam, q0, q1, p1, p0, 0x2A050C, 0x2A050C, 0x5C0B16, 0x5C0B16, 0.9f);
            }
        }

        // the tendrils: up out of the pool round her, curling in over her head, then down again once the hat is on
        Vec3 head = her.add(0, 1.85, 0);
        for (int i = 0; i < TENDRILS; i++) {
            float start = 0.9f + i * 0.17f;
            float grow = smoother((s - start) / 1.7f) * (1 - sink);
            if (grow <= 0.01f) continue;
            float a = i * Mth.TWO_PI / TENDRILS + 0.4f;
            Vec3 root = her.add(Mth.cos(a) * 0.95, 0.02, Mth.sin(a) * 0.95);
            float sway = Mth.sin(t * 0.9f + i * 1.3f) * 0.12f;
            Vec3 c1 = her.add(Mth.cos(a + 0.6f) * (1.1 + sway), 1.1, Mth.sin(a + 0.6f) * (1.1 + sway));
            Vec3 c2 = her.add(Mth.cos(a + 1.3f) * (0.75 - sway), 2.25 + sway, Mth.sin(a + 1.3f) * (0.75 - sway));
            // towards her hat while it is there to take, then to where the new one goes
            Vec3 tip = head.add(Mth.cos(a + 2.1f) * 0.22, 0.25 + 0.1 * Mth.sin(t * 1.1f + i), Mth.sin(a + 2.1f) * 0.22);
            tendril(vc, pose, cam, root, c1, c2, tip, grow, 0.085f);
        }

        // the Brimhat's Hat, drawn onto her head stroke by stroke; the brim snaps shut, and the strokes fade into the hat
        if (s > STROKES) hatStrokes(vc, pose, cam, her, s, t);
        buffers.endBatch(type);
    }

    /** One tendril along a curve, drawn to {@code grow} of its length: thick and black at the root, thin and red at the tip. */
    private static void tendril(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float grow, float width) {
        int n = 22;
        List<Vec3> pts = new ArrayList<>();
        for (int i = 0; i <= n; i++) pts.add(bezier(p0, p1, p2, p3, grow * i / (float) n));
        ribbon(vc, pose, cam, pts, width, 0.012f, 0x0E0205, 0x8C1222, 0.95f);
    }

    /** A strip along points, turned to the camera, from {@code w0} wide and {@code c0} to {@code w1} and {@code c1}. */
    private static void ribbon(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, List<Vec3> pts, float w0, float w1, int c0, int c1, float alpha) {
        int n = pts.size() - 1;
        if (n < 1) return;
        Vec3 prevL = null, prevR = null;
        int prevC = c0;
        for (int i = 0; i <= n; i++) {
            Vec3 p = pts.get(i);
            Vec3 tan = pts.get(Math.min(n, i + 1)).subtract(pts.get(Math.max(0, i - 1)));
            if (tan.lengthSqr() < 1e-10) tan = new Vec3(0, 1, 0);
            Vec3 side = tan.cross(cam.subtract(p));
            if (side.lengthSqr() < 1e-10) side = new Vec3(1, 0, 0);
            float k = i / (float) n;
            side = side.normalize().scale(Mth.lerp(k, w0, w1) / 2);
            int c = lerpColour(c0, c1, k);
            Vec3 l = p.add(side), r = p.subtract(side);
            if (prevL != null) quad(vc, pose, cam, prevL, prevR, r, l, prevC, prevC, c, c, alpha);
            prevL = l;
            prevR = r;
            prevC = c;
        }
    }

    /** The outline of the Brimhat's Hat round her head: the brim, the two sides of the crown, its hook. */
    private static void hatStrokes(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 her, float s, float t) {
        Minecraft mc = Minecraft.getInstance();
        float yaw = -mc.player.yBodyRot * Mth.DEG_TO_RAD;
        double cy = her.y + 1.86;
        float fade = 1 - smoother((s - SNAP) / 0.9f);
        if (fade <= 0) return;
        // the brim: wide while it is drawn, snapping in to the hat's own with a spring at the click
        float snap = s < SNAP ? 0 : spring((s - SNAP) / 0.6f);
        double brim = Mth.lerp(snap, 0.62, 0.44);
        float k0 = seg(s, STROKES, STROKES + 1.0f), k1 = seg(s, STROKES + 0.9f, STROKES + 1.6f),
                k2 = seg(s, STROKES + 1.3f, STROKES + 2.0f), k3 = seg(s, STROKES + 1.8f, STROKES + 2.5f);
        List<Vec3> ring = new ArrayList<>();
        int n = 40;
        for (int i = 0; i <= n * k0; i++) {
            float a = i * Mth.TWO_PI / n;
            double wob = 0.012 * Mth.sin(a * 3 + t * 0.8f);
            ring.add(local(her, yaw, Mth.cos(a) * (brim + wob), cy - her.y + 0.02 * Mth.sin(a * 2), Mth.sin(a) * (brim + wob) * 0.92));
        }
        int ink = BRIGHT_BLOOD;
        ribbon(vc, pose, cam, ring, 0.035f, 0.03f, ink, ink, 0.95f * fade);
        // the crown, a cone leaning back that curls over into a hook at the top
        Vec3 tipBack = local(her, yaw, 0, 0.62 + 1.86, -0.18);
        List<Vec3> left = arc(local(her, yaw, -0.25, 1.88, 0.02), local(her, yaw, -0.16, 2.2, -0.04), tipBack, k1);
        List<Vec3> right = arc(local(her, yaw, 0.25, 1.88, 0.02), local(her, yaw, 0.15, 2.22, -0.06), tipBack, k2);
        List<Vec3> hook = arc(tipBack, local(her, yaw, 0, 2.62, -0.42), local(her, yaw, 0, 2.38, -0.4), k3);
        ribbon(vc, pose, cam, left, 0.032f, 0.022f, ink, ink, 0.95f * fade);
        ribbon(vc, pose, cam, right, 0.032f, 0.022f, ink, ink, 0.95f * fade);
        ribbon(vc, pose, cam, hook, 0.024f, 0.012f, ink, ink, 0.95f * fade);
        // the nib: a bright drop where the line is being drawn
        Vec3 nib = k3 > 0 ? last(hook) : k2 > 0 ? last(right) : k1 > 0 ? last(left) : ring.isEmpty() ? null : last(ring);
        if (nib != null && s < SNAP) {
            List<Vec3> dot = List.of(nib.add(0, -0.025, 0), nib.add(0, 0.025, 0));
            ribbon(vc, pose, cam, dot, 0.06f, 0.06f, 0xE0405A, 0xE0405A, 0.9f);
        }
    }

    private static Vec3 last(List<Vec3> l) {
        return l.get(l.size() - 1);
    }

    private static List<Vec3> arc(Vec3 a, Vec3 c, Vec3 b, float k) {
        List<Vec3> out = new ArrayList<>();
        if (k <= 0) return out;
        int n = 16;
        for (int i = 0; i <= n; i++) {
            float u = k * i / n;
            out.add(a.scale((1 - u) * (1 - u)).add(c.scale(2 * u * (1 - u))).add(b.scale(u * u)));
        }
        return out;
    }

    /** A point in her frame (x across, y up, z the way she faces) in the world. */
    private static Vec3 local(Vec3 her, float yaw, double x, double y, double z) {
        double c = Math.cos(yaw), sn = Math.sin(yaw);
        return her.add(x * c + z * sn, y, -x * sn + z * c);
    }

    /** Her own hat: lifted off by the tendrils, turning slowly as it goes up, coming apart into the dark. */
    private static void oldHatGoing(Minecraft mc, MultiBufferSource.BufferSource buffers, PoseStack ps, Vec3 cam, Vec3 her, float s) {
        if (oldHat.isEmpty() || s < 2.4f || s > 4.4f) return;
        float k = smoother((s - 2.4f) / 1.9f);
        double y = 1.95 + 1.1 * k;
        float size = 0.75f * (1 - smoother((s - 3.0f) / 1.3f));
        if (size <= 0.01f) return;
        ps.pushPose();
        ps.translate(her.x - cam.x, her.y + y - cam.y, her.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(-mc.player.yBodyRot + 70 * k * k));
        ps.mulPose(Axis.ZP.rotationDegrees(18 * k));
        ps.scale(size, size, size);
        int light = LightTexture.pack((int) (15 * (1 - k * 0.8f)), (int) (15 * (1 - k * 0.8f)));
        mc.getItemRenderer().renderStatic(oldHat, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, 0);
        ps.popPose();
        buffers.endBatch();
        // it unravels: threads of ink run down from it
        RenderType type = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer vc = buffers.getBuffer(type);
        float u = seg(s, 3.0f, 4.3f);
        for (int i = 0; i < 4 && u > 0; i++) {
            float a = i * Mth.HALF_PI + s;
            List<Vec3> thread = new ArrayList<>();
            for (int j = 0; j <= 10; j++) {
                float f = j / 10f * u;
                thread.add(her.add(Mth.cos(a + f * 3) * (0.2 + 0.3 * f), y - f * 1.3, Mth.sin(a + f * 3) * (0.2 + 0.3 * f)));
            }
            ribbon(vc, ps.last(), cam, thread, 0.03f, 0.008f, 0x8C1222, 0x2A050C, 0.85f * (1 - smoother((s - 3.9f) / 0.5f)));
        }
        buffers.endBatch(type);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             int ca, int cb, int cc, int cd, float alpha) {
        vertex(vc, pose, cam, a, ca, alpha);
        vertex(vc, pose, cam, b, cb, alpha);
        vertex(vc, pose, cam, c, cc, alpha);
        vertex(vc, pose, cam, d, cd, alpha);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 cam, Vec3 p, int rgb, float alpha) {
        vc.addVertex(pose, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z))
                .setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, Mth.clamp(alpha, 0, 1))
                .setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the words

    private static String lineKey() {
        float s = stageT();
        return switch (stage) {
            case Recruitment.ASK -> "recruit.witchsatelier.ask";
            case Recruitment.ASK_AGAIN -> "recruit.witchsatelier.ask_again";
            case Recruitment.REFUSED -> s < 4.4f ? "recruit.witchsatelier.not_ready" : null;
            case Recruitment.BINDING -> s > 0.3f && s < 3.8f ? "recruit.witchsatelier.bind" : s > GIFT && s < GIFT + 3.0f ? "recruit.witchsatelier.welcome" : null;
            default -> null;
        };
    }

    /** When the line came up, in seconds of the stage. */
    private static float lineAt() {
        return stage == Recruitment.BINDING && stageT() > GIFT ? GIFT : stage == Recruitment.BINDING ? 0.3f : 0.25f;
    }

    /** When the answers come up: once the line has come up. */
    private static float choicesAt() {
        String key = lineKey();
        int len = key == null ? 0 : Component.translatable(key).getString().length();
        return lineAt() + Math.max(0.8f, (look == 3 ? WRITE : APPEAR) * len) + 0.4f;
    }

    /** Seconds a letter waits after the one before: as they come up (1, 2), as the pen writes (3). */
    private static final float APPEAR = 0.028f, WRITE = 0.05f;

    /** Which answer the mouse is over, or the keys have picked; -1 for none. */
    private static int hovered = -1;
    /** The answers' boxes on the screen last frame: x0, y0, x1, y1 each. */
    private static final float[][] boxes = new float[2][4];

    static void drawWords(GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (!running) return;
        Font font = mc.font;
        float dk = darkness();
        if (dk < 0.75f) return;
        float fadeAll = Mth.clamp((dk - 0.75f) / 0.25f, 0, 1);
        int w = g.guiWidth(), h = g.guiHeight();
        float cx = anchorX >= 0 && stage != Recruitment.BINDING ? Mth.clamp(anchorX, w * 0.3f, w * 0.7f) : w / 2f;
        float top = stage == Recruitment.BINDING ? h * 0.8f : Mth.clamp((anchorY >= 0 ? anchorY : h * 0.7f) + 6, h * 0.56f, h * 0.8f);
        String key = lineKey();
        float s = stageT();
        float bottom = top;
        if (key != null) {
            String text = Component.translatable(key).getString();
            float since = s - lineAt();
            float out = stage == Recruitment.REFUSED ? 1 - smoother((s - 3.6f) / 0.8f)
                    : stage == Recruitment.BINDING ? 1 - smoother((s - (lineAt() == GIFT ? GIFT + 2.4f : 3.2f)) / 0.6f)
                    : answered ? 1 - smoother((float) (now() - answeredAt()) / 0.4f) : 1;
            bottom = switch (look) {
                case 2 -> ribbonLine(g, font, text, cx, top, since, fadeAll * out);
                case 3 -> writtenLine(g, font, text, cx, top, since, fadeAll * out);
                default -> blockLine(g, font, text, cx, top, since, fadeAll * out);
            };
        }
        hovered = -1;
        if (choosing() || (frozen >= 0 && (stage == Recruitment.ASK || stage == Recruitment.ASK_AGAIN) && s > choicesAt())) {
            float since = s - choicesAt();
            float y = bottom + 14;
            float gap = 46;
            String yes = Component.translatable("recruit.witchsatelier.yes").getString(), no = Component.translatable("recruit.witchsatelier.no").getString();
            for (int i = 0; i < 2; i++) {
                float x = cx + (i == 0 ? -gap : gap);
                float[] bx = boxes[i];
                float scale = 1.7f;
                float tw = font.width(i == 0 ? yes : no) * scale;
                bx[0] = x - tw / 2 - 8; bx[1] = y - 4; bx[2] = x + tw / 2 + 8; bx[3] = y + 9 * scale + 4;
                if (mouseX >= bx[0] && mouseX <= bx[2] && mouseY >= bx[1] && mouseY <= bx[3]) hovered = i;
            }
            if (hovered < 0) hovered = picked;
            for (int i = 0; i < 2; i++) {
                float x = cx + (i == 0 ? -gap : gap);
                choice(g, font, i == 0 ? yes : no, x, y, since - i * 0.12f, fadeAll, lit[i], i);
            }
        }
    }

    private static double answeredAt;

    private static double answeredAt() {
        return answeredAt;
    }

    /** 1: a block of lines centred under him, the letters coming up one after another. */
    private static float blockLine(GuiGraphics g, Font font, String text, float cx, float top, float since, float alpha) {
        float scale = 1.45f;
        List<String> lines = wrap(font, text, (int) (g.guiWidth() * 0.6f / scale));
        float y = top;
        int idx = 0;
        for (String line : lines) {
            float x = cx - font.width(line) * scale / 2;
            for (int i = 0; i < line.length(); i++) {
                String ch = String.valueOf(line.charAt(i));
                float a = smoother((since - idx * APPEAR) / 0.4f);
                float drop = (1 - a) * -3;
                letter(g, font, ch, x, y + drop * scale, scale, idx, alpha * a, Style.EMPTY);
                x += font.width(ch) * scale;
                idx++;
            }
            idx++;
            y += 11 * scale;
        }
        return y;
    }

    /** 2: the words laid along a ribbon that curves under him like a smile, swaying slowly. */
    private static float ribbonLine(GuiGraphics g, Font font, String text, float cx, float top, float since, float alpha) {
        float scale = 1.45f;
        List<String> lines = wrap(font, text, (int) (g.guiWidth() * 0.66f / scale));
        float y = top;
        int idx = 0;
        float t = (float) now();
        for (String line : lines) {
            float width = font.width(line) * scale;
            float radius = Math.max(width * 1.35f, 170) * (1 + 0.025f * Mth.sin(t * 0.6f + y * 0.05f));
            float s = -width / 2;
            for (int i = 0; i < line.length(); i++) {
                String ch = String.valueOf(line.charAt(i));
                float cw = font.width(ch) * scale;
                float theta = (s + cw / 2) / radius;
                float px = cx + Mth.sin(theta) * radius - cw / 2;
                float py = y + (1 - Mth.cos(theta)) * radius * 0.9f;
                float a = smoother((since - idx * APPEAR) / 0.45f);
                g.pose().pushPose();
                g.pose().translate(px + cw / 2, py + 4.5f * scale, 0);
                g.pose().mulPose(Axis.ZP.rotation(-theta * 0.9f));
                g.pose().translate(-(px + cw / 2), -(py + 4.5f * scale), 0);
                letter(g, font, ch, px, py + (1 - a) * -4, scale, idx, alpha * a, Style.EMPTY);
                g.pose().popPose();
                s += cw;
                idx++;
            }
            idx++;
            y += 13 * scale + (1 - Mth.cos(width / 2 / radius)) * radius * 0.5f;
        }
        return y;
    }

    /** 3: a thin pen line that writes itself from the left, a red drop at the nib. */
    private static float writtenLine(GuiGraphics g, Font font, String text, float cx, float top, float since, float alpha) {
        float scale = 1.5f;
        Style pen = Style.EMPTY.withFont(UNIFORM);
        List<String> lines = wrapStyled(font, text, (int) (g.guiWidth() * 0.6f / scale), pen);
        float widest = 0;
        for (String l : lines) widest = Math.max(widest, font.width(Component.literal(l).withStyle(pen)) * scale);
        float x0 = cx - widest / 2;
        float y = top;
        int idx = 0;
        float nibX = -1, nibY = 0;
        for (String line : lines) {
            float x = x0;
            for (int i = 0; i < line.length(); i++) {
                String ch = String.valueOf(line.charAt(i));
                float cw = font.width(Component.literal(ch).withStyle(pen)) * scale;
                float k = Mth.clamp((since - idx * WRITE) / 0.09f, 0, 1);
                if (k > 0) {
                    // the letter widens from its left edge as the nib goes over it
                    g.pose().pushPose();
                    g.pose().translate(x, 0, 0);
                    g.pose().scale(Math.max(0.01f, k), 1, 1);
                    g.pose().translate(-x, 0, 0);
                    letter(g, font, ch, x, y, scale, idx, alpha * Math.min(1, k * 1.6f), pen);
                    g.pose().popPose();
                    if (k < 1) {
                        nibX = x + cw * k;
                        nibY = y + 7 * scale;
                    }
                }
                x += cw;
                idx++;
            }
            idx++;
            y += 11 * scale;
        }
        if (nibX >= 0 && alpha > 0.05f) {
            float bob = Mth.sin((float) now() * 6) * 0.6f;
            g.fill((int) nibX - 1, (int) (nibY + bob) - 1, (int) nibX + 2, (int) (nibY + bob) + 2, argb(BRIGHT_BLOOD, alpha));
        }
        return y;
    }

    /** One answer: pale and still until it is picked; then it lifts, brightens, and an ink line runs in under it. */
    private static void choice(GuiGraphics g, Font font, String word, float cx, float y, float since, float alpha, float lit, int seed) {
        float scale = 1.7f;
        float a = smoother(since / 0.5f) * alpha;
        if (a <= 0.02f) return;
        float tw = font.width(word) * scale;
        float x = cx - tw / 2;
        float lift = -1.5f * lit;
        float bright = 0.62f + 0.38f * lit;
        for (int i = 0; i < word.length(); i++) {
            String ch = String.valueOf(word.charAt(i));
            letter(g, font, ch, x, y + lift, scale, 40 + seed * 7 + i, a * bright, Style.EMPTY);
            x += font.width(ch) * scale;
        }
        if (lit > 0.02f) {
            // the underline, drawn from the left and wavering a little as ink does
            float len = tw * smoother(lit) + 6 * lit;
            float ux = cx - tw / 2 - 3;
            float uy = y + 9.5f * scale + 1;
            float t = (float) now();
            for (float u = 0; u < len; u += 1) {
                float wy = Mth.sin(u * 0.15f + t * 1.4f) * 0.7f;
                g.fill((int) (ux + u), (int) (uy + wy), (int) (ux + u + 1), (int) (uy + wy) + 1, argb(BRIGHT_BLOOD, a * lit));
            }
        }
    }

    /** A letter in the wavering hand: drifting a little about its place and leaning, slowly; a blood-red bleed under the pale ink. */
    private static void letter(GuiGraphics g, Font font, String ch, float x, float y, float scale, int i, float alpha, Style style) {
        if (alpha < 0.02f || ch.equals(" ")) return;
        float t = (float) now();
        float dx = 0.45f * Mth.sin(t * 1.05f + i * 0.9f) + 0.2f * Mth.sin(t * 0.43f + i * 2.3f);
        float dy = 0.55f * Mth.sin(t * 0.8f + i * 1.37f + 2) + 0.2f * Mth.sin(t * 0.37f + i * 0.7f);
        float lean = 2.4f * Mth.sin(t * 0.7f + i * 0.61f);
        float cw = font.width(Component.literal(ch).withStyle(style));
        g.pose().pushPose();
        g.pose().translate(x + dx * scale, y + dy * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.pose().translate(cw / 2f, 4.5f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(lean));
        g.pose().translate(-cw / 2f, -4.5f, 0);
        Component c = Component.literal(ch).withStyle(style);
        g.drawString(font, c, 0, 1, argb(BLOOD, alpha * 0.85f), false);
        g.pose().translate(0.35f, 0.6f, 0);
        g.drawString(font, c, 0, 1, argb(BLOOD, alpha * 0.4f), false);
        g.pose().translate(-0.35f, -0.6f, 0.1f);
        g.drawString(font, c, 0, 0, argb(IVORY, alpha), false);
        g.pose().popPose();
    }

    private static int argb(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255), 5, 255);
        return a << 24 | rgb & 0xFFFFFF;
    }

    private static List<String> wrap(Font font, String text, int width) {
        return wrapStyled(font, text, width, Style.EMPTY);
    }

    private static List<String> wrapStyled(Font font, String text, int width, Style style) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && font.width(Component.literal(next).withStyle(style)) > width) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else line = new StringBuilder(next);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** The screen of the scene: nothing of its own but the words and the answers, and it keeps the keys and the mouse. */
    static final class Words extends Screen {
        Words() {
            super(Component.translatable("recruit.witchsatelier.title"));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            drawWords(g, mouseX, mouseY);
            if (!running) onClose();
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (button != 0 || !choosing()) return false;
            for (int i = 0; i < 2; i++) {
                float[] b = boxes[i];
                if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) {
                    pick(i == 0);
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (!choosing()) return true;
            switch (key) {
                case GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_1 -> pick(true);
                case GLFW.GLFW_KEY_N, GLFW.GLFW_KEY_2 -> pick(false);
                case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> picked = 0;
                case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> picked = 1;
                case GLFW.GLFW_KEY_TAB -> picked = picked == 0 ? 1 : 0;
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> { if (picked >= 0) pick(picked == 0); }
                default -> {}
            }
            return true;
        }

        private static void pick(boolean yes) {
            answeredAt = now();
            choose(yes);
        }
    }

    /** For still shots of the yes: the hat she had on, to be seen going. */
    public static void debugOldHat(ItemStack hat) {
        oldHat = hat;
    }

    /** For the harness: picks an answer as the keys would. */
    public static void debugPick(int which) {
        picked = which;
    }

    /** For the harness: answers as a click would. */
    public static void debugAnswer(boolean yes) {
        answeredAt = now();
        choose(yes);
    }

    /** For still shots: the scene at this stage, {@code sceneT} seconds in and {@code stageT} into the stage, the clock stopped. */
    public static void debugShow(int brimhat, int atStage, float sceneSeconds, float stageSeconds) {
        frozen = -1;
        if (!running || stage != atStage) play(brimhat, atStage);
        frozen = 10_000;
        sceneStart = frozen - sceneSeconds;
        stageStart = frozen - stageSeconds;
        lastCue = stageSeconds;
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** The low hum under the scene, as loud as the dark is deep. */
    static final class Hum extends AbstractTickableSoundInstance {
        Hum() {
            super(SoundEvents.AMBIENT_SOUL_SAND_VALLEY_LOOP.value(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.05f;
            pitch = 0.55f;
        }

        @Override
        public void tick() {
            if (!running) {
                stop();
                return;
            }
            volume = Math.max(0.05f, 0.9f * darkness());
        }

        void end() {
            stop();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    static float seg(float t, float a, float b) {
        return Mth.clamp((t - a) / (b - a), 0, 1);
    }

    static float smoother(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    /** 0 to 1 with a soft overshoot, as a spring settles. */
    static float spring(float x) {
        x = Mth.clamp(x, 0, 1);
        return 1 - (float) (Math.exp(-6 * x) * Math.cos(9 * x));
    }

    private static Vec3 bezier(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u) {
        float v = 1 - u;
        return a.scale(v * v * v).add(b.scale(3 * v * v * u)).add(c.scale(3 * v * u * u)).add(d.scale(u * u * u));
    }

    private static int lerpColour(int a, int b, float k) {
        int r = (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255), bl = (int) Mth.lerp(k, a & 255, b & 255);
        return r << 16 | g << 8 | bl;
    }
}
