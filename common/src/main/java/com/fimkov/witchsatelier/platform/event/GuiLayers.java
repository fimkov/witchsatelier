package com.fimkov.witchsatelier.platform.event;

import net.minecraft.resources.ResourceLocation;

/** Those of the game's own layers the mod knows by name. */
public final class GuiLayers {
    private GuiLayers() {}

    public static final ResourceLocation CAMERA_OVERLAYS = ResourceLocation.withDefaultNamespace("camera_overlays"),
            CROSSHAIR = ResourceLocation.withDefaultNamespace("crosshair"),
            OVERLAY_MESSAGE = ResourceLocation.withDefaultNamespace("overlay_message"),
            CHAT = ResourceLocation.withDefaultNamespace("chat");
}
