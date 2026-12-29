package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.BloodInk;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import com.fimkov.witchsatelier.worldgen.WorldGlyphs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

/**
 * The labyrinths people are in: who went into which and from where, the spell that holds each up, its dragon, and how it ends. Kept
 * with the world, so that a stop in the middle changes nothing. A labyrinth lives from the first who runs into it in the mist
 * until its spell is gone or nobody is left in it.
 */
public final class LabyrinthLives extends SavedData {
    private static final String NAME = "witchsatelier_labyrinth_lives";
    /** On a dragon: it belongs to a labyrinth people went into, and is gone with it. On an item: whose it was who fell there. */
    private static final String BOUND = "witchsatelier_labyrinth", FELL = "witchsatelier_fell";
    /** These hold a place for some seconds and run out by themselves: nothing of a labyrinth ever stays loaded for good. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create(WitchsAtelier.MODID + "_labyrinth", Comparator.comparingLong(ChunkPos::toLong), 60),
            /** Where somebody has just left: let go ten seconds later, so that chunks are not dropped and wanted again in one breath. */
            LINGER = TicketType.create(WitchsAtelier.MODID + "_labyrinth_left", Comparator.comparingLong(ChunkPos::toLong), 200);

    /**
     * His spell as he closes his passages with it, and as it can be drawn by hand: the eye that sees them wander, and closed ground on
     * every side. No page of the library has it. The great one that holds the labyrinth is {@link LabyrinthSeal}.
     */
    public static final GlyphLibrary.Recipe SPELL = new GlyphLibrary.Recipe("endless_labyrinth", null, SignType.VISION, 0.5,
            List.of(new GlyphLibrary.Signs(SignType.REGION, 4, 45, 0.26)), null);

    /** Where somebody came from; no place at all for one who got in some other way, and is sent to where she would wake. */
    static final class Traveller {
        ResourceKey<Level> dim;
        Vec3 at;
        float yaw;
        int deaths;
        /** Where the mist lies that leads home, once she has fallen too often. */
        BlockPos door;
        /** Where she stood in the city first, or came to last. */
        Vec3 inside;
        // not kept
        /** While she lies dead: where she will come to, kept loaded for her. */
        BlockPos next;
        Mists.Bank bank;
        int searched;
    }

    public enum Cause { SPELL_GONE, NOBODY_LEFT, TURNED_OFF, COMMAND }

    public static final class Life {
        public final Cell cell;
        final Map<UUID, Traveller> people = new LinkedHashMap<>();
        /** The chunks where somebody fell and their things may lie, whoever has left since; and those the tame ones in the city were last seen in. */
        final Set<Long> fell = new java.util.LinkedHashSet<>();
        final Map<UUID, Long> pets = new HashMap<>();
        /** Who was in it when it ended: what they threw down is still theirs, though they went home before the others. */
        final Set<UUID> last = new java.util.LinkedHashSet<>();
        /** The strokes of the spell as he drew it; empty until it is drawn. */
        List<Long> ink = List.of();
        UUID dragon;
        /** Once it ends: whose ink the Stranger's blood falls into, and whether it has. Somebody left without it gets it on coming home. */
        UUID chosen;
        boolean dropped;
        /** Where it was last, for the ground under it to be loaded when it is far from everybody and yet has to know of them. */
        BlockPos beast;
        // not kept
        LabyrinthEnd show;
        /** Since when what is left in there is waited for. */
        private long since;
        Ready ready;
        Cause cause;
        long endingSince;

        Life(Cell cell) {
            this.cell = cell;
        }

        public Set<UUID> people() {
            return Set.copyOf(people.keySet());
        }

        public List<Long> ink() {
            return ink;
        }

        /** Where the dragon was last seen, once there is one: it sleeps on where nothing is loaded. */
        public BlockPos beast() {
            return beast;
        }

        public UUID dragon() {
            return dragon;
        }

        /** Whether the spell is on its wall. */
        public boolean drawn() {
            return !ink.isEmpty();
        }

        /** Whom the Stranger's blood is for, once it ends. */
        public UUID chosen() {
            return chosen;
        }

        public boolean dropped() {
            return dropped;
        }

        /** What is played while it ends, or null. */
        public LabyrinthEnd show() {
            return show;
        }

        public boolean ending() {
            return cause != null;
        }

        /** Where the way home of that one lies, or null. */
        public BlockPos door(UUID who) {
            Traveller t = people.get(who);
            return t == null ? null : t.door;
        }

        /** With the sky over it, where they hang in the end and may let something fall. */
        AABB box() {
            BlockPos c = cell.corner();
            return new AABB(c.getX(), 0, c.getZ(), c.getX() + LabyrinthPlan.SIZE, 512, c.getZ() + LabyrinthPlan.SIZE);
        }
    }

    /** Somebody to be brought home as soon as she can be: when she comes back to the game, or to life. And what is to be handed to her. */
    static final class Return {
        ResourceKey<Level> dim;
        Vec3 at;
        float yaw;
        /** Whether she still has to be moved, or only gets her things. */
        boolean move;
        /** His blood is still to fall into the ink she carries. */
        boolean ink;
        /** How she comes there, if that is in this moment: not kept, somebody who comes back later simply stands there. */
        LabyrinthEnd.Arrival arrival;
        final List<ItemStack> things = new ArrayList<>();
        /** Her tame ones, as they would be saved. */
        final List<CompoundTag> pets = new ArrayList<>();

        void add(ItemStack s) {
            s = s.copy();
            for (ItemStack t : things) if (ItemStack.isSameItemSameComponents(s, t)) {
                int n = Math.min(s.getCount(), t.getMaxStackSize() - t.getCount());
                if (n > 0) {
                    t.grow(n);
                    s.shrink(n);
                }
            }
            if (!s.isEmpty()) things.add(s);
        }
    }

    /** For the tests: that labyrinth and its people as they would be after a stop of the server in this moment, the others left alone. */
    public void debugReread(Cell cell, UUID who, HolderLookup.Provider registries) {
        LabyrinthLives read = load(save(new CompoundTag(), registries), registries);
        lives.remove(cell);
        returning.remove(who);
        if (read.lives.containsKey(cell)) lives.put(cell, read.lives.get(cell));
        if (read.returning.containsKey(who)) returning.put(who, read.returning.get(who));
    }

    private final Map<Cell, Life> lives = new LinkedHashMap<>();
    private final Map<UUID, Return> returning = new LinkedHashMap<>();
    /** When each was last in a labyrinth, by the overworld's time. */
    private final Map<UUID, Long> left = new HashMap<>();
    /** The last night he ran from each. */
    private final Map<UUID, Long> ran = new HashMap<>();
    /** How many labyrinths there have been: none is ever used again. */
    private int used;
    private final Set<Integer> spoken = new HashSet<>();
    /** When it is worth trying again to have him turn up for somebody. Not kept. */
    private final Map<UUID, Long> next = new HashMap<>();

