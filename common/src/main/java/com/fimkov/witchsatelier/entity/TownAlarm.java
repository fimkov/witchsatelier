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
 * How Kalhn takes the killing of one of its own. A blow that a player deals is let pass, as it may well have been an
 * accident: the one struck starts and looks round. But when somebody is killed, whoever is near hears it: the grown witches step in between and fight
 * back with the water, wind, stone and crystal every witch may draw, the children get behind them, the traders duck and
 * the others run home ({@link TownFright}). A light goes up, the great watchtower answers it, and more come to help; an
 * attacker who is worn down is carried out of the gate by a great wind ({@link TownWind}). The town remembers a player
 * who did it and will not deal with them for a while. The Knights Moralis have no part in it: they come for forbidden
 * magic alone, when somebody in the town has seen it cast.
 */
public final class TownAlarm {
    /** Until when the town shuns a player, and how much they have done to it. */
    public static final String GRUDGE = "witchsatelier_town_grudge", BLOWS = "witchsatelier_town_blows";
    /** Until when somebody here means to tell the knights what they saw this player cast. */
    public static final String SEEN = "witchsatelier_town_seen";
    public static final double HEARD = 26;
    public static final int GUARDS = 3;
    /** How far the light of the tower is seen, and how many more come for it. */
    public static final double WATCHED = 60;
    public static final int HELPERS = 2;
    /** What a blow counts, and a death. */
    public static final int BLOW = 1, DEATH = 8;
    /** How long the town shuns for each of them, and at most. */
    public static final int SHUNS = 6000, SHUNS_MOST = 72000;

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
        // it may have been an accident; not so from one who has killed here
        if (by instanceof Player p && weight < DEATH && !shuns(p)) { who.start(p); return; }
        if (by instanceof ServerPlayer p && !p.gameMode.isCreative()) {
            long now = l.getGameTime(), until = Math.max(now, p.getPersistentData().getLong(GRUDGE));
            int before = blows(p);
            p.getPersistentData().putInt(BLOWS, before + weight);
            p.getPersistentData().putLong(GRUDGE, Math.min(now + SHUNS_MOST, until + (long) weight * SHUNS));
        }
        raise(l, who, by);
    }

    /** Everybody within hearing takes their part. */
    static void raise(ServerLevel l, TownWitchEntity who, LivingEntity by) {
        List<TownWitchEntity> all = l.getEntitiesOfClass(TownWitchEntity.class, new AABB(who.position(), who.position()).inflate(HEARD, 14, HEARD), e -> e.isAlive() && !e.isPassenger() && !e.isNoAi());
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(who)));
        TownWitchEntity theirs = who.led();
        int guards = 0;
        TownWitchEntity calls = null, cries = null;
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
            if (e.isSleeping()) continue;
            if (guard && calls == null) calls = e;
            if (e.child() && cries == null) cries = e;
        }
        if (cries != null) TownSpeech.say(cries, "hide");
        if (calls != null) TownSpeech.say(calls, "guard");
    }

    /** The tower burns: some of those farther off come to help, the children and the old get indoors. */
    static void watch(ServerLevel l, TownWitchEntity who, LivingEntity by) {
        List<TownWitchEntity> all = l.getEntitiesOfClass(TownWitchEntity.class, new AABB(who.position(), who.position()).inflate(WATCHED, 40, WATCHED), e -> e.isAlive() && !e.isPassenger() && !e.isNoAi() && !e.isSleeping() && !e.fright().on());
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(by)));
        int come = 0;
        for (TownWitchEntity e : all) {
            boolean weak = e.child() || e.look().old();
            if (!weak && (e.shop() != 0 || come >= HELPERS)) continue;
            if (!weak) come++;
            e.fright().hear(by, !weak, 10 + e.getRandom().nextInt(16));
        }
    }

    /** It is over with this one. */
    static void calm(ServerLevel l, LivingEntity by) {
        for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, by.getBoundingBox().inflate(WATCHED + 20), e -> e.fright().foe() == by)) e.fright().over();
    }

    /** Forbidden magic, cast where one of the town sees it. */
    static void forbidden(ServerPlayer p) {
        if (p.gameMode.isCreative()) return;
        ServerLevel l = p.serverLevel();
        TownWitchEntity saw = null;
        for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, p.getBoundingBox().inflate(HEARD), e -> e.isAlive() && !e.isPassenger() && !e.isNoAi() && !e.isSleeping() && e.hasLineOfSight(p)))
            if (saw == null || e.distanceToSqr(p) < saw.distanceToSqr(p)) saw = e;
        if (saw == null) return;
        p.getPersistentData().putLong(SEEN, l.getGameTime() + 2400);
        raise(l, saw, p);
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

    /** Whether to send for the Knights Moralis: only for forbidden magic that was seen here. */
    static boolean due(LivingEntity by) {
        return by instanceof ServerPlayer p && !p.gameMode.isCreative() && p.getPersistentData().getLong(SEEN) > p.level().getGameTime() && Taboo.huntOf(p) == 0 && Taboo.of(p) >= Taboo.huntThreshold() && ServerConfig.get(ServerConfig.HUNT_CHANCE) > 0;
    }

    /** The light over the roofs has been seen. */
    static void call(ServerPlayer p) {
        p.getPersistentData().remove(SEEN);
        long hunt = p.serverLevel().random.nextLong() | 1;
        p.getPersistentData().putLong(Taboo.HUNT, hunt);
        Taboo.send(p.serverLevel(), p, Taboo.knightsFor(Taboo.of(p)), hunt);
    }
}
