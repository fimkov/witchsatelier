package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * A loose page (a sheet of paper or a crumpled page) keeps the spell of its closed glyph going for as long as the glyph
 * on it stays whole, the way a Glyph Plate does: in the hand while it is held, on the ground while it lies there (see
 * {@link DroppedPages}). A palm quire's page holds its spell the same way while the quire is in a hand and open at
 * that page (only in the hand: a quire on the ground keeps its spells shut). Only spells that fit on a plate hold on a
 * page; the rest go off once and use the page up (a quire's page is wiped and the quire turns to the next).
 * <p>
 * A page whose ring was closed and held its spell keeps a mark of its glyph ({@link ModComponents#CLOSED_GLYPHS}), so
 * when it comes back into the hand with the glyph unchanged the spell wakes by itself (see {@link PageWake}).
 */
public final class HeldPages {
    private HeldPages() {}

    /** What becomes of a page when the ring on it closes. */
    public enum Outcome {
        /** The page stays and holds its spell while its glyph is whole. */
        HOLD,
        /** The spell goes off once and the page is used up. */
        BURN,
        /** The spell goes off once, the quire's page is wiped clean and the quire turns to the next. */
        TURN,
        /**
         * The spell goes off once and the page stays as it is: closing its ring again (V) fires it again, after a
         * short breath ({@link #REFIRE_TICKS}), for as long as the glyph is whole. A volley drawn for a fight.
         */
        KEEP
    }

    /** How soon a kept page fires again. */
    public static final int REFIRE_TICKS = 20;

    /** Whether this kind of page is a loose sheet that can hold a spell. */
    public static boolean loose(PageKind kind) {
        return kind == PageKind.PAPER || kind == PageKind.TORN_PAGE;
    }

    /** Whether a page of this kind can hold a spell in the hand: a loose sheet, or the open page of a palm quire. */
    public static boolean holding(PageKind kind) {
        return loose(kind) || kind == PageKind.PALM_QUIRE;
    }

    /** What closing the ring does to a page of this kind, given whether its spell lasts while its glyph is whole. */
    public static Outcome outcome(PageKind kind, boolean lasting) {
        return outcome(kind, lasting, false);
    }

    /**
     * As {@link #outcome(PageKind, boolean)}; {@code again}: a spell that goes off once but may be fired again from the
     * same page (volleys and other attacks), which a page in the hand keeps instead of spending.
     */
    public static Outcome outcome(PageKind kind, boolean lasting, boolean again) {
        if (lasting && holding(kind)) return Outcome.HOLD;
        if (again && holding(kind)) return Outcome.KEEP;
        return loose(kind) ? Outcome.BURN : Outcome.TURN;
    }

    /** The glyph drawn on a loose page, or null for anything else or a blank page. */
    public static Page pageOf(ItemStack stack) {
        if (stack.isEmpty() || !loose(PageKind.of(stack))) return null;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty()) return null;
        return gp.page(0);
    }

    /** The glyph on the page a stack in the hand shows: a loose page's, or the page a palm quire is open at; else null. */
    public static Page shownOf(ItemStack stack) {
        if (stack.isEmpty() || PageKind.of(stack) != PageKind.PALM_QUIRE) return pageOf(stack);
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty()) return null;
        Page open = gp.page(gp.current());
        return open.isEmpty() ? null : open;
    }

    /** Whether {@code who} holds, in either hand, a loose page or a quire open at a page with exactly this drawing on it. */
    public static boolean holds(LivingEntity who, Page page) {
        return page != null && (page.equals(shownOf(who.getMainHandItem())) || page.equals(shownOf(who.getOffhandItem())));
    }

    /** The spell {@code caster} already holds from a page with this drawing, or null. */
    public static ActiveSpell running(ServerLevel level, UUID caster, Page page) {
        if (caster == null || page == null) return null;
        for (ActiveSpell s : GlyphService.activeSpells(level)) {
            if (!s.stopped() && caster.equals(s.caster) && page.equals(s.heldPage)) return s;
        }
        return null;
    }

    /**
     * A mark of a page's drawing that stays the same across restarts (unlike {@link Page#hashCode}, whose ink is an
     * enum): every point's exact bits and every stroke's ink by name.
     */
    public static int mark(Page page) {
        int h = 1;
        for (GlyphPages.PageStroke s : page.strokes()) {
            h = 31 * h + Arrays.hashCode(s.pts());
            h = 31 * h + s.ink().name().hashCode();
        }
        return h;
    }

    /** Whether the ring of this drawing on the stack was closed and held its spell, the glyph unchanged since. */
    public static boolean closed(ItemStack stack, Page page) {
        List<Integer> marks = stack.get(ModComponents.CLOSED_GLYPHS.get());
        return marks != null && page != null && !page.isEmpty() && marks.contains(mark(page));
    }

    /** Remembers on the stack that the ring of this drawing was closed and holds its spell. */
    public static void markClosed(ItemStack stack, Page page) {
        if (page == null || page.isEmpty() || closed(stack, page)) return;
        List<Integer> marks = new ArrayList<>(stack.getOrDefault(ModComponents.CLOSED_GLYPHS.get(), List.of()));
        marks.add(mark(page));
        stack.set(ModComponents.CLOSED_GLYPHS.get(), List.copyOf(marks));
    }

    /** Forgets the marks of drawings no longer on the stack's pages: a glyph rubbed out or changed must be closed anew. */
    public static void prune(ItemStack stack, GlyphPages gp) {
        List<Integer> marks = stack.get(ModComponents.CLOSED_GLYPHS.get());
        if (marks == null) return;
        List<Integer> still = new ArrayList<>();
        if (gp != null) for (Page p : gp.pages()) {
            if (p.isEmpty()) continue;
            int m = mark(p);
            if (marks.contains(m) && !still.contains(m)) still.add(m);
        }
        if (still.isEmpty()) stack.remove(ModComponents.CLOSED_GLYPHS.get());
        else if (still.size() != marks.size()) stack.set(ModComponents.CLOSED_GLYPHS.get(), List.copyOf(still));
    }
}
