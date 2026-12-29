package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class ClientKeys {
    public static final KeyMapping CLOSE_RING = new KeyMapping("key.witchsatelier.close_ring",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.witchsatelier");
    /** Opens the palm quire's quick spell menu while a quire is held; middle mouse, where pick-block waits for it. */
    public static final KeyMapping QUIRE_MENU = new KeyMapping("key.witchsatelier.quire_menu",
            InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "key.categories.witchsatelier");

    /** Creative mode only: opens the glyph picker with a pen in hand, or puts a picked glyph away (see {@link BlockStamp}). */
    public static final KeyMapping GLYPH_PICKER = new KeyMapping("key.witchsatelier.glyph_picker",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.witchsatelier");

    private ClientKeys() {}

    static void register(RegisterKeyMappingsEvent e) {
        e.register(CLOSE_RING);
        e.register(QUIRE_MENU);
        e.register(GLYPH_PICKER);
    }

    private static boolean jumpWasDown;
    private static int sinceJump = 100;

    static void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        while (CLOSE_RING.consumeClick()) {
            if (mc.player != null) PacketDistributor.sendToServer(new Payloads.QuickClose());
        }

        while (GLYPH_PICKER.consumeClick()) BlockStamp.key();

        while (QUIRE_MENU.consumeClick()) {
            InteractionHand quire = QuireMenuScreen.quireHand();
            if (quire != null && mc.screen == null) mc.setScreen(new QuireMenuScreen(quire));
        }

        boolean down = mc.screen == null && mc.options.keyJump.isDown();
        sinceJump++;
        if (down && !jumpWasDown) {
            if (sinceJump <= 7 && mc.player != null && !mc.player.getAbilities().mayfly && hasBootsGlyph(mc.player)) {
                PacketDistributor.sendToServer(new Payloads.BootsJoin());
                sinceJump = 100;
            } else {
                sinceJump = 0;
            }
        }
        jumpWasDown = down;
    }

    /** With a palm quire in hand, the quire menu's key is the quire's: pick-block on the same key waits. */
    static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        if (!e.isPickBlock() || QuireMenuScreen.quireHand() == null) return;
        if (!QUIRE_MENU.getKey().equals(Minecraft.getInstance().options.keyPickItem.getKey())) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    private static boolean hasBootsGlyph(LocalPlayer p) {
        var boots = p.getItemBySlot(EquipmentSlot.FEET);
        return PageKind.of(boots) == PageKind.BOOTS
                && boots.has(ModComponents.GLYPH_PAGES.get());
    }
}
