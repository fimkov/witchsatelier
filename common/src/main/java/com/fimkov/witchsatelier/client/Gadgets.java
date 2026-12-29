package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.ItemLook;
import com.fimkov.witchsatelier.platform.event.EntityRenderersEvent;
import com.fimkov.witchsatelier.platform.event.ModelEvent;
import com.fimkov.witchsatelier.platform.event.RegisterItemLooksEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;

/**
 * The client side of the small made things: the Vapor Bubble's two saucers (see {@link VaporBubble}), the Light Tracer
 * Bangle on the wrist and the Glyph Plate's lifting sheet.
 */
public final class Gadgets {
    private Gadgets() {}

    public static void register() {
        Events.on(ModelEvent.RegisterAdditional.class, e -> {
            VaporBubble.registerAdditional(e);
            GlyphPlateModels.registerAdditional(e);
        });
        Events.on(ModelEvent.ModifyBakingResult.class, GlyphPlateModels::wrap);
        Events.on(RegisterItemLooksEvent.class, e -> e.registerItem(new ItemLook() {
            private VaporBubbleRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new VaporBubbleRenderer();
                return renderer;
            }
        }, ModItems.VAPOR_BUBBLE.get()));
        Events.on(RenderHandEvent.class, BangleHands::onRenderHand);
        Events.on(RenderHandEvent.class, VaporHands::onRenderHand);
        Events.on(RenderLevelStageEvent.class, VaporStream::onRenderLevel);
        Events.on(EntityRenderersEvent.AddLayers.class, e -> {
            for (var skin : e.getSkins())
                if (e.getSkin(skin) instanceof PlayerRenderer pr) pr.addLayer(new VaporLayer(pr));
        });
    }
}
