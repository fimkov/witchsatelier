package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.PenBenchScreen;
import com.fimkov.witchsatelier.client.QuireMenuScreen;
import com.fimkov.witchsatelier.client.TailorScreen;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.MovementInputUpdateEvent;
import com.fimkov.witchsatelier.platform.event.PlaySoundEvent;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * What the one he comes to never knows of, in four shots by the game's own figures: the golden city hangs upside down over a glare, and
 * under it, small, the two of them; she from close by, limp, her head fallen back; he, opening his arms over her; and he again as he is
 * over her face. Out of the shadow under his brim something dark comes loose and swells until it is nearly all there is, and
 * when it has gone by there is only his hat, turning over in the light. What the dark was, nothing here says, nor anywhere else.
 * <p>
 * It is on the clock of the whole end ({@link LabyrinthEnd}).
 * {@link DropStage} is where it is played, {@link DropBody} she, {@link DropAir} what is round them, {@link DropCity} the city.
 */
public final class DropScene {
    private DropScene() {}

    /** In seconds: she from close by; he opens his arms; he is over her; the dark gathers; it lets go; it is the largest; it has gone by. */
    private static final float HER = 4.4f, HIM = 8.0f, UNDER = 11.3f, GATHERS = 12.4f, LETS_GO = 13.5f, FULL = (LabyrinthEnd.MEETS - LabyrinthEnd.DROP) / 20f, BY = 15.8f, ENDS = (LabyrinthEnd.HOME - LabyrinthEnd.DROP) / 20f;

    private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private static boolean running;
    /** Whether her hands have been still since she may cut it short: what was held down before asks for nothing. When she asked last. */
    private static boolean still;
    private static float asked;
    private static StrangerEntity him;
    /** Nobody, who wears her hat while it drifts beside her. */
    private static RemotePlayer wearer;
    private static DropBody lying;
    private static boolean looked;
    private static DropCity town;
    private static boolean heard;
    /** For the harness: the scene alone, on a clock of its own. */
    private static float alone = -1;

