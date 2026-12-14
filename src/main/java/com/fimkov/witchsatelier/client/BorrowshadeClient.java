package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.attire.Borrowshade;
import com.fimkov.witchsatelier.mixin.client.CompositeStateAccess;
import com.fimkov.witchsatelier.mixin.client.RenderTypeStateAccess;
import com.fimkov.witchsatelier.mixin.client.TextureShardAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * The Mirror Mantle's illusion as every client draws it (see {@link Borrowshade}). A witch veiled as an animal is drawn
 * as a copy of that animal standing where she crouches, its body turned as hers and its head following her look; the
 * two cross-fade over half a second as the veil comes and goes, the animal settling in with a small give. A witch in
 * shade fades and darkens until nothing of her is left. Her own screen, in first person, takes a faint sheen at the
 * edges as of a mirror's glass (a dusk at the edges, in shade), with a soft glint that passes now and then.
 */
public final class BorrowshadeClient {
    private BorrowshadeClient() {}

    private static final class Veil {
        byte kind;
        boolean on;
        float k, kO;
        LivingEntity mob;
    }

    private static final Map<Integer, Veil> VEILS = new HashMap<>();
    private static boolean drawing;

    public static void register(IEventBus game, IEventBus modBus) {
        Borrowshade.clientSink = BorrowshadeClient::look;
        game.addListener(BorrowshadeClient::tick);
        game.addListener(BorrowshadeClient::render);
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> VEILS.clear());
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerBelow(VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "borrowshade"), BorrowshadeClient::cue));
    }

    /** How far the veil on this entity has come, 0 to 1, eased; for the harness and the cue. */
    public static float strength(int entity, float partial) {
        Veil v = VEILS.get(entity);
        return v == null ? 0 : ease(Mth.lerp(partial, v.kO, v.k));
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static void look(Borrowshade.Look p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Veil v = VEILS.get(p.entity());
        if (p.kind() == Borrowshade.NONE) {
            if (v != null) v.on = false;
            return;
        }
        if (v == null || v.kind != p.kind()) {
            v = new Veil();
            VEILS.put(p.entity(), v);
        }
        v.kind = p.kind();
        v.on = true;
        v.mob = null;
        if (p.kind() == Borrowshade.MIMIC) {
            Optional<Entity> made = EntityType.create(p.look().copy(), mc.level);
            if (made.isPresent() && made.get() instanceof LivingEntity le) {
                v.mob = le;
                Entity who = mc.level.getEntity(p.entity());
                if (who != null) follow(le, who, true);
            }
        }
    }

    /** Puts the borrowed animal where she is, turned as she is. */
    private static void follow(LivingEntity mob, Entity who, boolean snap) {
        Vec3 at = who.position();
        mob.xo = snap ? at.x : mob.getX();
        mob.yo = snap ? at.y : mob.getY();
        mob.zo = snap ? at.z : mob.getZ();
        mob.setPos(at);
        float body = who instanceof LivingEntity le ? le.yBodyRot : who.getYRot();
        float head = who.getYHeadRot();
        mob.yBodyRotO = snap ? body : mob.yBodyRot;
        mob.yHeadRotO = snap ? head : mob.yHeadRot;
        mob.xRotO = snap ? who.getXRot() * 0.6f : mob.getXRot();
        mob.yBodyRot = body;
        mob.setYRot(body);
        mob.yRotO = mob.yBodyRotO;
        // the head follows her look, within what a neck allows
        mob.yHeadRot = body + Mth.clamp(Mth.wrapDegrees(head - body), -50, 50);
        mob.setXRot(Mth.clamp(who.getXRot() * 0.6f, -30, 40));
        mob.setOnGround(true);
    }

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (VEILS.isEmpty()) return;
        if (mc.level == null || mc.isPaused()) {
            if (mc.level == null) VEILS.clear();
            return;
        }
        for (Iterator<Map.Entry<Integer, Veil>> it = VEILS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Veil v = en.getValue();
            Entity who = mc.level.getEntity(en.getKey());
            v.kO = v.k;
            v.k = Mth.clamp(v.k + (v.on ? 1f : -1f) / Borrowshade.FADE, 0, 1);
            if (who == null || (!v.on && v.k <= 0 && v.kO <= 0)) {
                it.remove();
                continue;
            }
            if (v.mob != null) {
                follow(v.mob, who, false);
                v.mob.tickCount++;
            }
        }
    }

    private static void render(RenderPlayerEvent.Pre e) {
        if (drawing || VEILS.isEmpty()) return;
        Player pl = e.getEntity();
        Veil v = VEILS.get(pl.getId());
        if (v == null) return;
        float partial = e.getPartialTick();
        float k = ease(Mth.lerp(partial, v.kO, v.k));
        if (k <= 0) return;
        e.setCanceled(true);
        if (!(pl instanceof AbstractClientPlayer cp)) return;
        PoseStack ps = e.getPoseStack();
        MultiBufferSource buf = e.getMultiBufferSource();
        int light = e.getPackedLight();
        float yaw = Mth.rotLerp(partial, pl.yRotO, pl.getYRot());
        drawing = true;
        try {
            if (v.kind == Borrowshade.SHADE) {
                // she darkens as she goes, as if the shade were gathering over her
                if (k < 0.98f) e.getRenderer().render(cp, yaw, partial, ps, new Faded(buf, 1 - k, 1 - 0.7f * k), light);
                return;
            }
            if (k < 0.98f) e.getRenderer().render(cp, yaw, partial, ps, new Faded(buf, 1 - k, 1), light);
            if (v.mob == null) return;
            ps.pushPose();
            Vec3 off = e.getRenderer().getRenderOffset(cp, partial);
            ps.translate(-off.x, -off.y, -off.z);
            // the animal settles into being with a little give: it comes up a touch short and eases out to full size
            float s = 0.86f + 0.14f * backOut(k);
            ps.scale(s, s, s);
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity> r = (EntityRenderer<LivingEntity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(v.mob);
            float mobYaw = Mth.rotLerp(partial, v.mob.yRotO, v.mob.getYRot());
            r.render(v.mob, mobYaw, partial, ps, k < 0.98f ? new Faded(buf, k, 1) : buf, light);
            ps.popPose();
        } finally {
            drawing = false;
        }
    }

    private static float backOut(float t) {
        float c = 1.4f, u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    /**
     * Buffers that draw everything see-through by {@code alpha} and darkened by {@code tint}: each textured render type
     * is swapped for the translucent entity type of the same texture. Glints, glowing eyes and the like are left out.
     */
    private record Faded(MultiBufferSource inner, float alpha, float tint) implements MultiBufferSource {
        private static final Map<RenderType, Optional<RenderType>> SEE_THROUGH = new HashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            Optional<RenderType> t = SEE_THROUGH.computeIfAbsent(type, Faded::seeThrough);
            if (t.isEmpty()) return NOTHING;
            return new FadedVertices(inner.getBuffer(t.get()), alpha, tint);
        }

        private static Optional<RenderType> seeThrough(RenderType type) {
            if (!(type instanceof RenderTypeStateAccess acc)) return Optional.empty();
            // the type's own name, before the state it was built from
            String full = type.toString();
            String name = full.startsWith("RenderType[") && full.indexOf(':') > 0 ? full.substring(11, full.indexOf(':')) : full;
            if (name.contains("glint") || name.contains("eyes") || name.contains("energy_swirl") || name.contains("outline"))
                return Optional.empty();
            try {
                Object state = acc.witchsatelier$state();
                Object shard = ((CompositeStateAccess) state).witchsatelier$texture();
                return ((TextureShardAccess) shard).witchsatelier$cutout().map(RenderType::entityTranslucent);
            } catch (RuntimeException ex) {
                return Optional.empty();
            }
        }
    }

    private record FadedVertices(VertexConsumer inner, float alpha, float tint) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            inner.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            inner.setColor((int) (r * tint), (int) (g * tint), (int) (b * tint), (int) (a * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            inner.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            inner.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            inner.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            inner.setNormal(x, y, z);
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            int c = FastColor.ARGB32.color((int) (FastColor.ARGB32.alpha(color) * alpha), (int) (FastColor.ARGB32.red(color) * tint),
                    (int) (FastColor.ARGB32.green(color) * tint), (int) (FastColor.ARGB32.blue(color) * tint));
            inner.addVertex(x, y, z, c, u, v, overlay, light, nx, ny, nz);
        }
    }

    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        @Override public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {}
    };

    /** Grid cells across and down the screen for the cue's soft edges. */
    private static final int GX = 24, GY = 14;

    /** The first-person cue: a faint glassy sheen round the edges of her view while she is veiled (a dusk, in shade). */
    private static void cue(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
        Veil v = VEILS.get(mc.player.getId());
        if (v == null) return;
        float k = strength(mc.player.getId(), dt.getGameTimeDeltaPartialTick(false));
        if (k <= 0) return;
        int w = g.guiWidth(), h = g.guiHeight();
        boolean shade = v.kind == Borrowshade.SHADE;
        int rgb = shade ? 0x120E1C : 0xDCE6F4;
        float edge = (shade ? 0.66f : 0.5f) * k;
        float time = (mc.level == null ? 0 : mc.level.getGameTime()) + dt.getGameTimeDeltaPartialTick(false);
        // the glint: a soft bright band that slides slowly across, seen only toward the edges, once every six seconds
        float sweep = ((time % 120f) / 120f) * 2.6f - 0.8f;
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < GX; i++) for (int j = 0; j < GY; j++) {
            float x0 = (float) i / GX, x1 = (float) (i + 1) / GX, y0 = (float) j / GY, y1 = (float) (j + 1) / GY;
            vertex(vc, m, w, h, x0, y0, rgb, edge, shade ? 0 : k, sweep);
            vertex(vc, m, w, h, x0, y1, rgb, edge, shade ? 0 : k, sweep);
            vertex(vc, m, w, h, x1, y1, rgb, edge, shade ? 0 : k, sweep);
            vertex(vc, m, w, h, x1, y0, rgb, edge, shade ? 0 : k, sweep);
        }
        g.flush();
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, int w, int h, float x, float y, int rgb, float edge, float glint, float sweep) {
        float dx = (x - 0.5f) * 2, dy = (y - 0.5f) * 2;
        float r = (float) Math.sqrt(dx * dx * 0.8f + dy * dy * 1.1f);
        float e = Mth.clamp((r - 0.42f) / 0.7f, 0, 1);
        e = e * e * (3 - 2 * e);
        float a = edge * e;
        if (glint > 0) {
            // distance from the slanting band, in screen widths
            float d = Math.abs((x + y * 0.6f) - sweep);
            float band = Mth.clamp(1 - d / 0.09f, 0, 1);
            band = band * band * (3 - 2 * band);
            float add = 0.3f * glint * band * (0.35f + 0.65f * e);
            a = Math.min(1, a + add);
        }
        vc.addVertex(m, x * w, y * h, 0).setColor(FastColor.ARGB32.color((int) (a * 255), rgb));
    }
}
