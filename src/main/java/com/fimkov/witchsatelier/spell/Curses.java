package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.Taboo;
import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.recognize.GlyphAnalyzer;
import com.fimkov.witchsatelier.glyph.recognize.GlyphReading;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.spell.SpellProgram.Curse;
import com.fimkov.witchsatelier.spell.SpellProgram.Form;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Holder;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The forbidden library: magic on bodies, minds, time and space, which the Pact bans and the Knights Moralis hunt
 * (casting adds Taboo, see {@link Taboo#weight}). Each curse is cast once: from the hand on the creature under the aim,
 * from a surface on everything standing in the ring. What a curse leaves on its victim is kept here, by creature,
 * and wears off by itself; none of it is saved, so a restart lifts every curse.
 */
public final class Curses {
    private Curses() {}

    private static final class Mark {
        final Curse curse;
        final UUID by;
        final long until;
        int budget;
        Vec3 anchor;

        Mark(Curse curse, UUID by, long until) {
            this.curse = curse;
            this.by = by;
            this.until = until;
        }
    }

    private static final Map<Entity, EnumMap<Curse, Mark>> MARKS = new WeakHashMap<>();

    private static final ResourceLocation SCALED_HEALTH = id("scalewolf_health"), SCALED_DAMAGE = id("scalewolf_damage"),
            SCALED_SIZE = id("scalewolf_size"), SCALED_SPEED = id("scalewolf_speed"), BRITTLE_ARMOR = id("brittle_armor"),
            BRITTLE_TOUGHNESS = id("brittle_toughness");

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, path);
    }

    /** Ticks a curse holds its victim. */
    static int length(Curse c, boolean player) {
        return switch (c) {
            case SCALEWOLF -> player ? 400 : 1200;
            case BLIGHT -> 600;
            case STOLEN_BREATH -> 160;
            case MARIONETTE -> player ? 80 : 400;
            case DREAD -> player ? 120 : 200;
            case BRITTLE -> 200;
            case LEECH -> 100;
            default -> 0;
        };
    }

    public static boolean has(Entity e, Curse c) {
        var m = MARKS.get(e);
        Mark k = m == null ? null : m.get(c);
        return k != null && e.level().getGameTime() < k.until;
    }

    // ---- casting ----

    static void run(ServerLevel level, ActiveSpell s) {
        SpellProgram p = s.program;
        if (p.curse() == null) return;
        LivingEntity by = s.casterEntity(level);
        if (s.age() == 1) thorns(level, s);
        switch (p.curse()) {
            case SPIKE -> spike(level, s);
            case LABYRINTH -> labyrinth(level, s, by);
            case TWIN_BOTTLE -> twin(level, s);
            case TIME_REVERSAL -> { if (s.age() == 1 && by instanceof ServerPlayer sp) reverse(sp); }
            case SKIN_GLYPH -> { if (s.age() == 1 && by instanceof ServerPlayer sp) inscribeSkin(sp); }
            case DREAD -> { if (s.age() == 1) dread(level, s, by); }
            default -> {
                if (s.age() != 1) return;
                for (LivingEntity t : targets(level, s, by)) lay(level, p.curse(), t, by, p.origin());
            }
        }
    }

    /** The darker ink of a forbidden ring: short thorny marks breaking out of its rim. */
    private static void thorns(ServerLevel level, ActiveSpell s) {
        SpellProgram p = s.program;
        double r = Math.max(0.4, p.radius());
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI * 2 / 14;
            Vec3 out = s.frame.planeVector(Math.cos(a), Math.sin(a));
            Vec3 at = p.origin().add(out.scale(r));
            level.sendParticles(Drawn.smoke(ParticleTypes.SMOKE, 0.7f), at.x, at.y, at.z, 0, out.x * 0.05, out.y * 0.05, out.z * 0.05, 1);
        }
        level.sendParticles(ParticleTypes.SQUID_INK, p.origin().x, p.origin().y, p.origin().z, 6, r * 0.3, 0.1, r * 0.3, 0.01);
        level.playSound(null, p.origin().x, p.origin().y, p.origin().z, SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.HOSTILE, 0.35f, 1.6f);
    }

    /** Who a curse takes: the creature under the aim from the hand, everyone standing in the ring from a surface. */
    static List<LivingEntity> targets(ServerLevel level, ActiveSpell s, LivingEntity by) {
        SpellProgram p = s.program;
        if (s.handheld) {
            LivingEntity t = s.firstAlong(level, p.origin(), p.direction(), 16, 0.9);
            return t == null ? List.of() : List.of(t);
        }
        Vec3 o = p.origin(), n = p.normal();
        double r = Math.max(1.2, p.radius() * 1.5);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o.add(n.scale(2))).inflate(r), LivingEntity::isAlive)) {
            if (e.isSpectator() || SpellHits.spared(e, by)) continue;
            Vec3 rel = e.position().subtract(o);
            double along = rel.dot(n);
            if (along < -0.6 || along > 2.2 || rel.subtract(n.scale(along)).length() > r) continue;
            out.add(e);
        }
        return out;
    }

    /** Lays curse {@code c} on {@code t}. Bosses shrug off the curses that would change their body. */
    static void lay(ServerLevel level, Curse c, LivingEntity t, LivingEntity by, Vec3 anchor) {
        if (SpellHits.spared(t, by)) return;
        boolean player = t instanceof Player;
        if (SpellHits.immovable(t) && (c == Curse.SCALEWOLF || c == Curse.MARIONETTE)) return;
        if (c == Curse.STOLEN_BREATH && (t.canBreatheUnderwater() || t.isInvertedHealAndHarm())) return;
        if (c == Curse.MARIONETTE && !(t instanceof Mob) && !player) return;
        Mark m = new Mark(c, by == null ? null : by.getUUID(), level.getGameTime() + length(c, player));
        m.anchor = anchor;
        m.budget = 3;
        MARKS.computeIfAbsent(t, k -> new EnumMap<>(Curse.class)).put(c, m);
        switch (c) {
            case SCALEWOLF -> {
                if (player) modify(t, Attributes.MOVEMENT_SPEED, SCALED_SPEED, 0.3);
                else {
                    modify(t, Attributes.MAX_HEALTH, SCALED_HEALTH, -0.5);
                    modify(t, Attributes.ATTACK_DAMAGE, SCALED_DAMAGE, -1);
                    modify(t, Attributes.SCALE, SCALED_SIZE, -0.25);
                    if (t.getHealth() > t.getMaxHealth()) t.setHealth(t.getMaxHealth());
                    if (t instanceof Mob mob) mob.setTarget(null);
                }
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()), t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 20, 0.3, 0.4, 0.3, 0.05);
            }
            case BRITTLE -> {
                modify(t, Attributes.ARMOR, BRITTLE_ARMOR, -1);
                modify(t, Attributes.ARMOR_TOUGHNESS, BRITTLE_TOUGHNESS, -1);
                level.sendParticles(Drawn.star(ParticleTypes.END_ROD), t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
                level.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1f, 0.6f);
            }
            case MARIONETTE -> {
                if (t instanceof Mob mob) mob.setTarget(null);
            }
            default -> {}
        }
        level.sendParticles(ParticleTypes.SQUID_INK, t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 6, 0.25, 0.3, 0.25, 0.01);
    }

    private static void modify(LivingEntity t, Holder<Attribute> attr, ResourceLocation id, double amount) {
        AttributeInstance a = t.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(id);
        a.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void unmodify(LivingEntity t, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance a = t.getAttribute(attr);
        if (a != null) a.removeModifier(id);
    }

    /** Spike: three stone spikes at lethal speed along the aim, one every four ticks. */
    private static void spike(ServerLevel level, ActiveSpell s) {
        if ((s.age() - 1) % 4 != 0 || s.age() > 9) return;
        SpellProgram p = s.program;
        Vec3 from = p.origin().add(p.direction().scale(0.5));
        s.hitscan(level, from, p.direction(), 30, 12f, 1);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DRIPSTONE_BLOCK.defaultBlockState()), from.x, from.y, from.z, 8, 0.1, 0.1, 0.1, 0.2);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.POINTED_DRIPSTONE_LAND, SoundSource.HOSTILE, 1f, 1.4f);
    }

    /** Dread: the creatures near the ring (from the hand, near the witch) are seized with fear: monsters flee, witches see darkness. */
    private static void dread(ServerLevel level, ActiveSpell s, LivingEntity by) {
        SpellProgram p = s.program;
        Vec3 o = s.handheld && by != null ? by.position() : p.origin();
        double r = s.handheld ? 10 : Math.min(16, 6 + p.radius() * 2);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(o, o).inflate(r), LivingEntity::isAlive)) {
            if (e.position().distanceTo(o) > r || SpellHits.spared(e, by)) continue;
            if (e instanceof Player pl) {
                pl.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0));
                pl.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                lay(level, Curse.DREAD, e, by, o);
            } else if (e instanceof Enemy && e instanceof PathfinderMob) {
                lay(level, Curse.DREAD, e, by, o);
            }
        }
        level.sendParticles(Drawn.smoke(ParticleTypes.LARGE_SMOKE, 1.2f), o.x, o.y + 0.5, o.z, 20, r * 0.3, 0.3, r * 0.3, 0.02);
        level.playSound(null, o.x, o.y, o.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.2f, 0.7f);
    }

    /** Illusory Labyrinth: for fifteen seconds whatever walks out of the ring walks back in at its far side. */
    private static void labyrinth(ServerLevel level, ActiveSpell s, LivingEntity by) {
        SpellProgram p = s.program;
        @SuppressWarnings("unchecked")
        Map<Integer, Boolean> inside = s.curseState instanceof Map<?, ?> m ? (Map<Integer, Boolean>) m : new HashMap<>();
        s.curseState = inside;
        if (s.curseAnchor == null) s.curseAnchor = s.handheld && by != null ? by.position() : p.origin();
        Vec3 c = s.curseAnchor;
        double r = Math.max(4, Math.min(14, p.radius() * 3 + 2));
        if (s.age() % 4 == 0) {
            for (int k = 0; k < 24; k++) {
                double a = k * Math.PI * 2 / 24 + s.age() * 0.01;
                level.sendParticles(ParticleTypes.WHITE_ASH, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0.05, 0.2, 0.05, 0);
            }
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 4, 6, r + 4), LivingEntity::isAlive)) {
            if (e.isSpectator() || SpellHits.spared(e, by)) continue;
            Vec3 rel = e.position().subtract(c);
            double d = Math.hypot(rel.x, rel.z);
            boolean in = d <= r;
            Boolean was = inside.put(e.getId(), in);
            if (in || was == null || !was) continue;
            Vec3 back = new Vec3(-rel.x / d, 0, -rel.z / d).scale(r - 0.8);
            Vec3 to = c.add(back.x, e.getY() - c.y, back.z);
            for (int up = 0; up < 3 && !level.noCollision(e, e.getBoundingBox().move(to.subtract(e.position()))); up++) to = to.add(0, 1, 0);
            e.teleportTo(to.x, to.y, to.z);
            e.setDeltaMovement(e.getDeltaMovement().scale(0.3));
            inside.put(e.getId(), true);
            level.sendParticles(ParticleTypes.WHITE_ASH, to.x, to.y + 1, to.z, 12, 0.3, 0.5, 0.3, 0.01);
            level.playSound(null, to.x, to.y, to.z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.HOSTILE, 0.5f, 0.6f);
        }
    }

    // ---- Twin Bottle ----

    /** Twin Bottle: two of the caster's rings drawn this way are bound; a liquid poured into the one comes out of the other. */
    private static void twin(ServerLevel level, ActiveSpell s) {
        if (s.handheld || s.plane == null) { s.ticksLeft = 1; return; }
        ActiveSpell other = s.curseState instanceof ActiveSpell o && !o.stopped() ? o : null;
        if (other == null) {
            s.curseState = null;
            for (ActiveSpell a : GlyphService.activeSpells(level)) {
                if (a == s || a.stopped() || a.program.curse() != Curse.TWIN_BOTTLE || a.handheld) continue;
                if (s.caster == null ? a.caster != null : !s.caster.equals(a.caster)) continue;
                if (a.curseState instanceof ActiveSpell bound && !bound.stopped()) continue;
                a.curseState = s;
                s.curseState = a;
                other = a;
                break;
            }
        }
        if (other == null) return;
        if (s.age() % 5 != 0) return;
        pour(level, s, other);
    }

    private static BlockPos mouth(ActiveSpell s) {
        return BlockPos.containing(s.program.origin().add(s.program.normal().scale(0.5)));
    }

    private static void pour(ServerLevel level, ActiveSpell from, ActiveSpell to) {
        // a ring on a ship ticks in world space (ActiveSpell#tickOnShip): its mouth is not on the ship's blocks
        if (from.onShipNow() || to.onShipNow()) return;
        BlockPos a = mouth(from), b = mouth(to);
        FluidState f = level.getFluidState(a);
        if (f.isEmpty() || !f.isSource() || !level.getBlockState(b).canBeReplaced() || !level.getFluidState(b).isEmpty()) return;
        if (!com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, b, from.caster, false)) return;
        level.setBlock(b, f.createLegacyBlock(), 3);
        level.setBlock(a, Blocks.AIR.defaultBlockState(), 3);
        level.sendParticles(Drawn.drop(ParticleTypes.DRIPPING_WATER), b.getX() + 0.5, b.getY() + 0.8, b.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0);
        level.playSound(null, b, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8f, 0.8f);
    }

    // ---- Time Reversal ----

    private record Snap(long time, ResourceKey<Level> dim, Vec3 pos, float health) {}
    private static final Map<UUID, ArrayDeque<Snap>> PAST = new HashMap<>();
    private static final int BACK = 100;

    /** Time Reversal: the witch is put back where she stood five seconds ago, with the health she had then. */
    static boolean reverse(ServerPlayer p) {
        ArrayDeque<Snap> past = PAST.get(p.getUUID());
        if (past == null) return false;
        long want = p.level().getGameTime() - BACK;
        Snap then = null;
        for (Snap s : past) if (s.time() <= want && s.dim() == p.level().dimension()) then = s;
        if (then == null) return false;
        ServerLevel level = p.serverLevel();
        level.sendParticles(ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        p.teleportTo(then.pos().x, then.pos().y, then.pos().z);
        p.resetFallDistance();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.setHealth(Math.max(1, then.health()));
        level.sendParticles(ParticleTypes.WHITE_ASH, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.6f, 1.8f);
        return true;
    }

    /** Records every player's place and health a few times a second, for Time Reversal. */
    private static void remember(ServerLevel level) {
        if (level.getGameTime() % 5 != 0) return;
        for (ServerPlayer p : level.players()) {
            ArrayDeque<Snap> past = PAST.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
            past.addLast(new Snap(level.getGameTime(), level.dimension(), p.position(), p.getHealth()));
            while (past.size() > BACK / 5 + 4) past.removeFirst();
        }
    }

    // ---- Skin Glyph ----

    public static final String SKIN = "witchsatelier_skin", SKIN_AT = "witchsatelier_skin_at";
    public static final int SKIN_COOLDOWN = 600;

    /**
     * Skin Glyph: the glyph on the page in the witch's other hand is inked into her arm. From then on, with no page in
     * hand, the quick-close key casts it at once, no more than once in thirty seconds. Death or the knights' rite takes it off.
     */
    static boolean inscribeSkin(ServerPlayer p) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack st = p.getItemInHand(hand);
            GlyphPages gp = st.get(ModComponents.GLYPH_PAGES.get());
            if (gp == null || gp.pages().isEmpty()) continue;
            GlyphPages.Page page = gp.page(gp.current());
            GlyphReading r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK, page.version());
            if (!r.closed()) continue;
            SpellProgram prog = SpellCompiler.compile(r, GlyphFrame.facing(new Vec3(0, 0, 1)), Vec3.ZERO, 1, 1, 1, 0);
            if (prog.form() == Form.FIZZLE || prog.curse() == Curse.SKIN_GLYPH) continue;
            Tag t = GlyphPages.Page.CODEC.encodeStart(NbtOps.INSTANCE, page).result().orElse(null);
            if (t == null) continue;
            p.getPersistentData().put(SKIN, t);
            p.getPersistentData().remove(SKIN_AT);
            p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.2, p.getZ(), 12, 0.2, 0.3, 0.2, 0.01);
            return true;
        }
        return false;
    }

    public static boolean hasSkin(Player p) {
        return p.getPersistentData().contains(SKIN);
    }

    public static void clearSkin(Player p) {
        p.getPersistentData().remove(SKIN);
        p.getPersistentData().remove(SKIN_AT);
    }

    /** The quick-close key with no page in hand: casts the glyph inked on the skin, if it has rested long enough. */
    public static boolean castSkin(ServerPlayer p) {
        if (!hasSkin(p)) return false;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime(), at = p.getPersistentData().getLong(SKIN_AT);
        if (at > 0 && now - at < SKIN_COOLDOWN && now >= at) return false;
        GlyphPages.Page page = GlyphPages.Page.CODEC.parse(NbtOps.INSTANCE, p.getPersistentData().get(SKIN)).result().orElse(null);
        if (page == null) { clearSkin(p); return false; }
        GlyphReading r = GlyphAnalyzer.analyze(PageService.pointsOf(page), PageService.PAGE_INK, page.version());
        Vec3 look = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(look.scale(0.9)).subtract(0, 0.25, 0);
        SpellProgram program = SpellCompiler.compile(r, GlyphFrame.facing(look), origin, 1, 1, 1, 0);
        if (program.form() == Form.FIZZLE || program.curse() == Curse.SKIN_GLYPH) return false;
        if (com.fimkov.witchsatelier.entity.MemoryFog.forgets(p, program)) { clearSkin(p); return false; }
        var spell = GlyphService.startSpell(level, null, program, p, true);
        spell.ticksLeft = Math.min(spell.ticksLeft, 200);
        p.getPersistentData().putLong(SKIN_AT, now);
        Taboo.add(p, Taboo.weight(program));
        level.sendParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1.2, p.getZ(), 8, 0.2, 0.3, 0.2, 0.01);
        return true;
    }

    // ---- ticking what curses leave ----

    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        remember(level);
        if (MARKS.isEmpty()) return;
        long now = level.getGameTime();
        List<Runnable> later = new ArrayList<>();
        for (var en : new ArrayList<>(MARKS.entrySet())) {
            Entity ent = en.getKey();
            if (ent.level() != level || !(ent instanceof LivingEntity t)) continue;
            var marks = en.getValue();
            for (var it = marks.values().iterator(); it.hasNext(); ) {
                Mark m = it.next();
                if (!t.isAlive() || now >= m.until) {
                    lift(t, m.curse);
                    it.remove();
                    continue;
                }
                tick(level, t, m, now, later);
            }
            if (marks.isEmpty()) MARKS.remove(ent);
        }
        later.forEach(Runnable::run);
    }

    private static Entity who(ServerLevel level, UUID id) {
        if (id == null) return null;
        Entity e = level.getPlayerByUUID(id);
        return e != null ? e : level.getEntity(id);
    }

    private static void tick(ServerLevel level, LivingEntity t, Mark m, long now, List<Runnable> later) {
        Entity by = who(level, m.by);
        switch (m.curse) {
            case SCALEWOLF -> {
                if (t instanceof Mob mob && mob.getTarget() != null) mob.setTarget(null);
                if (now % 10 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD.defaultBlockState()),
                        t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 2, 0.25, 0.3, 0.25, 0.02);
            }
            case BLIGHT -> {
                if (now % 40 == 0) SpellHits.hurt(level, t, by, level.damageSources().source(DamageTypes.MAGIC, by), 1f);
                if (now % 10 == 0) level.sendParticles(Drawn.smoke(ParticleTypes.SMOKE, 0.6f), t.getX(), t.getY() + t.getBbHeight() * 0.7, t.getZ(), 1, 0.2, 0.2, 0.2, 0.005);
                if (m.budget > 0 && (m.until - now) % 200 == 0) {
                    LivingEntity next = null;
                    double best = 9;
                    for (LivingEntity n : level.getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(3), LivingEntity::isAlive)) {
                        if (n == t || has(n, Curse.BLIGHT) || n.isSpectator() || (by != null && SpellHits.spared(n, by))) continue;
                        double d = n.distanceToSqr(t);
                        if (d < best) { best = d; next = n; }
                    }
                    if (next != null) {
                        LivingEntity caught = next;
                        int left = --m.budget;
                        later.add(() -> {
                            Mark n = new Mark(Curse.BLIGHT, m.by, now + length(Curse.BLIGHT, caught instanceof Player));
                            n.budget = left;
                            MARKS.computeIfAbsent(caught, k -> new EnumMap<>(Curse.class)).put(Curse.BLIGHT, n);
                        });
                    }
                }
            }
            case STOLEN_BREATH -> {
                t.setAirSupply(Math.max(-20, t.getAirSupply() - 5));
                if (t.getAirSupply() <= -20 && now % 20 == 0) SpellHits.hurt(level, t, by, DamageTypes.DROWN, 2f);
                if (now % 5 == 0) level.sendParticles(ParticleTypes.BUBBLE_POP, t.getX(), t.getEyeY(), t.getZ(), 2, 0.15, 0.1, 0.15, 0.01);
            }
            case MARIONETTE -> {
                if (t instanceof Player pl) {
                    Vec3 to = (by != null ? by.position() : m.anchor).subtract(pl.position());
                    if (to.length() > 1.2) {
                        pl.setDeltaMovement(pl.getDeltaMovement().add(new Vec3(to.x, 0, to.z).normalize().scale(0.12)));
                        pl.hurtMarked = true;
                    }
                } else if (t instanceof Mob mob && now % 10 == 0) {
                    LivingEntity cur = mob.getTarget();
                    if (cur == null || !cur.isAlive() || (by != null && (cur == by || SpellHits.spared(cur, by)))) {
                        LivingEntity foe = null;
                        double best = 16 * 16;
                        for (LivingEntity n : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(16), n -> n instanceof Enemy && n.isAlive())) {
                            if (n == mob || has(n, Curse.MARIONETTE) || (by != null && SpellHits.spared(n, by))) continue;
                            double d = n.distanceToSqr(mob);
                            if (d < best) { best = d; foe = n; }
                        }
                        mob.setTarget(foe);
                    }
                }
                if (now % 10 == 0) level.sendParticles(ParticleTypes.WHITE_ASH, t.getX(), t.getY() + t.getBbHeight() + 0.6, t.getZ(), 3, 0.15, 0.4, 0.15, 0);
            }
            case DREAD -> {
                if (t instanceof PathfinderMob mob && now % 10 == 0) {
                    SpellHits.daze(level, mob, by, 20);
                    Vec3 away = mob.position().subtract(m.anchor);
                    away = new Vec3(away.x, 0, away.z);
                    away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                    Vec3 to = mob.position().add(away.scale(10));
                    mob.getNavigation().moveTo(to.x, to.y, to.z, 1.4);
                }
            }
            case LEECH -> {
                if (now % 10 == 0 && by instanceof LivingEntity drinker && drinker.isAlive() && drinker.distanceTo(t) < 20) {
                    if (SpellHits.magic(level, t, drinker, 1f)) drinker.heal(1f);
                    Vec3 a = t.getBoundingBox().getCenter(), b = drinker.getBoundingBox().getCenter();
                    for (int i = 1; i < 8; i++) {
                        Vec3 at = a.add(b.subtract(a).scale(i / 8.0));
                        level.sendParticles(new DustParticleOptions(new Vector3f(0.35f, 0.02f, 0.04f), 0.7f), at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
                    }
                }
            }
            default -> {}
        }
    }

    private static void lift(LivingEntity t, Curse c) {
        switch (c) {
            case SCALEWOLF -> {
                unmodify(t, Attributes.MOVEMENT_SPEED, SCALED_SPEED);
                unmodify(t, Attributes.MAX_HEALTH, SCALED_HEALTH);
                unmodify(t, Attributes.ATTACK_DAMAGE, SCALED_DAMAGE);
                unmodify(t, Attributes.SCALE, SCALED_SIZE);
            }
            case BRITTLE -> {
                unmodify(t, Attributes.ARMOR, BRITTLE_ARMOR);
                unmodify(t, Attributes.ARMOR_TOUGHNESS, BRITTLE_TOUGHNESS);
            }
            default -> {}
        }
    }

    // ---- events ----

    /** A blighted body does not heal by itself. */
    public static void onHeal(net.neoforged.neoforge.event.entity.living.LivingHealEvent e) {
        if (has(e.getEntity(), Curse.BLIGHT)) e.setCanceled(true);
    }

    /** Milk washes the blight out. */
    public static void onUseFinish(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish e) {
        if (!e.getItem().is(Items.MILK_BUCKET)) return;
        var m = MARKS.get(e.getEntity());
        if (m != null) m.remove(Curse.BLIGHT);
    }

    /** A puppet never turns on its puppeteer or the puppeteer's friends. */
    public static void onChangeTarget(net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent e) {
        var marks = MARKS.get(e.getEntity());
        Mark m = marks == null ? null : marks.get(Curse.MARIONETTE);
        LivingEntity to = e.getNewAboutToBeSetTarget();
        if (m != null && to != null && e.getEntity().level() instanceof ServerLevel sl && sl.getGameTime() < m.until) {
            Entity by = who(sl, m.by);
            if (to.getUUID().equals(m.by) || (by != null && SpellHits.spared(to, by))) e.setCanceled(true);
        }
        Mark w = marks == null ? null : marks.get(Curse.SCALEWOLF);
        if (w != null && to != null && e.getEntity().level().getGameTime() < w.until) e.setCanceled(true);
    }

    /** A witch turned scaled beast cannot use items or blocks. */
    public static void onInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent e) {
        if (!(e instanceof net.neoforged.bus.api.ICancellableEvent c) || !has(e.getEntity(), Curse.SCALEWOLF)) return;
        if (e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty
                || e instanceof net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickEmpty) return;
        c.setCanceled(true);
    }

    public static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e) {
        if (has(e.getPlayer(), Curse.SCALEWOLF)) e.setCanceled(true);
    }

    public static void onLeave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        PAST.remove(e.getEntity().getUUID());
    }
}
