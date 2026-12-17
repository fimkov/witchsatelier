package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Copying a plate's glyph onto a blank plate, as the Glyph Press does (Create compat). The copy is what a hand
 * drawing the same strokes would have left: the same pages, each stroke in the ink the press is loaded with, and it
 * costs the ink those strokes would have cost a pen.
 */
public final class GlyphStamp {
    private GlyphStamp() {}

    /** Ink units drawing these strokes on a plate with a pen would cost (the same sum the page screen charges). */
    public static int inkCost(GlyphPages gp) {
        int cost = 0;
        for (Page p : gp.pages())
            for (PageStroke s : p.strokes())
                cost += Math.max(1, (int) Math.ceil(s.length() * PageKind.PLATE.scale * GlyphService.INK_PER_BLOCK));
        return cost;
    }

    public static boolean hasInk(GlyphPages gp) {
        for (Page p : gp.pages()) if (!p.isEmpty()) return true;
        return false;
    }

    /** The same strokes laid down in {@code ink}; unchanged (the same object) when every stroke already is. */
    public static GlyphPages inked(GlyphPages gp, InkType ink) {
        boolean same = true;
        for (Page p : gp.pages()) for (PageStroke s : p.strokes()) same &= s.ink() == ink;
        if (same) return gp;
        List<Page> pages = new ArrayList<>(gp.pages().size());
        for (Page p : gp.pages()) {
            List<PageStroke> strokes = new ArrayList<>(p.strokes().size());
            for (PageStroke s : p.strokes()) strokes.add(new PageStroke(s.pts().clone(), ink, s.width()));
            pages.add(new Page(List.copyOf(strokes), p.version()));
        }
        return new GlyphPages(List.copyOf(pages), gp.current());
    }

    /** Inks a press accepts: bottled inks, but not blood, which is drawn from a witch and not poured into machines. */
    public static boolean pressable(InkType ink) {
        return ink.bottled && ink != InkType.BLOOD;
    }

    public static boolean isPlate(ItemStack stack) {
        return stack.is(ModItems.GLYPH_PLATE.get());
    }

    /** A plate with a glyph on it, fit to be a template. */
    public static boolean isTemplate(ItemStack stack) {
        GlyphPages gp = isPlate(stack) ? stack.get(ModComponents.GLYPH_PAGES.get()) : null;
        return gp != null && hasInk(gp);
    }

    /** A plate with nothing drawn on it yet. */
    public static boolean isBlank(ItemStack stack) {
        if (!isPlate(stack)) return false;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        return gp == null || !hasInk(gp);
    }

    /** What stamping one plate off {@code template} costs, or -1 when it is not a template. */
    public static int costOf(ItemStack template) {
        return isTemplate(template) ? inkCost(template.get(ModComponents.GLYPH_PAGES.get())) : -1;
    }

    /** One plate off {@code blank} with the template's glyph stamped on in {@code ink}, marked as a drawn plate is. */
    public static ItemStack stamp(ItemStack template, ItemStack blank, InkType ink) {
        ItemStack out = blank.copyWithCount(1);
        out.set(ModComponents.GLYPH_PAGES.get(), inked(template.get(ModComponents.GLYPH_PAGES.get()), ink));
        out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return out;
    }
}
