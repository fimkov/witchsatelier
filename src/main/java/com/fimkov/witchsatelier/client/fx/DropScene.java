package com.fimkov.witchsatelier.client.fx;

import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import net.neoforged.neoforge.client.event.ViewportEvent;
import com.fimkov.witchsatelier.client.StrangerRenderer;
import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.PenBenchScreen;
import com.fimkov.witchsatelier.client.QuireMenuScreen;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;


/**
 * What the one he comes to never knows of. The end of the city goes on round her as everybody sees it; her eyes fall shut, we come out
 * of them and see her tip over and hang there on her back, limp, slowly turning. The Stranger comes walking over the air, stops beside
 * her, bends over her, and from under his brim one dark drop falls on her. He straightens up, turns and walks away, and it gets dark.
 * It is all in the game's own world, on the clock of the whole end ({@link LabyrinthEnd}); {@link DropBody} is she.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds from the first: he sets out; is there; bends over her; it lets go; touches her; he goes; it gets dark. */
    private static final float SETS_OUT = 1.6f, THERE = 8.6f, BENDS = 9.7f, GATHERS = 11.6f, LETS_GO = 13.7f, MEETS = (LabyrinthEnd.MEETS - LabyrinthEnd.DROP) / 20f, GOES = 15.1f, ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;
    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final int DARK = 0x17131C;
    private static final int GLINT = 0x7E8794;

    private static boolean running, drawing;
    /** Whether her hands have been still since she may cut it short: what was held down before asks for nothing. When she asked last. */
    private static boolean still;
    private static float asked;
    private static StrangerEntity him;
    private static DropBody body;
    private static int heard;
    /** Which way she looked when it began. */
    private static float yaw, pitch;
    /** Her face, from her middle. */
    private static final Vector3f face = new Vector3f();
    /** The edge of his brim over her as he was drawn last, and where it was when the drop let go; from her middle. */
    private static final Vector3f brim = new Vector3f(), hung = new Vector3f();

    static void init(IEventBus game) {
        // she hears nothing of what still goes on out there
        game.addListener(EventPriority.HIGHEST, (PlaySoundEvent e) -> {
            if (directing() && e.getSound() != null && !e.getSound().isRelative()) e.setSound(null);
        });
        // she is drawn here, and nobody else is there
        game.addListener(EventPriority.HIGHEST, (RenderPlayerEvent.Pre e) -> { if (directing() && !drawing) e.setCanceled(true); });
        game.addListener(EventPriority.HIGHEST, (RenderLivingEvent.Pre<?, ?> e) -> { if (directing() && e.getEntity() instanceof LabyrinthDragonEntity d && d.distanceToSqr(Minecraft.getInstance().player) < 2500) e.setCanceled(true); });
        game.addListener((ViewportEvent.ComputeFov e) -> { if (directing()) e.setFOV(Mth.lerp(up(s(), 0, 2.6f), e.getFOV(), 55)); });
        game.addListener((MovementInputUpdateEvent e) -> {
            if (!running) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        game.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (!running) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            // the server's clock may be behind hers and let it pass: a little later she can ask again
            if (!still || s() < asked + 1) return;
            asked = s();
            PacketDistributor.sendToServer(new LabyrinthPayloads.Hurry());
        });
        // she is senseless: nothing she carries is to be seen meanwhile, not even by looking into her own bags
        game.addListener(EventPriority.LOWEST, (ScreenEvent.Opening e) -> {
            if (!running || !bags(e.getNewScreen())) return;
            e.setCanceled(true);
            Minecraft.getInstance().execute(DropScene::shutBags);
        });
    }

    /** Whether that screen shows what she carries or draws with; the menu, the chat and whatever else is not hers stay. */
    private static boolean bags(Screen s) {
        return s instanceof AbstractContainerScreen<?> || s instanceof PageScreen || s instanceof QuireMenuScreen || s instanceof PenBenchScreen;
    }

    private static void shutBags() {
        Minecraft mc = Minecraft.getInstance();
        if (!running || mc.player == null) return;
        if (bags(mc.screen) && !(mc.screen instanceof AbstractContainerScreen<?>)) mc.screen.onClose();
        if (bags(mc.screen) || mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
    }

    /** In the seconds before, so that nothing halts when it begins. */
    static void prepare(LocalPlayer p) {
        if (him != null) return;
        DropBody.shutEyes(p);
        body = new DropBody(DropScene::lies);
        him = ModEntities.STRANGER.get().create(p.level());
        if (him != null) him.debugSeat(StrangerEntity.STANDING, false);
    }

    static void play(LocalPlayer p) {
        prepare(p);
        running = true;
        still = false;
        asked = -9;
        heard = 0;
        yaw = p.getYRot();
        pitch = p.getXRot();
        shutBags();
    }

    static void finish() {
        running = false;
        him = null;
        body = null;
        DropBody.forget();
    }

    public static boolean running() {
        return running;
    }

    /** Whether we have left her eyes. */
    public static boolean directing() {
        return running && s() >= 0;
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    private static float s() {
        return LabyrinthFall.seconds(partial()) - LabyrinthEnd.DROP / 20f;
    }

    private static float up(float s, float a, float b) {
        return LabyrinthFall.up(s, a, b);
    }

    /** From 0 to 1 past it and back: a weight on a spring. */
    private static float swing(float u, float fast, float dull) {
        return u <= 0 ? 0 : 1 - (float) Math.exp(-dull * u) * (Mth.cos(fast * u) + dull / fast * Mth.sin(fast * u));
    }

    /** Black over everything, for {@link LabyrinthFall}: her lids that droop twice, and the end. */
    static float black(float t) {
        float s = t - LabyrinthEnd.DROP / 20f;
        return Math.max(Math.max(0.55f * up(s, -2.4f, -1.9f) * (1 - up(s, -1.7f, -1.1f)), up(s, -0.7f, -0.05f) * (1 - up(s, 0.15f, 1.0f))), up(s, ENDS - 0.9f, ENDS - 0.1f));
    }

    static void tick(float t) {
        if (!running) return;
        if (him != null) him.tickCount++;
        float s = t - LabyrinthEnd.DROP / 20f;
        var o = Minecraft.getInstance().options;
        if (s * 20 >= LabyrinthEnd.HURRY - LabyrinthEnd.DROP && !o.keyAttack.isDown() && !o.keyUse.isDown() && !o.keyPickItem.isDown()) still = true;
        float[] at = {0.1f, 0.6f, 5.6f, 6.5f, 7.3f, 8.2f, BENDS + 0.1f, LETS_GO, MEETS, GOES + 0.1f};
        for (; heard < at.length && s >= at[heard]; heard++) switch (heard) {
            case 0 -> RecruitScene.ui(ModSounds.ELEMENT_WIND.get(), 0.5f, 0.30f);
            case 1 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.45f);
            case 2, 3, 4, 5 -> RecruitScene.ui(SoundEvents.WOOL_STEP, 0.7f, 0.08f + 0.05f * (heard - 2));
            case 6 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.75f, 0.60f);
            case 7 -> RecruitScene.ui(ModSounds.ELEMENT_WIND.get(), 0.5f, 0.15f);
            case 8 -> RecruitScene.ui(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.7f, 0.9f);
            default -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.50f);
        }
    }

    // ------------------------------------------------------------------------------------------------ the camera

    /** Where all of it is: the middle of her. Its z is the way she looked, its x is to her left, where we go; he comes from the right. */
    private static Vec3 middle() {
        return Minecraft.getInstance().player.getPosition(partial()).add(0, 0.9, 0);
    }

    private static Vector3f turned(Vector3f v) {
        return v.rotateY(-yaw * Mth.DEG_TO_RAD);
    }

    /** When, where we are, and what we look at. */
    private static final float[][] WAY = {
            {0, 1.2f, 0.75f, -1.1f, 0, 0.3f, 0},
            {2.8f, 4.3f, 1.15f, 1.3f, -0.3f, 0.05f, 0},
            {6.0f, 4.2f, 0.95f, 0.5f, -0.6f, 0.15f, 0},
            {9.2f, 3.5f, 0.95f, 0.1f, -0.4f, 0.40f, -0.25f},
            {11.6f, 2.4f, 0.95f, -0.35f, -0.15f, 0.52f, -0.55f},
            {13.8f, 1.75f, 0.90f, -0.45f, -0.05f, 0.50f, -0.68f},
            {15.2f, 2.5f, 1.05f, -0.1f, -0.2f, 0.40f, -0.45f},
            {17.4f, 4.2f, 1.7f, 0.9f, -0.5f, 0.1f, 0}};

    private static float way(float s, int c) {
        int i = 0;
        while (i < WAY.length - 2 && s > WAY[i + 1][0]) i++;
        float[] a = WAY[Math.max(0, i - 1)], b = WAY[i], d = WAY[i + 1], e = WAY[Math.min(WAY.length - 1, i + 2)];
        float h = d[0] - b[0], k = Mth.clamp((s - b[0]) / h, 0, 1), m0 = (d[c] - a[c]) / (d[0] - a[0]) * h, m1 = (e[c] - b[c]) / (e[0] - b[0]) * h;
        float k2 = k * k, k3 = k2 * k;
        return (2 * k3 - 3 * k2 + 1) * b[c] + (k3 - 2 * k2 + k) * m0 + (3 * k2 - 2 * k3) * d[c] + (k3 - k2) * m1;
    }

    /** Out of her eyes and to her side, all in one. */
    public static Vec3 cameraAt() {
        float s = s(), k = up(s, 0, 2.6f);
        Vec3 eyes = Minecraft.getInstance().player.getEyePosition(partial());
        return eyes.lerp(middle().add(new Vec3(turned(new Vector3f(way(s, 1), way(s, 2), way(s, 3))))), k);
    }

    private static Vec3 look() {
        float s = s();
        Vec3 to = middle().add(new Vec3(turned(new Vector3f(way(s, 4), way(s, 5), way(s, 6))))).subtract(cameraAt());
        return Vec3.directionFromRotation(pitch, yaw).lerp(to.normalize(), up(s, 0, 1.8f));
    }

    public static float cameraYaw() {
        Vec3 d = look();
        return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
    }

    public static float cameraPitch() {
        Vec3 d = look();
        return (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
    }

    // ------------------------------------------------------------------------------------------------ the two of them

    /** She tips over backwards as her senses go, a little too far, and then hangs there turning slowly; where the drop strikes she gives way. */
    private static void lies(float s, Vector3f place, Quaternionf turn) {
        float over = swing(s - 0.3f, 1.35f, 1.15f), hit = s - MEETS, sink = hit > 0 ? 0.07f * (float) Math.exp(-1.5f * hit) * Mth.sin(3.2f * hit) : 0;
        place.set(0, 0.07f * Mth.sin(s * 0.9f) * over - sink, 0);
        turn.rotationY((9 * Mth.sin(s * 0.38f)) * over * Mth.DEG_TO_RAD).rotateZ(8 * Mth.sin(s * 0.62f + 0.6f) * over * Mth.DEG_TO_RAD).rotateX((-94 * over + 6 * Mth.sin(s * 0.75f) * over) * Mth.DEG_TO_RAD);
    }

    /** How far off he is: he walks up evenly and slows down at the end; and away again. */
    private static float off(float s) {
        float u = Mth.clamp((s - SETS_OUT) / (THERE - SETS_OUT), 0, 1), g = Math.max(0, s - GOES - 0.5f);
        return 13.5f * (1 - u) * (1 - u) * (1 + 0.6f * u) + 1.9f * g * g / (g + 0.6f);
    }

    private static float hisYaw(float s) {
        return yaw - 90 + 170 * up(s, GOES, GOES + 1.1f);
    }

    /** Where his feet are: on nothing, beside her. */
    private static Vector3f his(float s) {
        float d = off(s);
        return new Vector3f(-0.66f - d, -0.26f + 0.02f * Mth.sin(s * 1.1f), -0.68f + 0.12f * d);
    }

    /** Asked by his model while it is set: how he holds himself here; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), breath = Mth.sin(s * 1.3f), later = Mth.sin(s * 1.3f - 0.9f);
        // his steps go by the way he has made
        float pace = Mth.clamp((off(s - 0.05f) - off(s + 0.05f)) * 10 / 2.2f, -1, 1), step = off(s) * 2.9f, a = Mth.sin(step) * Math.abs(pace), b = Mth.sin(step + 0.5f) * Math.abs(pace);
        float bend = swing(s - BENDS, 1.9f, 1.7f) * (1 - up(s, GOES - 0.7f, GOES + 0.5f)), arms = swing(s - BENDS - 0.3f, 1.8f, 1.6f) * (1 - up(s, GOES - 0.5f, GOES + 0.6f));
        // before he bends he draws himself up a little, and looks at her with his head on one side
        float draw = up(s, BENDS - 0.5f, BENDS) * (1 - up(s, BENDS, BENDS + 0.4f)), tilt = swing(s - THERE + 0.2f, 1.7f, 1.5f) * (1 - up(s, GOES - 0.6f, GOES + 0.2f));
        return new Lean(0.05f * Math.abs(pace) - 0.07f * draw + 0.62f * bend + 0.012f * breath, 0.05f + 0.22f * tilt + 0.10f * bend + 0.02f * later, 0.05f * b, 0.16f * tilt - 0.10f * bend,
                new float[]{0.50f * a - 0.55f * arms + 0.03f * later, 0, 0.07f + 0.42f * arms + 0.02f * breath}, new float[]{-0.50f * a - 0.40f * arms + 0.03f * breath, 0, -0.07f - 0.46f * arms - 0.02f * later}, -0.62f * a, 0.62f * a);
    }

    /** How far he bows from the hips, nods, turns and tilts his head; both arms' angles; both legs'. */
    public record Lean(float bow, float nod, float turn, float side, float[] right, float[] left, float rightLeg, float leftLeg) {}

    /** His model tells where the front edge of his brim came to be. */
    public static void brim(HumanoidModel<?> m) {
        Vector3f at = new Matrix4f().translation(m.head.x, m.head.y, m.head.z).rotateZYX(m.head.zRot, m.head.yRot, m.head.xRot).transformPosition(new Vector3f(0, -0.6f, -6.2f));
        float k = StrangerRenderer.STATURE / 16;
        brim.set(-at.x * k, (24 - at.y) * k, at.z * k).rotateY((180 - hisYaw(s())) * Mth.DEG_TO_RAD).add(turned(his(s())));
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** Among the bodies of the level, with the view already set. */
    static void draw(RenderLevelStageEvent e) {
        if (!directing() || him == null || body == null || PackDraws.shadow()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        float s = s(), partial = partial();
        Vec3 cam = e.getCamera().getPosition(), middle = middle();
        var buffers = mc.renderBuffers().bufferSource();
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(p, partial);
        boolean shadows = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        drawing = true;
        PoseStack ps = new PoseStack();
        ps.translate(middle.x - cam.x, middle.y - cam.y, middle.z - cam.z);
        try {
            Vector3f his = turned(his(s));
            Vec3 at = middle.add(his.x, his.y, his.z);
            him.setPos(at);
            him.xo = him.xOld = at.x;
            him.yo = him.yOld = at.y;
            him.zo = him.zOld = at.z;
            him.setYRot(hisYaw(s));
            him.yRotO = him.yBodyRot = him.yBodyRotO = him.yHeadRot = him.yHeadRotO = hisYaw(s);
            mc.getEntityRenderDispatcher().render(him, his.x, his.y, his.z, hisYaw(s), partial, ps, buffers, light);
            // not while we are still inside her
            if (cam.distanceTo(p.getEyePosition(partial)) > 0.7) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(-yaw));
                body.draw(p, s, partial, ps, buffers, light);
                ps.popPose();
                face.set(body.face).sub((float) (middle.x - cam.x), (float) (middle.y - cam.y), (float) (middle.z - cam.z));
            }
            drop(s, ps, buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN)), light);
            buffers.endBatch();
        } finally {
            drawing = false;
            mc.options.entityShadows().set(shadows);
        }
    }

    /** It gathers under his brim, grows heavy, lets go, and falls slowly; on her it breaks into a few bits. */
    private static void drop(float s, PoseStack ps, VertexConsumer vc, int light) {
        if (s < GATHERS) return;
        float full = up(s, GATHERS, LETS_GO - 0.3f), w = 0.056f * (float) Math.cbrt(full);
        if (s < LETS_GO) {
            float heavy = up(s, LETS_GO - 0.6f, LETS_GO), tall = w * (1.1f + 0.5f * full + 0.7f * heavy);
            hung.set(brim).add(0, -tall - 0.02f * heavy, 0);
            bead(ps, vc, hung, w * (1 - 0.15f * heavy), tall, light);
            block(ps, vc, new Vector3f(brim).add(0, -tall * 0.2f, 0), w * 0.5f, tall * 0.4f, light);
        } else if (s < MEETS) {
            float k = (s - LETS_GO) / (MEETS - LETS_GO);
            bead(ps, vc, new Vector3f(hung).lerp(face, 0.25f * k + 0.75f * k * k), w * 0.9f, w * (1.8f - 0.4f * k), light);
        } else for (int i = 0; i < 6; i++) {
            float u = s - MEETS, a = i * 1.05f + 0.4f, left = 1 - up(u, 0.25f, 0.6f);
            if (left <= 0) break;
            float v = 0.45f + 0.12f * (i % 3);
            block(ps, vc, new Vector3f(face).add(Mth.cos(a) * v * u, (0.9f + 0.2f * (i % 2)) * u - 2.6f * u * u, Mth.sin(a) * v * u), 0.018f * left, 0.018f * left, light);
        }
    }

    private static final int[][] SIDES = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
    private static final int[][] OUT = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};

    /** The drop, with a glint on the side the camera sees. */
    private static void bead(PoseStack ps, VertexConsumer vc, Vector3f at, float w, float h, int light) {
        block(ps, vc, at, w, h, light);
        Vector3f to = turned(new Vector3f(1, 0, 0.45f)).mul(w * 0.72f);
        block(ps, vc, new Vector3f(at).add(to.x, h * 0.4f, to.z), w * 0.32f, h * 0.26f, light, GLINT);
    }

    private static void block(PoseStack ps, VertexConsumer vc, Vector3f at, float w, float h, int light) {
        block(ps, vc, at, w, h, light, DARK);
    }

    /** A block that wide and tall from its middle. */
    private static void block(PoseStack ps, VertexConsumer vc, Vector3f at, float w, float h, int light, int color) {
        PoseStack.Pose pose = ps.last();
        for (int f = 0; f < 6; f++) for (int c : SIDES[f])
            vc.addVertex(pose, at.x + ((c & 4) == 0 ? -w : w), at.y + ((c & 2) == 0 ? -h : h), at.z + ((c & 1) == 0 ? -w : w)).setColor(0xFF000000 | color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, OUT[f][0], OUT[f][1], OUT[f][2]);
    }

    /** For the harness. */
    static String debugState() {
        return running ? "drop " + s() + " brim " + brim : "";
    }
}
