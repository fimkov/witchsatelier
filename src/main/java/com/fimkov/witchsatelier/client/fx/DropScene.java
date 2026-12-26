package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.client.StrangerRenderer;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.glyph.ink.BloodInk;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * What the one he comes to never knows of: she hangs senseless in the light over the clouds, all the ink she carries has come out of
 * its bottles and gathers over her, he steps out of the light, bends over her and lets one drop of his blood fall into it; it goes
 * through the ink in threads, and back into every bottle. Drawn here and seen from outside, on the clock of the whole end
 * ({@link LabyrinthEnd}), whose drop turns the real ink in the moment this one touches it.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds from his coming: he steps out of the light; bends over her; the drop gathers, lets go, meets the ink; and the red goes home. */
    private static final float COMES = 1.7f, BENDS = 5.0f, GATHERS = 6.5f, LETS_GO = 8.75f, MEETS = (LabyrinthEnd.MEETS - LabyrinthEnd.DROP) / 20f, BACK = MEETS + 2.0f,
            ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;
    private static final int INK = 0x0C0A18, INK_LIT = 0x34365C, BLOOD = 0x7A0913, BLOOD_LIT = 0xD8332E;
    /** Where the ink gathers, over her heart; she lies along z with her head to the north, he comes from the east. */
    private static final Vec3 POOL = new Vec3(0.02, 0.60, -0.28);
    private static final float WIDE = 0.27f;

    private static boolean running, hurried;
    private static Vec3 middle = Vec3.ZERO;
    private static StrangerEntity him;
    private static final List<ItemStack> INKS = new ArrayList<>(), TURNED = new ArrayList<>();
    private static float yawed;
    private static int heard;
    /** Where his finger is, as his model was drawn last, from the middle. */
    private static Vec3 finger = POOL.add(0, 0.6, 0);

    static void init(IEventBus game) {
        game.addListener(DropScene::draw);
        game.addListener((ViewportEvent.ComputeFov e) -> { if (directing()) e.setFOV(50); });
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
            if (hurried || s() * 20 < LabyrinthEnd.HURRY - LabyrinthEnd.DROP) return;
            hurried = true;
            PacketDistributor.sendToServer(new LabyrinthPayloads.Hurry());
        });
    }

    static void play(LocalPlayer p) {
        running = true;
        hurried = false;
        middle = p.position().add(0, 0.9, 0);
        yawed = 0;
        heard = 0;
        INKS.clear();
        TURNED.clear();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && INKS.size() < 6; i++) {
            ItemStack one = inv.getItem(i);
            if (one.isEmpty()) continue;
            ItemStack turned = BloodInk.turned(one.copy());
            if (ItemStack.matches(one, turned) || INKS.stream().anyMatch(o -> ItemStack.isSameItemSameComponents(o, one))) continue;
            INKS.add(one.copyWithCount(1));
            TURNED.add(turned.copyWithCount(1));
        }
        him = ModEntities.STRANGER.get().create(p.level());
        if (him != null) him.debugSeat(StrangerEntity.STANDING, false);
    }

    static void finish() {
        running = false;
        him = null;
    }

    public static boolean running() {
        return running;
    }

    /** Whether the camera is here: only once the white has closed over what she saw herself. */
    public static boolean directing() {
        return running && s() > 0.05f;
    }

    private static float s() {
        return LabyrinthFall.seconds(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) - LabyrinthEnd.DROP / 20f;
    }

    private static float up(float s, float a, float b) {
        return LabyrinthFall.up(s, a, b);
    }

    /** From 0 to 1 past it and back: a weight on a spring. */
    private static float swing(float u, float fast, float dull) {
        return u <= 0 ? 0 : 1 - (float) Math.exp(-dull * u) * (Mth.cos(fast * u) + dull / fast * Mth.sin(fast * u));
    }

    /** White over everything while one goes over into the other, for {@link LabyrinthFall}. */
    static float white(float t) {
        float s = t - LabyrinthEnd.DROP / 20f;
        return Math.max(up(s, -0.9f, 0) * (1 - up(s, 0.1f, 1.7f)), up(s, ENDS - 1.25f, ENDS - 0.1f));
    }

    static void tick(float t) {
        if (!running) return;
        float s = t - LabyrinthEnd.DROP / 20f;
        if (him != null) him.tickCount++;
        float[] at = {0.05f, 0.4f, COMES + 0.4f, 4.4f, BENDS, GATHERS, GATHERS + 1.1f, LETS_GO, MEETS, MEETS + 0.06f, MEETS + 0.5f, BACK, BACK + 0.7f};
        for (; heard < at.length && s >= at[heard]; heard++) switch (heard) {
            case 0 -> RecruitScene.ui(ModSounds.ELEMENT_LIGHT.get(), 0.5f, 0.35f);
            case 1 -> RecruitScene.ui(ModSounds.ELEMENT_WIND.get(), 0.5f, 0.3f);
            case 2 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.5f);
            case 3 -> RecruitScene.ui(ModSounds.CORK_POP.get(), 0.8f, 0.35f);
            case 4 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.75f, 0.6f);
            case 5 -> RecruitScene.ui(SoundEvents.WARDEN_HEARTBEAT, 0.7f, 0.5f);
            case 6 -> RecruitScene.ui(SoundEvents.WARDEN_HEARTBEAT, 0.66f, 0.7f);
            case 7 -> RecruitScene.ui(SoundEvents.WARDEN_HEARTBEAT, 0.6f, 0.9f);
            case 8 -> RecruitScene.ui(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, 0.55f, 1.0f);
            case 9 -> RecruitScene.ui(ModSounds.BRIMHAT_CAST.get(), 0.5f, 0.55f);
            case 10 -> RecruitScene.ui(SoundEvents.WARDEN_HEARTBEAT, 0.5f, 1.0f);
            case 11 -> RecruitScene.ui(ModSounds.WATER_RUSH.get(), 0.7f, 0.3f);
            default -> RecruitScene.ui(SoundEvents.WARDEN_HEARTBEAT, 0.5f, 0.6f);
        }
    }

    // ------------------------------------------------------------------------------------------------ the camera

    /** When, where it is, and what it looks at, from the middle. */
    private static final float[][] WAY = {
            {0, -3.4f, -1.5f, 2.6f, 0.4f, 0.25f, -0.1f},
            {2.4f, -3.5f, -0.75f, 1.7f, 0.7f, 0.3f, -0.1f},
            {4.8f, -2.6f, 0.45f, 1.55f, 0.42f, 0.5f, -0.2f},
            {6.8f, -1.4f, 0.92f, 1.35f, 0.22f, 0.86f, -0.28f},
            {8.6f, -0.86f, 0.98f, 0.92f, 0.10f, 0.98f, -0.29f},
            {10.4f, -0.52f, 0.95f, 0.45f, 0.03f, 0.66f, -0.28f},
            {12.2f, -0.36f, 1.14f, 0.26f, 0.02f, 0.58f, -0.28f},
            {14.0f, -1.9f, 1.35f, 1.5f, 0.1f, 0.35f, -0.1f},
            {16.2f, -3.3f, 2.1f, 3.0f, 0.1f, 0.2f, 0}};

    private static float way(float s, int c) {
        int i = 0;
        while (i < WAY.length - 2 && s > WAY[i + 1][0]) i++;
        float[] a = WAY[Math.max(0, i - 1)], b = WAY[i], d = WAY[i + 1], e = WAY[Math.min(WAY.length - 1, i + 2)];
        float h = d[0] - b[0], k = Mth.clamp((s - b[0]) / h, 0, 1), m0 = (d[c] - a[c]) / (d[0] - a[0]) * h, m1 = (e[c] - b[c]) / (e[0] - b[0]) * h;
        float k2 = k * k, k3 = k2 * k;
        return (2 * k3 - 3 * k2 + 1) * b[c] + (k3 - 2 * k2 + k) * m0 + (3 * k2 - 2 * k3) * d[c] + (k3 - k2) * m1;
    }

    public static Vec3 cameraAt() {
        float s = s();
        return middle.add(way(s, 1) + 0.02 * Math.sin(s * 0.7), way(s, 2) + 0.02 * Math.sin(s * 0.9 + 1), way(s, 3));
    }

    private static Vec3 look() {
        float s = s();
        return middle.add(way(s, 4), way(s, 5), way(s, 6)).subtract(cameraAt());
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

    /** Asked by his model while it is set: he stands over her, bent, one hand out over the ink; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), bend = swing(s - BENDS, 2.1f, 1.7f) * (1 - up(s, BACK + 0.2f, BACK + 1.8f));
        float reach = swing(s - BENDS - 0.45f, 2.4f, 2.0f) * (1 - up(s, BACK, BACK + 1.4f));
        // a small push as the drop lets go, and his head to one side as he watches it fall
        float give = (float) Math.exp(-3 * Math.max(0, s - LETS_GO)) * up(s, LETS_GO - 0.25f, LETS_GO);
        return new Lean(-0.05f * up(s, BENDS - 0.5f, BENDS) * (1 - up(s, BENDS, BENDS + 0.4f)) + 0.60f * bend + 0.03f * give, reach, 0.16f * bend + 0.14f * up(s, LETS_GO + 0.2f, MEETS), 0.24f * swing(s - LETS_GO - 0.3f, 2.2f, 2) * (1 - up(s, BACK, BACK + 1)),
                aim(e, POOL.add(0.10, 0.62 - 0.03 * give, 0)));
    }

    public record Lean(float bow, float reach, float nod, float side, Vec3 hand) {}

    /** A place from the middle, in his model's own measure. */
    private static Vec3 aim(StrangerEntity e, Vec3 to) {
        Vec3 r = to.subtract(his(s())).yRot((HIS_YAW - 180) * Mth.DEG_TO_RAD).scale(16 / (StrangerRenderer.STATURE * 1.05));
        return new Vec3(-r.x, 24 - r.y, r.z);
    }

    /** His model tells where the end of his arm came to be. */
    public static void hand(float x, float y, float z) {
        Vec3 r = new Vec3(-x, 24 - y, z).scale(StrangerRenderer.STATURE * 1.05 / 16);
        finger = his(s()).add(r.yRot(-(HIS_YAW - 180) * Mth.DEG_TO_RAD));
    }

    private static final float HIS_YAW = 90;

    /** Where his feet are: far off in the light, and gliding nearer, slower and slower. */
    private static Vec3 his(float s) {
        float k = Mth.clamp((s - COMES) / (BENDS - COMES + 0.3f), 0, 1), near = 1 - (1 - k) * (1 - k) * (1 - k), back = up(s, BACK + 0.6f, ENDS + 0.6f);
        return new Vec3(Mth.lerp(near, 6.5f, 0.70f) + 2.6f * back, -0.42 + 0.30 * (1 - near) + 0.03 * Mth.sin(s * 1.1f) + 0.25 * back, -0.26 - 0.5 * (1 - near));
    }

    private static final PoseOverride.Hook SENSELESS = (e, m) -> senseless(m, s());

    /** Nothing in her holds anything: arms and legs hang off her, and swing a little after her own slow turning. */
    private static void senseless(HumanoidModel<?> m, float s) {
        float a = Mth.sin(s * 0.62f), b = Mth.sin(s * 0.62f - 0.9f), c = Mth.sin(s * 0.47f + 1.2f);
        // down is behind her: an arm that hangs goes backwards
        m.rightArm.xRot = 0.95f + 0.10f * b;
        m.rightArm.yRot = 0;
        m.rightArm.zRot = 0.62f + 0.09f * c;
        m.leftArm.xRot = 0.55f + 0.12f * a;
        m.leftArm.yRot = 0;
        m.leftArm.zRot = -1.05f - 0.08f * b;
        m.rightLeg.xRot = 0.34f + 0.07f * b;
        m.leftLeg.xRot = 0.13f + 0.07f * a;
        m.rightLeg.yRot = m.leftLeg.yRot = 0;
        m.rightLeg.zRot = 0.08f;
        m.leftLeg.zRot = -0.05f;
        m.head.xRot = -0.42f + 0.05f * b;
        m.head.yRot = 0.28f + 0.06f * c;
        m.head.zRot = 0.10f;
        m.hat.copyFrom(m.head);
        m.body.xRot = 0;
    }

    private static void her(Minecraft mc, LocalPlayer p, float s, float partial, Vec3 cam, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        float body = p.yBodyRot, bodyO = p.yBodyRotO, head = p.yHeadRot, headO = p.yHeadRotO, x = p.getXRot(), xO = p.xRotO, y = p.getYRot(), yO = p.yRotO;
        p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.yRotO = 0;
        p.setYRot(0);
        p.setXRot(0);
        p.xRotO = 0;
        var inv = p.getInventory();
        ItemStack main = inv.items.get(inv.selected), off = inv.offhand.get(0);
        inv.items.set(inv.selected, ItemStack.EMPTY);
        inv.offhand.set(0, ItemStack.EMPTY);
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = SENSELESS;
        ps.pushPose();
        // she sinks a little as the drop strikes, as if it had weight
        float hit = s - MEETS, sink = hit > 0 ? 0.05f * (float) Math.exp(-1.5f * hit) * Mth.sin(3.2f * hit) : 0;
        ps.translate(middle.x - cam.x, middle.y - cam.y + 0.045 * Math.sin(s * 0.85) - sink, middle.z - cam.z);
        ps.mulPose(Axis.YP.rotationDegrees(7 * Mth.sin(s * 0.31f)));
        ps.mulPose(Axis.ZP.rotationDegrees(5 * Mth.sin(s * 0.42f + 0.6f)));
        ps.mulPose(Axis.XP.rotationDegrees(-97 + 4 * Mth.sin(s * 0.55f)));
        ps.translate(0, -0.95, 0);
        try {
            mc.getEntityRenderDispatcher().render(p, 0, 0, 0, 0, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            PoseOverride.hook = before;
            ps.popPose();
            inv.items.set(inv.selected, main);
            inv.offhand.set(0, off);
            p.yBodyRot = body;
            p.yBodyRotO = bodyO;
            p.yHeadRot = head;
            p.yHeadRotO = headO;
            p.setYRot(y);
            p.yRotO = yO;
            p.setXRot(x);
            p.xRotO = xO;
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    private static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !directing() || PackDraws.shadow()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        float s = s(), partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f m = e.getModelViewMatrix();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        FallSky.dome(e, s + 19, LabyrinthEnd.SKY);
        Vec3 his = his(s);
        light(m, s, cam, his.add(3.5, 1.2, 0));
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(m);
        RenderSystem.applyModelViewMatrix();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = new PoseStack();
        boolean shadows = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        try {
            if (him != null && s > COMES && s < ENDS) {
                him.setPos(middle.add(his));
                him.xo = him.xOld = him.getX();
                him.yo = him.yOld = him.getY();
                him.zo = him.zOld = him.getZ();
                him.setYRot(HIS_YAW);
                him.yRotO = him.yBodyRot = him.yBodyRotO = him.yHeadRot = him.yHeadRotO = HIS_YAW;
                RecruitScene.figure(mc, him, middle.add(his), cam, 1, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            }
            // the light he comes out of still lies over him, and lets go of him slowly
            mv.pushMatrix();
            mv.identity();
            RenderSystem.applyModelViewMatrix();
            float veil = 1 - up(s, COMES + 0.6f, BENDS - 0.3f) + up(s, BACK + 0.7f, ENDS - 0.4f);
            if (veil > 0.01f) glow(m, middle.add(his).add(-0.45, 0.85, 0).subtract(cam), 2.4f, veil);
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            her(mc, p, s, partial, cam, ps, buffers);
            inks(mc, s, cam, ps, buffers);
        } finally {
            mc.options.entityShadows().set(shadows);
            buffers.endBatch();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        pool(m, s, cam);
        motes(m, s, cam);
    }

    /** Broad rays out of where he comes from, turning slowly, and the glare itself. */
    private static void light(Matrix4f m, float s, Vec3 cam, Vec3 from) {
        Vec3 at = middle.add(from.x, 0.9, from.z).subtract(cam);
        float strong = 0.45f + 0.55f * up(s, 0.6f, COMES + 0.8f) - 0.35f * up(s, BENDS, BENDS + 2);
        begin(true);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 side = at.cross(new Vec3(0, 1, 0)).normalize(), over = side.cross(at).normalize();
        for (int i = 0; i < 13; i++) {
            float a = i * 0.4833f + 0.05f * s * (i % 2 == 0 ? 1 : -0.7f), w = 0.05f + 0.06f * Mth.frac(i * 0.618f), l = 5 + 4 * Mth.frac(i * 0.377f), how = strong * (0.10f + 0.06f * Mth.sin(s * 0.5f + i * 2));
            Vec3 l0 = at.add(side.scale(Mth.cos(a - w) * l)).add(over.scale(Mth.sin(a - w) * l)), l1 = at.add(side.scale(Mth.cos(a + w) * l)).add(over.scale(Mth.sin(a + w) * l)), mid = at.add(side.scale(Mth.cos(a) * l)).add(over.scale(Mth.sin(a) * l));
            for (Vec3 edge : new Vec3[]{l0, l1}) {
                put(b, m, at, 0xFFF4D8, how);
                put(b, m, mid, 0xFFE9B8, 0);
                put(b, m, edge, 0xFFE9B8, 0);
                put(b, m, at, 0xFFF4D8, how * 0.4f);
            }
        }
        finish(b);
        glow(m, at, 4.6f, strong);
    }

    private static void glow(Matrix4f m, Vec3 at, float wide, float how) {
        begin(false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 side = at.cross(new Vec3(0, 1, 0)).normalize(), over = side.cross(at).normalize();
        float[] r = {0, 0.22f, 0.5f, 1}, a = {1, 0.78f, 0.28f, 0};
        for (int k = 0; k < 3; k++) for (int i = 0; i < 24; i++) {
            float p = i * Mth.TWO_PI / 24, q = (i + 1) * Mth.TWO_PI / 24;
            float[][] at4 = {{p, k}, {q, k}, {q, k + 1}, {p, k + 1}};
            for (float[] c : at4) {
                float w = wide * r[(int) c[1]];
                put(b, m, at.add(side.scale(Mth.cos(c[0]) * w)).add(over.scale(Mth.sin(c[0]) * w * 1.15)), 0xFFFBEE, a[(int) c[1]] * how);
            }
        }
        finish(b);
    }

    private static void begin(boolean add) {
        FxGlState.depthTested(false);
        RenderSystem.enableBlend();
        if (add) RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    private static void finish(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    private static void put(BufferBuilder b, Matrix4f m, Vec3 p, int rgb, float a) {
        b.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(Mth.clamp(a, 0, 1) * 255));
    }

    /** Small bright specks that hang about them, so that one sees how still it is. */
    private static void motes(Matrix4f m, float s, Vec3 cam) {
        begin(false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 70; i++) {
            float h = Mth.frac(i * 0.618f), g = Mth.frac(i * 0.377f), k = Mth.frac(i * 0.751f), a = h * Mth.TWO_PI + s * 0.03f, r = 1.0f + 4 * g;
            Vec3 at = middle.add(Mth.cos(a) * r, (k * 5 + s * 0.09f * (0.5f + g)) % 5 - 2.4, Mth.sin(a) * r).subtract(cam);
            double far = at.length();
            if (far < 0.35) continue;
            float w = 0.006f + 0.012f * k, how = 0.75f * (0.5f + 0.5f * Mth.sin(s * (0.5f + h) + i)) * (float) Mth.clamp(far - 0.35, 0, 1);
            Vec3 side = at.cross(new Vec3(0, 1, 0)).normalize().scale(w), over = side.cross(at).normalize().scale(w);
            put(b, m, at.add(side), 0xFFFFFF, how);
            put(b, m, at.add(over), 0xFFFFFF, how);
            put(b, m, at.subtract(side), 0xFFFFFF, how);
            put(b, m, at.subtract(over), 0xFFFFFF, how);
        }
        finish(b);
    }

    // ------------------------------------------------------------------------------------------------ the ink

    /** Where each thing with ink in it hangs about her. */
    private static Vec3 hangs(int i, float s) {
        float a = 2.2f + i * 1.13f, r = 0.62f + 0.12f * (i % 3), out = up(s, 0.4f + 0.2f * i, 3.2f + 0.2f * i);
        return new Vec3(-Math.abs(Mth.sin(a)) * r - 0.1, 0.18 + 0.13 * (i % 3) + 0.04 * Mth.sin(s * 0.9f + i * 2), -0.75 + 0.33 * i + 0.03 * Mth.sin(s * 0.6f + i)).lerp(new Vec3(-0.15, 0.1, 0.1), 1 - out);
    }

    /** How far the ink has come out of it, and how far the red has gone back in. */
    private static float poured(int i, float s) {
        return up(s, 3.9f + 0.25f * i, 5.9f + 0.25f * i);
    }

    private static float back(int i, float s) {
        return up(s, BACK - 0.5f + 0.1f * i, BACK + 0.75f + 0.1f * i);
    }

    private static void inks(Minecraft mc, float s, Vec3 cam, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        List<ItemStack> all = INKS;
        // she had none: he has a vial of his own with him
        boolean none = INKS.isEmpty();
        if (none) all = List.of(ModItems.INK_VIAL.get().full(InkType.BLOOD));
        for (int i = 0; i < all.size(); i++) {
            float shown = none ? up(s, BENDS + 0.6f, BENDS + 1.6f) : up(s, 0.4f + 0.2f * i, 1.4f + 0.2f * i), red = back(i, s);
            if (shown < 0.01f) continue;
            Vec3 at = middle.add(hangs(i, s)).subtract(cam);
            float swell = red > 0 && red < 1 ? 1 + 0.18f * Mth.sin(red * Mth.PI) : 1, k = 0.42f * shown * swell;
            ps.pushPose();
            ps.translate(at.x, at.y, at.z);
            ps.mulPose(Axis.YP.rotationDegrees(110 + 25 * Mth.sin(s * 0.4f + i) + i * 40));
            ps.mulPose(Axis.ZP.rotationDegrees(14 * Mth.sin(s * 0.5f + i * 1.7f)));
            ps.scale(k, k, k);
            ps.translate(0, -0.12, 0);
            mc.getItemRenderer().renderStatic(red > 0.5f && !none ? TURNED.get(i) : all.get(i), ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ps, buffers, mc.level, i);
            ps.popPose();
        }
        buffers.endBatch();
    }

    /** All that is of the ink and the blood: the threads out of the bottles, what they gather into, and the drop. */
    private static void pool(Matrix4f m, float s, Vec3 cam) {
        FxGlState.settle();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 at = middle.add(POOL).add(0, 0.012 * Math.sin(s * 0.8), 0).subtract(cam);
        float red = up(s, MEETS + 0.15f, MEETS + 2.1f);
        int n = INKS.size();
        float full = 0, gone = 0;
        for (int i = 0; i < n; i++) {
            full += poured(i, s) / n;
            gone += back(i, s) / n;
            thread(b, m, i, s, at, middle.subtract(cam));
        }
        float size = n == 0 ? 0.42f * up(s, MEETS - 0.02f, MEETS + 0.25f) * (1 - up(s, BACK, BACK + 1.1f)) : (float) Math.cbrt(full) * (float) Math.cbrt(Math.max(0, 1 - gone));
        if (size > 0.02f) surface(b, m, s, at, WIDE * size, n == 0 ? 1 : red, n == 0);
        drop(b, m, s, at.add(0, WIDE * size * 0.30, 0), middle.add(finger).subtract(cam));
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    /** One thread of ink from a bottle to the pool: it feels its way there, thickens, thins; and later the red runs back along it. */
    private static void thread(BufferBuilder b, Matrix4f m, int i, float s, Vec3 pool, Vec3 mid) {
        float out = up(s, 3.7f + 0.25f * i, 4.9f + 0.25f * i), let = up(s, 5.7f + 0.25f * i, 6.6f + 0.25f * i), again = up(s, BACK - 0.7f + 0.1f * i, BACK - 0.1f + 0.1f * i), drawn = up(s, BACK + 0.4f + 0.1f * i, BACK + 1.1f + 0.1f * i);
        float from = s < BACK - 1 ? let : drawn == 0 ? 1 - again : 0, to = s < BACK - 1 ? out : 1 - drawn;
        if (to - from < 0.01f) return;
        boolean home = s > BACK - 1;
        Vec3 a = mid.add(hangs(i, s)).add(0, 0.09, 0), z = pool.add(0.5 * WIDE * Mth.cos(i * 1.7f + 2), 0, 0.5 * WIDE * Mth.sin(i * 1.7f + 2));
        Vec3 up = a.lerp(z, 0.35).add(0.1 * Mth.sin(s * 0.9f + i), 0.22 + 0.05 * Mth.sin(s * 1.1f + i * 2), 0.1 * Mth.cos(s * 0.8f + i));
        int n = 22;
        List<Vec3> pts = new ArrayList<>();
        for (int k = 0; k <= n; k++) {
            float u = Mth.lerp(k / (float) n, from, to), v = 1 - u;
            pts.add(a.scale(v * v).add(up.scale(2 * u * v)).add(z.scale(u * u)).add(0, 0.012 * Mth.sin(u * 14 - s * 3 + i), 0.012 * Mth.cos(u * 11 - s * 2.4f)));
        }
        tube(b, m, pts, 0.011f, home ? BLOOD : INK, home ? BLOOD_LIT : INK_LIT);
    }

    /** A round thread, thin at both ends, with a gleam along its upper side. */
    private static void tube(BufferBuilder b, Matrix4f m, List<Vec3> pts, float thick, int dark, int lit) {
        int n = pts.size() - 1;
        Vec3[] was = null;
        for (int k = 0; k <= n; k++) {
            Vec3 p = pts.get(k), tan = pts.get(Math.min(n, k + 1)).subtract(pts.get(Math.max(0, k - 1)));
            Vec3 side = tan.cross(p);
            if (side.lengthSqr() < 1e-12) side = new Vec3(1, 0, 0);
            float w = thick * (0.25f + 0.75f * Mth.sin(Mth.PI * Mth.clamp(k / (float) n, 0.05f, 0.95f)));
            side = side.normalize().scale(side.y < 0 ? -w : w);
            Vec3[] now = {p.add(side), p.add(side.scale(0.3)), p.subtract(side)};
            if (was != null) {
                quad(b, m, was[0], now[0], now[1], was[1], dark, lit);
                quad(b, m, was[1], now[1], now[2], was[2], lit, dark);
            }
            was = now;
        }
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int first, int second) {
        put(b, m, p, first, 1);
        put(b, m, q, first, 1);
        put(b, m, r, second, 1);
        put(b, m, s, second, 1);
    }

    private static final int ROUND = 96, RINGS = 36;

    /** How high the surface stands at that distance from where the drop went in: rings that run out, and what is thrown back from the edge. */
    private static float wave(float r, float u) {
        if (u <= 0) return 0;
        float front = u * 0.62f, y = 0;
        for (int k = 0; k < 2; k++) {
            float d = k == 0 ? r : 2.0f - r, x = (d - front) * 9;
            y += (k == 0 ? 1 : 0.45f) * (float) Math.exp(-x * x * 0.22f) * Mth.sin(x * 2.1f) * (float) Math.exp(-1.0f * u) * Math.min(1, u * 6);
        }
        // the hollow it struck, and the little column that comes up in it
        float mid = (float) Math.exp(-r * r * 60);
        return 0.085f * y + mid * (float) Math.exp(-2.4f * u) * (-0.20f * Mth.cos(6.5f * u) * Math.min(1, u * 14));
    }

    /** How red it is there: threads feel their way out from the middle, fork, and what lies between them follows. */
    private static float bloody(float r, float a, float red, float u) {
        if (red <= 0) return 0;
        float reach = 1.25f * (float) Math.pow(red, 0.8), best = 0;
        for (int k = 0; k < 11; k++) {
            float way = k * 0.5712f + 0.35f * Mth.sin(k * 5.3f), bend = 0.55f * Mth.sin(r * 4.2f + k * 2.1f + u * 0.25f) * r + 0.18f * Mth.sin(r * 13 + k * 4 + u * 0.4f) * r;
            float fork = r > 0.45f ? (r - 0.45f) * 0.75f * (k % 2 == 0 ? 1 : 0.8f) : 0, far = reach * (0.72f + 0.35f * Mth.frac(k * 0.618f));
            for (int f = fork > 0 ? -1 : 0; f <= 1; f += 2) {
                float off = Math.abs(Mth.wrapDegrees((a - way - bend - f * fork) * Mth.RAD_TO_DEG)) * Mth.DEG_TO_RAD * Math.max(r, 0.03f);
                float thin = 0.020f + 0.035f * red + 0.10f * Math.max(0, red - 0.5f), on = 1 - Mth.clamp(off / thin, 0, 1), end = Mth.clamp((far - r) * 6, 0, 1);
                best = Math.max(best, on * (2 - on) * end);
                if (f == 0) break;
            }
        }
        float core = Mth.clamp((0.12f + 0.16f * red - r) * 9, 0, 1), flood = up(red, 0.55f, 1) * Mth.clamp((1.5f * up(red, 0.5f, 1) - r + 0.25f) * 3, 0, 1);
        return Mth.clamp(Math.max(Math.max(best, core), flood), 0, 1);
    }

    /** The ink in the air: flat and round like a lens, dark as a well above, with the sky's light lying on it. */
    private static void surface(BufferBuilder b, Matrix4f m, float s, Vec3 at, float wide, float red, boolean all) {
        float u = s - MEETS, tall = wide * 0.30f;
        Vector3f[][] p = new Vector3f[RINGS + 1][ROUND + 1];
        int[][] c = new int[RINGS + 1][ROUND + 1];
        for (int k = 0; k <= RINGS; k++) for (int i = 0; i <= ROUND; i++) {
            float r = k / (float) RINGS, a = i % ROUND * Mth.TWO_PI / ROUND, edge = 1 + 0.045f * Mth.sin(a * 2 + s * 1.3f) + 0.03f * Mth.sin(a * 3 - s * 1.7f + 1);
            float y = tall * Mth.sqrt(Math.max(0, 1 - r * r)) + wide * (wave(r, u) + 0.012f * Mth.sin(5 * r * Mth.cos(a) + s * 1.6f) + 0.010f * Mth.sin(6 * r * Mth.sin(a) - s * 1.3f)) * (1 - r * r * r);
            p[k][i] = new Vector3f((float) at.x + Mth.cos(a) * r * wide * edge, (float) at.y + y, (float) at.z + Mth.sin(a) * r * wide * edge);
        }
        Vector3f n = new Vector3f(), x = new Vector3f(), z = new Vector3f(), eye = new Vector3f();
        for (int k = 0; k <= RINGS; k++) for (int i = 0; i <= ROUND; i++) {
            float r = k / (float) RINGS, a = i % ROUND * Mth.TWO_PI / ROUND;
            Vector3f in = p[Math.max(0, k - 1)][i], out = p[Math.min(RINGS, k + 1)][i], l = p[Math.max(k, 1)][(i + ROUND - 1) % ROUND], q = p[Math.max(k, 1)][(i + 1) % ROUND];
            out.sub(in, x);
            q.sub(l, z);
            z.cross(x, n);
            if (k == 0) n.set(0, 1, 0);
            n.normalize();
            if (n.y < 0) n.negate();
            eye.set(p[k][i]).negate().normalize();
            // light from high in the east, and the bright sky in the flat of it
            float lx = 0.62f, ly = 0.72f, lz = -0.30f, d = n.x * lx + n.y * ly + n.z * lz, hx = lx + eye.x, hy = ly + eye.y, hz = lz + eye.z, h = Mth.sqrt(hx * hx + hy * hy + hz * hz);
            float shine = (float) Math.pow(Math.max(0, (n.x * hx + n.y * hy + n.z * hz) / h), 260), face = Math.max(0, n.x * eye.x + n.y * eye.y + n.z * eye.z), rim = 0.05f + 0.85f * (float) Math.pow(1 - face, 4);
            // what of the sky it mirrors there: blue from above, white from the light below, and his glare
            float my = 2 * face * n.y - eye.y, mx = 2 * face * n.x - eye.x, sky = Mth.clamp(my * 1.3f, 0, 1), glare = (float) Math.pow(Mth.clamp(mx * 0.95f + 0.2f, 0, 1), 5);
            int mirror = mix(mix(0xFFF2D2, 0x78B4EA, sky), 0xFFFDF2, glare);
            float blood = all ? 1 : bloody(r, a, red, u), glow = 0.25f + 0.55f * Math.max(0, d);
            int dark = mix(INK, BLOOD, blood), lit = mix(INK_LIT, BLOOD_LIT, blood);
            c[k][i] = mix(mix(dark, lit, Mth.clamp(glow * 0.6f + (blood > 0.1f && blood < 0.9f ? 0.2f : 0), 0, 1)), mix(mirror, 0xFFFFFF, shine), Mth.clamp(shine + rim + 0.10f * glare, 0, 1));
        }
        for (int k = 0; k < RINGS; k++) for (int i = 0; i < ROUND; i++) {
            put(b, m, p[k][i], c[k][i]);
            put(b, m, p[k][i + 1], c[k][i + 1]);
            put(b, m, p[k + 1][i + 1], c[k + 1][i + 1]);
            put(b, m, p[k + 1][i], c[k + 1][i]);
        }
        // its belly
        int under = mix(INK, BLOOD, up(red, 0.3f, 1)), belly = mix(mix(INK, INK_LIT, 0.35f), mix(BLOOD, BLOOD_LIT, 0.3f), up(red, 0.3f, 1));
        for (int k = 0; k < 6; k++) for (int i = 0; i < ROUND; i++) for (int v = 0; v < 4; v++) {
            int kk = v < 2 ? k : k + 1, ii = v == 0 || v == 3 ? i : i + 1;
            Vector3f e = p[RINGS][ii];
            float f = Mth.cos(kk / 6f * Mth.HALF_PI), down = tall * 1.5f * Mth.sin(kk / 6f * Mth.HALF_PI);
            b.addVertex(m, (float) at.x + (e.x - (float) at.x) * f, (float) at.y - down, (float) at.z + (e.z - (float) at.z) * f).setColor(0xFF000000 | mix(under, belly, kk / 6f));
        }
    }

    private static void put(BufferBuilder b, Matrix4f m, Vector3f p, int rgb) {
        b.addVertex(m, p.x, p.y, p.z).setColor(0xFF000000 | rgb);
    }

    private static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0, 1);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    /** It wells up at his finger, hangs heavier and heavier, draws out a neck, lets go, and falls as slowly as in a dream. */
    private static void drop(BufferBuilder b, Matrix4f m, float s, Vec3 pool, Vec3 finger) {
        if (s < GATHERS || s > MEETS + 0.02f) return;
        float full = up(s, GATHERS, LETS_GO - 0.2f), size = 0.043f * (float) Math.cbrt(full), u = s - LETS_GO;
        if (u < 0) {
            // heavier: it hangs lower, and trembles once in a while as more comes to it
            float hang = 0.012f + 0.055f * full * full + 0.05f * up(s, LETS_GO - 0.7f, LETS_GO), beat = 0.06f * Mth.sin((s - GATHERS) * 5.2f) * (1 - full);
            Vec3 at = finger.add(0, -hang, 0);
            ball(b, m, at, size * (1 - beat), size * (1.1f + 0.35f * full + beat));
            neck(b, m, finger.add(0, 0.01, 0), at.add(0, size * 0.9, 0), 0.4f * size + 0.006f, size * Mth.lerp(up(s, LETS_GO - 0.7f, LETS_GO), 0.7f, 0.12f));
            return;
        }
        Vec3 from = finger.add(0, -0.117, 0);
        float k = u / (MEETS - LETS_GO), far = 0.22f * k + 0.78f * k * k, ring = (float) Math.exp(-2.6f * u) * Mth.cos(10 * u);
        Vec3 at = from.lerp(pool, far);
        ball(b, m, at, size * (1 - 0.20f * ring), size * (1 + 0.38f * ring + 0.12f * k));
        // what is left at the finger draws back into it
        float left = (float) Math.exp(-5 * u);
        if (left > 0.05f) {
            ball(b, m, finger.add(0, -0.03 * left, 0), size * 0.45f * left, size * (0.5f + 0.9f * left) * left);
            if (u < 0.35f) ball(b, m, from.lerp(pool, far * 0.35).add(0, 0.05, 0), size * 0.16f, size * 0.16f);
        }
    }

    private static void neck(BufferBuilder b, Matrix4f m, Vec3 top, Vec3 foot, float wide, float thin) {
        Vec3 side = top.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 was = null;
        float w = 0;
        for (int i = 0; i <= 8; i++) {
            float k = i / 8f, now = Mth.lerp(k, wide, thin * 1.3f) * (1 - 0.55f * Mth.sin(k * Mth.PI));
            Vec3 at = top.lerp(foot, k);
            if (was != null) {
                quad(b, m, was.add(side.scale(w)), at.add(side.scale(now)), at.add(side.scale(now * 0.35)), was.add(side.scale(w * 0.35)), BLOOD, BLOOD_LIT);
                quad(b, m, was.add(side.scale(w * 0.35)), at.add(side.scale(now * 0.35)), at.add(side.scale(-now)), was.add(side.scale(-w)), BLOOD_LIT, BLOOD);
            }
            was = at;
            w = now;
        }
    }

    /** A drop that is pointed towards the top, with one hard gleam. */
    private static void ball(BufferBuilder b, Matrix4f m, Vec3 at, float wide, float tall) {
        int up = 12, round = 18;
        for (int k = 0; k < up; k++) for (int i = 0; i < round; i++) for (int v = 0; v < 4; v++) {
            float t = (v < 2 ? k : k + 1) * Mth.PI / up, a = (v == 0 || v == 3 ? i : i + 1) * Mth.TWO_PI / round;
            float nx = Mth.sin(t) * Mth.cos(a), ny = Mth.cos(t), nz = Mth.sin(t) * Mth.sin(a), slim = ny > 0 ? 1 - 0.32f * ny : 1;
            Vec3 p = at.add(nx * wide * slim, ny * tall, nz * wide * slim), eye = p.normalize().scale(-1);
            float hx = 0.62f + (float) eye.x, hy = 0.72f + (float) eye.y, hz = -0.30f + (float) eye.z, h = Mth.sqrt(hx * hx + hy * hy + hz * hz);
            float shine = (float) Math.pow(Math.max(0, (nx * hx + ny * hy + nz * hz) / h), 40), d = Math.max(0, nx * 0.62f + ny * 0.72f - nz * 0.30f), rim = (float) Math.pow(1 - Math.max(0, nx * eye.x + ny * eye.y + nz * eye.z), 3);
            put(b, m, p, mix(mix(0x5E0610, BLOOD_LIT, 0.55f * d + 0.4f * rim), 0xFFF2E4, shine), 1);
        }
    }

    /** For the harness. */
    static String debugState() {
        return running ? "drop " + s() + " finger " + finger + " inks " + INKS.size() : "";
    }
}
