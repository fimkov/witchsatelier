package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.PenBenchScreen;
import com.fimkov.witchsatelier.client.QuireMenuScreen;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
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
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * What the one he comes to never knows of, told in five long shots by the game's own figures: she sinks through black water; behind
 * her the wheel of his seal lights up, and he comes up before it and puts out his hand; from the hand spreads light, and it is the
 * golden city, hanging upside down; he bends over her out of it; and out of the shadow under his brim something dark comes loose and
 * falls towards her until there is nothing else. What the dark was, nothing here says, nor anywhere else: whoever wants to know will
 * find out by herself.
 * <p>
 * It is on the clock of the whole end ({@link LabyrinthEnd}).
 * {@link DropStage} is where it is played, {@link DropBody} she, {@link DropAir} what is round them, {@link DropCity} the city.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds from the first black: his seal lights up; he puts out his hand; it is gold; he bends over her; we are where she is; it lets go; it is all there is. */
    private static final float COMES = 5.6f, REACH = 8.9f, GOLD = 10.9f, BENDS = 13.7f, UNDER = 18.5f, LETS_GO = 19.9f, FULL = 21.6f, ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;

    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final ResourceLocation HAT = ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "textures/entity/stranger_hat.png");
    private static final Vector3f UP = new Vector3f(0, 1, 0);

    private static boolean running;
    /** Whether her hands have been still since she may cut it short: what was held down before asks for nothing. When she asked last. */
    private static boolean still;
    private static float asked;
    private static StrangerEntity him;
    /** Nobody, who wears her hat while it drifts beside her. */
    private static RemotePlayer wearer;
    private static DropBody sinking, lying;
    /** His hat with the eye in a colour nothing else has, by which it is found and lit. */
    private static ResourceLocation eyed;
    private static boolean looked;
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

    /** Made one after another in the seconds before, so that the first black does not halt: {@code left} is how many ticks there are still. */
    static void prepare(LocalPlayer p, List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts, int left) {
        if (town == null) town = new DropCity(boxes, posts);
        if (left <= 80 && !looked) {
            looked = true;
            DropBody.shutEyes(p);
            openEye();
            sinking = new DropBody(true, DropScene::sinks);
            lying = DropBody.seen(DropScene::floats, s -> up((float) s, 12.2f, 13.0f) * (1 - up((float) s, 14.6f, 15.4f)));
        }
        if (left <= 60 && him == null) {
            him = ModEntities.STRANGER.get().create(p.level());
            if (him != null) him.debugSeat(StrangerEntity.STANDING, false);
            wearer = new RemotePlayer(p.clientLevel, p.getGameProfile());
            wearer.setInvisible(true);
        }
        if (left <= 40) town.take(left <= 0);
        if (left <= 20) DropStage.warm();
    }

    static void play(LocalPlayer p, List<LabyrinthPlan.Box> boxes, List<LabyrinthPlan.Post> posts) {
        prepare(p, boxes, posts, 0);
        running = true;
        still = false;
        asked = -9;
        heard = 0;
        hung = null;
        shutBags();
    }

    static void finish() {
        if (town != null) DropStage.close();
        running = looked = false;
        him = null;
        wearer = null;
        sinking = lying = null;
        if (town != null) town.close();
        town = null;
        DropBody.forget();
        if (eyed != null) Minecraft.getInstance().getTextureManager().release(eyed);
        eyed = null;
    }

    private static void openEye() {
        try (var in = Minecraft.getInstance().getResourceManager().open(HAT)) {
            NativeImage hat = NativeImage.read(in);
            int k = hat.getWidth() / 128;
            // the outline of the eye on its band, and what is in the middle of it
            for (int x = 25 * k; x < 33 * k; x++) for (int y = 40 * k; y < 45 * k; y++) {
                int c = hat.getPixelRGBA(x, y);
                if ((c & 255) < 115) hat.setPixelRGBA(x, y, 0xFFFF00FF);
            }
            eyed = Minecraft.getInstance().getTextureManager().register("witchsatelier_drop_eye", new DynamicTexture(hat));
        } catch (java.io.IOException | RuntimeException e) {
            com.fimkov.witchsatelier.WitchsAtelier.LOGGER.warn("the eye on his hat stays dark", e);
        }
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
        return Math.max(up(s, -1.1f, -0.05f) * (1 - up(s, 0, 0.1f)), up(s, FULL, FULL + 0.1f));
    }

    static void tick(float t) {
        if (!running) return;
        if (him != null) him.tickCount++;
        if (wearer != null) wearer.tickCount++;
        float s = t - LabyrinthEnd.DROP / 20f;
        var o = Minecraft.getInstance().options;
        if (s * 20 >= LabyrinthEnd.HURRY - LabyrinthEnd.DROP && !o.keyAttack.isDown() && !o.keyUse.isDown() && !o.keyPickItem.isDown()) still = true;
        float[] at = {0.05f, 2.0f, 4.3f, 5.0f, 8.9f, 9.9f, 11.3f, 12.4f, 12.9f, 14.6f, 16.0f, 17.6f, LETS_GO - 0.05f, LETS_GO + 0.35f, FULL - 0.35f};
        for (; heard < at.length && s >= at[heard]; heard++) switch (heard) {
            // muffled, as under water; then the light
            case 0 -> RecruitScene.ui(SoundEvents.AMBIENT_UNDERWATER_ENTER, 0.5f, 0.28f);
            case 1 -> RecruitScene.ui(SoundEvents.BEACON_AMBIENT, 0.5f, 0.45f);
            case 2 -> RecruitScene.ui(SoundEvents.CONDUIT_ACTIVATE, 0.5f, 0.65f);
            case 3 -> RecruitScene.ui(SoundEvents.BELL_RESONATE, 0.5f, 0.35f);
            // his steps on nothing, nearer each time
            case 4, 5 -> RecruitScene.ui(SoundEvents.AMETHYST_BLOCK_STEP, 0.5f, 0.12f);
            case 6, 7 -> RecruitScene.ui(SoundEvents.AMETHYST_BLOCK_STEP, 0.5f, 0.26f);
            case 8 -> RecruitScene.ui(SoundEvents.BEACON_AMBIENT, 0.45f, 0.45f);
            case 9 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.6f, 0.65f);
            case 10 -> RecruitScene.ui(SoundEvents.BELL_BLOCK, 0.5f, 0.05f);
            case 11 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.55f);
            // the one drop
            case 12 -> RecruitScene.ui(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, 0.9f, 0.55f);
            case 13 -> RecruitScene.ui(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.40f);
            default -> RecruitScene.ui(SoundEvents.AMBIENT_UNDERWATER_ENTER, 0.5f, 0.35f);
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
                DropAir.fill(0, 1);
                if (s < FULL + 0.05f) seen(p, s, partial);
            });
        } finally {
            mc.options.entityShadows().set(shadows);
        }
    }

    // ------------------------------------------------------------------------------------------------ through her own eyes

    /** How far her eyes are open, second by second. Whenever they fall shut he is nearer when they open. */
    private static final float[][] LIDS = {{0, 0}, {1.5f, 0}, {2.5f, 0.30f}, {3.1f, 0.24f}, {3.6f, 0}, {4.2f, 0}, {5.2f, 0.62f}, {5.7f, 0.48f}, {6.6f, 0.95f}, {8.2f, 0.95f}, {8.36f, 0}, {8.62f, 0}, {8.95f, 0.95f}, {10.5f, 0.90f}, {10.68f, 0}, {11.0f, 0}, {11.45f, 0.92f}, {13.5f, 0.85f}, {13.8f, 0}, {14.3f, 0}, {15.0f, 0.80f}, {16.6f, 0.92f}, {18.6f, 0.74f}, {19.4f, 1.0f}, {30, 1.0f}};
    /** Where in that he stands how far off, with nothing seen in between. */
    private static final float FAR1 = 8.5f, FAR2 = 10.85f, OVER = 14.0f;

    private static float open(float s) {
        for (int i = 1; i < LIDS.length; i++) if (s < LIDS[i][0]) return Mth.lerp(up(s, LIDS[i - 1][0], LIDS[i][0]), LIDS[i - 1][1], LIDS[i][1]);
        return 1;
    }

    /** She lies on her back in the air, her eyes always in the same place: all that turns turns about them. */
    private static void floats(float s, Vector3f place, Quaternionf turn) {
        turn.rotationY((90 + 7 * Mth.sin(s * 0.62f + 1)) * Mth.DEG_TO_RAD).rotateZ((10 * Mth.sin(s * 0.71f)) * Mth.DEG_TO_RAD).rotateX((-84 + 7 * Mth.sin(s * 0.83f + 2)) * Mth.DEG_TO_RAD);
        turn.transform(place.set(0, 0.42f, 0.30f)).negate();
    }

    /** Her head lolls: from the city over her down to where her feet are and he comes from, then up again to his face. Always late, never quite still. */
    private static DropStage.Eye hers(float s) {
        float look = Mth.lerp(up(s, 3.4f, 6.9f), 58, 8) + 7 * up(s, 11.0f, 12.5f) * (1 - up(s, 12.8f, 13.6f)) + 20 * up(s, 13.9f, 15.4f) + 2.6f * Mth.sin(s * 0.83f) + 1.4f * Mth.sin(s * 1.9f + 1);
        float side = Mth.lerp(up(s, 3.0f, 6.6f), -24, 0) + 3.4f * Mth.sin(s * 0.57f + 0.6f), roll = Mth.lerp(up(s, 3.2f, 7.4f), 34, 0) + 5.5f * Mth.sin(s * 0.47f + 2) - 7 * up(s, 14, 16.5f);
        Quaternionf q = new Quaternionf().rotationY(side * Mth.DEG_TO_RAD).rotateZ(look * Mth.DEG_TO_RAD).rotateX(roll * Mth.DEG_TO_RAD);
        return new DropStage.Eye(v(0, 0, 0), q.transform(v(1, 0, 0)), q.transform(v(0, 1, 0)), 66);
    }

    /** Where he is: far off among the pillars, then near, then her feet, then over her. */
    private static void comes(float s, PoseStack ps) {
        if (s < OVER) {
            float d = s < FAR1 ? 27 - 1.3f * (s - 5) : s < FAR2 ? 11.5f - 1.1f * (s - FAR1) : 5.0f - 0.62f * (s - FAR2);
            ps.translate(d, 0.045f * d - 0.80f + 0.05f * Mth.sin(s * 2.3f), 0.05f * d * Mth.sin(s * 0.3f));
            ps.mulPose(Axis.YP.rotationDegrees(-90 + 3 * Mth.sin(s * 0.7f)));
            ps.mulPose(Axis.ZP.rotationDegrees(2.5f * Mth.sin(s * 1.15f)));
            return;
        }
        // head first over her, feet far behind; when it is done he goes back slowly the way he came
        float u = s - OVER, near = swing(u - 0.7f, 1.2f, 1.15f), gone = Math.max(0, s - LETS_GO), d = Mth.lerp(near, 2.15f, 1.02f) + 1.1f * gone * gone;
        ps.translate(d, Mth.lerp(near, 0.80f, 0.62f) + 0.03f * Mth.sin(s * 1.1f) + 0.35f * gone * gone, 0.05f + 0.05f * Mth.sin(s * 0.6f));
        ps.mulPose(Axis.YP.rotationDegrees(-90 + 5 * Mth.sin(s * 0.45f)));
        ps.mulPose(Axis.ZP.rotationDegrees(-9 * near + 3 * Mth.sin(s * 0.8f)));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(near, 16, 44) - 14 * up(gone, 0, 1.4f)));
        ps.translate(0, -1.62, 0);
    }

    private static void seen(LocalPlayer p, float s, float partial) {
        float open = open(s);
        if (open <= 0.01f) return;
        var eye = hers(s);
        // it takes a while until she sees anything clearly, and after every blink a moment
        float dim = 1 - up(s, 2.4f, 6.4f), blur = 26 * dim + 10 * (1 - up(open, 0.3f, 0.9f)) + 7 * up(s, OVER, OVER + 1.5f);
        DropStage.city(overCity(eye), town, blur);
        DropAir.specks(eye, s, 0.7f, 0x5A421A);
        var look = new DropStage.Look();
        look.gold = 1;
        look.rim = 0.9f;
        look.expose = 1.0f;
        look.haze = 0.04f;
        if (s > 4.5f) {
            var his = new DropStage.Look();
            his.gold = 1;
            his.rim = 0.9f;
            his.expose = s < FAR1 ? 0.5f : s < FAR2 ? 0.62f : s < OVER ? 0.8f : 1.05f;
            his.haze = s < FAR1 ? 0.12f : 0.05f;
            DropStage.figures(eye, v(-0.35f, 0.75f, 0.65f), his, (ps, buffers) -> {
                ps.pushPose();
                comes(s, ps);
                he(s, partial, ps, buffers);
                ps.popPose();
            });
        }
        DropStage.figures(eye, v(0.1f, 0.8f, 0.6f), look, (ps, buffers) -> lying.draw(p, s, partial, ps, buffers));
        drop(eye, s, Math.max(0, s - LETS_GO));
        DropAir.fill(0xFFF8DC, 0.6f * dim * up(s, 1.4f, 2.4f) + 0.30f * (1 - up(open, 0.2f, 0.9f)));
        DropAir.lids(open, 0.03f * Mth.sin(s * 0.7f));
        DropAir.fill(0, up(s, FULL - 0.12f, FULL));
    }

    private static Lean leans(float s) {
        float breath = Mth.sin(s * 1.15f), later = Mth.sin(s * 1.15f - 0.9f);
        if (s < OVER) {
            // long slow steps on nothing
            float a = Mth.sin(s * 2.5f), b = Mth.sin(s * 2.5f - 0.7f);
            return new Lean(0.16f + 0.03f * b, 0.06f + 0.04f * a, 0.06f * b, 0.07f * b, new float[]{0.18f - 0.42f * b, 0, 0.28f + 0.06f * later}, new float[]{0.18f + 0.42f * b, 0, -0.28f - 0.06f * later}, 0.62f * a, -0.62f * a, 0, 0.42f + 0.06f * later);
        }
        // he looks at her, his head going slowly to one side; a hand comes up to her face, and then both arms open
        float u = s - OVER, tilt = swing(u - 1.3f, 1.5f, 1.2f), hand = swing(u - 1.1f, 1.7f, 1.6f) * (1 - up(u, 3.4f, 4.6f)), wide = swing(u - 3.5f, 1.5f, 1.3f), back = up(s, LETS_GO, FULL);
        return new Lean(0.10f + 0.06f * breath, -0.42f + 0.06f * later + 0.15f * back, 0.10f * tilt + 0.05f * later, 0.24f * tilt - 0.14f * wide + 0.05f * breath,
                new float[]{-0.15f - 1.35f * hand - 0.45f * wide, -0.25f * hand, 0.30f - 0.15f * hand + 0.95f * wide + 0.06f * breath}, new float[]{0.05f - 0.45f * wide, 0, -0.38f - 0.90f * wide - 0.06f * later},
                0.18f + 0.10f * later, -0.08f + 0.10f * breath, 0, 0.45f + 0.45f * wide + 0.05f * later);
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    // ------------------------------------------------------------------------------------------------ the first shot: in the dark

    /** How she sinks: in from above, slower and slower beside us who sink with her, turning round and over, her head a little lower. */
    private static void sinks(float s, Vector3f place, Quaternionf turn) {
        float t = Math.max(s, -2), away = up(s, COMES - 0.6f, REACH);
        place.set(0.30f - 0.06f * t - 0.35f * away + 0.10f * Mth.sin(t * 0.55f), 2.7f * (float) Math.exp(-0.62f * t) + 0.09f * Mth.sin(t * 0.8f) - 0.22f * away, 0.4f * away);
        turn.rotationY((62 + 4.2f * t + 5 * Mth.sin(t * 0.52f)) * Mth.DEG_TO_RAD).rotateZ((14 + 11 * Mth.sin(t * 0.47f + 0.4f)) * Mth.DEG_TO_RAD).rotateX((-90 - 10 + 17 * Mth.sin(t * 0.60f - 0.9f)) * Mth.DEG_TO_RAD);
    }

    /** Goes down with her and slowly round her, and lets the one behind her into the picture. */
    private static DropStage.Eye beside(float s) {
        float k = Mth.clamp(s / GOLD, 0, 1), a = (-34 + 48 * Mth.lerp(0.5f, k, k * k * (3 - 2 * k))) * Mth.DEG_TO_RAD, off = 4.7f - 0.25f * up(s, 0, 5) + 1.5f * up(s, 4.8f, 8.6f) - 1.1f * up(s, REACH, GOLD + 1), b = Mth.lerp(k, 0.36f, 0.10f);
        Vector3f to = v(0, 0.05f, 0).lerp(v(0.30f, 0.42f, -0.8f), up(s, COMES - 0.6f, REACH));
        return new DropStage.Eye(v(Mth.sin(a) * Mth.cos(b), Mth.sin(b), Mth.cos(a) * Mth.cos(b)).mul(off).add(to), to, UP, 40);
    }

    private static final float SEAL = 5.0f;

    private static void dark(LocalPlayer p, float s, float partial) {
        var eye = beside(s);
        float in = up(s, 0.05f, 1.2f), lit = up(s, COMES, COMES + 2.2f), grows = up(s, REACH + 0.7f, GOLD), sinks = 0.55f + 1.3f * (float) Math.exp(-0.5f * s);
        DropAir.seal(eye, new Matrix4f().translation(0.55f, 0.95f, -12).rotateY(0.10f).rotateX(-0.05f), SEAL, s, up(s, COMES, COMES + 2.6f), 0.50f * lit);
        DropAir.bubbles(eye, s, sinks, 0.75f * in, false);
        if (lit > 0) {
            var look = new DropStage.Look();
            look.warm = grows;
            look.cold = 1.7f * up(s, COMES + 0.3f, COMES + 2.2f);
            look.light.set(-0.25f, 1, -0.25f);
            DropStage.figures(eye, v(0.2f, 1, 0.4f), look, (ps, buffers) -> {
                // he comes on evenly and stops slowly
                float t = s - COMES, come = 1 - (float) Math.exp(-0.42f * t);
                ps.translate(0.62 + 0.25 * (1 - come), -0.22 + 0.07 * Mth.sin(s * 1.1f), -10 + 8.8 * come);
                ps.mulPose(Axis.YP.rotationDegrees(-4 + 3 * Mth.sin(s * 0.5f)));
                he(s, partial, ps, buffers);
            });
        }
        var look = new DropStage.Look();
        look.cold = in;
        look.warm = grows;
        DropStage.figures(eye, v(0.3f, 1, -0.3f), look, (ps, buffers) -> {
            sinking.draw(p, s, partial, ps, buffers);
            sinking.hat(p, wearer, partial, ps, buffers, s - 1.5f, v(-0.13f, 0.17f, -0.06f), true);
        });
        DropAir.bubbles(eye, s, sinks, 0.75f * in, true);
        if (grows > 0 || s > REACH) {
            Vector3f at = eye.project(hand);
            float k = up(s, REACH + 0.5f, REACH + 1.3f), all = (float) Math.pow(Mth.clamp((s - REACH - 0.9f) / (GOLD - REACH - 0.9f), 0, 1), 2.2);
            DropAir.glow(at.x, at.y, 0.10f + 0.25f * k + 5.5f * all, 0xFFE9B4, 0.55f * k + 0.45f * all);
            DropAir.glow(at.x, at.y, 0.03f + 0.09f * k + 3.6f * all, 0xFFFBEA, k);
            DropAir.fill(0xFFF8DC, up(s, GOLD - 0.35f, GOLD - 0.02f));
        }
    }

    // ------------------------------------------------------------------------------------------------ the second, that goes on to the end: in the gold

    /** She lies in the air, her head to the left where nothing is, and rises and falls as if somebody breathed for her. */
    private static void lies(float s, Vector3f place, Quaternionf turn) {
        place.set(0.70f + 0.05f * Mth.sin(s * 0.5f), 0.07f * Mth.sin(s * 0.85f), 0);
        turn.rotationY((90 + 9 * Mth.sin(s * 0.42f + 1)) * Mth.DEG_TO_RAD).rotateZ((13 + 9 * Mth.sin(s * 0.55f)) * Mth.DEG_TO_RAD).rotateX((-90 + 7 * Mth.sin(s * 0.7f + 2)) * Mth.DEG_TO_RAD);
    }

    /** From far among the pillars to the two of them in one long way, and then round under him, to where she looks from. */
    private static DropStage.Eye near(float s) {
        float u = Mth.clamp((s - GOLD) / (UNDER + 0.4f - GOLD), 0, 1), off = 30 * (float) Math.pow(4.1f / 30, 1 - (float) Math.pow(1 - u, 1.55)), k = u * u * (3 - 2 * u);
        float a = Mth.lerp(k, -20, 8) * Mth.DEG_TO_RAD, b = Mth.lerp(k, 8, 8) * Mth.DEG_TO_RAD;
        Vector3f to = v(0.15f, Mth.lerp(k, 2.1f, 0.55f), 0), at = v(Mth.sin(a) * Mth.cos(b), Mth.sin(b), Mth.cos(a) * Mth.cos(b)).mul(off).add(to), up = v(0, 1, 0);
        float w = up(s, UNDER, LETS_GO + 0.1f);
        if (w > 0) {
            at.lerp(v(0.05f, 0.33f, 0.02f), w).add(0, 0.35f * Mth.sin(w * Mth.PI), 0);
            to.lerp(new Vector3f(hung == null ? mask : hung).add(0.05f, 0.1f, 0.08f), up(s, UNDER - 0.1f, LETS_GO - 0.2f));
            up.lerp(v(0, 0, 1), w).normalize();
        }
        // he hangs head down: the picture turns over slowly, until it is he who stands upright
        float roll = up(s, UNDER - 1.7f, LETS_GO + 0.3f);
        if (roll > 0) {
            Vector3f way = new Vector3f(to).sub(at).normalize();
            up.rotateAxis(-155 * roll * Mth.DEG_TO_RAD, way.x, way.y, way.z);
        }
        return new DropStage.Eye(at, to, up, Mth.lerp(w, 42, 58));
    }

    /** Seen from the city's side of it: there up is down. */
    private static DropStage.Eye overCity(DropStage.Eye e) {
        Vector3f o = new Vector3f(town.over).add(0, 0, -60);
        return new DropStage.Eye(v(-e.at().x, -e.at().y, e.at().z).add(o), v(-e.to().x, -e.to().y, e.to().z).add(o), v(-e.up().x, -e.up().y, e.up().z), e.fov());
    }

    private static void gold(LocalPlayer p, float s, float partial) {
        var eye = near(s);
        float close = up(s, GOLD + 1.5f, UNDER), below = up(s, UNDER + 0.2f, LETS_GO), gone = Math.max(0, s - LETS_GO);
        DropStage.city(overCity(eye), town, 9 * close);
        DropAir.glare(s, below);
        DropAir.specks(eye, s, 0.7f * (1 - below), 0x5A421A);
        var look = new DropStage.Look();
        look.gold = 1;
        look.expose = Mth.lerp(close, 0.55f, 1.05f);
        look.rim = 0.9f;
        look.haze = 0.03f + 0.20f * up(gone, 0.2f, 1.6f);
        DropStage.figures(eye, v(0.35f, 0.75f, 0.65f), look, (ps, buffers) -> {
            ps.pushPose();
            over(s, ps);
            float fold = fold(gone);
            if (fold > 0) {
                ps.translate(0, Mth.lerp(fold, 0, -0.55f), 0);
                part = 2;
                he(s, partial, ps, buffers);
                part = 1;
                ps.translate(0, 1.40, 0);
                ps.scale(Mth.lerp(fold, 1, 0.22f), Math.max(0.001f, 1 - fold), Mth.lerp(fold, 1, 0.22f));
                ps.translate(0, -1.40, 0);
            }
            if (fold < 0.98f) he(s, partial, ps, buffers);
            part = 0;
            ps.popPose();
            // from where she lies she does not see herself
            if (s < LETS_GO - 0.35f) {
                lying.draw(p, s, partial, ps, buffers);
                lying.hat(p, wearer, partial, ps, buffers, s - GOLD + 4, v(2.15f + 0.03f * (s - GOLD), 0.75f + 0.04f * (s - GOLD) + 0.05f * Mth.sin(s * 0.7f), -0.7f), false);
            }
        });
        drop(eye, s, gone);
        DropAir.fill(0xFFF8DC, 1 - up(s, GOLD, GOLD + 1.5f));
        DropAir.fill(0, up(s, FULL - 0.12f, FULL));
    }

    private static Vector3f hung;

    /** It gathers under his brim, hangs, comes loose, and comes down on her. */
    private static void drop(DropStage.Eye eye, float s, float gone) {
        float grown = up(s, UNDER - 1.5f, LETS_GO - 0.3f);
        if (grown <= 0) return;
        if (gone <= 0 || hung == null) hung = new Vector3f(mask);
        Vector3f from = new Vector3f(hung);
        float r = 0.085f * (float) Math.sqrt(grown), fall = Mth.clamp(gone / (FULL - LETS_GO), 0, 1), k = 0.12f * fall + 0.88f * fall * fall * fall;
        Vector3f at = new Vector3f(from).add(0, -0.75f * r - 0.10f * up(s, LETS_GO - 0.7f, LETS_GO), 0).lerp(new Vector3f(eye.at()).add(0.0f, 0.02f, 0.0f), k);
        if (gone > 0 && at.distance(eye.at()) < 1.5f * r * (1 + 0.9f * fall)) {
            DropAir.fill(0, 1);
            return;
        }
        // it holds on to him by a thread, that then goes back into it
        float tail = 0.55f * grown + 0.9f * up(s, LETS_GO - 0.6f, LETS_GO + 0.12f) - 1.25f * swing(gone - 0.12f, 5.0f, 2.6f);
        var look = new DropStage.Look();
        look.plain = true;
        look.gold = 1;
        // from up on the left as we see it: a light in the middle of it would make an eye of it
        Vector3f way = new Vector3f(eye.to()).sub(eye.at()).normalize(), right = new Vector3f(way).cross(eye.up()).normalize(), sun = new Vector3f(right).mul(-0.8f).add(new Vector3f(right).cross(way).mul(1.0f)).sub(way.mul(0.25f));
        DropStage.figures(eye, sun, look, (ps, buffers) -> new DropAir.Drop(at, r * (1 + 0.9f * fall), new Vector3f(from).add(0, 0.05f, 0), Math.max(-0.15f, tail), s).draw(eye.at(), sun.normalize(new Vector3f())));
    }

    /** How far he has gone into his hat, so many seconds after he let go. */
    private static float fold(float u) {
        return up(u, 0.35f, 1.15f);
    }

    // ------------------------------------------------------------------------------------------------ him

    /** What of him is drawn: all, all but his hat, only his hat. */
    private static int part;
    /** Where his right hand was drawn last, and the shadow under his brim. */
    private static final Vector3f hand = new Vector3f(), mask = new Vector3f();

    /**
     * The city over her is the ground to him: he hangs from it head down, and bends over her until his face is over hers. Then he falls
     * back up into it, turning over.
     */
    private static void over(float s, PoseStack ps) {
        float u = Math.max(0, s - LETS_GO), bends = swing(s - BENDS, 1.35f, 1.25f), far = 3.4f * (1 - (float) Math.exp(-1.5f * u)) * up(u, 0, 0.5f) + 1.1f * u * u;
        ps.translate(Mth.lerp(bends, 0.10f, -0.12f) + 0.30f * u, Mth.lerp(bends, 2.35f, 1.62f) + 0.05f * Mth.sin(s * 0.9f + 1) + far, Mth.lerp(bends, -0.30f, 0.02f) + 0.20f * u);
        ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(bends, 62, 78) + 4 * Mth.sin(s * 0.45f) + 40 * u * u / (u + 0.8f)));
        ps.mulPose(Axis.ZP.rotationDegrees(-Mth.lerp(bends, 180, 154) + 3 * Mth.sin(s * 0.6f) + 95 * u * u / (u + 0.7f)));
        ps.mulPose(Axis.YP.rotationDegrees(90));
        ps.translate(0, -1.36, 0);
    }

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
        Minecraft.getInstance().getEntityRenderDispatcher().render(him, 0, 0, 0, 0, partial, ps, type -> buffers.getBuffer(false && eyed != null && type == RenderType.entityCutoutNoCull(HAT) ? RenderType.entityCutoutNoCull(eyed) : type), LightTexture.FULL_BRIGHT);
        ps.popPose();
        buffers.endBatch();
    }

    /** How far he has gone by then, forwards and up. */
    private static float goes(float s, int way) {
        if (way == 0) return 1.5f * Math.min(s, REACH) + 0.8f * Math.max(0, Math.min(s, LETS_GO) - GOLD);
        return -0.9f * Math.min(s, GOLD) - 2.6f * Math.max(0, s - LETS_GO);
    }

    /** Asked by his model while it is set: how he holds himself here; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), breath = Mth.sin(s * 1.15f), later = Mth.sin(s * 1.15f - 0.9f);
        if (s < FULL + 1) return leans(s);
        if (s < GOLD) {
            // long slow steps on nothing that die away; then the arm comes up, a little too far, and settles
            float step = (s - COMES) * 2.3f, walk = 1 - up(s, REACH - 1.2f, REACH + 0.2f), a = Mth.sin(step) * walk, r = swing(s - REACH + 0.2f, 2.3f, 2.1f);
            return new Lean(0.10f + 0.10f * walk + 0.10f * r, 0.12f + 0.03f * breath, 0, 0.05f * breath, new float[]{Mth.lerp(r, 0.35f - 0.25f * a, -1.34f + 0.04f * breath), 0.85f * r, Mth.lerp(r, 0.38f + 0.05f * later, 0.10f)},
                    new float[]{0.35f + 0.25f * a + 0.25f * r, 0, -0.42f - 0.05f * later - 0.20f * r}, 0.46f * a + 0.05f * later, -0.46f * a - 0.10f - 0.05f * later, part, 0.45f + 0.25f * r + 0.04f * later);
        }
        // arms open late and one after the other; when he lets go they are thrown up, his knees come up, and it all goes in
        float open = 0.35f + 0.65f * swing(s - BENDS + 0.3f, 1.7f, 1.5f), late = 0.35f + 0.65f * swing(s - BENDS, 1.6f, 1.4f), u = Math.max(0, s - LETS_GO), back = swing(u, 2.6f, 2.6f), fold = fold(u), bent = swing(s - BENDS - 0.2f, 1.4f, 1.3f);
        return new Lean(0.10f + 0.12f * bent + 0.5f * fold, (-0.10f - 0.30f * bent + 0.04f * breath) * (1 - fold), 0.05f * later, 0.10f * bent, arm(-0.15f - 0.10f * later - 0.5f * back - 0.7f * fold, 1.42f * open + 0.07f * breath - 1.2f * fold), arm(-0.15f + 0.10f * later - 0.5f * back - 0.7f * fold, -1.42f * late - 0.07f * later + 1.2f * fold),
                0.16f + 0.10f * later - 0.5f * back - 0.9f * fold, -0.10f + 0.10f * breath - 0.3f * back - 1.0f * fold, part, (0.25f + 0.75f * open) * (1 - 0.5f * fold));
    }

    private static float[] arm(float forward, float out) {
        return new float[]{forward, 0, out};
    }

    /** How far he bows from the hips, nods, turns and tilts his head; both arms' angles; both legs'; what of him is drawn; how far his cloak is spread between his arms. */
    public record Lean(float bow, float nod, float turn, float side, float[] right, float[] left, float rightLeg, float leftLeg, int part, float wings) {}

    /** His cloak held out by his arms: a sheet from the neck along each arm, hanging and billowing, pale at the hem, with a fringe. In his model's own measure. */
    public static void wings(StrangerEntity e, HumanoidModel<?> m, PoseStack ps, MultiBufferSource buffers, int light) {
        Lean l = lean(e);
        if (l == null || l.part == 2) return;
        PoseStack.Pose now = ps.last();
        now.pose().transformPosition(new Matrix4f().translation(m.rightArm.x / 16, m.rightArm.y / 16, m.rightArm.z / 16).rotateZYX(m.rightArm.zRot, m.rightArm.yRot, m.rightArm.xRot).transformPosition(hand.set(-1 / 16f, 10 / 16f, 0)));
        now.pose().transformPosition(new Matrix4f().translation(m.head.x / 16, m.head.y / 16, m.head.z / 16).rotateZYX(m.head.zRot, m.head.yRot, m.head.xRot).transformPosition(mask.set(0, 2.6f / 16, -5.6f / 16)));
        if (l.wings <= 0.02f) return;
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
                    float x0 = f / 3f + 0.04f, x1 = (f + 1) / 3f - 0.04f, l0 = 1.3f + 1.6f * DropAir.hash(i * 3 + f + side * 40);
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
