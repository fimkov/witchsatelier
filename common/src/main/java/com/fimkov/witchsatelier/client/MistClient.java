package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.portal.MistPass;
import com.fimkov.witchsatelier.client.portal.ShaderKeep;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.mixin.client.AttackStrengthAccess;
import com.fimkov.witchsatelier.mixin.client.LastHeldAccess;
import com.fimkov.witchsatelier.mixin.client.LightPixelsAccess;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.EntityTickEvent;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The mist as whoever runs after him sees it. It rises low over the ground, so slight that it is taken for the evening, thickens until
 * nothing is seen but itself, and in that moment another world is put under her feet: she keeps her step, her look, her speed and
 * whatever is playing, no screen comes up, and the mist drifts on past her as if the ground still went by while the city is built round
 * her. Then the paving is seen underfoot, darker shapes to the left and right, and the street. The mist itself is drawn by
 * {@link MistPass}; the wisps he goes in, the banks that lead home and the mist under the city's gates are the same.
 */
public final class MistClient {
    private MistClient() {}

    /** How far one sees, in blocks, by how thick it is; and, once she is over there, by the seconds since. */
    private static final float[][] CLOSING = {{0, 6000}, {0.1f, 900}, {0.25f, 260}, {0.4f, 95}, {0.55f, 40}, {0.7f, 18}, {0.86f, 7}, {0.94f, 3.4f}, {1, 1.5f}},
            OPENING = {{0, 1.5f}, {0.8f, 2.3f}, {2.2f, 4}, {4, 6.5f}, {6.5f, 12}, {9.5f, 26}, {13, 70}, {17, 300}, {21, 6000}};
    /** How dense the low mist is and how high it stands, by the same. */
    private static final float[][] LOW = {{0, 0, 0.5f}, {0.2f, 0.16f, 0.6f}, {0.6f, 0.42f, 1}, {0.86f, 0.8f, 1.5f}, {1, 1.6f, 2.4f}},
            LOWER = {{0, 1.6f, 2.4f}, {1.2f, 0.95f, 1.5f}, {3, 0.5f, 0.8f}, {7, 0.36f, 0.7f}, {13, 0.18f, 0.6f}, {21, 0, 0.5f}};
    private static final float LONG = 21;

    /** How thick the server has it, and how thick it is before her eyes, now and a tick ago. */
    private static float want, thick, thickWas;
    /** Seconds since she came over there, or below 0; it waits for the place round her to be built. */
    private static float since = -1, sinceWas = -1;
    private static int waited;
    /** The way that is free before her over there and as long as it is, where it begins, and how fast the mist opens for it. */
    private static Vec3 free = Vec3.ZERO, freeFrom;
    private static float opens = 1;

    /** What she takes with her from one world into the other. */
    private static final class Crossing {
        final long started = System.currentTimeMillis();
        Vec3 speed, nowhere;
        float yaw, pitch;
        boolean changing, reborn;
        /** She stays in this world and is only set down in another street of it. */
        boolean astray;
        double pace;
    }

    private static Crossing crossing;
    /** Her speed while the ground under her is not there yet, and she only seems to run on. */
    private static Vec3 running = Vec3.ZERO;

    /** The colour of the game's own fog in this frame; the mist's, and that of the place she left while it still goes over into the new one's. */
    private static final float[] fog = {0.5f, 0.55f, 0.6f};
    private static float[] colour;
    private static float bright = 1;
    private static Vec3 walk = Vec3.ZERO, eyeWas;
    private static double ground = Double.NaN;
    private static float time;
    /** How far she sees in this frame: it closes with the place she is in, but opens only by degrees. */
    private static float shown = 6000;
    /** The light on her hands, from the block and from the sky, following that of the place. */
    private static float handBlock = -1, handSky;
    /** How her hands were lit in the last frame, and in the last one at home. */
    private static final float[] handNow = {1, 1, 1}, handLooked = {1, 1, 1};
    private static boolean handTinted;
    private static long handAt;
    private static long frameAt;
    private static float heard = 1, heardTold = 1;
    private static boolean soon;
    private static int still;

    private record Wisp(Vec3 at, long born, boolean leaves) {}

    private static final List<Wisp> WISPS = new ArrayList<>();
    private static final Map<StrangerEntity, StrangerRun.Phase> SEEN = new WeakHashMap<>();

