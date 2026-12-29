package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;

/** The game has drawn one more part of the world. */
public record RenderLevelStageEvent(Stage stage, PoseStack poseStack, Matrix4f modelViewMatrix, Matrix4f projectionMatrix,
                                    DeltaTracker partialTick, Camera camera, Frustum frustum) {
    public enum Stage {
        AFTER_SKY, AFTER_ENTITIES, AFTER_BLOCK_ENTITIES, AFTER_TRANSLUCENT_BLOCKS, AFTER_PARTICLES, AFTER_WEATHER, AFTER_LEVEL
    }

    public Stage getStage() { return stage; }

    public PoseStack getPoseStack() { return poseStack; }

    public Matrix4f getModelViewMatrix() { return modelViewMatrix; }

    public Matrix4f getProjectionMatrix() { return projectionMatrix; }

    public DeltaTracker getPartialTick() { return partialTick; }

    public Camera getCamera() { return camera; }

    public Frustum getFrustum() { return frustum; }
}
