package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.PoseOverride;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * What the one he comes to never knows of, told as the anime tells it: she sinks through black in which there are only white strokes;
 * he comes walking on nothing beside the wheel of his seal, his eye fills everything; where his hand goes the strokes turn into the
 * world, and it is gold and hangs upside down; he spreads himself over her, and out of him something dark falls towards her until
 * there is nothing else; and when it is past there is only his hat in the glare, smaller and smaller, and black. What the dark was,
 * nothing here says, nor anywhere else: whoever wants to know will find out by herself.
 * <p>
 * It is on the clock of the whole end ({@link LabyrinthEnd}).
 * {@link DropStage} is where it is played, {@link DropStrokes} what is drawn by hand, {@link DropCity} the city.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds from the first black: she; he; his eye; his hand; the gold; the city over them; her face; his arms; over her; it falls; it is all there is; it is past. */
    private static final float SINKS = 1.9f, COMES = 4.4f, EYE = 6.5f, HAND = 7.9f, FLOODS = 8.9f, HANGS = 10.3f, SIDE = 12.8f, SPREADS = 14.2f, UNDER = 15.4f, SWELLS = 16.4f, FULL = 18.0f, PAST = 18.25f,
            ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;

    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final Vector3f UP = new Vector3f(0, 1, 0);

    private static boolean running, hurried;
    private static StrangerEntity him;
    /** Nobody, who wears her hat while it drifts beside her. */
    private static RemotePlayer wearer;
    private static DropCity town;
    private static int heard;
    /** For the harness: the scene alone, on a clock of its own. */
    private static float alone = -1;

    static void init(IEventBus modBus, IEventBus game) {
        modBus.addListener((RegisterShadersEvent e) -> DropStage.shaders(e));
        game.addListener(DropScene::draw);
        // she hears nothing of what still goes on out there
        game.addListener(EventPriority.HIGHEST, (PlaySoundEvent e) -> {
            if (directing() && e.getSound() != null && !e.getSound().isRelative()) e.setSound(null);
        });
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

    static void play(LocalPlayer p, List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts) {
        finish();
        running = true;
        hurried = false;
        heard = 0;
        him = ModEntities.STRANGER.get().create(p.level());
        if (him != null) him.debugSeat(StrangerEntity.STANDING, false);
        wearer = new RemotePlayer(p.clientLevel, p.getGameProfile());
        wearer.setInvisible(true);
        town = new DropCity(boxes, posts);
        shutEyes(p);
    }

    static void finish() {
        if (running) DropStage.close();
        running = false;
        him = null;
        wearer = null;
        if (town != null) town.close();
        town = null;
        if (shut != null) Minecraft.getInstance().getTextureManager().release(shut);
        shut = null;
    }

    public static boolean running() {
        return running;
    }

    /** Whether there is nothing to be seen but this. */
    public static boolean directing() {
        return running && s() >= 0;
    }

    private static float s() {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return alone >= 0 ? (alone + partial) / 20 : LabyrinthFall.seconds(partial) - LabyrinthEnd.DROP / 20f;
    }

    private static float up(float s, float a, float b) {
        return LabyrinthFall.up(s, a, b);
    }

    /** From 0 to 1 past it and back: a weight on a spring. */
    private static float swing(float u, float fast, float dull) {
        return u <= 0 ? 0 : 1 - (float) Math.exp(-dull * u) * (Mth.cos(fast * u) + dull / fast * Mth.sin(fast * u));
    }

    /** Black over everything while one goes over into the other, for {@link LabyrinthFall}. */
    static float black(float t) {
        float s = t - LabyrinthEnd.DROP / 20f;
        return Math.max(up(s, -1.1f, -0.05f) * (1 - up(s, 0, 0.1f)), up(s, ENDS - 0.3f, ENDS - 0.05f));
    }

    static void tick(float t) {
        if (!running) return;
        if (him != null) him.tickCount++;
        if (wearer != null) wearer.tickCount++;
        float s = t - LabyrinthEnd.DROP / 20f;
        float[] at = {0.05f, 1.0f, SINKS + 0.2f, COMES + 0.1f, COMES + 0.9f, COMES + 1.7f, EYE, HAND + 0.1f, FLOODS - 0.1f, FLOODS, FLOODS + 0.25f, HANGS, SIDE - 0.2f, SPREADS + 0.1f, UNDER, SWELLS - 0.05f, SWELLS + 0.25f, FULL - 0.5f, PAST + 0.1f, PAST + 0.6f};
        for (; heard < at.length && s >= at[heard]; heard++) switch (heard) {
            // under water, and almost nothing
            case 0 -> RecruitScene.ui(SoundEvents.AMBIENT_UNDERWATER_ENTER, 0.5f, 0.28f);
            case 1 -> RecruitScene.ui(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 0.55f, 0.16f);
            case 2 -> RecruitScene.ui(SoundEvents.AMBIENT_UNDERWATER_LOOP_ADDITIONS, 0.6f, 0.30f);
            // steps on nothing
            case 3, 4, 5 -> RecruitScene.ui(SoundEvents.AMETHYST_BLOCK_STEP, 0.5f, 0.16f);
            case 6 -> RecruitScene.ui(SoundEvents.BELL_RESONATE, 0.5f, 0.45f);
            case 7 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.25f);
            // the gold: a deep swell that opens
            case 8 -> RecruitScene.ui(SoundEvents.BEACON_ACTIVATE, 0.5f, 0.75f);
            case 9 -> RecruitScene.ui(SoundEvents.CONDUIT_ACTIVATE, 0.5f, 0.65f);
            case 10 -> RecruitScene.ui(SoundEvents.BELL_BLOCK, 0.5f, 0.045f);
            case 11 -> RecruitScene.ui(SoundEvents.BEACON_AMBIENT, 0.5f, 0.55f);
            case 12 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.55f, 0.30f);
            case 13 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.65f);
            case 14 -> RecruitScene.ui(SoundEvents.BEACON_AMBIENT, 0.45f, 0.40f);
            // the one drop
            case 15 -> RecruitScene.ui(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.9f, 0.55f);
            case 16 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.40f);
            case 17 -> RecruitScene.ui(SoundEvents.AMBIENT_UNDERWATER_ENTER, 0.5f, 0.35f);
            case 18 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.5f, 0.55f);
            default -> RecruitScene.ui(SoundEvents.BEACON_DEACTIVATE, 0.5f, 0.35f);
        }
    }

    // ------------------------------------------------------------------------------------------------ the pictures, one after another

    private static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !directing() || PackDraws.shadow()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || him == null || town == null) return;
        float s = s(), partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean shadows = mc.options.entityShadows().get();
        mc.options.entityShadows().set(false);
        try {
            DropStage.aside(() -> {
                DropStrokes b = DropStrokes.begin();
                b.fill(0, 1);
                b.end();
                if (s < SINKS) empty(s);
                else if (s < COMES) sinks(p, s, partial);
                else if (s < EYE) comes(s, partial);
                else if (s < HAND) eye(s);
                else if (s < HANGS) hand(s);
                else if (s < SIDE) hangs(p, s, partial);
                else if (s < SPREADS) side(p, s, partial);
                else if (s < UNDER) spreads(p, s, partial);
                else under(s, partial);
            });
        } finally {
            mc.options.entityShadows().set(shadows);
        }
    }

    /** Nothing but bubbles, specks, and an empty cape that tumbles by. */
    private static void empty(float s) {
        DropStrokes b = DropStrokes.begin();
        b.all = up(s, 0.05f, 0.6f) * (1 - up(s, SINKS - 0.3f, SINKS));
        b.motes(s, 0.05f, 0.85f, 0);
        b.swarm(s, 0.95f * (1 - up(s, 0.5f, 1.3f)));
        b.cape(s, -0.62f + 0.10f * s, 0.22f - 0.13f * s, 0.60f, up(s, 0.4f, 1.0f));
        b.end();
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    /** She, in a few strokes, her hair spread, going down. */
    private static void sinks(LocalPlayer p, float s, float partial) {
        float t = s - SINKS, k = t / (COMES - SINKS), on = up(t, 0, 0.7f), out = up(s, COMES - 0.35f, COMES);
        DropStrokes b = DropStrokes.begin();
        b.all = 1 - out;
        b.motes(s, 0.22f, 0.8f, 40);
        b.end();
        var look = DropStage.Look.lines(on, 3);
        look.marks = 1;
        look.alpha = 1 - out;
        // from over her: her face near and turned up to us, the rest of her going off into the dark, and she goes down away from us
        var eye = new DropStage.Eye(v(0.34f - 0.08f * k, 1.36f, -1.04f + 0.06f * k), v(0.04f, 0.04f, -0.34f), v(-1, 0, 0.42f), 48);
        DropStage.figures(eye, v(0.7f, 0.8f, -0.4f), look, (ps, buffers) -> {
            water = 1;
            her(p, s, partial, ps, buffers, eye.at(), new Vec3(0, 0.22 - 0.30 * t, 0), 0, 0.95f, -0.30f);
            water = 0;
        });
    }

    /** He walks up on nothing, his cloak streaming, and beside him turns the wheel of his seal. */
    private static void comes(float s, float partial) {
        float t = s - COMES, k = t / (EYE - COMES), out = up(s, EYE - 0.18f, EYE);
        DropStrokes b = DropStrokes.begin();
        b.all = 1 - out;
        b.dusk(up(t, 0.5f, 1.7f));
        b.motes(s, 0.04f, 0.9f, 80);
        float z = 1 + 0.06f * k;
        b.wheel(s, 1.02f * z, -0.42f * z, 0.80f * z, 0.35f + 0.65f * up(t, 0, 0.9f), 0.95f * up(t, 0, 0.35f));
        b.streak(t, 0.9f * (1 - up(t, 0.9f, 1.5f)));
        b.end();
        var look = DropStage.Look.lines(up(t, 0, 0.6f), 12);
        look.fill = 0.38f * up(t, 0.8f, 1.7f);
        look.marks = 0.5f;
        look.alpha = 1 - out;
        var eye = new DropStage.Eye(v(0, 0.95f, 6.0f), v(0, 0.95f, 0), UP, 36);
        DropStage.figures(eye, v(0.8f, 0.9f, 0.5f), look, (ps, buffers) -> {
            ps.translate(-1.75 + 0.50 * k, 0.12 + 0.03 * Mth.sin(t * 5.2f), 0);
            ps.mulPose(Axis.YP.rotationDegrees(74));
            he(s, partial, ps, buffers);
        });
    }

    private static void eye(float s) {
        float t = s - EYE;
        DropStrokes b = DropStrokes.begin();
        b.all = up(t, 0, 0.12f) * (1 - up(s, HAND - 0.14f, HAND));
        b.motes(s, 0.03f, 0.5f, 120);
        b.eye(t, up(t, 0, HAND - EYE) + 0.35f * up(t, HAND - EYE - 0.4f, HAND - EYE), 1);
        b.end();
    }

    /** A pale hand; behind it the city in strokes; and from the hand outwards the gold. */
    private static void hand(float s) {
        float t = s - HAND, f = s - FLOODS, tilt = up(f, 0.30f, 1.35f);
        var air = new DropStage.Air();
        air.lines = up(t, 0.02f, 0.75f) * (1 - up(f, 0.35f, 0.95f));
        air.seed = 5;
        air.dawn = up(f, 0.35f, 1.0f);
        air.flood = up(f, 0.35f, 0.95f);
        air.x = 0.60f;
        air.y = 0.46f;
        air.far = f <= 0 ? 0 : 0.2f + 2.6f * up(f, 0, 0.75f);
        Vector3f at = new Vector3f(town.over).add(0, 2 - 3 * tilt, 18 - 6 * t - 16 * tilt);
        float pitch = 0.02f - 0.95f * tilt;
        DropStage.city(new DropStage.Eye(at, v(at.x, at.y + Mth.sin(pitch), at.z - Mth.cos(pitch)), UP, 52), town, air);
        float reach = swing(t - 0.05f, 3.2f, 3.0f), gone = up(f, 0.55f, 1.1f);
        var look = new DropStage.Look();
        look.paper = true;
        look.gold = up(f, 0.05f, 0.5f);
        look.alpha = up(t, 0, 0.2f) * (1 - 0.35f * look.gold) * (1 - gone);
        var eye = new DropStage.Eye(v(0, 0, 4), v(0, 0, 0), UP, 40);
        DropStage.figures(eye, v(0, 0, 1), look, (ps, buffers) -> handOf(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN)), s, reach, gone));
        flash(up(f, 1.0f, HANGS - FLOODS));
    }

    private static void flash(float a) {
        if (a <= 0.003f) return;
        DropStrokes b = DropStrokes.begin();
        b.fill(0xFFF8DC, a);
        b.end();
    }

    /** Over the city, which hangs above. */
    private static DropStage.Eye below(float forward, float pitch, float roll, float fov) {
        Vector3f at = new Vector3f(town.over).add(0, 0, -forward);
        return new DropStage.Eye(at, v(at.x, at.y + Mth.sin(pitch), at.z - Mth.cos(pitch)), v(Mth.sin(roll), -Mth.cos(roll), 0), fov);
    }

    /** The golden city over them, and they small in the glare, head to feet. */
    private static void hangs(LocalPlayer p, float s, float partial) {
        float t = s - HANGS;
        DropStage.city(below(1.8f * t, -0.035f, 0.012f * t, 50), town, new DropStage.Air());
        DropStrokes b = DropStrokes.begin();
        b.dust(s, 90, 0x3A2808, 0.8f);
        b.end();
        var look = DropStage.Look.gold();
        look.haze = 0.03f;
        look.expose = 0.62f;
        look.rim = 0.7f;
        var eye = new DropStage.Eye(v(0, 0, 15.5f - 0.45f * t), v(0, 0, 0), UP, 40);
        DropStage.figures(eye, v(-0.3f, -1, 0.35f), look, (ps, buffers) -> {
            ps.pushPose();
            ps.translate(0.05, 0.55 + 0.05 * Mth.sin(s * 0.9f), 0);
            ps.mulPose(Axis.ZP.rotationDegrees(176 + 7 * Mth.sin(s * 0.5f)));
            ps.mulPose(Axis.YP.rotationDegrees(-30 + 34 * up(t, 0, 2.4f)));
            he(s, partial, ps, buffers);
            ps.popPose();
            her(p, s, partial, ps, buffers, eye.at(), new Vec3(-0.05, 1.42 + 0.04 * Mth.sin(s * 0.7f), 0), 90, 0.25f, 0.7f);
            ps.pushPose();
            ps.translate(1.45 + 0.16 * t, 1.75 + 0.05 * t, -0.2);
            herHat(p, s, partial, ps, buffers);
            ps.popPose();
        });
        flash(1 - up(t, 0, 0.55f));
    }

    /** Her face: her head fallen back, her eyes shut, her hair hanging. */
    private static void side(LocalPlayer p, float s, float partial) {
        float t = s - SIDE;
        var air = new DropStage.Air();
        air.blur = 34;
        DropStage.city(below(6 + 1.5f * t, -0.42f, 0.05f, 44), town, air);
        var look = DropStage.Look.gold();
        look.expose = 1.32f;
        look.rim = 0.9f;
        var eye = new DropStage.Eye(v(1.02f, 0.94f - 0.03f * t, -0.86f - 0.05f * t), v(0, 0.10f, -0.72f - 0.05f * t), UP, 37);
        DropStage.figures(eye, v(0.35f, 0.75f, -0.45f), look, (ps, buffers) -> her(p, s, partial, ps, buffers, eye.at(), new Vec3(0, 0.02 * Mth.sin(s * 0.9f), 0), 0, 0.30f, 0.75f));
        DropStrokes b = DropStrokes.begin();
        b.dust(s, 26, 0xFFF3C8, 0.7f);
        b.end();
    }

    /** He bends over her with his arms spread like wings; her hat drifts off by itself. */
    private static void spreads(LocalPlayer p, float s, float partial) {
        float t = s - SPREADS;
        var air = new DropStage.Air();
        air.blur = 13;
        DropStage.city(below(9 + 1.5f * t, -0.20f, -0.20f + 0.03f * t, 46), town, air);
        var look = DropStage.Look.gold();
        look.expose = 1.0f;
        var eye = new DropStage.Eye(v(0.95f - 0.10f * t, 1.00f, 3.35f - 0.12f * t), v(0.12f, 1.14f, 0), v(-0.10f, 1, 0), 46);
        DropStage.figures(eye, v(0.7f, 0.5f, 0.6f), look, (ps, buffers) -> {
            ps.pushPose();
            ps.translate(0, 0.02 + 0.03 * Mth.sin(s * 1.1f), 0);
            ps.mulPose(Axis.YP.rotationDegrees(20 + 5 * t));
            he(s, partial, ps, buffers);
            ps.popPose();
            her(p, s, partial, ps, buffers, eye.at(), new Vec3(0.12, 0.26 + 0.02 * Mth.sin(s * 0.8f), 0.78), 96, 0.35f, 0.7f);
            ps.pushPose();
            ps.translate(1.42 + 0.14 * t, 1.92 + 0.08 * t, 0.1);
            herHat(p, s, partial, ps, buffers);
            ps.popPose();
        });
        DropStrokes b = DropStrokes.begin();
        b.dust(s, 40, 0x4A3410, 0.6f);
        b.end();
    }

    /**
     * What she would see with open eyes: his mask over her, and out of it something dark that comes loose, falls towards her and swells
     * until there is nothing else. Behind it he falls away into the light and folds up into his hat; when it is past, only that is left.
     */
    private static void under(float s, float partial) {
        float t = s - UNDER, u = Math.max(0, s - SWELLS), off = up(u, 0, 0.8f), fold = fold(u);
        DropStrokes b = DropStrokes.begin();
        b.glare(s, 1);
        b.end();
        var look = DropStage.Look.gold();
        look.expose = 1.05f + 0.10f * off;
        look.haze = 0.14f * off + 0.22f * up(s, PAST + 0.4f, ENDS);
        look.rim = 1 - 0.2f * off;
        var eye = new DropStage.Eye(v(0.02f, 0.62f + 0.03f * Math.min(t, 1), 1.62f), v(0, 1.20f, 0.25f), v(-0.22f * (1 - off), 1, 0), 50);
        if (s < FULL || s > PAST) DropStage.figures(eye, v(0.25f, 0.3f, 1), look, (ps, buffers) -> {
            // he goes back from her fast, hangs there, and is drawn off further and further
            float far = 2.7f * (1 - (float) Math.exp(-3 * u)) * up(u, 0, 0.25f) + 0.25f * u + 4.2f * (float) Math.pow(Math.max(0, s - PAST - 0.15f), 2);
            Vector3f away = new Vector3f(eye.to()).sub(eye.at()).normalize(far);
            float pivot = Mth.lerp(fold, 1.0f, 2.0f);
            ps.translate(away.x + 0.85f * off * (1 - 0.85f * up(s, FULL, PAST)), away.y + 1 + 0.42f * off * (1 - 0.6f * up(s, FULL, PAST)), away.z);
            ps.mulPose(Axis.ZP.rotationDegrees(172 * up(u, 0.05f, 1.0f) + 48 * Math.max(0, u - 0.6f)));
            ps.mulPose(Axis.XP.rotationDegrees(34 * fold * Mth.sin(1.7f * u)));
            ps.translate(0, -pivot, 0);
            part = fold > 0.98f ? 2 : 0;
            if (fold > 0 && fold <= 0.98f) {
                part = 2;
                he(s, partial, ps, buffers);
                part = 1;
                ps.translate(0, 1.36, 0);
                ps.scale(Mth.lerp(fold, 1, 0.25f), 1 - fold, Mth.lerp(fold, 1, 0.25f));
                ps.translate(0, -1.36, 0);
            }
            he(s, partial, ps, buffers);
            part = 0;
        });
        b = DropStrokes.begin();
        if (s < PAST + 0.7f) {
            // it gathers at his mask, hangs, comes loose, and is over her
            float grown = up(s, UNDER + 0.40f, SWELLS), fall = Mth.clamp(u / (FULL - SWELLS), 0, 1), near = (float) Math.pow(fall, 3.2), by = up(s, PAST - 0.05f, PAST + 0.6f);
            float r = 0.19f * grown * grown + 0.17f * up(u, 0, 0.6f) + 3.0f * near, x = 0.04f - 0.26f * off - 0.60f * near - 5.2f * by, y = -0.12f - 0.04f * off - 1.6f * by;
            // a smaller one that came away with it, and runs into it again
            float side = 0.62f * up(u, 0, 0.5f) * (1 - 0.35f * up(u, 0.6f, 1.2f));
            if (u > 0 && near < 0.6f) b.drop(s + 3, x + side * (1 + r), y - 0.10f + 0.05f * u, 0.12f * up(u, 0, 0.3f) + 0.10f * off, 0.6f, x, y, 0.97f);
            b.drop(s, x, y, r, 0.55f * (1 - off), 0.02f, 0.12f, 1);
        }
        b.fill(0, up(s, ENDS - 0.36f, ENDS - 0.08f));
        b.end();
    }

    /** How far he has gone into his hat, so many seconds after he let go. */
    private static float fold(float u) {
        return up(u, 0.55f, 1.35f);
    }

    // ------------------------------------------------------------------------------------------------ him

    /** What of him is drawn: all, all but his hat, only his hat. */
    private static int part;

    private static void he(float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        // he goes nowhere, but his cloak and his hat are to feel the air he goes through
        Vec3 at = Minecraft.getInstance().player.position().add(0, goes(s, 1), goes(s, 0));
        him.setPos(at);
        him.xo = him.xOld = at.x;
        him.yo = him.yOld = at.y;
        him.zo = him.zOld = at.z;
        him.setYRot(0);
        him.yRotO = him.yBodyRot = him.yBodyRotO = him.yHeadRot = him.yHeadRotO = 0;
        ps.pushPose();
        Minecraft.getInstance().getEntityRenderDispatcher().render(him, 0, 0, 0, 0, partial, ps, buffers, LightTexture.FULL_BRIGHT);
        ps.popPose();
        buffers.endBatch();
    }

    /** How far he has gone by then, forwards and up. */
    private static float goes(float s, int way) {
        if (way == 0) return 1.9f * Math.min(s, EYE) + 0.7f * Math.max(0, Math.min(s, UNDER) - HANGS);
        return 0.55f * Math.max(0, Math.min(s, SWELLS) - HANGS) - 2.2f * Math.max(0, s - SWELLS);
    }

    /** Asked by his model while it is set: how he holds himself here; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), breath = Mth.sin(s * 1.25f);
        if (s < EYE) {
            // long slow steps, the knee before the foot, and the arms drawn back by the cloak
            float step = (s - COMES) * 2.9f, a = Mth.sin(step);
            return new Lean(0.30f + 0.04f * Mth.cos(step * 2), -0.10f, 0, 0.03f * a, new float[]{1.18f - 0.14f * a, 0, 0.42f}, new float[]{1.28f + 0.14f * a, 0, -0.46f}, 0.66f * a, -0.66f * a, part, 0.80f);
        }
        if (s < SIDE) {
            float open = swing(s - HANGS - 0.5f, 2.2f, 1.6f);
            return new Lean(0.12f + 0.22f * open, 0.2f, 0, 0.1f, arm(-0.10f, 0.45f + 0.95f * open + 0.05f * breath), arm(-0.10f, -0.35f - 0.80f * open - 0.05f * breath), 0.12f + 0.05f * breath, -0.10f - 0.05f * breath, part, 0.35f + 0.65f * open);
        }
        if (s < UNDER) {
            float open = 0.72f + 0.28f * swing(s - SPREADS + 0.25f, 2.6f, 2.0f), late = 0.72f + 0.28f * swing(s - SPREADS + 0.1f, 2.3f, 1.8f);
            return new Lean(0.42f * open, 0.34f, 0.10f, 0.20f + 0.03f * breath, arm(-0.38f, 1.62f * late), arm(-0.50f, -1.50f * open), 0.10f, -0.14f, part, open);
        }
        // over her; then his cloak is thrown up round him, his knees come up, and it all goes in
        float over = 0.8f + 0.2f * swing(s - UNDER + 0.2f, 2.4f, 2.0f), u = Math.max(0, s - SWELLS), back = swing(u, 3.4f, 3.6f), fold = fold(u);
        return new Lean(Mth.lerp(back, 0.62f * over, 0.25f) + 0.7f * fold, Mth.lerp(back, 0.42f, 0.2f) * (1 - fold), 0, 0.20f * over * (1 - fold),
                arm(-0.72f + 0.25f * back - 0.9f * fold, 1.42f + 0.05f * breath + 0.45f * back - 1.2f * fold), arm(-0.72f + 0.25f * back - 0.9f * fold, -1.42f - 0.05f * breath - 0.45f * back + 1.2f * fold),
                0.3f - 0.75f * back - 1.0f * fold, 0.1f - 0.35f * back - 1.1f * fold, part, 1 - 0.5f * fold);
    }

    private static float[] arm(float forward, float out) {
        return new float[]{forward, 0, out};
    }

    /** How far he bows from the hips, nods, turns and tilts his head; both arms' angles; both legs'; what of him is drawn; how far his cloak is spread between his arms. */
    public record Lean(float bow, float nod, float turn, float side, float[] right, float[] left, float rightLeg, float leftLeg, int part, float wings) {}

    /** His cloak held out by his arms: a sheet from the neck along each arm, hanging and billowing, pale at the hem, with a fringe. In his model's own measure. */
    public static void wings(StrangerEntity e, HumanoidModel<?> m, PoseStack ps, MultiBufferSource buffers, int light) {
        Lean l = lean(e);
        if (l == null || l.part == 2 || l.wings <= 0.02f) return;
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
                    int c = j == nv - 1 ? 0xCFC09A : j == nv - 2 ? 0x7D7056 : 0x1B1613;
                    Vector3f n = new Vector3f(p[i + 1][j]).sub(p[i][j]).cross(new Vector3f(p[i][j + 1]).sub(p[i][j])).normalize().mul(side);
                    quad(vc, pose, p[i][j], p[i + 1][j], p[i + 1][j + 1], p[i][j + 1], c, light, n);
                }
                for (int f = 0; f < 3; f++) {
                    float x0 = f / 3f + 0.04f, x1 = (f + 1) / 3f - 0.04f, l0 = 1.3f + 1.6f * DropStrokes.hash(i * 3 + f + side * 40);
                    Vector3f h0 = new Vector3f(p[i][nv]).lerp(p[i + 1][nv], x0), h1 = new Vector3f(p[i][nv]).lerp(p[i + 1][nv], x1), way = new Vector3f(p[i][nv]).sub(p[i][nv - 1]).normalize().mul(l0);
                    quad(vc, pose, h0, h1, new Vector3f(h1).lerp(h0, 0.3f).add(way), new Vector3f(h0).lerp(h1, 0.3f).add(way), 0xE3D7B2, light, new Vector3f(0, 0, -1));
                }
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, int light, Vector3f n) {
        for (Vector3f p : new Vector3f[]{a, b, c, d})
            vc.addVertex(pose, p.x / 16, p.y / 16, p.z / 16).setColor(0xFF000000 | rgb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }

    // ------------------------------------------------------------------------------------------------ his hand

    /** Large and near: a sleeve, a palm, four fingers and a thumb, each of plain blocks. It comes up from below and opens, finger after finger. */
    private static void handOf(PoseStack ps, VertexConsumer vc, float s, float reach, float gone) {
        float t = s - HAND, slow = 0.03f * Mth.sin(s * 1.3f);
        ps.translate(0.62 + 0.10 * (1 - reach), -1.92 + 1.02 * reach + 0.25 * gone, 0);
        ps.mulPose(Axis.ZP.rotation(-0.66f + 0.20f * reach + slow));
        ps.mulPose(Axis.YP.rotation(0.80f - 0.42f * reach));
        ps.mulPose(Axis.XP.rotation(-0.10f));
        block(ps, vc, -0.27f, -1.5f, -0.22f, 0.27f, -0.12f, 0.22f, 0x9A929B);
        block(ps, vc, -0.31f, -0.22f, -0.26f, 0.31f, -0.08f, 0.26f, 0x8A828C);
        block(ps, vc, -0.17f, -0.10f, -0.12f, 0.17f, 0.12f, 0.12f, 0xF1ECEA);
        ps.translate(0, 0.10, 0);
        ps.mulPose(Axis.XP.rotation(-0.16f + slow));
        block(ps, vc, -0.27f, 0, -0.10f, 0.27f, 0.50f, 0.10f, 0xF1ECEA);
        float[] long_ = {0.44f, 0.54f, 0.50f, 0.38f};
        for (int i = 0; i < 4; i++) {
            // the last finger opens first
            float open = swing(t - 0.10f - 0.09f * (3 - i), 3.6f, 3.4f), curl = Mth.lerp(open, 1.25f, 0.20f + 0.13f * i + 0.10f * (i == 0 ? -1 : 0)) + 0.04f * Mth.sin(s * 1.5f - i * 0.6f);
            ps.pushPose();
            ps.translate(-0.205 + 0.137 * i, 0.49, 0);
            ps.mulPose(Axis.ZP.rotation(0.22f - 0.15f * i));
            for (int j = 0; j < 3; j++) {
                float l = long_[i] * (j == 0 ? 0.44f : j == 1 ? 0.32f : 0.28f), w = 0.061f - 0.006f * j;
                ps.mulPose(Axis.XP.rotation(-curl * (j == 0 ? 0.55f : 0.8f)));
                block(ps, vc, -w, -0.01f, -w, w, l, w, 0xF1ECEA);
                ps.translate(0, l, 0);
            }
            ps.popPose();
        }
        ps.pushPose();
        ps.translate(-0.25, 0.10, -0.02);
        ps.mulPose(Axis.ZP.rotation(0.95f - 0.15f * swing(t - 0.3f, 3.2f, 3)));
        ps.mulPose(Axis.XP.rotation(-0.35f));
        block(ps, vc, -0.075f, 0, -0.075f, 0.075f, 0.24f, 0.075f, 0xF1ECEA);
        ps.translate(0, 0.23, 0);
        ps.mulPose(Axis.ZP.rotation(-0.35f));
        block(ps, vc, -0.064f, 0, -0.064f, 0.064f, 0.20f, 0.064f, 0xF1ECEA);
        ps.popPose();
    }

    /** Lit the same from all sides, as something cut out of paper. */
    private static void block(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
        PoseStack.Pose pose = ps.last();
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        for (int[] f : new int[][]{{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}}) for (int i : f)
            vc.addVertex(pose, c[i][0], c[i][1], c[i][2]).setColor(0xFF000000 | rgb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }

    // ------------------------------------------------------------------------------------------------ her

    /** How her body turns, slowly and never the same; her limbs only follow it, each later than the last. */
    private static float rolls(float s) {
        return 0.62f * Mth.sin(s * 0.55f + 0.6f) + 0.38f * Mth.sin(s * 0.83f + 2.1f);
    }

    private static float pitches(float s) {
        return 0.60f * Mth.sin(s * 0.47f) + 0.40f * Mth.sin(s * 0.91f + 1.2f);
    }

    /** What hangs loose is left behind by so many seconds. */
    private static float behind(float s, float late, boolean roll) {
        return roll ? rolls(s - late) - rolls(s) : pitches(s - late) - pitches(s);
    }

    private static float headX, headY, headZ;
    /** How far it is water she hangs in: there her arms do not hang but drift up before her. */
    private static float water;

    /** Nothing in her holds anything: arms and legs hang off her, and swing after her own slow turning. */
    private static void senseless(HumanoidModel<?> m, float s) {
        float r1 = behind(s, 0.55f, true), r2 = behind(s, 0.8f, true), p1 = behind(s, 0.5f, false), p2 = behind(s, 0.85f, false);
        // down is behind her: an arm that hangs goes backwards
        m.rightArm.xRot = Mth.lerp(water, 0.78f, -0.55f) + 0.55f * p2;
        m.rightArm.yRot = 0;
        m.rightArm.zRot = Mth.lerp(water, 0.72f, 1.05f) + 0.45f * r1;
        m.leftArm.xRot = Mth.lerp(water, 0.46f, -0.30f) + 0.60f * p1;
        m.leftArm.yRot = 0;
        m.leftArm.zRot = Mth.lerp(water, -1.12f, -2.05f) + 0.50f * r2;
        m.rightLeg.xRot = 0.42f + 0.45f * p1;
        m.leftLeg.xRot = 0.16f + 0.50f * p2;
        m.rightLeg.yRot = m.leftLeg.yRot = 0;
        m.rightLeg.zRot = 0.09f + 0.14f * r1;
        m.leftLeg.zRot = -0.07f + 0.14f * r2;
        m.head.xRot = headX = Mth.lerp(water, -0.46f, -0.22f) + 0.35f * p1;
        m.head.yRot = headY = 0.16f + 0.35f * r1;
        m.head.zRot = headZ = 0.10f + 0.20f * r2;
        m.hat.copyFrom(m.head);
        m.body.xRot = 0;
    }

    /**
     * She hangs there on her back, her head towards -z for {@code yaw} 0. {@code spread} is how far her hair stands out from her head as
     * in water, {@code hang} how far it hangs down.
     */
    private static void her(LocalPlayer p, float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers, Vector3f eye, Vec3 at, float yaw, float spread, float hang) {
        float body = p.yBodyRot, bodyO = p.yBodyRotO, head = p.yHeadRot, headO = p.yHeadRotO, x = p.getXRot(), xO = p.xRotO, y = p.getYRot(), yO = p.yRotO;
        p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.yRotO = 0;
        p.setYRot(0);
        p.setXRot(0);
        p.xRotO = 0;
        var inv = p.getInventory();
        ItemStack main = inv.items.get(inv.selected), off = inv.offhand.get(0), worn = inv.armor.get(EquipmentSlot.HEAD.getIndex());
        inv.items.set(inv.selected, ItemStack.EMPTY);
        inv.offhand.set(0, ItemStack.EMPTY);
        // her hat drifts by itself
        inv.armor.set(EquipmentSlot.HEAD.getIndex(), ItemStack.EMPTY);
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = (e, m) -> { if (e == p) senseless(m, s); };
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(Axis.YP.rotationDegrees(yaw + 5 * pitches(s * 0.7f + 3)));
        ps.mulPose(Axis.ZP.rotationDegrees(7 * rolls(s)));
        ps.mulPose(Axis.XP.rotationDegrees(-95 + 6 * pitches(s)));
        ps.translate(0, -0.95, 0);
        RenderType skin = RenderType.entityTranslucent(p.getSkin().texture());
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(p, 0, 0, 0, 0, partial, ps, type -> buffers.getBuffer(shut != null && type == skin ? RenderType.entityTranslucent(shut) : type), LightTexture.FULL_BRIGHT);
            hair(ps, buffers.getBuffer(RenderType.entityCutoutNoCull(PLAIN)), eye, s, spread, hang);
            buffers.endBatch();
        } finally {
            PoseOverride.hook = before;
            ps.popPose();
            inv.items.set(inv.selected, main);
            inv.offhand.set(0, off);
            inv.armor.set(EquipmentSlot.HEAD.getIndex(), worn);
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

    /** Her hat, wherever the stack is, turning over slowly about its own middle. */
    private static void herHat(LocalPlayer p, float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        ItemStack worn = p.getItemBySlot(EquipmentSlot.HEAD);
        if (worn.isEmpty() || wearer == null) return;
        wearer.getInventory().armor.set(EquipmentSlot.HEAD.getIndex(), worn);
        place(wearer, p.position());
        PoseOverride.Hook before = PoseOverride.hook;
        PoseOverride.hook = (e, m) -> {
            if (e != wearer) return;
            m.setAllVisible(false);
            for (ModelPart q : new ModelPart[]{m.head, m.hat}) q.setRotation(0, 0, 0);
        };
        ps.pushPose();
        ps.mulPose(Axis.ZP.rotationDegrees(-62 - 16 * s % 360));
        ps.mulPose(Axis.XP.rotationDegrees(24 + 11 * Mth.sin(s * 0.7f)));
        ps.translate(0, -1.95, 0);
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(wearer, 0, 0, 0, 0, partial, ps, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } finally {
            PoseOverride.hook = before;
            ps.popPose();
        }
    }

    private static void place(Entity e, Vec3 at) {
        e.setPos(at);
        e.xo = e.xOld = at.x;
        e.yo = e.yOld = at.y;
        e.zo = e.zOld = at.z;
    }

    // ------------------------------------------------------------------------------------------------ her hair, her lids

    private static ResourceLocation shut;
    private static final List<Integer> HAIR = new ArrayList<>();

    /** Her own skin with the lids down, and what colours her hair has; without any hair there is none to drift. */
    private static void shutEyes(LocalPlayer p) {
        HAIR.clear();
        shut = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            mc.getTextureManager().getTexture(p.getSkin().texture()).bind();
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w < 64 || h < 32 || w > 1024) return;
            NativeImage face = new NativeImage(w, h, false);
            RenderSystem.bindTexture(mc.getTextureManager().getTexture(p.getSkin().texture()).getId());
            face.downloadTexture(0, false);
            int k = w / 64;
            // the skin's own colour: the middle one of the lower half of the face
            List<Integer> low = new ArrayList<>();
            for (int x = 1; x < 7; x++) for (int y = 4; y < 7; y++) low.add(face.getPixelRGBA((8 + x) * k, (8 + y) * k));
            low.sort(java.util.Comparator.comparingInt(DropScene::bright));
            int own = low.get(low.size() * 3 / 5);
            // the eyes: two places on either side in the third to sixth row that are not of that colour, the lowest such row
            int row = -1;
            for (int y = 3; y <= 5; y++) if (apart(face, 9, y, own, k) + apart(face, 10, y, own, k) > 90 && apart(face, 13, y, own, k) + apart(face, 14, y, own, k) > 90) row = y;
            if (row > 0) {
                int lash = scaled(own, 0.36f), lid = scaled(own, 0.93f);
                // finer than the skin is: a lid is a line, and a whole dot of it would look like an open eye
                int f = Math.max(1, 4 / k);
                if (f > 1) {
                    NativeImage fine = new NativeImage(w * f, h * f, false);
                    for (int x = 0; x < w * f; x++) for (int y = 0; y < h * f; y++) fine.setPixelRGBA(x, y, face.getPixelRGBA(x / f, y / f));
                    face.close();
                    face = fine;
                    k *= f;
                }
                for (int x : new int[]{9, 10, 13, 14}) {
                    dot(face, x, 8 + row, lid, k);
                    // hanging a little lower towards the middle of the eye
                    for (int a = 0; a < k; a++) {
                        int end = x % 4 == 1 ? a : k - 1 - a, y = (9 + row) * k - k / 4 - (end < k / 2 ? k / 4 : 0);
                        for (int b = 0; b < Math.max(1, k / 4); b++) face.setPixelRGBA(x * k + a, y + b, lash);
                    }
                    if (row > 3 && apart(face, x, row - 1, own, k) > 60 && bright(face.getPixelRGBA(x * k, (7 + row) * k)) > bright(own) * 0.55f) dot(face, x, 7 + row, lid, k);
                }
            }
            for (int x = 8; x < 16; x += 2) for (int y = 0; y < 8; y += 2) {
                int over = face.getPixelRGBA((x + 32) * k, y * k), c = (over >>> 24) > 128 ? over : face.getPixelRGBA(x * k, y * k);
                HAIR.add((c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
            int mean = face.getPixelRGBA(11 * k, 3 * k);
            if (far(mean, own) < 36) HAIR.clear();
            shut = mc.getTextureManager().register("witchsatelier_shut_eyes", new DynamicTexture(face));
        } catch (RuntimeException e) {
            com.fimkov.witchsatelier.WitchsAtelier.LOGGER.warn("her eyes stay open", e);
        }
    }

    private static int bright(int c) {
        return (c & 255) + (c >> 8 & 255) + (c >> 16 & 255);
    }

    private static int far(int a, int b) {
        return Math.abs((a & 255) - (b & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a >> 16 & 255) - (b >> 16 & 255));
    }

    private static int apart(NativeImage i, int x, int row, int own, int k) {
        return far(i.getPixelRGBA(x * k, (8 + row) * k), own);
    }

    private static int scaled(int c, float f) {
        return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f);
    }

    private static void dot(NativeImage i, int x, int y, int c, int k) {
        for (int a = 0; a < k; a++) for (int b = 0; b < k; b++) i.setPixelRGBA(x * k + a, y * k + b, c);
    }

    /** Locks from the back and the crown of her head, flat, each swinging later towards its end. */
    private static void hair(PoseStack ps, VertexConsumer vc, Vector3f eye, float s, float spread, float hang) {
        if (HAIR.isEmpty()) return;
        // from here on as the game's own renderer goes down to the head of the model
        Matrix4f m = new Matrix4f(ps.last().pose()).rotateY(Mth.PI).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0).rotateZ(headZ).rotateY(headY).rotateX(headX);
        Vector3f middle = m.transformPosition(new Vector3f(0, -4 / 16f, 0));
        PoseStack.Pose flat = new PoseStack().last();
        for (int i = 0; i < (water > 0 ? 84 : 34); i++) {
            float h = DropStrokes.hash(i + 1), g = DropStrokes.hash(i * 1.7f + 5), k = DropStrokes.hash(i * 2.9f + 8);
            Vector3f root = i % 3 == 0 ? new Vector3f((h - 0.5f) * 8, -8.05f, -2.5f + 6.5f * g) : i % 3 == 1 ? new Vector3f((h - 0.5f) * 8, -8 + 5 * g, 4.05f) : new Vector3f(h < 0.5f ? -4.05f : 4.05f, -8 + 4 * g, -1.5f + 5.5f * k);
            m.transformPosition(root.div(16));
            Vector3f out = new Vector3f(root).sub(middle).normalize();
            float l = (0.30f + 0.26f * k) * (1 + 0.55f * water), w = (0.020f + 0.016f * g) * (1 - 0.55f * water);
            int rgb = HAIR.get(i % HAIR.size()), n = 12;
            Vector3f was = null, wasSide = null;
            for (int j = 0; j <= n; j++) {
                float u = j / (float) n, late = s - 0.7f * u;
                Vector3f p = new Vector3f(root).add(new Vector3f(out).mul(l * spread * u * (1.25f - 0.45f * u) + 0.02f * u));
                p.add(0, -l * hang * u * (0.55f + 0.45f * u), 0);
                p.add(0.05f * u * Mth.sin(late * 1.1f + i * 0.35f + 2.4f * u), 0.035f * u * Mth.sin(late * 0.9f + i * 0.5f + 1.7f * u), 0.05f * u * Mth.cos(late * 0.95f + i * 0.3f + 2.0f * u));
                Vector3f tan = was == null ? new Vector3f(out) : new Vector3f(p).sub(was), side = tan.cross(new Vector3f(eye).sub(p));
                if (side.lengthSquared() < 1e-9f) side.set(1, 0, 0);
                side.normalize().mul(w * (1 - 0.75f * u * u));
                if (was != null) {
                    Vector3f[] c = {new Vector3f(was).add(wasSide), new Vector3f(p).add(side), new Vector3f(p).sub(side), new Vector3f(was).sub(wasSide)};
                    for (Vector3f q : c) vc.addVertex(flat, q.x, q.y, q.z).setColor(0xFF000000 | rgb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(out.x * 0.5f, 0.85f, out.z * 0.5f);
                }
                was = p;
                wasSide = side;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ for the harness

    static String debugState() {
        return running ? "drop " + s() : "";
    }

    /** The scene alone, wherever she stands, as at that tick; below 0 it is over. */
    public static void debugAlone(LocalPlayer p, List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts, float tick) {
        if (tick < 0 || tick >= LabyrinthEnd.HOME - LabyrinthEnd.DROP) {
            alone = -1;
            if (running) finish();
            return;
        }
        if (!running) play(p, boxes, posts);
        alone = tick;
        tick((tick + LabyrinthEnd.DROP) / 20f);
    }
}
