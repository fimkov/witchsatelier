package com.fimkov.witchsatelier.glyph.page;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.DrawingDump;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Techniques;
import com.fimkov.witchsatelier.glyph.ink.InkSupply;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.recognize.RingFinder;
import com.fimkov.witchsatelier.glyph.surface.InkRub;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.ElementLook;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import com.mojang.logging.LogUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PageService {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final double PAGE_INK = 0.035;
    private static final double MAX_COORD = 1.08;

    public static final int MAX_PAGE_STROKES = 480, MAX_PAGE_POINTS = 12000;

    public static boolean pageFull(Page page, int morePoints) {
        if (page.strokes().size() >= MAX_PAGE_STROKES) return true;
        int n = morePoints;
        for (PageStroke s : page.strokes()) n += s.pts().length / 2;
        return n > MAX_PAGE_POINTS;
    }

    private PageService() {}

    public static GlyphPages pages(ItemStack stack, PageKind kind) {
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null) return GlyphPages.blank(kind.pages);
        int n = gp.pages().size();
        boolean ok = kind.maxPages == kind.pages ? n == kind.pages : n <= kind.maxPages;
        return ok ? gp : GlyphPages.blank(kind.pages);
    }

    public static void handleStroke(ServerPlayer player, InteractionHand hand, int page, float[] pts) {
        handleStroke(player, hand, page, pts, PageStroke.LEGACY_WIDTH);
    }

    public static void handleStroke(ServerPlayer player, InteractionHand hand, int page, float[] pts, int width) {
        lay(player, hand, page, List.of(pts), width);
    }

    /**
     * A creative player's stamp of a whole glyph on the page in that hand (see {@link GlyphStamp}): its strokes go down
     * as hand-drawn ones do, the same checks and ink, but all at once and read once, so the glyph is read whole.
     */
    public static boolean handleStamp(ServerPlayer player, InteractionHand hand, int page, List<float[]> strokes, int width) {
        return lay(player, hand, page, strokes, width);
    }

    /** Lays strokes on the page in that hand, all or none, and reads the page once they are down. Whether they went down. */
    private static boolean lay(ServerPlayer player, InteractionHand hand, int page, List<float[]> strokes, int width) {
        ItemStack stack = player.getItemInHand(hand);
        PageKind kind = PageKind.of(stack);
        InkSupply supply = InkSupply.forPage(player);
        int points = 0;
        boolean shaped = !strokes.isEmpty();
        for (float[] pts : strokes) {
            shaped &= pts.length >= 2 && pts.length % 2 == 0;
            points += pts.length / 2;
        }
        if (kind == null || kind.readOnly() || supply == null || !shaped) {
            LOGGER.debug("[page] stroke rejected: kind={} pen={} hand={} strokes={}", kind, supply != null, hand, strokes.size());
            return false;
        }
        if (com.fimkov.witchsatelier.glyph.Underwater.refuses(player)) return false;
        Witnesses.saw(player);
        int cost = 0;
        for (float[] pts : strokes) {
            double len = strokeLength(pts);
            if (len < 0) return false;
            cost += Math.max(1, (int) Math.ceil(len * kind.scale * GlyphService.INK_PER_BLOCK));
        }
        GlyphPages before = pages(stack, kind);
        // a quire with every page torn out takes no ink
        if (before.pages().isEmpty()) return false;
        if (pageFull(before.page(Math.floorMod(page, before.pages().size())), points)) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.page_full"), true);
            return false;
        }
        if (cost > supply.available()) {
            LOGGER.debug("[page] stroke rejected: needs {} ink, has {}", cost, supply.available());
            player.displayClientMessage(Component.translatable("message.witchsatelier.pen_dry"), true);
            return false;
        }
        supply.consume(cost);
        if (supply.ink == InkType.BLOOD) Taboo.add(player, strokes.size());
        stack = single(player, hand, stack);
        GlyphPages gp = pages(stack, kind);
        if (gp.pages().isEmpty()) return false;
        int p = Math.floorMod(page, gp.pages().size());
        Page pg = gp.page(p);
        for (float[] pts : strokes) pg = pg.with(new PageStroke(pts, supply.ink, width));
        gp = gp.withPage(p, pg).withCurrent(p);
        save(stack, kind, gp);
        evaluate(player, hand, stack, kind, p, false);
        return true;
    }

    /** The length of a stroke sent for a page, in page units, or -1 when a point is not a number or lies far off the page. */
    static double strokeLength(float[] pts) {
        double len = 0;
        for (int i = 0; i + 1 < pts.length; i += 2) {
            if (!Float.isFinite(pts[i]) || !Float.isFinite(pts[i + 1]) || Math.hypot(pts[i], pts[i + 1]) > MAX_COORD * 1.42) return -1;
            if (i >= 2) len += Math.hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]);
        }
        return len;
    }

    /**
     * The brush that rubs ink off a page, in page units: as wide against a page's line as the rag is against a line on
     * the ground, so a page is rubbed out the way the ground is.
     */
    public static final float RUB_RADIUS = (float) (PAGE_INK * GlyphService.RAG_RADIUS / GlyphService.INK_WIDTH);
    public static final float RUB_MIN = (float) PAGE_INK, RUB_MAX = 0.3f;
    /** The most points one rub sent from a page screen may hold. */
    public static final int MAX_RUB_POINTS = 64;

    /**
     * The page once a round brush of that radius has passed along the path (x, y pairs in page units): every stroke it
     * crosses is cut at the brush's edge and only the ink under it goes, as a rag rubs the ground (see {@link InkRub}).
     * Null when the brush touched no ink or the path is not one a screen sends. The page screen works out the same
     * for its own preview, so the ink it shows gone is the ink the server takes.
     */
    public static Page rubbed(Page page, float[] path, float radius) {
        if (page == null || page.isEmpty() || path == null || path.length < 2 || path.length % 2 != 0
                || path.length > MAX_RUB_POINTS * 2 || !(radius >= RUB_MIN && radius <= RUB_MAX)) return null;
        for (int i = 0; i + 1 < path.length; i += 2) {
            if (!Float.isFinite(path[i]) || !Float.isFinite(path[i + 1]) || Math.hypot(path[i], path[i + 1]) > MAX_COORD * 1.42) return null;
        }
        float[] dabs = InkRub.dabs(path, radius);
        List<PageStroke> keep = new ArrayList<>();
        List<PageStroke> whole = new ArrayList<>();
        boolean touched = false;
        for (PageStroke s : page.strokes()) {
            List<float[]> left = InkRub.cut(s.pts(), dabs, radius);
            if (left == null) {
                keep.add(s);
                whole.add(s);
                continue;
            }
            touched = true;
            for (float[] piece : left) keep.add(new PageStroke(piece, s.ink(), s.width()));
        }
        if (!touched) return null;
        // a page holds so many strokes at most: cut into more, the strokes the brush touched go whole instead
        return page.withStrokes(List.copyOf(keep.size() > MAX_PAGE_STROKES && keep.size() > page.strokes().size() ? whole : keep));
    }

    /** A rub along the path on a page in hand; whether it took any ink off. */
    public static boolean handleRub(ServerPlayer player, InteractionHand hand, int page, float[] path, float radius) {
        ItemStack stack = player.getItemInHand(hand);
        PageKind kind = PageKind.of(stack);
        if (kind == null || !kind.erasable || InkSupply.forPage(player) == null) return false;
        GlyphPages gp = pages(stack, kind);
        if (gp.pages().isEmpty()) return false;
        int p = Math.floorMod(page, gp.pages().size());
        Page left = rubbed(gp.page(p), path, radius);
        if (left == null) return false;
        stack = single(player, hand, stack);
        save(stack, kind, pages(stack, kind).withPage(p, left));
        return true;
    }

    public static void handleTurn(ServerPlayer player, InteractionHand hand, int page) {
        ItemStack stack = player.getItemInHand(hand);
        PageKind kind = PageKind.of(stack);
        if (kind == null) return;
        GlyphPages gp = pages(stack, kind);
        if (gp.pages().size() <= 1) return;
        stack = single(player, hand, stack);
        save(stack, kind, gp.withCurrent(page));
        if (kind == PageKind.GRIMOIRE) {
            GlyphLibrary.refreshPage(stack);
            List<String> names = stack.get(ModComponents.GRIMOIRE_ENTRIES.get());
            int p = Math.floorMod(page, gp.pages().size());
            if (names != null && p < names.size() && GlyphLibrary.IMAGINED_RING.equals(names.get(p))) Techniques.learnImaginedRing(player);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    public static void handleTear(ServerPlayer player, InteractionHand hand, int page) {
        ItemStack stack = player.getItemInHand(hand);
        if (PageKind.of(stack) != PageKind.PALM_QUIRE) return;
        GlyphPages gp = pages(stack, PageKind.PALM_QUIRE);
        if (gp.pages().isEmpty()) return;
        int p = Math.floorMod(page, gp.pages().size());
        Page torn = gp.page(p);
        String tornName = quireName(stack, p);
        boolean closed = HeldPages.closed(stack, torn);
        List<Page> left = new ArrayList<>(gp.pages());
        left.remove(p);
        GlyphPages kept = new GlyphPages(List.copyOf(left), left.isEmpty() ? 0 : Math.min(p, left.size() - 1));
        stack.set(ModComponents.GLYPH_PAGES.get(), kept);
        HeldPages.prune(stack, kept);
        shiftQuireNames(stack, p, null, true);
        ItemStack crumpled = new ItemStack(ModItems.TORN_PAGE.get());
        crumpled.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(torn), 0));
        if (!tornName.isEmpty()) crumpled.set(ModComponents.PAGE_TITLES.get(), List.of(tornName)); // the name goes with the page
        if (closed) HeldPages.markClosed(crumpled, torn); // the glyph goes with the page as it was: closed it stays
        player.drop(crumpled, false, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.PAGE_TEAR.get(), SoundSource.PLAYERS, 1f, 1f);
    }

    public static void handleQuickClose(ServerPlayer player) {
        InteractionHand hand = castable(player.getOffhandItem()) ? InteractionHand.OFF_HAND
                : castable(player.getMainHandItem()) ? InteractionHand.MAIN_HAND : null;
        if (hand == null) {
            // no page in hand: a glyph inked on the skin answers instead (forbidden, see Curses)
            if (com.fimkov.witchsatelier.spell.Curses.castSkin(player)) Witnesses.saw(player);
            return;
        }
        quickClose(player, hand);
    }

    /**
     * The palm quire's quick spell menu: turns the held quire (the off hand's first) to that page and closes its ring,
     * as V does. Empty pages are not turned to.
     */
    public static void handleQuireCast(ServerPlayer player, int page) {
        InteractionHand hand = PageKind.of(player.getOffhandItem()) == PageKind.PALM_QUIRE ? InteractionHand.OFF_HAND
                : PageKind.of(player.getMainHandItem()) == PageKind.PALM_QUIRE ? InteractionHand.MAIN_HAND : null;
        if (hand == null) return;
        ItemStack stack = player.getItemInHand(hand);
        GlyphPages gp = pages(stack, PageKind.PALM_QUIRE);
        if (page < 0 || page >= gp.pages().size() || gp.page(page).isEmpty()) return;
        if (gp.current() != page) {
            stack = single(player, hand, stack);
            save(stack, PageKind.PALM_QUIRE, gp.withCurrent(page));
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6f, 1.2f);
        }
        quickClose(player, hand);
    }

    /** When each witch's kept page may fire again (game time). */
    private static final java.util.Map<java.util.UUID, Long> REFIRE = new java.util.HashMap<>();

    private static void quickClose(ServerPlayer player, InteractionHand hand) {
        Witnesses.saw(player);
        ItemStack stack = player.getItemInHand(hand);
        PageKind kind = PageKind.of(stack);
        GlyphPages gp = pages(stack, kind);
        int p = gp.current();
        List<List<Pt>> pts = points(gp.page(p));
        GlyphReading r = GlyphAnalyzer.analyze(pts, PAGE_INK, gp.page(p).version());
        if (r.ring() == null) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.no_ring"), true);
            return;
        }
        if (!r.closed()) {
            double[] gap = RingFinder.widestGap(pts, r.ring(), PAGE_INK);
            if (gap != null) {
                double pad = Math.toRadians(6);
                int n = Math.max(4, (int) Math.ceil((gap[1] - gap[0] + 2 * pad) / Math.toRadians(3)));
                float[] arc = new float[(n + 1) * 2];
                for (int i = 0; i <= n; i++) {
                    double a = gap[0] - pad + (gap[1] - gap[0] + 2 * pad) * i / n;
                    arc[i * 2] = (float) (r.ring().center().x() + Math.cos(a) * r.ring().radius());
                    arc[i * 2 + 1] = (float) (r.ring().center().y() + Math.sin(a) * r.ring().radius());
                }
                InkSupply supply = InkSupply.forPage(player);
                var ink = supply != null ? supply.ink : gp.page(p).strokes().get(0).ink();
                if (pageFull(gp.page(p), arc.length / 2)) return;
                stack = single(player, hand, stack);
                gp = gp.withPage(p, gp.page(p).with(new PageStroke(arc, ink, gp.page(p).strokes().getLast().width())));
                save(stack, kind, gp);
            }
        }
        evaluate(player, hand, stack, kind, p, false);
    }

    private static boolean castable(ItemStack stack) {
        PageKind k = PageKind.of(stack);
        return k != null && !k.readOnly() && k != PageKind.BOOTS && k != PageKind.ARTIFACT && k != PageKind.WITCH_GRIMOIRE && k != PageKind.TOOL && !k.gear();
    }

    /**
     * Wakes the spell of the page shown in that hand by itself, as closing its ring again would, when the page comes back
     * into the hand: only for a page (or a quire open at a page) whose ring was closed and held its spell, the glyph
     * unchanged since, and only a spell that holds on a page. Nothing that goes off once is cast this way, and a spell
     * already held from a page with that drawing is left alone. Whether it woke.
     */
    public static boolean resume(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        PageKind kind = PageKind.of(stack);
        if (kind == null || !HeldPages.holding(kind) || !castable(stack)) return false;
        Page shown = HeldPages.shownOf(stack);
        if (shown == null || !HeldPages.closed(stack, shown)) return false;
        if (HeldPages.running(player.serverLevel(), player.getUUID(), shown) != null) return false;
        int p = kind == PageKind.PALM_QUIRE ? pages(stack, kind).current() : 0;
        evaluate(player, hand, stack, kind, p, true);
        if (HeldPages.running(player.serverLevel(), player.getUUID(), shown) == null) return false;
        Witnesses.saw(player); // seen at it as when the ring is closed by hand
        return true;
    }

    private static void evaluate(ServerPlayer player, InteractionHand hand, ItemStack stack, PageKind kind, int page, boolean resume) {
        if (kind == PageKind.WITCH_GRIMOIRE) return;
        // armour and weapons are never cast by hand: their glyph works while worn or held (see GearGlyphs)
        if (kind.gear()) {
            com.fimkov.witchsatelier.item.attire.GearGlyphs.drawn(player, stack);
            return;
        }
        GlyphPages gp = pages(stack, kind);
        Page pg = gp.page(page);

        GlyphReading r = GlyphAnalyzer.analyze(kind == PageKind.BOOTS
                ? PageKind.joinSoles(points(toeSeal(pg))) : points(pg), PAGE_INK, pg.version());
        if (r.ring() == null) return;
        if (!r.closed()) {
            LOGGER.debug("[page] {}", GlyphService.describeOpen(r));
            return;
        }
        if (kind == PageKind.ARTIFACT) {
            awaken(player, stack, r);
            return;
        }
        if (HeldPages.holding(kind) && HeldPages.running(player.serverLevel(), player.getUUID(), pg) != null) return;
        if (!resume) DrawingDump.savePage(points(pg), PAGE_INK, r, player, pg.version());
        double len = 0, pot = 0, dur = 0, mis = 0;
        for (int i : r.usedStrokes()) {
            PageStroke s = pg.strokes().get(i);
            double l = Math.max(0.02, s.length());
            len += l;
            pot += l * s.ink().potency;
            dur += l * s.ink().duration;
            mis += l * s.ink().misfire;
        }
        if (len == 0) { len = 1; pot = 1; dur = 1; }
        ServerLevel level = player.serverLevel();
        if (kind == PageKind.BOOTS || kind == PageKind.PLATE || kind == PageKind.TOOL) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.8f);
            return;
        }
        Vec3 look = player.getLookAngle();
        Vec3 origin = player.getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
        SpellProgram program = SpellCompiler.compile(r, GlyphFrame.facing(look), origin, kind.scale, pot / len, dur / len, mis / len);
        if (program.form() == Form.FIZZLE) {
            if (resume) return;
            GlyphService.fizzle(level, origin, GlyphFrame.facing(look), 0.35);
            LOGGER.debug("[page] {}", GlyphService.describeOpen(r));
            return;
        }

        boolean needsSurface = com.fimkov.witchsatelier.spell.Mining.onSurface(program.form()) || program.form() == Form.RESTORE
                || (program.form() == Form.PULL && program.has(SpellProgram.BEND));
        if (program.element() == Sigil.EARTH && program.form() == Form.BEAM) program = program.withForm(Form.BOLTS);
        // what goes off once is fired again from the same page, but not what takes a mind or a body (petrification,
        // obliviation, curses) or opens a window: those still spend their page
        boolean again = program.form() != Form.PETRIFY && program.form() != Form.OBLIVION && program.form() != Form.CURSE
                && !(program.form() == Form.CENTER_SIGN && program.centerSign() == com.fimkov.witchsatelier.glyph.model.SignType.WINDOW);
        HeldPages.Outcome outcome = HeldPages.outcome(kind, !needsSurface && GlyphPlateBlockEntity.fits(program), again);
        // waking by itself only ever brings back a spell the page holds: what goes off once needs its ring closed by hand
        if (resume && outcome != HeldPages.Outcome.HOLD) return;
        if (program.form() == Form.WATER_DRAGON && com.fimkov.witchsatelier.spell.WaterDragon.restLeft(level, player.getUUID()) > 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.3f, 1.8f);
            return;
        }
        if (outcome == HeldPages.Outcome.KEEP) {
            long now = level.getGameTime();
            Long next = REFIRE.get(player.getUUID());
            if (next != null && now < next && now >= next - HeldPages.REFIRE_TICKS) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.3f, 1.8f);
                return;
            }
            REFIRE.put(player.getUUID(), now + HeldPages.REFIRE_TICKS);
        }
        if (com.fimkov.witchsatelier.entity.MemoryFog.forgets(player, program)) {
            // the rite of forgetting: in the fog a forbidden glyph slips from memory and leaves a flower
            com.fimkov.witchsatelier.entity.Forgetting.rubOut(single(player, hand, stack), page);
            com.fimkov.witchsatelier.entity.MemoryFog.bloom(level, origin);
            return;
        }
        if (needsSurface) {
            BlockHitResult hit = level.clip(new ClipContext(player.getEyePosition(), player.getEyePosition().add(look.scale(8)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK) {
                player.displayClientMessage(Component.translatable("message.witchsatelier.no_target"), true);
                return;
            }
            SurfacePlane plane = SurfacePlane.of(hit.getBlockPos(), hit.getDirection());
            Vec3 at = hit.getLocation();
            program = SpellCompiler.compile(r, plane, at.add(plane.normal().scale(0.05)), kind.scale, pot / len, dur / len, mis / len);
            var spell = GlyphService.startSpell(level, plane, program, player, false);
            spell.bloodInk = inBlood(pg, r);
            spell.ticksLeft = Math.min(spell.ticksLeft, HELD_TICKS);
        } else {
            var spell = GlyphService.startSpell(level, null, program, player, true);
            if (outcome == HeldPages.Outcome.HOLD) {
                spell.heldPage = pg;
                HeldPages.markClosed(stack, pg);
            } else spell.ticksLeft = Math.min(spell.ticksLeft, HELD_TICKS);
        }
        Taboo.cast(player, program);
        MagicTrigger.cast(player, program, "page");
        LOGGER.debug("[cast] {}", program.summary());
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5f, 1.6f);

        switch (outcome) {
            case HOLD, KEEP -> {}
            case BURN -> stack.shrink(1);
            case TURN -> save(stack, kind, gp.withPage(page, Page.EMPTY).withCurrent(page + 1));
        }
        int color = ElementLook.color(program.element(), program.centerSign());
        level.sendParticles(new DustParticleOptions(new Vector3f(((color >> 16) & 255) / 255f,
                ((color >> 8) & 255) / 255f, (color & 255) / 255f), 1.2f), origin.x, origin.y, origin.z, 20, 0.25, 0.25, 0.25, 0.02);
    }

    private static void awaken(ServerPlayer player, ItemStack stack, GlyphReading r) {
        ServerLevel level = player.serverLevel();
        GlyphLibrary.Recipe want = Awakening.glyphOf(stack);
        Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(0.7)).subtract(0, 0.3, 0);
        if (want == null || !GlyphLibrary.readsNearlyAs(want, r)) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.6f);
            level.sendParticles(com.fimkov.witchsatelier.fx.Drawn.smoke(0.8f), at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0.01);
            return;
        }
        Awakening.wake(stack);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.2f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.RING_IGNITE.get(), SoundSource.PLAYERS, 0.8f, 1.1f);
        level.sendParticles(com.fimkov.witchsatelier.fx.Drawn.star(), at.x, at.y, at.z, 24, 0.25, 0.25, 0.25, 0.04);
        MagicTrigger.fire(player, "awaken");
    }

    /** A stable fingerprint of a sole page: its strokes' ink and points, rounded so a save and reload keep it. */
    /** The forefoot seal of a pair of soles: every stroke not wholly on the heels. */
    public static Page toeSeal(Page pg) {
        PageKind.Soles soles = PageKind.Soles.PLAIN;
        return new Page(pg.strokes().stream().filter(s -> !soles.onHeel(s.pts())).toList(), pg.version());
    }

    /** The heel seal of a pair of soles: the strokes wholly on the heels. */
    public static Page heelSeal(Page pg) {
        PageKind.Soles soles = PageKind.Soles.PLAIN;
        return new Page(pg.strokes().stream().filter(s -> soles.onHeel(s.pts())).toList(), pg.version());
    }

    /**
     * How hard the heel seal drives its witch through the air, 0.6 (a small seal) to 1 (one filling the heels), or -1
     * when the heels carry none that works: a closed ring round a sigil of wind. Without it the forefoot seal only holds
     * her up, and she drifts.
     */
    public static double heelThrust(Page heel) {
        if (heel.isEmpty()) return -1;
        GlyphReading r = GlyphAnalyzer.analyze(PageKind.joinSoles(points(heel)), PAGE_INK, heel.version());
        if (r.ring() == null || !r.closed() || !windy(r.sigil())) return -1;
        double full = PageKind.Soles.PLAIN.heelRadius();
        double t = Math.max(0, Math.min(1, (r.ring().radius() - full * 0.45) / (full * 0.55)));
        return 0.6 + 0.4 * t;
    }

    private static boolean windy(com.fimkov.witchsatelier.glyph.model.Sigil s) {
        return s == com.fimkov.witchsatelier.glyph.model.Sigil.WIND || s == com.fimkov.witchsatelier.glyph.model.Sigil.WIND_UNDERFOOT
                || s == com.fimkov.witchsatelier.glyph.model.Sigil.AERIFORMS;
    }

    /** Sole prints proven since the soles carried two seals are salted, so shoes lit before keep flying as they did. */
    static final int SEALS_SALT = 0x5EA15;

    /** The print of the glyph on these shoes' soles (for tests). */
    public static int soleFingerprintOf(ItemStack boots) {
        return soleFingerprint(pages(boots, PageKind.BOOTS).page(0));
    }

    static int soleFingerprint(Page pg) {
        int h = pg.version();
        for (PageStroke s : pg.strokes()) {
            h = h * 31 + s.ink().id.hashCode();
            for (float f : s.pts()) h = h * 31 + Math.round(f * 1000);
        }
        return h;
    }

    public static void handleBootsJoin(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var running = GlyphService.wornSpell(level, player.getUUID());
        if (running != null) {
            GlyphService.stop(level, running);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.8f, 0.7f);
            return;
        }
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        if (PageKind.of(boots) != PageKind.BOOTS || !boots.has(ModComponents.GLYPH_PAGES.get())) return;
        Page whole = pages(boots, PageKind.BOOTS).page(0);
        Page pg = toeSeal(whole), heel = heelSeal(whole);
        double thrust = heelThrust(heel);
        GlyphReading r = GlyphAnalyzer.analyze(PageKind.joinSoles(points(pg)), PAGE_INK, pg.version());
        if (r.ring() == null || !r.closed()) {
            // the heel seal alone: nothing holds her up, the heels only throw her forward
            if (thrust > 0) leap(player, thrust);
            return;
        }
        double len = 0, pot = 0, dur = 0, mis = 0;
        for (int i : r.usedStrokes()) {
            PageStroke s = pg.strokes().get(i);
            double l = Math.max(0.02, s.length());
            len += l;
            pot += l * s.ink().potency;
            dur += l * s.ink().duration;
            mis += l * s.ink().misfire;
        }
        if (len == 0) { len = 1; pot = 1; dur = 1; }
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        Vec3 fwd = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
        Vec3 right = fwd.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 feet = player.position().add(0, 0.03, 0);
        SpellProgram program = SpellCompiler.compile(r, ActiveSpell.wornFrame(right, fwd), feet, PageKind.BOOTS.scale,
                pot / len, dur / len, mis / len);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 1.6f);
        if (program.form() == Form.FIZZLE || com.fimkov.witchsatelier.spell.Mining.onSurface(program.form()) || program.form() == Form.RESTORE) {
            GlyphService.fizzle(level, feet, ActiveSpell.wornFrame(right, fwd), 0.3);
            return;
        }
        if (com.fimkov.witchsatelier.entity.MemoryFog.forgets(player, program)) {
            com.fimkov.witchsatelier.entity.Forgetting.rubOut(boots, 0);
            com.fimkov.witchsatelier.entity.MemoryFog.bloom(level, feet.add(0, 0.2, 0));
            return;
        }
        var spell = GlyphService.startSpell(level, null, program, player, true);
        int print = soleFingerprint(whole);
        Integer proven = boots.get(ModComponents.SOLES_PROVEN.get());
        // shoes lit before the soles carried two seals: their one seal flies as it always did
        boolean before = heel.isEmpty() && proven != null && proven == print;
        // the misfire roll belongs to a glyph's first lighting, as on plates and pages: not to every click of the heels
        spell.quiet = before || (proven != null && proven == (print ^ SEALS_SALT));
        if (!spell.quiet) boots.set(ModComponents.SOLES_PROVEN.get(), print ^ SEALS_SALT);
        spell.soleThrust = before ? 1 : thrust;
        spell.worn = true;
        spell.soleNeatness = com.fimkov.witchsatelier.spell.SoaringSpeed.neatness(r);

        if (program.form() == Form.LIFT) spell.ticksLeft = Integer.MAX_VALUE / 2;
        MagicTrigger.cast(player, program, "boots");
        LOGGER.debug("[boots] {}", program.summary());
    }

    /** The heels clicked with only the heel seal working: a leap forward and up, and then she falls as anyone does. */
    static void leap(ServerPlayer player, double thrust) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        Vec3 fwd = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
        player.setDeltaMovement(player.getDeltaMovement().add(fwd.scale(1.3 * thrust)).add(0, 0.55, 0));
        player.hurtMarked = true;
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.8f, 1.3f);
        com.fimkov.witchsatelier.spell.FlightPuffs.relay(player, (byte) 1);
    }

    public static boolean hasBootsGlyph(net.minecraft.world.entity.player.Player p) {
        return hasBootsGlyphOn(p.getItemBySlot(EquipmentSlot.FEET));
    }

    /** Whether these boots carry a glyph on their soles. */
    public static boolean hasBootsGlyphOn(ItemStack boots) {
        if (PageKind.of(boots) != PageKind.BOOTS) return false;
        GlyphPages gp = boots.get(ModComponents.GLYPH_PAGES.get());
        return gp != null && !gp.pages().isEmpty() && !gp.page(0).isEmpty();
    }

    public static void washBoots(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isInWater() || p.tickCount % 5 != 0) return;
        ItemStack boots = p.getItemBySlot(EquipmentSlot.FEET);
        if (PageKind.of(boots) != PageKind.BOOTS) return;
        GlyphPages gp = boots.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.page(0).isEmpty()) return;
        boolean lasting = gp.page(0).strokes().stream().allMatch(s -> s.ink().waterproof);
        if (lasting) return;
        save(boots, PageKind.BOOTS, gp.withPage(0, Page.EMPTY));
        var running = GlyphService.wornSpell(p.serverLevel(), p.getUUID());
        if (running != null) GlyphService.stop(p.serverLevel(), running);
        p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.8f);
        p.serverLevel().sendParticles(ParticleTypes.BUBBLE, p.getX(), p.getY() + 0.1, p.getZ(), 12, 0.2, 0.05, 0.2, 0.02);
    }

    public static List<List<Pt>> pointsOf(Page p) {
        return points(p);
    }

    static List<List<Pt>> points(Page p) {
        List<List<Pt>> out = new ArrayList<>();
        for (PageStroke s : p.strokes()) out.add(s.points());
        return out;
    }

    public static void save(ItemStack stack, PageKind kind, GlyphPages gp) {
        boolean any = gp.pages().stream().anyMatch(pg -> !pg.isEmpty());
        if (!any && (kind == PageKind.PAPER)) {
            stack.remove(ModComponents.GLYPH_PAGES.get());
            stack.remove(ModComponents.CLOSED_GLYPHS.get());
            stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
            return;
        }
        stack.set(ModComponents.GLYPH_PAGES.get(), gp);
        HeldPages.prune(stack, gp);
        if (kind == PageKind.BOOTS && !any) com.fimkov.witchsatelier.item.attire.SoleWear.reset(stack);
        if (kind == PageKind.TOOL && !any) ToolGlyphs.reset(stack);
        if (kind != null && kind.gear() && !any) com.fimkov.witchsatelier.item.attire.GearWear.reset(stack);
        if (kind == PageKind.PAPER || kind == PageKind.BOOK || kind == PageKind.BOOTS || kind == PageKind.PLATE) {
            if (any) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            else stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        }
    }

    public static final int CARRIED_TICKS = 200, HELD_TICKS = 1200, TREAD_WAIT_TICKS = 6000;

    public static ActiveSpell castOnSurface(ServerLevel level, Page pg, SurfacePlane plane,
                                                                            Vec3 at, UUID caster) {
        if (pg == null || pg.isEmpty()) return null;
        GlyphReading r = GlyphAnalyzer.analyze(points(pg), PAGE_INK, pg.version());
        if (r.ring() == null) return null;
        double[] ink = inkOf(pg, r);
        SpellProgram program = SpellCompiler.compile(r, plane, at.add(plane.normal().scale(0.05)), PageKind.PAPER.scale, ink[0], ink[1], ink[2]);
        if (program.form() == Form.FIZZLE) {
            GlyphService.fizzle(level, at, plane, 0.35);
            return null;
        }
        if (caster != null && level.getPlayerByUUID(caster) instanceof ServerPlayer fogged
                && com.fimkov.witchsatelier.entity.MemoryFog.forgets(fogged, program)) {
            com.fimkov.witchsatelier.entity.MemoryFog.bloom(level, at);
            return null;
        }
        var spell = GlyphService.startSpell(level, plane, program, caster, false);
        spell.windowMark = com.fimkov.witchsatelier.windowway.WindowMark.of(r);
        spell.fromPage = true;
        spell.bloodInk = inBlood(pg, r);
        spell.ticksLeft = Math.min(spell.ticksLeft, CARRIED_TICKS);
        spell.expiresAt = level.getGameTime() + (program.has(SpellProgram.TREAD) ? TREAD_WAIT_TICKS : CARRIED_TICKS) + CARRIED_TICKS;
        if (Taboo.forbidden(program) && caster != null && level.getPlayerByUUID(caster) instanceof ServerPlayer sp) Taboo.cast(sp, program);
        int color = ElementLook.color(program.element(), program.centerSign());
        level.sendParticles(new DustParticleOptions(new Vector3f(((color >> 16) & 255) / 255f,
                ((color >> 8) & 255) / 255f, (color & 255) / 255f), 1.2f), at.x, at.y, at.z, 16, 0.25, 0.25, 0.25, 0.02);
        return spell;
    }

    /** The length-weighted potency, duration and misfire of the inks a page's glyph was read from. */
    public static double[] inkOf(Page pg, GlyphReading r) {
        double len = 0, pot = 0, dur = 0, mis = 0;
        for (int i : r.usedStrokes()) {
            PageStroke s = pg.strokes().get(i);
            double l = Math.max(0.02, s.length());
            len += l;
            pot += l * s.ink().potency;
            dur += l * s.ink().duration;
            mis += l * s.ink().misfire;
        }
        if (len == 0) return new double[]{1, 1, 0};
        return new double[]{pot / len, dur / len, mis / len};
    }

    /** A plate's glyph read and compiled in the plate's frame, or null when it holds no closed ring. */
    public static GlyphReading readPlate(Page pg) {
        if (pg == null || pg.isEmpty()) return null;
        GlyphReading r = GlyphAnalyzer.analyze(points(pg), PAGE_INK, pg.version());
        return r.ring() == null || !r.closed() ? null : r;
    }

    /** Whether the strokes a page's glyph was read from are mostly blood ink. */
    public static boolean inBlood(Page pg, GlyphReading r) {
        double all = 0, blood = 0;
        for (int i : r.usedStrokes()) {
            PageStroke s = pg.strokes().get(i);
            double l = Math.max(0.02, s.length());
            all += l;
            if (s.ink() == InkType.BLOOD) blood += l;
        }
        return all > 0 && blood * 2 > all;
    }

    public static final int TITLE_MAX = 40, NOTES_MAX = 320;

    public static void handleCopy(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        ItemStack book = player.getItemInHand(hand);
        if (PageKind.of(book) != PageKind.WITCH_GRIMOIRE) return;
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        Page found = null;
        String title = "";
        if (PageKind.of(other) == PageKind.GRIMOIRE) {
            GlyphPages from = pages(other, PageKind.GRIMOIRE);
            int at = Math.floorMod(from.current(), Math.max(1, from.pages().size()));
            found = from.page(at);
            List<String> names = other.get(ModComponents.GRIMOIRE_ENTRIES.get());
            if (names != null && at < names.size() && !names.get(at).isEmpty()) title = "#glyph.witchsatelier." + names.get(at);
        } else if (hit != null && player.level() instanceof ServerLevel level) {
            var plane = SurfacePlane.of(hit.getBlockPos(), hit.getDirection());
            found = GlyphService.glyphAsPage(level, plane, plane.toUV(hit.getLocation()), player);
        }
        copyIntoGrimoire(player, hand, found, title);
    }

    /**
     * Copies a found page onto the Witch Grimoire held in that hand: onto the open page when it is blank, else the
     * first blank one; a glyph found elsewhere (a surface, a grimoire, a Drawing Sheet) goes the same way.
     */
    public static boolean copyIntoGrimoire(ServerPlayer player, InteractionHand hand, Page found, String title) {
        ItemStack book = player.getItemInHand(hand);
        if (PageKind.of(book) != PageKind.WITCH_GRIMOIRE) return false;
        if (found == null || found.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.grimoire.nothing"), true);
            return false;
        }
        if (pageFull(found, 0)) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.page_full"), true);
            return false;
        }
        book = single(player, hand, book);
        GlyphPages gp = pages(book, PageKind.WITCH_GRIMOIRE);
        int target = gp.page(gp.current()).isEmpty() ? gp.current() : -1;
        for (int i = 0; target < 0 && i < gp.pages().size(); i++) if (gp.page(i).isEmpty()) target = i;
        if (target < 0) {
            player.displayClientMessage(Component.translatable("message.witchsatelier.grimoire.full"), true);
            return false;
        }
        save(book, PageKind.WITCH_GRIMOIRE, gp.withPage(target, found).withCurrent(target));
        setNote(book, target, title, null);
        claim(book, player);
        Witnesses.saw(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.QUILL_SCRATCH.get(), SoundSource.PLAYERS, 1f, 1f);
        player.displayClientMessage(Component.translatable("message.witchsatelier.grimoire.copied", target + 1), true);
        return true;
    }

    public static void handleNote(ServerPlayer player, InteractionHand hand, int page, String title, String notes) {
        ItemStack book = player.getItemInHand(hand);
        if (PageKind.of(book) == PageKind.PALM_QUIRE) {
            GlyphPages gp = pages(book, PageKind.PALM_QUIRE);
            if (gp.pages().isEmpty()) return;
            book = single(player, hand, book);
            nameQuirePage(book, Math.floorMod(page, gp.pages().size()), clean(title, QUIRE_NAME_MAX).replace("\n", " ").strip());
            return;
        }
        if (PageKind.of(book) != PageKind.WITCH_GRIMOIRE) return;
        book = single(player, hand, book);
        GlyphPages gp = pages(book, PageKind.WITCH_GRIMOIRE);
        if (!book.has(ModComponents.GLYPH_PAGES.get())) save(book, PageKind.WITCH_GRIMOIRE, gp);
        setNote(book, Math.floorMod(page, gp.pages().size()), clean(title, TITLE_MAX), clean(notes, NOTES_MAX));
        claim(book, player);
    }

    /** The longest name a palm quire's page takes. */
    public static final int QUIRE_NAME_MAX = 24;

    /** The names of a palm quire's pages, one per page ("" for none), as long as its pages. */
    public static List<String> quireNames(ItemStack quire) {
        int n = pages(quire, PageKind.PALM_QUIRE).pages().size();
        List<String> names = new ArrayList<>(quire.getOrDefault(ModComponents.PAGE_TITLES.get(), List.of()));
        while (names.size() < n) names.add("");
        while (names.size() > n) names.remove(names.size() - 1);
        return names;
    }

    public static String quireName(ItemStack quire, int page) {
        List<String> names = quire.getOrDefault(ModComponents.PAGE_TITLES.get(), List.of());
        return page >= 0 && page < names.size() ? names.get(page) : "";
    }

    public static void nameQuirePage(ItemStack quire, int page, String name) {
        List<String> names = quireNames(quire);
        if (page < 0 || page >= names.size()) return;
        names.set(page, name == null ? "" : name);
        setQuireNames(quire, names);
    }

    /** Keeps the names in step when a page is put in at that place (its name, or "") or taken out (name null). */
    public static void shiftQuireNames(ItemStack quire, int page, String inserted, boolean removed) {
        List<String> names = new ArrayList<>(quire.getOrDefault(ModComponents.PAGE_TITLES.get(), List.of()));
        if (removed) {
            if (page < names.size()) names.remove(page);
        } else {
            while (names.size() < page) names.add("");
            names.add(page, inserted == null ? "" : inserted);
        }
        setQuireNames(quire, names);
    }

    private static void setQuireNames(ItemStack quire, List<String> names) {
        if (names.stream().allMatch(String::isEmpty)) quire.remove(ModComponents.PAGE_TITLES.get());
        else quire.set(ModComponents.PAGE_TITLES.get(), List.copyOf(names));
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("[\\p{Cntrl}&&[^\n]]", "");
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static void setNote(ItemStack book, int i, String title, String notes) {
        int n = PageKind.WITCH_GRIMOIRE.maxPages;
        List<String> titles = new ArrayList<>(book.getOrDefault(ModComponents.PAGE_TITLES.get(), List.of()));
        List<String> texts = new ArrayList<>(book.getOrDefault(ModComponents.PAGE_NOTES.get(), List.of()));
        while (titles.size() < n) titles.add("");
        while (texts.size() < n) texts.add("");
        titles.set(i, title == null ? "" : title);
        if (notes != null) texts.set(i, notes);
        book.set(ModComponents.PAGE_TITLES.get(), List.copyOf(titles));
        book.set(ModComponents.PAGE_NOTES.get(), List.copyOf(texts));
    }

    private static void claim(ItemStack book, ServerPlayer player) {
        if (!book.has(ModComponents.KEEPER.get())) book.set(ModComponents.KEEPER.get(), player.getGameProfile().getName());
    }

    static ItemStack single(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (stack.getCount() <= 1) return stack;
        ItemStack sheet = stack.split(1);
        ItemStack rest = stack.copy();
        player.setItemInHand(hand, sheet);
        int free = player.getInventory().getFreeSlot();
        if (free >= 0) player.getInventory().setItem(free, rest);
        else player.drop(rest, false);
        return sheet;
    }
}
