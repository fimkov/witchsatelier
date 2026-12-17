package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** The visitor alone sees the street give way to a dark space full of living light. */
public final class StrangerShow {
    private static final float RETURN = StrangerEntity.MAGIC_END - 19;
    private static Show current;
    private static boolean isolatedFigure;
    private static View view;

    private record View(Show show, Matrix4f modelView, Matrix4f projection, Vec3 eye, float partial) {}

    private static final class Show {
        final StrangerEntity actor;
        final LocalPlayer visitor;
        final FestivalVision vision;
        final float firstTime;
        float lastTime;
        int ending = -1;
        boolean refused;

        Show(StrangerEntity actor, LocalPlayer visitor, float time) {
            this.actor = actor;
            this.visitor = visitor;
            vision = new FestivalVision(visitor.getEyePosition(), actor.position(), visitor.getYRot());
            firstTime = lastTime = time;
        }

        float time(float partial) {
            if (ending >= 0) return lastTime + partial;
            return Math.max(lastTime, actor.showTime(partial));
        }

        float dark(float partial) {
            float in = StrangerRenderer.smooth((time(partial) - firstTime) / 17);
            if (ending < 0) return in;
            int delay = refused ? 22 : 7;
            return in * (1 - StrangerRenderer.smooth((ending + partial - delay) / 20));
        }

        boolean live() {
            return !actor.isRemoved() && actor.showTarget() == visitor && actor.showTime(0) >= 0;
        }
    }

    private StrangerShow() {}

    static void tick(ClientTickEvent.Post event) {
        StrangerOfferScreen.tickPending();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || (current != null && (current.visitor != mc.player
                || current.actor.level() != mc.level))) {
            current = null;
            return;
        }

        if (current != null) {
            if (current.ending >= 0) {
                if (++current.ending >= (current.refused ? 42 : 27)) current = null;
                return;
            }
            if (current.live()) {
                current.lastTime = current.actor.showTime(0);
                return;
            }
            current.refused = current.actor.vanishTime(0) >= 0;
            current.ending = 0;
            return;
        }

        if (mc.screen != null && !(mc.screen instanceof StrangerOfferScreen)) return;
        AABB nearby = mc.player.getBoundingBox().inflate(13);
        StrangerEntity best = null;
        for (StrangerEntity actor : mc.level.getEntitiesOfClass(StrangerEntity.class, nearby)) {
            if (actor.showTarget() != mc.player || actor.showTime(0) < 0) continue;
            if (best == null || actor.distanceToSqr(mc.player) < best.distanceToSqr(mc.player)) best = actor;
        }
        if (best != null) current = new Show(best, mc.player, best.showTime(0));
    }

    static void captureView(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || current == null
                || WindowwayClient.inPortalPass() || event.getCamera().getEntity() != current.visitor) return;
        view = new View(current, new Matrix4f(event.getModelViewMatrix()), new Matrix4f(event.getProjectionMatrix()),
                event.getCamera().getPosition(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    static void render(RenderGuiEvent.Pre event) {
        View frame = view;
        view = null;
        if (frame == null || frame.show() != current) return;
        draw(frame);
        if (frame.show().ending < 0 && Minecraft.getInstance().screen == null) {
            FestivalVision.caption(event.getGuiGraphics(), frame.show().time(frame.partial()), frame.show().dark(frame.partial()));
        }
        if (holdingStage()) event.setCanceled(true);
    }

    // Shader packs can composite terrain after AFTER_LEVEL. Draw in front of their finished image, before the GUI.
    private static void draw(View frame) {
        Show show = frame.show();
        Minecraft mc = Minecraft.getInstance();
        float partial = frame.partial();
        float darkness = show.dark(partial);
        if (darkness <= 0.001f) return;
        var target = mc.getMainRenderTarget();
        RecruitScene.dark(target.width, target.height, darkness, 0x020108);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        var projectionBefore = RenderSystem.getProjectionMatrix();
        var sortingBefore = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(frame.projection(), VertexSorting.DISTANCE_TO_ORIGIN);
        var mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity().mul(frame.modelView());
        RenderSystem.applyModelViewMatrix();
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 eye = frame.eye();
        PoseStack pose = new PoseStack();
        float t = show.time(partial);
        try {
            if (show.ending < 0 && t < RETURN + 11) show.vision.render(pose.last(), buffers, eye, t, darkness);
            float figure = t < 26 ? 1 - StrangerRenderer.smooth((t - 9) / 17)
                    : StrangerRenderer.smooth((t - RETURN) / 19);
            if (show.ending >= 0 && !show.refused)
                figure *= 1 - StrangerRenderer.smooth((show.ending + partial - 3) / 21);
            if (figure > 0.017f && !show.actor.isRemoved()) {
                isolatedFigure = true;
                // Keep the offer at the physical stall, framed in a pool of light.
                float lift = StrangerRenderer.smooth((t - RETURN) / 25) * darkness;
                Vec3 at = show.actor.getPosition(partial).add(0, 0.40 * lift, 0);
                float portraitScale = Mth.clamp((float) (at.distanceTo(eye) / 3.9), 0.47f, 0.87f);
                float scale = Mth.lerp(lift, Mth.lerp(figure, 0.78f, 1), portraitScale);
                int light = (int) (15 * figure);
                RecruitScene.figure(mc, show.actor, at, eye, scale, partial, pose, buffers,
                        LightTexture.pack(light, light));
            }
        } finally {
            isolatedFigure = false;
            buffers.endBatch();
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projectionBefore, sortingBefore);
        }
    }

    static boolean isolatedFigure() { return isolatedFigure; }

    private static boolean holdingStage() {
        return current != null && current.ending < 0 && current.dark(0) > 0.24f;
    }

    static void hideHand(RenderHandEvent event) {
        if (holdingStage()) event.setCanceled(true);
    }

    static void holdPosition(MovementInputUpdateEvent event) {
        if (!holdingStage() || event.getEntity() != current.visitor) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }

    static void protectStage(InputEvent.InteractionKeyMappingTriggered event) {
        if (!holdingStage()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    public record Look(float yaw, float pitch) {}

    /** Exploration is free. The camera only eases back to the Stranger when they return. */
    public static Look camera(Entity entity, Vec3 eye, float yaw, float pitch, float partial) {
        Show show = current;
        if (show == null || entity != show.visitor || show.time(partial) < RETURN) return null;
        float weight = StrangerRenderer.smooth((show.time(partial) - RETURN) / 26);
        if (show.ending >= 0) weight *= show.dark(partial);
        if (weight <= 0.001f) return null;
        Vec3 at = show.actor.getPosition(partial).add(0, 1.10, 0).subtract(eye);
        if (at.lengthSqr() < 1e-4) return null;
        float wantedYaw = (float) (Mth.atan2(-at.x, at.z) * Mth.RAD_TO_DEG);
        float wantedPitch = (float) (-Mth.atan2(at.y, at.horizontalDistance()) * Mth.RAD_TO_DEG);
        return new Look(yaw + Mth.wrapDegrees(wantedYaw - yaw) * weight, Mth.lerp(weight, pitch, wantedPitch));
    }
}
