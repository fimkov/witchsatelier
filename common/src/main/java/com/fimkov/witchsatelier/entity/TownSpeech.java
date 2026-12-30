package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.TradePayloads;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;

/**
 * What the people of Kalhn say. Whoever is near enough to hear it reads it at the foot of the screen, with the name of the
 * one who speaks; talk that is not meant for the player is only heard close by, and gives way to talk that is.
 */
public final class TownSpeech {
    /** How many lines there are to choose from; the lines are talk.witchsatelier.(topic).(number). */
    public static final Map<String, Integer> TOPICS = Map.ofEntries(
            Map.entry("ferry_board", 3),
            Map.entry("ferry_welcome", 3),
            Map.entry("ferry_hat", 4),
            Map.entry("ferry_brim", 2),
            Map.entry("ferry_shun", 2),
            Map.entry("ferry_off", 3),
            Map.entry("ferry_row", 5),
            Map.entry("ferry_kalhn", 3),
            Map.entry("ferry_shore", 3),
            Map.entry("greet", 5),
            Map.entry("greet_bare", 2),
            Map.entry("night", 3),
            Map.entry("rain", 2),
            Map.entry("child", 5),
            Map.entry("nolnoa", 2),
            Map.entry("tartah", 3),
            Map.entry("trade", 4),
            Map.entry("thanks", 3),
            Map.entry("poor", 2),
            Map.entry("seller", 3),
            Map.entry("teach", 6),
            Map.entry("struck", 3),
            Map.entry("wary", 2),
            Map.entry("guard", 2),
            Map.entry("hide", 2),
            Map.entry("shun", 2));
    /** Whole conversations of four lines each, turn by turn. */
    public static final int CHATS = 7, CHILD_CHATS = 4, TURNS = 4;
    private static final double HEARD = 12, OVERHEARD = 6.5;

    private TownSpeech() {}

    /** Says one of the lines on this matter, not the same twice in a row. */
    public static void say(TownWitchEntity who, String topic) {
        int n = TOPICS.get(topic), k = who.getRandom().nextInt(n);
        String key = topic + "." + k;
        if (n > 1 && key.equals(who.lastSaid)) key = topic + "." + (k + 1) % n;
        who.lastSaid = key;
        send(who, key, -1);
    }

    /** Says something to nobody in particular; {@code talk} is the conversation it belongs to. */
    static void aside(TownWitchEntity who, String key, int talk) { send(who, key, talk); }

    static void murmur(TownWitchEntity who, String topic) { send(who, topic + "." + who.getRandom().nextInt(TOPICS.get(topic)), who.getId()); }

    private static void send(TownWitchEntity who, String key, int talk) {
        if (!(who.level() instanceof ServerLevel l) || who.isSleeping()) return;
        double far = talk < 0 ? HEARD : OVERHEARD;
        TradePayloads.Said line = null;
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(who) > far * far || talk >= 0 && !who.hasLineOfSight(p)) continue;
            if (line == null) line = new TradePayloads.Said(who.getId(), name(who), key, talk);
            Net.toPlayer(p, line);
        }
    }

    private static String name(TownWitchEntity e) {
        if (e.ferry() != null) return "ferry";
        if (e.kin() == TownLook.NOLNOA) return "nolnoa";
        if (e.kin() == TownLook.TARTAH) return "tartah";
        if (e.shop() > 0 && e.shop() < TownTrades.NOLNOA) return "trader" + e.shop();
        if (e.child()) return "child";
        return e.stop() != null && e.stop().what() == TownWitchEntity.LESSON ? "teacher" : "witch";
    }

    /** What somebody says who is spoken to in passing. */
    static String greeting(TownWitchEntity e, net.minecraft.world.entity.player.Player p) {
        if (e.kin() == TownLook.TARTAH) return "tartah";
        if (e.child()) return "child";
        if (!FerryEntity.hatted(p) && e.getRandom().nextInt(2) == 0) return "greet_bare";
        long t = TownWitchEntity.clock(e.level());
        return t > 12500 && t < 23000 ? "night" : e.level().isRainingAt(e.blockPosition().above()) ? "rain" : "greet";
    }
}
