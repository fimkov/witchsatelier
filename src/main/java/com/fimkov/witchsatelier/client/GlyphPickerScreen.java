package com.fimkov.witchsatelier.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The creative glyph picker over the world, opened by its key with a pen in hand: the same slip as on a page screen.
 * Picking a glyph closes it and leaves the glyph on the pen, to be stamped on the block looked at (see {@link BlockStamp}).
 */
public class GlyphPickerScreen extends Screen {
    public GlyphPickerScreen() {
        super(Component.translatable("key.witchsatelier.glyph_picker"));
    }

    @Override
    protected void init() {
        GlyphPicker.open = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the world stays in view, only a little dimmed behind the slip
        g.fillGradient(0, 0, width, height, 0x30000000, 0x50000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        GlyphPicker.render(g, font, mouseX, mouseY, height);
        if (!GlyphPicker.available()) onClose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        boolean took = GlyphPicker.click(x, y, button);
        // a glyph picked, or the slip folded by its tab: back to the world
        if (!GlyphPicker.open) onClose();
        return took || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        return GlyphPicker.scroll(x, y, sy) || super.mouseScrolled(x, y, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientKeys.GLYPH_PICKER.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        GlyphPicker.open = false;
        if (GlyphPicker.chosen() != null) BlockStamp.armed();
    }
}
