package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;

public final class ViewportEvent {
    private ViewportEvent() {}

    public static final class ComputeCameraAngles {
        private final Camera camera;
        private final double partialTick;
        private float yaw;
        private float pitch;
        private float roll;

        public ComputeCameraAngles(Camera camera, double partialTick, float yaw, float pitch, float roll) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.yaw = yaw;
            this.pitch = pitch;
            this.roll = roll;
        }

        public Camera getCamera() { return camera; }

        public double getPartialTick() { return partialTick; }

        public float getYaw() { return yaw; }

        public void setYaw(float yaw) { this.yaw = yaw; }

        public float getPitch() { return pitch; }

        public void setPitch(float pitch) { this.pitch = pitch; }

        public float getRoll() { return roll; }

        public void setRoll(float roll) { this.roll = roll; }
    }

    public static final class ComputeFogColor {
        private final Camera camera;
        private final double partialTick;
        private float red;
        private float green;
        private float blue;

        public ComputeFogColor(Camera camera, double partialTick, float red, float green, float blue) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        public Camera getCamera() { return camera; }

        public double getPartialTick() { return partialTick; }

        public float getRed() { return red; }

        public void setRed(float red) { this.red = red; }

        public float getGreen() { return green; }

        public void setGreen(float green) { this.green = green; }

        public float getBlue() { return blue; }

        public void setBlue(float blue) { this.blue = blue; }
    }

    public static final class ComputeFov {
        private final Camera camera;
        private final double partialTick;
        private double fov;

        public ComputeFov(Camera camera, double partialTick, double fov) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.fov = fov;
        }

        public Camera getCamera() { return camera; }

        public double getPartialTick() { return partialTick; }

        public double getFOV() { return fov; }

        public void setFOV(double fov) { this.fov = fov; }
    }

    public static final class RenderFog extends CancellableEvent {
        private final Camera camera;
        private final double partialTick;
        private final FogRenderer.FogMode mode;
        private final FogType type;
        private FogShape fogShape;
        private float nearPlaneDistance;
        private float farPlaneDistance;

        public RenderFog(Camera camera, double partialTick, FogRenderer.FogMode mode, FogType type, FogShape fogShape, float nearPlaneDistance, float farPlaneDistance) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.mode = mode;
            this.type = type;
            this.fogShape = fogShape;
            this.nearPlaneDistance = nearPlaneDistance;
            this.farPlaneDistance = farPlaneDistance;
        }

        public Camera getCamera() { return camera; }

        public double getPartialTick() { return partialTick; }

        public FogRenderer.FogMode getMode() { return mode; }

        /** What the camera is in. */
        public FogType getType() { return type; }

        public FogShape getFogShape() { return fogShape; }

        public void setFogShape(FogShape fogShape) { this.fogShape = fogShape; }

        public float getNearPlaneDistance() { return nearPlaneDistance; }

        public void setNearPlaneDistance(float nearPlaneDistance) { this.nearPlaneDistance = nearPlaneDistance; }

        public float getFarPlaneDistance() { return farPlaneDistance; }

        public void setFarPlaneDistance(float farPlaneDistance) { this.farPlaneDistance = farPlaneDistance; }
    }
}
