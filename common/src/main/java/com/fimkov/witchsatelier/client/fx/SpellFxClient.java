package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class SpellFxClient {
    private static final class Fx {
        Payloads.SpellFx p;
        double born, seen, ended = -1;
        /** A Light lantern's next sparkle (game time), 0 before the first is planned. */
        long nextSparkle;
        /** A Crystal beam's crystals: where each is (world), how it moves, and whether it has shattered. */
        Vec3[] crystal, crystalV;
        boolean[] shattered;
        double crystalAt = -1;
    }

    private static final Map<Long, Fx> FX = new HashMap<>();
    private static final Map<UUID, SoleCloud> SOLE_CLOUDS = new HashMap<>();
    private static final Matrix4f IDENTITY = new Matrix4f();

    private record Cloud(Matrix4f pose, Vec3 center, Vec3 left, Vec3 up, double radius, int color, double alpha, double seed) {}

    public static double soarSpeed(Entity e) {
        Payloads.SpellFx lift = wornLift(e);
        if (lift == null || (lift.mods() & GlyphService.WORN_SINKING) != 0) return 0;
        return Math.max(0.2, lift.length());
    }

    /** Force of the heel seal, or zero when only the forefoot seal is working. */
    public static double soarThrust(Entity e) {
        Payloads.SpellFx lift = wornLift(e);
        return lift == null || (lift.mods() & GlyphService.WORN_HOVER) != 0 ? 0 : lift.width();
    }

    public static boolean soarHover(Entity e) {
        Payloads.SpellFx lift = wornLift(e);
        return lift != null && (lift.mods() & GlyphService.WORN_HOVER) != 0;
    }

    public static boolean soaring(Entity e) {
        return wornLift(e) != null;
    }

    private static Payloads.SpellFx wornLift(Entity e) {
        for (Fx fx : FX.values()) {
            Payloads.SpellFx p = fx.p;
            if (fx.ended >= 0 || !e.getUUID().equals(p.caster()) || (p.mods() & GlyphService.WORN_FX) == 0) continue;
            if (FORMS[Math.floorMod(p.form() & 15, FORMS.length)] == Form.LIFT) return p;
        }
        return null;
    }

    private static final class Bird {
        Payloads.BirdFx p;
        double seen, born;
        final ArrayDeque<Vec3> trail = new ArrayDeque<>();
    }

    private static final Map<Long, Bird> BIRDS = new HashMap<>();
    private static final int TRAIL = 14;

    public static void acceptBird(Payloads.BirdFx p) {
        var level = Minecraft.getInstance().level;
        double now = level == null ? 0 : level.getGameTime();
        long key = p.spell() * 64 + p.bird();
        Bird b = BIRDS.computeIfAbsent(key, k -> { Bird n = new Bird(); n.born = now; return n; });
        if (now < b.born) b.born = now;
        b.p = p;
        b.seen = now;
        b.trail.addFirst(new Vec3(p.x(), p.y(), p.z()));
        while (b.trail.size() > TRAIL) b.trail.removeLast();
    }
    private static final Form[] FORMS = Form.values();

    private static final String OFF = System.getProperty("witchsatelier.fxoff", "");
    /** The visual check hides the cloud underfoot for a look at the soles. */
    public static boolean hideCloud;

    private static boolean soleCloudsVisible() {
        return !hideCloud && !OFF.contains("cloud");
    }

    public static boolean captureSoles() {
        return !WindowwayClient.inPortalPass();
    }

    public static void captureSoleCloud(Entity wearer, SoleCloud cloud) {
        SOLE_CLOUDS.put(wearer.getUUID(), cloud);
    }

    private SpellFxClient() {}

    /** Whether a glyph in invisible ink keeps its circle and motes from this viewer: from all but its author with a pen in hand. */
    static boolean hides(Payloads.SpellFx p) {
        if ((p.mods() & GlyphService.FX_HIDDEN) == 0) return false;
        LocalPlayer me = Minecraft.getInstance().player;
        return me == null || !me.getUUID().equals(p.caster()) || !com.fimkov.witchsatelier.item.InkPenItem.showsHiddenInk(me);
    }

    /** A placed spell's fx where it is seen: on a ship its place is kept with the ship's blocks, far from the ship. */
    private static Payloads.SpellFx inWorld(net.minecraft.world.level.Level level, Payloads.SpellFx p) {
        if (level == null || p.handheld() || (p.mods() & GlyphService.WORN_FX) != 0) return p;
        Vec3 o = new Vec3(p.ox(), p.oy(), p.oz()), n = new Vec3(p.nx(), p.ny(), p.nz()), d = new Vec3(p.dx(), p.dy(), p.dz());
        var onShip = Ships.toWorld(level, BlockPos.containing(o.subtract(n.scale(0.2))), 1);
        if (onShip == null) return p;
        Vec3 so = onShip.apply(o);
        n = onShip.apply(o.add(n)).subtract(so).normalize();
        d = onShip.apply(o.add(d)).subtract(so).normalize();
        return new Payloads.SpellFx(p.id(), p.color(), p.form(), false, p.caster(), so.x, so.y, so.z, (float) n.x, (float) n.y, (float) n.z,
                (float) d.x, (float) d.y, (float) d.z, p.radius(), p.length(), p.width(), p.ticksLeft(), p.duration(), p.mods(), p.stream());
    }

    public static void accept(Payloads.SpellFx p) {
        var level = Minecraft.getInstance().level;
        double now = level == null ? 0 : level.getGameTime();
        Fx fx = FX.get(p.id());
        if (fx == null) {
            if (p.ticksLeft() == 0) return;
            fx = new Fx();
            fx.born = now;
            FX.put(p.id(), fx);

            // one ring a spell (its layers come as their own payloads, without the worn flag)
            if ((p.mods() & GlyphService.WORN_FX) == 0 && p.id() > 0 && !hides(p)) {
                Payloads.SpellFx at = inWorld(level, p);
                DrawnFx.glyphRing(at.ox(), at.oy(), at.oz(), at.nx(), at.ny(), at.nz(), p.handheld() ? 0.32 : p.radius(), 0xFF000000 | p.color());
            }
            var me = Minecraft.getInstance().player;
            if (me != null && p.handheld() && p.id() > 0 && me.getUUID().equals(p.caster())) {
                boolean off = PageKind.of(me.getOffhandItem()) != null;
                me.swing(off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            }
        }
        fx.p = p;

        if (now < fx.born) fx.born = now;
        fx.seen = now;
        if (p.ticksLeft() == 0 && fx.ended < 0) fx.ended = now;
    }

    /**
     * The moving parts of lasting spells, each tick: a Light lantern's rare sparkle (both styles), and in the Drawn
     * style a water jet's curling spiral lines running along it and the curls of its splash where it ends.
     */
    public static void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || FX.isEmpty() || mc.isPaused()) return;
        boolean drawn = DrawnFx.drawn();
        long now = mc.level.getGameTime();
        for (Fx fx : FX.values()) {
            Payloads.SpellFx p = fx.p;
            if (fx.ended >= 0 || (p.mods() & GlyphService.WORN_FX) != 0) continue;
            if ((p.stream() & GlyphService.STREAM_BEAM) != 0 && now - fx.seen <= 40) beamParticles(mc, fx, now);
            // Spilling Water wells up as the Stranger's spring does, a jet of water standing over the glyph
            if (!p.handheld() && p.ny() > 0.7f && now - fx.seen <= 40 && FORMS[Math.floorMod(p.form() & 15, FORMS.length)] == Form.SPILL
                    && ((p.form() & 0xFF) >> 4) - 1 == Sigil.WATER.ordinal() && (p.mods() & SpellProgram.STEED) == 0
                    && Ships.toWorld(mc.level, BlockPos.containing(p.ox(), p.oy() - 0.2, p.oz()), 1) == null)
                com.fimkov.witchsatelier.client.StrangerMagic.keepFountain(p.id(), new Vec3(p.ox(), p.oy(), p.oz()),
                        Math.min(6, 0.9 + p.radius() * 0.7), net.minecraft.util.Mth.clamp(p.radius() * 0.18, 0.125, 1.2), net.minecraft.util.Mth.clamp(p.radius() * 1.1, 1.9, 7));
            // a Rising Platform of Water stands as real water, as wide and tall as the column that carries its riders
            if (now - fx.seen <= 40 && waterPillar(mc, p))
                com.fimkov.witchsatelier.client.StrangerMagic.keepPillar(p.id(), new Vec3(p.ox(), p.oy(), p.oz()), p.width(), p.length(),
                        p.handheld() ? p.caster() : null);
            p = inWorld(mc.level, p);
            boolean hidden = hides(p);
            // a Floatglow Lamp lights the stones under the feet of whoever it drifts after, as Olruggio's glowstone path
            // and the Stranger's do (not from the hand, and not when it is held still by a Convergence)
            if (!hidden && !p.handheld() && now - fx.seen <= 40 && FORMS[Math.floorMod(p.form() & 15, FORMS.length)] == Form.LIFT
                    && ((p.form() & 0xFF) >> 4) - 1 == Sigil.LIGHT.ordinal()) {
                Vec3 o = new Vec3(p.ox(), p.oy(), p.oz());
                net.minecraft.world.entity.player.Player near = mc.level.getNearestPlayer(o.x, o.y + 3, o.z, 8, false);
                if (near != null && !near.isSpectator() && com.fimkov.witchsatelier.config.ClientConfig.glowstonePath())
                    com.fimkov.witchsatelier.client.GlowstonePath.keepPool(p.id(), near.position(), new Vec3(0, 1, 0), 1.9);
            }
            if (isLantern(p)) {
                if (!hidden) lanternSparkle(mc, fx, now, drawn);
                continue;
            }
            if (!drawn || p.length() <= 0) continue;
            if (FORMS[Math.floorMod(p.form() & 15, FORMS.length)] != Form.BEAM) continue;
            if (((p.form() & 0xFF) >> 4) - 1 != Sigil.WATER.ordinal()) continue;
            double len = p.length();
            if (mc.player != null && mc.player.distanceToSqr(p.ox(), p.oy(), p.oz()) > 96 * 96) continue;
            long k = now + p.id();
            if (k % 2 == 0) {
                double at = mc.level.random.nextDouble() * len * 0.8;
                DrawnFx.spawn(StrokeParticle.Look.SPIRAL, p.ox() + p.dx() * at, p.oy() + p.dy() * at, p.oz() + p.dz() * at,
                        p.dx() * 0.5, p.dy() * 0.5, p.dz() * 0.5, -1, (float) Math.max(0.8, Math.min(1.6, p.width() * 2)));
            }
            if (k % 4 == 0)
                DrawnFx.spawn(StrokeParticle.Look.SPLASH, p.ox() + p.dx() * len, p.oy() + p.dy() * len, p.oz() + p.dz() * len,
                        0, 0, 0, -1, 1.2f);
        }
    }

    /**
     * A lasting beam's particles, each tick, as the server sent them before 1.9.0 (ActiveSpell.beam and flourish): the
     * same kinds, counts, spread and speeds, spawned through the same path a particle packet takes on arrival
     * ({@link #emit}), so the 32-block limit and the particle setting apply as before. Only the network stream is gone.
     */
    private static void beamParticles(Minecraft mc, Fx fx, long now) {
        Payloads.SpellFx p = fx.p;
        double len = p.length(), width = p.width();
        if (len <= 0) return;
        var level = mc.level;
        var rnd = level.random;
        Vec3 from = new Vec3(p.ox(), p.oy(), p.oz()), n = new Vec3(p.nx(), p.ny(), p.nz()), dir = new Vec3(p.dx(), p.dy(), p.dz());
        if (!p.handheld()) {
            var onShip = Ships.toWorld(level, BlockPos.containing(from.subtract(n.scale(0.2))), 1);
            if (onShip != null) {
                Vec3 so = onShip.apply(from);
                n = onShip.apply(from.add(n)).subtract(so).normalize();
                dir = onShip.apply(from.add(dir)).subtract(so).normalize();
                from = so;
            }
        }
        // nothing of it within the particle range: skip the work (emit() would drop every one anyway)
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 rel = eye.subtract(from);
        double along = Math.max(0, Math.min(len, rel.dot(dir)));
        if (rel.subtract(dir.scale(along)).lengthSqr() > 40 * 40) return;

        int el = ((p.form() & 0xFF) >> 4) - 1;
        Sigil element = el >= 0 && el < Sigil.values().length ? Sigil.values()[el] : null;
        if (element == null) return;
        long age = (long) Math.max(0, now - fx.born);
        boolean gentle = (p.stream() & GlyphService.STREAM_GENTLE) != 0, hit = (p.stream() & GlyphService.STREAM_HIT) != 0;
        switch (element) {
            case FIRE -> {
                int flames = (int) Math.min(24, 4 + len * 0.8 + width * 4);
                for (int i = 0; i < flames; i++) {
                    double sp = 0.25 + rnd.nextDouble() * 0.5;
                    Vec3 v = dir.scale(sp).add(rnd.nextGaussian() * 0.03 * width, rnd.nextGaussian() * 0.03 * width + 0.01, rnd.nextGaussian() * 0.03 * width);
                    Vec3 at = from.add(dir.scale(rnd.nextDouble() * Math.min(len, 3)));
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.flame(
                            i % 3 == 0 ? 1f : 1.4f), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
                }
                if (age % 3 == 0) {
                    Vec3 end = from.add(dir.scale(len));
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.smoke(1.6f), end.x, end.y, end.z, 1, width * 0.3, width * 0.3, width * 0.3, 0.02);
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.burst(0.6f), end.x, end.y, end.z, rnd.nextInt(3) == 0 ? 1 : 0, 0.1, 0.1, 0.1, 0);
                }
            }
            case WIND, WIND_UNDERFOOT, AERIFORMS -> {
                if (age % 2 == 0) {
                    Vec3 at = from.add(dir.scale(rnd.nextDouble() * len));
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.sickle(1.3f), at.x, at.y, at.z, 1, width * 0.3, width * 0.3, width * 0.3, 0);
                }
                for (int i = 0; i < 3; i++) {
                    Vec3 v = dir.scale(0.6 + rnd.nextDouble() * 0.6);
                    Vec3 at = from.add(dir.scale(rnd.nextDouble() * len * 0.3)).add(rnd.nextGaussian() * width * 0.3, rnd.nextGaussian() * width * 0.3, rnd.nextGaussian() * width * 0.3);
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.streak(1.2f), at.x, at.y, at.z, 0, v.x * 0.5, v.y * 0.5, v.z * 0.5, 1);
                }
            }
            case EARTH -> {
                var mat = p.handheld() ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                        : level.getBlockState(BlockPos.containing(from.subtract(n.scale(0.5))));
                if (mat.isAir()) mat = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                var grit = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, mat);
                Vec3 at = from.add(dir.scale(rnd.nextDouble() * len));
                emit(mc, grit, at.x, at.y, at.z, 3, width * 0.3, width * 0.3, width * 0.3, 0.1);
                if (hit && age % 4 == 0) {
                    Vec3 h = from.add(dir.scale(len));
                    emit(mc, grit, h.x, h.y, h.z, 8, 0.3, 0.3, 0.3, 0.15);
                }
            }
            case LIGHT -> {
                // slow motes of light round the strokes, drifting up
                for (int i = 0; i < 2; i++) {
                    Vec3 at = from.add(dir.scale(rnd.nextDouble() * len)).add(rnd.nextGaussian() * width * 0.5, rnd.nextGaussian() * width * 0.3, rnd.nextGaussian() * width * 0.5);
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.star(element, 0.5f + rnd.nextFloat() * 0.4f), at.x, at.y, at.z, 0, dir.x * 0.02, dir.y * 0.02 + 0.005, dir.z * 0.02, 1);
                }
            }
            case CRYSTAL -> {
                if (age % 3 == 0) {
                    Vec3 at = from.add(dir.scale(rnd.nextDouble() * len));
                    emit(mc, com.fimkov.witchsatelier.fx.Drawn.star(element, 0.9f), at.x, at.y, at.z, 1, width * 0.25, width * 0.25, width * 0.25, 0.01);
                }
            }
            default -> {}
        }
        var part = com.fimkov.witchsatelier.spell.ElementLook.particle(element);
        int count = (int) Math.ceil(len * 0.8);
        double s = width * 0.35;
        for (int i = 0; i < count; i++) {
            Vec3 at = from.add(dir.scale(len * rnd.nextDouble()));
            emit(mc, part, at.x, at.y, at.z, 1, s, s, s, element == Sigil.WIND ? 0.05 : 0.01);
        }
    }

    /**
     * Spawns particles as a {@code ServerLevel.sendParticles} packet does when it arrives (ClientPacketListener
     * .handleParticleEvent): with {@code count} 0 one particle at the point moving at {@code (dx, dy, dz) * speed};
     * else {@code count} particles spread by a gaussian of {@code (dx, dy, dz)}, each moving at a gaussian of
     * {@code speed}. The packet carries the spread and speed as floats, so they are rounded the same way.
     */
    static void emit(Minecraft mc, net.minecraft.core.particles.ParticleOptions part, double x, double y, double z, int count,
                     double dx, double dy, double dz, double speed) {
        var level = mc.level;
        var rnd = level.random;
        float fx = (float) dx, fy = (float) dy, fz = (float) dz, sp = (float) speed;
        if (count == 0) {
            level.addParticle(part, false, x, y, z, sp * fx, sp * fy, sp * fz);
            return;
        }
        for (int i = 0; i < count; i++) {
            double ox = rnd.nextGaussian() * fx, oy = rnd.nextGaussian() * fy, oz = rnd.nextGaussian() * fz;
            double vx = rnd.nextGaussian() * sp, vy = rnd.nextGaussian() * sp, vz = rnd.nextGaussian() * sp;
            level.addParticle(part, false, x + ox, y + oy, z + oz, vx, vy, vz);
        }
    }

    /** Whether a spell is a Light lantern (Manifest with the Light sigil, no cage or steed): drawn by {@link #lantern}. */
    private static boolean isLantern(Payloads.SpellFx p) {
        return FORMS[Math.floorMod(p.form() & 15, FORMS.length)] == Form.MANIFEST
                && ((p.form() & 0xFF) >> 4) - 1 == Sigil.LIGHT.ordinal()
                && (p.mods() & (SpellProgram.CAGE | SpellProgram.STEED)) == 0;
    }

    /**
     * A lantern's sparkle, one every 25 to 40 ticks, near its light and drifting up: a calm pen twinkle. Client side only, so lanterns send no particles over the network.
     */
    private static void lanternSparkle(Minecraft mc, Fx fx, long now, boolean drawn) {
        var r = mc.level.random;
        if (fx.nextSparkle == 0) {
            fx.nextSparkle = now + 8 + r.nextInt(25);
            return;
        }
        if (now < fx.nextSparkle) return;
        fx.nextSparkle = now + 25 + r.nextInt(16);
        LocalPlayer me = mc.player;
        if (me == null) return;
        Payloads.SpellFx p = fx.p;
        Vec3 o = new Vec3(p.ox(), p.oy(), p.oz()), n = new Vec3(p.nx(), p.ny(), p.nz());
        if (p.handheld() && me.getUUID().equals(p.caster())) {
            // where draw() puts the witch's own lantern
            Vec3 look = me.getViewVector(1);
            o = me.getEyePosition(1).add(look.scale(0.9)).subtract(0, 0.25, 0);
            n = look;
        } else if (!p.handheld()) {
            var onShip = Ships.toWorld(mc.level, BlockPos.containing(o.subtract(n.scale(0.2))), 1);
            if (onShip != null) {
                Vec3 so = onShip.apply(o);
                n = onShip.apply(o.add(n)).subtract(so).normalize();
                o = so;
            }
        }
        if (me.distanceToSqr(o) > 48 * 48) return;
        double sc = lanternScale(p);
        Vec3 at = o.add(n.scale(LANTERN_LIFT * sc));
        double a = r.nextDouble() * Math.PI * 2, d = (0.22 + r.nextDouble() * 0.3) * sc;
        double x = at.x + Math.cos(a) * d, y = at.y + (0.05 + r.nextDouble() * 0.25) * sc, z = at.z + Math.sin(a) * d;
        if (drawn) DrawnFx.spawn(StrokeParticle.Look.TWINKLE, x, y, z, 0, 0.012, 0, LANTERN_HALO, 0.5f);
        else mc.level.addParticle(com.fimkov.witchsatelier.spell.ElementLook.particle(Sigil.LIGHT), x, y, z, 0, 0.004, 0);
    }

    public static void clear() {
        FX.clear();
        BIRDS.clear();
        SOLE_CLOUDS.clear();
    }

    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        boolean mainView = !WindowwayClient.inPortalPass();
        if (FX.isEmpty() && BIRDS.isEmpty()) {
            if (mainView) SOLE_CLOUDS.clear();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        PoseStack ps = e.getPoseStack();
        frustum = e.getFrustum();
        // the size of a pixel one block from the eye, for drawing round shapes with no more sides than can be seen
        pixel = 2.0 / (Math.max(0.1f, e.getProjectionMatrix().m11()) * Math.max(1, mc.getWindow().getHeight()));
        try {
            draw(mc, e.getPartialTick().getGameTimeDeltaPartialTick(false), e.getCamera().getPosition(), ps.last().pose(),
                    mc.renderBuffers().bufferSource(), e.getCamera(), null);
        } finally {
            if (mainView) SOLE_CLOUDS.clear();
            frustum = null;
            pixel = 0;
        }
    }

    /** The level's view while drawing it (null through a window): spells wholly outside it are not drawn. */
    private static net.minecraft.client.renderer.culling.Frustum frustum;
    /** Blocks per pixel one block from the eye while drawing the level's view; 0 draws every shape at full detail. */
    private static double pixel;

    /** Whether a sphere round {@code c} (world space) may be seen in the level's view. */
    private static boolean inView(Vec3 c, double r) {
        return frustum == null || frustum.isVisible(new net.minecraft.world.phys.AABB(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r));
    }

    /**
     * The spells round the far window of a Windowway, drawn again into its far side: their rings, beams, lamps and
     * clouds, as an eye looking out of the far window sees them.
     */
    public static void drawFar(com.fimkov.witchsatelier.client.portal.FarLook far) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (FX.isEmpty() && BIRDS.isEmpty())) return;
        draw(mc, far.partialTick(), far.eye(), new Matrix4f(), far.buffers(), far.camera(), far);
    }

    /** Draws the spells seen from {@code cam}; with {@code far}, only those round its far window, leaving the rest be. */
    private static void draw(Minecraft mc, float pt, Vec3 cam, Matrix4f m, MultiBufferSource.BufferSource buffers, net.minecraft.client.Camera camera,
                             com.fimkov.witchsatelier.client.portal.FarLook far) {
        double time = mc.level.getGameTime() + pt;
        VertexConsumer vc = buffers.getBuffer(WitchRenderTypes.GLOW);
        LocalPlayer me = mc.player;
        List<Object[]> waterJets = new ArrayList<>(), rains = new ArrayList<>(), pyres = new ArrayList<>();
        List<Cloud> clouds = new ArrayList<>();
        boolean mainView = far == null && !WindowwayClient.inPortalPass();
        // the axes of the view's plane, for what faces the eye (a lantern's light)
        Vec3 faceLeft = new Vec3(camera.getLeftVector()), faceUp = new Vec3(camera.getUpVector());

        for (Iterator<Fx> it = FX.values().iterator(); it.hasNext(); ) {
            Fx fx = it.next();
            Payloads.SpellFx p = fx.p;
            boolean worn = (p.mods() & GlyphService.WORN_FX) != 0;
            Form form = FORMS[Math.floorMod(p.form() & 15, FORMS.length)];
            boolean wornLift = worn && form == Form.LIFT;
            boolean falling = fx.crystal != null;
            double fade = fx.ended < 0 ? 1 : 1 - (time - fx.ended) / (wornLift ? SoleCloud.DISSIPATE : falling ? 60.0 : 10.0);
            if (fade <= 0 || (fx.ended < 0 && time - fx.seen > 40)) {
                if (far == null) it.remove();
                continue;
            }
            double left = p.duration() > 0 ? Math.max(0, (p.ticksLeft() - (time - fx.seen)) / p.duration()) : 1;
            double life = fx.ended < 0 ? 0.35 + 0.65 * left : 0.35;
            int color = p.color();
            Vec3 o = new Vec3(p.ox(), p.oy(), p.oz());
            Vec3 n = new Vec3(p.nx(), p.ny(), p.nz());
            Vec3 d = new Vec3(p.dx(), p.dy(), p.dz());

            var onShip = p.handheld() ? null : Ships.toWorld(mc.level, BlockPos.containing(o.subtract(n.scale(0.2))), pt);
            if (onShip != null) {
                Vec3 so = onShip.apply(o);
                n = onShip.apply(o.add(n)).subtract(so).normalize();
                d = onShip.apply(o.add(d)).subtract(so).normalize();
                o = so;
            }
            boolean mine = me != null && p.handheld() && me.getUUID().equals(p.caster());
            if (mine) {
                Vec3 look = me.getViewVector(pt);
                o = me.getEyePosition(pt).add(look.scale(0.9)).subtract(0, 0.25, 0);
                d = look.add(d.subtract(n)).normalize();
                n = look;
            }
            // through a window, only what lies round the far one; and not a window's own glyph, which would lie over the opening
            if (far != null && (!far.shows(o) || far.onWindow(o))) continue;
            double radius = p.handheld() ? 0.32 : p.radius();
            // wholly outside the view: a sphere holding all it draws (rings, mods, beams, columns, rain clouds)
            if (!mine && (p.mods() & GlyphService.WORN_FX) == 0
                    && !inView(o, 7 + radius * 5.4 + Math.max(radius, p.length()) * 1.6 + p.width() * 2)) continue;
            Vec3 lo = o.subtract(cam);
            Vec3[] ab = basis(n);
            Vec3 ringAt = lo.add(n.scale(0.012));
            double age = Math.max(0, time - fx.born);

            if (worn) {
                if (wornLift && soleCloudsVisible()) {
                    SoleCloud anchor = mainView ? SOLE_CLOUDS.get(p.caster()) : null;
                    Matrix4f cloudPose = IDENTITY;
                    if (anchor == null) {
                        var wearer = mc.level.getPlayerByUUID(p.caster());
                        boolean firstPerson = wearer != null && wearer == me && camera.getEntity() == me && !camera.isDetached();
                        // The first-person camera and portal snapshots have no posed soles to sample here.
                        if (!mainView || firstPerson && !wearer.isInWater() && !wearer.isPassenger()) {
                            double visibility = Math.min(1, age / SoleCloud.APPEAR);
                            Vec3 feet = wearer == null ? lo : wearer.getPosition(pt).subtract(cam);
                            double yaw = wearer == null ? 0 : Math.toRadians(wearer.getViewYRot(pt));
                            anchor = new SoleCloud(feet, new Vec3(0, -1, 0), new Vec3(Math.cos(yaw), 0, Math.sin(yaw)), visibility);
                            cloudPose = m;
                        }
                    }
                    if (anchor != null) {
                        double visibility = Math.min(anchor.easedVisibility(), fade * fade * (3 - 2 * fade));
                        Vec3 center = anchor.sole().add(anchor.outward().scale(0.13 + 0.17 * visibility));
                        double radiusCloud = 0.36 * (0.45 + 0.55 * visibility);
                        SoleCloud.Silhouette silhouette = anchor.silhouette(faceLeft, faceUp);
                        clouds.add(new Cloud(cloudPose, center, silhouette.left(), silhouette.up(),
                                radiusCloud, color, 0.5 * visibility, p.id()));
                    }
                }
                continue;
            }
            int el = ((p.form() & 0xFF) >> 4) - 1;
            boolean lamp = isLantern(p);
            // a glyph in invisible ink: no circle, and of a lamp nothing but its light; what a spell does still shows
            boolean hidden = hides(p), rings = !hidden && !OFF.contains("rings");
            if (hidden && (lamp || form == Form.LIFT && el == Sigil.LIGHT.ordinal())) continue;
            if (!rings) {  } else if (age < 18) {
                double f = Math.min(1, Math.max(0, age / 18.0));
                ring(vc, m, ringAt, ab, radius * (0.85 + 0.75 * f), radius * (0.08 + 0.12 * (1 - f)), color, (1 - f) * 0.95, 1, 0);
                if (!p.handheld()) introLook(vc, m, ringAt, n, ab, el, radius, f, color, time);
            }
            double spin = time * 0.02;
            if (rings) {
                // under a lantern the plate's ring steps back, so its light is what is seen
                ring(vc, m, ringAt, ab, radius, radius * 0.035, color, (lamp ? 0.3 : 0.55) * life * fade, 4, spin);
                // over an open Windowway the inner ring would lie across the far side, as if on glass: it stays off
                if (!lamp && !com.fimkov.witchsatelier.client.portal.WindowwayClient.openedAt(o))
                    ring(vc, m, ringAt, ab, radius * 0.82, radius * 0.025, color, 0.4 * life * fade, 6, -spin * 1.4);
            }

            if (!OFF.contains("mods")) mods(vc, m, lo, n, ab, radius, p, color, life * fade, time);
            if (lamp && !OFF.contains("lantern")) lantern(vc, m, lo, n, faceLeft, faceUp, lanternScale(p), life * fade, time, p.id());
            boolean water = el == Sigil.WATER.ordinal();
            double flicker = 0.82 + 0.18 * Math.sin(time * 1.3 + p.id());
            switch (form) {
                case BEAM -> {
                    if (p.length() > 0) {
                        if (water) waterJets.add(new Object[]{lo, d, (double) p.length(), (double) p.width(), fade});
                        else if (!OFF.contains("beam")) {
                            // it is thrown out of the glyph (a quick start, easing as it reaches), swelling as it lands, and
                            // at the end its tail runs up after its head and it is gone at the far end, not switched off
                            double full = p.length();
                            double out = Math.min(1, age / 9.0), head = full * (1 - Math.pow(1 - out, 3));
                            double gone = fx.ended < 0 ? 0 : Math.min(1, (time - fx.ended) / 10.0);
                            double tail = full * gone * gone;
                            double swell = 1 + 0.6 * Math.sin(Math.PI * Math.min(1, age / 16.0)) * (1 - Math.min(1, age / 16.0));
                            double bw = p.width() * swell * (1 - 0.5 * gone);
                            double alive = 1 - 0.3 * gone;
                            Vec3 from = lo.add(d.scale(tail));
                            double len = Math.max(0.05, head - tail);
                            if (el == Sigil.FIRE.ordinal()) fireBeam(vc, m, from, d, len, bw, alive * flicker, time);
                            else if (el == Sigil.LIGHT.ordinal()) lightInk(vc, m, from, d, len, bw, alive, time);
                            else if (el == Sigil.CRYSTAL.ordinal()) {
                                crystalChain(mc, vc, m, fx, o, cam, d, full, p.width() * swell, color, time, far == null);
                                Vec3 cf = fx.ended < 0 ? from : lo;
                                if (fx.ended < 0) crystalBeam(vc, m, cf, d, len, bw, color, alive, time);
                            }
                            else if (el == Sigil.EARTH.ordinal()) earthBeam(vc, m, from, d, len, bw, alive, time);
                            else if (el == Sigil.WIND.ordinal() || el == Sigil.WIND_UNDERFOOT.ordinal()) windBeam(vc, m, from, d, len, bw, alive, time);
                            else beam(vc, m, from, d, len, bw, color, alive * flicker, time);
                            // a bright head while it is thrown out, and again as it leaves
                            double flare = Math.max(1 - out, gone > 0 ? 1 - gone : 0);
                            if (flare > 0.02) {
                                Vec3 tip = lo.add(d.scale(head));
                                Vec3[] tb = basis(d);
                                ring(vc, m, tip, tb, bw * (0.6 + 0.8 * (1 - flare)), bw * 0.35, 0xFFFFFF, flare * 0.9, 1, 0);
                                ring(vc, m, tip, tb, bw * (1.2 + 1.5 * (1 - flare)), bw * 0.12, color, flare * 0.7, 1, 0);
                            }
                            // where it leaves the glyph: a ring thrown out along the floor at the start
                            if (age < 14) {
                                double f = age / 14.0;
                                ring(vc, m, ringAt, ab, radius * (0.6 + 1.2 * f) + bw, radius * 0.08 * (1 - f) + 0.02, color, (1 - f) * (1 - f), 1, 0);
                            }
                        }
                    }
                }
                case LIFT -> {
                    if ((p.mods() & GlyphService.PYRE_FX) != 0) {
                        // a Pyreball: no lift column or dome, a flat warm spot on the glyph and the inked ball round the food
                        pyres.add(new Object[]{ringAt, n, radius, pyreBall(mc, p, o, n, d, pt).subtract(cam), (double) p.width(),
                                life * fade, (double) p.id()});
                        break;
                    }
                    if (OFF.contains("column")) { }
                    else if (el == Sigil.WIND.ordinal() || el == Sigil.WIND_UNDERFOOT.ordinal()) liftWind(vc, m, lo, n, p.width(), p.length(), life * fade, time);
                    else if (el == Sigil.WATER.ordinal()) { if (!waterPillar(mc, p)) liftWater(vc, m, lo, n, p.width(), p.length(), life * fade, time); }
                    else column(vc, m, lo, n, p.width(), p.length(), color, 0.22 * life * fade);
                    if (!OFF.contains("cloud")) clouds.add(new Cloud(m, lo.add(n.scale(0.05)), faceLeft, faceUp, Math.min(0.9, Math.max(0.4, radius * 0.45)), color, life * fade, p.id()));
                }
                case RAIN -> {
                    if (water) rains.add(new Object[]{lo, n, (double) Math.max(radius, p.length()), (double) radius, fade * life, (double) p.id()});
                    else if (!p.handheld()) rainLook(vc, m, lo.add(n.scale(0.05)), n, ab, el, radius, Math.max(radius, p.length()), color, fade * life, time, p.id());
                    else {
                        double reach = Math.max(radius, p.length());
                        for (int k = 0; k < 3; k++) {
                            double ph = ((time * 0.03 + k / 3.0) % 1.0);
                            double rr = radius + (reach - radius) * ph;
                            ring(vc, m, lo.add(n.scale(0.05)), ab, rr, 0.05, color, 0.35 * Math.sin(Math.PI * ph) * fade, 1, 0);
                        }
                    }
                }
                case BOLTS -> {
                    double ph = (age % 4) / 4.0;
                    ring(vc, m, lo.add(d.scale(0.2)), basis(d), radius * (0.6 + 0.9 * ph), 0.06, color, 0.7 * (1 - ph) * fade, 1, 0);
                }
                case PETRIFY -> {
                    double charge = Math.pow(Math.min(1, age / 12.0), 2);
                    if (age < 16) {
                        double flash = age < 12 ? charge : (16 - age) / 4.0;
                        ring(vc, m, lo.add(n.scale(0.07)), ab, radius * (0.84 + 0.16 * charge),
                                0.11, 0xFF94D8FF, flash * 0.80 * fade, 1, 0);
                    }
                    if (age >= 13 && age < 52) {
                        double pulse = 1 - (age - 13) / 39.0;
                        ring(vc, m, lo.add(n.scale(0.04)), ab, Math.max(radius, p.length()),
                                0.075, 0xFF65AFED, 0.42 * pulse * fade, 1, 0);
                    }
                }
                case PULL, SPILL -> {
                    double reach = Math.max(radius, p.length());
                    Vec3 floor = lo.add(n.scale(0.05));
                    if (!p.handheld() && form == Form.SPILL
                            && spillLook(vc, m, floor, n, ab, el, p.mods(), radius, reach, color, life * fade, age, time, p.id())) break;
                    if (!p.handheld() && form == Form.PULL) {
                        pullLook(vc, m, floor, n, ab, el, p.mods(), reach, color, life * fade, time, p.id());
                        break;
                    }
                    for (int k = 0; k < 3; k++) {
                        double ph = ((time * 0.03 + k / 3.0) % 1.0);
                        double rr = form == Form.PULL ? reach * (1 - ph) : radius + (reach - radius) * ph;
                        ring(vc, m, lo.add(n.scale(0.05)), ab, rr, 0.05, color, 0.35 * Math.sin(Math.PI * ph) * fade, 1, 0);
                    }
                }
                default -> {}
            }
        }
        for (Iterator<Bird> it = BIRDS.values().iterator(); it.hasNext(); ) {
            Bird b = it.next();
            double since = Math.max(0, time - b.seen);
            double alpha = Math.min(1, Math.max(0.2, (time - b.born) / 6.0)) * (since < 2 ? 1 : 1 - (since - 2) / 6.0);
            Payloads.BirdFx p = b.p;
            double left = p.life() - p.age() - since;
            alpha *= Math.min(1, left / 12.0);
            if (alpha <= 0.01) {
                if (far == null) it.remove();
                continue;
            }
            Vec3 vel = new Vec3(p.vx(), p.vy(), p.vz());
            Vec3 at = new Vec3(p.x(), p.y(), p.z()).add(vel.scale(Math.min(since, 2)));
            if (far != null && !far.shows(at)) continue;
            if (frustum != null) {
                // the bird and its whole trail
                double x0 = at.x, y0 = at.y, z0 = at.z, x1 = at.x, y1 = at.y, z1 = at.z;
                for (Vec3 q : b.trail) {
                    x0 = Math.min(x0, q.x); y0 = Math.min(y0, q.y); z0 = Math.min(z0, q.z);
                    x1 = Math.max(x1, q.x); y1 = Math.max(y1, q.y); z1 = Math.max(z1, q.z);
                }
                if (!frustum.isVisible(new net.minecraft.world.phys.AABB(x0 - 1, y0 - 1, z0 - 1, x1 + 1, y1 + 1, z1 + 1))) continue;
            }
            bird(vc, m, at.subtract(cam), vel, p.color(), alpha, time + p.bird() * 7.3, p.age() + since);

            Vec3 prev = at;
            int k = 0;
            for (Vec3 q : b.trail) {
                double f = 1 - (double) k++ / TRAIL;
                Vec3 side = q.subtract(prev).cross(new Vec3(0, 1, 0));
                if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
                side = side.normalize();
                fan(vc, m, prev.subtract(cam), q.subtract(cam), side, 0.09 * f, 0.09 * Math.max(0, f - 1.0 / TRAIL), p.color(), alpha * 0.5 * f, alpha * 0.5 * (f - 1.0 / TRAIL));
                fan(vc, m, prev.subtract(cam), q.subtract(cam), new Vec3(0, 1, 0), 0.09 * f, 0.09 * Math.max(0, f - 1.0 / TRAIL), p.color(), alpha * 0.5 * f, alpha * 0.5 * (f - 1.0 / TRAIL));
                prev = q;
            }
        }
        buffers.endBatch(WitchRenderTypes.GLOW);
        if (!clouds.isEmpty()) {
            // the glass clouds bend the picture behind them, which is drawn by then; through a window they are plain
            if (far == null && glassShader != null && !OFF.contains("glass")) {
                glassClouds(mc, clouds, time);
            } else {
                VertexConsumer cv = buffers.getBuffer(WitchRenderTypes.CLOUD);
                for (Cloud c : clouds) liftCloud(cv, c, time);
                buffers.endBatch(WitchRenderTypes.CLOUD);
            }
        }
        if (!pyres.isEmpty()) {
            VertexConsumer veil = buffers.getBuffer(WitchRenderTypes.VEIL);
            for (Object[] q : pyres) {
                Vec3 spotAt = (Vec3) q[0], sn = (Vec3) q[1];
                double alpha = (double) q[5];
                warmSpot(veil, m, spotAt.add(sn.scale(0.01)), basis(sn), (double) q[2] * 0.75, alpha);
                if (DrawnFx.drawn() && !OFF.contains("pyreball"))
                    pyreball(veil, m, (Vec3) q[3], (double) q[4], alpha, time, (double) q[6]);
            }
            buffers.endBatch(WitchRenderTypes.VEIL);
        }
        if (!waterJets.isEmpty() || !rains.isEmpty()) {
            VertexConsumer veil = buffers.getBuffer(WitchRenderTypes.VEIL);
            for (Object[] j : waterJets) waterJet(veil, m, (Vec3) j[0], (Vec3) j[1], (double) j[2], (double) j[3], (double) j[4], time);
            for (Object[] r : rains) rain(veil, m, (Vec3) r[0], (Vec3) r[1], (double) r[2], (double) r[3], (double) r[4], (double) r[5], time);
            buffers.endBatch(WitchRenderTypes.VEIL);
        }
    }

    private static void mods(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, double radius, Payloads.SpellFx p, int color,
                             double alpha, double time) {
        int mods = p.mods();
        double r = Math.max(2.5, radius * 2.2);
        if ((mods & SpellProgram.WARD) != 0) {
            for (int k = 1; k <= 4; k++) {
                double phi = k * Math.PI / 10;
                ring(vc, m, c.add(n.scale(Math.sin(phi) * r)), ab, Math.cos(phi) * r, 0.04, color, 0.28 * alpha, 1, 0);
            }
            ring(vc, m, c.add(n.scale(0.02)), ab, r, 0.06, color, 0.45 * alpha, 1, 0);
            for (int k = 0; k < 8; k++) {
                double th = k * Math.PI / 4 + time * 0.01;
                Vec3 dir = ab[0].scale(Math.cos(th)).add(ab[1].scale(Math.sin(th)));
                Vec3 prev = c.add(dir.scale(r));
                for (int i = 1; i <= 6; i++) {
                    double phi = i * Math.PI / 12;
                    Vec3 at = c.add(dir.scale(Math.cos(phi) * r)).add(n.scale(Math.sin(phi) * r));
                    fan(vc, m, prev, at, dir, 0.03, 0.03, color, 0.3 * alpha, 0.3 * alpha);
                    prev = at;
                }
            }
        }
        if ((mods & SpellProgram.BIND) != 0) {
            for (int k = 0; k < 6; k++) {
                Vec3 prev = null;
                for (int i = 0; i <= 14; i++) {
                    double h = i * 0.15, a = k * Math.PI / 3 + h * 2.2 + time * 0.08;
                    double rr = radius * (1 - h / 3.0);
                    Vec3 at = c.add(ab[0].scale(Math.cos(a) * rr)).add(ab[1].scale(Math.sin(a) * rr)).add(n.scale(h));
                    if (prev != null) fan(vc, m, prev, at, n, 0.025, 0.025, color, 0.6 * alpha * (1 - h / 2.4), 0.6 * alpha * (1 - (h + 0.15) / 2.4));
                    prev = at;
                }
            }
        }
        if ((mods & SpellProgram.PUPPET) != 0) {
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4 + Math.sin(time * 0.05 + k) * 0.2;
                Vec3 foot = c.add(ab[0].scale(Math.cos(a) * r * 0.6)).add(ab[1].scale(Math.sin(a) * r * 0.6));
                Vec3 top = foot.add(n.scale(4)).add(ab[0].scale(Math.sin(time * 0.07 + k) * 0.3));
                fan(vc, m, foot, top, ab[0], 0.015, 0.015, color, 0.55 * alpha, 0);
            }
        }
        if ((mods & SpellProgram.GATHER) != 0) {
            for (int k = 0; k < 4; k++) {
                Vec3 prev = null;
                for (int i = 0; i <= 20; i++) {
                    double t = i / 20.0;
                    double a = k * Math.PI / 2 + t * 4 - time * 0.12;
                    double rr = r * 2 * (1 - t);
                    Vec3 at = c.add(ab[0].scale(Math.cos(a) * rr)).add(ab[1].scale(Math.sin(a) * rr)).add(n.scale(0.15 + t * 0.4));
                    if (prev != null) fan(vc, m, prev, at, n, 0.04 * t, 0.04 * t, color, 0.5 * alpha * t, 0.5 * alpha * t);
                    prev = at;
                }
            }
        }
        if ((mods & SpellProgram.AIM) != 0) {
            Vec3 d = new Vec3(p.dx(), p.dy(), p.dz());
            Vec3[] db = basis(d);
            Vec3 at = c.add(d.scale(1.2));
            ring(vc, m, at, db, 0.35, 0.04, color, 0.7 * alpha, 4, time * 0.05);
            for (int k = 0; k < 4; k++) {
                Vec3 dir = db[0].scale(Math.cos(k * Math.PI / 2)).add(db[1].scale(Math.sin(k * Math.PI / 2)));
                fan(vc, m, at.add(dir.scale(0.2)), at.add(dir.scale(0.5)), d, 0.02, 0.02, color, 0.7 * alpha, 0.7 * alpha);
            }
        }
    }

    // ------------------------------------------------------------------ the Light lantern

    private static final double TAU = Math.PI * 2;
    /** How far off its glyph, along the glyph's normal, a lantern's light floats. */
    private static final double LANTERN_LIFT = 0.7;
    /** The lantern's anime palette: near-white core, pale gold halo, warm cream pen lines and rays. */
    private static final int LANTERN_CORE = 0xFFFFFBEA, LANTERN_HALO = 0xFFFFE9A8, LANTERN_INK = 0xFFFFF2C2, LANTERN_RAY = 0xFFFFF4D0;
    /** The three hand-inked arcs round the light: radius, and where each starts (radians) so they overlap unevenly. */
    private static final double[] INK_R = {0.33, 0.345, 0.355}, INK_FROM = {0, 2.2, 4.25};
    /** The hatch rays' small, fixed turns off an even eighth, so they look drawn by hand. */
    private static final double[] RAY_JIT = {0.05, -0.08, 0.03, 0.09, -0.04, 0.07, -0.06, 0.02};

    /** A lantern held in the hand is drawn smaller than one standing on a glyph. */
    private static double lanternScale(Payloads.SpellFx p) {
        return p.handheld() ? 0.7 : 1;
    }

    /**
     * A Light lantern, drawn like light in an ink illustration (both styles): a small soft orb facing the eye, bobbing
     * and breathing slowly, ringed by three thin hand-inked arcs that turn, a larger dashed glyph circle with tick
     * marks turning the other way, and eight fine hatch rays whose lengths breathe. All slow sines, nothing changes
     * per tick, and only a little more than a hundred quads.
     *
     * @param c     the glyph's centre, from the eye
     * @param left  the view's left axis
     * @param up    the view's up axis
     * @param sc    the size ({@link #lanternScale})
     * @param alpha the spell's life and fade
     */
    private static void lantern(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3 left, Vec3 up, double sc, double alpha,
                                double time, long seed) {
        if (alpha <= 0.01) return;
        double ph = Math.floorMod(seed, 97L) * 0.37;
        Vec3 at = c.add(n.scale((LANTERN_LIFT + 0.05 * Math.sin(time * TAU / 100 + ph)) * sc));
        double breath = Math.sin(time * TAU / 80 + ph);
        double swell = 1 + 0.04 * breath, glow = alpha * (0.95 + 0.05 * breath);
        Vec3[] face = {left, up};
        puff(vc, m, at, n, face, 0.65 * sc * swell, LANTERN_HALO, 0.15 * glow);
        puff(vc, m, at, n, face, 0.20 * sc * swell, LANTERN_CORE, 0.55 * glow);

        // pen lines thinner than a pixel would shimmer: they keep about a pixel's width and dim to match instead
        double px = pixel > 0 ? at.length() * pixel * 0.6 : 0;

        // three broken inked arcs of about 100 degrees, one turn in 17 seconds
        double turn = time * TAU / 340 + ph;
        double inkW = Math.max(0.006 * sc, px), inkA = 0.5 * alpha * Math.min(1, 0.006 * sc / inkW);
        for (int k = 0; k < 3; k++)
            arc(vc, m, at, left, up, INK_R[k] * sc * swell, turn + INK_FROM[k], Math.toRadians(100 + 8 * k), inkW, LANTERN_INK, inkA, 8);

        // the glyph circle: dashed, turning slowly the other way, with tick marks
        double back = -time * TAU / 800 - ph;
        double glyphR = 0.5 * sc;
        double dashW = Math.max(0.004 * sc, px), dashA = 0.25 * alpha * Math.min(1, 0.004 * sc / dashW);
        for (int k = 0; k < 12; k++) arc(vc, m, at, left, up, glyphR, back + k * TAU / 12, TAU / 12 * 0.62, dashW, LANTERN_INK, dashA, 2);
        for (int k = 0; k < 6; k++) {
            // in every other gap between dashes; every other one longer
            double a = back + (k * 2 + 0.81) * TAU / 12;
            Vec3 dir = left.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 side = left.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
            double reach = (k % 2 == 0 ? 0.045 : 0.025) * sc;
            fan(vc, m, at.add(dir.scale(glyphR - reach)), at.add(dir.scale(glyphR + reach)), side, dashW, dashW * 0.4,
                    LANTERN_INK, dashA * 1.2, dashA * 0.8);
        }

        // eight fine hatch rays, tapering out, each length breathing on its own slow sine
        double rayW = Math.max(0.004 * sc, px), rayA = 0.25 * alpha * Math.min(1, 0.004 * sc / rayW);
        for (int k = 0; k < 8; k++) {
            double a = k * TAU / 8 + TAU / 16 + RAY_JIT[k];
            Vec3 dir = left.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
            Vec3 side = left.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
            double reach = 0.55 + 0.15 * (0.5 + 0.5 * Math.sin(time * TAU / 120 + k * 1.7 + ph));
            fan(vc, m, at.add(dir.scale(0.40 * sc * swell)), at.add(dir.scale(reach * sc)), side, rayW, 0, LANTERN_RAY, rayA, rayA * 0.15);
        }
    }

    /**
     * A pen arc of radius {@code r} round {@code c} in the plane of {@code (a, b)}, from angle {@code from} through
     * {@code span}: {@code segs} soft-edged strokes, thin and faint at both ends as a pen lifts.
     */
    private static void arc(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 a, Vec3 b, double r, double from, double span, double w,
                            int color, double alpha, int segs) {
        Vec3 prev = null;
        double prevW = 0, prevA = 0;
        for (int i = 0; i <= segs; i++) {
            double u = (double) i / segs, t = from + span * u, press = Math.sin(Math.PI * u);
            Vec3 at = c.add(a.scale(Math.cos(t) * r)).add(b.scale(Math.sin(t) * r));
            double wi = w * (0.3 + 0.7 * press), ai = alpha * (0.35 + 0.65 * press);
            if (prev != null) {
                double tm = from + span * (u - 0.5 / segs);
                Vec3 side = a.scale(Math.cos(tm)).add(b.scale(Math.sin(tm)));
                fan(vc, m, prev, at, side, prevW, wi, color, prevA, ai);
            }
            prev = at;
            prevW = wi;
            prevA = ai;
        }
    }

    private static void waterJet(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, double fade, double time) {
        Vec3[] ab = basis(dir);
        int sections = Math.max(6, (int) Math.ceil(len / 0.6));
        for (int i = 0; i < sections; i++) {
            double t0 = (double) i / sections, t1 = (double) (i + 1) / sections;

            Vec3 a = from.add(dir.scale(len * t0)).add(0, -0.25 * t0 * t0 * len / 10, 0);
            Vec3 b = from.add(dir.scale(len * t1)).add(0, -0.25 * t1 * t1 * len / 10, 0);
            double band0 = 0.75 + 0.25 * Math.sin(t0 * len * 4 - time * 1.6), band1 = 0.75 + 0.25 * Math.sin(t1 * len * 4 - time * 1.6);
            double w0 = width * 0.32 * (0.8 + 0.4 * t0), w1 = width * 0.32 * (0.8 + 0.4 * t1);
            double f0 = fade * fadeOut(t0), f1 = fade * fadeOut(t1);
            for (int k = 0; k < 3; k++) {
                double ang = k * Math.PI / 3 + time * 0.05;
                Vec3 side = ab[0].scale(Math.cos(ang)).add(ab[1].scale(Math.sin(ang)));
                fan(vc, m, a, b, side, w0 * 0.45, w1 * 0.45, 0xFFE8F8FF, 0.55 * f0 * band0, 0.55 * f1 * band1);
                fan(vc, m, a, b, side, w0, w1, 0xFF3C9EE8, 0.35 * f0 * band0, 0.35 * f1 * band1);
            }
        }
    }

    private static double fadeOut(double t) {
        return t < 0.85 ? 1 : Math.max(0, 1 - (t - 0.85) / 0.15);
    }

    private static void rain(VertexConsumer vc, Matrix4f m, Vec3 base, Vec3 n, double reach, double radius, double fade, double seed, double time) {
        if (fade <= 0.01) return;
        double height = 4 + radius;
        Vec3 top = base.add(n.scale(height));
        Vec3[] ab = basis(n);

        Random rnd = new Random((long) seed * 31 + 7);
        int puffs = (int) Math.min(40, 8 + reach * reach * 0.8);
        for (int i = 0; i < puffs; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * reach * 0.9;
            double drift = Math.sin(time * 0.01 + i) * 0.3;
            Vec3 c = top.add(ab[0].scale(Math.cos(a) * d + drift)).add(ab[1].scale(Math.sin(a) * d)).add(n.scale(rnd.nextDouble() * 0.6));
            double pr = 0.9 + rnd.nextDouble() * 1.2;
            int shade = d < reach * 0.4 ? 0xFF6E747C : 0xFF9AA1A9;
            puff(vc, m, c, n, ab, pr, shade, 0.35 * fade);
        }

        int streaks = (int) Math.min(220, 30 + reach * reach * 6);
        for (int i = 0; i < streaks; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * reach;
            double speed = 0.45 + rnd.nextDouble() * 0.2;
            double fall = ((time * speed + rnd.nextDouble() * height) % height);
            Vec3 at = top.add(ab[0].scale(Math.cos(a) * d)).add(ab[1].scale(Math.sin(a) * d)).subtract(n.scale(fall));
            Vec3 tail = at.add(n.scale(0.55));
            Vec3 side = ab[0].scale(-Math.sin(a)).add(ab[1].scale(Math.cos(a)));
            fan(vc, m, at, tail, side, 0.025, 0.02, 0xFFB8D8F2, 0.55 * fade, 0.0);
        }
    }

    private static void liftCloud(VertexConsumer vc, Cloud c, double time) {
        double size = c.radius() * 1.5 * (1 + 0.05 * Math.sin(time * 0.2 + c.seed()));
        cloudQuad(vc, c.pose(), c.center(), c.up(), c.left(), size, size, c.color(), c.alpha(), false);
    }

    private static void cloudQuad(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 up, Vec3 left, double w, double h, int color, double alpha, boolean flip) {
        int r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255, a = (int) (Math.min(1, alpha) * 255);
        float u0 = flip ? 1 : 0, u1 = flip ? 0 : 1;
        Vec3 l = left.scale(w), u = up.scale(h);
        Vec3[] corners = {c.add(l).add(u), c.add(l).subtract(u), c.subtract(l).subtract(u), c.subtract(l).add(u)};
        float[][] uv = {{u0, 0}, {u0, 1}, {u1, 1}, {u1, 0}};
        for (int i = 0; i < 4; i++)
            vc.addVertex(m, (float) corners[i].x, (float) corners[i].y, (float) corners[i].z).setUv(uv[i][0], uv[i][1]).setColor(r, g, b, a);
    }

    private static ShaderInstance glassShader;
    private static RenderTarget sceneCopy;
    private static final ResourceLocation CLOUD_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/fx/lift_cloud.png");

    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "cloud_glass"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> glassShader = s);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void glassClouds(Minecraft mc, List<Cloud> clouds, double time) {
        var main = mc.getMainRenderTarget();
        if (sceneCopy == null) {
            sceneCopy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            sceneCopy.setClearColor(0, 0, 0, 0);
        }
        if (sceneCopy.width != main.width || sceneCopy.height != main.height) sceneCopy.resize(main.width, main.height, Minecraft.ON_OSX);
        int was = GlStateManager._getInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneCopy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, was);

        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Cloud c : clouds) liftCloud(b, c, time);
        var mesh = b.build();
        if (mesh == null) return;
        FxGlState.translucent();
        FxGlState.depthTested(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> glassShader);
        RenderSystem.setShaderTexture(0, CLOUD_TEXTURE);
        RenderSystem.setShaderTexture(1, sceneCopy.getColorTextureId());
        BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    private static int mixColor(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static void puff(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, double r, int color, double alpha) {
        int seg = 10;
        int a = (int) (Math.min(1, alpha) * 255);
        for (int i = 0; i < seg; i++) {
            double t0 = i * Math.PI * 2 / seg, t1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = c.add(ab[0].scale(Math.cos(t0) * r)).add(ab[1].scale(Math.sin(t0) * r));
            Vec3 p1 = c.add(ab[0].scale(Math.cos(t1) * r)).add(ab[1].scale(Math.sin(t1) * r));
            v(vc, m, c, color, a);
            v(vc, m, c, color, a);
            v(vc, m, p1, color, 0);
            v(vc, m, p0, color, 0);
        }
    }

    private static void bird(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 vel, int color, double alpha, double time, double age) {
        Vec3 f = vel.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : vel.normalize();
        Vec3 r = f.cross(new Vec3(0, 1, 0));
        r = r.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : r.normalize();
        Vec3 u = r.cross(f).normalize();
        double s = 0.55;
        double beat = age < 34 ? 0.55 : 0.28;
        double flap = Math.sin(time * (age < 34 ? 0.9 : 0.35)) * beat;
        Vec3 head = c.add(f.scale(0.45 * s)), tailRoot = c.subtract(f.scale(0.35 * s));

        fan(vc, m, tailRoot, head, r, 0.09 * s, 0.05 * s, 0xFFFFFFFF, alpha * 0.9, alpha * 0.9);
        fan(vc, m, tailRoot, head, u, 0.09 * s, 0.05 * s, 0xFFFFFFFF, alpha * 0.9, alpha * 0.9);
        fan(vc, m, tailRoot, head, r, 0.25 * s, 0.15 * s, color, alpha * 0.5, alpha * 0.5);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 out = r.scale(side * Math.cos(flap)).add(u.scale(Math.sin(flap)));
            Vec3 elbow = c.add(out.scale(0.6 * s)).add(f.scale(0.05 * s));
            Vec3 out2 = r.scale(side * Math.cos(flap * 1.6)).add(u.scale(Math.sin(flap * 1.6)));
            Vec3 tip = elbow.add(out2.scale(0.75 * s)).subtract(f.scale(0.45 * s));
            Vec3 front = c.add(f.scale(0.15 * s)), back = c.subtract(f.scale(0.2 * s));
            Vec3 elbowBack = elbow.subtract(f.scale(0.35 * s));

            quad(vc, m, front, elbow, elbowBack, back, color, alpha * 0.85, alpha * 0.35);
            quad(vc, m, elbow, tip, tip, elbowBack, color, alpha * 0.6, 0);

            fan(vc, m, front, elbow, f, 0.035 * s, 0.03 * s, 0xFFFFFFFF, alpha * 0.8, alpha * 0.6);
            fan(vc, m, elbow, tip, f, 0.03 * s, 0.0, 0xFFFFFFFF, alpha * 0.6, 0);

            Vec3 tail = tailRoot.subtract(f.scale(0.4 * s)).add(r.scale(side * 0.16 * s)).add(u.scale(-flap * 0.1 * s));
            quad(vc, m, tailRoot.add(r.scale(side * 0.03 * s)), tailRoot, tail, tail, color, alpha * 0.7, 0);
        }

        Vec3[] ab = {r, u};
        ring(vc, m, c, ab, 0.28 * s, 0.5 * s, color, alpha * 0.18, 1, 0);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int color, double a0, double a1) {
        int x = (int) (Math.min(1, a0) * 255), y = (int) (Math.min(1, Math.max(0, a1)) * 255);
        v(vc, m, p0, color, x);
        v(vc, m, p1, color, x);
        v(vc, m, p2, color, y);
        v(vc, m, p3, color, y);
    }

    private static Vec3[] basis(Vec3 n) {
        Vec3 up = Math.abs(n.y) < 0.99 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 a = n.cross(up).normalize();
        Vec3 b = n.cross(a).normalize();
        return new Vec3[]{a, b};
    }

    private static void ring(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3[] ab, double r, double thick, int color,
                             double alpha, int dashes, double rotate) {
        if (alpha <= 0.01) return;
        double r0 = Math.max(0, r - thick / 2), r1 = r + thick / 2;
        int seg = sides(c, r1, dashes);
        int a = (int) (Math.min(1, alpha) * 255);
        // the same sums as with vectors, without making any; each corner's angle is worked out once for both sides
        double cx = c.x, cy = c.y, cz = c.z;
        double ax = ab[0].x, ay = ab[0].y, az = ab[0].z, bx = ab[1].x, by = ab[1].y, bz = ab[1].z;
        int next = -1;
        double nc = 0, ns = 0;
        for (int i = 0; i < seg; i++) {
            if (dashes > 1 && (i * dashes * 2 / seg) % 2 == 1) continue;
            double c0, s0;
            if (next == i) {
                c0 = nc;
                s0 = ns;
            } else {
                double t0 = rotate + i * Math.PI * 2 / seg;
                c0 = Math.cos(t0);
                s0 = Math.sin(t0);
            }
            double t1 = rotate + (i + 1) * Math.PI * 2 / seg;
            double c1 = Math.cos(t1), s1 = Math.sin(t1);
            next = i + 1;
            nc = c1;
            ns = s1;
            double d0x = ax * c0 + bx * s0, d0y = ay * c0 + by * s0, d0z = az * c0 + bz * s0;
            double d1x = ax * c1 + bx * s1, d1y = ay * c1 + by * s1, d1z = az * c1 + bz * s1;
            v(vc, m, cx + d0x * r0, cy + d0y * r0, cz + d0z * r0, color, a);
            v(vc, m, cx + d0x * r1, cy + d0y * r1, cz + d0z * r1, color, a);
            v(vc, m, cx + d1x * r1, cy + d1y * r1, cz + d1z * r1, color, a);
            v(vc, m, cx + d1x * r0, cy + d1y * r0, cz + d1z * r0, color, a);
        }
    }

    /**
     * How many sides a ring of outer radius {@code r} at {@code c} (from the eye) is drawn with: 64, or 32 or 16 when it
     * is so small on screen that the straight sides lie within a quarter of a pixel of the true circle. Dashed rings
     * keep 64 unless their dashes fall on the same sides (four dashes do).
     */
    private static int sides(Vec3 c, double r, int dashes) {
        if (pixel <= 0 || (dashes > 1 && dashes != 4)) return 64;
        double px = c.length() * pixel;
        if (px <= 0) return 64;
        double onScreen = r / px;
        // the gap between a side and the circle is r(1 - cos(pi / sides)): 0.0048 r for 32 sides, 0.0192 r for 16
        if (onScreen * 0.0192 <= 0.25) return 16;
        if (onScreen * 0.0048 <= 0.25) return 32;
        return 64;
    }

    // ---- each element's own look for the forms that were drawn as the same three rings ----

    private static Vec3 on(Vec3 c, Vec3[] ab, double t, double r) {
        return c.add(ab[0].scale(Math.cos(t) * r)).add(ab[1].scale(Math.sin(t) * r));
    }

    /** A steady pseudo-random number in [0, 1) for {@code x}. */
    private static double hash(double x) {
        double s = Math.sin(x * 12.9898 + 78.233) * 43758.5453;
        return s - Math.floor(s);
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }

    /** The way to the eye from {@code p} (drawn relative to the camera), for strokes that face it. */
    private static Vec3 view(Vec3 p, Vec3 fallback) {
        return p.lengthSqr() < 1e-6 ? fallback : p.normalize();
    }

    /** A little flame standing on {@code base}: a red tongue with a yellow heart, swaying. */
    private static void tongue(VertexConsumer vc, Matrix4f m, Vec3 base, Vec3 up, Vec3 lean, double h, double w, double alpha, double sway) {
        if (h < 0.02 || alpha <= 0.01) return;
        Vec3 mid = base.add(up.scale(h * 0.5)).add(lean.scale(sway * h * 0.25));
        Vec3 top = base.add(up.scale(h)).add(lean.scale(sway * h * 0.6));
        Vec3 face = view(mid, up);
        stroke(vc, m, base, mid, face, w, 0xE8401A, alpha * 0.8);
        stroke(vc, m, mid, top, face, w * 0.6, 0xFF8A24, alpha * 0.7);
        stroke(vc, m, base, mid.add(up.scale(h * 0.1)), face, w * 0.4, 0xFFD25A, alpha);
    }

    /**
     * A Spill's own look, by element, in place of the three widening rings: a ring of flame tongues running out (Fire,
     * and Molten Ground with molten ones), wind sickles flung out turning (Wind; orange for Scorching Gale), a heaving
     * ring of earth (Earth; sand for a Sandstorm), sun rays turning (Sunlit Spill), shards breaking up out of the
     * ground (Crystal Shard), slow breathing mist (Stifling Air). False where the plain rings stay (Water).
     */
    private static boolean spillLook(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, int el, int mods, double radius,
                                     double reach, int color, double alpha, double age, double time, double id) {
        if (el < 0 || el >= Sigil.values().length) return false;
        boolean magma = (mods & GlyphService.FX_MAGMA) != 0, scorch = (mods & GlyphService.FX_SCORCH) != 0;
        boolean sand = (mods & SpellProgram.SANDSTORM) != 0;
        Sigil s = Sigil.values()[el];
        double start = Math.min(radius * 0.6, reach * 0.5);
        switch (s) {
            case FIRE -> {
                for (int k = 0; k < 2; k++) {
                    double ph = frac((age + k * 15) / 30.0), a = Math.sin(Math.PI * ph);
                    double rr = start + (reach - start) * ph;
                    ring(vc, m, c, ab, rr, 0.06, 0xFF8A24, 0.45 * a * alpha, 1, 0);
                    int count = (int) Math.max(10, rr * 5);
                    for (int i = 0; i < count; i++) {
                        double t = (i + 0.5 * k) * Math.PI * 2 / count;
                        Vec3 base = on(c, ab, t, rr);
                        double flick = 0.55 + 0.45 * Math.sin(time * 0.7 + i * 1.7 + k);
                        double h = (0.3 + 0.35 * hash(i * 3.1 + k * 17 + id)) * flick * (1.15 - 0.6 * ph);
                        tongue(vc, m, base, n, on(Vec3.ZERO, ab, t, 1), h, 0.13, 0.85 * a * alpha, Math.sin(time * 0.3 + i));
                    }
                }
                return true;
            }
            case EARTH -> {
                if (magma) {
                    // Molten Ground: the ground glows in cracked rings, slow, with low flames licking up from them
                    for (int k = 0; k < 3; k++) {
                        double rr = reach * (0.3 + 0.33 * k);
                        double glow = 0.55 + 0.45 * Math.sin(time * 0.09 + k * 2.1);
                        ring(vc, m, c, ab, rr, 0.16, 0xFF5A1A, 0.5 * glow * alpha, 7 + k * 2, k * 0.7 + time * 0.004 * (k % 2 == 0 ? 1 : -1));
                        ring(vc, m, c, ab, rr, 0.05, 0xFFD25A, 0.55 * glow * alpha, 7 + k * 2, k * 0.7 + time * 0.004 * (k % 2 == 0 ? 1 : -1));
                        int count = 5 + k * 3;
                        for (int i = 0; i < count; i++) {
                            double t = i * Math.PI * 2 / count + k;
                            double life = frac(time * 0.03 + hash(i * 5.3 + k));
                            tongue(vc, m, on(c, ab, t, rr), n, on(Vec3.ZERO, ab, t, 1), 0.45 * Math.sin(Math.PI * life), 0.12,
                                    0.8 * alpha, Math.sin(time * 0.2 + i));
                        }
                    }
                    return true;
                }
                // Earthen Wall (and a Sandstorm): the ground heaves up in a ring of clods running out
                int col = sand ? 0xF0DCA0 : 0xC8A878;
                for (int k = 0; k < 2; k++) {
                    double ph = frac((age + k * 15) / 30.0), a = Math.sin(Math.PI * ph);
                    double rr = start + (reach - start) * ph;
                    Vec3 lifted = c.add(n.scale(0.25 * a));
                    ring(vc, m, lifted, ab, rr, (sand ? 0.08 : 0.2) * (1.2 - ph), col, 0.55 * a * alpha, sand ? 18 : 9, k * 0.35 + (sand ? time * 0.03 : 0));
                    int count = (int) Math.max(6, rr * 3);
                    for (int i = 0; i < count; i++) {
                        double t = (i + 0.5 * k) * Math.PI * 2 / count + (sand ? time * 0.03 : 0);
                        double hop = Math.sin(Math.PI * Math.min(1, ph * 1.6 + hash(i + k * 9 + id) * 0.3));
                        Vec3 at = on(c, ab, t, rr).add(n.scale(0.15 + 0.35 * hop));
                        octahedron(vc, m, at, n, ab, sand ? 0.04 : 0.09, sand ? 0.08 : 0.16, time * 0.05 + i, col, 0.75 * a * alpha);
                    }
                }
                return true;
            }
            case WIND, WIND_UNDERFOOT -> {
                for (int k = 0; k < 2; k++) {
                    double ph = frac((age + k * 15) / 30.0), a = Math.sin(Math.PI * ph);
                    double rr = start + (reach - start) * ph;
                    for (int j = 0; j < 3; j++) {
                        double from = j * Math.PI * 2 / 3 + k + ph * 2.4;
                        int col = scorch ? (j == 0 ? 0xFFD25A : 0xFF8A24) : 0xEAF7FF;
                        arc(vc, m, c.add(n.scale(0.1 + 0.2 * a)), ab[0], ab[1], rr, from, 1.2, 0.12 * (1.2 - ph), col, 0.8 * a * alpha, 12);
                    }
                }
                return true;
            }
            case LIGHT -> {
                // Sunlit Spill: rays turning slowly round the glyph, lengthening and shortening, and its flash
                int rays = 14;
                double inner = Math.min(radius * 0.4, reach * 0.3);
                for (int i = 0; i < rays; i++) {
                    double t = time * 0.008 + i * Math.PI * 2 / rays;
                    double len = 0.5 + 0.5 * Math.sin(time * 0.1 + i * 1.3);
                    Vec3 a0 = on(c, ab, t, inner), b0 = on(c, ab, t, inner + (reach - inner) * (0.45 + 0.55 * len));
                    stroke(vc, m, a0, b0, n, i % 2 == 0 ? 0.09 : 0.05, 0xFFF3C0, 0.55 * alpha);
                    stroke(vc, m, a0, b0, n, 0.3, 0xFFE27A, 0.12 * alpha);
                }
                double cyc = frac((age - 10) / 60.0) * 60;
                if (age >= 10 && cyc < 14) {
                    double f = cyc / 14;
                    ring(vc, m, c, ab, inner + (reach - inner) * f, 0.25 * (1 - f) + 0.04, 0xFFFFFF, (1 - f) * 0.9 * alpha, 1, 0);
                }
                return true;
            }
            case CRYSTAL -> {
                // Crystal Shard: shards break up out of the ground all through the ring on casting and every three seconds
                double cyc = frac((age - 10) / 60.0) * 60;
                double rise = age < 10 ? 0 : cyc < 5 ? cyc / 5 : cyc < 30 ? 1 : Math.max(0, 1 - (cyc - 30) / 12);
                ring(vc, m, c, ab, reach, 0.04, color, 0.3 * alpha, 12, time * 0.01);
                int count = (int) Math.max(8, reach * 3);
                for (int i = 0; i < count; i++) {
                    double t = (i + hash(i * 1.7 + id)) * Math.PI * 2 / count;
                    double r = reach * (0.25 + 0.7 * hash(i * 4.3 + id));
                    double h = (0.35 + 0.4 * hash(i * 2.9)) * rise;
                    double tilt = (hash(i * 6.1) - 0.5) * 0.5;
                    Vec3 up = n.add(on(Vec3.ZERO, ab, t, tilt)).normalize();
                    octahedron(vc, m, on(c, ab, t, r).add(up.scale(h * 0.4)), up, basis(up), 0.05 + 0.07 * rise, 0.1 + h, i, color,
                            (0.25 + 0.75 * rise) * alpha);
                }
                return true;
            }
            case AERIFORMS -> {
                // Stifling Air: slow mist breathing in and out, the air drawn thin
                double breath = 0.5 + 0.5 * Math.sin(time * 0.07);
                for (int k = 0; k < 3; k++) {
                    double rr = reach * (0.35 + 0.3 * k) * (0.9 + 0.1 * breath);
                    ring(vc, m, c.add(n.scale(0.15 + 0.2 * k * breath)), ab, rr, 0.07, 0xCFE3EA, (0.12 + 0.12 * breath) * alpha, 5 + k, time * 0.006 * (k % 2 == 0 ? 1 : -1));
                }
                for (int j = 0; j < 4; j++)
                    arc(vc, m, c.add(n.scale(0.3 + 0.3 * breath)), ab[0], ab[1], reach * (0.5 + 0.3 * breath), time * 0.01 + j * Math.PI / 2,
                            1.0, 0.1, 0xE6F2F6, 0.35 * alpha, 10);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** A spiral of {@code arms} running in to the middle (or out of it, reversed), its strokes flowing as they go. */
    private static void spiral(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, double reach, int arms, double turns,
                               double speed, int color, int color2, double w, double alpha, double time, boolean out) {
        int steps = 32;
        double flow = out ? -time * 0.05 : time * 0.05;
        for (int k = 0; k < arms; k++) {
            Vec3 prev = null;
            for (int i = 0; i <= steps; i++) {
                double u = (double) i / steps;
                double r = reach * (1 - u) + 0.15;
                double t = k * Math.PI * 2 / arms + u * turns * Math.PI * 2 + time * speed;
                Vec3 at = on(c, ab, t, r);
                if (prev != null && frac(u * 4 + flow) < 0.6) {
                    double a = alpha * Math.sqrt(Math.sin(Math.PI * Math.min(1, u * 1.15)));
                    stroke(vc, m, prev, at, n, w * (0.35 + 0.65 * (1 - u)), (i + k) % 3 == 0 ? color2 : color, a);
                }
                prev = at;
            }
        }
    }

    /**
     * A Pull's own look: spiral arms running in, by element (a pale whirl of wind, a whirlpool of water, a firestorm,
     * light or crystal), and for Mire slow rings of mud closing in with bubbles; reversed, they run out.
     */
    private static void pullLook(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, int el, int mods, double reach,
                                 int color, double alpha, double time, double id) {
        boolean out = (mods & GlyphService.FX_INVERTED) != 0;
        Sigil s = el >= 0 && el < Sigil.values().length ? Sigil.values()[el] : null;
        if (s == Sigil.EARTH) {
            for (int k = 0; k < 3; k++) {
                double ph = frac(time * 0.012 + k / 3.0);
                double rr = reach * (out ? ph : 1 - ph) + 0.2;
                ring(vc, m, c, ab, rr, 0.22, 0xB08A5A, 0.4 * Math.sin(Math.PI * ph) * alpha, 1, 0);
                ring(vc, m, c, ab, rr, 0.05, 0xE0C090, 0.4 * Math.sin(Math.PI * ph) * alpha, 1, 0);
            }
            for (int i = 0; i < 6; i++) {
                double life = frac(time * 0.025 + hash(i * 3.3 + id));
                double seed = Math.floor(time * 0.025 + hash(i * 3.3 + id));
                Vec3 at = on(c, ab, hash(seed * 7 + i) * Math.PI * 2, reach * Math.sqrt(hash(seed * 11 + i)) * 0.9);
                ring(vc, m, at.add(n.scale(0.02)), ab, 0.06 + 0.2 * life, 0.04, 0xE0C090, 0.6 * (1 - life) * alpha, 1, 0);
            }
            return;
        }
        double sp = out ? -1 : 1;
        if (s == Sigil.WATER) spiral(vc, m, c, n, ab, reach, 4, 1.2, 0.09 * sp, 0x3F76E4, 0xCFEAFF, 0.16, 0.75 * alpha, time, out);
        else if (s == Sigil.FIRE) spiral(vc, m, c, n, ab, reach, 3, 1.0, 0.08 * sp, 0xFF8A24, 0xFFD25A, 0.15, 0.8 * alpha, time, out);
        else if (s == Sigil.WIND || s == Sigil.WIND_UNDERFOOT) spiral(vc, m, c, n, ab, reach, 3, 0.8, 0.06 * sp, 0xEAF7FF, 0xFFFFFF, 0.1, 0.65 * alpha, time, out);
        else spiral(vc, m, c, n, ab, reach, 3, 0.9, 0.05 * sp, color, 0xFFFFFF, 0.1, 0.6 * alpha, time, out);
    }

    /**
     * A Rain's own look (Water keeps its veil): a faint cloud of rings overhead, and what it rains falling in lines,
     * landing with a small ring: embers, slow and short (Ember Rain); long thin gold lines (Rain of Light); falling
     * crystals; grit.
     */
    private static void rainLook(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, int el, double radius, double reach,
                                 int color, double alpha, double time, double id) {
        Sigil s = el >= 0 && el < Sigil.values().length ? Sigil.values()[el] : Sigil.EARTH;
        double h = 4 + radius;
        Vec3 top = c.add(n.scale(h));
        for (int k = 0; k < 3; k++)
            ring(vc, m, top.add(n.scale(0.15 * k)), ab, reach * (0.45 + 0.27 * k), 0.4, color, 0.07 * alpha, 1, 0);
        double speed, len, th;
        int col, col2;
        switch (s) {
            case FIRE -> { speed = 0.22; len = 0.3; th = 0.08; col = 0xFF8A24; col2 = 0xFFD25A; }
            case LIGHT -> { speed = 0.5; len = 1.1; th = 0.035; col = 0xFFF6D8; col2 = 0xFFFFFF; }
            case CRYSTAL -> { speed = 0.45; len = 0; th = 0; col = color; col2 = 0xF0FFFF; }
            default -> { speed = 0.4; len = 0.22; th = 0.07; col = 0xC8BCA8; col2 = 0xE0D8C8; }
        }
        int count = (int) Math.min(48, 10 + reach * reach * 1.2);
        for (int i = 0; i < count; i++) {
            double fall = time * speed / h + hash(i * 1.31 + id);
            double round = Math.floor(fall), ph = fall - round;
            double t = hash(i * 7.7 + round * 3.1 + id) * Math.PI * 2, r = Math.sqrt(hash(i * 3.9 + round * 5.3 + id)) * reach;
            Vec3 ground = on(c, ab, t, r);
            if (ph > 0.94) {
                double f = (ph - 0.94) / 0.06;
                ring(vc, m, ground.add(n.scale(0.02)), ab, 0.05 + 0.25 * f, 0.04, col2, 0.7 * (1 - f) * alpha, 1, 0);
                continue;
            }
            Vec3 at = ground.add(n.scale(h * (1 - ph / 0.94)));
            if (s == Sigil.CRYSTAL) {
                octahedron(vc, m, at, n, ab, 0.05, 0.16, time * 0.2 + i, col, 0.85 * alpha);
                continue;
            }
            stroke(vc, m, at, at.add(n.scale(len)), view(at, ab[0]), th, i % 3 == 0 ? col2 : col, 0.8 * alpha);
        }
    }

    /** Wind lifting: three strands winding up round the column, rising as they go. */
    private static void liftWind(VertexConsumer vc, Matrix4f m, Vec3 base, Vec3 n, double r, double h, double alpha, double time) {
        Vec3[] ab = basis(n);
        int steps = Math.max(16, (int) (h * 6));
        for (int k = 0; k < 3; k++) {
            Vec3 prev = null;
            for (int i = 0; i <= steps; i++) {
                double u = (double) i / steps, d = u * h;
                double t = k * Math.PI * 2 / 3 + d * 1.5 - time * 0.16;
                double rr = r * (0.75 + 0.2 * Math.sin(d * 1.3 + time * 0.07 + k));
                Vec3 at = on(base.add(n.scale(d)), ab, t, rr);
                if (prev != null && frac(u * 3 - time * 0.03 + k * 0.33) < 0.55)
                    stroke(vc, m, prev, at, view(at, n), 0.07 * (1 - 0.5 * u), 0xEAF7FF, 0.55 * alpha * (1 - u * u));
                prev = at;
            }
        }
        ring(vc, m, base.add(n.scale(0.05)), ab, r, 0.06, 0xEAF7FF, 0.35 * alpha, 3, time * 0.05);
    }

    /** Water lifting: rings of water rising through the column and thinning out. */
    /** Whether this spell is a Rising Platform of Water drawn as a standing column (not on a moving ship, not worn). */
    private static boolean waterPillar(Minecraft mc, Payloads.SpellFx p) {
        if ((p.mods() & GlyphService.WORN_FX) != 0 || (p.mods() & GlyphService.PYRE_FX) != 0) return false;
        if (FORMS[Math.floorMod(p.form() & 15, FORMS.length)] != Form.LIFT || ((p.form() & 0xFF) >> 4) - 1 != Sigil.WATER.ordinal()) return false;
        if (p.handheld()) return p.caster() != null && mc.level != null && mc.level.getPlayerByUUID(p.caster()) != null;
        return p.ny() > 0.5f && (p.mods() & GlyphService.FX_INVERTED) == 0 && Ships.toWorld(mc.level, BlockPos.containing(p.ox(), p.oy() - 0.2, p.oz()), 1) == null;
    }

    private static void liftWater(VertexConsumer vc, Matrix4f m, Vec3 base, Vec3 n, double r, double h, double alpha, double time) {
        Vec3[] ab = basis(n);
        for (int k = 0; k < 5; k++) {
            double ph = frac(time * 0.02 + k / 5.0);
            double rr = r * (0.9 - 0.3 * ph);
            ring(vc, m, base.add(n.scale(ph * h)), ab, rr, 0.08 * (1 - ph) + 0.02, k % 2 == 0 ? 0x6FA8F0 : 0xCFEAFF,
                    0.6 * Math.sin(Math.PI * ph) * alpha, 1, 0);
        }
    }

    /**
     * The ring a glyph throws out as it comes alive, with its element's touch: flame tongues round it, a second ripple,
     * clods of earth, wind sickles, rays, flung shards, a soft breath.
     */
    private static void introLook(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 n, Vec3[] ab, int el, double radius, double f,
                                  int color, double time) {
        if (el < 0 || el >= Sigil.values().length) return;
        double rr = radius * (0.85 + 0.75 * f), a = 1 - f;
        switch (Sigil.values()[el]) {
            case FIRE -> {
                int count = (int) Math.max(10, rr * 6);
                for (int i = 0; i < count; i++) {
                    double t = i * Math.PI * 2 / count;
                    tongue(vc, m, on(c, ab, t, rr), n, on(Vec3.ZERO, ab, t, 1), (0.25 + 0.3 * hash(i)) * Math.sin(Math.PI * Math.min(1, f * 1.3)) * 1.4,
                            0.12, a, Math.sin(time * 0.4 + i));
                }
            }
            case WATER -> {
                for (int k = 1; k <= 2; k++) {
                    double g = Math.max(0, Math.min(1, f * 1.3 - 0.2 * k));
                    if (g > 0) ring(vc, m, c, ab, radius * (0.7 + 1.0 * g), 0.05, 0xCFEAFF, (1 - g) * 0.8, 1, 0);
                }
            }
            case EARTH -> {
                int count = (int) Math.max(8, rr * 4);
                double hop = Math.sin(Math.PI * f);
                for (int i = 0; i < count; i++) {
                    double t = i * Math.PI * 2 / count + hash(i) * 0.3;
                    octahedron(vc, m, on(c, ab, t, rr).add(n.scale(0.1 + 0.4 * hop * (0.6 + 0.4 * hash(i * 3)))), n, ab, 0.08, 0.15,
                            f * 4 + i, 0xC8A878, a);
                }
            }
            case WIND, WIND_UNDERFOOT -> {
                for (int j = 0; j < 3; j++)
                    arc(vc, m, c.add(n.scale(0.1)), ab[0], ab[1], radius * (0.6 + 1.1 * f), f * 4 + j * Math.PI * 2 / 3, 1.3, 0.12 * a + 0.03,
                            0xEAF7FF, a, 12);
            }
            case LIGHT -> {
                for (int i = 0; i < 10; i++) {
                    double t = i * Math.PI * 2 / 10;
                    stroke(vc, m, on(c, ab, t, radius * (0.8 + 0.5 * f)), on(c, ab, t, radius * (1.0 + 1.0 * f)), n, 0.07, 0xFFF6D8, a);
                }
            }
            case CRYSTAL -> {
                for (int i = 0; i < 7; i++) {
                    double t = i * Math.PI * 2 / 7 + 0.4;
                    Vec3 at = on(c, ab, t, radius * (0.8 + 1.0 * f)).add(n.scale(0.5 * Math.sin(Math.PI * f)));
                    octahedron(vc, m, at, n, ab, 0.06, 0.18, f * 6 + i, color, a);
                }
            }
            case AERIFORMS -> ring(vc, m, c.add(n.scale(0.1 * f)), ab, rr, 0.08, 0xCFE3EA, 0.4 * a, 1, 0);
            default -> {}
        }
    }

    /** An Earth beam: stones tumbling along it in a stream of dust. */
    private static void earthBeam(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, double alpha, double time) {
        Vec3[] ab = basis(dir);
        int sections = Math.max(4, (int) Math.ceil(len / 1.5));
        for (int i = 0; i < sections; i++) {
            double t0 = (double) i / sections, t1 = (double) (i + 1) / sections;
            Vec3 a = from.add(dir.scale(len * t0)), b = from.add(dir.scale(len * t1));
            Vec3 face = view(dir.cross(a.add(b).scale(0.5)), ab[0]);
            glowFan(vc, m, a, b, face, width * 0.5, width * 0.5, 0xC8A878, alpha * 0.25 * fade(t0), alpha * 0.25 * fade(t1));
        }
        int count = (int) Math.max(6, len * 2.2);
        for (int i = 0; i < count; i++) {
            double u = frac((double) i / count + time * 0.025);
            double turn = hash(i * 2.3) * Math.PI * 2, off = width * 0.4 * hash(i * 5.1);
            Vec3 at = from.add(dir.scale(u * len)).add(ab[0].scale(Math.cos(turn) * off)).add(ab[1].scale(Math.sin(turn) * off));
            double size = width * (0.15 + 0.12 * hash(i * 9.7)) * (1 - 0.4 * u);
            octahedron(vc, m, at, dir, ab, size, size * 1.6, time * 0.15 + i, 0xD8C0A0, alpha * fade(u));
        }
    }

    /** A Wind beam: thin pale strands winding fast round it in dashes, and rings slipping along. */
    private static void windBeam(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, double alpha, double time) {
        Vec3[] ab = basis(dir);
        int steps = Math.max(16, (int) Math.ceil(len / 0.2));
        for (int k = 0; k < 3; k++) {
            Vec3 prev = null;
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps, d = len * t;
                double turn = d * 1.8 - time * 0.3 + k * Math.PI * 2 / 3;
                double r = width * (0.5 + 0.15 * Math.sin(d * 0.9 + k)) * (1 - 0.3 * t);
                Vec3 at = from.add(dir.scale(d)).add(ab[0].scale(Math.cos(turn) * r)).add(ab[1].scale(Math.sin(turn) * r));
                if (prev != null && frac(t * len * 0.6 - time * 0.08 + k * 0.3) < 0.6)
                    stroke(vc, m, prev, at, view(at, dir), width * 0.08 * (1 - 0.5 * t), 0xEAF7FF, alpha * 0.8 * fade(t));
                prev = at;
            }
        }
        for (int k = 0; k < 4; k++) {
            double at = (time * 0.8 + k * len / 4) % len;
            ring(vc, m, from.add(dir.scale(at)), ab, width * 0.6 * taper(at / len), width * 0.06, 0xEAF7FF, alpha * 0.45 * fade(at / len), 1, 0);
        }
    }

    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, int color, double alpha, double time) {
        Vec3[] ab = basis(dir);
        int sections = Math.max(4, (int) Math.ceil(len / 1.5));
        for (int i = 0; i < sections; i++) {
            double t0 = (double) i / sections, t1 = (double) (i + 1) / sections;
            double f0 = fade(t0), f1 = fade(t1);
            Vec3 a = from.add(dir.scale(len * t0)), b = from.add(dir.scale(len * t1));
            for (int k = 0; k < 3; k++) {
                double t = k * Math.PI / 3;
                Vec3 side = ab[0].scale(Math.cos(t)).add(ab[1].scale(Math.sin(t)));
                glowFan(vc, m, a, b, side, width * 0.22 * taper(t0), width * 0.22 * taper(t1), 0xFFFFFFFF, alpha * 0.9 * f0, alpha * 0.9 * f1);
                glowFan(vc, m, a, b, side, width * 1.1 * taper(t0), width * 1.1 * taper(t1), color, alpha * 0.45 * f0, alpha * 0.45 * f1);
            }
        }
        for (int k = 0; k < 4; k++) {
            double at = ((time * 0.6 + k * len / 4) % len);
            double f = fade(at / len);
            ring(vc, m, from.add(dir.scale(at)), ab, width * 0.55 * taper(at / len), width * 0.12, color, alpha * 0.5 * f, 1, 0);
        }

        double pulse = 0.6 + 0.4 * Math.sin(time * 0.9);
        Vec3 tip = from.add(dir.scale(len * 0.97));
        for (int k = 0; k < 3; k++) {
            double t = k * Math.PI / 3;
            Vec3 side = ab[0].scale(Math.cos(t)).add(ab[1].scale(Math.sin(t)));
            fan(vc, m, tip.subtract(dir.scale(width * 0.6)), tip.add(dir.scale(width * 0.6)), side, width * 0.5, width * 0.5, color, alpha * 0.35 * pulse, 0);
        }
    }

    /**
     * A Fire beam: no straight strip but three tongues of flame twisting round each other as they run out, red outside,
     * yellow at the heart, licking wider and narrower as they go, over a thin white-hot core.
     */
    private static void fireBeam(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, double alpha, double time) {
        Vec3[] ab = basis(dir);
        int steps = Math.max(10, (int) Math.ceil(len / 0.35));
        int[] colors = {0xE8401A, 0xFF8A24, 0xFFD25A};
        for (int k = 0; k < 3; k++) {
            Vec3 prev = null;
            double prevW = 0, prevF = 0;
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps, d = len * t;
                double turn = time * 0.35 - d * 1.7 + k * Math.PI * 2 / 3;
                double lick = 1 + 0.35 * Math.sin(time * 0.9 + d * 2.3 + k * 1.7);
                double r = width * (0.28 + 0.12 * Math.sin(d * 1.1 + time * 0.4)) * taper(t);
                Vec3 side = ab[0].scale(Math.cos(turn)).add(ab[1].scale(Math.sin(turn)));
                Vec3 at = from.add(dir.scale(d)).add(side.scale(r));
                double w = width * (k == 2 ? 0.32 : 0.5) * lick * taper(t), f = fade(t);
                if (prev != null) {
                    Vec3 across = dir.cross(side).normalize();
                    glowFan(vc, m, prev, at, across, prevW, w, colors[k], alpha * 0.75 * prevF, alpha * 0.75 * f);
                    glowFan(vc, m, prev, at, side, prevW * 0.7, w * 0.7, colors[k], alpha * 0.5 * prevF, alpha * 0.5 * f);
                }
                prev = at;
                prevW = w;
                prevF = f;
            }
        }
        for (int i = 0; i < Math.max(4, (int) Math.ceil(len / 1.5)); i++) {
            int n = Math.max(4, (int) Math.ceil(len / 1.5));
            double t0 = (double) i / n, t1 = (double) (i + 1) / n;
            Vec3 a = from.add(dir.scale(len * t0)), b = from.add(dir.scale(len * t1));
            for (int k = 0; k < 2; k++) {
                Vec3 side = k == 0 ? ab[0] : ab[1];
                glowFan(vc, m, a, b, side, width * 0.12 * taper(t0), width * 0.12 * taper(t1), 0xFFF4D0, alpha * 0.9 * fade(t0), alpha * 0.9 * fade(t1));
            }
        }
    }

    /** A straight stroke of light from {@code a} to {@code b}, {@code th} wide, lying in the plane whose normal is {@code n}. */
    private static void stroke(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 n, double th, int color, double alpha) {
        Vec3 along = b.subtract(a);
        if (along.lengthSqr() < 1e-8) return;
        Vec3 side = along.cross(n).normalize();
        int al = (int) (Math.max(0, Math.min(1, alpha)) * 255);
        Vec3 o = side.scale(th * 0.5);
        v(vc, m, a.subtract(o), color, al);
        v(vc, m, b.subtract(o), color, al);
        v(vc, m, b.add(o), color, al);
        v(vc, m, a.add(o), color, al);
    }

    /**
     * A Light beam drawn as the glyphs are: three white strokes winding up round a thin core like ink from a pen,
     * swelling and thinning along their length as a brush stroke does, the winding turning slowly.
     */
    private static void lightInk(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, double alpha, double time) {
        Vec3[] ab = basis(dir);
        int steps = Math.max(16, (int) Math.ceil(len / 0.2));
        for (int i = 0; i < steps; i++) {
            double t0 = (double) i / steps, t1 = (double) (i + 1) / steps;
            Vec3 a = from.add(dir.scale(len * t0)), b = from.add(dir.scale(len * t1));
            Vec3 face = dir.cross(a.add(b).scale(0.5));
            face = face.lengthSqr() < 1e-6 ? ab[0] : face.normalize();
            glowFan(vc, m, a, b, face, 0.05, 0.05, 0xFFFFFF, alpha * 0.9 * fade(t0), alpha * 0.9 * fade(t1));
        }
        for (int k = 0; k < 3; k++) {
            Vec3 prev = null;
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps, d = len * t;
                double turn = d * 1.3 - time * 0.08 + k * Math.PI * 2 / 3;
                double r = width * (0.45 + 0.1 * Math.sin(d * 0.7 + k)) * (1 - 0.4 * t);
                Vec3 at = from.add(dir.scale(d)).add(ab[0].scale(Math.cos(turn) * r)).add(ab[1].scale(Math.sin(turn) * r));
                if (prev != null) {
                    Vec3 view = at;
                    double th = width * 0.11 * (0.55 + 0.45 * Math.sin(d * 0.9 + k * 2.1 + time * 0.05)) * (1 - 0.6 * t);
                    stroke(vc, m, prev, at, view.lengthSqr() < 1e-6 ? dir : view.normalize(), th, 0xFFFBEA, alpha * fade(t));
                }
                prev = at;
            }
        }
    }

    /** The thread a Crystal beam's crystals hang on: a thin glinting line. */
    private static void crystalBeam(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 dir, double len, double width, int color, double alpha, double time) {
        int sections = Math.max(4, (int) Math.ceil(len / 1.5));
        for (int i = 0; i < sections; i++) {
            double t0 = (double) i / sections, t1 = (double) (i + 1) / sections;
            Vec3 a = from.add(dir.scale(len * t0)), b = from.add(dir.scale(len * t1));
            Vec3 face = dir.cross(a.add(b).scale(0.5));
            face = face.lengthSqr() < 1e-6 ? basis(dir)[0] : face.normalize();
            glowFan(vc, m, a, b, face, 0.05, 0.05, 0xE8FFFF, alpha * 0.8 * fade(t0), alpha * 0.8 * fade(t1));
            glowFan(vc, m, a, b, face, width * 0.25, width * 0.25, color, alpha * 0.15 * fade(t0), alpha * 0.15 * fade(t1));
        }
    }

    /**
     * A Crystal beam's crystals as things with weight: each is held to its place on the line by a spring, so they are
     * flung out of the glyph and settle with a little overshoot and sway; when the spell ends the line lets go, and
     * they fall, turning, and shatter where they land.
     */
    private static void crystalChain(Minecraft mc, VertexConsumer vc, Matrix4f m, Fx fx, Vec3 origin, Vec3 cam, Vec3 dir,
                                     double len, double width, int color, double time, boolean step) {
        int count = Math.max(2, (int) (len / 0.9));
        if (fx.crystal == null || fx.crystal.length != count) {
            fx.crystal = new Vec3[count];
            fx.crystalV = new Vec3[count];
            fx.shattered = new boolean[count];
            for (int k = 0; k < count; k++) { fx.crystal[k] = origin; fx.crystalV[k] = Vec3.ZERO; }
            fx.crystalAt = time;
        }
        Vec3[] ab = basis(dir);
        boolean loose = fx.ended >= 0;
        if (step) {
            double dt = Math.min(3, time - fx.crystalAt);
            fx.crystalAt = time;
            int sub = Math.max(1, (int) Math.ceil(dt / 0.25));
            double h = dt / sub;
            var rnd = mc.level.random;
            for (int k = 0; k < count; k++) {
                if (fx.shattered[k]) continue;
                double dk = (k + 1) * len / (count + 0.5), t = dk / len;
                for (int i = 0; i < sub; i++) {
                    Vec3 v = fx.crystalV[k];
                    if (!loose) {
                        // later crystals leave a little later, so the string unrolls; each sways on its own
                        double delay = Math.max(0, Math.min(1, (time - fx.born) / 4.0 - t * 1.5));
                        double sway = 0.12 * t * width;
                        Vec3 target = origin.add(dir.scale(dk * delay))
                                .add(ab[0].scale(Math.sin(time * 0.07 + k * 1.3) * sway))
                                .add(ab[1].scale(Math.cos(time * 0.05 + k * 0.9) * sway));
                        Vec3 acc = target.subtract(fx.crystal[k]).scale(0.35).subtract(v.scale(0.55));
                        v = v.add(acc.scale(h));
                    } else {
                        v = v.scale(Math.pow(0.98, h)).add(0, -0.045 * h, 0);
                    }
                    Vec3 next = fx.crystal[k].add(v.scale(h));
                    if (loose) {
                        BlockPos bp = BlockPos.containing(next);
                        if (!mc.level.getBlockState(bp).getCollisionShape(mc.level, bp).isEmpty()) {
                            fx.shattered[k] = true;
                            Vec3 at = fx.crystal[k];
                            var shard = new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                                    net.minecraft.world.level.block.Blocks.AMETHYST_BLOCK.defaultBlockState());
                            for (int q = 0; q < 10; q++)
                                mc.level.addParticle(shard, at.x, at.y + 0.1, at.z, rnd.nextGaussian() * 0.12, 0.15 + rnd.nextDouble() * 0.15, rnd.nextGaussian() * 0.12);
                            for (int q = 0; q < 3; q++)
                                mc.level.addParticle(com.fimkov.witchsatelier.fx.Drawn.star(Sigil.CRYSTAL, 0.9f), at.x, at.y + 0.2, at.z,
                                        rnd.nextGaussian() * 0.05, 0.05, rnd.nextGaussian() * 0.05);
                            mc.level.playLocalSound(at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.AMETHYST_CLUSTER_BREAK,
                                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 0.9f + rnd.nextFloat() * 0.4f, false);
                            break;
                        }
                    }
                    fx.crystal[k] = next;
                    fx.crystalV[k] = v;
                }
                // let go: a small push outward from the line and a little lift, each its own way
                if (loose && fx.crystalV[k] != null && time - fx.ended < 0.6 && !fx.shattered[k]) {
                    double a = k * 2.4;
                    fx.crystalV[k] = fx.crystalV[k].add(ab[0].scale(Math.cos(a) * 0.08)).add(ab[1].scale(Math.sin(a) * 0.08)).add(0, 0.08, 0);
                }
            }
        }
        for (int k = 0; k < count; k++) {
            if (fx.shattered[k]) continue;
            double t = (k + 1.0) / (count + 0.5);
            double size = width * (0.28 + 0.3 * t);
            // tumbling as it falls; turning slowly while it hangs
            double turn = loose ? (time - fx.ended) * 0.35 * (k % 2 == 0 ? 1 : -1) + k : time * 0.04 * (k % 2 == 0 ? 1 : -1) + k;
            Vec3 axis = loose ? dir.add(ab[0].scale(Math.sin(turn) * 0.8)).normalize() : dir;
            Vec3 at = fx.crystal[k].subtract(cam);
            octahedron(vc, m, at, axis, basis(axis), size, size * 1.9, turn, color, 1);
        }
    }

    /** A faceted crystal: four corners round its waist, two points along {@code dir}; lit faces lighter than the rest. */
    private static void octahedron(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 dir, Vec3[] ab, double r, double h, double turn, int color, double alpha) {
        int a = (int) (Math.min(1, alpha) * 200);
        Vec3 top = c.add(dir.scale(h * 0.5)), bottom = c.subtract(dir.scale(h * 0.5));
        Vec3[] w = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            double t = turn + i * Math.PI / 2;
            w[i] = c.add(ab[0].scale(Math.cos(t) * r)).add(ab[1].scale(Math.sin(t) * r));
        }
        for (int i = 0; i < 4; i++) {
            Vec3 p0 = w[i], p1 = w[(i + 1) & 3];
            int lit = i % 2 == 0 ? 0xF0FFFF : color;
            v(vc, m, top, lit, a); v(vc, m, p0, lit, a / 2); v(vc, m, p1, lit, a / 2); v(vc, m, top, lit, a);
            v(vc, m, bottom, color, a / 2); v(vc, m, p1, color, a / 3); v(vc, m, p0, color, a / 3); v(vc, m, bottom, color, a / 2);
        }
    }

    /**
     * {@link #fan} for wide additive light: a shader pack that cuts low alpha away clips a quad faded from full to none
     * along its diagonal into dark wedges, so the fade is laid in bands.
     */
    private static void glowFan(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 side, double wa, double wb, int color, double alphaA, double alphaB) {
        // nested bands, each one even all over: under a shader pack a triangle takes one vertex's colour, so anything
        // shaded across a quad breaks into wedges, while even bands stay whole and step down like a pixel glow
        int bands = 3;
        double al = (alphaA + alphaB) * 0.5;
        for (int k = 0; k < bands; k++) {
            double i1 = (double) (k + 1) / bands;
            double f = 1 - (double) k / bands;
            double band = al * f * f * 0.6 + (k == 0 ? al * 0.4 : 0);
            Vec3 a1n = a.add(side.scale(-wa * i1)), a1p = a.add(side.scale(wa * i1));
            Vec3 b1n = b.add(side.scale(-wb * i1)), b1p = b.add(side.scale(wb * i1));
            int alpha = (int) (Math.max(0, Math.min(1, band / (k + 1.0) * (k == 0 ? 1 : 1.6))) * 255);
            v(vc, m, a1n, color, alpha);
            v(vc, m, b1n, color, alpha);
            v(vc, m, b1p, color, alpha);
            v(vc, m, a1p, color, alpha);
        }
    }

    /** A vertex of glow, its alpha clamped. */
    private static void glowV(VertexConsumer vc, Matrix4f m, Vec3 p, int color, double a) {
        v(vc, m, p, color, (int) (Math.max(0, Math.min(1, a)) * 255));
    }

    private static int dim(int color, double f) {
        f = Math.max(0, Math.min(1, f));
        return ((int) (((color >> 16) & 0xFF) * f) << 16) | ((int) (((color >> 8) & 0xFF) * f) << 8) | (int) ((color & 0xFF) * f);
    }

    private static double fade(double t) {
        if (t < 0.6) return 1;
        double x = (t - 0.6) / 0.4;
        return 1 - x * x * (3 - 2 * x);
    }

    private static double taper(double t) {
        return t < 0.7 ? 1 : 1 - 0.55 * (t - 0.7) / 0.3;
    }

    private static void fan(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 side, double wa, double wb, int color, double alphaA, double alphaB) {
        int aa = (int) (Math.min(1, alphaA) * 255), ab = (int) (Math.min(1, alphaB) * 255);
        for (int s = -1; s <= 1; s += 2) {
            double kb = wb * s, ka = wa * s;
            v(vc, m, a, color, aa);
            v(vc, m, b, color, ab);
            v(vc, m, b.x + side.x * kb, b.y + side.y * kb, b.z + side.z * kb, color, 0);
            v(vc, m, a.x + side.x * ka, a.y + side.y * ka, a.z + side.z * ka, color, 0);
        }
    }

    private static void fan(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 side, double w, int color, double alpha) {
        int al = (int) (Math.min(1, alpha) * 255);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 off = side.scale(w * s);
            v(vc, m, a, color, al);
            v(vc, m, b, color, al);
            v(vc, m, b.add(off), color, 0);
            v(vc, m, a.add(off), color, 0);
        }
    }

    private static void column(VertexConsumer vc, Matrix4f m, Vec3 base, Vec3 n, double r, double h, int color, double alpha) {
        Vec3[] ab = basis(n);
        int seg = 32;
        int a = (int) (Math.min(1, alpha) * 255);
        for (int i = 0; i < seg; i++) {
            double t0 = i * Math.PI * 2 / seg, t1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = base.add(ab[0].scale(Math.cos(t0) * r)).add(ab[1].scale(Math.sin(t0) * r));
            Vec3 p1 = base.add(ab[0].scale(Math.cos(t1) * r)).add(ab[1].scale(Math.sin(t1) * r));
            v(vc, m, p0, color, a);
            v(vc, m, p1, color, a);
            v(vc, m, p1.add(n.scale(h)), color, 0);
            v(vc, m, p0.add(n.scale(h)), color, 0);
        }
    }

    /** A Pyreball's ball, in world space: as ActiveSpell#pyreball places it (above the glyph, or beside the caster's head). */
    private static Vec3 pyreBall(Minecraft mc, Payloads.SpellFx p, Vec3 o, Vec3 n, Vec3 d, float pt) {
        if (p.handheld()) {
            var c = mc.level.getPlayerByUUID(p.caster());
            if (c == null) return o;
            Vec3 look = c.getViewVector(pt);
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
            return c.getEyePosition(pt).add(right.scale(0.7)).add(0, 0.35, 0);
        }
        Vec3 lean = d.subtract(n.scale(d.dot(n)));
        double height = 1.2 + p.radius() * 0.3;
        Vec3 from = o.add(n.scale(0.3)), to = o.add(n.scale(height));
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) to = com.fimkov.witchsatelier.compat.Ships.hitPoint(mc.level, hit, from, to).subtract(n.scale(0.8));
        if (to.distanceTo(o) < 0.6) to = o.add(n.scale(0.6));
        return to.add(lean.scale(0.8));
    }

    static final int PYRE_FILL = 0xFFB347, PYRE_CORE = 0xFFF1D8, PYRE_PEN = 0x8A2C10, PYRE_PEN_HOT = 0xC2491A, PYRE_SPOT = 0xD6AA78;

    /** The flat warm light a Pyreball casts on its glyph: one tone, no dome. */
    private static void warmSpot(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3[] ab, double r, double alpha) {
        int a = (int) (Math.min(1, alpha) * 0.42 * 255), seg = 24;
        for (int i = 0; i < seg; i++) {
            double t0 = i * Math.PI * 2 / seg, t1 = (i + 1) * Math.PI * 2 / seg;
            v(vc, m, c, PYRE_SPOT, a);
            v(vc, m, c, PYRE_SPOT, a);
            v(vc, m, c.add(ab[0].scale(Math.cos(t1) * r)).add(ab[1].scale(Math.sin(t1) * r)), PYRE_SPOT, a);
            v(vc, m, c.add(ab[0].scale(Math.cos(t0) * r)).add(ab[1].scale(Math.sin(t0) * r)), PYRE_SPOT, a);
        }
    }

    /** The edge of the Pyreball's flame at angle {@code a} from the top: round below, two or three tips flickering above. */
    static double pyreEdge(double a, double r, double f, int tips, double amp) {
        double up = Math.cos(a);
        if (up <= 0.1) return r;
        double wave = Math.pow(Math.abs(Math.sin(a * tips + f * 0.9)), 3);
        return r + r * (0.15 + amp * wave) * up * up;
    }

    /**
     * The Pyreball in the Drawn style (approved mock D, 2026-12-06): one ball of flame wrapped round the food it cooks,
     * flat warm fill, a warm pen line, a paper-pale middle where the food shows, and three thin flame lines drawn over
     * the food. It faces the eye; the fill lies behind the ball's middle and the lines before it, so the food (an item
     * entity, drawn first with depth) sits inside the fire.
     */
    private static void pyreball(VertexConsumer vc, Matrix4f m, Vec3 c, double size, double alpha, double time, double seed) {
        if (alpha <= 0.01 || c.lengthSqr() < 0.04) return;
        Vec3 away = c.normalize();
        Vec3 right = away.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(away).normalize();
        double r = Math.max(0.3, size * 0.85);
        double f = time / 3 + Math.floorMod((long) seed, 31L);
        int a = (int) (Math.min(1, alpha) * 235);
        int seg = 48;
        // the outer flame, behind the food
        Vec3 back = c.add(away.scale(0.34));
        Vec3[] rim = new Vec3[seg];
        for (int i = 0; i < seg; i++) {
            double t = i * Math.PI * 2 / seg, rr = pyreEdge(t, r, f, 3, 0.8);
            rim[i] = back.add(right.scale(Math.sin(t) * rr * 0.95)).add(up.scale(Math.cos(t) * rr));
        }
        for (int i = 0; i < seg; i++) {
            v(vc, m, back, PYRE_FILL, a);
            v(vc, m, back, PYRE_FILL, a);
            v(vc, m, rim[(i + 1) % seg], PYRE_FILL, a);
            v(vc, m, rim[i], PYRE_FILL, a);
        }
        // the pen line round it, a little nearer the eye than the fill
        Vec3 nearer = away.scale(-0.02);
        double pen = r * 0.045;
        for (int i = 0; i < seg; i++) {
            Vec3 p0 = rim[i].add(nearer), p1 = rim[(i + 1) % seg].add(nearer);
            Vec3 side = p1.subtract(p0).cross(away);
            side = side.lengthSqr() < 1e-9 ? up : side.normalize();
            Vec3 o0 = side.scale(pen * 0.5);
            v(vc, m, p0.subtract(o0), PYRE_PEN, a);
            v(vc, m, p1.subtract(o0), PYRE_PEN, a);
            v(vc, m, p1.add(o0), PYRE_PEN, a);
            v(vc, m, p0.add(o0), PYRE_PEN, a);
        }
        // the paper-pale middle the food shows in
        Vec3 core = c.add(away.scale(0.30)).add(up.scale(-r * 0.12));
        double cr = r * 0.66;
        Vec3 prev = null;
        for (int i = 0; i <= seg; i++) {
            double t = i * Math.PI * 2 / seg, rr = pyreEdge(t, cr, f + 2, 2, 0.4);
            Vec3 q = core.add(right.scale(Math.sin(t) * rr * 0.95)).add(up.scale(Math.cos(t) * rr));
            if (prev != null) {
                v(vc, m, core, PYRE_CORE, a);
                v(vc, m, core, PYRE_CORE, a);
                v(vc, m, q, PYRE_CORE, a);
                v(vc, m, prev, PYRE_CORE, a);
            }
            prev = q;
        }
        // three thin flame lines licking up over the food, before it
        Vec3 front = c.add(away.scale(-0.34));
        double lw = r * 0.022;
        for (int k = -1; k <= 1; k++) {
            Vec3 last = null;
            for (int j = 0; j <= 8; j++) {
                double u = j / 8.0;
                double x = k * r * 0.28 + Math.sin(f * 0.9 + u * 3 + k) * r * 0.06;
                Vec3 q = front.add(right.scale(x)).add(up.scale(r * (0.3 - 0.75 * u)).scale(-1));
                if (last != null) {
                    Vec3 o0 = right.scale(lw * (1 - u * 0.7));
                    int la = (int) (a * (1 - u * 0.5));
                    v(vc, m, last.subtract(o0), PYRE_PEN_HOT, la);
                    v(vc, m, q.subtract(o0), PYRE_PEN_HOT, la);
                    v(vc, m, q.add(o0), PYRE_PEN_HOT, la);
                    v(vc, m, last.add(o0), PYRE_PEN_HOT, la);
                }
                last = q;
            }
        }
    }

    private static void v(VertexConsumer vc, Matrix4f m, Vec3 p, int color, int alpha) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, alpha);
    }

    private static void v(VertexConsumer vc, Matrix4f m, double x, double y, double z, int color, int alpha) {
        vc.addVertex(m, (float) x, (float) y, (float) z).setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, alpha);
    }
}
