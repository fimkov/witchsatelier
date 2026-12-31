package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.FerryEntity;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWays;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Keeps Kalhn alive while somebody is by: then the whole town is awake with the water to the far pier, not only what lies round
 * the player, as its people go right across it. The first time it gets its people, and after a while without anybody they are
 * put where they are to be at that hour. For everyone who dies somebody new comes over with the ferry a few days later.
 */
public final class KalhnKeeper {
    private KalhnKeeper() {}

    private static final TicketType<ChunkPos> AWAKE = TicketType.create("witchsatelier_kalhn", Comparator.comparingLong(ChunkPos::toLong), 100);
    /** How near somebody must be, in chunks how far the town and the pier reach, and how long an absence is. */
    private static final int BY = 260, BY_PIER = 110, TOWN = 8, PIER = 5, ABSENT = 400;
    private static boolean settle;
    private static int prepared = -1;

    static void register() {
        Events.on(LevelTickEvent.Post.class, KalhnKeeper::onLevelTick);
        Events.on(PlayerEvent.PlayerLoggedInEvent.class, e -> { if (e.getEntity() instanceof ServerPlayer p) ashore(p); });
    }

    /** Whoever left the game on the ferry while it was on its way is back on the nearer pier, not in the sea where it was then. */
    private static void ashore(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        KalhnPlace.Site s = l.dimension() == Level.OVERWORLD ? KalhnPlace.of(l.getSeed()) : null;
        if (s == null || p.isSpectator() || Math.abs(p.getX() - s.pier().getX() - 6) > 5 || p.getY() > KalhnPlan.SEA + 5 || p.getY() < KalhnPlan.SEA - 6
                || p.getZ() < s.pier().getZ() - s.run() - 5 || p.getZ() > s.pier().getZ() + 5) return;
        // on something that stands there, or on the ferry itself
        if (!l.noBlockCollision(p, p.getBoundingBox().deflate(0.1, 0, 0.1).expandTowards(0, -2, 0))) return;
        if (FerryEntity.at(l, p.getBoundingBox().inflate(12)).stream().anyMatch(f -> f.aboard(p)) || !l.getEntitiesOfClass(FerryEntity.class, p.getBoundingBox().inflate(12), f -> f.aboard(p)).isEmpty()) return;
        p.stopRiding();
        BlockPos to = s.pier().offset(-1, 0, 2);
        // it had only just left the town, or was nearly there
        if (p.getZ() < s.pier().getZ() - s.run() + 12)
            to = l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(s.cx() + KalhnPlace.LANDING_X, 0, s.cz() + KalhnPlace.LANDING_Z));
        p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
    }

    private static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension() != Level.OVERWORLD || l.getGameTime() % 20 != 7) return;
        KalhnPlace.seek(l);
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
        boolean wanted = d.gone.stream().anyMatch(g -> g.due(l) >= 0);
        if (d.peopled && !settle && !wanted || !whole(l, s)) return;
        if (!d.peopled) people(l, s, d);
        else if (settle) {
            // nobody vanishes before one's eyes
            for (TownWitchEntity w : folk(l, s)) if (!w.isPassenger() && !w.alarmed() && w.home() != null && l.getNearestPlayer(w, 20) == null) w.settle();
            // whoever was to come has come meanwhile
            for (KalhnPlace.Gone g : List.copyOf(d.gone)) if (g.due(l) >= 0) moveIn(l, d, g);
        } else if (wanted) arrive(l, s, d);
        settle = false;
    }

    /** Everybody in the town, on the water and at the far pier. */
    private static List<TownWitchEntity> folk(ServerLevel l, KalhnPlace.Site s) {
        return l.getEntitiesOfClass(TownWitchEntity.class, AABB.of(KalhnPlan.bounds(s.cx(), s.cz())).inflate(8).minmax(new AABB(s.pier()).inflate(24, 12, 44)));
    }

    // ------------------------------------------------------------------------------------------------ those who come after

    /** After how many days somebody new comes; Nolnoa and Tartah are back sooner. How many come at a time, and between which hours. */
    private static final int DAYS = 3, SOON = 1, BOATFUL = 3, FROM = 1500, UNTIL = 9500;

    /** One of the people is dead: their place is kept for somebody else. */
    public static void died(ServerLevel l, TownWitchEntity w) {
        KalhnPlace.Site s = l.dimension() == Level.OVERWORLD ? KalhnPlace.of(l.getSeed()) : null;
        if (s == null || w.home() == null || !KalhnPlan.bounds(s.cx(), s.cz()).isInside(w.home())) return;
        KalhnPlace.Data d = KalhnPlace.data(l);
        long wait = 24000L * (w.kin() == TownLook.NOLNOA || w.kin() == TownLook.TARTAH ? SOON : DAYS);
        d.gone.add(new KalhnPlace.Gone(w.place(), l.getDayTime() + wait, l.getGameTime() + wait));
        d.setDirty();
    }

    /** For the checks: everybody who is to come may come now. */
    public static int hasten(ServerLevel l) {
        KalhnPlace.Data d = KalhnPlace.data(l);
        d.gone.replaceAll(g -> new KalhnPlace.Gone(g.place(), l.getDayTime(), l.getGameTime()));
        return d.gone.size();
    }

    /** Puts somebody new where they would be at this hour, unless that is under somebody's eyes. */
    private static void moveIn(ServerLevel l, KalhnPlace.Data d, KalhnPlace.Gone g) {
        TownWitchEntity w = TownWitchEntity.inPlace(l, g.place());
        w.settle();
        if (l.getNearestPlayer(w, 24) != null || !l.addFreshEntity(w)) { if (w.isSleeping()) w.stopSleeping(); return; }
        d.gone.remove(g);
        d.setDirty();
    }

    /** By day a few of them come down to the far pier and take the ferry. */
    private static void arrive(ServerLevel l, KalhnPlace.Site s, KalhnPlace.Data d) {
        // the ferry does not go, or the way is watched: then they come unnoticed
        for (KalhnPlace.Gone g : List.copyOf(d.gone)) if (g.due(l) > 24000) { moveIn(l, d, g); return; }
        int t = TownWitchEntity.clock(l);
        if (t < FROM || t > UNTIL || folk(l, s).stream().anyMatch(w -> w.pier() != null)) return;
        if (l.getEntitiesOfClass(FerryEntity.class, new AABB(s.pier()).inflate(24, 12, s.run() + 24)).stream().noneMatch(f -> f.ferryman() != null)) return;
        BlockPos end = s.pier().offset(0, 0, 2), from = null;
        for (int z = s.land() + 16; z > s.land() && from == null; z -= 3) {
            BlockPos p = TownWays.settle(l, new BlockPos(s.pier().getX(), s.floor(), z));
            if (p != null && unseen(l, p) && !TownWays.route(l, p, end, 1.2).isEmpty()) from = p;
        }
        if (from == null) return;
        int n = 0;
        for (KalhnPlace.Gone g : List.copyOf(d.gone)) {
            if (g.due(l) < 0) continue;
            TownWitchEntity w = TownWitchEntity.inPlace(l, g.place());
            w.moveTo(from.getX() + 0.5 + (n - 1) * 0.8 * (n % 2), from.getY(), from.getZ() + 0.5 + n * 0.8, 180, 0);
            w.arriveBy(s.pier());
            if (!l.addFreshEntity(w)) continue;
            d.gone.remove(g);
            d.setDirty();
            if (++n == BOATFUL) break;
        }
        WitchsAtelier.LOGGER.debug("Kalhn: {} come over to live there, {} places are free", n, d.gone.size());
    }

    /** Whether no player sees that place. */
    private static boolean unseen(ServerLevel l, BlockPos at) {
        Vec3 to = Vec3.atCenterOf(at).add(0, 0.8, 0);
        for (ServerPlayer p : l.players()) {
            Vec3 by = to.subtract(p.getEyePosition());
            double far = by.length();
            if (far > 64 || p.isSpectator()) continue;
            if (far < 10) return false;
            if (p.getLookAngle().dot(by.scale(1 / far)) > 0.3 && l.clip(new ClipContext(p.getEyePosition(), to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return false;
        }
        return true;
    }

    /** Whether all of the town is there, with those who live in it, and the far pier. */
    private static boolean whole(ServerLevel l, KalhnPlace.Site s) {
        ChunkPos c = s.town();
        for (int x = -TOWN; x <= TOWN; x++) for (int z = -TOWN; z <= TOWN; z++) if (!there(l, c.x + x, c.z + z)) return false;
        return there(l, s.shore().x, s.shore().z) && there(l, s.pier().getX() >> 4, s.pier().getZ() >> 4);
    }

    private static boolean there(ServerLevel l, int x, int z) { return l.getChunkSource().getChunkNow(x, z) != null && l.areEntitiesLoaded(ChunkPos.asLong(x, z)); }

    private static void people(ServerLevel l, KalhnPlace.Site s, KalhnPlace.Data d) {
        KalhnPlan plan = KalhnPlan.ifReady();
        if (plan == null) return;
        d.peopled = KalhnPlace.lived = true;
        long t = System.nanoTime();
        // somebody may have made the world without it
        BlockPos bell = plan.pier(s.cx(), s.cz(), 0).offset(-2, 0, 0);
        if (!l.getBlockState(bell).is(Blocks.BELL)) { WitchsAtelier.LOGGER.warn("Kalhn: the town was not built at {} {}", s.cx(), s.cz()); return; }
        int n = plan.folk.settle(l, s.cx(), s.cz()).all().size();
        plan.folk.launch(l, s.cx(), s.cz(), s.run(), KalhnPier.bell(s.pier()));
        WitchsAtelier.LOGGER.info("Kalhn: {} people live there now, settled in {} ms", n, (System.nanoTime() - t) / 1_000_000);
    }
}
