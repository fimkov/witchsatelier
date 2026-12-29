package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.GuiLayers;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;

/** The layers of the screen between which the mod draws its own. */
@Mixin(Gui.class)
abstract class GuiMixin {
    @WrapMethod(method = "render")
    private void witchsatelier$gui(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        if (FabricEvents.tell(new RenderGuiEvent.Pre(g, delta)).isCanceled()) return;
        game.call(g, delta);
        com.fimkov.witchsatelier.fabric.ScreenLayers.top(g, delta);
        FabricEvents.tell(new RenderGuiEvent.Post(g, delta));
    }

    @WrapMethod(method = "renderCameraOverlays")
    private void witchsatelier$renderCameraOverlays(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(GuiLayers.CAMERA_OVERLAYS, g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderCrosshair")
    private void witchsatelier$renderCrosshair(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(GuiLayers.CROSSHAIR, g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderOverlayMessage")
    private void witchsatelier$renderOverlayMessage(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(GuiLayers.OVERLAY_MESSAGE, g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderChat")
    private void witchsatelier$renderChat(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(GuiLayers.CHAT, g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderHotbarAndDecorations")
    private void witchsatelier$renderHotbarAndDecorations(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(ResourceLocation.withDefaultNamespace("hotbar"), g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderExperienceLevel")
    private void witchsatelier$renderExperienceLevel(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(ResourceLocation.withDefaultNamespace("experience_level"), g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderEffects")
    private void witchsatelier$renderEffects(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(ResourceLocation.withDefaultNamespace("effects"), g, delta, () -> game.call(g, delta));
    }

    @WrapMethod(method = "renderTitle")
    private void witchsatelier$renderTitle(GuiGraphics g, DeltaTracker delta, Operation<Void> game) {
        com.fimkov.witchsatelier.fabric.ScreenLayers.draw(ResourceLocation.withDefaultNamespace("title"), g, delta, () -> game.call(g, delta));
    }
}