    public static LabyrinthLives of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(LabyrinthLives::new, LabyrinthLives::load), NAME);
    }

    public static ServerLevel labyrinth(MinecraftServer server) {
        return server.getLevel(LabyrinthDragonEntity.LABYRINTH);
    }

    public static void register(IEventBus bus) {
        bus.addListener((ServerTickEvent.Post e) -> {
            Mists.tick(e.getServer());
            ServerLevel lab = labyrinth(e.getServer());
            if (lab == null) return;
            of(e.getServer()).tick(e.getServer(), lab);
            LabyrinthGates.tick(lab);
        });
        bus.addListener(LabyrinthLives::onDrops);
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            // she may have died in the mist that was to take her home, and has come to where there is none; or where it still has to
            if (e.getEntity() instanceof ServerPlayer p) Mists.tell(p, p.serverLevel() == labyrinth(p.server) && of(p.server).lifeOf(p.getUUID()) instanceof Life l && l.ending() ? 1 : 0);
        });
        bus.addListener((EntityJoinLevelEvent e) -> {
            // the dragon of a labyrinth that ended while it was not loaded
            if (e.loadedFromDisk() && e.getEntity() instanceof LabyrinthDragonEntity d && e.getLevel() instanceof ServerLevel l && d.getPersistentData().getBoolean(BOUND)
                    && l.dimension() == LabyrinthDragonEntity.LABYRINTH) {
                Life life = of(l.getServer()).lives.get(Cell.at(d.getX(), d.getZ()));
                if (life == null || !d.getUUID().equals(life.dragon)) e.setCanceled(true);
            }
        });
        bus.addListener((ServerStoppedEvent e) -> { Mists.clear(); MistWindows.clear(); LOST.clear(); });
    }

    public static boolean allowed() {
        return ServerConfig.get(ServerConfig.LABYRINTH_OPEN);
    }

    // ------------------------------------------------------------------------------------------------ before anybody goes in

    /** Where somebody can be set down in the middle of a run: a street, and how far one runs on in it that way. */
    public record Place(BlockPos at, double free) {}

    /** A labyrinth made ready for those who run after him: drawn up on another thread, and the streets they may come to held loaded. */
    public static final class Ready {
        /** Blocks beside her way that have to be free too, how much of it is looked at, and how near the dragon's bed and the gates nobody comes in. */
        private static final double BESIDE = 0.6, AWAY = 60, GATES = 48;
        final int number;
        public final Cell cell;
        private final ServerLevel lab;
        final CompletableFuture<LabyrinthPlan> plan;
        /** Places in the open streets, a few blocks apart. */
        private final CompletableFuture<List<Spot>> streets;
        private boolean begun;
        /** The chunks held for it by their middle, and when last. */
        private final Map<BlockPos, Long> held = new HashMap<>();
        /** Where the first came in: the others come in near there. */
        private BlockPos first;
        /** For the tests: it does not get ready. */
        public boolean debugNever;

        private Ready(int number, ServerLevel lab) {
            this.number = number;
            this.lab = lab;
            cell = cell(number);
            plan = Labyrinths.planLater(lab, cell);
            streets = plan == null ? null : plan.thenApplyAsync(Ready::streets);
        }

        /** Whether the city is drawn up. Never waits for it. */
        public boolean planned() {
            return !debugNever && streets != null && streets.isDone() && !streets.isCompletedExceptionally();
        }

        static List<Spot> streets(LabyrinthPlan plan) {
            Set<Spot> out = new java.util.LinkedHashSet<>();
            for (List<Spot> road : plan.streets) for (int i = 0; i + 1 < road.size(); i++) {
                Spot a = road.get(i), b = road.get(i + 1);
                int dx = Integer.signum(b.x() - a.x()), dz = Integer.signum(b.z() - a.z()), n = Math.abs(b.x() - a.x()) + Math.abs(b.z() - a.z());
                for (int k = 0; k <= n; k += 3) for (int aside = -6; aside <= 6; aside += 2) for (int up = -14; up <= 14; up++) {
                    Spot at = new Spot(a.x() + dx * k - dz * aside, a.y() + up, a.z() + dz * k + dx * aside);
                    if (at.x() > 0 && at.z() > 0 && at.x() < LabyrinthPlan.SIZE && at.z() < LabyrinthPlan.SIZE && at.y() > LabyrinthPlan.BOTTOM && at.y() < LabyrinthPlan.TOP && plan.walked(at)
                            && Math.hypot(at.x() - plan.bed.x(), at.z() - plan.bed.z()) > AWAY) out.add(at);
                }
            }
            // whoever runs on through a gate at once has two crossings for one
            List<Spot> far = out.stream().filter(at -> plan.gates.stream().noneMatch(g -> Math.hypot(at.x() - g.x(), at.z() - g.z()) < GATES)).toList();
            return far.isEmpty() ? List.copyOf(out) : far;
        }

        /** How far one runs from there that way on level ground with nothing before one, up to {@code most}. */
        public double free(BlockPos from, Vec3 way, double most) {
            return free(plan.join(), cell, from, way, most);
        }

        static double free(LabyrinthPlan p, Cell cell, BlockPos from, Vec3 way, double most) {
            BlockPos c = cell.corner();
            double x = from.getX() - c.getX() + 0.5, z = from.getZ() - c.getZ() + 0.5;
            for (double d = 0; d < most; d += 0.5) for (int side = -1; side <= 1; side++) {
                int bx = Mth.floor(x + way.x * d - way.z * side * BESIDE), bz = Mth.floor(z + way.z * d + way.x * side * BESIDE);
                if (bx < 0 || bz < 0 || bx >= LabyrinthPlan.SIZE || bz >= LabyrinthPlan.SIZE || !p.walked(new Spot(bx, from.getY(), bz))) return d;
            }
            return most;
        }

        /**
         * The best place to set down somebody who runs that way: long and level ahead, some of the same street behind, and for all but
         * the first near where the others came in. Null before the city is drawn up.
         */
        public Place place(Vec3 way, ServerPlayer who) {
            return place(way, who, 28);
        }

        /** The same for one who should have {@code need} blocks free before her. */
        Place place(Vec3 way, ServerPlayer who, double need) {
            if (!planned()) return null;
            Place best = null;
            double most = -1;
            // near the first if that will do, else a little farther from her
            for (int reach : first == null ? new int[]{1000} : new int[]{20, 40, 80, 1000}) if (best == null || best.free < Math.min(need, reach == 40 ? need * 0.7 : reach == 80 ? need * 0.55 : 10)) for (Spot s : streets.join()) {
                BlockPos at = cell.pos(s);
                if (first != null && at.distSqr(first) > reach * reach) continue;
                double on = free(at, way, 48);
                if (on < 8) continue;
                double how = Math.min(on, need + 4) + 0.4 * free(at, way.scale(-1), 8) - (first == null ? 0 : 0.2 * Math.sqrt(at.distSqr(first)));
                // where all is loaded already she need not run about in the mist until it is
                if (on >= need) for (BlockPos near : held.keySet()) if (Math.max(Math.abs(near.getX() - at.getX()), Math.abs(near.getZ() - at.getZ())) < 24) {
                    how += 12;
                    break;
                }
                if (how > most) {
                    most = how;
                    best = new Place(at, on);
                }
            }
            return best;
        }

        /** Where the first of them came in, null for nobody yet. */
        BlockPos beside() { return first; }

        private Place likely;

        /** Long before she runs: a street for the way she will most likely go is built meanwhile, and one near it will be chosen then. */
        public void prepare(Vec3 way, ServerPlayer who) {
            if (likely == null) likely = place(way, who);
            if (likely != null) holds(likely);
        }

        /** For the log: when a place was asked for, and those that came. */
        private final Map<BlockPos, Long> asked = new HashMap<>();
        private final Set<BlockPos> told = new HashSet<>();

        /** Holds that place and what lies ahead of it, and says whether it is loaded by now. */
        public boolean holds(Place p) {
            long now = lab.getGameTime();
            Long at = held.get(p.at());
            if (at == null || now - at >= 20) {
                held.values().removeIf(t -> now - t > 100);
                held.put(p.at(), now);
                // first what she comes down on, then what she sees from there
                hold(lab, p.at(), loaded(lab, p.at(), 1) ? 4 : 2);
            }
            // a chunk is there before what lives in it has been read, and until then nobody finds a pet that comes in
            boolean there = loaded(lab, p.at(), 2) && lab.areEntitiesLoaded(ChunkPos.asLong(p.at()));
            if (asked.putIfAbsent(p.at(), System.currentTimeMillis()) == null) WitchsAtelier.LOGGER.debug("The place at {} is asked for", p.at());
            else if (there && told.add(p.at())) WitchsAtelier.LOGGER.debug("The place at {} is there after {} ms", p.at(), System.currentTimeMillis() - asked.get(p.at()));
            return there;
        }

        /** For the log: which chunks of it are not there yet, and what they wait for. */
        String missing(Place p) {
            StringBuilder out = new StringBuilder();
            ChunkPos c = new ChunkPos(p.at());
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                ChunkPos one = new ChunkPos(c.x + x, c.z + z);
                boolean read = lab.areEntitiesLoaded(one.toLong());
                if (lab.getChunkSource().getChunkNow(one.x, one.z) == null || !read) out.append(one).append(' ').append(lab.getChunkSource().getChunkDebugData(one)).append(read ? "" : " entities not read").append("; ");
            }
            return out.toString();
        }

        /**
         * There, or some steps beside it if somebody stands there already: where it is as free before her, the way she goes, as it is
         * there, and if no such place is left where it is freest. {@code way} may be null if nothing is known of it.
         */
        static Vec3 beside(ServerLevel lab, LabyrinthPlan plan, Cell cell, Entity who, BlockPos at, double above, Vec3 way) {
            Vec3 best = null;
            double most = -1, need = way == null ? 0 : free(plan, cell, at, way, 28) - 2;
            for (int r = 0; r <= 3; r++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                BlockPos p = at.offset(x, 0, z), in = p.subtract(cell.corner());
                if (Math.max(Math.abs(x), Math.abs(z)) != r || !plan.walked(new Spot(in.getX(), in.getY(), in.getZ()))) continue;
                double on = way == null ? 0 : free(plan, cell, p, way, 28);
                if (on <= most) continue;
                Vec3 v = Vec3.atBottomCenterOf(p).add(0, above, 0);
                AABB box = who.getBoundingBox().move(v.subtract(who.position()));
                if (!lab.noCollision(who, box.deflate(0.01)) || !lab.getEntitiesOfClass(Player.class, box).isEmpty()) continue;
                if (on >= need) return v;
                most = on;
                best = v;
            }
            return best;
        }
    }

    /** Begins to make the next labyrinth ready. One nobody goes into in the end is the next one again. Null where there is no labyrinth of ours. */
    public Ready ready(MinecraftServer server) {
        ServerLevel lab = labyrinth(server);
        if (lab == null) return null;
        int n = used;
        // none beyond the world's border: people would be hurt there, and could touch nothing
        while (spoken.contains(n) || !within(lab, cell(n))) if (++n > used + 4096) return null;
        Ready r = new Ready(n, lab);
        if (r.plan == null) return null;
        spoken.add(n);
        return r;
    }

    private static boolean within(ServerLevel lab, Cell cell) {
        BlockPos c = cell.corner();
        return lab.getWorldBorder().isWithinBounds(new AABB(c.getX() - 1, 0, c.getZ() - 1, c.getX() + LabyrinthPlan.SIZE + 1, 1, c.getZ() + LabyrinthPlan.SIZE + 1));
    }

    public void release(Ready ready) {
        if (ready != null && !ready.begun) spoken.remove(ready.number);
    }

    /** The labyrinths lie one beside the other in a square that grows outwards. */
    static Cell cell(int n) {
        int ring = (int) Math.floor((Math.sqrt(n) + 1) / 2);
        if (ring == 0) return new Cell(0, 0);
        int side = ring * 2, k = n - (side - 1) * (side - 1), leg = k / side, on = k % side;
        return switch (leg) {
            case 0 -> new Cell(ring, -ring + 1 + on);
            case 1 -> new Cell(ring - 1 - on, ring);
            case 2 -> new Cell(-ring, ring - 1 - on);
            default -> new Cell(-ring + 1 + on, -ring);
        };
    }

    public static void hold(ServerLevel level, BlockPos at, int reach) {
        ChunkPos c = new ChunkPos(at);
        level.getChunkSource().addRegionTicket(TICKET, c, reach, c);
    }

    static boolean loaded(ServerLevel level, BlockPos at, int reach) {
        ChunkPos c = new ChunkPos(at);
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) if (level.getChunkSource().getChunkNow(c.x + x, c.z + z) == null) return false;
        return true;
    }

    // ------------------------------------------------------------------------------------------------ in and out

    /** Running on in the mist she is in the city, and with her the tame ones at her heels. {@code above} is how high over the ground she is just then, {@code way} the way she goes. */
    boolean enter(ServerPlayer who, Ready ready, Place place, double above, Vec3 way) {
        Life life = lives.get(ready.cell);
        if (!allowed() || !within(ready.lab, ready.cell) || life == null && ready.begun || life != null && (life.ready != ready || life.ending())) return false;
        Vec3 on = way.multiply(1, 0, 1).normalize();
        Vec3 at = Ready.beside(ready.lab, ready.plan.join(), ready.cell, who.getRootVehicle(), place.at(), above, on);
        if (at == null) return false;
        if (life == null) {
            life = new Life(ready.cell);
            life.ready = ready;
            ready.begun = true;
            ready.first = place.at();
            used = Math.max(used, ready.number + 1);
            lives.put(ready.cell, life);
        }
        for (Life other : lives.values()) if (other != life && other.people.remove(who.getUUID()) instanceof Traveller t) thin(t);
        returning.computeIfPresent(who.getUUID(), (k, r) -> { r.move = false; return r; });
        Traveller t = new Traveller();
        ServerLevel from = who.serverLevel();
        t.dim = from.dimension();
        t.at = who.getRootVehicle().position().add(0, -above, 0);
        t.yaw = who.getYRot();
        life.people.put(who.getUUID(), t);
        setDirty();
        t.inside = at;
        // a tame one only sets out after her at ten blocks, and is beside her again at twelve
        List<TamableAnimal> pets = pets(from, who, who.getBoundingBox().inflate(14));
        send(who, ready.lab, at, on.scale(ready.free(BlockPos.containing(at.add(0, 0.01 - above, 0)), on, 48)));
        for (TamableAnimal pet : pets) pet.changeDimension(new DimensionTransition(ready.lab, at.add(0, -above, 0), Vec3.ZERO, pet.getYRot(), 0, DimensionTransition.DO_NOTHING));
        if (!Labyrinths.guarded && !warned) {
            warned = true;
            WitchsAtelier.LOGGER.warn("The fix for chunks taken back while they are unloaded (ChunkMapMixin) has not run yet. If another mod replaces that part of the game, a world closed while a labyrinth is generated may hang.");
        }
        WitchsAtelier.LOGGER.info("{} goes into labyrinth {} {}", who.getGameProfile().getName(), life.cell.x(), life.cell.z());
        return true;
    }

    /** For films: she is there at once, looking that way, if it is ready and loaded by now. */
    public static boolean debugEnter(ServerPlayer who, Ready ready, Vec3 way) {
        Place place = ready.place(way, who);
        return place != null && ready.holds(place) && of(who.server).enter(who, ready, place, 0, way);
    }

    /** For the harness: she is in that labyrinth, at that place, as if she had come through a passage from the overworld. */
    public Life debugEnter(ServerPlayer who, Ready ready, Vec3 at, float yaw, Vec3 home) {
        Life life = lives.computeIfAbsent(ready.cell, Life::new);
        life.ready = ready;
        ready.begun = true;
        used = Math.max(used, ready.number + 1);
        Traveller t = new Traveller();
        t.dim = Level.OVERWORLD;
        t.at = home;
        t.inside = at;
        returning.remove(who.getUUID());
        life.people.put(who.getUUID(), t);
        send(who, ready.lab, at, yaw);
        return life;
    }

    private static boolean warned;

    private static List<TamableAnimal> pets(ServerLevel level, Player who, AABB box) {
        return level.getEntitiesOfClass(TamableAnimal.class, box, a -> a.isAlive() && a.isTame() && !a.isOrderedToSit() && !a.isPassenger() && !a.isLeashed() && who.getUUID().equals(a.getOwnerUUID()));
    }

    /** As she is set down, looking that way: out of the light of the end, with no mist about it. */
    private static void send(ServerPlayer who, ServerLevel to, Vec3 at, float yaw) {
        who.stopRiding();
        who.teleportTo(to, at.x, at.y, at.z, yaw, 0);
        who.setDeltaMovement(Vec3.ZERO);
        who.resetFallDistance();
    }

    /** Moves her there as she is, whichever way she looks and goes, on her horse if she sits on one; her client hides it in the mist, and lets her see again before the {@code free} way there is at its end. */
    private static void send(ServerPlayer who, ServerLevel to, Vec3 at, Vec3 free) {
        Mists.crosses(who, new LabyrinthPayloads.Cross(free));
        Entity on = who.getRootVehicle();
        if (on != who && Mists.mount(on)) on.changeDimension(new DimensionTransition(to, at, on.getDeltaMovement(), on.getYRot(), on.getXRot(), DimensionTransition.DO_NOTHING));
        else {
            who.stopRiding();
            who.teleportTo(to, at.x, at.y, at.z, who.getYRot(), who.getXRot());
        }
        who.resetFallDistance();
    }

    /** She walks out alone, by a way home; whoever stays, stays. */
    public boolean leave(ServerPlayer who) {
        for (Life life : lives.values()) {
            Traveller t = life.people.remove(who.getUUID());
            if (t == null) continue;
            thin(t);
            boolean hers = life.show == null || life.show.hers(who.getUUID());
            if (life.show != null) life.show.leaves(who.getUUID(), who);
            Return r = home(who.getUUID(), t);
            // before he has come to her another takes her place, if there is one
            if (hers) r.ink |= owed(life, who.getUUID());
            // the dead are brought home when they come to
            if (who.isAlive()) bringHome(who, r);
            return true;
        }
        // nobody knows where she came from: she wakes where she would have
        if (who.level().dimension() != LabyrinthDragonEntity.LABYRINTH) return false;
        Return r = home(who.getUUID(), new Traveller());
        if (who.isAlive()) bringHome(who, r);
        return true;
    }

    Return home(UUID who, Traveller t) {
        Return r = returning.computeIfAbsent(who, k -> new Return());
        r.dim = t.dim;
        r.at = t.at;
        r.yaw = t.yaw;
        r.move = true;
        left.put(who, now());
        setDirty();
        return r;
    }

    private long time;

    private long now() {
        return time;
    }

    /** Moves her home and hands her what was brought along; her tame ones come too. */
    void bringHome(ServerPlayer who, Return r) {
        if (r.move) {
            r.move = false;
            LabyrinthEnd.lands(who);
            ServerLevel from = who.serverLevel();
            List<TamableAnimal> pets = from.dimension() == LabyrinthDragonEntity.LABYRINTH ? pets(from, who, who.getBoundingBox().inflate(48)) : List.of();
            DimensionTransition to = way(who, r);
            if (r.arrival != null) {
                to = r.arrival.place(who, to);
                send(who, to.newLevel(), to.pos(), to.yRot());
                r.arrival.there(who);
                r.arrival = null;
            } else send(who, to.newLevel(), to.pos(), Vec3.ZERO);
            for (TamableAnimal pet : pets) pet.changeDimension(new DimensionTransition(to.newLevel(), to.pos(), Vec3.ZERO, to.yRot(), 0, DimensionTransition.DO_NOTHING));
        }
        for (ItemStack s : r.things) if (!who.getInventory().add(s) && !s.isEmpty()) {
            ItemEntity e = who.drop(s, false);
            if (e != null) { e.setNoPickUpDelay(); e.setTarget(who.getUUID()); e.setExtendedLifetime(); }
        }
        for (CompoundTag tag : r.pets) {
            Entity pet = EntityType.loadEntityRecursive(tag, who.serverLevel(), e -> {
                e.moveTo(who.getX(), who.getY(), who.getZ(), e.getYRot(), e.getXRot());
                return e;
            });
            if (pet != null) who.serverLevel().tryAddFreshEntityWithPassengers(pet);
        }
        // last of all, so that what was brought after her is turned too
        if (r.ink) BloodInk.drop(who);
        returning.remove(who.getUUID());
        setDirty();
    }

    /** Where she went in; if that has been built over since, the nearest free place, and if there is none, where she would wake. */
    private static DimensionTransition way(ServerPlayer who, Return r) {
        ServerLevel level = r.dim == null ? null : who.server.getLevel(r.dim);
        if (level != null && r.at != null) {
            BlockPos at = BlockPos.containing(r.at);
            for (int reach = 0; reach <= 4; reach++) for (int y = 0; y <= reach; y++) for (int up = y == 0 ? 1 : -1; up <= 1; up += 2)
                for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
                    if (reach > 0 && Math.max(Math.abs(x), Math.abs(z)) < reach && y < reach) continue;
                    Vec3 v = reach == 0 ? r.at : Vec3.atBottomCenterOf(at.offset(x, y * up, z));
                    if (stands(level, who, v)) return new DimensionTransition(level, v, Vec3.ZERO, r.yaw, 0, DimensionTransition.DO_NOTHING);
                }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            if (stands(level, who, Vec3.atBottomCenterOf(top))) return new DimensionTransition(level, Vec3.atBottomCenterOf(top), Vec3.ZERO, r.yaw, 0, DimensionTransition.DO_NOTHING);
        }
        DimensionTransition wakes = who.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
        return wakes.newLevel().dimension() != LabyrinthDragonEntity.LABYRINTH ? wakes : new DimensionTransition(who.server.overworld(), who, DimensionTransition.DO_NOTHING);
    }

    static boolean stands(ServerLevel level, ServerPlayer who, Vec3 at) {
        BlockPos below = BlockPos.containing(at.x, at.y - 0.1, at.z);
        return com.fimkov.witchsatelier.windowway.ExitCheck.free(level, who, at) && !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
    }

    // ------------------------------------------------------------------------------------------------ while they are in it

    private void tick(MinecraftServer server, ServerLevel lab) {
        time = server.overworld().getGameTime();
        for (UUID id : List.copyOf(returning.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            // a moment after she joined, so that her client is in the world it is taken out of
            if (p != null && p.isAlive() && p.tickCount > 5) bringHome(p, returning.get(id));
        }
        if (!lives.isEmpty() && !allowed()) for (Life l : lives.values()) if (!l.ending() || l.show != null) end(l, Cause.TURNED_OFF);
        // whichever way somebody leaves, the ground she stood on is let go ten seconds later, without a gap
        if (server.getTickCount() % 20 == 0) for (ServerPlayer p : lab.players()) if (!p.isSpectator()) lab.getChunkSource().addRegionTicket(LINGER, p.chunkPosition(), 3, p.chunkPosition());
        for (Life l : List.copyOf(lives.values())) {
            if (l.ending()) finish(server, lab, l);
            else if (server.getTickCount() % 10 == 0) live(server, lab, l);
        }
        if (server.getTickCount() % 20 == 0) lost(lab);
    }

    private void live(MinecraftServer server, ServerLevel lab, Life l) {
        boolean anybody = false, online = false;
        for (ServerPlayer p : lab.players()) if (!p.isSpectator() && !l.people.containsKey(p.getUUID()) && !returning.containsKey(p.getUUID()) && Cell.at(p.getX(), p.getZ()).equals(l.cell)) {
            // came in by some way of her own
            l.people.put(p.getUUID(), new Traveller());
            setDirty();
        }
        for (UUID id : List.copyOf(l.people.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            Traveller t = l.people.get(id);
            if (p == null) {
                anybody = true;
                continue;
            }
            online = true;
            if (!p.isAlive() && p.serverLevel() == lab && plan(lab, l) instanceof LabyrinthPlan plan) {
                if (t.next == null || loaded(lab, t.next, 0) && !free(lab, t.next)) t.next = again(lab, l, plan, p.position());
                hold(lab, t.next, 2);
            }
            if (p.isAlive() && (p.serverLevel() != lab || !Cell.at(p.getX(), p.getZ()).equals(l.cell))) {
                // she found a way out of her own
                thin(t);
                l.people.remove(id);
                left.put(id, now());
                setDirty();
                continue;
            }
            // whoever died for good may look on, but holds no labyrinth open
            if (!(server.isHardcore() && p.isSpectator())) anybody = true;
            if (p.isAlive() && t.deaths >= ServerConfig.get(ServerConfig.LABYRINTH_MERCY)) mercy(lab, l, p, t);
        }
        if (!anybody) {
            end(l, Cause.NOBODY_LEFT);
            return;
        }
        if (!online) {
            // all of them are away from the game: it stays as it is, and its plan is read again when one comes back
            Labyrinths.forget(l);
            return;
        }
        spell(lab, l);
        dragon(lab, l);
        rouse(lab, l);
        if (server.getTickCount() % 40 == 0) seen(lab, l);
    }

    /** Keeps in mind where the tame ones in the city are, so that they can be fetched when it ends, wherever their people are then. */
    private void seen(ServerLevel lab, Life l) {
        Map<UUID, Long> now = new HashMap<>();
        for (Mob pet : tame(lab, l)) now.put(pet.getUUID(), pet.chunkPosition().toLong());
        // one not seen where it should be has died, or gone with somebody
        l.pets.forEach((id, at) -> { if (!lab.areEntitiesLoaded(at)) now.putIfAbsent(id, at); });
        if (now.equals(l.pets)) return;
        l.pets.clear();
        l.pets.putAll(now);
        setDirty();
    }

    private static List<Mob> tame(ServerLevel lab, Life l) {
        return lab.getEntitiesOfClass(Mob.class, l.box(), m -> m.isAlive() && m instanceof OwnableEntity o && o.getOwnerUUID() != null);
    }

    /** His spell is on its pillar before anybody can get near it, and from then on it is watched. It is ink like any other, and holds only while it is whole. */
    private void spell(ServerLevel lab, Life l) {
        if (l.ink.isEmpty()) {
            LabyrinthPlan plan = plan(lab, l);
            if (plan == null) return;
            LabyrinthPlan.Face f = plan.face;
            BlockPos mid = l.cell.corner().offset(f.x(), f.y(), f.z());
            hold(lab, mid, 2);
            if (!loaded(lab, mid, 1)) return;
            l.ink = paint(lab, l.cell, f);
            setDirty();
            return;
        }
        // cut, washed or broken anywhere, a line is no longer the one he drew
        GlyphLevelData data = GlyphLevelData.get(lab);
        for (long id : l.ink) if (data.get(id) == null) {
            end(l, Cause.SPELL_GONE);
            return;
        }
    }

    /** The spell in ink on the side of its pillar; its lines' ids. */
    public static List<Long> paint(ServerLevel lab, Cell cell, LabyrinthPlan.Face f) {
        int[] m = LabyrinthSeal.middle(f);
        Vec3 middle = Vec3.atLowerCornerOf(cell.corner().offset(m[0], m[1], m[2]));
        List<Long> ink = new ArrayList<>();
        for (LabyrinthSeal.Piece piece : LabyrinthSeal.pieces(f.side())) {
            int[] at = piece.block(0, f);
            SurfacePlane plane = SurfacePlane.of(cell.corner().offset(at[0], at[1], at[2]), WAYS[piece.way()]);
            double[] p = piece.p(), uv = new double[p.length / 3 * 2];
            for (int i = 0; i < p.length / 3; i++) {
                var on = plane.toUV(middle.add(p[3 * i], p[3 * i + 1], p[3 * i + 2]));
                uv[2 * i] = on.x();
                uv[2 * i + 1] = on.y();
            }
            for (InkStroke s : GlyphService.inkWithoutReading(lab, plane, List.of(uv), InkType.CONJURING, InkStroke.NOBODY, SPELL_WIDTH)) ink.add(s.id());
        }
        return List.copyOf(ink);
    }

    private static final Direction[] WAYS = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
    private static final int SPELL_WIDTH = (int) Math.round(LabyrinthSeal.LINE / GlyphService.INK_WIDTH * com.fimkov.witchsatelier.glyph.StrokeWidth.FULL);

    private void dragon(ServerLevel lab, Life l) {
        if (l.dragon != null) return;
        LabyrinthPlan plan = plan(lab, l);
        if (plan == null) return;
        BlockPos bed = l.cell.pos(plan.bed);
        hold(lab, bed, 2);
        if (!loaded(lab, bed, 1) || !lab.areEntitiesLoaded(ChunkPos.asLong(bed))) return;
        LabyrinthDragonEntity d = ModEntities.LABYRINTH_DRAGON.get().create(lab);
        float yaw = lab.random.nextInt(4) * 90 + 35;
        d.moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, yaw, 0);
        d.setYBodyRot(yaw);
        d.setYHeadRot(yaw);
        d.setPersistenceRequired();
        d.getPersistentData().putBoolean(BOUND, true);
        Labyrinths.settle(d, plan, l.cell);
        d.act(LabyrinthDragonEntity.Act.SLEEP);
        l.dragon = d.getUUID();
        l.beast = bed;
        lab.addFreshEntity(d);
        setDirty();
    }

    /** The dragon minds whoever takes to the air in its city, and comes: that it can only do where the world goes on, however far from everybody it is. */
    private void rouse(ServerLevel lab, Life l) {
        if (l.dragon == null) return;
        boolean out = false;
        if (lab.getEntity(l.dragon) instanceof LabyrinthDragonEntity d) {
            if (!d.blockPosition().equals(l.beast)) {
                l.beast = d.blockPosition();
                setDirty();
            }
            out = d.mood() == LabyrinthDragonEntity.Mood.HUNTING;
            LabyrinthPlan plan = d.told() ? null : plan(lab, l);
            if (plan != null) Labyrinths.spare(d, plan, l.cell);
        }
        if (l.beast == null) return;
        for (UUID id : l.people.keySet()) if (!out && lab.getPlayerByUUID(id) instanceof ServerPlayer p) out = LabyrinthDragonEntity.offGround(p);
        if (out) hold(lab, l.beast, 6);
    }

    static LabyrinthPlan plan(ServerLevel lab, Life l) {
        var later = Labyrinths.planFor(l, lab, l.cell);
        return later == null || !later.isDone() || later.isCompletedExceptionally() ? null : later.join();
    }

    /** She has fallen too often: mist gathers in a quiet place near where she came to again, and lies there for as long as she is in the labyrinth. */
    private void mercy(ServerLevel lab, Life l, ServerPlayer p, Traveller t) {
        if (!loaded(lab, p.blockPosition(), 1)) return;
        if (t.door == null) {
            LabyrinthPlan plan = plan(lab, l);
            BlockPos at = plan == null ? null : calm(lab, l, plan, p.blockPosition());
            // she must never be left without one: after a while it gathers where she stands
            if (at == null && p.onGround() && ++t.searched > 10) at = p.blockPosition();
            if (at == null) return;
            t.door = at;
            setDirty();
        }
        if (t.bank == null) t.bank = Mists.bank(lab, Vec3.atBottomCenterOf(t.door), -1);
    }

    /** Some steps from her, on her own level and with room about it: not on top of her, and not so that she has to look for it. */
    private static BlockPos calm(ServerLevel lab, Life l, LabyrinthPlan plan, BlockPos from) {
        BlockPos best = null, corner = l.cell.corner();
        double most = -1e9;
        for (BlockPos at : BlockPos.betweenClosed(from.offset(-13, -2, -13), from.offset(13, 2, 13))) {
            double d = Math.sqrt(at.distSqr(from));
            BlockPos r = at.subtract(corner);
            if (d < 6 || d > 13 || r.getX() < 2 || r.getZ() < 2 || r.getX() >= LabyrinthPlan.SIZE - 2 || r.getZ() >= LabyrinthPlan.SIZE - 2 || !plan.walked(new Spot(r.getX(), r.getY(), r.getZ()))) continue;
            int room = 0;
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (plan.walked(new Spot(r.getX() + x, r.getY(), r.getZ() + z))) room++;
            double how = room - Math.abs(d - 9);
            if (how > most && free(lab, at)) {
                most = how;
                best = at.immutable();
            }
        }
        return best;
    }

    private static void thin(Traveller t) {
        if (t.bank != null) t.bank.gone();
        t.bank = null;
    }

    /** Those in the rock with no labyrinth that knows them, and how long: after a minute the mist gathers about them too. */
    private static final Map<Player, Integer> LOST = new WeakHashMap<>();

    private void lost(ServerLevel lab) {
        for (ServerPlayer p : lab.players()) {
            if (!p.isAlive() || p.isCreative() || p.isSpectator() || lives.containsKey(Cell.at(p.getX(), p.getZ())) || returning.containsKey(p.getUUID())) {
                LOST.remove(p);
                continue;
            }
            int n = LOST.merge(p, 1, Integer::sum);
            if (n < 60 || n % 60 != 0 || !p.onGround() || !loaded(lab, p.blockPosition(), 1)) continue;
            Mists.bank(lab, p.position(), 1100);
        }
    }

    // ------------------------------------------------------------------------------------------------ death

    /**
     * Where a dead player comes to again: in the city she died in, or where she came from if it has ended meanwhile. Null for
     * everybody else. Her own bed is neither asked nor changed.
     */
    public static DimensionTransition wakes(ServerPlayer dead) {
        LabyrinthLives all = of(dead.server);
        Return r = all.returning.get(dead.getUUID());
        if (r != null && r.move) {
            r.move = false;
            all.setDirty();
            return way(dead, r);
        }
        if (dead.serverLevel().dimension() != LabyrinthDragonEntity.LABYRINTH) return null;
        Life l = all.lives.get(Cell.at(dead.getX(), dead.getZ()));
        Traveller t = l == null ? null : l.people.get(dead.getUUID());
        if (t == null) return null;
        t.deaths++;
        all.setDirty();
        ServerLevel lab = dead.serverLevel();
        // the plan is at hand but for the first moments after a start; it is not waited for
        LabyrinthPlan plan = plan(lab, l);
        Vec3 at = t.next != null ? Vec3.atBottomCenterOf(t.next) : plan != null ? Vec3.atBottomCenterOf(again(lab, l, plan, dead.position())) : t.inside != null ? t.inside : dead.position();
        t.next = null;
        t.inside = at;
        return new DimensionTransition(lab, at, Vec3.ZERO, lab.random.nextFloat() * 360, 0, DimensionTransition.DO_NOTHING);
    }

    /** Well away from the dragon, and of such places one not too far from where she fell. */
    private static BlockPos again(ServerLevel lab, Life l, LabyrinthPlan plan, Vec3 fell) {
        Entity dragon = l.dragon == null ? null : lab.getEntity(l.dragon);
        Vec3 beast = dragon != null ? dragon.position() : Vec3.atBottomCenterOf(l.cell.pos(plan.bed));
        List<BlockPos> all = new ArrayList<>(plan.respawns.stream().map(l.cell::pos).toList());
        List<BlockPos> safe = new ArrayList<>(all);
        safe.removeIf(p -> flat(p, beast) < 60);
        if (safe.isEmpty()) {
            all.sort(Comparator.comparingDouble(p -> -flat(p, beast)));
            safe = List.of(all.get(0));
        }
        List<BlockPos> near = new ArrayList<>(safe);
        near.sort(Comparator.comparingDouble(p -> Math.abs(flat(p, fell) - 45) + (flat(p, fell) < 20 ? 60 : 0)));
        List<BlockPos> some = new ArrayList<>(near.subList(0, Math.min(3, near.size())));
        java.util.Collections.shuffle(some, new java.util.Random(lab.random.nextLong()));
        some.addAll(near);
        // somebody may have walled it up; what is not loaded is not asked, that would have it generated on the spot
        for (BlockPos p : some) if (!loaded(lab, p, 0) || free(lab, p)) return p;
        return some.get(0);
    }

    private static boolean free(ServerLevel lab, BlockPos p) {
        return lab.getBlockState(p).getCollisionShape(lab, p).isEmpty() && lab.getBlockState(p.above()).getCollisionShape(lab, p.above()).isEmpty();
    }

    private static double flat(BlockPos p, Vec3 to) {
        return Math.hypot(p.getX() + 0.5 - to.x, p.getZ() + 0.5 - to.z);
    }

    /** What the fallen drop lies there until it is fetched, or until the labyrinth ends and it is brought to them. */
    private static void onDrops(LivingDropsEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.serverLevel().dimension() != LabyrinthDragonEntity.LABYRINTH || e.isCanceled()) return;
        LabyrinthLives all = of(p.server);
        Life l = all.lives.get(Cell.at(p.getX(), p.getZ()));
        if (l == null || e.getDrops().isEmpty()) return;
        for (ItemEntity i : e.getDrops()) {
            i.setUnlimitedLifetime();
            i.getPersistentData().putUUID(FELL, p.getUUID());
        }
        l.fell.add(p.chunkPosition().toLong());
        all.setDirty();
    }

    // ------------------------------------------------------------------------------------------------ the end

    /**
     * The one place where a labyrinth ends, whatever ended it. From here on its {@link Life} is {@code ending()}: nothing more
     * happens in it, and {@link #finish} is asked every tick. If it was the spell that went, and somebody is there to see it, the city
     * comes down first ({@link LabyrinthEnd}); in all other cases, and after a stop of the server in the middle, everybody is
     * simply brought home. Ended once more by a command or the option, what is being played is broken off.
     */
    public void end(Life l, Cause why) {
        if (l.ending()) {
            if (l.show == null || why != Cause.COMMAND && why != Cause.TURNED_OFF) return;
            l.show.over();
            l.show = null;
            l.cause = why;
            l.endingSince = time;
            rises(l, why);
            return;
        }
        l.cause = why;
        l.endingSince = time;
        l.last.addAll(l.people.keySet());
        WitchsAtelier.LOGGER.info("Labyrinth {} {} ends: {}", l.cell.x(), l.cell.z(), why);
        if (why == Cause.SPELL_GONE) l.show = LabyrinthEnd.begin(this, l);
        if (l.show == null) rises(l, why);
        setDirty();
    }

    /** The mist comes up about whoever is in there, and takes them home. */
    private static void rises(Life l, Cause why) {
        ServerLevel lab = why == Cause.NOBODY_LEFT ? null : ServerLifecycleHooks.getCurrentServer() == null ? null : labyrinth(ServerLifecycleHooks.getCurrentServer());
        if (lab != null) for (ServerPlayer p : lab.players()) if (p.isAlive() && l.people.containsKey(p.getUUID())) Mists.tell(p, 1);
    }

    /** Somebody goes home before the others do, or could not stay for the end of it. */
    void home(Life l, UUID who, ServerPlayer p, LabyrinthEnd.Arrival arrival) {
        Traveller t = l.people.remove(who);
        if (t == null) return;
        thin(t);
        Return r = home(who, t);
        // before he has come to her another takes her place, if there is one
        if (l.show == null || l.show.hers(who)) r.ink |= owed(l, who);
        r.arrival = arrival;
        if (p != null && p.isAlive()) bringHome(p, r);
    }

    /** She found a way out of her own in the middle of it. */
    void gone(Life l, UUID who) {
        if (l.people.remove(who) instanceof Traveller t) thin(t);
        left.put(who, now());
        setDirty();
    }

    /** Whether his blood is still to fall into her ink; asked once, it is settled. */
    boolean owed(Life l, UUID who) {
        if (l.dropped || !who.equals(l.chosen)) return false;
        l.dropped = true;
        setDirty();
        return true;
    }

    /** Ticks for the mist to come up before the eyes of those who are brought home. */
    private static final int RISES = 50;

    private void finish(MinecraftServer server, ServerLevel lab, Life l) {
        // after a stop of the server
        if (l.endingSince == Long.MIN_VALUE) l.endingSince = time;
        boolean there = fetched(lab, l);
        if (l.show != null && !l.show.tick(server, lab)) return;
        // twenty seconds, and by the clock on the wall too: where ticks fly by a slow disk would cost somebody her things
        if (l.since == 0) l.since = System.nanoTime();
        boolean enough = time - l.endingSince > (l.show != null ? LabyrinthEnd.HOME + 400 : 400) && System.nanoTime() - l.since > 20_000_000_000L;
        boolean seen = l.show == null && lab.players().stream().anyMatch(p -> l.people.containsKey(p.getUUID()));
        if (!(there && time - l.endingSince >= (seen ? RISES : 2)) && !enough) return;
        if (l.show != null) l.show.over();
        bringAllHome(server, lab, l);
    }

    private boolean fetched(ServerLevel lab, Life l) {
        // the places where people fell and where the tame ones are get loaded, so that they come home too; not longer than some seconds
        Set<Long> fetch = new HashSet<>(l.fell);
        fetch.addAll(l.pets.values());
        for (Traveller t : l.people.values()) if (t.inside != null) fetch.add(ChunkPos.asLong(BlockPos.containing(t.inside)));
        boolean there = true;
        for (long c : fetch) {
            BlockPos at = new ChunkPos(c).getMiddleBlockPosition(60);
            if ((time - l.endingSince) % 20 == 0) hold(lab, at, 1);
            there &= loaded(lab, at, 1);
            // what she dropped may have rolled over into the next chunk
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) there &= lab.areEntitiesLoaded(ChunkPos.asLong(ChunkPos.getX(c) + x, ChunkPos.getZ(c) + z));
        }
        return there;
    }

    /**
     * Everybody, and with them what is theirs: what the fallen dropped, what somebody threw down, and whatever else lies about but for
     * plain blocks, which are the city's rubble. And every tame one, wherever it sits, to its owner, now or when they come back.
     */
    private void bringAllHome(MinecraftServer server, ServerLevel lab, Life l) {
        for (var e : l.people.entrySet()) {
            thin(e.getValue());
            Return r = home(e.getKey(), e.getValue());
            r.ink |= owed(l, e.getKey());
            if (l.show != null) r.arrival = l.show.arrival(e.getKey());
        }
        for (ItemEntity i : List.copyOf(lab.getEntitiesOfClass(ItemEntity.class, l.box(), Entity::isAlive))) {
            CompoundTag tag = new CompoundTag();
            i.addAdditionalSaveData(tag);
            UUID whose = i.getPersistentData().hasUUID(FELL) ? i.getPersistentData().getUUID(FELL) : tag.hasUUID("Thrower") && (l.last.contains(tag.getUUID("Thrower")) || l.people.containsKey(tag.getUUID("Thrower"))) ? tag.getUUID("Thrower") : null;
            if (whose == null) {
                if (!tag.hasUUID("Thrower") && i.getItem().getItem() instanceof BlockItem && i.getItem().isComponentsPatchEmpty()) continue;
                Player near = lab.getNearestPlayer(i, -1);
                whose = near != null && l.people.containsKey(near.getUUID()) ? near.getUUID() : !l.people.isEmpty() ? l.people.keySet().iterator().next() : l.last.isEmpty() ? null : l.last.iterator().next();
            }
            if (whose == null) continue;
            // what is hers and lay about in there has met his blood as well
            returning.computeIfAbsent(whose, k -> new Return()).add(l.dropped && whose.equals(l.chosen) ? BloodInk.turned(i.getItem()) : i.getItem());
            i.discard();
        }
        for (Mob pet : tame(lab, l)) {
            UUID whose = ((OwnableEntity) pet).getOwnerUUID();
            Return r = returning.computeIfAbsent(whose, k -> new Return());
            pet.stopRiding();
            pet.ejectPassengers();
            if (pet.isLeashed()) {
                pet.dropLeash(true, false);
                r.add(new ItemStack(Items.LEAD));
            }
            CompoundTag tag = new CompoundTag();
            if (!pet.saveAsPassenger(tag)) continue;
            r.pets.add(tag);
            pet.discard();
        }
        for (UUID id : l.people.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && p.isAlive()) bringHome(p, returning.get(id));
        }
        if (l.dragon != null && lab.getEntity(l.dragon) instanceof Entity d) d.discard();
        // the rest of the spell, cut into new lines by whoever undid it, and whatever else was drawn in there
        GlyphService.eraseStrokes(lab, GlyphService.inkWhere(lab, l.box()::contains));
        Labyrinths.forget(l);
        lives.remove(l.cell);
        setDirty();
    }

    // ------------------------------------------------------------------------------------------------ asked by others

    public Life lifeOf(UUID who) {
        for (Life l : lives.values()) if (l.people.containsKey(who)) return l;
        return null;
    }

    public Life at(Cell cell) {
        return lives.get(cell);
    }

    public Collection<Life> all() {
        return List.copyOf(lives.values());
    }

    /** Whether she is still to be brought home, or to be handed something. */
    public boolean awaited(UUID who) {
        return returning.containsKey(who);
    }

    /** Whether she has been in a labyrinth in the last so many ticks, or is in one. */
    public boolean lately(UUID who, long ticks) {
        Long at = left.get(who);
        return lifeOf(who) != null || at != null && time - at < ticks;
    }

    public boolean ranOn(UUID who, long night) {
        Long at = ran.get(who);
        return at != null && at == night;
    }

    public void ran(UUID who, long night) {
        ran.put(who, night);
        setDirty();
    }

    public long next(UUID who) {
        return next.getOrDefault(who, 0L);
    }

    public void next(UUID who, long time) {
        next.put(who, time);
    }

    /** Where the spell of the labyrinth that place is in hangs, or null: for those who smell it. */
    public static Vec3 spellAt(ServerLevel level, Vec3 at) {
        if (level.dimension() != LabyrinthDragonEntity.LABYRINTH) return null;
        Life l = of(level.getServer()).lives.get(Cell.at(at.x, at.z));
        LabyrinthPlan plan = l == null || l.ink.isEmpty() || l.ending() ? null : plan(level, l);
        return plan == null ? null : Vec3.atCenterOf(l.cell.corner().offset(plan.face.x(), plan.face.y(), plan.face.z()));
    }

    // ------------------------------------------------------------------------------------------------ kept with the world

    private static void put(CompoundTag tag, ResourceKey<Level> dim, Vec3 at, float yaw) {
        if (dim == null || at == null) return;
        tag.putString("Dim", dim.location().toString());
        tag.putDouble("X", at.x);
        tag.putDouble("Y", at.y);
        tag.putDouble("Z", at.z);
        tag.putFloat("Yaw", yaw);
    }

    private static ResourceKey<Level> dim(CompoundTag tag) {
        ResourceLocation at = tag.contains("Dim") ? ResourceLocation.tryParse(tag.getString("Dim")) : null;
        return at == null ? null : ResourceKey.create(Registries.DIMENSION, at);
    }

    private static Vec3 pos(CompoundTag tag) {
        return tag.contains("X") ? new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")) : null;
    }

    private static ListTag times(Map<UUID, Long> of) {
        ListTag out = new ListTag();
        of.forEach((id, at) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("Who", id);
            one.putLong("At", at);
            out.add(one);
        });
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Used", used);
        tag.put("Left", times(left));
        tag.put("Ran", times(ran));
        ListTag all = new ListTag();
        for (Life l : lives.values()) {
            CompoundTag one = new CompoundTag();
            one.putInt("CellX", l.cell.x());
            one.putInt("CellZ", l.cell.z());
            one.putLongArray("Ink", l.ink);
            if (l.dragon != null) one.putUUID("Dragon", l.dragon);
            if (l.ending()) one.putString("Ending", l.cause.name());
            if (l.chosen != null) one.putUUID("Chosen", l.chosen);
            ListTag last = new ListTag();
            for (UUID id : l.last) last.add(net.minecraft.nbt.NbtUtils.createUUID(id));
            if (!last.isEmpty()) one.put("Last", last);
            one.putBoolean("Dropped", l.dropped);
            if (l.beast != null) one.putLong("Beast", l.beast.asLong());
            ListTag people = new ListTag();
            l.people.forEach((id, t) -> {
                CompoundTag p = new CompoundTag();
                p.putUUID("Who", id);
                put(p, t.dim, t.at, t.yaw);
                p.putInt("Deaths", t.deaths);
                if (t.inside != null) {
                    CompoundTag in = new CompoundTag();
                    put(in, LabyrinthDragonEntity.LABYRINTH, t.inside, 0);
                    p.put("Inside", in);
                }
                if (t.door != null) {
                    p.putLong("Door", t.door.asLong());
                }
                people.add(p);
            });
            one.put("People", people);
            one.putLongArray("Fell", List.copyOf(l.fell));
            one.put("Pets", times(l.pets));
            all.add(one);
        }
        tag.put("Lives", all);
        ListTag back = new ListTag();
        returning.forEach((id, r) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("Who", id);
            put(one, r.dim, r.at, r.yaw);
            one.putBoolean("Move", r.move);
            one.putBoolean("Ink", r.ink);
            ListTag things = new ListTag();
            for (ItemStack s : r.things) if (!s.isEmpty()) things.add(s.save(registries));
            one.put("Things", things);
            ListTag pets = new ListTag();
            pets.addAll(r.pets);
            one.put("Pets", pets);
            back.add(one);
        });
        tag.put("Returning", back);
        return tag;
    }

    public static LabyrinthLives load(CompoundTag tag, HolderLookup.Provider registries) {
        LabyrinthLives out = new LabyrinthLives();
        out.used = tag.getInt("Used");
        for (Tag t : tag.getList("Left", Tag.TAG_COMPOUND)) out.left.put(((CompoundTag) t).getUUID("Who"), ((CompoundTag) t).getLong("At"));
        for (Tag t : tag.getList("Ran", Tag.TAG_COMPOUND)) out.ran.put(((CompoundTag) t).getUUID("Who"), ((CompoundTag) t).getLong("At"));
        for (Tag t : tag.getList("Lives", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Life l = new Life(new Cell(one.getInt("CellX"), one.getInt("CellZ")));
            l.ink = java.util.Arrays.stream(one.getLongArray("Ink")).boxed().toList();
            if (one.hasUUID("Dragon")) l.dragon = one.getUUID("Dragon");
            if (one.contains("Ending")) {
                // it had begun to end: that is not played over again, they only come home
                l.cause = Cause.SPELL_GONE;
                for (Cause c : Cause.values()) if (c.name().equals(one.getString("Ending"))) l.cause = c;
                l.endingSince = Long.MIN_VALUE;
            }
            if (one.hasUUID("Chosen")) l.chosen = one.getUUID("Chosen");
            for (Tag id : one.getList("Last", Tag.TAG_INT_ARRAY)) l.last.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
            l.dropped = one.getBoolean("Dropped");
            if (one.contains("Beast")) l.beast = BlockPos.of(one.getLong("Beast"));
            for (long f : one.getLongArray("Fell")) l.fell.add(f);
            for (Tag q : one.getList("Pets", Tag.TAG_COMPOUND)) l.pets.put(((CompoundTag) q).getUUID("Who"), ((CompoundTag) q).getLong("At"));
            for (Tag q : one.getList("People", Tag.TAG_COMPOUND)) {
                CompoundTag p = (CompoundTag) q;
                Traveller w = new Traveller();
                w.dim = dim(p);
                w.at = pos(p);
                w.yaw = p.getFloat("Yaw");
                w.deaths = p.getInt("Deaths");
                if (p.contains("Inside")) w.inside = pos(p.getCompound("Inside"));
                if (p.contains("Door")) w.door = BlockPos.of(p.getLong("Door"));
                l.people.put(p.getUUID("Who"), w);
            }
            out.lives.put(l.cell, l);
        }
        for (Tag t : tag.getList("Returning", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Return r = new Return();
            r.dim = dim(one);
            r.at = pos(one);
            r.yaw = one.getFloat("Yaw");
            r.move = one.getBoolean("Move");
            r.ink = one.getBoolean("Ink");
            for (Tag s : one.getList("Things", Tag.TAG_COMPOUND)) ItemStack.parse(registries, s).ifPresent(r.things::add);
            for (Tag q : one.getList("Pets", Tag.TAG_COMPOUND)) r.pets.add((CompoundTag) q);
            out.returning.put(one.getUUID("Who"), r);
        }
        return out;
    }
}
