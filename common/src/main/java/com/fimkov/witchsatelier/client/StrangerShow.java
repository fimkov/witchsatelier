package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.MovementInputUpdateEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * The scene from the first episode, from the visitor's own eyes, in the real world: the Stranger calls out and offers a
 * magic book, speaks of what magic is and shows it ({@link StrangerMagic}): a carriage drawn in light flies up out of
 * his hand and round overhead, a clear spring wells up out of the cobbles, and the stones light up under the visitor's
 * feet ({@link GlowstonePath}); the visitor follows each with their eyes, takes two small steps on the light, looks up
 * again as a book comes out of the trunk, and is handed the book and the capped pen. While it plays the camera is
 * directed on springs, the visitor's keys are held, the picture is graded warm and dim as at dusk with a vignette, and
 * the Stranger's words come up as captions. The server times it; this follows the Stranger's showing clock.
 */
public final class StrangerShow {
    /** Captions: the lang key's last part, and the showing ticks it is up between. */
    private record Line(String key, int from, int to) {}

    private static final Line[] LINES = {
            new Line("call", 3, StrangerEntity.CALL_END - 4),
            new Line("offer", StrangerEntity.CALL_END - 2, StrangerEntity.WONDER_AT - 6),
            new Line("wonder", StrangerEntity.WONDER_AT - 2, StrangerEntity.CARRIAGE_AT - 8),
            new Line("sky", StrangerEntity.CARRIAGE_AT - 4, StrangerEntity.SPRING_AT - 6),
            new Line("spring", StrangerEntity.SPRING_AT - 2, StrangerEntity.PATH_AT - 8),
            new Line("path", StrangerEntity.PATH_AT - 4, StrangerEntity.MAGIC_END - 6),
            new Line("gift", StrangerEntity.FETCH_END - 2, StrangerEntity.GIVE_AT + 14),
    };
    /** The visitor's two small steps on the lit stones, in showing ticks. */
    private static final int STEP1 = StrangerEntity.PATH_AT + 18, STEP2 = StrangerEntity.PATH_AT + 34, STEP_TICKS = 7;
    /** How near the call brings the visitor before the talk. */
    private static final double APPROACH = 3.4;
    /** How long the camera takes to come back to the visitor when the scene is over. */
    private static final int RELEASE = 22;

    private static Show current;

    private static final class Show {
        final StrangerEntity actor;
        final LocalPlayer visitor;
        final float firstTime;
        float lastTime;
        int ending = -1;
        boolean lit;
        /** The camera's spring: where it looks (yaw, pitch), how fast it turns, and the clock it was last moved at. */
        float yaw, pitch, vyaw, vpitch, clock = Float.NaN;

        Show(StrangerEntity actor, LocalPlayer visitor, float time) {
            this.actor = actor;
            this.visitor = visitor;
            firstTime = lastTime = time;
        }

        float time(float partial) {
            if (ending >= 0) return lastTime + ending + partial;
            return Math.max(lastTime, actor.showTime(partial));
        }

        /** How much the scene has the camera and the keys: eased in at the start, let go at the end. */
        float hold(float partial) {
            float in = StrangerRenderer.smooth((time(partial) - firstTime) / 14);
            if (ending < 0) return in;
            return in * (1 - StrangerRenderer.smooth((ending + partial) / RELEASE));
        }

        boolean live() {
            return !actor.isRemoved() && actor.showTarget() == visitor && actor.showTime(0) >= 0;
        }
    }

