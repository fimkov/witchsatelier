package com.fimkov.witchsatelier.item.attire;

import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.entity.Forgetting;
import com.fimkov.witchsatelier.entity.MemoryFog;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.entity.Witnesses;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.Page;
import com.fimkov.witchsatelier.glyph.page.GlyphPages.PageStroke;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.GlyphFrame;
import com.fimkov.witchsatelier.spell.SpellCompiler;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.AttackEntityEvent;
import com.fimkov.witchsatelier.platform.event.LivingIncomingDamageEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Glyphs drawn on armour and weapons: a ring on a helmet's forehead, a chestplate's back, the leggings' thigh, or a row
 * of small linked rings along the flat of a sword or axe (as the Raincleaver carries its many tiny glyphs). A drawn glyph
 * is always at work while the piece is worn or the weapon held in the main hand; there is no switch. The piece keeps
 * its own stats: only the glyph's spell does anything.
 * <p>
 * What a glyph does on gear goes by the spell it reads as:
 * <ul>
 * <li>Lasting spells that only stand where they are cast (a Lantern, a hearth, a lift, rain, a centre sign) run all the
 * while, as from a page held in the hand ({@link Use#STEADY}).</li>
 * <li>Spells that strike (beams, spills, volleys, birds, a burst, a pull) and forbidden magic go off once at a time
 * ({@link Use#STRIKE}): on a weapon when a swing connects, at what it struck; on armour when its wearer is struck, at
 * the attacker. Each piece waits {@link #WEAPON_COOLDOWN} or {@link #ARMOUR_COOLDOWN} ticks between firings.</li>
 * <li>Breaking and mending stone, obliviation and windows do nothing on gear ({@link Use#NONE}).</li>
 * </ul>
 * Use, rain and water wear the glyph ({@link GearWear}); a forbidden glyph counts against the Pact at each firing as a
 * cast from a page does, the knights' fog makes it slip from memory, and the knights' rite rubs it out.
 */
public final class GearGlyphs {
    private GearGlyphs() {}

    public enum Use { STEADY, STRIKE, NONE }

    public static final int WEAPON_COOLDOWN = 30, ARMOUR_COOLDOWN = 60;
    /** How long one firing of a beam, spill or pull lasts, in ticks. */
    public static final int BURST_TICKS = 20;
    /** How much stronger each further ring linked into a blade's chain makes the spell. */
    public static final double LINK = 0.4;
    /** Every this many ticks in the rain, a glyph not drawn in waterproof ink takes a step of wear. */
    public static final int RAIN_TICKS = 100;

    public static void register() {
        Events.on(PlayerTickEvent.Post.class, GearGlyphs::onTick);
        Events.on(AttackEntityEvent.class, GearGlyphs::onAttack);
        Events.on(LivingIncomingDamageEvent.class, GearGlyphs::onHurt);
        Events.on(PlayerEvent.PlayerLoggedOutEvent.class, e -> forget(e.getEntity()));
        Events.on(PlayerEvent.PlayerChangedDimensionEvent.class, e -> forget(e.getEntity()));
    }

    // ---- reading ------------------------------------------------------------------------------------------------

    /**
     * What the glyph on a piece reads as: the reading (of the chain's first ring, on a blade), the page it was read from
     * (a blade ring's strokes in that ring's own units), the strength scale to compile with, and how many rings are linked.
     */
    public record Read(GlyphReading reading, Page page, double scale, int links) {
        public double[] ink() {
            return PageService.inkOf(page, reading);
        }
    }

    private static final Read NOTHING = new Read(null, Page.EMPTY, 0, 0);

    /** Readings by the page object they were made from: a piece's page stays the same object while its glyph is unchanged. */
    private static final Map<Object, Read> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Object, Read> e) { return size() > 256; }
    };

    private record Key(Page page) {
        @Override public boolean equals(Object o) { return o instanceof Key k && k.page == page; }
        @Override public int hashCode() { return System.identityHashCode(page); }
    }

    /** The glyph on this piece as read, or null when it holds no closed ring. */
    public static Read read(ItemStack stack) {
        PageKind kind = PageKind.of(stack);
        if (kind == null || !kind.gear()) return null;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty()) return null;
        return read(gp.page(0), kind);
    }

    public static Read read(Page page, PageKind kind) {
        if (page == null || page.isEmpty()) return null;
        Key key = new Key(page);
        Read r;
        synchronized (CACHE) {
            r = CACHE.get(key);
        }
        if (r == null) {
            try {
                r = kind == PageKind.BLADE ? readBlade(page) : readRing(page, kind);
            } catch (RuntimeException e) {
                r = null;
            }
            if (r == null) r = NOTHING;
            synchronized (CACHE) {
                CACHE.put(key, r);
            }
        }
        return r == NOTHING ? null : r;
    }

    private static Read readRing(Page page, PageKind kind) {
        GlyphReading r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK, page.version());
        if (r.ring() == null || !r.closed()) return null;
        return new Read(r, page, kind.scale, 1);
    }

    /**
     * The rings along a blade: each slot's strokes read as a glyph of their own, in that slot's units, drawn with the
     * blade's fine nib so that against its ring the ink is as wide as on a page. A stroke that runs from one slot into the
     * next is a link between them, not part of either glyph. Rings that read as the same spell and are joined by a link
     * work as one, stronger the more are linked (canon: many small linked glyphs beat one big one); the longest such
     * chain is the blade's spell (the first, of two as long).
     */
    private static Read readBlade(Page page) {
        int n = PageKind.BLADE_SLOTS.length;
        List<List<PageStroke>> slots = new ArrayList<>();
        for (int i = 0; i < n; i++) slots.add(new ArrayList<>());
        boolean[] linked = new boolean[n];
        float R = PageKind.BLADE_SLOT_R;
        for (PageStroke s : page.strokes()) {
            float[] p = s.pts();
            int lo = n, hi = -1, inside = 0, best = -1;
            int[] count = new int[n];
            for (int i = 0; i + 1 < p.length; i += 2) {
                int k = nearest(p[i]);
                if (Math.hypot(p[i] - PageKind.BLADE_SLOTS[k], p[i + 1]) > R * 1.2) continue;
                count[k]++;
                inside++;
                lo = Math.min(lo, k);
                hi = Math.max(hi, k);
            }
            if (inside == 0) continue;
            if (hi > lo) {
                // a link: it reaches well into both slots
                for (int k = lo; k < hi; k++) linked[k] = true;
                continue;
            }
            best = lo;
            float c = PageKind.BLADE_SLOTS[best];
            float[] local = new float[p.length];
            for (int i = 0; i + 1 < p.length; i += 2) {
                local[i] = (p[i] - c) / R;
                local[i + 1] = p[i + 1] / R;
            }
            slots.get(best).add(new PageStroke(local, s.ink(), s.width()));
        }
        Read[] reads = new Read[n];
        SpellProgram[] programs = new SpellProgram[n];
        for (int i = 0; i < n; i++) {
            if (slots.get(i).isEmpty()) continue;
            Page local = new Page(List.copyOf(slots.get(i)), page.version());
            double ink = PageService.PAGE_INK * PageKind.BLADE.nib() / R;
            GlyphReading r = GlyphAnalyzer.analyze(PageService.pointsOf(local), ink, page.version());
            if (r.ring() == null || !r.closed()) continue;
            reads[i] = new Read(r, local, PageKind.BLADE.scale, 1);
            programs[i] = compileAt(reads[i], new Vec3(0, 1, 0), Vec3.ZERO);
        }
        int bestStart = -1, bestLen = 0;
        for (int i = 0; i < n; i++) {
            if (reads[i] == null) continue;
            int j = i;
            while (j + 1 < n && linked[j] && reads[j + 1] != null && same(programs[i], programs[j + 1])) j++;
            if (j - i + 1 > bestLen) {
                bestLen = j - i + 1;
                bestStart = i;
            }
            i = j;
        }
        if (bestStart < 0) return null;
        Read first = reads[bestStart];
        return new Read(first.reading(), first.page(), PageKind.BLADE.scale * (1 + LINK * (bestLen - 1)), bestLen);
    }

    private static int nearest(float x) {
        int best = 0;
        for (int i = 1; i < PageKind.BLADE_SLOTS.length; i++)
            if (Math.abs(x - PageKind.BLADE_SLOTS[i]) < Math.abs(x - PageKind.BLADE_SLOTS[best])) best = i;
        return best;
    }

    private static boolean same(SpellProgram a, SpellProgram b) {
        return a.form() == b.form() && a.element() == b.element() && a.centerSign() == b.centerSign() && a.curse() == b.curse();
    }

    private static SpellProgram compileAt(Read r, Vec3 dir, Vec3 origin) {
        double[] ink = r.ink();
        return SpellCompiler.compile(r.reading(), GlyphFrame.facing(dir), origin, r.scale(), ink[0], ink[1], ink[2]);
    }

    /** What a spell does on gear (see the class's notes). */
    public static Use use(SpellProgram p) {
        return switch (p.form()) {
            // earthworks belong to the pick and the shovel head, not to armour or a blade, and a dragon comes to nobody's sleeve
            case FIZZLE, CRUSH, RESTORE, OBLIVION, BORE, STAIR, VEIN, SHORE, ROPE, WATER_DRAGON -> Use.NONE;
            case CENTER_SIGN -> p.centerSign() == SignType.WINDOW ? Use.NONE : Use.STEADY;
            case MANIFEST, LIFT, RAIN -> Use.STEADY;
            case BEAM, SPILL, BOLTS, BIRD, BURST, PULL, PETRIFY, CURSE -> Use.STRIKE;
        };
    }

    /** What the glyph on this piece does, or null for none. */
    public static Use use(ItemStack stack) {
        Read r = read(stack);
        return r == null ? null : use(compileAt(r, new Vec3(0, 1, 0), Vec3.ZERO));
    }

    /** Whether the glyph on a piece reads as forbidden magic (for the knights' rite). */
    public static boolean forbidden(Page page, PageKind kind) {
        Read r = read(page, kind);
        return r != null && Taboo.forbidden(compileAt(r, new Vec3(0, 1, 0), Vec3.ZERO));
    }

    /** The glyph on a piece was drawn on: a chime when it reads as a closed ring, as on the soles. */
    public static void drawn(ServerPlayer player, ItemStack stack) {
        if (read(stack) == null) return;
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.8f, 1.8f);
    }

    // ---- where each kind is at work ----------------------------------------------------------------------------

    static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.MAINHAND};

    public static PageKind kindFor(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> PageKind.HELMET;
            case CHEST -> PageKind.CHESTPLATE;
            case LEGS -> PageKind.LEGGINGS;
            case MAINHAND -> PageKind.BLADE;
            default -> null;
        };
    }

    /** The piece in that slot when it is gear of the slot's kind with a glyph on it, else empty. */
    public static ItemStack glyphed(LivingEntity e, EquipmentSlot slot) {
        ItemStack st = e.getItemBySlot(slot);
        PageKind k = PageKind.of(st);
        if (k == null || k != kindFor(slot)) return ItemStack.EMPTY;
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        return gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty() ? ItemStack.EMPTY : st;
    }

    private static Page pageOf(ItemStack st) {
        GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
        return gp == null || gp.pages().isEmpty() ? Page.EMPTY : gp.page(0);
    }

    // ---- lasting spells -----------------------------------------------------------------------------------------

    private static final class Lit {
        final Page page;
        final ActiveSpell spell;
        int ticks;
        Lit(Page page, ActiveSpell spell) { this.page = page; this.spell = spell; }
    }

    private static final Map<UUID, Map<EquipmentSlot, Lit>> LIT = new HashMap<>();
    private static final Map<UUID, Map<EquipmentSlot, Long>> READY = new HashMap<>();
    /** Glyphs already lit once by each witch, so only the first lighting rolls for a misfire. */
    private static final Map<UUID, Set<Integer>> PROVEN = new HashMap<>();

    /** The lasting spell running from the glyph in that slot, or null (for tests). */
    public static ActiveSpell lit(Player p, EquipmentSlot slot) {
        Map<EquipmentSlot, Lit> m = LIT.get(p.getUUID());
        Lit l = m == null ? null : m.get(slot);
        return l == null || l.spell.stopped() ? null : l.spell;
    }

    static void forget(Player p) {
        Map<EquipmentSlot, Lit> m = LIT.remove(p.getUUID());
        if (m != null && p.level() instanceof ServerLevel level) for (Lit l : m.values()) GlyphService.stop(level, l.spell);
        READY.remove(p.getUUID());
    }

    static void onTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p) tick(p);
    }

    /** Each tick of a witch: her gear's lasting spells kept going, worn, and washed. */
    public static void tick(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator()) {
            if (LIT.containsKey(p.getUUID())) forget(p);
            return;
        }
        if (p.tickCount % 10 != 0) return;
        Map<EquipmentSlot, Lit> lit = LIT.get(p.getUUID());
        for (EquipmentSlot slot : SLOTS) {
            ItemStack st = glyphed(p, slot);
            Page page = st.isEmpty() ? null : pageOf(st);
            Lit l = lit == null ? null : lit.get(slot);
            if (l != null && (l.spell.stopped() || l.page != page)) {
                if (!l.spell.stopped()) GlyphService.stop(p.serverLevel(), l.spell);
                lit.remove(slot);
                l = null;
            }
            if (page == null) continue;
            if (wash(p, slot, st)) continue;
            if (l == null) {
                ActiveSpell s = light(p, slot, st, page);
                if (s != null) {
                    if (lit == null) LIT.put(p.getUUID(), lit = new EnumMap<>(EquipmentSlot.class));
                    lit.put(slot, new Lit(page, s));
                }
                continue;
            }
            l.ticks += 10;
            if (l.ticks >= 1200) {
                l.ticks = 0;
                GearWear.wear(st, 1);
            }
        }
        if (lit != null && lit.isEmpty()) LIT.remove(p.getUUID());
    }

    /**
     * Water washes a glyph not drawn in waterproof ink off at once, as it ruins the sylph shoes: the helmet's and the held
     * weapon's under water, the rest once the wearer wades in. Rain wears it a step every {@link #RAIN_TICKS} ticks.
     * Whether it is gone.
     */
    private static boolean wash(ServerPlayer p, EquipmentSlot slot, ItemStack st) {
        Page page = pageOf(st);
        if (page.strokes().stream().allMatch(s -> s.ink().waterproof)) return false;
        boolean high = slot == EquipmentSlot.HEAD || slot == EquipmentSlot.MAINHAND;
        boolean wet = high ? p.isEyeInFluid(FluidTags.WATER) : p.isInWater();
        if (wet) {
            PageService.save(st, PageKind.of(st), GlyphPages.blank(1));
            ServerLevel level = p.serverLevel();
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.8f);
            level.sendParticles(ParticleTypes.BUBBLE, p.getX(), p.getY() + (high ? 1.5 : 0.8), p.getZ(), 10, 0.2, 0.2, 0.2, 0.02);
            return true;
        }
        if (p.isInWaterOrRain() && p.tickCount % RAIN_TICKS == 0) return !GearWear.wear(st, 1);
        return false;
    }

    private static Vec3 origin(Player p, Vec3 look) {
        return p.getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
    }

    /** Starts the lasting spell of the glyph on a piece, if it has one. */
    private static ActiveSpell light(ServerPlayer p, EquipmentSlot slot, ItemStack st, Page page) {
        Read r = read(page, PageKind.of(st));
        if (r == null) return null;
        Vec3 look = p.getLookAngle();
        SpellProgram program = compileAt(r, look, origin(p, look));
        if (use(program) != Use.STEADY) return null;
        ServerLevel level = p.serverLevel();
        if (MemoryFog.forgets(p, program)) {
            Forgetting.rubOut(st, 0);
            MemoryFog.bloom(level, p.getEyePosition());
            return null;
        }
        ActiveSpell s = GlyphService.startSpell(level, null, program, p, true);
        s.cycles = true;
        s.keepWhile = e -> e == p && glyphed(p, slot) == st && pageOf(st) == page;
        Set<Integer> proven = PROVEN.computeIfAbsent(p.getUUID(), k -> new HashSet<>());
        s.quiet = !proven.add(System.identityHashCode(page) ^ page.strokes().size());
        level.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.RING_IGNITE.get(), SoundSource.PLAYERS, 0.35f, 1.5f);
        MagicTrigger.cast(p, program, "gear");
        return s;
    }

    // ---- spells that strike ------------------------------------------------------------------------------------

    static void onAttack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getTarget() instanceof LivingEntity target && target.isAlive())
            struck(p, EquipmentSlot.MAINHAND, target);
    }

    static void onHurt(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getSource().getEntity() instanceof LivingEntity by) || by == p) return;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS})
            struck(p, slot, by);
    }

    /**
     * The glyph in that slot fires at {@code target}, if it strikes and its piece is ready: a weapon's when a swing
     * connects, armour's when its wearer is struck. Whether it fired.
     */
    public static boolean struck(ServerPlayer p, EquipmentSlot slot, LivingEntity target) {
        ItemStack st = glyphed(p, slot);
        if (st.isEmpty()) return false;
        Read r = read(st);
        if (r == null) return false;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Map<EquipmentSlot, Long> ready = READY.computeIfAbsent(p.getUUID(), k -> new EnumMap<>(EquipmentSlot.class));
        Long at = ready.get(slot);
        if (at != null && now < at) return false;
        Vec3 aim = target.getBoundingBox().getCenter().subtract(p.getEyePosition());
        Vec3 look = aim.lengthSqr() < 1e-4 ? p.getLookAngle() : aim.normalize();
        Vec3 o = origin(p, look);
        SpellProgram program = compileAt(r, look, o);
        if (use(program) != Use.STRIKE) return false;
        ready.put(slot, now + (slot == EquipmentSlot.MAINHAND ? WEAPON_COOLDOWN : ARMOUR_COOLDOWN));
        Witnesses.saw(p);
        if (MemoryFog.forgets(p, program)) {
            Forgetting.rubOut(st, 0);
            MemoryFog.bloom(level, o);
            return false;
        }
        ActiveSpell s = GlyphService.startSpell(level, null, program, p, true);
        s.aimAt = target;
        s.keepWhile = e -> e == p;
        if (program.form() == Form.BEAM || program.form() == Form.SPILL || program.form() == Form.PULL)
            s.ticksLeft = Math.min(s.ticksLeft, BURST_TICKS);
        else s.ticksLeft = Math.min(s.ticksLeft, PageService.HELD_TICKS);
        Taboo.cast(p, program);
        MagicTrigger.cast(p, program, "gear");
        level.playSound(null, p.getX(), p.getY(), p.getZ(), ModSounds.RING_IGNITE.get(), SoundSource.PLAYERS, 0.6f, 1.3f);
        GearWear.wear(st, 1);
        return true;
    }

    /** For tests: lets every piece of this witch fire again at once. */
    public static void ready(Entity p) {
        READY.remove(p.getUUID());
    }
}
