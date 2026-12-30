package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * How Kalhn takes an attack on one of its own. Whoever is near hears it: two or three grown witches step in between and
 * hold the attacker off with wind, light and a ward (no witch of the Pact turns magic on a body to harm it), the
 * children get behind them, the traders duck and the others run home ({@link TownFright}). The town remembers a player
 * who did it and will not deal with them for days; the Pact counts it too, and past the hunted mark a witness calls the
 * Knights Moralis.
 */
public final class TownAlarm {
    /** Until when the town shuns a player, and how much they have done to it. */
    public static final String GRUDGE = "witchsatelier_town_grudge", BLOWS = "witchsatelier_town_blows";
    public static final double HEARD = 26;
    public static final int GUARDS = 3;
    /** What a blow counts, one at a child, and a death. */
    public static final int BLOW = 1, AT_CHILD = 2, DEATH = 8;
    /** How long the town shuns for each of them, and at most. */
    public static final int SHUNS = 6000, SHUNS_MOST = 72000;
    /** The debt to the Pact for each of them. */
    public static final int DEBT = 5;

    private TownAlarm() {}

    /** Whether the town still remembers what this player did. */
    public static boolean shuns(Player p) { return p.getPersistentData().getLong(GRUDGE) > p.level().getGameTime(); }

    /** What they have done to the town that it has not forgotten. */
    public static int blows(LivingEntity by) { return by instanceof Player p ? shuns(p) ? p.getPersistentData().getInt(BLOWS) : 0 : 2; }

    /** Whether this may be somebody to be afraid of: not one who is out of the world of the living. */
    static boolean foe(LivingEntity by) { return by != null && by.isAlive() && !by.isRemoved() && !by.isSpectator() && !(by instanceof TownWitchEntity) && !(by instanceof KnightMoralisEntity); }

    /** One of the people has been struck, or killed. */
    static void struck(TownWitchEntity who, LivingEntity by, int weight) {
        if (!(who.level() instanceof ServerLevel l) || !foe(by)) return;
        if (by instanceof ServerPlayer p && !p.gameMode.isCreative()) {
            long now = l.getGameTime(), until = Math.max(now, p.getPersistentData().getLong(GRUDGE));
            int before = blows(p);
            p.getPersistentData().putInt(BLOWS, before + weight);
            p.getPersistentData().putLong(GRUDGE, Math.min(now + SHUNS_MOST, until + (long) weight * SHUNS));
            Taboo.add(p, weight * DEBT);
        }
        raise(l, who, by);
    }

    /** Everybody within hearing takes their part. */
    static void raise(ServerLevel l, TownWitchEntity who, LivingEntity by) {
        List<TownWitchEntity> all = l.getEntitiesOfClass(TownWitchEntity.class, new AABB(who.position(), who.position()).inflate(HEARD, 14, HEARD), e -> e.isAlive() && !e.isNoAi());
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(who)));
        TownWitchEntity theirs = who.led();
        int guards = 0;
        for (TownWitchEntity e : all) if (e.fright().guards()) guards++;
        for (TownWitchEntity e : all) {
            double d = e.distanceTo(who);
            // the walls are thick: a sleeper hears only what is close by
            if (e.isSleeping() && e != who && d > 9) continue;
            int delay = e == who ? 2 : 4 + (int) (d / 2.2) + e.getRandom().nextInt(8);
            boolean able = !e.child() && !e.look().old() && e.getHealth() > 8 && !e.isSleeping();
            // the one struck stands their ground, and a parent or a teacher is there at once
            boolean guard = e.fright().guards() || able && (e == who || e == theirs || guards < GUARDS && d < 18 && e.shop() == 0);
            if (guard && !e.fright().guards()) guards++;
            e.fright().hear(by, guard, delay);
        }
    }

    /** What is in the hand is for fighting. */
    static boolean armed(LivingEntity p) {
        ItemStack s = p.getMainHandItem();
        return s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.is(Items.TRIDENT) || s.is(Items.MACE) || shoots(p);
    }

    static boolean shoots(LivingEntity p) { return p.getMainHandItem().getItem() instanceof ProjectileWeaponItem || p.getMainHandItem().is(Items.TRIDENT); }

    /** A bow is drawn, a trident lifted or a crossbow ready. */
    static boolean drawn(LivingEntity p) { return p.isUsingItem() && shoots(p) || CrossbowItem.isCharged(p.getMainHandItem()); }

    /** Whether they look right at this one. */
    static boolean aims(LivingEntity p, TownWitchEntity e) {
        Vec3 to = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
        double d = to.length();
        return p.getLookAngle().dot(to.scale(1 / Math.max(0.01, d))) > (d < 3 ? 0.86 : 0.95) && e.hasLineOfSight(p);
    }

    /** Whether it is time to send for the Knights Moralis. */
    static boolean due(LivingEntity by) {
        return by instanceof ServerPlayer p && !p.gameMode.isCreative() && Taboo.huntOf(p) == 0 && Taboo.of(p) >= Taboo.huntThreshold() && ServerConfig.get(ServerConfig.HUNT_CHANCE) > 0;
    }

    /** The light over the roofs has been seen. */
    static void call(ServerPlayer p) {
        long hunt = p.serverLevel().random.nextLong() | 1;
        p.getPersistentData().putLong(Taboo.HUNT, hunt);
        Taboo.send(p.serverLevel(), p, Taboo.knightsFor(Taboo.of(p)), hunt);
    }
}
