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
import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.GuiLayers;
import com.fimkov.witchsatelier.platform.event.RegisterGuiLayersEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderPlayerEvent;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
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
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * The Mirror Mantle's illusion as every client draws it (see {@link Borrowshade}). A witch veiled as an animal is drawn
 * as a copy of that animal standing where she crouches, its body turned as hers and its head following her look; the
 * two cross-fade over half a second as the veil comes and goes, the animal settling in with a small give. A witch in
 * shade darkens into a solid ink-black shape of herself. Before either, she draws the mantle round herself (see the
 * wrap below). Her own screen, in first person, takes a faint sheen at the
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

    public static void register() {
        Borrowshade.clientSink = BorrowshadeClient::look;
        Events.on(ClientTickEvent.Post.class, BorrowshadeClient::tick);
        Events.on(RenderPlayerEvent.Pre.class, BorrowshadeClient::render);
        Events.on(EventPriority.HIGH, RenderHandEvent.class, BorrowshadeClient::hands);
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> { VEILS.clear(); WRAPS.clear(); });
        Events.on(RegisterGuiLayersEvent.class, e -> e.registerBelow(GuiLayers.CAMERA_OVERLAYS,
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
        if (mc.level == null) {
            VEILS.clear();
            WRAPS.clear();
            return;
        }
        if (mc.isPaused()) return;
        wraps(mc);
        if (VEILS.isEmpty()) return;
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
            // a shadow lets a thin dark wisp go now and then, the way ink smokes off the page in the manga's panel
            if (v.kind == Borrowshade.SHADE && v.k > 0.6f && mc.level.random.nextInt(5) == 0) {
                var rnd = mc.level.random;
                mc.level.addParticle(Drawn.only(ModParticles.CEL_PUFF, 0xFF141623, 0.45f + rnd.nextFloat() * 0.3f),
                        who.getX() + (rnd.nextFloat() - 0.5f) * 0.7f, who.getY() + 0.3f + rnd.nextFloat() * 0.9f,
                        who.getZ() + (rnd.nextFloat() - 0.5f) * 0.7f, 0, 0.015f + rnd.nextFloat() * 0.01f, 0);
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
                // the shadows gather over her until she is one ink-black shape with a cold blue cast, as Euini in the
                // manga and the anime: solid, keeping her outline and the mantle's folds, nothing of her colours left
                e.getRenderer().render(cp, yaw, partial, ps, new Faded(buf, 1, Mth.lerp(k, 1, SHADOW_R), Mth.lerp(k, 1, SHADOW_G),
                        Mth.lerp(k, 1, SHADOW_B)), light);
                return;
            }
            if (k < 0.98f) e.getRenderer().render(cp, yaw, partial, ps, new Faded(buf, 1 - k), light);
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
            r.render(v.mob, mobYaw, partial, ps, k < 0.98f ? new Faded(buf, k) : buf, light);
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
     * Buffers that draw everything see-through by {@code alpha} and tinted by {@code r, g, b}: each textured render type
     * is swapped for the translucent entity type of the same texture. Glints, glowing eyes and the like are left out.
     */
    private record Faded(MultiBufferSource inner, float alpha, float r, float g, float b) implements MultiBufferSource {
        Faded(MultiBufferSource inner, float alpha) {
            this(inner, alpha, 1, 1, 1);
        }

        private static final Map<RenderType, Optional<RenderType>> SEE_THROUGH = new HashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            Optional<RenderType> t = SEE_THROUGH.computeIfAbsent(type, Faded::seeThrough);
            if (t.isEmpty()) return NOTHING;
            return new FadedVertices(inner.getBuffer(t.get()), alpha, r, g, b);
        }

        private static Optional<RenderType> seeThrough(RenderType type) {
            if (!(type instanceof RenderTypeStateAccess acc)) return Optional.empty();
            // the type's own name, before the state it was built from; name tags (text) are left out with the rest, as
            // nobody's name hangs over a shadow or a sheep
            String full = type.toString();
            String name = full.startsWith("RenderType[") && full.indexOf(':') > 0 ? full.substring(11, full.indexOf(':')) : full;
            if (name.contains("glint") || name.contains("eyes") || name.contains("energy_swirl") || name.contains("outline")
                    || name.contains("text"))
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

    private record FadedVertices(VertexConsumer inner, float alpha, float tr, float tg, float tb) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            inner.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            inner.setColor((int) (r * tr), (int) (g * tg), (int) (b * tb), (int) (a * alpha));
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
            int c = FastColor.ARGB32.color((int) (FastColor.ARGB32.alpha(color) * alpha), (int) (FastColor.ARGB32.red(color) * tr),
                    (int) (FastColor.ARGB32.green(color) * tg), (int) (FastColor.ARGB32.blue(color) * tb));
            inner.addVertex(x, y, z, c, u, v, overlay, light, nx, ny, nz);
        }
    }

    /** The shadow's colour, as a tint on her own: near black with a cold blue cast. */
    private static final float SHADOW_R = 0.07f, SHADOW_G = 0.075f, SHADOW_B = 0.12f;

    // ------------------------------------------------------------------------------------------------- the wrap

    /**
     * Drawing the mantle round herself. Worked out on each client for every player it sees, from what is already
     * shared (the worn mantle, the crouch, where she is): she crouches still a few ticks, opens her arms a little to
     * catch the hem (the wind-up), then sweeps them in and holds the mantle closed across her, on a soft spring that
     * carries them a touch past and back; standing or moving lets the hem fall the same way. The illusion takes over
     * after the wrap is done (the server waits {@link Borrowshade#SETTLE} ticks).
     */
    private static final class Wrap {
        int calm, windUp, hold;
        boolean want, veiled;
        float w, wO, v;
    }

    private static final Map<Integer, Wrap> WRAPS = new HashMap<>();
    /** Ticks of keeping still before the arms go to the hem, and ticks of the wind-up. */
    private static final int WRAP_AFTER = 3, WIND_UP = 4;

    private static boolean wearsMantle(Player p) {
        ItemStack s = p.getItemBySlot(EquipmentSlot.CHEST);
        return s.is(ModItems.MIRROR_MANTLE.get()) && !Awakening.dormant(s);
    }

    private static void wraps(Minecraft mc) {
        for (Player p : mc.level.players()) {
            Wrap w = WRAPS.get(p.getId());
            if (w == null) {
                if (!wearsMantle(p) || !p.isCrouching()) continue;
                w = new Wrap();
                WRAPS.put(p.getId(), w);
            }
            double moved = (p.getX() - p.xo) * (p.getX() - p.xo) + (p.getZ() - p.zo) * (p.getZ() - p.zo) + (p.getY() - p.yo) * (p.getY() - p.yo);
            boolean calm = wearsMantle(p) && p.isCrouching() && moved < 0.03 * 0.03 && !p.swinging && !p.isUsingItem() && !p.isSpectator();
            w.calm = calm ? w.calm + 1 : 0;
            // a veil broken while she still crouches (a blow, a hurt) lets the hem fall until the mantle settles again
            Veil vl = VEILS.get(p.getId());
            boolean veiled = vl != null && vl.on;
            if (w.veiled && !veiled && calm) w.hold = 30;
            w.veiled = veiled;
            if (w.hold > 0) w.hold--;
            boolean want = w.calm >= WRAP_AFTER && w.hold == 0;
            if (want && !w.want) w.windUp = WIND_UP;
            w.want = want;
            float target = !want ? 0 : w.windUp > 0 ? -0.3f : 1;
            if (w.windUp > 0) w.windUp--;
            w.wO = w.w;
            // a spring a little under critical damping: the arms carry a touch past and come back
            float om = Mth.TWO_PI * 1.7f, zeta = 0.55f, h = 0.05f / 5;
            for (int i = 0; i < 5; i++) {
                w.v += (om * om * (target - w.w) - 2 * zeta * om * w.v) * h;
                w.w += w.v * h;
            }
            if (!want && Math.abs(w.w) < 0.002f && Math.abs(w.v) < 0.01f && !calm) WRAPS.remove(p.getId());
        }
        WRAPS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    /** How far she has drawn the mantle round herself: 0 none, 1 wrapped; a little below 0 in the wind-up, above in the overshoot. */
    public static float wrap(Entity e, float partial) {
        Wrap w = WRAPS.get(e.getId());
        return w == null ? 0 : Mth.lerp(partial, w.wO, w.w);
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** Her arms as she draws the mantle round her, laid over the model's pose (from the player model's setupAnim). */
    public static void pose(LivingEntity e, ModelPart right, ModelPart left) {
        if (WRAPS.isEmpty()) return;
        float a = Mth.clamp(wrap(e, partial()), -0.45f, 1.2f);
        if (a == 0) return;
        if (a < 0) {
            // the wind-up: arms out and a little back, reaching for the hem at her sides
            float o = -a / 0.3f;
            right.zRot += 0.55f * o;
            left.zRot -= 0.55f * o;
            right.xRot += 0.25f * o;
            left.xRot += 0.25f * o;
            return;
        }
        // arms drawn in across her, holding the two sides of the mantle closed in front
        float c = Math.min(a, 1);
        right.xRot = Mth.lerp(c, right.xRot, -0.8f) - 0.6f * Math.max(0, a - 1);
        left.xRot = Mth.lerp(c, left.xRot, -0.72f) - 0.6f * Math.max(0, a - 1);
        right.yRot = Mth.lerp(c, right.yRot, -0.5f);
        left.yRot = Mth.lerp(c, left.yRot, 0.5f);
        right.zRot = Mth.lerp(c, right.zRot, 0.08f);
        left.zRot = Mth.lerp(c, left.zRot, -0.08f);
    }

    private static final ResourceLocation MANTLE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/models/armor/mirror_mantle.png");

    /**
     * In first person, her arms come in from the sides at the bottom of the view, drawing the mantle's hem up between
     * them; the cloth rises with the hands and falls with them. Whatever was held is put away meanwhile.
     */
    private static void hands(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || WRAPS.isEmpty()) return;
        float a = Mth.clamp(wrap(p, e.getPartialTick()), -0.45f, 1.2f);
        if (Math.abs(a) < 0.01f) return;
        e.setCanceled(true);
        boolean right = (e.getHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
        float f = right ? 1 : -1, c = Mth.clamp(a, 0, 1.2f), out = Math.max(0, -a / 0.3f);
        PoseStack ps = e.getPoseStack();
        MultiBufferSource buf = e.getMultiBufferSource();
        int light = e.getPackedLight();
        ps.pushPose();
        // hands come in toward the middle and up from below, turned inward as if gripping cloth
        ps.translate(f * (-0.42f * c + 0.12f * out), -0.32f + 0.30f * Math.min(c, 1) + 0.06f * (c - Math.min(c, 1)) - 0.08f * out, 0.06f * c);
        ps.mulPose(Axis.ZP.rotationDegrees(f * (40f * c - 10f * out)));
        ps.translate(f * 0.64f, -0.6f, -0.72f);
        ps.mulPose(Axis.YP.rotationDegrees(f * 45f));
        ps.translate(f * -1.0f, 3.6f, 3.5f);
        ps.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        ps.mulPose(Axis.XP.rotationDegrees(200f));
        ps.mulPose(Axis.YP.rotationDegrees(f * -135f));
        ps.translate(f * 5.6f, 0, 0);
        PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        if (!p.isInvisible()) {
            if (right) pr.renderRightHand(ps, buf, light, p);
            else pr.renderLeftHand(ps, buf, light, p);
        }
        ps.popPose();
        if (e.getHand() != InteractionHand.MAIN_HAND || c <= 0) return;
        // the hem, drawn up between the hands: a strip of the mantle's cloth from below the view to the hands
        ps.pushPose();
        float top = -0.62f + 0.46f * Math.min(c, 1) + 0.05f * (c - Math.min(c, 1)), bottom = -1.1f, half = 0.62f, z = -0.62f;
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(MANTLE));
        float u0 = 64 / 128f, u1 = 1f, v0 = 0f, v1 = 8 / 64f;
        float sag = 0.05f * Math.min(c, 1);
        int n = 8;
        for (int i = 0; i < n; i++) {
            float x0 = -half + 2 * half * i / n, x1 = -half + 2 * half * (i + 1) / n;
            // the top edge sags a little between the hands
            float t0 = top - sag * (1 - (float) Math.pow(2 * (i / (float) n) - 1, 2)), t1 = top - sag * (1 - (float) Math.pow(2 * ((i + 1) / (float) n) - 1, 2));
            float ua = Mth.lerp(i / (float) n, u0, u1), ub = Mth.lerp((i + 1) / (float) n, u0, u1);
            vc.addVertex(m, x0, bottom, z).setColor(-1).setUv(ua, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
            vc.addVertex(m, x1, bottom, z).setColor(-1).setUv(ub, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
            vc.addVertex(m, x1, t1, z).setColor(-1).setUv(ub, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
            vc.addVertex(m, x0, t0, z).setColor(-1).setUv(ua, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 0, 1);
        }
        ps.popPose();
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
