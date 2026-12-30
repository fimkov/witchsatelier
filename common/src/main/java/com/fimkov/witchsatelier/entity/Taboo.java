package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.platform.event.LivingDeathEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import com.fimkov.witchsatelier.platform.event.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

public final class Taboo {
    public static final String KEY = "witchsatelier_taboo";
    public static final int HUNTED = 30, MAX = 200;

    private Taboo() {}

    /**
     * Whether a spell is forbidden magic, the kind the Pact counts against its caster (and the knights' rite of
     * forgetting rubs out, see {@link Forgetting}): petrification and the curses of the forbidden library.
     */
    public static boolean forbidden(com.fimkov.witchsatelier.spell.SpellProgram p) {
        return p != null && (p.form() == com.fimkov.witchsatelier.spell.SpellProgram.Form.PETRIFY
                || p.form() == com.fimkov.witchsatelier.spell.SpellProgram.Form.CURSE);
    }

    /** How much debt casting {@code p} adds: none for allowed magic, more for the spells the Pact fears most. */
    public static int weight(com.fimkov.witchsatelier.spell.SpellProgram p) {
        if (!forbidden(p)) return 0;
        if (p.curse() == null) return 40;
        return switch (p.curse()) {
            case SPIKE -> 70;
            case SCALEWOLF, TIME_REVERSAL -> 60;
            case BLIGHT, MARIONETTE -> 50;
            default -> 40;
        };
    }

    /** Somebody has cast this: forbidden magic goes on their debt, and the people of Kalhn who see it call the knights. */
    public static void cast(Player p, com.fimkov.witchsatelier.spell.SpellProgram program) {
        if (!forbidden(program)) return;
        add(p, weight(program));
        if (p instanceof ServerPlayer sp) TownAlarm.forbidden(sp);
    }

    public static int huntThreshold() {
        return ServerConfig.get(ServerConfig.HUNT_THRESHOLD);
    }

    /** How much harder the knights come for a deep debt: from the hunted mark up to a fifth more on the gear score at the Taboo cap. */
    public static double edge(int taboo) {
        int threshold = huntThreshold();
        return Math.max(0, Math.min(0.2, (taboo - threshold) / (double) ((MAX - threshold) * 5)));
    }

    public static int of(Player p) {
        return p.getPersistentData().getInt(KEY);
    }

