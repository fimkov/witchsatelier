package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Copying a plate's glyph onto a blank plate, as the Glyph Press does (Create compat). The copy is what a hand
 * drawing the same strokes would have left: the same pages, each stroke in the ink the press is loaded with, and it
 * costs the ink those strokes would have cost a pen.
 * <p>
 * Also the creative stamp: a player in creative mode picks a grimoire glyph and has its clean strokes laid where they
 * point, on a page, a sheet or the world, to build an atelier map without drawing every circle by hand. The strokes go
 * down the same way drawn ones do (the pen, its ink, the page's checks) and are read as drawn glyphs are.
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

    // ---- the creative stamp ----------------------------------------------------------------------------------------

    /** How large a stamp may be: on a page, against the grimoire's own size; in the world, blocks per glyph unit. */
    public static final double PAGE_SCALE_MIN = 0.15, PAGE_SCALE_MAX = 1.2, BLOCK_SCALE_MIN = 0.5, BLOCK_SCALE_MAX = 8;
    /** The least time between two stamps, in ticks. */
    static final int STAMP_TICKS = 4;
    private static final Map<UUID, Long> LAST_STAMP = new HashMap<>();

    /** Only a player in creative mode stamps glyphs. */
    public static boolean mayStamp(ServerPlayer player) {
        return player.gameMode.isCreative();
    }

    /** Every glyph a stamp can lay: the grimoire's spells, then the forbidden library. */
    public static List<GlyphLibrary.Recipe> stampable() {
        List<GlyphLibrary.Recipe> all = new ArrayList<>(GlyphLibrary.ALL);
        all.addAll(GlyphLibrary.FORBIDDEN);
        return List.copyOf(all);
    }

    /**
     * The recipe's clean strokes (as a fresh grimoire page draws them) moved to ({@code x}, {@code y}), grown {@code scale}
     * times and turned so the glyph's top points {@code turn} radians from the x axis (pi/2 keeps it upright).
     */
    public static List<float[]> placed(GlyphLibrary.Recipe recipe, double x, double y, double scale, double turn) {
        return placed(recipe, x, y, scale, turn, false);
    }

    /** The gap an open stamp leaves in its outer ring, in degrees, and where it sits (low on the right, where a hand ends a ring). */
    public static final double OPEN_GAP_DEG = 40, OPEN_GAP_AT_DEG = 300;

    /**
     * As above; when {@code open}, the outer ring is left unclosed by a short gap, so the stamp lies inert until a
     * hand closes it with one stroke, as a grimoire page's glyph does.
     */
    public static List<float[]> placed(GlyphLibrary.Recipe recipe, double x, double y, double scale, double turn, boolean open) {
        double rot = turn - Math.PI / 2, c = Math.cos(rot) * scale, s = Math.sin(rot) * scale;
        List<float[]> out = new ArrayList<>();
        List<PageStroke> all = clean(recipe).strokes();
        for (int k = 0; k < all.size(); k++) {
            PageStroke st = all.get(k);
            float[] p = k == 0 && open ? opened(st.pts()) : st.pts(), q = new float[p.length];
            for (int i = 0; i + 1 < p.length; i += 2) {
                q[i] = (float) (x + p[i] * c - p[i + 1] * s);
                q[i + 1] = (float) (y + p[i] * s + p[i + 1] * c);
            }
            out.add(q);
        }
        return out;
    }

    /** The outer ring with its gap cut out, its points running from the far side of the gap round to the near side. */
    static float[] opened(float[] ring) {
        int n = ring.length / 2;
        boolean[] keep = new boolean[n];
        int first = -1;
        for (int i = 0; i < n; i++) {
            double a = Math.toDegrees(Math.atan2(ring[i * 2 + 1], ring[i * 2]));
            double d = Math.abs(((a - OPEN_GAP_AT_DEG) % 360 + 540) % 360 - 180);
            keep[i] = d > OPEN_GAP_DEG / 2;
            if (!keep[i] && first < 0) first = i;
        }
        if (first < 0) return ring;
        // start just past the gap and go once round, skipping the gap (and the ring's closing point, which repeats the first)
        int start = first;
        while (!keep[start % n]) start++;
        float[] out = new float[n * 2];
        int m = 0;
        for (int j = 0; j < n; j++) {
            int i = (start + j) % n;
            if (!keep[i]) continue;
            out[m++] = ring[i * 2];
            out[m++] = ring[i * 2 + 1];
        }
        return java.util.Arrays.copyOf(out, m);
    }

    private static final Map<String, Page> CLEAN = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The recipe drawn as a grimoire draws it, by the steadiest of a few hands: of the first drawings, the one that reads
     * as the recipe at the most of the sizes a stamp is commonly made (full and half a page, a wall's two and four blocks), so a
     * stamp is read as its glyph and never as a near neighbour.
     */
    static Page clean(GlyphLibrary.Recipe recipe) {
        return CLEAN.computeIfAbsent(recipe.name(), k -> {
            Page best = null;
            int bestScore = -1;
            for (int seed = 0; seed < 32 && bestScore < 4; seed++) {
                Page pg = GlyphLibrary.draw(recipe, net.minecraft.util.RandomSource.create(recipe.name().hashCode() + seed * 7919L), false, InkType.LASTING);
                int score = 0;
                for (double[] at : new double[][]{{1, PageService.PAGE_INK}, {0.5, PageService.PAGE_INK}, {2, GlyphService.INK_WIDTH}, {4, GlyphService.INK_WIDTH}}) {
                    List<List<com.fimkov.witchsatelier.glyph.recognize.Pt>> pts = new ArrayList<>();
                    for (PageStroke st : pg.strokes()) {
                        List<com.fimkov.witchsatelier.glyph.recognize.Pt> q = new ArrayList<>();
                        float[] f = st.pts();
                        for (int i = 0; i + 1 < f.length; i += 2) q.add(new com.fimkov.witchsatelier.glyph.recognize.Pt(f[i] * at[0], f[i + 1] * at[0]));
                        pts.add(q);
                    }
                    var g = com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer.analyze(pts, at[1], com.fimkov.witchsatelier.glyph.recognize.Templates.CURRENT);
                    if (g.closed() && GlyphLibrary.readsAs(recipe, g)) score++;
                }
                if (score > bestScore) { best = pg; bestScore = score; }
            }
            return best;
        });
    }

    private static boolean ready(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_STAMP.get(player.getUUID());
        if (last != null && now >= last && now - last < STAMP_TICKS) return false;
        LAST_STAMP.put(player.getUUID(), now);
        return true;
    }

    public static void forgetPlayer(UUID who) {
        LAST_STAMP.remove(who);
    }

    /**
     * A stamp on the page held in {@code hand} (or the Drawing Sheet at {@code sheet}), centred at ({@code x}, {@code y})
     * in page units. Refused for a player out of creative mode, an unknown glyph or a size out of bounds.
     */
    public static boolean stampPage(ServerPlayer player, InteractionHand hand, int page, BlockPos sheet, String glyph,
                                    float x, float y, float scale, int width) {
        return stampPage(player, hand, page, sheet, glyph, x, y, scale, (float) (Math.PI / 2), width, false);
    }

    /** A stamp on a page as above, its top turned {@code turn} (upright at pi/2). */
    public static boolean stampPage(ServerPlayer player, InteractionHand hand, int page, BlockPos sheet, String glyph,
                                    float x, float y, float scale, float turn, int width, boolean open) {
        GlyphLibrary.Recipe recipe = GlyphLibrary.byName(glyph);
        if (!mayStamp(player) || recipe == null || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(scale) || !Float.isFinite(turn)
                || scale < PAGE_SCALE_MIN || scale > PAGE_SCALE_MAX || Math.abs(x) > 1.6f || Math.abs(y) > 1.6f) return false;
        if (!ready(player)) return false;
        List<float[]> strokes = placed(recipe, x, y, scale, turn, open);
        return sheet != null ? SheetService.handleStamp(player, sheet, strokes, width)
                : PageService.handleStamp(player, hand, page, strokes, width);
    }

    /** A stamp on the world: centred at ({@code u}, {@code v}) of the plane, {@code scale} blocks per glyph unit, its top turned {@code turn}. */
    public static boolean stampBlock(ServerPlayer player, SurfacePlane plane, double u, double v, float turn, float scale, String glyph, int width) {
        return stampBlock(player, plane, u, v, turn, scale, glyph, width, false);
    }

    /** As above; an {@code open} stamp leaves its outer ring unclosed (see {@link #placed(GlyphLibrary.Recipe, double, double, double, double, boolean)}). */
    public static boolean stampBlock(ServerPlayer player, SurfacePlane plane, double u, double v, float turn, float scale, String glyph, int width, boolean open) {
        GlyphLibrary.Recipe recipe = GlyphLibrary.byName(glyph);
        if (!mayStamp(player) || recipe == null || !Double.isFinite(u) || !Double.isFinite(v) || !Float.isFinite(turn)
                || !Float.isFinite(scale) || scale < BLOCK_SCALE_MIN || scale > BLOCK_SCALE_MAX) return false;
        // on a Sable sub-level the plane lies where its blocks are kept, so the eye is taken there too
        if (plane.toWorld(u, v, 0).distanceTo(GlyphService.eyeFor(player.serverLevel(), plane, u, v, player)) > GlyphService.REACH + 1) return false;
        if (!ready(player)) return false;
        List<double[]> strokes = new ArrayList<>();
        // laid round the origin and moved in doubles: far from the world's centre a float would blur the line
        for (float[] f : placed(recipe, 0, 0, scale, turn, open)) {
            double[] d = new double[f.length];
            for (int i = 0; i + 1 < f.length; i += 2) {
                d[i] = u + f[i];
                d[i + 1] = v + f[i + 1];
            }
            strokes.add(d);
        }
        return GlyphService.handleStamp(player, plane, strokes, width, GlyphService.REACH + 1 + scale * GlyphLibrary.OUTER_RADIUS);
    }
}
