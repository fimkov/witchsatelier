package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * A loose page (a sheet of paper or a crumpled page) keeps the spell of its closed glyph going for as long as the glyph
 * on it stays whole, the way a Glyph Plate does: in the hand while it is held, on the ground while it lies there (see
 * {@link DroppedPages}). Only spells that fit on a plate hold on a page; the rest go off once and use the page up.
 */
public final class HeldPages {
    private HeldPages() {}

    /** What becomes of a page when the ring on it closes. */
    public enum Outcome {
        /** The page stays and holds its spell while its glyph is whole. */
        HOLD,
        /** The spell goes off once and the page is used up. */
        BURN,
        /** The spell goes off once, the quire's page is wiped clean and turned. */
        TURN
    }

    /** Whether this kind of page is a loose sheet that can hold a spell. */
    public static boolean loose(PageKind kind) {
        return kind == PageKind.PAPER || kind == PageKind.TORN_PAGE;
    }

    /** What closing the ring does to a page of this kind, given whether its spell lasts while its glyph is whole. */
    public static Outcome outcome(PageKind kind, boolean lasting) {
        if (!loose(kind)) return Outcome.TURN;
        return lasting ? Outcome.HOLD : Outcome.BURN;
    }

    /** The glyph drawn on a loose page, or null for anything else or a blank page. */
    public static Page pageOf(ItemStack stack) {
        if (stack.isEmpty() || !loose(PageKind.of(stack))) return null;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty()) return null;
        return gp.page(0);
    }

    /** Whether {@code who} holds, in either hand, a loose page with exactly this drawing on it. */
    public static boolean holds(LivingEntity who, Page page) {
        return page != null && (page.equals(pageOf(who.getMainHandItem())) || page.equals(pageOf(who.getOffhandItem())));
    }

    /** The spell {@code caster} already holds from a page with this drawing, or null. */
    public static ActiveSpell running(ServerLevel level, UUID caster, Page page) {
        if (caster == null || page == null) return null;
        for (ActiveSpell s : GlyphService.activeSpells(level)) {
            if (!s.stopped() && caster.equals(s.caster) && page.equals(s.heldPage)) return s;
        }
        return null;
    }
}