    public static void add(Player p, int amount) {
        int before = of(p);
        int now = Math.max(0, Math.min(MAX, before + amount));
        p.getPersistentData().putInt(KEY, now);
        int threshold = huntThreshold();
        if (before < threshold && now >= threshold && p instanceof ServerPlayer sp) {
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.BELL_RESONATE,
                    SoundSource.AMBIENT, 0.6f, 0.5f);
            com.fimkov.witchsatelier.advancement.Feats.hunted(sp);
        }
    }

    public static final String HUNT = "witchsatelier_hunt", LOST = "witchsatelier_hunt_lost";

    private static final int LOST_CHECKS = 6;

    public static long huntOf(Player p) {
        return p.getPersistentData().getLong(HUNT);
    }

    public static void endHunt(Player p) {
        p.getPersistentData().remove(HUNT);
        p.getPersistentData().remove(LOST);
    }

    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        if (p.tickCount % 1200 == 0) {
            int t = of(p);
            int after = Math.max(0, t - ServerConfig.get(ServerConfig.DEBT_DECAY_PER_MINUTE));
            if (after < t) p.getPersistentData().putInt(KEY, after);
            if (t > 0 && after == 0) com.fimkov.witchsatelier.advancement.Feats.forgiven(p);
        }
        if (p.tickCount % 100 != 0) return;
        int t = of(p);
        long hunt = huntOf(p);
        int threshold = huntThreshold();
        if (t < threshold || p.isCreative() || p.isSpectator()) {
            if (hunt != 0) endHunt(p);
            return;
        }
        ServerLevel level = p.serverLevel();
        int knights = knightsFor(t);
        if (hunt == 0) {
            if (p.tickCount % 1200 != 0) return;
            double chance = (0.12f + (t - threshold) * 0.004f) * ServerConfig.get(ServerConfig.HUNT_CHANCE);
            if (chance <= 0 || level.random.nextFloat() > chance) return;
            hunt = level.random.nextLong() | 1;
            p.getPersistentData().putLong(HUNT, hunt);
            send(level, p, knights, hunt);
            return;
        }

        long id = hunt;
        boolean near = !level.getEntitiesOfClass(KnightMoralisEntity.class, new AABB(p.blockPosition()).inflate(48), k -> k.huntId() == id).isEmpty();
        int lost = near ? 0 : p.getPersistentData().getInt(LOST) + 1;
        if (lost >= LOST_CHECKS) {
            send(level, p, knights, hunt);
            lost = 0;
        }
        p.getPersistentData().putInt(LOST, lost);
    }

    /** How many knights come for a debt this deep: two, three past twice the hunted mark, four past three times. */
    public static int knightsFor(int taboo) {
        int threshold = huntThreshold();
        return taboo >= threshold * 3 ? 4 : taboo >= threshold * 2 ? 3 : 2;
    }

    public static int send(ServerLevel level, ServerPlayer p, int knights, long hunt) {
        int sent = 0;
        for (int k = 0; k < knights; k++) {
            for (int attempt = 0; attempt < 12; attempt++) {
                double a = level.random.nextDouble() * Math.PI * 2, d = 12 + level.random.nextDouble() * 8;
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        BlockPos.containing(p.getX() + Math.cos(a) * d, 0, p.getZ() + Math.sin(a) * d));

                BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY(), p.getZ() + Math.sin(a) * d);
                BlockPos spot = KnightMoralisEntity.standable(level, at) ? at : Math.abs(top.getY() - p.getY()) <= 12 && KnightMoralisEntity.standable(level, top) ? top : null;
                if (spot == null) continue;
                KnightMoralisEntity kn = ModEntities.KNIGHT_MORALIS.get().spawn(level, spot, MobSpawnType.EVENT);
                if (kn != null) {
                    kn.hunt(p, hunt);
                    kn.fitTo(Math.min(1, KnightMoralisEntity.gearScore(p) + edge(of(p))));
                    KnightMoralisEntity.arrive(level, kn.position());
                    sent++;
                    break;
                }
            }
        }
        return sent;
    }

    public static void onClone(PlayerEvent.Clone e) {
        var from = e.getOriginal().getPersistentData();
        var to = e.getEntity().getPersistentData();
        for (String k : new String[]{KEY, HUNT, LOST, Witnesses.SEEN_AT, StrangerEntity.GIFT_TAG, MemoryFog.KEY, TownAlarm.GRUDGE, TownAlarm.BLOWS, TownAlarm.SEEN}) {
            if (from.contains(k)) to.put(k, from.get(k).copy());
        }
    }

    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        boolean byKnight = e.getSource().getEntity() instanceof KnightMoralisEntity;
        if (huntOf(p) == 0 && !byKnight) return;
        settle(p, 0);
    }

    /** Ends the hunt for this player, leaves at most {@code keep} of the debt, and sends the knights away. */
    public static void settle(ServerPlayer p, int keep) {
        settle(p, keep, KnightMoralisEntity.LEAVE_TICKS);
    }

    /** As {@link #settle(ServerPlayer, int)}, with the knights gone within {@code leaveTicks}. */
    public static void settle(ServerPlayer p, int keep, int leaveTicks) {
        p.getPersistentData().putInt(KEY, Math.max(0, Math.min(of(p), keep)));
        endHunt(p);
        KnightBinding.release(p);
        for (KnightMoralisEntity k : p.serverLevel().getEntitiesOfClass(KnightMoralisEntity.class, new AABB(p.blockPosition()).inflate(96)))
            if (k.isHunting(p) || k.getTarget() == p) k.leave(leaveTicks);
    }
}
