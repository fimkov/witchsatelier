package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The client side of the small made things: the Vapor Bubble's trays, the Light Tracer Bangle on the wrist and the
 * Glyph Plate's lifting sheet. Each has a few looks; the item models pick theirs through the {@code look} property.
 */
public final class Gadgets {
    private Gadgets() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional e) -> {
            VaporBubbleRenderer.registerAdditional(e);
            PlateLooks.registerAdditional(e);
        });
        modBus.addListener(PlateLooks::wrap);
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> {
            ResourceLocation look = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "look");
            ItemProperties.register(ModItems.VAPOR_BUBBLE.get(), look, (s, l, en, seed) -> VaporBubbleRenderer.look);
            ItemProperties.register(ModItems.LIGHT_TRACER_BANGLE.get(), look, (s, l, en, seed) -> BangleHands.look);
            ItemProperties.register(ModItems.GLYPH_PLATE.get(), look, (s, l, en, seed) -> PlateLooks.look);
        }));
        modBus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(new IClientItemExtensions() {
            private VaporBubbleRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new VaporBubbleRenderer();
                return renderer;
            }
        }, ModItems.VAPOR_BUBBLE.get()));
        NeoForge.EVENT_BUS.addListener(BangleHands::onRenderHand);
    }
}
