package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;

/** What NeoForge lets a dimension look like besides. */
public interface DimensionEffectsExtra {
    /** True when it draws its own rain, or none. */
    default boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture light, double x, double y, double z) { return false; }

    default boolean tickRain(ClientLevel level, int ticks, Camera camera) { return false; }

    default void adjustLightmapColors(ClientLevel level, float partialTicks, float skyDarken, float redFlicker, float skyLight, int block, int sky, Vector3f out) {}
}
