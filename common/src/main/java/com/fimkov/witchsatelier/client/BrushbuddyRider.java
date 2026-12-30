package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.model.BrushbuddyModel;
import com.fimkov.witchsatelier.client.model.BrushbuddyMotion;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity.Act;
import com.fimkov.witchsatelier.entity.BrushbuddyPerch;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.EntityLeaveLevelEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The Brushbuddy on a witch: on the brim of a wide hat, beside the cone of a pointed one, else on her shoulder. A stand-in that lives on this client alone
 * carries its springs, so it breathes, looks about, sways with her steps, watches her pen and sleeps when she does.
 */
public final class BrushbuddyRider extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final class Rider {
        BrushbuddyPerch.Look look;
        BrushbuddyEntity body;
        int left, next = 80, still;
        float yaw, pitch, wantYaw, wantPitch, yawO, pitchO;
    }

    /** For the dev pictures: where it looks, yaw and pitch, sitting still; or null. */
    public static float[] testLook;

    private static final Map<Integer, Rider> RIDERS = new HashMap<>();
    private final BrushbuddyModel model;

    public BrushbuddyRider(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityRendererProvider.Context ctx) {
        super(parent);
        model = new BrushbuddyModel(ctx.bakeLayer(BrushbuddyModel.LAYER));
    }

    static void accept(BrushbuddyPerch.Look l) {
        if (l.coat() < 0) RIDERS.remove(l.player());
        else RIDERS.computeIfAbsent(l.player(), k -> new Rider()).look = l;
    }

    static void init() {
        BrushbuddyPerch.client = BrushbuddyRider::accept;
        Events.on(ClientTickEvent.Post.class, e -> tick());
        Events.on(ClientPlayerNetworkEvent.LoggingOut.class, e -> RIDERS.clear());
        Events.on(EntityLeaveLevelEvent.class, e -> {
            if (e.getLevel().isClientSide() && e.getEntity() instanceof Player && !RIDERS.isEmpty()) RIDERS.remove(e.getEntity().getId());
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (RIDERS.isEmpty() || mc.level == null || mc.isPaused()) return;
        RIDERS.forEach((id, r) -> {
            if (!(mc.level.getEntity(id) instanceof Player p)) return;
            if (r.body == null || r.body.level() != mc.level) {
                r.body = ModEntities.BRUSHBUDDY.get().create(mc.level);
                if (r.body == null) return;
            }
            BrushbuddyEntity q = r.body;
            q.coat(BrushbuddyEntity.Coat.of(r.look.coat()));
            if (q.ink() != r.look.ink()) q.showInk(r.look.ink());
            q.tickCount++;
            q.setPos(p.getX(), p.getEyeY(), p.getZ());
            Vec3 moved = p.position().subtract(p.xo, p.yo, p.zo);
            BrushbuddyMotion.of(q).carried = moved;
            BrushbuddyMotion.of(q).seat = brimmed(p) || pointed(p) ? BrushbuddyMotion.Seat.BRIM : BrushbuddyMotion.Seat.SHOULDER;
            q.yBodyRotO = q.yBodyRot;
            q.yBodyRot = p.yBodyRot;
            if (r.left > 0 && --r.left == 0) q.act(Act.NONE);
            boolean pen = PenPoses.of(p) != null || LiveStrokes.of(id) != null;
            r.still = moved.lengthSqr() < 1e-4 && !pen ? r.still + 1 : 0;
            if (p.isSleeping() || r.still > 1200) q.act(Act.SLEEP);
            else if (q.dozing()) play(r, Act.WAKE);
            else if (r.left == 0 && --r.next <= 0) {
                r.next = 200 + q.getRandom().nextInt(400);
                if (moved.lengthSqr() < 0.01) play(r, q.getRandom().nextInt(3) == 0 ? Act.PREEN : Act.SNIFF);
            }
            if (testLook != null) {
                r.next = 80;
                r.wantYaw = testLook[0];
                r.wantPitch = testLook[1];
            } else if (pen) {
                // down along her arm, to the tip of the pen
                r.wantYaw = -28;
                r.wantPitch = 34;
            } else if (q.tickCount % 45 == 0) {
                r.wantYaw = (q.getRandom().nextFloat() - 0.5f) * 100;
                r.wantPitch = (q.getRandom().nextFloat() - 0.6f) * 30;
            }
            r.yawO = r.yaw;
            r.pitchO = r.pitch;
            r.yaw += (r.wantYaw - r.yaw) * 0.3f;
            r.pitch += (r.wantPitch - r.pitch) * 0.3f;
        });
    }

    private static void play(Rider r, Act a) {
        r.body.act(a);
        r.left = a.ticks;
    }

    private static boolean brimmed(Player p) {
        var hat = p.getItemBySlot(EquipmentSlot.HEAD);
        return hat.is(ModItems.BRIMHAT_HAT.get()) || hat.is(ModItems.IGUIN_HAT.get());
    }

    /** A hat with no brim to speak of: it sits on her head beside the cone, its tail round it. */
    private static boolean pointed(Player p) {
        var hat = p.getItemBySlot(EquipmentSlot.HEAD);
        return hat.is(ModItems.APPRENTICE_HAT.get()) || hat.is(ModItems.WITCH_HAT.get());
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing, float amount, float partial,
                       float age, float headYaw, float headPitch) {
        if (RIDERS.isEmpty() || p.isInvisible()) return;
        Rider r = RIDERS.get(p.getId());
        if (r == null || r.body == null) return;
        float s = BrushbuddyModel.SCALE * 0.82f;
        pose.pushPose();
        if (brimmed(p)) {
            getParentModel().head.translateAndRotate(pose);
            pose.translate(0.43, -0.4, -0.06);
        } else if (pointed(p)) {
            getParentModel().head.translateAndRotate(pose);
            pose.translate(0.335, -0.49, -0.1);
        } else {
            getParentModel().body.translateAndRotate(pose);
            pose.translate(0.4, p.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0.01 : -0.045, 0.04);
        }
        pose.scale(s, s, s);
        // the model stands on its own ground, 24 pixels under its origin
        pose.translate(0, -1.5, 0);
        float yaw = net.minecraft.util.Mth.lerp(partial, r.yawO, r.yaw), pitch = net.minecraft.util.Mth.lerp(partial, r.pitchO, r.pitch);
        model.setupAnim(r.body, 0, 0, r.body.tickCount + partial, yaw, pitch);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutout(BrushbuddyRenderer.COATS[r.body.coat().ordinal()])), light, OverlayTexture.NO_OVERLAY, -1);
        BrushbuddyRenderer.ink(model, pose, buffers, light, OverlayTexture.NO_OVERLAY, r.body.ink());
        pose.popPose();
    }
}
