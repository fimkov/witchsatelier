package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.world.item.ItemStack;

/**
 * Use wears the glyph drawn on armour or a weapon, never the piece itself, as flight wears the sylph soles
 * ({@link SoleWear}): a weapon's glyph lasts {@link #WEAPON} firings, a worn piece's {@link #WORN} steps, one for each
 * minute its spell runs and one for each time it fires. Rain adds steps (see {@link GearGlyphs}). The ink fades as it
 * wears, and at the last step the glyph is worn off; a glyph wiped clean or drawn anew starts fresh.
 */
public final class GearWear {
    private GearWear() {}

    public static final int WEAPON = 120, WORN = 240;

    public static int max(PageKind kind) {
        return kind == PageKind.BLADE ? WEAPON : WORN;
    }

    public static int of(ItemStack stack) {
        Integer w = stack.get(ModComponents.GEAR_WEAR.get());
        return w == null ? 0 : Math.max(0, w);
    }

    /** How far the glyph has faded, 0 (fresh) to 1 (about to wear off). */
    public static double fade(ItemStack stack) {
        PageKind kind = PageKind.of(stack);
        if (kind == null || !kind.gear()) return 0;
        return Math.min(1, of(stack) / (double) max(kind));
    }

    /** Steps more of wear; at the last the glyph is worn off. Server side. Whether the glyph is still there after. */
    public static boolean wear(ItemStack stack, int steps) {
        PageKind kind = PageKind.of(stack);
        if (stack.isEmpty() || kind == null || !kind.gear() || !stack.has(ModComponents.GLYPH_PAGES.get())) return false;
        int w = of(stack) + steps;
        if (w >= max(kind)) {
            stack.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1));
            stack.remove(ModComponents.GEAR_WEAR.get());
            return false;
        }
        stack.set(ModComponents.GEAR_WEAR.get(), w);
        return true;
    }

    public static void reset(ItemStack stack) {
        stack.remove(ModComponents.GEAR_WEAR.get());
    }
}