    static void init() {
        Events.on(RegisterShadersEvent.class, e -> DropStage.shaders(e));
        Events.on(RenderLevelStageEvent.class, DropScene::draw);
        // she hears nothing of what still goes on out there, nor any other music
        Events.on(EventPriority.HIGHEST, PlaySoundEvent.class, e -> {
            if (directing() && e.getSound() != null && (!e.getSound().isRelative() || e.getSound().getSource() == SoundSource.MUSIC)) e.setSound(null);
        });
        Events.on(MovementInputUpdateEvent.class, e -> {
            if (!running) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        Events.on(InputEvent.InteractionKeyMappingTriggered.class, e -> {
            if (!running) return;
            e.setCanceled(true);
            e.setSwingHand(false);
            // the server's clock may be behind hers and let it pass: a little later she can ask again
            if (!still || s() < asked + 1) return;
            asked = s();
            Net.toServer(new LabyrinthPayloads.Hurry());
        });
        // she is senseless: nothing she carries is to be seen meanwhile, not even by looking into her own bags
        Events.on(EventPriority.LOWEST, ScreenEvent.Opening.class, e -> {
            if (!running || !bags(e.getNewScreen())) return;
            e.setCanceled(true);
            Minecraft.getInstance().execute(DropScene::shutBags);
        });
    }

    /** Whether that screen shows what she carries or draws with; the menu, the chat and whatever else is not hers stay. */
    private static boolean bags(Screen s) {
        return s instanceof AbstractContainerScreen<?> || s instanceof PageScreen || s instanceof QuireMenuScreen || s instanceof PenBenchScreen || s instanceof TailorScreen;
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
            lying = new DropBody(DropScene::lies);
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
        heard = false;
        shutBags();
    }

    static void finish() {
        if (town != null) DropStage.close();
        running = looked = false;
        him = null;
        wearer = null;
        lying = null;
        if (town != null) town.close();
        town = null;
        DropBody.forget();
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

    /** Black over everything, for {@link LabyrinthFall}: her lids that droop twice, and the end. */
    static float black(float t) {
        float s = t - LabyrinthEnd.DROP / 20f;
        return Math.max(Math.max(0.55f * up(s, -2.4f, -1.9f) * (1 - up(s, -1.7f, -1.1f)), up(s, -0.8f, -0.05f) * (1 - up(s, 0.1f, 1.3f))), up(s, ENDS - 0.9f, ENDS - 0.15f));
    }

    static void tick(float t) {
        if (!running) return;
        if (him != null) him.tickCount++;
        if (wearer != null) wearer.tickCount++;
        float s = t - LabyrinthEnd.DROP / 20f;
        var o = Minecraft.getInstance().options;
        if (s * 20 >= LabyrinthEnd.HURRY - LabyrinthEnd.DROP && !o.keyAttack.isDown() && !o.keyUse.isDown() && !o.keyPickItem.isDown()) still = true;
        if (!heard && s >= 0) {
            heard = true;
            Minecraft mc = Minecraft.getInstance();
            mc.getMusicManager().stopPlaying();
            // it is timed to the pictures: come in too late, and none is better
            if (s < 0.5f) mc.getSoundManager().play(new Score());
        }
    }

    /** All that is heard of it, in one piece from end to end; when she is brought round before its time it dies away. */
    private static final class Score extends AbstractTickableSoundInstance {
        Score() {
            super(ModSounds.GOLDEN_FALL.get(), SoundSource.MASTER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (running) return;
            volume -= 0.05f;
            if (volume <= 0) stop();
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
                if (s < HER) far(p, s, partial);
                else if (s < HIM) her(p, s, partial);
                else if (s < UNDER) him(p, s, partial);
                else under(s, partial);
            });
        } finally {
            mc.options.entityShadows().set(shadows);
        }
    }

    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    private static DropStage.Look gold(float expose, float haze) {
        var look = new DropStage.Look();
        look.gold = 1;
        look.rim = 0.9f;
        look.expose = expose;
        look.haze = haze;
        return look;
    }

    /** Seen from the city's side of it: there up is down. */
    private static DropStage.Eye overCity(DropStage.Eye e) {
        Vector3f o = new Vector3f(town.over).add(0, 0, -60);
        return new DropStage.Eye(v(-e.at().x, -e.at().y, e.at().z).add(o), v(-e.to().x, -e.to().y, e.to().z).add(o), v(-e.up().x, -e.up().y, e.up().z), e.fov());
    }

    /** She lies on her back in the air, her head to the right as we see it, and rises and sinks as if somebody breathed for her. */
    private static void lies(float s, Vector3f place, Quaternionf turn) {
        place.set(0, 0.06f * Mth.sin(s * 0.85f), 0);
        turn.rotationY((-90 + 7 * Mth.sin(s * 0.42f + 1)) * Mth.DEG_TO_RAD).rotateZ(6 * Mth.sin(s * 0.55f) * Mth.DEG_TO_RAD).rotateX((-88 + 5 * Mth.sin(s * 0.7f + 2)) * Mth.DEG_TO_RAD);
    }

    // ------------------------------------------------------------------------------------------------ the first: far off, both of them

    /** He falls up out of the light, all drawn in and turning over, and opens under her. */
    private static void far(LocalPlayer p, float s, float partial) {
        var eye = new DropStage.Eye(v(0.3f, 0.2f, 14.0f - 0.75f * s), v(0, 0.35f, 0), v(0, 1, 0), 42);
        DropStage.city(overCity(eye), town, 0);
        DropAir.specks(eye, s, 0.7f, 0x5A421A);
        float in = 1 - (float) Math.exp(-1.5f * s), open = opens(s);
        DropStage.figures(eye, v(-0.1f, 0.6f, 0.8f), gold(1.0f, 0.05f), (ps, buffers) -> {
            ps.translate(0.15, 1.35 + 0.10 * open, 0);
            lying.draw(p, s, partial, ps, buffers);
        });
        DropStage.figures(eye, v(0.35f, 0.75f, 0.65f), gold(0.55f, 0.03f), (ps, buffers) -> {
            ps.pushPose();
            ps.translate(0.1 - 1.2 * (1 - in), -0.95 - 3.6 * (1 - in) + 0.06 * Mth.sin(s * 0.9f), 0);
            ps.mulPose(Axis.YP.rotationDegrees(-25 + 150 * (1 - in) + 6 * Mth.sin(s * 0.6f)));
            ps.mulPose(Axis.ZP.rotationDegrees(180 + 70 * (1 - in) - 9 * open));
            ps.translate(0, -1.2, 0);
            he(s, partial, ps, buffers);
            ps.popPose();
        });
    }

    private static float opens(float s) {
        return swing(s - 1.5f, 1.9f, 1.5f);
    }

    // ------------------------------------------------------------------------------------------------ the second: she

    private static void her(LocalPlayer p, float s, float partial) {
        float u = s - HER;
        var eye = new DropStage.Eye(v(0.50f + 0.05f * u, 0.95f - 0.05f * u, 2.30f - 0.08f * u), v(0.44f + 0.05f * u, 0.12f, 0), v(0, 1, 0), 36);
        DropStage.city(up(eye, 24), town, 26);
        DropStage.figures(eye, v(-0.2f, 0.7f, 0.7f), gold(1.05f, 0.04f), (ps, buffers) -> lying.draw(p, s, partial, ps, buffers));
        DropAir.specks(eye, s, 0.5f, 0xFFF3C8);
    }

    /** The same way, but the city looked at from so many degrees lower: more of it is behind them. */
    private static DropStage.Eye up(DropStage.Eye e, float degrees) {
        Vector3f way = new Vector3f(e.to()).sub(e.at()), side = new Vector3f(way).cross(e.up()).normalize();
        way.rotateAxis(degrees * Mth.DEG_TO_RAD, side.x, side.y, side.z);
        return overCity(new DropStage.Eye(e.at(), way.add(e.at()), e.up(), e.fov()));
    }

    // ------------------------------------------------------------------------------------------------ the third: he

    private static void him(LocalPlayer p, float s, float partial) {
        float u = s - HIM;
        var eye = new DropStage.Eye(v(0.9f - 0.10f * u, -0.85f, 3.2f - 0.14f * u), v(0.40f, 0.22f, 0), v(0.10f, 1, 0), 46);
        DropStage.city(up(eye, 4), town, 12);
        DropStage.figures(eye, v(0.4f, 0.75f, 0.6f), gold(0.95f, 0.03f), (ps, buffers) -> {
            ps.pushPose();
            ps.translate(-0.25, -1.30 + 0.05 * Mth.sin(s * 0.9f), 0);
            ps.mulPose(Axis.YP.rotationDegrees(52 - 5 * u + 3 * Mth.sin(s * 0.6f)));
            ps.mulPose(Axis.ZP.rotationDegrees(4 * Mth.sin(s * 0.7f)));
            he(s, partial, ps, buffers);
            ps.popPose();
            // her hat goes its own way
            lying.hat(p, wearer, partial, ps, buffers, u + 2, v(1.45f + 0.08f * u, 0.55f + 0.12f * u, 0.0f), false);
        });
        DropAir.specks(eye, s, 0.5f, 0xFFF3C8);
    }

    // ------------------------------------------------------------------------------------------------ the fourth: from where she lies

    private static void under(float s, float partial) {
        float u = s - UNDER, gone = Math.max(0, s - LETS_GO), roll = (16 - 6 * u) * Mth.DEG_TO_RAD, fold = up(gone, 0.55f, 1.35f);
        var eye = new DropStage.Eye(v(0, 0, 0), v(0, 1, 0), v(Mth.sin(roll), 0, Mth.cos(roll)), 58);
        DropAir.glare(s, 1);
        // he sinks away into the light, and in the end there is only his hat
        float off = 1.26f - 0.04f * u + 2.0f * gone * gone / (gone + 0.9f), late = Math.max(0, gone - 0.5f);
        DropStage.figures(eye, v(0.3f, -0.9f, 0.5f), gold(0.80f, 0.02f + 0.30f * up(gone, 0.3f, 4)), (ps, buffers) -> {
            ps.pushPose();
            ps.translate(0.02 + 0.10 * gone + 0.03 * Mth.sin(s * 0.7f), off, 0.10 - 0.06 * gone);
            ps.mulPose(Axis.YP.rotationDegrees(4 * Mth.sin(s * 0.6f) + 38 * late));
            ps.mulPose(Axis.XP.rotationDegrees(78 + 3 * Mth.sin(s * 0.9f) - 44 * late));
            ps.mulPose(Axis.ZP.rotationDegrees(30 * late));
            ps.translate(0, -1.45 - 0.45 * fold, 0);
            if (fold > 0) {
                part = 2;
                he(s, partial, ps, buffers);
                part = 1;
                ps.translate(0, 1.75, 0);
                ps.scale(Mth.lerp(fold, 1, 0.2f), Math.max(0.001f, 1 - fold), Mth.lerp(fold, 1, 0.2f));
                ps.translate(0, -1.75, 0);
            }
            if (fold < 0.98f) he(s, partial, ps, buffers);
            part = 0;
            ps.popPose();
        });
        drop(eye, s);
    }

    /** Where in the picture it came loose. */
    private static final Vector3f hung = new Vector3f();

    /** It gathers in the shadow under his brim, lets go, comes at us and is nearly all there is; then it has gone by. */
    private static void drop(DropStage.Eye eye, float s) {
        if (s < GATHERS || s > BY) return;
        if (s < LETS_GO) hung.set(eye.project(mask));
        float grown = up(s, GATHERS, LETS_GO), falls = Mth.clamp((s - LETS_GO) / (FULL - LETS_GO), 0, 1), k = 0.25f * falls + 0.75f * falls * falls * falls, by = up(s, FULL + 0.05f, BY);
        float r = Mth.lerp(k, 0.11f * (float) Math.sqrt(grown), 0.66f) * (1 - by), x = Mth.lerp(k, hung.x, -0.10f) + 0.12f * by, y = Mth.lerp(k, hung.y, -0.02f) - 0.10f * by;
        // a second, smaller one goes beside it, joined to it, and is taken in
        float side = 1.05f + 0.75f * Mth.sin(Mth.clamp(falls * 1.6f, 0, 1) * Mth.PI) - 0.45f * falls, r2 = r * (0.50f - 0.10f * falls) * up(s, GATHERS + 0.4f, LETS_GO);
        DropAir.dark(s, new float[][]{{x, y, r}, {x + r * side, y - 0.30f * r, r2}, {x - 0.5f * r, y + 0.45f * r, 0.55f * r * falls}}, 0.5f * by);
    }

    // ------------------------------------------------------------------------------------------------ him

    /** What of him is drawn: all, all but his hat, only his hat. */
    private static int part;
    /** Where the shadow under his brim was drawn last. */
    private static final Vector3f mask = new Vector3f();

    private static void he(float s, float partial, PoseStack ps, MultiBufferSource.BufferSource buffers) {
        // he goes nowhere, but his cloak and his hat are to feel the air he goes through
        Vec3 at = Minecraft.getInstance().player.position().add(0, -0.7f * s - 1.6f * Math.max(0, s - LETS_GO), 0);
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

    /** Asked by his model while it is set: how he holds himself here; null for any other of him. */
    public static Lean lean(StrangerEntity e) {
        if (!running || e != him) return null;
        float s = s(), breath = Mth.sin(s * 1.15f), later = Mth.sin(s * 1.15f - 0.9f);
        if (s < HER) {
            // all drawn in, then one arm after the other
            float a = opens(s), b = opens(s - 0.25f), in = 1 - Mth.clamp(a, 0, 1);
            return new Lean(0.10f + 0.75f * in, 0.45f * in - 0.10f * a, 0, 0.05f * later, new float[]{-0.15f - 0.7f * in, 0, 0.15f + 1.25f * a + 0.07f * breath}, new float[]{-0.15f - 0.7f * in, 0, -0.15f - 1.15f * b - 0.07f * later},
                    0.12f - 1.1f * in + 0.08f * later, -0.08f - 0.8f * in + 0.08f * breath, 0, 0.35f + 0.65f * Mth.clamp(a, 0, 1.1f));
        }
        if (s < UNDER) {
            // he looks down at her; the arm on her side goes out wide, the other after it
            float a = swing(s - HIM - 0.3f, 1.7f, 1.3f), b = swing(s - HIM - 0.8f, 1.5f, 1.3f);
            return new Lean(0.12f + 0.20f * a, 0.24f + 0.12f * a + 0.03f * later, 0.10f * a, -0.10f * a, new float[]{-0.10f - 0.15f * b, 0, 0.35f + 0.80f * b + 0.06f * later}, new float[]{-0.25f - 0.30f * a, 0, -0.40f - 1.05f * a - 0.05f * breath},
                    0.16f + 0.08f * later, -0.06f + 0.08f * breath, 0, 0.45f + 0.55f * Mth.clamp(a, 0, 1.1f));
        }
        float u = s - UNDER, gone = Math.max(0, s - LETS_GO), back = swing(gone, 2.4f, 2.0f), fold = up(gone, 0.55f, 1.35f);
        return new Lean(0.04f + 0.4f * fold, -0.16f + 0.05f * later, 0.05f * later, 0.12f * Mth.sin(u * 0.7f), new float[]{-0.20f - 0.08f * later - 0.5f * back, 0, 1.35f + 0.07f * breath - 0.9f * fold}, new float[]{-0.20f + 0.08f * later - 0.5f * back, 0, -1.40f - 0.07f * later + 0.9f * fold},
                0.16f + 0.10f * later - 0.8f * back, -0.10f + 0.10f * breath - 0.6f * back, part, 1 - 0.5f * fold);
    }

    /** How far he bows from the hips, nods, turns and tilts his head; both arms' angles; both legs'; what of him is drawn; how far his cloak is spread between his arms. */
    public record Lean(float bow, float nod, float turn, float side, float[] right, float[] left, float rightLeg, float leftLeg, int part, float wings) {}

    /** His cloak held out by his arms: a sheet from the neck along each arm, hanging and billowing, pale at the hem, with a fringe. In his model's own measure. */
    public static void wings(StrangerEntity e, HumanoidModel<?> m, PoseStack ps, MultiBufferSource buffers, int light) {
        Lean l = lean(e);
        if (l == null) return;
        PoseStack.Pose now = ps.last();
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
