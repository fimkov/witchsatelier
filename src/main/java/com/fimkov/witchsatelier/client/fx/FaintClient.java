package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.Faint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How it looks when somebody lies senseless ({@link Faint} tells who): flat on her back, breathing, and when she wakes a hand goes to
 * her head, she pushes herself up, sits a moment, and gets to her feet. To herself it is dark until her lids come open, and what she
 * sees first is the sky.
 */
public final class FaintClient {
    private FaintClient() {}

    private static final ResourceLocation ME = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "faint");

    private static final class Lying {
        int age, woke, silent;
    }

    private static final Map<UUID, Lying> LYING = new HashMap<>();
    private static Player turned;

    static void init(IEventBus modBus, IEventBus game) {
        LabyrinthPayloads.lies = p -> {
            if (p.age() < 0) {
                LYING.remove(p.who());
                return;
            }
            Lying l = LYING.computeIfAbsent(p.who(), k -> new Lying());
            l.age = p.age();
            // only set right when it is well off, so that nothing jumps
            if (l.woke < 0 || p.woke() < 0 || Math.abs(l.woke - p.woke()) > 6) l.woke = p.woke();
            l.silent = 0;
        };
        game.addListener((ClientTickEvent.Pre e) -> {
            if (LYING.isEmpty() || Minecraft.getInstance().isPaused()) return;
            LYING.entrySet().removeIf(e2 -> {
                Lying l = e2.getValue();
                l.age++;
                if (l.woke >= 0) rustles(e2.getKey(), ++l.woke);
                return l.woke > Faint.RISE || ++l.silent > 60;
            });
        });
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> LYING.clear());
        game.addListener((RenderPlayerEvent.Pre e) -> {
            float[] k = stands(e.getEntity(), e.getPartialTick());
            if (k == null) return;
            PoseStack ps = e.getPoseStack();
            ps.pushPose();
            float yaw = Mth.rotLerp(e.getPartialTick(), e.getEntity().yBodyRotO, e.getEntity().yBodyRot);
            ps.translate(0, k[1], 0);
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            ps.mulPose(Axis.XP.rotation(k[0]));
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.translate(0, -HIP, 0);
            turned = e.getEntity();
        });
        // the last that is drawn of her is her name: that does not lie down with her, but hangs over her, lower than over one who stands
        game.addListener((RenderNameTagEvent e) -> {
            if (turned != e.getEntity()) return;
            float[] k = stands(turned, e.getPartialTick());
            if (k == null) return;
            PoseStack ps = e.getPoseStack();
            float yaw = Mth.rotLerp(e.getPartialTick(), turned.yBodyRotO, turned.yBodyRot);
            ps.translate(0, HIP, 0);
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            ps.mulPose(Axis.XP.rotation(-k[0]));
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.translate(0, -k[1] - 1.1f * Math.abs(Mth.sin(k[0])), 0);
        });
        game.addListener((RenderPlayerEvent.Post e) -> {
            if (turned != e.getEntity()) return;
            e.getPoseStack().popPose();
            turned = null;
        });
        game.addListener((RenderHandEvent e) -> { if (mine() != null) e.setCanceled(true); });
        game.addListener((MovementInputUpdateEvent e) -> {
            if (mine() == null) return;
            var in = e.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        });
        game.addListener((InputEvent.InteractionKeyMappingTriggered e) -> {
            if (mine() == null) return;
            e.setCanceled(true);
            e.setSwingHand(false);
        });
        game.addListener((ViewportEvent.ComputeCameraAngles e) -> {
            Lying l = mine();
            if (l == null || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
            float w = l.woke < 0 ? 0 : l.woke + (float) e.getPartialTick(), k = 1 - up(w, 40, Faint.RISE - 6);
            e.setPitch(Mth.lerp(k, e.getPitch(), -74 + 26 * up(w, 26, 56)));
            e.setRoll(e.getRoll() + 9 * (1 - up(w, 22, 62)) + 3.5f * Mth.sin(up(w, 50, 92) * Mth.PI));
        });
        game.addListener((RenderGuiLayerEvent.Pre e) -> {
            Lying l = mine();
            if (l != null && l.woke < Faint.RISE - 12 && !e.getName().equals(ME) && !e.getName().equals(VanillaGuiLayers.CHAT)) e.setCanceled(true);
        });
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(ME, FaintClient::lids));
    }

    private static final float HIP = 0.70f;

    /** Her clothes, as she stirs, sits up, comes to her knees and stands. */
    private static void rustles(UUID id, int woke) {
        float loud = switch (woke) { case 10 -> 0.35f; case 28 -> 0.7f; case 48 -> 0.55f; case 72 -> 0.8f; default -> 0; };
        var level = Minecraft.getInstance().level;
        Player p = loud == 0 || level == null ? null : level.getPlayerByUUID(id);
        if (p != null) level.playLocalSound(p.getX(), p.getY(), p.getZ(), ModSounds.CLOTH_RUSTLE.get(), p.getSoundSource(), loud, 0.82f + 0.12f * p.getRandom().nextFloat(), false);
    }

    /** Whether anybody lies there, for the films. */
    public static boolean debugAny() {
        return !LYING.isEmpty();
    }

    private static float up(float t, float a, float b) {
        return LabyrinthFall.up(t, a, b);
    }

    private static Lying mine() {
        Minecraft mc = Minecraft.getInstance();
        return LYING.isEmpty() || mc.player == null ? null : LYING.get(mc.player.getUUID());
    }

    static boolean dark() {
        return mine() != null;
    }

    /** How far her trunk is over (from lying to upright), how high her hips are, and how far her legs are out before her. */
    private static float[] stands(Player p, float partial) {
        Lying l = LYING.isEmpty() ? null : LYING.get(p.getUUID());
        if (l == null) return null;
        float w = l.woke < 0 ? 0 : l.woke + partial;
        // up on her elbows, a moment there, then sitting; the weight goes forward over her feet, and up
        float sit = 0.36f * up(w, 26, 42) + 0.64f * up(w, 46, 62), stand = up(w, 68, 92), bow = Mth.sin(up(w, 58, 90) * Mth.PI);
        float trunk = -Mth.HALF_PI * (1 - sit) + 0.55f * bow;
        return new float[]{trunk, Mth.lerp(stand, 0.15f, HIP), (1 - stand), w, l.age + partial};
    }

    /** Lying loose, and getting up. */
    public static void pose(LivingEntity who, HumanoidModel<?> m) {
        if (!(who instanceof Player p) || DropScene.running()) return;
        float[] k = stands(p, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (k == null) return;
        float w = k[3], breath = Mth.sin(k[4] * 0.085f), awake = up(w, 4, 24), stand = 1 - k[2], sit = up(w, 26, 62);
        // on the ground whatever her trunk does
        float legs = (-Mth.HALF_PI - k[0]) * k[2];
        m.rightLeg.xRot = Mth.lerp(stand, legs - 0.55f * up(w, 48, 66) * (1 - stand), m.rightLeg.xRot);
        m.leftLeg.xRot = Mth.lerp(stand, legs - 0.02f, m.leftLeg.xRot);
        m.rightLeg.yRot = m.leftLeg.yRot = 0;
        m.rightLeg.zRot = 0.14f * k[2];
        m.leftLeg.zRot = -0.06f * k[2];
        // one arm flung out, the other over her; then a hand to her head, and both behind her to push
        float push = up(w, 24, 38) * (1 - up(w, 66, 86)), head = up(w, 8, 20) * (1 - up(w, 30, 44));
        arm(m.rightArm, Mth.lerp(awake, 0.04f, 0.1f) + 0.02f * breath, 0, Mth.lerp(awake, 1.15f, 0.5f), 1 - stand);
        arm(m.leftArm, -0.42f + 0.03f * breath, 0.35f, -0.25f, 1 - stand);
        arm(m.rightArm, -2.45f, -0.45f, 0, head);
        arm(m.leftArm, 0.85f, 0, -0.35f, push);
        arm(m.rightArm, 0.75f, 0, 0.35f, push * (1 - head));
        m.head.xRot = Mth.lerp(stand, Mth.lerp(sit, -0.10f, 0.32f), m.head.xRot);
        m.head.yRot = Mth.lerp(stand, 0.42f * (1 - awake) - 0.25f * Mth.sin(up(w, 6, 40) * Mth.PI), m.head.yRot);
        m.head.zRot = 0.08f * (1 - awake);
        m.hat.copyFrom(m.head);
    }

    private static void arm(ModelPart a, float x, float y, float z, float how) {
        a.xRot = Mth.lerp(how, a.xRot, x);
        a.yRot = Mth.lerp(how, a.yRot, y);
        a.zRot = Mth.lerp(how, a.zRot, z);
    }

    /** How far below her own eyes the camera is, and how far behind: her head lies on the ground, and comes up with her. */
    public static Vec3 eyes(LivingEntity who, float partial) {
        if (!(who instanceof Player p)) return Vec3.ZERO;
        float[] k = stands(p, partial);
        if (k == null) return Vec3.ZERO;
        float up = 0.86f, high = k[1] + up * Mth.cos(k[0]) + 0.13f, back = up * Mth.sin(k[0]);
        float yaw = p.getYRot() * Mth.DEG_TO_RAD, keep = k[2];
        return new Vec3(-Mth.sin(yaw) * back * keep, Math.min(0, high - 1.62f), Mth.cos(yaw) * back * keep);
    }

    /** How far her lids are open: a slit that closes again, wider, a slow blink, and awake. */
    private static float open(float w) {
        return Mth.clamp(0.16f * up(w, 2, 10) - 0.16f * up(w, 11, 17) + 0.5f * up(w, 20, 31) - 0.42f * up(w, 35, 40) + 1.0f * up(w, 42, 58), 0, 1.15f);
    }

    private static void lids(GuiGraphics g, DeltaTracker delta) {
        Lying l = mine();
        if (l == null) return;
        float w = l.woke < 0 ? 0 : l.woke + delta.getGameTimeDeltaPartialTick(false), open = open(w);
        if (open >= 1.1f) return;
        int wide = g.guiWidth(), high = g.guiHeight(), n = 48;
        float soft = high * 0.10f;
        // everything is still a blur of dark to eyes that were shut for so long
        int dim = Math.round(150 * (1 - up(w, 24, 60))) << 24;
        if (dim != 0) g.fill(0, 0, wide, high, dim | 0x0A0608);
        var vc = g.bufferSource().getBuffer(RenderType.gui());
        var m = g.pose().last().pose();
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) {
            float x0 = wide * i / (float) n, x1 = wide * (i + 1) / (float) n, y0 = lid(i / (float) n, open, high, side), y1 = lid((i + 1) / (float) n, open, high, side), end = side < 0 ? -2 : high + 2;
            four(vc, m, x0, end, x1, end, x1, y1 + side * soft, x0, y0 + side * soft, 0xFF060304, 0xFF060304, side);
            four(vc, m, x0, y0 + side * soft, x1, y1 + side * soft, x1, y1 - side * soft * 0.4f, x0, y0 - side * soft * 0.4f, 0xFF060304, open <= 0.001f ? 0xFF060304 : 0x00100608, side);
        }
        g.flush();
    }

    /** The edge of a lid at that place across: bowed like an eye. */
    private static float lid(float x, float open, int high, int side) {
        float c = x * 2 - 1, bow = 1 - 0.55f * c * c;
        return high / 2f + side * (open * bow * high * 0.72f - (open <= 0.001f ? high * 0.2f : 0));
    }

    private static void four(com.mojang.blaze3d.vertex.VertexConsumer vc, org.joml.Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int first, int second, int side) {
        float[][] p = {{ax, ay}, {bx, by}, {cx, cy}, {dx, dy}};
        for (int i = 0; i < 4; i++) {
            int k = side < 0 ? 3 - i : i;
            vc.addVertex(m, p[k][0], p[k][1], 0).setColor(k < 2 ? first : second);
        }
    }
}
