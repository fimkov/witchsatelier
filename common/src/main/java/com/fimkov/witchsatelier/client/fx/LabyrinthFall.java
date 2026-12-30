package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.block.CloudBlockEntity;
import com.fimkov.witchsatelier.client.PackDraws;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthEnd;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.GuiLayers;
import com.fimkov.witchsatelier.platform.event.RegisterGuiLayersEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiLayerEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderHighlightEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.RenderLivingEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The labyrinth coming down before her eyes ({@link LabyrinthEnd} tells when it began). From the moment the city is on the card in
 * pieces the game's own is no longer drawn, and hers falls in its place; the blocks are still there, so she can walk while there is
 * ground, and is hurt by nothing. Then she is lifted, and floats up through the open vault.
 */
public final class LabyrinthFall {
    private LabyrinthFall() {}

    private static LabyrinthPayloads.Fall now;
    private static FallCity city;
    private static FallDust dust;
    private static final FallLight LIGHT = new FallLight();
    private static int age, table;
    /** Its own clock in ticks, how much of one goes by in each of the game's, and how far the server's is ahead of it. */
    private static float clock, pace = 1, behind;
    private static boolean aloft;
    /** When she was lifted, and from where. */
    private static int since;
    private static Vec3 rising = Vec3.ZERO;
    private static float white;
    /** To the one he came to it goes black instead. */
    private static boolean blackens;
    private static int arrived = -1;
    private static float dip, dipSpeed;