    private static final class Bank {
        final Vec3 at;
        /** Beside one that leads home. */
        final float size;
        long told;
        float full;

        Bank(Vec3 at, float wide) {
            this.at = at;
            size = wide / 6.5f;
        }
    }

    private static final Map<Long, Bank> BANKS = new HashMap<>();
    private static List<int[]> gates = List.of();
    /** The windows full of mist about her, and from how near the mist of one closes about her. */
    private static List<PortalFrame> windows = List.of();
    private static final double CLOSE = 2.9;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    private static long clock;

    public static void register() {
        LabyrinthPayloads.mist = p -> want = p.thick();
        LabyrinthPayloads.bank = p -> BANKS.computeIfAbsent(p.id(), k -> new Bank(p.at(), p.wide())).told = clock;
        LabyrinthPayloads.gates = p -> gates = p.all();
        LabyrinthPayloads.cross = MistClient::cross;
        LabyrinthPayloads.astray = way -> {
            cross(way);
            if (crossing == null) return;
            crossing.astray = crossing.reborn = true;
            crossing.nowhere = Minecraft.getInstance().player.position();
        };
        LabyrinthPayloads.soon = () -> soon = true;
        Events.on(RegisterShadersEvent.class, MistPass::register);
        Events.on(ClientTickEvent.Pre.class, MistClient::before);
        Events.on(EntityTickEvent.Pre.class, MistClient::held);
        Events.on(ClientTickEvent.Post.class, MistClient::tick);
        Events.on(RenderLevelStageEvent.class, MistClient::level);
        Events.on(RenderGuiEvent.Pre.class, e -> finished());
        Events.on(RenderFrameEvent.Post.class, MistClient::frame);
        Events.on(RenderFrameEvent.Pre.class, e -> land());
        Events.on(ClientPlayerNetworkEvent.Clone.class, MistClient::reborn);
        Events.on(ScreenEvent.Opening.class, MistClient::screen);
        Events.on(EventPriority.LOWEST, ViewportEvent.ComputeFogColor.class, MistClient::fogColour);
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            want = thick = thickWas = 0;
            since = sinceWas = -1;
            crossing = null;
            running = Vec3.ZERO;
            WISPS.clear();
            BANKS.clear();
            gates = List.of();
            windows = List.of();
            colour = null;
            heard = 1;
            shown = 6000;
            soon = false;
            MistPass.release();
        });
    }

    // ------------------------------------------------------------------------------------------------ from one world into the other

    /** Whether the world is being changed under her just now. */
    public static boolean crossing() {
        return crossing != null;
    }

    private static void cross(Vec3 way) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        crossing = new Crossing();
        System.arraycopy(handNow, 0, handLooked, 0, 3);
        crossing.speed = p.getDeltaMovement();
        crossing.pace = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
        want = 0;
        thick = thickWas = 1;
        since = sinceWas = 0;
        waited = 0;
        free = way;
        freeFrom = null;
        opens = 1;
    }

    /** The new world's player goes on where the old one stopped: the hands stay up, the step does not start anew. */
    private static void reborn(ClientPlayerNetworkEvent.Clone e) {
        if (crossing == null) {
            // whatever mist there was about the one who died, or left that world, is not about this one until the server says so
            want = 0;
            return;
        }
        LocalPlayer was = e.getOldPlayer(), is = e.getNewPlayer();
        // where she looked in the last moment, not when the word came
        crossing.yaw = was.getYRot();
        crossing.pitch = was.getXRot();
        crossing.reborn = true;
        crossing.nowhere = is.position();
        is.getInventory().replaceWith(was.getInventory());
        ((AttackStrengthAccess) is).witchsatelier$attackStrength(((AttackStrengthAccess) was).witchsatelier$attackStrength());
        ((LastHeldAccess) is).witchsatelier$lastHeld(((LastHeldAccess) was).witchsatelier$lastHeld());
        is.walkDist = was.walkDist;
        is.walkDistO = was.walkDistO;
        is.bob = was.bob;
        is.oBob = was.oBob;
        is.setHealth(was.getHealth());
        is.getFoodData().setFoodLevel(was.getFoodData().getFoodLevel());
        is.getFoodData().setSaturation(was.getFoodData().getSaturationLevel());
        is.experienceProgress = was.experienceProgress;
        is.experienceLevel = was.experienceLevel;
        is.totalExperience = was.totalExperience;
    }

    /** Told where she is, she looks and goes on as she did. */
    private static void land() {
        if (crossing == null) return;
        LocalPlayer p = Minecraft.getInstance().player;
        Crossing c = crossing;
        if (System.currentTimeMillis() - c.started > 5000) {
            crossing = null;
            return;
        }
        if (p == null || !c.reborn || p.position().distanceTo(c.nowhere) < (c.astray ? 16 : 0.01)) return;
        crossing = null;
        if (c.astray) {
            c.yaw = p.getYRot();
            c.pitch = p.getXRot();
        }
        p.setYRot(c.yaw);
        p.setXRot(c.pitch);
        p.yRotO = p.yHeadRot = p.yHeadRotO = p.yBodyRot = p.yBodyRotO = p.yBob = p.yBobO = c.yaw;
        p.xRotO = p.xBob = p.xBobO = c.pitch;
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.setDeltaMovement(c.speed);
        running = c.speed.multiply(1, 0, 1).normalize().scale(c.pace);
        ground = Double.NaN;
        freeFrom = p.position();
    }

    /**
     * How fast the mist opens over there, 1 being as it likes best. The faster she runs and the shorter the street before her, the
     * sooner she has to see what is at its end: from about a second before it.
     */
    private static float opening(LocalPlayer p) {
        double most = free.length();
        if (most < 1 || freeFrom == null || crossing != null) return 1;
        Vec3 on = free.scale(1 / most);
        double pace = new Vec3(p.getX() - p.xo, 0, p.getZ() - p.zo).dot(on), left = most - p.position().subtract(freeFrom).dot(on);
        if (pace < 0.05 || left < 0) return 1;
        double sees = Math.min(24, 3 + pace * 18);
        float at = since;
        while (at < LONG && in(OPENING, at, 1, true) < sees) at += 0.1f;
        return (float) Mth.clamp((at - since) * 20 * pace / Math.max(pace, left - sees), 1, 4);
    }

    /** No loading screen: it would let go of every key she holds. */
    private static void screen(ScreenEvent.Opening e) {
        if (since < 0 || since > 1 || !(e.getNewScreen() instanceof ReceivingLevelScreen)) return;
        if (e.getCurrentScreen() != null) e.setNewScreen(null);
        else e.setCanceled(true);
    }

    /** Whether the place where she is, is here and built. */
    private static boolean built(Minecraft mc, LocalPlayer p) {
        return crossing == null && mc.level.getChunkSource().hasChunk(p.chunkPosition().x, p.chunkPosition().z) && mc.levelRenderer.isSectionCompiled(p.blockPosition());
    }

    /** Until there is ground round her she would fall through it: she stays, but her step goes on, and the mist goes by. */
    private static void held(EntityTickEvent.Pre e) {
        if (running == Vec3.ZERO || !(e.getEntity() instanceof LocalPlayer p) || crossing != null) return;
        boolean there = true;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) there &= p.level().getChunkSource().hasChunk(p.chunkPosition().x + x, p.chunkPosition().z + z);
        if (there || waited > 200) {
            running = Vec3.ZERO;
            return;
        }
        e.setCanceled(true);
        p.walkDistO = p.walkDist;
        p.walkDist += (float) running.horizontalDistance() * 0.6f;
        p.oBob = p.bob;
        p.yBobO = p.yBob;
        p.xBobO = p.xBob;
        p.yBob += (p.getYRot() - p.yBob) * 0.5f;
        p.xBob += (p.getXRot() - p.xBob) * 0.5f;
    }

    private static void before(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        land();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        // a shader pack is built for the city while she stands, or at the latest when the first of the mist comes up
        still = p.getX() == p.xOld && p.getZ() == p.zOld && p.getYRot() == p.yRotO ? still + 1 : 0;
        if (soon && (still > 5 || mc.screen != null || want > 0)) {
            soon = false;
            String type = LabyrinthDragonEntity.LABYRINTH.location().toString();
            if (ShaderKeep.missing(LabyrinthDragonEntity.LABYRINTH, type)) ShaderKeep.build(LabyrinthDragonEntity.LABYRINTH, type);
        }
    }

    // ------------------------------------------------------------------------------------------------ each tick

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        clock++;
        thickWas = thick;
        sinceWas = since;
        if (since < 0) thick = Mth.approach(thick, thick + (want - thick) * 0.35f, 0.03f);
        else {
            // the street is let be seen as far as it is there
            float upTo = !built(mc, mc.player) ? 0.4f : !mc.levelRenderer.hasRenderedAllSections() ? 3 : LONG;
            if (++waited > 300) upTo = LONG;
            opens += (opening(mc.player) - opens) * 0.25f;
            if (since < upTo) since = Math.min(upTo, since + 0.05f * opens);
            thick = thickWas = 0;
            if (since >= LONG || want > 0 && since > 8) {
                // it closes again from where it is
                float sight = since >= LONG ? 6000 : in(OPENING, since, 1, true);
                while (thick < 1 && in(CLOSING, thick, 1, true) > sight) thick += 0.01f;
                thickWas = thick;
                since = sinceWas = -1;
                bright = 1;
            }
        }
        for (StrangerEntity s : mc.level.getEntitiesOfClass(StrangerEntity.class, mc.player.getBoundingBox().inflate(96))) {
            StrangerRun.Phase is = s.runPhase(), was = SEEN.put(s, is);
            if (was == null || was == is) continue;
            if (is == StrangerRun.Phase.SLIP) WISPS.add(new Wisp(s.position().add(s.getDeltaMovement().multiply(4, 0, 4)), clock, true));
            else if (was == StrangerRun.Phase.SLIP) WISPS.add(new Wisp(s.position(), clock - 6, false));
        }
        WISPS.removeIf(w -> clock - w.born > 60);
        for (Iterator<Bank> it = BANKS.values().iterator(); it.hasNext(); ) {
            Bank b = it.next();
            boolean there = clock - b.told < 30;
            b.full = Mth.approach(b.full, there ? 1 : 0, 0.02f);
            if (!there && b.full <= 0) it.remove();
        }
        if (mc.level.dimension() != LabyrinthDragonEntity.LABYRINTH) gates = gates.isEmpty() ? gates : List.of();
        windows = WindowwayClient.misty(mc.player.getEyePosition(), 48);
        heard += (loud() - heard) * 0.15f;
        if (Math.abs(heard - 1) < 0.004f) heard = 1;
        if (Math.abs(heard - heardTold) > 0.02f || heard == 1 && heardTold != 1) {
            heardTold = heard;
            // what is playing already is made quieter too; which of the sources is named does not matter
            mc.getSoundManager().updateSourceVolume(SoundSource.WEATHER, mc.options.getSoundSourceVolume(SoundSource.WEATHER));
        }
    }

    private static float loud() {
        float sight = Math.min(shown, sight(1));
        return Mth.clamp(0.16f + 0.84f * (float) (Math.log(sight / 2) / Math.log(60)), 0.16f, 1);
    }

    /** How loud sounds of that kind are in the mist. Music is not of this world, and her own steps are near her. */
    public static float heard(SoundSource source) {
        return switch (source) {
            case MASTER, MUSIC, VOICE, RECORDS -> 1;
            case PLAYERS -> 0.4f + 0.6f * heard;
            default -> heard;
        };
    }

    // ------------------------------------------------------------------------------------------------ what it is like

    /** The row of the table for {@code at}, between its neighbours; the logarithm of the first value when {@code log}. */
    private static float in(float[][] table, float at, int column, boolean log) {
        for (int i = 1; i < table.length; i++) if (at <= table[i][0] || i == table.length - 1) {
            float f = Mth.clamp((at - table[i - 1][0]) / (table[i][0] - table[i - 1][0]), 0, 1), a = table[i - 1][column], b = table[i][column];
            return log ? (float) Math.exp(Mth.lerp(f, Math.log(a), Math.log(b))) : Mth.lerp(f, a, b);
        }
        return table[0][column];
    }

    /** How deep in a gate that place is, or below -90 if in none. */
    private static double deep(int[] g, Vec3 at) {
        double aside = g[3] < 2 ? at.z - g[2] - 0.5 : at.x - g[0] - 0.5;
        if (Math.abs(aside) > g[4] / 2.0 + 0.5 || at.y < g[1] - 1 || at.y > g[1] + g[5] + 1) return -99;
        double d = (g[0] + 0.5 + DX[g[3]] * 0.5 - at.x) * DX[g[3]] + (g[2] + 0.5 + DZ[g[3]] * 0.5 - at.z) * DZ[g[3]];
        return d > 14 ? -99 : d;
    }

    /** How far she sees for the place she is in: in the hollow of a gate or in a bank. The same on both sides of the step from one gate to the other. */
    private static float about(Vec3 eye) {
        float out = 6000;
        for (int[] g : gates) {
            double d = deep(g, eye);
            if (d > -1) out = Math.min(out, (float) Math.exp(Mth.lerp(StrangerRenderer.smooth((float) (d + 1) / 6.2f), Math.log(400), Math.log(1.3))));
        }
        for (Bank b : BANKS.values()) {
            double d = b.at.distanceTo(eye.add(0, -1.6, 0));
            if (d < 7 * b.size) out = Math.min(out, (float) Math.exp(Mth.lerp(b.full * StrangerRenderer.smooth((float) (7 - d / b.size) / 4.8f), Math.log(400), Math.log(b.size < 1 ? 3 : 1.4))));
        }
        for (PortalFrame f : windows) {
            double side = f.side(eye), d = Math.hypot(Math.max(side, 0), Math.max(0, f.inPlane(eye) - f.discRadius() * 0.7));
            if (side > -2 && d < CLOSE) out = Math.min(out, (float) Math.exp(Mth.lerp(StrangerRenderer.smooth((float) (CLOSE - d) / 2.4f), Math.log(400), Math.log(1.3))));
        }
        return out;
    }

    private static float sight(float partial) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float s = Math.min(about(eye), in(CLOSING, Mth.lerp(partial, thickWas, thick), 1, true));
        return since < 0 ? s : Math.min(s, in(OPENING, Mth.lerp(partial, sinceWas, since), 1, true));
    }

    private static void fogColour(ViewportEvent.ComputeFogColor e) {
        if (e.getCamera().getFluidInCamera() != FogType.NONE) return;
        fog[0] = e.getRed();
        fog[1] = e.getGreen();
        fog[2] = e.getBlue();
    }

    private static float light(float[] c) {
        return 0.3f * c[0] + 0.59f * c[1] + 0.11f * c[2];
    }

    /** All there is to be drawn of it in this frame, or null. */
    private static MistPass.Air air(Vec3 eye, float partial) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - frameAt) / 1e9f);
        frameAt = now;
        if (!mc.isPaused()) time = (time + dt) % 3600;
        // the drifting of it goes by as she goes, but not when she is put somewhere else
        Vec3 by = eyeWas == null ? Vec3.ZERO : eye.subtract(eyeWas);
        eyeWas = eye;
        if (by.lengthSqr() < 9) walk = walk.add(by);
        if (since >= 0) walk = walk.add(running.scale(dt * 20));
        walk = new Vec3(walk.x % 4096, walk.y % 4096, walk.z % 4096);

        float k = Mth.lerp(partial, thickWas, thick), s = since < 0 ? -1 : Mth.lerp(partial, sinceWas, since), sight = sight(partial);
        shown = sight = Math.min(sight, shown * (float) Math.exp(dt * 1.1 * (since < 0 ? 1 : opens)));
        List<MistPass.Ball> balls = new ArrayList<>();
        List<MistPass.Box> boxes = new ArrayList<>();
        for (Wisp w : WISPS) {
            float age = clock - w.born + partial, full = StrangerRenderer.smooth(age / 4.5f) * (1 - StrangerRenderer.smooth((age - 12) / 44));
            if (full > 0.01f) balls.add(new MistPass.Ball(w.at.add(0, 0.95 + age * 0.006, 0).subtract(eye), 1.5f + 1.3f * StrangerRenderer.smooth((age - 5) / 45), (w.leaves ? 3.6f : 2.4f) * full, 1.15f));
        }
        for (Bank b : BANKS.values()) if (b.at.distanceToSqr(eye) < 80 * 80) balls.add(new MistPass.Ball(b.at.add(0, 0.8, 0).subtract(eye), 6.5f * b.size, 1.1f * b.full / b.size, 0.62f));
        for (PortalFrame f : windows) if (f.side(eye) > -0.5) {
            float r = (float) f.discRadius(), slow = 0.5f + 0.5f * Mth.sin(time * 0.7f + f.id() % 7);
            // it wells out over the rim and sinks a little
            balls.add(new MistPass.Ball(f.center().add(f.n().scale(0.02)).add(0, -0.12 * r, 0).subtract(eye), r * (1.12f + 0.07f * slow), 2.6f, 1, f.n()));
        }
        for (int[] g : gates) {
            Vec3 in = new Vec3(-DX[g[3]], 0, -DZ[g[3]]), mouth = new Vec3(g[0] + 0.5 + DX[g[3]] * 0.5, g[1] + g[5] / 2.0, g[2] + 0.5 + DZ[g[3]] * 0.5);
            float near = 1 - StrangerRenderer.smooth((float) (mouth.distanceTo(eye) - 60) / 40);
            // it lies out over the sill a little
            if (near > 0) boxes.add(new MistPass.Box(mouth.add(in.scale(6)).subtract(eye), new Vec3(DX[g[3]] == 0 ? g[4] / 2.0 + 0.4 : 7, g[5] / 2.0 + 0.4, DX[g[3]] == 0 ? 7 : g[4] / 2.0 + 0.4), in, near));
        }
        boxes.sort(java.util.Comparator.comparingDouble(b -> b.mid().lengthSqr()));
        float full = Math.max(StrangerRenderer.smooth(k / 0.06f), Math.max(s < 0 ? 0 : 1 - StrangerRenderer.smooth((s - LONG + 3) / 3), 1 - StrangerRenderer.smooth((sight - 150) / 200)));
        boolean any = full > 0.001f || !balls.isEmpty() || !boxes.isEmpty();

        // the colour of the air there, with most of its own colour gone; where no sky is seen it is dimmer
        float grey = light(fog), sky = mc.level.getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15f, dim = mc.level.dimension() == LabyrinthDragonEntity.LABYRINTH ? 1 : 0.45f + 0.55f * sky;
        float[] to = {Math.max(0.05f, Mth.lerp(0.6f, fog[0], grey * 0.97f)) * dim, Math.max(0.055f, Mth.lerp(0.6f, fog[1], grey)) * dim, Math.max(0.065f, Mth.lerp(0.6f, fog[2], grey * 1.05f)) * dim};
        if (colour == null || !any) colour = to;
        else if (since < 0 || since > 0.4f) {
            // over there the light of the place she left goes over into the new one only slowly, as if the day broke through
            float f = 1 - (float) Math.exp(-dt / (since >= 0 ? 6.5f : 0.8f));
            for (int i = 0; i < 3; i++) colour[i] += (to[i] - colour[i]) * f;
        }
        if (since < 0) bright = 1;
        else if (since > 0.4f) bright = Mth.lerp(StrangerRenderer.smooth((s - 5) / 13), Mth.clamp(light(colour) / Math.max(0.05f, light(to)), 0.3f, 1.5f), 1);
        else bright = Mth.clamp(light(colour) / Math.max(0.05f, light(to)), 0.3f, 1.5f);
        if (!any) return null;

        double feet = eye.y - (mc.player == null ? 1.6 : mc.player.getEyeHeight());
        if (Double.isNaN(ground) || Math.abs(ground - feet) > 4) ground = feet;
        else if (mc.player != null && mc.player.onGround()) ground += (feet - ground) * (1 - Math.exp(-dt * 4));
        float low = in(LOW, k, 1, false), high = in(LOW, k, 2, false), pale = 0.6f * StrangerRenderer.smooth(k / 0.7f);
        if (s >= 0) {
            low = Math.max(low, in(LOWER, s, 1, false));
            high = Math.max(high, in(LOWER, s, 2, false));
            pale = Math.max(pale, 0.6f * (1 - StrangerRenderer.smooth((s - 3) / 12)));
        }
        return new MistPass.Air(walk, time, full, sight, low, high, (float) (eye.y - ground), colour, bright, pale, 1 - StrangerRenderer.smooth((sight - 3) / 9), balls, boxes);
    }

    /**
     * The light on her hands follows that of the place by degrees when nothing else is seen; and over there it begins with one that
     * looks as the last did at home, though every light looks different there, and goes over into the true one with the rest.
     */
    public static int handLight(int light) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - handAt) / 1e9f), f = handBlock < 0 || shown > 5000 ? 1 : 1 - (float) Math.exp(-dt / (shown < 60 ? 1.2f : 0.08f));
        handAt = now;
        handBlock = handBlock < 0 ? light & 0xFFFF : handBlock + ((light & 0xFFFF) - handBlock) * f;
        handSky += ((light >>> 16) - handSky) * f;
        // a pack has its own idea of what a light looks like: there the mist itself sees to it
        if (MistPass.afterPack()) return light;
        float block = handBlock / 16, sky = handSky / 16;
        if (since < 0) {
            if (crossing == null) System.arraycopy(looks(block, sky), 0, handNow, 0, 3);
            return Math.round(sky * 16) << 16 | Math.round(block * 16);
        }
        float[] is = looks(block, sky);
        float over = StrangerRenderer.smooth((since - 1) / 11), least = 9;
        for (int i = 0; i < 3; i++) handNow[i] = Mth.lerp(over, handLooked[i], is[i]);
        float like = light(handNow);
        int best = light;
        // dimmer in all, or brighter as if by a lamp
        for (int i = 0; i <= 30; i++) {
            float less = Math.min(1, i / 15f), more = Math.max(0, i / 15f - 1), b = Mth.lerp(more, block * less, 15), k = sky * less, off = Math.abs(light(looks(b, k)) - like);
            if (off < least) {
                least = off;
                best = Math.round(k * 16) << 16 | Math.round(b * 16);
            }
        }
        // no light here has quite the colour of that one
        float[] near = looks((best & 0xFFFF) / 16f, (best >>> 16) / 16f), tint = new float[3];
        for (int i = 0; i < 3; i++) tint[i] = Mth.clamp(handNow[i] / Math.max(0.02f, near[i]), 0.3f, 3);
        RenderSystem.setShaderColor(tint[0], tint[1], tint[2], 1);
        handTinted = true;
        return best;
    }

    /** Her hands are drawn. */
    public static void handDrawn() {
        if (handTinted) RenderSystem.setShaderColor(1, 1, 1, 1);
        handTinted = false;
    }

    /** What that light looks like in this world. */
    private static float[] looks(float block, float sky) {
        int c = ((LightPixelsAccess) Minecraft.getInstance().gameRenderer.lightTexture()).witchsatelier$lightPixels().getPixelRGBA(Mth.clamp((int) block, 0, 15), Mth.clamp((int) sky, 0, 15));
        return new float[]{(c & 255) / 255f, (c >> 8 & 255) / 255f, (c >> 16 & 255) / 255f};
    }

    // ------------------------------------------------------------------------------------------------ each frame

    private static MistPass.Air drawn;

    private static void level(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || WindowwayClient.inPortalPass()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || crossing != null && crossing.reborn) return;
        drawn = air(e.getCamera().getPosition(), mc.isPaused() ? 0 : e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (drawn == null) return;
        MistPass.level(e);
        if (!MistPass.afterPack()) finish();
    }

    private static void finished() {
        if (MistPass.waits() && MistPass.afterPack()) finish();
    }

    private static void finish() {
        if (drawn != null) MistPass.draw(drawn);
    }

    /** Between two worlds there are frames in which she is nowhere: the last one stays. */
    private static void frame(RenderFrameEvent.Post e) {
        if (crossing != null && (crossing.reborn || Minecraft.getInstance().player == null || Minecraft.getInstance().cameraEntity == null)) {
            MistPass.freeze();
            return;
        }
        finished();
        if (thick > 0.95f || since >= 0 && since < 0.5f || sight(1) < 2) MistPass.keepWhole();
    }

    /** The colour of the mist where she is, {@code lit} times as bright. */
    public static int colour(double lit) {
        float[] c = colour == null ? fog : colour;
        int out = 0;
        for (int i = 0; i < 3; i++) out = out << 8 | Mth.clamp((int) (c[i] * lit * 255), 0, 255);
        return out;
    }

    /** For the films: how thick it is before her eyes, and whether she is about to cross or has just done so. */
    public static float thickness() {
        return since >= 0 ? 1 : thick;
    }

    /** For the films: whatever was before is over. */
    public static void debugClear() {
        want = thick = thickWas = 0;
        since = sinceWas = -1;
        shown = 6000;
        colour = null;
    }

    /** For the films: whether that place lies in the mist of a gate or a bank. */
    public static boolean debugMisty(Vec3 at) {
        return about(at) < 6000;
    }

    public static boolean near() {
        return thick > 0.93f || since >= 0 && since < 6 || sight(1) < 2.5f;
    }

    /** For the films: how far she sees, and how the crossing goes. */
    public static String debug() {
        return String.format("thick %.2f since %.2f opens %.2f sight %.1f bright %.2f%s", thick, since, opens, sight(1), bright, crossing == null ? "" : " crossing");
    }
}
