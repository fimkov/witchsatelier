package com.fimkov.witchsatelier.spell;

import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import com.fimkov.witchsatelier.platform.event.LivingChangeTargetEvent;
import com.fimkov.witchsatelier.registry.CommonTags;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Every hurt, burn and shove a spell gives a creature goes through here, so that spells treat everyone the same way:
 * <ul>
 *     <li>the damage is the caster's (kill credit, and the server's pvp rule holds for spells as for swords);</li>
 *     <li>the caster, the caster's tamed animals and villagers are spared, and other players too while pvp is off;</li>
 *     <li>hits that land while the target is still flinching from the last one are merged rather than lost, up to
 *     {@link #MERGE_CAP} times the first hit of that window, so a volley counts but cannot pile up without end;</li>
 *     <li>shoves respect knockback resistance, and bosses are never lifted or thrown;</li>
 *     <li>only friends are caught from a fall: wind does not save an enemy from the ground.</li>
 * </ul>
 */
public final class SpellHits {
    private SpellHits() {}

    /** The hits on one target within one flinch window add up to at most this many times the window's first hit. */
    public static final float MERGE_CAP = 2.5f;
    /** Ticks a merge window lasts: the vanilla flinch time a hurt sets. */
    private static final int WINDOW = 10;

    private record Window(long start, float first, float dealt) {}
    private static final Map<Entity, Window> WINDOWS = new WeakHashMap<>();

    /**
     * The caster of the spell being run right now, set by {@link #runFor} while that spell ticks. A glyph keeps working
     * while its author is offline or in another dimension; the author is then no loaded entity, and every hurt in the
     * spell gets a null caster. This lets {@link #spared(Entity, Entity)} still spare the author's own animals,
     * villagers and (with pvp off) other players by the author's UUID. Server thread only.
     */
    private static UUID running;

    /** Runs {@code body} as the spell of {@code caster} (null for an unowned glyph). */
    public static <T> T runFor(UUID caster, java.util.function.Supplier<T> body) {
        UUID before = running;
        running = caster;
        try {
            return body.get();
        } finally {
            running = before;
        }
    }

    /** True when the spell must leave {@code target} alone. {@code caster} may be null (an unowned glyph). */
    public static boolean spared(Entity target, Entity caster) {
        if (caster == null) return running != null && sparedByAbsent(target, running);
        if (target == caster || target.getUUID().equals(caster.getUUID())) return true;
        if (target instanceof OwnableEntity own && caster.getUUID().equals(own.getOwnerUUID())) return true;
        if (target instanceof AbstractVillager) return true;
        // knights of the order cast through each other's lines, never at each other
        if (target instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity && caster instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity) return true;
        // nor at the people of Kalhn, whom they are there to protect, nor these at them or at one another
        if (target instanceof com.fimkov.witchsatelier.entity.TownWitchEntity && (caster instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity || caster instanceof com.fimkov.witchsatelier.entity.TownWitchEntity)
                || target instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity && caster instanceof com.fimkov.witchsatelier.entity.TownWitchEntity) return true;
        if (target instanceof Player && caster instanceof Player && target.level() instanceof ServerLevel sl
                && !sl.getServer().isPvpAllowed()) return true;
        return false;
    }

    /** Spared, by the caster's UUID when the caster is not loaded. */
    public static boolean spared(Entity target, UUID caster, ServerLevel level) {
        if (caster == null) return false;
        if (target.getUUID().equals(caster)) return true;
        Entity who = level.getPlayerByUUID(caster);
        if (who == null) who = level.getEntity(caster);
        if (who != null) return spared(target, who);
        return sparedByAbsent(target, caster);
    }

    /**
     * Spared by a caster who is not loaded here: offline, or in another dimension. The caster, the caster's animals and
     * villagers are spared as always. A caster who is a player (online elsewhere, or offline) is still a
     * player for the pvp rule, so an offline witch's trap does not hurt other players while pvp is off.
     */
    static boolean sparedByAbsent(Entity target, UUID caster) {
        if (target.getUUID().equals(caster)) return true;
        if (target instanceof OwnableEntity own && caster.equals(own.getOwnerUUID())) return true;
        if (target instanceof AbstractVillager) return true;
        if (target instanceof Player && target.level() instanceof ServerLevel sl && !sl.getServer().isPvpAllowed())
            return isPlayer(sl.getServer(), caster);
        return false;
    }

    /**
     * Whether an absent caster counts as a player. Ink is drawn by players; a creature casts only while it is loaded. So
     * a caster is a player unless it is a creature loaded in some other dimension.
     */
    private static boolean isPlayer(net.minecraft.server.MinecraftServer server, UUID id) {
        if (server.getPlayerList().getPlayer(id) != null) return true;
        for (ServerLevel l : server.getAllLevels()) {
            Entity e = l.getEntity(id);
            if (e != null) return e instanceof Player;
        }
        return true;
    }

    /**
     * How a spell's hurt grows with its power: 1 for the smallest page, 2 for the biggest glyph on the ground. A ring
     * drawn twice as wide is a little stronger, not four times: a page in the hand must stand beside a sword, and a
     * glyph on the floor need not dwarf it.
     */
    public static double grow(double power) {
        return 1 + Math.log1p(Math.max(0, power)) / Math.log(61);
    }

    /** A magic hurt from the caster. */
    public static boolean magic(ServerLevel level, Entity target, Entity caster, float amount) {
        // a knight's spells are fitted to the witch's armour (KnightMoralisEntity#might), so her armour takes them as
        // it took the old sword: magic that went through it shredded an armoured witch faster than a bare one
        if (caster instanceof com.fimkov.witchsatelier.entity.KnightMoralisEntity knight)
            return hurt(level, target, caster, level.damageSources().mobProjectile(knight, knight), amount);
        // the people of Kalhn mean to drive a witch off, not to kill
        if (caster instanceof com.fimkov.witchsatelier.entity.TownWitchEntity town)
            return hurt(level, target, caster, level.damageSources().mobProjectile(town, town), target instanceof Player ? amount * 0.5f : amount);
        return hurt(level, target, caster, caster == null ? level.damageSources().magic() : level.damageSources().indirectMagic(caster, caster), amount);
    }

    /** A hurt of the given vanilla kind, owned by the caster. */
    public static boolean hurt(ServerLevel level, Entity target, Entity caster, ResourceKey<DamageType> kind, float amount) {
        return hurt(level, target, caster, level.damageSources().source(kind, caster), amount);
    }

    /** Burning damage from the caster. */
    public static boolean burn(ServerLevel level, Entity target, Entity caster, float amount) {
        return hurt(level, target, caster, DamageTypes.ON_FIRE, amount);
    }

    public static boolean hurt(ServerLevel level, Entity target, Entity caster, DamageSource source, float amount) {
        if (amount <= 0 || !target.isAlive() || spared(target, caster)) return false;
        if (!(target instanceof LivingEntity le)) return target.hurt(source, amount);
        long now = level.getGameTime();
        Window w = WINDOWS.get(target);
        if (w == null || now - w.start >= WINDOW || le.invulnerableTime <= 0) w = new Window(now, amount, 0);
        float room = w.first * MERGE_CAP - w.dealt;
        float dealt = Math.min(amount, room);
        if (dealt <= 0) return false;
        // a hit inside the flinch window would be thrown away (or cut to its excess): it lands whole instead
        boolean inWindow = w.dealt > 0;
        if (inWindow) le.invulnerableTime = 0;
        boolean hit = le.hurt(source, dealt);
        WINDOWS.put(target, new Window(w.start, w.first, w.dealt + (hit ? dealt : 0)));
        return hit;
    }

    /** Sets a creature alight unless it is spared. Dropped items never burn. */
    public static void ignite(Entity target, Entity caster, float seconds) {
        if (target instanceof ItemEntity || spared(target, caster) || soaked(target)) return;
        target.igniteForSeconds(seconds);
    }

    private static final Map<Entity, Long> SOAKED = new WeakHashMap<>(), DAZED = new WeakHashMap<>();

    /**
     * Soaked by a water spell for {@code ticks}: fire goes out and no spell sets it alight while it lasts, and it moves a
     * little slower (vanilla Slowness I). A few drips fall where it was hit.
     */
    public static void soak(ServerLevel level, Entity target, Entity caster, int ticks) {
        if (spared(target, caster) || !(target instanceof LivingEntity le)) return;
        le.clearFire();
        SOAKED.put(target, level.getGameTime() + ticks);
        le.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, ticks, 0));
        level.sendParticles(com.fimkov.witchsatelier.fx.Drawn.drop(),
                target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(), 4, 0.25, 0.25, 0.25, 0);
    }

    public static boolean soaked(Entity e) {
        Long until = SOAKED.get(e);
        return until != null && e.level().getGameTime() < until;
    }

    /** Dazed by a flash: a mob drops its target and takes no new one for {@code ticks}. */
    public static void daze(ServerLevel level, net.minecraft.world.entity.Mob mob, Entity caster, int ticks) {
        if (spared(mob, caster) || immovable(mob)) return;
        mob.setTarget(null);
        mob.getNavigation().stop();
        DAZED.put(mob, level.getGameTime() + ticks);
    }

    /** Keeps a dazed mob from choosing a new target until the daze wears off. */
    public static void onChangeTarget(LivingChangeTargetEvent e) {
        Long until = DAZED.get(e.getEntity());
        if (until == null) return;
        if (e.getEntity().level().getGameTime() >= until) DAZED.remove(e.getEntity());
        else if (e.getNewAboutToBeSetTarget() != null) e.setCanceled(true);
    }

    private record Hurled(Entity by, long until) {}
    private static final Map<Entity, Hurled> HURLED = new WeakHashMap<>();
    private static final Map<Entity, Vec3> LAST_SPEED = new WeakHashMap<>();

    /** Throws {@code target} along {@code v} (knockback resistance and bosses as with any shove); a wall it hits soon after hurts it. */
    public static void hurl(ServerLevel level, Entity target, Entity caster, Vec3 v) {
        if (spared(target, caster)) return;
        Vec3 push = shove(target, v);
        if (push.lengthSqr() < 1e-4) return;
        target.setDeltaMovement(target.getDeltaMovement().add(push));
        target.hurtMarked = true;
        HURLED.put(target, new Hurled(caster, level.getGameTime() + 30));
        LAST_SPEED.put(target, target.getDeltaMovement());
    }

    /** Each server tick: a hurled creature that has struck a wall at speed takes the blow (as from flying into a wall). */
    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || HURLED.isEmpty()) return;
        long now = level.getGameTime();
        var it = HURLED.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            Entity t = en.getKey();
            if (t.level() != level) continue;
            if (!t.isAlive() || now > en.getValue().until()) { it.remove(); LAST_SPEED.remove(t); continue; }
            Vec3 before = LAST_SPEED.getOrDefault(t, Vec3.ZERO);
            double flat = Math.hypot(before.x, before.z);
            if (t.horizontalCollision && flat > 0.35) {
                float dmg = (float) Math.min(10, 10 * flat - 3);
                if (dmg > 0) hurt(level, t, en.getValue().by(), DamageTypes.FLY_INTO_WALL, dmg);
                level.playSound(null, t.getX(), t.getY(), t.getZ(), net.minecraft.sounds.SoundEvents.PLAYER_SMALL_FALL, net.minecraft.sounds.SoundSource.PLAYERS, 1f, 0.6f);
                it.remove();
                LAST_SPEED.remove(t);
                continue;
            }
            LAST_SPEED.put(t, t.getDeltaMovement());
        }
    }

    /** Bosses and the like: never lifted, thrown or shoved by a spell. */
    public static boolean immovable(Entity e) {
        return e.getType().is(CommonTags.BOSSES);
    }

    /**
     * Whether {@code e} is a player in creative flight, whom no spell moves, as no explosion does. The server does not
     * know how fast a player flies, so every push would stop them short: a steady one feels like wading through water.
     */
    public static boolean fliesFree(Entity e) {
        return e instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().flying && (p.isCreative() || p.isSpectator());
    }

    /** {@code v} scaled for {@code e}: zero for bosses and for players in creative flight, reduced by knockback resistance. */
    public static Vec3 shove(Entity e, Vec3 v) {
        if (immovable(e) || fliesFree(e)) return Vec3.ZERO;
        if (e instanceof LivingEntity le) {
            double k = 1 - le.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            return k <= 0 ? Vec3.ZERO : v.scale(Math.min(1, k));
        }
        return v;
    }

    /** Catches a fall only for friends of the caster (the caster, their animals; with no caster, everyone as before). */
    public static void catchFall(Entity e, Entity caster, UUID casterId) {
        if (casterId == null || e.getUUID().equals(casterId)
                || (caster != null ? spared(e, caster) : sparedByAbsent(e, casterId))
                || (e instanceof OwnableEntity own && casterId.equals(own.getOwnerUUID()))) e.resetFallDistance();
    }
}