    public static void init() {
        LabyrinthPayloads.fall = LabyrinthFall::begin;
        LabyrinthPayloads.moment = t -> behind = now == null ? 0 : t - clock;
        LabyrinthPayloads.over = LabyrinthFall::over;
        LabyrinthPayloads.rubble = RubbleParticle::show;
        DropScene.init();
        FaintClient.init();
        Events.on(ClientTickEvent.Pre.class, LabyrinthFall::tick);
        Events.on(RenderFrameEvent.Pre.class, LabyrinthFall::frame);
        Events.on(RenderLevelStageEvent.class, LabyrinthFall::stage);
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> { clear(); white = 0; arrived = -1; });
        Events.on(RenderHandEvent.class, e -> { if (running() && aloft) e.setCanceled(true); });
        Events.on(ViewportEvent.ComputeCameraAngles.class, e -> { if (running()) e.setPitch(e.getPitch() + dip); });
        Events.on(RenderLivingEvent.Pre.class, LabyrinthFall::living);
        // what she points at is no longer where it was
        Events.on(RenderHighlightEvent.Block.class, e -> { if (hides()) e.setCanceled(true); });
        // the white stands in for the loading screen
        Events.on(ScreenEvent.Opening.class, e -> {
            if (arrived < 0 || !(e.getNewScreen() instanceof ReceivingLevelScreen)) return;
            if (e.getCurrentScreen() != null) e.setNewScreen(null);
            else e.setCanceled(true);
        });
        Events.on(RenderLivingEvent.Post.class, e -> { if (lifted == e.getEntity()) { e.getPoseStack().popPose(); lifted = null; } });
        Events.on(RenderGuiLayerEvent.Pre.class, e -> { if (running() && aloft && !e.getName().equals(ME) && !e.getName().equals(GuiLayers.CHAT)) e.setCanceled(true); });
        Events.on(RegisterGuiLayersEvent.class, e -> e.registerAboveAll(ME, LabyrinthFall::veil));
    }

    private static final ResourceLocation ME = ResourceLocation.fromNamespaceAndPath(com.fimkov.witchsatelier.WitchsAtelier.MODID, "labyrinth_white");

    private static void begin(LabyrinthPayloads.Fall f) {
        if (now != null && now.corner().equals(f.corner())) {
            // only whom he comes to has changed
            now = f;
            return;
        }
        clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        now = f;
        clock = age = f.age();
        pace = 1;
        behind = 0;
        city = new FallCity(f);
        bed(mc);
        city.take(mc.level, mc.player.getX(), mc.player.getZ());
    }

    private static void over() {
        if (now == null) return;
        white = 1;
        blackens = DropScene.running();
        arrived = 0;
        clear();
    }

    private static void clear() {
        DropScene.finish();
        if (city != null) city.close();
        city = null;
        dust = null;
        cloud = null;
        sleeper = null;
        now = null;
        aloft = false;
        dip = dipSpeed = 0;
    }

    public static boolean running() {
        return now != null;
    }

    /** Whether the game's own city is not to be drawn any more. */
    public static boolean hides() {
        return now != null && city != null && city.ready;
    }

    /** Whether the spell is undone: what is left of its ink comes off the wall in {@link FallSky#tear}. */
    public static boolean undone() {
        return now != null;
    }

    static LabyrinthPayloads.Fall told() {
        return now;
    }

    /** Seconds since the spell went. */
    /** Whether that second went by in this tick. */
    private static boolean past(int was, float second) {
        int t = (int) (second * 20);
        return was < t && age >= t;
    }

    static float seconds(float partial) {
        return (clock + partial * pace) / 20f;
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    static float up(float t, float a, float b) {
        float k = Mth.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    // ------------------------------------------------------------------------------------------------ the light, for LabyrinthAir

    /** How far the old light has gone. */
    static float dark(float t) {
        return up(t, LabyrinthEnd.TORN / 20f - 0.15f, LabyrinthEnd.DARK / 20f + 0.2f);
    }

    /** How much of the open sky's is there: a first gleam through the cracks, then more and more. */
    static float open(float t) {
        return 0.10f * up(t, 3.5f, 5) + 0.35f * up(t, 5, 9) + 0.55f * up(t, 8, 14.5f);
    }

    static float dark() {
        return now == null ? 0 : dark(seconds(partial()));
    }

    static float open() {
        return now == null ? 0 : open(seconds(partial()));
    }

    /** The old shafts of light go out with the spell. */
    static float shafts() {
        return now == null ? 1 : 1 - dark();
    }

    // ------------------------------------------------------------------------------------------------ time

    private static void tick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (arrived >= 0 && mc.level != null && mc.player != null && mc.level.dimension() != LabyrinthDragonEntity.LABYRINTH && ++arrived > 6) {
            white = Math.max(0, white - 0.035f);
            if (white == 0) arrived = -1;
        }
        if (now == null || mc.isPaused()) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.level.dimension() != LabyrinthDragonEntity.LABYRINTH || age > LabyrinthEnd.HOME + 900) {
            // taken away in the middle of it: what veil there is lifts where she is now
            if (p != null && mc.level != null && mc.level.dimension() != LabyrinthDragonEntity.LABYRINTH) arrived = 0;
            else white = 0;
            clear();
            return;
        }
        int was = age;
        clock += pace;
        age = (int) (clock + 1e-3f);
        behind -= pace - 1;
        // a slow server or a slow client: it hurries or lingers a little until they are together again
        if (Math.abs(behind) > (pace == 1 ? 5 : 1)) pace = behind > 80 ? 5 : Mth.clamp(1 + behind * 0.03f, 0.6f, 1.8f);
        else pace = 1;
        if (dust == null && city != null && !city.pieces.isEmpty()) dust = new FallDust(city);
        if (dust != null) dust.tick(age / 20f, p);
        boolean up = LabyrinthEnd.aloft(p);
        if (up && !aloft) {
            since = age;
            rising = p.getDeltaMovement();
        }
        aloft = up;
        if (aloft) rise(p);
        if (age >= LabyrinthEnd.DROP - 120 && age < LabyrinthEnd.DROP && p.getUUID().equals(now.chosen())) DropScene.prepare(p, now.boxes(), now.posts(), LabyrinthEnd.DROP - age);
        if (age >= LabyrinthEnd.DROP && age < LabyrinthEnd.MEETS && !DropScene.running() && p.getUUID().equals(now.chosen())) DropScene.play(p, now.boxes(), now.posts());
        DropScene.tick(age / 20f);
        // one long nod as the wave goes by, and one when the pillar strikes
        float comes = comes(p);
        float push = past(was, comes) ? 1.5f : past(was, FallMotion.FALL + 3.2f) ? 0.7f : 0;
        dipSpeed += (aloft ? push * 0.3f : push) - dip * 0.05f - dipSpeed * 0.24f;
        dip += dipSpeed;
        boolean hers = p.getUUID().equals(now.chosen());
        blackens = hers;
        white = hers ? DropScene.black(age / 20f) : up(age, LabyrinthEnd.HOME - 24, LabyrinthEnd.HOME - 1);
    }

    private static float comes(Player p) {
        return FallMotion.comes((float) Math.hypot(p.getX() - now.corner().getX() - now.face().x(), p.getZ() - now.corner().getZ() - now.face().z()));
    }

    /** She has no weight: slowly at first, then drawn up faster, to where the others are, and there she hangs and drifts, and can steer a little. */
    private static void rise(LocalPlayer p) {
        int k = age - since, n = 0;
        for (Player o : p.level().players()) if (o.getUUID().compareTo(p.getUUID()) < 0) n++;
        Vec3 mid = Vec3.atLowerCornerOf(now.corner()).add(LabyrinthPlan.SIZE / 2.0, 0, LabyrinthPlan.SIZE / 2.0);
        double a = n * 2.4, t = age / 20.0;
        Vec3 to = mid.add(Math.cos(a) * (n == 0 ? 0 : 9), LabyrinthEnd.SKY + (n % 3 - 1) * 2.5, Math.sin(a) * (n == 0 ? 0 : 9));
        Vec3 off = to.subtract(p.position());
        float gather = up(k, 0, 70);
        double flat = off.horizontalDistance(), fast = Math.min(0.75, flat * 0.018) * up(k, 30, 120);
        Vec3 want = flat < 1e-3 ? Vec3.ZERO : new Vec3(off.x / flat * fast, 0, off.z / flat * fast);
        want = want.add(0, Mth.clamp(off.y * 0.035, -0.2, 1.45) * gather + 0.05 * (1 - gather), 0);
        // the air carries her about
        want = want.add(0.035 * Math.sin(t * 0.55 + n), 0.045 * Math.sin(t * 0.8 + n * 2), 0.035 * Math.cos(t * 0.47 + n));
        var in = p.input;
        if (in != null && (in.forwardImpulse != 0 || in.leftImpulse != 0)) {
            float yaw = p.getYRot() * Mth.DEG_TO_RAD, f = in.forwardImpulse, s = in.leftImpulse;
            want = want.add((s * Mth.cos(yaw) - f * Mth.sin(yaw)) * 0.13, 0, (f * Mth.cos(yaw) + s * Mth.sin(yaw)) * 0.13);
        }
        rising = rising.add(want.subtract(rising).scale(0.07));
        if (p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        p.setDeltaMovement(rising);
        p.fallDistance = 0;
    }

    // ------------------------------------------------------------------------------------------------ the sleeper's cloud

    private static CloudBlockEntity cloud;
    private static LabyrinthDragonEntity sleeper;
    private static Vec3 rested = Vec3.ZERO;

    /** The cloud a dragon sleeps on goes with it: it stands in the city as a block, and is drawn where the dragon is by now. */
    private static void bed(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering()) if (e instanceof LabyrinthDragonEntity d && d.asleep()) sleeper = d;
        if (sleeper == null) return;
        rested = sleeper.position();
        double best = 64;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var chunk = mc.level.getChunkSource().getChunk((sleeper.getBlockX() >> 4) + x, (sleeper.getBlockZ() >> 4) + z, false);
            if (chunk == null) continue;
            for (var be : chunk.getBlockEntities().values()) if (be instanceof CloudBlockEntity c && c.getBlockPos().distToCenterSqr(rested) < best) {
                best = c.getBlockPos().distToCenterSqr(rested);
                cloud = c;
            }
        }
    }

    /** Where it lay down, if that is the dragon its cloud carries off. */
    public static Vec3 lay(LabyrinthDragonEntity d) {
        return cloud != null && d == sleeper && d.asleep() ? rested : null;
    }

    private static void bed(RenderLevelStageEvent e) {
        if (cloud == null || sleeper == null || sleeper.isRemoved()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition(), off = sleeper.getPosition(partial).subtract(rested);
        var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(cloud);
        if (renderer == null) return;
        PoseStack ps = new PoseStack();
        var at = cloud.getBlockPos();
        ps.translate(at.getX() + off.x - eye.x, at.getY() + off.y + heave(sleeper, partial) - eye.y, at.getZ() + off.z - eye.z);
        renderer.render(cloud, partial, ps, mc.renderBuffers().bufferSource(), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        mc.renderBuffers().bufferSource().endBatch();
    }

    private static void frame(RenderFrameEvent.Pre e) {
        if (city != null) city.send();
        if (hides()) table = LIGHT.make(dark(), open());
    }

    // ------------------------------------------------------------------------------------------------ drawing

    /** In the place of the game's own city, layer by layer: with its first all of it is drawn, the others are left out. */
    public static boolean section(RenderType type, double x, double y, double z, Matrix4f view, Matrix4f projection) {
        if (!hides()) return false;
        if (PackDraws.on()) byPack = true;
        else if (type == RenderType.solid()) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 eye = new Vec3(x, y, z);
            Frustum frustum = new Frustum(view, projection);
            frustum.prepare(x, y, z);
            draw(mc, eye, view, projection, frustum);
        }
        return true;
    }

    private static void draw(Minecraft mc, Vec3 eye, Matrix4f view, Matrix4f projection, Frustum frustum) {
        RenderType.cutout().setupRenderState();
        RenderSystem.setShaderTexture(2, table);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE2);
        RenderSystem.bindTexture(table);
        RenderSystem.texParameter(3553, 10241, 9728);
        RenderSystem.texParameter(3553, 10240, 9728);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        ShaderInstance shader = RenderSystem.getShader();
        shader.setDefaultUniforms(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, view, projection, mc.getWindow());
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        float t = seconds(partial()), sun = open(t);
        // stone is dark; in the full light of that sky it is not
        if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(1 + 0.62f * sun, 1 + 0.52f * sun, 1 + 0.34f * sun, 1f);
        shader.apply();
        city.bind();
        float ox = (float) (city.corner.getX() - eye.x), oy = (float) -eye.y, oz = (float) (city.corner.getZ() - eye.z);
        float held = aloft ? since / 20f : Math.max(t + 0.2f, comes(mc.player) + LabyrinthEnd.LIFT_AFTER / 20f);
        Matrix4f move = new Matrix4f(), model = new Matrix4f();
        org.joml.Vector3f c = new org.joml.Vector3f();
        int drawn = 0;
        for (FallCity.Piece p : city.pieces) {
            if (!FallMotion.place(p, t, (float) mc.player.getX() - city.corner.getX(), (float) mc.player.getZ() - city.corner.getZ(), held, move)) continue;
            move.transformPosition(p.x, p.y, p.z, c);
            double wx = city.corner.getX() + c.x, wy = c.y, wz = city.corner.getZ() + c.z;
            if (!frustum.isVisible(new AABB(wx - p.reach, wy - p.reach, wz - p.reach, wx + p.reach, wy + p.reach, wz + p.reach))) continue;
            // turned about its middle, which the shader is told of beside it: the haze is reckoned from there
            float mx = c.x + ox, my = c.y + oy, mz = c.z + oz;
            model.set(view).translate(mx, my, mz);
            move.setTranslation(0, 0, 0);
            model.mul(move).translate(-mx, -my, -mz);
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(mx, my, mz);
            if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(model);
            shader.CHUNK_OFFSET.upload();
            shader.MODEL_VIEW_MATRIX.upload();
            city.draw(p);
            drawn++;
        }
        lastDrawn = drawn;
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        shader.clear();
        FallCity.unbind();
        RenderType.cutout().clearRenderState();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        mc.gameRenderer.lightTexture().turnOffLightLayer();
    }

    private static int lastDrawn;

    /** For the harness: ticks since the spell went, or -1. */
    public static int debugAge() {
        return now == null ? -1 : age;
    }

    /** For the harness. */
    public static String debugState() {
        return now == null ? "none" : DropScene.debugState() + " t " + age + " ready " + hides() + " pieces " + (city == null ? 0 : city.pieces.size()) + " drawn " + lastDrawn + " faces " + (city == null ? 0 : city.faces());
    }

    /** A shader pack draws this world. It knows nothing of this sky and of pieces that turn: then all of it is drawn over what the pack made. */
    private static boolean byPack;

    private static void over(RenderLevelStageEvent e, float t) {
        Minecraft mc = Minecraft.getInstance();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera camera = e.getCamera();
        Vec3 eye = camera.getPosition();
        Matrix4f view = e.getModelViewMatrix();
        float far = mc.gameRenderer.getRenderDistance();
        FogRenderer.setupColor(camera, partial, mc.level, mc.options.getEffectiveRenderDistance(), mc.gameRenderer.getDarkenWorldAmount(partial));
        FogRenderer.setupFog(camera, FogRenderer.FogMode.FOG_TERRAIN, far, false, partial);
        FogRenderer.levelFogColor();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        FallSky.dome(e, t, eyeHigh(camera));
        Frustum frustum = new Frustum(view, e.getProjectionMatrix());
        frustum.prepare(eye.x, eye.y, eye.z);
        FxGlState.settle();
        draw(mc, eye, view, e.getProjectionMatrix(), frustum);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.mul(view);
        RenderSystem.applyModelViewMatrix();
        try {
            var buffers = mc.renderBuffers().bufferSource();
            var bodies = mc.getEntityRenderDispatcher();
            for (Entity one : mc.level.entitiesForRendering()) {
                if (one == camera.getEntity() && !camera.isDetached() || !bodies.shouldRender(one, frustum, eye.x, eye.y, eye.z)) continue;
                Vec3 at = one.getPosition(partial).subtract(eye);
                bodies.render(one, at.x, at.y, at.z, Mth.lerp(partial, one.yRotO, one.getYRot()), partial, new PoseStack(), buffers, bodies.getPackedLightCoords(one, partial));
            }
            buffers.endBatch();
            bed(e);
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        air(e, t);
        FogRenderer.setupNoFog();
    }

    /** What is seen through: the last of the spell, the sea of cloud, the dust. */
    private static void air(RenderLevelStageEvent e, float t) {
        FallSky.tear(e, now, t);
        FallSky.hole(e, now, t);
        if (!hides()) return;
        FallSky.sea(e, t, Vec3.atLowerCornerOf(now.corner()).add(LabyrinthPlan.SIZE / 2.0, 0, LabyrinthPlan.SIZE / 2.0));
        if (dust != null) dust.draw(e, t);
    }

    private static void stage(RenderLevelStageEvent e) {
        if (!running() || PackDraws.shadow()) return;
        float t = seconds(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            if (byPack && hides() && !DropScene.directing()) over(e, t);
            byPack = false;
        }
        if (PackDraws.on() && hides()) return;
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY && hides()) FallSky.dome(e, t, eyeHigh(e.getCamera()));
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && hides()) bed(e);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            // at this stage the game's own matrix holds the view already, and what is drawn here brings it along
            var mv = RenderSystem.getModelViewStack();
            mv.pushMatrix();
            mv.identity();
            RenderSystem.applyModelViewMatrix();
            try {
                air(e, t);
            } finally {
                mv.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
    }

    private static float eyeHigh(Camera c) {
        return (float) c.getPosition().y;
    }

    /** How much the ground heaves under somebody who stands on it, for her eyes and for all others' bodies. */
    public static float heave(LivingEntity who, float partial) {
        if (!hides() || who instanceof Player p && LabyrinthEnd.aloft(p) || who instanceof LabyrinthDragonEntity d && !d.onGround()) return 0;
        float away = (float) Math.hypot(who.getX() - now.corner().getX() - now.face().x(), who.getZ() - now.corner().getZ() - now.face().z());
        return FallMotion.heave(seconds(partial), FallMotion.comes(away), 1);
    }

    private static LivingEntity lifted;

    private static void living(RenderLivingEvent.Pre e) {
        // the scene has figures of its own
        if (!running() || DropScene.directing()) return;
        LivingEntity who = e.getEntity();
        // he has come to her, and nobody else sees her there
        if (age >= LabyrinthEnd.DROP - 10 && who instanceof Player && who.getUUID().equals(now.chosen()) && who != Minecraft.getInstance().player) {
            e.setCanceled(true);
            return;
        }
        float h = heave(who, e.getPartialTick());
        if (h == 0) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(0, h, 0);
        lifted = who;
    }

    /** Hanging in the air with nothing to hold on to: arms out from the sides, legs trailing, everything a little after the body. */
    public static void pose(LivingEntity who, HumanoidModel<?> m) {
        if (now == null || !(who instanceof Player p) || !LabyrinthEnd.aloft(p)) return;
        float t = (who.tickCount + partial()) / 20f + who.getId() * 1.7f, up = Mth.clamp((float) who.getDeltaMovement().y, -0.3f, 1.4f);
        m.rightArm.xRot = 0.15f + 0.45f * up + 0.10f * Mth.sin(t * 0.9f);
        m.leftArm.xRot = 0.10f + 0.45f * up + 0.10f * Mth.sin(t * 0.8f + 1.3f);
        m.rightArm.zRot = 0.75f - 0.35f * up + 0.12f * Mth.sin(t * 0.7f + 0.5f);
        m.leftArm.zRot = -0.75f + 0.35f * up - 0.12f * Mth.sin(t * 0.75f);
        m.rightArm.yRot = m.leftArm.yRot = 0;
        m.rightLeg.xRot = 0.22f + 0.12f * Mth.sin(t * 0.6f + 0.8f);
        m.leftLeg.xRot = -0.10f + 0.12f * Mth.sin(t * 0.65f + 2.4f);
        m.rightLeg.zRot = 0.07f;
        m.leftLeg.zRot = -0.07f;
    }

    private static void veil(GuiGraphics g, DeltaTracker delta) {
        if (white > 0.003f) g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(white * 255) << 24 | (blackens ? 0 : 0xFFF8E6));
    }

    static void sound(SoundEvent s, Vec3 at, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) mc.level.playLocalSound(at.x, at.y, at.z, s, net.minecraft.sounds.SoundSource.BLOCKS, volume, pitch, false);
    }
}
