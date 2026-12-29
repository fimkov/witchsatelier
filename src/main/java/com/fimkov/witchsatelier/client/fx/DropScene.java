package com.fimkov.witchsatelier.client.fx;

import net.neoforged.neoforge.client.event.RenderPlayerEvent;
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
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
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
 * What the one he comes to never knows of. Her eyes fall shut, and we see from outside what they do not: she lies on her back in the open
 * light, limp, the ruins of the city far below. The Stranger comes down to her through the air with his cloak spread, tips over and hangs
 * there head down over her, face to face, and from under his brim one dark drop falls on her. He goes up again as he came, and it gets dark.
 * Three shots: both of them from afar; the two of them close by; her face and the drop.
 * It is all in the game's own world, on the clock of the whole end ({@link LabyrinthEnd}); {@link DropBody} is she.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds from the first: his shadow comes over her; the drop gathers, falls, touches her; it gets dark. */
    private static final float SHADE = 6.5f, GATHERS = 9.4f, LETS_GO = 11.7f, FALLS = 13.1f, MEETS = (LabyrinthEnd.MEETS - LabyrinthEnd.DROP) / 20f, GOES = 15.0f, ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;
    /** Between these he is seen, from where she lies. */
    private static final float HIM = 8.2f, HER = 13.0f;
    /** Whether he is seen at all, or only his shadow. */
    public static boolean shown = true;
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
        game.addListener((ViewportEvent.ComputeFov e) -> { if (directing()) e.setFOV(him(s()) ? 58 : 50); });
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
        return Math.max(Math.max(0.55f * up(s, -2.4f, -1.9f) * (1 - up(s, -1.7f, -1.1f)), up(s, -0.8f, -0.05f) * (1 - up(s, 0.25f, 1.5f))), up(s, ENDS - 0.9f, ENDS - 0.1f));
    }

    static void tick(float t) {
        if (!running) return;
        if (him != null) him.tickCount++;
        float s = t - LabyrinthEnd.DROP / 20f;
        var o = Minecraft.getInstance().options;
        if (s * 20 >= LabyrinthEnd.HURRY - LabyrinthEnd.DROP && !o.keyAttack.isDown() && !o.keyUse.isDown() && !o.keyPickItem.isDown()) still = true;
        float[] at = {0.2f, 1.2f, 3.4f, SHADE, HIM + 0.6f, FALLS, MEETS, GOES + 0.1f};
        for (; heard < at.length && s >= at[heard]; heard++) switch (heard) {
            case 0 -> RecruitScene.ui(ModSounds.ELEMENT_WIND.get(), 0.5f, 0.32f);
            case 1 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.5f, 0.25f);
            case 2 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.55f, 0.45f);
            case 3 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.65f, 0.60f);
            case 4 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.30f);
            case 5 -> RecruitScene.ui(ModSounds.ELEMENT_WIND.get(), 0.5f, 0.12f);
            case 6 -> RecruitScene.ui(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.7f, 0.9f);
            default -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.55f);
        }
    }

    // ------------------------------------------------------------------------------------------------ the camera

    /** Where all of it is: the middle of her. Its z is the way she looked and where her feet are, its x is to her left, where we are. */
    private static Vec3 middle() {
        return Minecraft.getInstance().player.getPosition(partial()).add(0, 0.9, 0);
    }

    private static Vector3f turned(Vector3f v) {
        return v.rotateY(-yaw * Mth.DEG_TO_RAD);
    }

    /** Whether we look up at him now, and the light is above. */
    static boolean above() {
        return directing() && him(s());
    }

    private static boolean him(float s) {
        return shown && s >= HIM && s < HER;
    }

    /** From straight above her, slowly down to her face and slowly round; or from beside her head up at him. */
    private static Vector3f from(float s) {
        if (him(s)) return turned(new Vector3f(0.05f, 0.45f, -0.70f));
        float k = up(s, -1, ENDS + 0.5f), high = Mth.lerp(k, 8.2f, 1.9f);
        return turned(new Vector3f(0, high, 0.22f * high).rotateY((26 - 40 * k) * Mth.DEG_TO_RAD));
    }

    private static Vector3f at(float s) {
        if (him(s)) return turned(new Vector3f(0.02f * Mth.sin(s), 3, -0.90f));
        float k = up(s, 1, ENDS - 1);
        return turned(new Vector3f(0, 0, -0.1f - 0.55f * k));
    }

    public static Vec3 cameraAt() {
        return middle().add(new Vec3(from(s())));
    }

    private static Vec3 look() {
        return new Vec3(at(s()).sub(from(s()))).normalize();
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

    /** She lies on her back as on water, rising and sinking a little, slowly turning; where the drop strikes she gives way. */
    private static void lies(float s, Vector3f place, Quaternionf turn) {
        float hit = s - MEETS, sink = hit > 0 ? 0.05f * (float) Math.exp(-1.5f * hit) * Mth.sin(3.2f * hit) : 0;
        place.set(0, 0.06f * Mth.sin(s * 0.8f) - sink, 0);
        turn.rotationY(5 * Mth.sin(s * 0.33f) * Mth.DEG_TO_RAD).rotateZ(5 * Mth.sin(s * 0.55f + 0.6f) * Mth.DEG_TO_RAD).rotateX((-86 + 4 * Mth.sin(s * 0.62f)) * Mth.DEG_TO_RAD);
    }

    /** Where the middle of his head is, from her middle: slowly down over her. */
    private static Vector3f head(float s) {
        return new Vector3f(0.05f * Mth.sin(s * 0.7f), 3.0f + 1.9f * (1 - up(s, HIM - 1.5f, HER - 1)) + 0.04f * Mth.sin(s * 0.9f + 0.8f), -0.70f);
    }

    /** Face down, his hat towards her feet. */
    private static Quaternionf his(float s) {
        return new Quaternionf().rotateY(4 * Mth.sin(s * 0.5f) * Mth.DEG_TO_RAD).rotateX((90 + 2.5f * Mth.sin(s * 0.9f)) * Mth.DEG_TO_RAD);
    }

    /** From his feet up to the middle of his head. */
    private static final float TALL = 1.36f;

    /** Asked by his model while it is set: how he holds himself here; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), breath = Mth.sin(s * 1.2f), later = Mth.sin(s * 1.2f - 0.9f);
        return new Lean(0.03f + 0.015f * breath, 0.05f + 0.03f * later, 0.04f * later, 0.10f * Mth.sin(s * 0.6f),
                new float[]{0.35f + 0.05f * later, 0, 1.25f + 0.08f * breath}, new float[]{0.40f + 0.05f * breath, 0, -1.30f - 0.08f * later}, 0.16f + 0.06f * later, 0.04f + 0.06f * breath, 1);
    }

    /** How far he bows from the hips, nods, turns and tilts his head; both arms' angles; both legs'; how wide his cloak is open. */
    public record Lean(float bow, float nod, float turn, float side, float[] right, float[] left, float rightLeg, float leftLeg, float wings) {}

    /** His model tells where the front edge of his brim came to be. */
    public static void brim(HumanoidModel<?> m) {
        Vector3f at = new Matrix4f().translation(m.head.x, m.head.y, m.head.z).rotateZYX(m.head.zRot, m.head.yRot, m.head.xRot).transformPosition(new Vector3f(0, -0.6f, -6.2f));
        float k = StrangerRenderer.STATURE / 16;
        // as he is drawn: from his feet, turned with him
        brim.set(at.x * k, (24 - at.y) * k - TALL, at.z * -k);
        brim.rotate(his(s())).add(head(s())).rotateY(-yaw * Mth.DEG_TO_RAD);
    }

    /** His cloak held out by his arms: a sheet from the neck along each arm, hanging and billowing, pale at the hem, with a fringe. In his model's own measure. */
    public static void wings(StrangerEntity e, HumanoidModel<?> m, PoseStack ps, MultiBufferSource buffers, int light) {
        Lean l = lean(e);
        if (l == null || l.wings <= 0.02f) return;
        float s = s(), b = m.body.xRot;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN));
        PoseStack.Pose pose = ps.last();
        int nu = 16, nv = 9;
        for (int side = -1; side <= 1; side += 2) {
            ModelPart a = side < 0 ? m.rightArm : m.leftArm;
            Vector3f arm = new Vector3f(0, 1, 0).rotateX(a.xRot).rotateY(a.yRot).rotateZ(a.zRot), down = new Vector3f(0, 1, 0).rotateX(b * 0.55f), behind = new Vector3f(0, 0, 1).rotateX(b);
            Vector3f neck = new Vector3f(side * 1.0f, m.body.y - 0.6f, m.body.z + 2.6f), shoulder = new Vector3f(a.x, a.y - 2.2f, a.z + 1.6f), tip = new Vector3f(arm).mul(12.5f).add(a.x, a.y - 1.2f, a.z + 0.6f);
            Vector3f[][] p = new Vector3f[nu + 1][nv + 1];
            for (int i = 0; i <= nu; i++) {
                float u = i / (float) nu, k = Math.max(0, (u - 0.28f) / 0.72f);
                Vector3f top = u < 0.28f ? new Vector3f(neck).lerp(shoulder, u / 0.28f) : new Vector3f(shoulder).lerp(tip, k);
                // the arm bears it, it sags a little between
                top.add(0, 0.8f * Mth.sin(k * Mth.PI), 0);
                float length = Mth.lerp((float) Math.pow(k, 1.6), 24.5f, 11.5f) * (0.45f + 0.55f * l.wings);
                for (int j = 0; j <= nv; j++) {
                    float v = j / (float) nv, round = Mth.sin(v * Mth.HALF_PI), late = s * 1.7f - v * 2.2f + u * 2.6f * side;
                    Vector3f q = new Vector3f(top).add(new Vector3f(down).mul(length * v * (1 - 0.06f * v)));
                    q.add(new Vector3f(arm.x, 0, arm.z).mul(length * 0.34f * k * round * l.wings));
                    q.add(new Vector3f(behind).mul((2.2f + 4.2f * round) * l.wings + 1.1f * v * Mth.sin(late)));
                    q.add(0.55f * v * Mth.sin(late * 0.8f + 1), 0, 0);
                    p[i][j] = q;
                }
            }
            for (int i = 0; i < nu; i++) {
                for (int j = 0; j < nv; j++) {
                    int c = shade(j == nv - 1 ? 0xB9A27E : 0x262A3C, 0.86f + 0.28f * hash(i * 31 + j * 7 + side));
                    Vector3f n = new Vector3f(p[i + 1][j]).sub(p[i][j]).cross(new Vector3f(p[i][j + 1]).sub(p[i][j])).normalize().mul(side);
                    quad(vc, pose, p[i][j], p[i + 1][j], p[i + 1][j + 1], p[i][j + 1], c, light, n);
                }
                for (int f = 0; f < 3; f++) {
                    float x0 = f / 3f + 0.04f, x1 = (f + 1) / 3f - 0.04f, l0 = 1.3f + 1.6f * hash(i * 3 + f + side * 40);
                    Vector3f h0 = new Vector3f(p[i][nv]).lerp(p[i + 1][nv], x0), h1 = new Vector3f(p[i][nv]).lerp(p[i + 1][nv], x1), way = new Vector3f(p[i][nv]).sub(p[i][nv - 1]).normalize().mul(l0);
                    quad(vc, pose, h0, h1, new Vector3f(h1).lerp(h0, 0.3f).add(way), new Vector3f(h0).lerp(h1, 0.3f).add(way), 0xC9B48E, light, new Vector3f(0, 0, -1));
                }
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, int light, Vector3f n) {
        for (Vector3f p : new Vector3f[]{a, b, c, d})
            vc.addVertex(pose, p.x / 16, p.y / 16, p.z / 16).setColor(0xFF000000 | rgb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / 2147483648f;
    }

    private static int shade(int c, float f) {
        return (int) Math.min(255, (c >> 16 & 255) * f) << 16 | (int) Math.min(255, (c >> 8 & 255) * f) << 8 | (int) Math.min(255, (c & 255) * f);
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
        // what comes between her and the light
        int lit = Math.round(240 - 105 * up(s, SHADE, SHADE + 3) * (1 - up(s, GOES, GOES + 1.4f))), light = lit | lit << 16;
        boolean shadows = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        drawing = true;
        PoseStack ps = new PoseStack();
        ps.translate(middle.x - cam.x, middle.y - cam.y, middle.z - cam.z);
        try {
            if (him(s)) {
            him.setPos(middle);
            him.xo = him.xOld = middle.x;
            him.yo = him.yOld = middle.y;
            him.zo = him.zOld = middle.z;
            him.setYRot(0);
            him.yRotO = him.yBodyRot = him.yBodyRotO = him.yHeadRot = him.yHeadRotO = 0;
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            Vector3f at = head(s);
            ps.translate(at.x, at.y, at.z);
            ps.mulPose(his(s));
            mc.getEntityRenderDispatcher().render(him, 0, -TALL, 0, 0, partial, ps, buffers, light);
            ps.popPose();
            }
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            body.draw(p, s, partial, ps, buffers, light);
            ps.popPose();
            face.set(body.face).sub((float) (middle.x - cam.x), (float) (middle.y - cam.y), (float) (middle.z - cam.z));
            drop(s, ps, buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN)), light);
            buffers.endBatch();
        } finally {
            drawing = false;
            mc.options.entityShadows().set(shadows);
        }
    }

    /** It gathers under his brim, grows heavy, lets go, and falls slowly; on her it breaks into a few bits. */
    private static void drop(float s, PoseStack ps, VertexConsumer vc, int light) {
        if (him(s)) {
            if (s < GATHERS) return;
            float full = up(s, GATHERS, LETS_GO - 0.2f), w = 0.050f * (float) Math.cbrt(full), heavy = up(s, LETS_GO - 0.6f, LETS_GO), tall = w * (1.1f + 0.5f * full + 0.7f * heavy);
            if (s < LETS_GO) {
                hung.set(brim).add(0, -tall - 0.02f * heavy, 0);
                bead(ps, vc, hung, w * (1 - 0.15f * heavy), tall, light);
                block(ps, vc, new Vector3f(brim).add(0, -tall * 0.2f, 0), w * 0.5f, tall * 0.4f, light);
            } else {
                float k = (s - LETS_GO) / (HER - LETS_GO);
                bead(ps, vc, new Vector3f(hung).lerp(from(s), 0.2f * k + 0.8f * k * k), w * 0.9f, w * (1.8f - 0.6f * k), light);
            }
        } else if (s < MEETS) {
            if (s < FALLS) return;
            float k = (s - FALLS) / (MEETS - FALLS);
            bead(ps, vc, turned(new Vector3f(0.30f, 3.4f, -0.30f)).lerp(face, 0.35f * k + 0.65f * k * k), 0.036f, 0.058f, light);
        } else for (int i = 0; i < 6; i++) {
            float u = s - MEETS, a = i * 1.05f + 0.4f + 0.45f * hash(i * 7 + 3), left = 1 - up(u, 0.25f, 0.6f);
            if (left <= 0) break;
            float v = 0.22f + 0.34f * hash(i * 5 + 1), big = 0.009f + 0.010f * hash(i * 11 + 2);
            block(ps, vc, new Vector3f(face).add(Mth.cos(a) * v * u, (0.9f + 0.2f * (i % 2)) * u - 2.6f * u * u, Mth.sin(a) * v * u), big * left, big * left, light);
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
