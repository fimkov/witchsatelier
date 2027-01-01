package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Far views: the far side of a Windowway whose far end a client does not have (it lies in another dimension, or
 * further off than that client is sent chunks), sent to it as a snapshot of the blocks there.
 *
 * <p>While a player stands within {@link #WATCH_RANGE} of such a window, in front of it, the server keeps the chunks
 * round its far end loaded (as a nether portal does its far end) and sends her client the sections the far side is
 * drawn from ({@link FarRegion}), a few a tick, palette-compressed and deflated ({@link FarSnapshotCodec}). When a block
 * there changes, the sections round it are sent again once the place has been still for {@link #DEBOUNCE} ticks (or
 * {@link #MAX_WAIT} after the first change, whichever comes first), so a working farm does not stream. When she walks
 * off, beyond {@link #DROP_RANGE}, or the window turns, her client is told to drop it. Creatures and block entities on
 * the far side are not in a snapshot.</p>
 */
public final class FarView {
    private FarView() {}

    public static final double WATCH_RANGE = 20, DROP_RANGE = 28;
    /** How often each player's windows are looked over, in ticks. */
    static final int SCAN_EVERY = 10;
    /** At most this many windows a player is sent far views of at once, the nearest. */
    static final int MAX_WATCHED = 2;
    /** At most this many sections built and sent to each player in a tick. */
    static final int SECTIONS_PER_TICK = 12;
    static final int DEBOUNCE = 6, MAX_WAIT = 20;
    /** How far round the far end chunks are held loaded: a 5x5 square, the whole of what the far side draws. */
    static final int TICKET_RADIUS = 2;

    static final TicketType<ChunkPos> TICKET = TicketType.create(WitchsAtelier.MODID + "_far_view", Comparator.comparingLong(ChunkPos::toLong), 60);

    /** For GameTests: mock players have no client channel, but should be treated as if they did (nothing is sent to them). */
    public static boolean includeMockPlayers;

    private static final class Watch {
        final long window;
        final long farFrame;
        final ResourceKey<Level> dim;
        /** The far window as last seen. */
        PortalFrame far;
        final List<FarRegion.Sec> sections;
        /** Sections of the world a ship passes by (see {@link FarRegion#passing}), and where they were last reckoned from. */
        final LongOpenHashSet passing = new LongOpenHashSet();
        Vec3 station;
        final LongOpenHashSet keys = new LongOpenHashSet();
        final LongLinkedOpenHashSet todo = new LongLinkedOpenHashSet();
        final int generation;
        boolean started, complete;
        long changedFirst = -1, changedLast = -1;
        int bytes, parts, sent;
        /** Parts handed to the encoder and not yet sent. */
        int inFlight;
        ChunkPos ticket;

        Watch(long window, ServerLevel there, PortalFrame far, int generation) {
            this.window = window;
            this.farFrame = far.id();
            this.dim = there.dimension();
            this.far = far;
            this.generation = generation;
            this.sections = FarRegion.sections(far.kept(), there.getMinBuildHeight(), there.getMaxBuildHeight());
            for (FarRegion.Sec s : sections) {
                keys.add(s.key());
                todo.add(s.key());
            }
            if (far.aboard()) pass(there);
        }

        /** The ship has gone on: what lies round it now is sent, what it left behind is let go of. */
        void pass(ServerLevel there) {
            Vec3 now = FarRegion.station(far.center());
            if (now.equals(station)) return;
            station = now;
            LongOpenHashSet round = new LongOpenHashSet();
            for (FarRegion.Sec s : FarRegion.passing(now, there.getMinBuildHeight(), there.getMaxBuildHeight())) {
                round.add(s.key());
                if (!passing.add(s.key())) continue;
                keys.add(s.key());
                todo.add(s.key());
            }
            passing.removeIf((long k) -> {
                if (round.contains(k)) return false;
                keys.remove(k);
                todo.remove(k);
                return true;
            });
        }
    }

    /** What has been sent of one window's far view to one player: how many sections, parts and bytes. */
    public record Stats(long window, long farFrame, int sections, int parts, int bytes, boolean complete) {}

    private static final Map<UUID, Map<Long, Watch>> WATCHES = new HashMap<>();
    private static int generations;

    /** What a player is being sent far views of, by window; for tests and the visual check. */
    public static List<Stats> stats(UUID player) {
        Map<Long, Watch> m = WATCHES.get(player);
        if (m == null) return List.of();
        List<Stats> out = new ArrayList<>();
        for (Watch w : m.values()) out.add(new Stats(w.window, w.farFrame, w.sent, w.parts, w.bytes, w.complete));
        return out;
    }

    /**
     * Whether parts are encoded (blocks masked, palettes built, deflated) on {@link #ENCODER} rather than the server
     * thread. The server thread only copies the sections' raw data.
     */
    public static boolean encodeOffThread = !Boolean.getBoolean("witchsatelier.syncReading");
    private static final java.util.concurrent.ExecutorService ENCODER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Witch's Atelier far view encoder");
        t.setDaemon(true);
        return t;
    });

    /** A part encoded off the server thread, waiting to be sent from it. Null data: encoding failed. */
    private record Done(UUID player, Watch watch, int sections, boolean first, byte[] data) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Done> DONE = new java.util.concurrent.ConcurrentLinkedQueue<>();

    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        drain(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean can = p.connection != null && (p.connection.hasChannel(Payloads.FarViewData.TYPE) || includeMockPlayers);
            if (!can) continue;
            if ((now + (p.getUUID().hashCode() & 0xFFFF)) % SCAN_EVERY == 0) scan(server, p, now);
            Map<Long, Watch> m = WATCHES.get(p.getUUID());
            if (m == null || m.isEmpty()) continue;
            if (Ships.frames != null) sail(server, p, m);
            send(server, p, m, now);
        }
        if (now % 200 == 0) WATCHES.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    /** Follows the ships her far views look out of: her client, which has none of them, is told where they are. */
    private static void sail(MinecraftServer server, ServerPlayer p, Map<Long, Watch> m) {
        for (Watch w : m.values()) {
            if (!w.far.aboard()) continue;
            PortalFrame now = WindowwayService.frame(server.getLevel(w.dim), w.farFrame);
            if (now == null || !now.aboard()) continue;
            if (!now.place().equals(w.far.place())) Net.toPlayer(p, new Payloads.WindowwayDrift(w.farFrame, now.place()));
            w.far = now;
            w.pass(server.getLevel(w.dim));
        }
    }

    /** Looks over the windows round a player: starts far views of those that need one, drops those she has left. */
    private static void scan(MinecraftServer server, ServerPlayer p, long now) {
        Map<Long, Watch> m = WATCHES.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
        List<WindowwayService.Seeing> seen = WindowwayService.seenBy(p, DROP_RANGE);
        Vec3 eye = p.getEyePosition();
        seen.sort(Comparator.comparingDouble(s -> s.frame().center().distanceTo(eye)));
        Map<Long, WindowwayService.Seeing> want = new HashMap<>();
        for (WindowwayService.Seeing s : seen) {
            if (want.size() >= MAX_WATCHED) break;
            if (!needed(p, s.dest())) continue;
            Watch w = m.get(s.frame().id());
            boolean already = w != null && w.farFrame == s.dest().frame().id() && w.dim == s.dest().level().dimension()
                    && w.far.samePlace(s.dest().frame());
            if (already || s.frame().center().distanceTo(eye) <= WATCH_RANGE) want.put(s.frame().id(), s);
        }
        for (Iterator<Map.Entry<Long, Watch>> it = m.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Watch> e = it.next();
            WindowwayService.Seeing s = want.get(e.getKey());
            Watch w = e.getValue();
            if (s != null && w.farFrame == s.dest().frame().id() && w.dim == s.dest().level().dimension() && w.far.samePlace(s.dest().frame())) continue;
            it.remove();
            Net.toPlayer(p, new Payloads.FarViewDrop(w.window));
        }
        for (WindowwayService.Seeing s : want.values()) {
            Watch w = m.get(s.frame().id());
            if (w == null) {
                w = new Watch(s.frame().id(), s.dest().level(), s.dest().frame(), ++generations);
                m.put(w.window, w);
            }
            hold(s.dest().level(), w);
        }
        if (m.isEmpty()) WATCHES.remove(p.getUUID());
    }

    /**
     * Whether a player's client lacks what a window leads to: it is in another dimension, or not all of the chunks the
     * far side is drawn from are ones the server sends her.
     */
    static boolean needed(ServerPlayer p, WindowwayService.Dest d) {
        if (d.level() != p.serverLevel()) return true;
        ChunkTrackingView view = p.getChunkTrackingView();
        Vec3 c = d.frame().center();
        if (d.frame().aboard() && !Ships.frames.sentTo(p, Ships.blockOf(d.frame()))) return true;
        int r = FarRegion.RADIUS;
        for (int cx = SectionPos.blockToSectionCoord(c.x - r); cx <= SectionPos.blockToSectionCoord(c.x + r); cx++)
            for (int cz = SectionPos.blockToSectionCoord(c.z - r); cz <= SectionPos.blockToSectionCoord(c.z + r); cz++)
                if (!view.contains(cx, cz)) return true;
        return false;
    }

    /** Keeps the far end loaded while someone looks at it, as a nether portal keeps its far end. */
    private static void hold(ServerLevel there, Watch w) {
        ChunkPos at = new ChunkPos(BlockPos.containing(w.far.center()));
        there.getChunkSource().addRegionTicket(TICKET, at, TICKET_RADIUS, at);
        w.ticket = at;
    }

    private static void send(MinecraftServer server, ServerPlayer p, Map<Long, Watch> m, long now) {
        int budget = SECTIONS_PER_TICK;
        for (Watch w : m.values()) {
            if (budget <= 0) break;
            if (w.todo.isEmpty()) continue;
            // a far view not yet sent whole goes out at once; changes wait until the place is still
            if (w.complete && w.changedFirst >= 0 && now - w.changedLast < DEBOUNCE && now - w.changedFirst < MAX_WAIT) continue;
            ServerLevel there = server.getLevel(w.dim);
            if (there == null) continue;
            List<Raw> part = new ArrayList<>();
            List<String> biomes = new ArrayList<>();
            Map<Holder<Biome>, Integer> biomeIds = new HashMap<>();
            for (Iterator<Long> it = w.todo.iterator(); it.hasNext() && part.size() < budget; ) {
                long key = it.next();
                Raw r = grab(there, w.passing.contains(key) ? null : w.far.kept(), SectionPos.x(key), SectionPos.y(key), SectionPos.z(key), biomes, biomeIds);
                if (r == null) continue;
                part.add(r);
                it.remove();
            }
            if (part.isEmpty()) continue;
            budget -= part.size();
            boolean first = !w.started;
            w.started = true;
            w.inFlight++;
            int minY = there.getMinBuildHeight(), height = there.getHeight();
            boolean sky = there.dimensionType().hasSkyLight();
            String type = there.dimensionTypeRegistration().unwrapKey().map(k -> k.location().toString()).orElse("");
            UUID who = p.getUUID();
            Runnable job = () -> {
                byte[] data = null;
                try {
                    List<FarSnapshotCodec.Section> built = new ArrayList<>(part.size());
                    for (Raw r : part) built.add(r.build());
                    data = FarSnapshotCodec.encode(new FarSnapshotCodec.Snapshot(minY, height, sky, type, biomes, built));
                } catch (RuntimeException e) {
                    WitchsAtelier.LOGGER.error("[windowway] encoding a far view part failed", e);
                }
                DONE.add(new Done(who, w, part.size(), first, data));
            };
            if (encodeOffThread) ENCODER.execute(job);
            else job.run();
        }
        if (!encodeOffThread) drain(server);
    }

    /** Sends the parts the encoder has finished, from the server thread, to players still watching those windows. */
    private static void drain(MinecraftServer server) {
        for (Done d; (d = DONE.poll()) != null; ) {
            Watch w = d.watch();
            w.inFlight--;
            Map<Long, Watch> m = WATCHES.get(d.player());
            ServerPlayer p = server.getPlayerList().getPlayer(d.player());
            // dropped meanwhile (walked off, the window turned): the client was told to forget it
            if (p == null || m == null || m.get(w.window) != w || d.data() == null) continue;
            if (d.data().length > Payloads.FarViewData.MAX_BYTES) {
                WitchsAtelier.LOGGER.warn("[windowway] far view part of {} bytes dropped", d.data().length);
                continue;
            }
            Net.toPlayer(p, new Payloads.FarViewData(w.window, w.farFrame, w.generation, d.first(), d.data()));
            w.bytes += d.data().length;
            w.parts++;
            w.sent += d.sections();
            if (w.todo.isEmpty() && w.inFlight == 0) {
                w.complete = true;
                w.changedFirst = w.changedLast = -1;
            }
        }
    }

    /** A block changed in a loaded chunk: far views showing it send the sections round it again, before long. */
    public static void blockChanged(ServerLevel level, BlockPos pos) {
        if (WATCHES.isEmpty() || !level.getServer().isSameThread()) return;
        long now = level.getServer().getTickCount();
        int sx = SectionPos.blockToSectionCoord(pos.getX()), sy = SectionPos.blockToSectionCoord(pos.getY()), sz = SectionPos.blockToSectionCoord(pos.getZ());
        for (Map<Long, Watch> m : WATCHES.values()) {
            for (Watch w : m.values()) {
                if (w.dim != level.dimension()) continue;
                boolean any = false;
                // the light of a change reaches the sections beside it
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    long k = SectionPos.asLong(sx + dx, sy + dy, sz + dz);
                    if (!w.keys.contains(k)) continue;
                    w.todo.add(k);
                    any = true;
                }
                if (!any) continue;
                if (w.changedFirst < 0) w.changedFirst = now;
                w.changedLast = now;
            }
        }
    }

    /**
     * A block a witch changed with her own hands through a window (see {@link FarHands}): far views showing it send
     * the sections round it again at the next tick, without the wait that keeps a working farm from streaming.
     */
    public static void changedByHand(ServerLevel level, BlockPos pos) {
        if (WATCHES.isEmpty()) return;
        blockChanged(level, pos);
        long now = level.getServer().getTickCount();
        long key = SectionPos.asLong(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getY()), SectionPos.blockToSectionCoord(pos.getZ()));
        for (Map<Long, Watch> m : WATCHES.values()) {
            for (Watch w : m.values()) {
                if (w.dim == level.dimension() && w.keys.contains(key)) w.changedFirst = now - MAX_WAIT;
            }
        }
    }

    /** Forgets a player's far views (she left, or changed dimension and will be looked over afresh). */
    public static void forget(UUID player) {
        WATCHES.remove(player);
    }

    /**
     * The raw data of one section, copied on the server thread: its blocks (a copy of the section's palette
     * container), its light and its biome cells. {@link #build} masks and lays it out off the thread.
     */
    record Raw(PortalFrame far, int sx, int sy, int sz, net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState> blocks,
               boolean sky, DataLayer skyL, int[] column, DataLayer blockL, int[] cells) {
        /** The section as a snapshot holds it. Blocks outside what the far side draws are left out as air. */
        FarSnapshotCodec.Section build() {
            int[] states = new int[FarSnapshotCodec.BLOCKS];
            byte[] light = new byte[FarSnapshotCodec.BLOCKS];
            int air = Block.getId(Blocks.AIR.defaultBlockState());
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int i = FarSnapshotCodec.Section.at(x, y, z);
                int wx = sx * 16 + x, wy = sy * 16 + y, wz = sz * 16 + z;
                states[i] = blocks == null || !FarRegion.kept(far, wx, wy, wz) ? air : Block.getId(blocks.get(x, y, z));
                int s = !sky ? 0 : skyL != null ? skyL.get(x, y, z) : column[z * 16 + x];
                int b = blockL != null ? blockL.get(x, y, z) : 0;
                light[i] = (byte) ((s << 4) | b);
            }
            return FarSnapshotCodec.section(sx, sy, sz, states, light, cells);
        }
    }

    /**
     * One section of a snapshot, or null while its chunk is not loaded. Blocks outside what the far side draws are left
     * out as air; the light is kept everywhere, since faces at the edge are lit by it.
     */
    static FarSnapshotCodec.Section capture(ServerLevel level, PortalFrame far, int sx, int sy, int sz, List<String> biomes, Map<Holder<Biome>, Integer> biomeIds) {
        Raw r = grab(level, far, sx, sy, sz, biomes, biomeIds);
        return r == null ? null : r.build();
    }

    /** The raw data of one section (see {@link Raw}), or null while its chunk is not loaded. Server thread. */
    static Raw grab(ServerLevel level, PortalFrame far, int sx, int sy, int sz, List<String> biomes, Map<Holder<Biome>, Integer> biomeIds) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        if (chunk == null) return null;
        int idx = level.getSectionIndexFromSectionY(sy);
        if (idx < 0 || idx >= chunk.getSections().length) return null;
        LevelChunkSection sec = chunk.getSection(idx);
        SectionPos sp = SectionPos.of(sx, sy, sz);
        boolean sky = level.dimensionType().hasSkyLight();
        DataLayer skyL = sky ? level.getLightEngine().getLayerListener(LightLayer.SKY).getDataLayerData(sp) : null;
        DataLayer blockL = level.getLightEngine().getLayerListener(LightLayer.BLOCK).getDataLayerData(sp);
        // a section with no sky light of its own is lit, column by column, as the bottom of the one above it
        int[] column = null;
        if (sky && skyL == null) {
            column = new int[256];
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                column[z * 16 + x] = level.getBrightness(LightLayer.SKY, q.set(sx * 16 + x, sy * 16, sz * 16 + z));
        }
        int[] cells = new int[FarSnapshotCodec.CELLS];
        for (int qy = 0; qy < 4; qy++) for (int qz = 0; qz < 4; qz++) for (int qx = 0; qx < 4; qx++) {
            Holder<Biome> b = sec.getNoiseBiome(qx, qy, qz);
            Integer id = biomeIds.get(b);
            if (id == null) {
                id = biomes.size();
                biomes.add(b.unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains"));
                biomeIds.put(b, id);
            }
            cells[(qy << 4) | (qz << 2) | qx] = id;
        }
        return new Raw(far, sx, sy, sz, sec.hasOnlyAir() ? null : sec.getStates().copy(), sky,
                skyL == null ? null : skyL.copy(), column, blockL == null ? null : blockL.copy(), cells);
    }
}
