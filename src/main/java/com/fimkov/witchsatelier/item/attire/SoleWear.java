package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Flight wears the glyph on the soles, never the shoes: each minute of soaring is one step of wear, the ink fades as
 * it wears, and after {@link #MAX} steps (four hours aloft) the glyph is worn off the soles and the flight ends. Soles
 * wiped clean start fresh.
 */
public final class SoleWear {
    private SoleWear() {}

    /** Minutes of soaring a sole glyph lasts. */
    public static final int MAX = 240;

    public static int of(ItemStack boots) {
        Integer w = boots.get(ModComponents.SOLE_WEAR.get());
        return w == null ? 0 : Math.max(0, w);
    }

    /** How far the glyph has faded, 0 (fresh) to 1 (about to wear off). */
    public static double fade(ItemStack boots) {
        return Math.min(1, of(boots) / (double) MAX);
    }

    /** One more step of wear; at the last step the glyph is worn off the soles. Server side. */
    public static void wear(ItemStack boots) {
        if (boots.isEmpty() || PageKind.of(boots) != PageKind.BOOTS || !boots.has(ModComponents.GLYPH_PAGES.get())) return;
        int w = of(boots) + 1;
        if (w >= MAX) {
            boots.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(com.fimkov.witchsatelier.glyph.page.GlyphPages.Page.EMPTY), 0));
            boots.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
            boots.remove(ModComponents.SOLE_WEAR.get());
        } else {
            boots.set(ModComponents.SOLE_WEAR.get(), w);
        }
    }

    /** Soles wiped clean start fresh. */
    public static void reset(ItemStack boots) {
        boots.remove(ModComponents.SOLE_WEAR.get());
    }
}