    private StrangerShow() {}

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || (current != null && (current.visitor != mc.player
                || current.actor.level() != mc.level))) {
            current = null;
            return;
        }

        if (current != null) {
            if (current.ending >= 0) {
                if (++current.ending >= RELEASE) current = null;
                return;
            }
            if (current.live()) {
                current.lastTime = current.actor.showTime(0);
                if (!current.lit && current.lastTime >= StrangerEntity.PATH_AT && current.lastTime < StrangerEntity.MAGIC_END) {
                    current.lit = true;
                    GlowstonePath.begin(current.visitor);
                }
                return;
            }
            // handed over, or cut short: the light dies down and the camera is let go
            current.ending = 0;
            GlowstonePath.release();
            // the visitor keeps looking where the scene left the eyes, so letting go does not swing the view back
            if (!Float.isNaN(current.clock)) {
                LocalPlayer v = current.visitor;
                v.setYRot(current.yaw);
                v.setXRot(Mth.clamp(current.pitch, -90, 90));
                v.yRotO = v.getYRot();
                v.xRotO = v.getXRot();
            }
            return;
        }

        if (mc.screen != null) return;
        AABB nearby = mc.player.getBoundingBox().inflate(13);
        StrangerEntity best = null;
        for (StrangerEntity actor : mc.level.getEntitiesOfClass(StrangerEntity.class, nearby)) {
            if (actor.showTarget() != mc.player || actor.showTime(0) < 0) continue;
            if (best == null || actor.distanceToSqr(mc.player) < best.distanceToSqr(mc.player)) best = actor;
        }
        if (best != null) current = new Show(best, mc.player, best.showTime(0));
    }

    /** The Stranger's words, under the picture; the rest of the hud is put away while the scene has the camera. */
    static void render(RenderGuiEvent.Pre event) {
        Show show = current;
        if (show == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t = show.time(partial);
        float hold = show.hold(partial);
        var g = event.getGuiGraphics();
        for (Line line : LINES) {
            if (t < line.from || t >= line.to + 8) continue;
            float alpha = hold * StrangerRenderer.smooth((line.to + 8 - t) / 8);
            if (alpha <= 0.01f) continue;
            String text = Component.translatable("scene.witchsatelier.stranger." + line.key).getString();
            RecruitScene.blockLine(g, Minecraft.getInstance().font, text, g.guiWidth() / 2f, g.guiHeight() * 0.80f,
                    (t - line.from) / 20f, alpha, t / 20f);
        }
        if (holding()) event.setCanceled(true);
    }

    /**
     * The dusk grade: while the scene has the camera, the world is multiplied down warm and dim, darker toward the
     * corners. Drawn over the world before the scene's light (the lit stones, the illusions, the sparks), so those
     * stay bright in the dim, as in the anime's alley. Only on the visitor's own screen.
     */
    static void grade(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || current == null) return;
        float w = current.hold(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (w <= 0.003f) return;
        Matrix4f proj = event.getProjectionMatrix();
        // the screen's corners in view space, a little in front of the eye
        float depth = 0.1f, sx = depth / proj.m00(), sy = depth / proj.m11();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int n = 30;
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            corner(b, i, j, n, sx, sy, depth, w);
            corner(b, i, j + 1, n, sx, sy, depth, w);
            corner(b, i + 1, j + 1, n, sx, sy, depth, w);
            corner(b, i + 1, j, n, sx, sy, depth, w);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** One corner of the grade's grid: warm and a little dim in the middle, falling to dark umber at the rim. */
    private static void corner(BufferBuilder b, int i, int j, int n, float sx, float sy, float depth, float w) {
        // well past the screen's edges, so a shake of the view or a changing projection never shows an edge
        float x = (i * 2f / n - 1) * 2.5f, y = (j * 2f / n - 1) * 2.5f;
        float d = Mth.clamp((Mth.sqrt(x * x * 0.8f + y * y) - 0.45f) / 0.95f, 0, 1);
        d = d * d * (3 - 2 * d);
        float r = Mth.lerp(d, 0.93f, 0.42f), g = Mth.lerp(d, 0.78f, 0.30f), bl = Mth.lerp(d, 0.62f, 0.26f);
        b.addVertex(x * sx, y * sy, -depth).setColor(Mth.lerp(w, 1, r), Mth.lerp(w, 1, g), Mth.lerp(w, 1, bl), 1f);
    }

    private static boolean holding() {
        return current != null && current.hold(0) > 0.2f;
    }

    static void hideHand(RenderHandEvent event) {
        if (holding()) event.setCanceled(true);
    }

    /** The keys are held while the scene runs; on the lit stones the visitor takes two small steps toward the Stranger. */
    static void holdPosition(MovementInputUpdateEvent event) {
        if (!holding() || event.getEntity() != current.visitor) return;
        var input = event.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
        Show show = current;
        if (show.ending >= 0) return;
        float t = show.time(0);
        Vec3 to = show.actor.position().subtract(show.visitor.position()).multiply(1, 0, 1);
        double dist = to.length();
        float push;
        if (t >= 8 && t < StrangerEntity.CALL_END + 10 && dist > APPROACH) {
            // called over: the visitor comes nearer, easing in, slowing as they arrive
            push = 0.5f * StrangerRenderer.smooth((t - 8) / 8) * (float) Mth.clamp((dist - APPROACH) / 1.2, 0, 1);
        } else {
            boolean stepping = t >= STEP1 && t < STEP1 + STEP_TICKS || t >= STEP2 && t < STEP2 + STEP_TICKS;
            if (!stepping || dist < 2.7) return;
            // a short, soft step: the push eases in and out over the step rather than starting at full
            float u = (t >= STEP2 ? t - STEP2 : t - STEP1) / STEP_TICKS;
            push = 0.55f * Mth.sin(Mth.clamp(u, 0, 1) * Mth.PI);
        }
        if (push < 0.02f) return;
        float face = show.visitor.getYRot() * Mth.DEG_TO_RAD;
        Vec3 dir = to.normalize();
        // world direction into the visitor's own forward and left
        double fwd = -Math.sin(face) * dir.x + Math.cos(face) * dir.z;
        double left = Math.cos(face) * dir.x + Math.sin(face) * dir.z;
        input.forwardImpulse = (float) (fwd * push);
        input.leftImpulse = (float) (left * push);
    }

    static void protectStage(InputEvent.InteractionKeyMappingTriggered event) {
        if (!holding()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    public record Look(float yaw, float pitch) {}

    /** Where the scene wants the eye to look at this moment, as (yaw, pitch). */
    private static float[] aim(Show show, Vec3 eye, float t, float partial) {
        Vec3 actor = show.actor.getPosition(partial);
        float k = StrangerRenderer.STATURE;
        Vec3 face = actor.add(0, 1.05 * k, 0);
        Vec3 target = face;
        // the carriage: the eyes drift up to it over his hand and go with it, loosely (most of the way there, never
        // swinging hard), while it loops and dissolves
        float fly = 0.65f * StrangerRenderer.smooth((t - StrangerEntity.CARRIAGE_AT - 2) / 16)
                * (1 - StrangerRenderer.smooth((t - StrangerEntity.SPRING_AT + 8) / 14));
        Vec3 carriage = StrangerMagic.carriageAt(show.actor, Math.min(t, StrangerEntity.CARRIAGE_AT + StrangerMagic.FLIGHT), partial);
        // the spring: down to the cobbles between them where it wells up, a little up its jet
        float spring = StrangerRenderer.smooth((t - StrangerEntity.SPRING_AT + 2) / 10)
                * (1 - StrangerRenderer.smooth((t - StrangerEntity.PATH_AT + 12) / 12));
        // the path: down at one's own feet and the stones in front, then up again as the book comes out
        float down = StrangerRenderer.smooth((t - StrangerEntity.PATH_AT + 2) / 10)
                * (1 - StrangerRenderer.smooth((t - StrangerEntity.MAGIC_END + 8) / 14));
        // the book held out: down a little to it, in the Stranger's hands
        float book = StrangerRenderer.smooth((t - StrangerEntity.FETCH_END + 10) / 10);
        Vec3 feet = show.visitor.getPosition(partial);
        Vec3 ahead = actor.subtract(feet).multiply(1, 0, 1);
        ahead = ahead.lengthSqr() > 1e-4 ? ahead.normalize() : Vec3.ZERO;
        Vec3 ground = feet.add(ahead.scale(0.9)).add(0, 0.05, 0);
        if (carriage != null) target = lerp(target, carriage, fly);
        target = lerp(target, StrangerMagic.springAt(show.actor, partial).add(0, 0.3, 0), spring);
        target = lerp(target, actor.add(0, 0.55 * k, 0), book);
        target = lerp(target, ground, down);
        Vec3 d = target.subtract(eye);
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        // the wind-up before looking down: a small lift of the eyes first
        pitch -= 4 * StrangerRenderer.hump(t, StrangerEntity.PATH_AT - 12, StrangerEntity.PATH_AT + 1);
        return new float[]{yaw, pitch};
    }

    /**
     * The lens, on springs too: it closes in a little as he calls ("You there."), opens wide while the carriage flies
     * over the alley, and leans in again for the stones at one's feet and for the book held out.
     */
    static void lens(ViewportEvent.ComputeFov event) {
        Show show = current;
        if (show == null || event.getCamera().getEntity() != show.visitor) return;
        float partial = (float) event.getPartialTick();
        float weight = show.hold(partial);
        if (weight <= 0.001f) return;
        float t = show.ending >= 0 ? show.lastTime : show.time(partial);
        float call = 0.12f * StrangerRenderer.spring((t - 1) / 14) * (1 - StrangerRenderer.smooth((t - StrangerEntity.CALL_END - 4) / 18));
        float wide = 0.06f * StrangerRenderer.smooth((t - StrangerEntity.CARRIAGE_AT - 4) / 30)
                * (1 - StrangerRenderer.smooth((t - StrangerEntity.SPRING_AT + 4) / 16));
        float near = 0.06f * StrangerRenderer.smooth((t - StrangerEntity.PATH_AT) / 14) * (1 - StrangerRenderer.smooth((t - StrangerEntity.MAGIC_END) / 12))
                + 0.07f * StrangerRenderer.spring((t - StrangerEntity.FETCH_END + 4) / 16);
        event.setFOV(event.getFOV() * (1 + weight * (wide - call - near)));
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float w) {
        return a.add(b.subtract(a).scale(w));
    }

    /** The directed look, on a damped spring: it trails the aim a little and swings just past it before settling. */
    public static Look camera(Entity entity, Vec3 eye, float yaw, float pitch, float partial) {
        Show show = current;
        if (show == null || entity != show.visitor) return null;
        float weight = show.hold(partial);
        float t = show.time(partial);
        float[] want = aim(show, eye, show.ending >= 0 ? show.lastTime : t, partial);
        float clock = (show.visitor.tickCount + partial);
        if (Float.isNaN(show.clock)) {
            show.yaw = yaw;
            show.pitch = pitch;
            show.vyaw = show.vpitch = 0;
        } else {
            float dt = Mth.clamp((clock - show.clock) / 20f, 0, 0.1f);
            // stiffness 34/s², damped to 0.72 of critical: a little lag and one gentle overshoot; softer and calmer
            // while the eyes follow the carriage, so they drift after it rather than pan
            float follow = StrangerRenderer.smooth((t - StrangerEntity.CARRIAGE_AT) / 10)
                    * (1 - StrangerRenderer.smooth((t - StrangerEntity.SPRING_AT + 4) / 10));
            float k = 34 - 20 * follow, c = 2 * Mth.sqrt(k) * (0.72f + 0.2f * follow);
            float ey = Mth.wrapDegrees(want[0] - show.yaw), ep = want[1] - show.pitch;
            for (int i = 0; i < 4; i++) {
                float h = dt / 4;
                show.vyaw += (k * ey - c * show.vyaw) * h;
                show.vpitch += (k * ep - c * show.vpitch) * h;
                show.yaw += show.vyaw * h;
                show.pitch += show.vpitch * h;
                ey = Mth.wrapDegrees(want[0] - show.yaw);
                ep = want[1] - show.pitch;
            }
        }
        show.clock = clock;
        if (weight <= 0.001f) return null;
        return new Look(yaw + Mth.wrapDegrees(show.yaw - yaw) * weight, Mth.lerp(weight, pitch, show.pitch));
    }
}
