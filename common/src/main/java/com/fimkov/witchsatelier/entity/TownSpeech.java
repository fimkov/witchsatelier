package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.TradePayloads;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.IntStream;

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
            Map.entry("new_pier", 4),
            Map.entry("new_home", 4),
            Map.entry("greet", 10),
            Map.entry("greet_bare", 2),
            Map.entry("night", 5),
            Map.entry("rain", 4),
            Map.entry("child", 10),
            Map.entry("nolnoa", 2),
            Map.entry("tartah", 3),
            Map.entry("trade", 4),
            Map.entry("thanks", 3),
            Map.entry("poor", 2),
            Map.entry("sold_out", 3),
            Map.entry("seller", 3),
            Map.entry("teach", 6),
            Map.entry("struck", 3),
            Map.entry("wary", 2),
            Map.entry("guard", 2),
            Map.entry("hide", 2),
            Map.entry("shun", 2));
    /** Whole conversations of four lines each, turn by turn, and how many there are for each place and hour. */
    public static final Map<String, Integer> CHATS = Map.of("chat", 16, "chat_market", 5, "chat_evening", 5, "chat_rain", 4, "chat_child", 10, "chat_child_school", 3, "chat_child_rain", 2);
    public static final int TURNS = 4;
    private static final double HEARD = 12, OVERHEARD = 8;

    private TownSpeech() {}

    /** What each player has heard, the latest last. */
    private static final Map<Player, LinkedHashSet<String>> HEARD_BY = new WeakHashMap<>();

    /** When somebody of the town may next take notice of a player who has not spoken to anybody. */
    private static final Map<Player, Long> LET_BE = new WeakHashMap<>();

    /** Whether nobody has greeted them for a good while; from now on somebody has. */
    static boolean free(Player p) {
        long now = p.level().getGameTime(), next = LET_BE.getOrDefault(p, 0L);
        // the clock of another world may be behind
        if (now < next && next - now < 4000) return false;
        LET_BE.put(p, now + 1000 + p.getRandom().nextInt(1400));
        return true;
    }

    /** Something this player has not heard yet, or else something they heard long ago. */
    private static String fresh(@Nullable Player to, List<String> of, RandomSource r) {
        if (to == null) return of.get(r.nextInt(of.size()));
        LinkedHashSet<String> heard = HEARD_BY.computeIfAbsent(to, k -> new LinkedHashSet<>());
        List<String> left = of.stream().filter(k -> !heard.contains(k)).toList();
        if (left.isEmpty()) left = heard.stream().filter(of::contains).limit(Math.max(1, of.size() / 3)).toList();
        String k = left.get(r.nextInt(left.size()));
        heard.remove(k);
        heard.add(k);
        return k;
    }

    private static List<String> all(String topic, int n) { return IntStream.range(0, n).mapToObj(i -> topic + "." + i).toList(); }

    private static String one(TownWitchEntity who, String topic, double far) { return fresh(who.level().getNearestPlayer(who, far), all(topic, TOPICS.get(topic)), who.getRandom()); }

    /** Says one of the lines on this matter. */
    public static void say(TownWitchEntity who, String topic) { send(who, one(who, topic, HEARD), -1); }

    /** What two of them talk about here and now: more often than not of what is around them. */
    public static String chat(TownWitchEntity who, @Nullable Player near) {
        String of = who.child() ? "chat_child" : "chat";
        long t = TownWitchEntity.clock(who.level());
        List<String> here = new ArrayList<>();
        if (who.level().isRainingAt(who.blockPosition().above())) here.add(of + "_rain");
        if (who.child()) { if (t > 5200 && t < 13000) here.add("chat_child_school"); }
        else {
            if (t > 11300) here.add("chat_evening");
            else if (!who.level().getEntitiesOfClass(TownWitchEntity.class, who.getBoundingBox().inflate(9, 3, 9), TownWitchEntity::trades).isEmpty()) here.add("chat_market");
        }
        LinkedHashSet<String> heard = near == null ? new LinkedHashSet<>() : HEARD_BY.getOrDefault(near, new LinkedHashSet<>());
        List<String> local = here.stream().flatMap(k -> all(k, CHATS.get(k)).stream()).filter(k -> !heard.contains(k)).toList();
        return fresh(near, !local.isEmpty() && who.getRandom().nextInt(10) < 7 ? local : all(of, CHATS.get(of)), who.getRandom());
    }

    /** The conversation each player is listening to, and when its last line was said. */
    private static final Map<Player, long[]> LISTENS = new WeakHashMap<>();

    /**
     * Says something to nobody in particular; {@code talk} is the conversation it belongs to. A player can only follow one
     * at a time: while somebody near listens to others these hold their tongue, and it returns false.
     */
    static boolean aside(TownWitchEntity who, String key, int talk) {
        long now = who.level().getGameTime();
        List<Player> near = new ArrayList<>();
        for (Player p : who.level().players()) if (p.distanceToSqr(who) <= OVERHEARD * OVERHEARD && who.hasLineOfSight(p)) near.add(p);
        for (Player p : near) {
            long[] l = LISTENS.get(p);
            if (l != null && l[0] != talk && now >= l[1] && now - l[1] < 110) return false;
        }
        for (Player p : near) LISTENS.put(p, new long[]{talk, now});
        send(who, key, talk);
        return true;
    }

    static void murmur(TownWitchEntity who, String topic) { aside(who, one(who, topic, OVERHEARD), who.getId()); }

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
        if (e.rows()) return "ferry";
        if (e.kin() == TownLook.NOLNOA) return "nolnoa";
        if (e.kin() == TownLook.TARTAH) return "tartah";
        if (e.shop() > 0 && e.shop() < TownTrades.NOLNOA) return "trader" + e.shop();
        if (e.child()) return "child";
        return e.stop() != null && e.stop().what() == TownWitchEntity.LESSON ? "teacher" : "witch";
    }

    /** What somebody says who is spoken to in passing. */
    static String greeting(TownWitchEntity e, Player p) {
        if (e.kin() == TownLook.TARTAH) return "tartah";
        if (e.child()) return "child";
        if (!FerryEntity.hatted(p) && e.getRandom().nextInt(2) == 0) return "greet_bare";
        long t = TownWitchEntity.clock(e.level());
        return t > 12500 && t < 23000 ? "night" : e.level().isRainingAt(e.blockPosition().above()) ? "rain" : "greet";
    }
}
