package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;

/**
 * Keeps Kalhn alive while somebody is by: then the whole town is awake with the water to the far pier, not only what lies round
 * the player, as its people go right across it. The first time it gets its people, and after a while without anybody they are
 * put where they are to be at that hour.
 */
public final class KalhnKeeper {
    private KalhnKeeper() {}

    private static final TicketType<ChunkPos> AWAKE = TicketType.create("witchsatelier_kalhn", Comparator.comparingLong(ChunkPos::toLong), 100);
    /** How near somebody must be, in chunks how far the town and the pier reach, and how long an absence is. */
    private static final int BY = 260, BY_PIER = 110, TOWN = 8, PIER = 5, ABSENT = 400;
    private static boolean settle;
    private static int prepared = -1;

    static void register() { Events.on(LevelTickEvent.Post.class, KalhnKeeper::onLevelTick); }

    private static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension() != Level.OVERWORLD || l.getGameTime() % 20 != 7) return;
        KalhnPlace.found(l);
        KalhnPlace.Site s = KalhnPlace.of(l.getSeed());
        if (s == null) return;
        KalhnPlace.Data d = KalhnPlace.data(l);
        double town = Double.MAX_VALUE, pier = Double.MAX_VALUE;
        for (ServerPlayer p : l.players()) {
            town = Math.min(town, Math.hypot(p.getX() - s.cx(), p.getZ() - s.cz()));
            pier = Math.min(pier, Math.hypot(p.getX() - s.pier().getX(), p.getZ() - s.pier().getZ()));
        }
        if (!d.peopled && town < 1200 && prepared != l.getServer().hashCode()) {
            prepared = l.getServer().hashCode();
            KalhnPlan.prepare();
        }
        if (town > BY && pier > BY_PIER) return;
        long now = l.getGameTime();
        if (now - d.last > ABSENT || now < d.last) settle = true;
        d.last = now;
        d.setDirty();
        // the middle is so much below the level at which things live that the rim still is at it
        l.getChunkSource().addRegionTicket(AWAKE, s.town(), TOWN + 2, s.town());
        ChunkPos lane = new ChunkPos(s.pier().getX() >> 4, s.pier().getZ() - 32 >> 4);
        l.getChunkSource().addRegionTicket(AWAKE, lane, PIER + 2, lane);
        if (d.peopled && !settle || !whole(l, s)) return;
        if (!d.peopled) people(l, s, d);
        else for (TownWitchEntity w : l.getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8)))
            // nobody vanishes before one's eyes
            if (!w.isPassenger() && !w.alarmed() && l.getNearestPlayer(w, 20) == null) w.settle();
        settle = false;
    }

    /** Whether all of the town is there, with those who live in it, and the far pier. */
    private static boolean whole(ServerLevel l, KalhnPlace.Site s) {
        ChunkPos c = s.town();
        for (int x = -TOWN; x <= TOWN; x++) for (int z = -TOWN; z <= TOWN; z++) if (!there(l, c.x + x, c.z + z)) return false;
        return there(l, s.shore().x, s.shore().z) && there(l, s.pier().getX() >> 4, s.pier().getZ() >> 4);
    }

    private static boolean there(ServerLevel l, int x, int z) { return l.getChunkSource().getChunkNow(x, z) != null && l.areEntitiesLoaded(ChunkPos.asLong(x, z)); }

    private static void people(ServerLevel l, KalhnPlace.Site s, KalhnPlace.Data d) {
        d.peopled = true;
        KalhnPlan plan = KalhnPlan.get();
        // somebody may have made the world without it
        BlockPos bell = plan.pier(s.cx(), s.cz(), 0).offset(-2, 0, 0);
        if (!l.getBlockState(bell).is(Blocks.BELL)) { WitchsAtelier.LOGGER.warn("Kalhn: the town was not built at {} {}", s.cx(), s.cz()); return; }
        int n = plan.folk.settle(l, s.cx(), s.cz()).all().size();
        plan.folk.launch(l, s.cx(), s.cz(), s.run(), KalhnPier.bell(s.pier()));
        WitchsAtelier.LOGGER.info("Kalhn: {} people live there now", n);
    }
}
