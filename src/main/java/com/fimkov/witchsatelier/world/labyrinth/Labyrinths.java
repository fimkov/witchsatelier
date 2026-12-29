package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Payloads;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The labyrinths: one dimension of rock with a city in the middle of each of its {@link Cell}s, no two alike. This is where the
 * rest of the mod asks which city somebody is in and for its {@link LabyrinthPlan}.
 */
public final class Labyrinths {
    private Labyrinths() {}

    /** The breadth of a cell; the city lies in the middle of it, with some seven hundred blocks of rock to the next. */
    public static final int CELL = 1024;
    private static final int CORNER = (CELL - LabyrinthPlan.SIZE) / 2;

    /** One labyrinth. */
    public record Cell(int x, int z) {
        public static Cell at(double x, double z) {
            return new Cell(Mth.floor(x / CELL), Mth.floor(z / CELL));
        }

        public static Cell at(BlockPos pos) {
            return new Cell(Math.floorDiv(pos.getX(), CELL), Math.floorDiv(pos.getZ(), CELL));
        }

        /** Where its city's plan begins in the world. */
        public BlockPos corner() {
            return new BlockPos(x * CELL + CORNER, 0, z * CELL + CORNER);
        }

        public BlockPos pos(LabyrinthPlan.Spot at) {
            return corner().offset(at.x(), at.y(), at.z());
        }

        /** Its city's seed in a world of that seed. */
        public long seed(long world) {
            long h = world ^ x * 0x9E3779B97F4A7C15L ^ Long.rotateLeft(z * 0xC2B2AE3D27D4EB4FL, 31);
            h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
            h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
            return h ^ h >>> 31;
        }
    }

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, WitchsAtelier.MODID);
    static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<LabyrinthGenerator>> GENERATOR = GENERATORS.register("labyrinth", () -> LabyrinthGenerator.CODEC);

    public static void register(IEventBus modBus, IEventBus bus) {
        GENERATORS.register(modBus);
        bus.addListener(Labyrinths::onPlayerTick);
        bus.addListener(LabyrinthCommand::register);
        LabyrinthLives.register(bus);
        LabyrinthEnd.register(bus);
        Faint.register(bus);
        bus.addListener((LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel l && l.dimension() == LabyrinthDragonEntity.LABYRINTH && l.getChunkSource().getGenerator() instanceof LabyrinthGenerator g)
                g.keepIn(l.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve("witchsatelier_labyrinths"));
        });
    }

    /** The plan of that city, drawn up on another thread if it is not at hand. Null in a world whose labyrinth another mod generates. */
    public static CompletableFuture<LabyrinthPlan> planLater(ServerLevel labyrinth, Cell cell) {
        return labyrinth.getChunkSource().getGenerator() instanceof LabyrinthGenerator g ? g.plan(cell) : null;
    }

    /** The same, waiting for it: about a second when it has to be drawn up. */
    public static LabyrinthPlan plan(ServerLevel labyrinth, Cell cell) {
        var later = planLater(labyrinth, cell);
        return later == null ? null : later.join();
    }

    /** The labyrinth somebody is in, its plan, and whether they were told of its light. */
    private static final class Stay {
        final Cell cell;
        final CompletableFuture<LabyrinthPlan> plan;
        boolean told;

        Stay(Cell cell, CompletableFuture<LabyrinthPlan> plan) {
            this.cell = cell;
            this.plan = plan;
        }
    }

    private static final Map<Object, Stay> STAYS = new WeakHashMap<>();

    /** The plan of the labyrinth {@code who} is in. It is held for them while they stay, so that it is only drawn up once however many labyrinths are lived in. */
    public static CompletableFuture<LabyrinthPlan> planFor(Object who, ServerLevel labyrinth, Cell cell) {
        Stay s = stay(who, labyrinth, cell);
        return s == null ? null : s.plan;
    }

    /** Set by the first chunk that is put away under the eyes of {@code ChunkMapMixin}: the fix is in force. */
    public static volatile boolean guarded;

    static void forget(Object who) {
        STAYS.remove(who);
    }

    private static Stay stay(Object who, ServerLevel labyrinth, Cell cell) {
        Stay s = STAYS.get(who);
        if (s != null && s.cell.equals(cell) && !s.plan.isCompletedExceptionally()) return s;
        var plan = planLater(labyrinth, cell);
        if (plan == null) return null;
        STAYS.put(who, s = new Stay(cell, plan));
        return s;
    }

    /**
     * Whether the labyrinth lets no Windowway through between two places: neither in nor out, nor from one labyrinth into
     * another. Within one they open as anywhere. A place given as null is not known closer than its world.
     */
    public static boolean sealed(ServerLevel a, Vec3 at, ServerLevel b, Vec3 there) {
        boolean lab = a.dimension() == LabyrinthDragonEntity.LABYRINTH;
        if (lab != (b.dimension() == LabyrinthDragonEntity.LABYRINTH)) return true;
        return lab && at != null && there != null && !Cell.at(at.x, at.z).equals(Cell.at(there.x, there.z));
    }

    /** Gives a dragon that city to guard: its bed in the great court, all of the city for its ground, and rounds along every wide street. */
    public static void settle(LabyrinthDragonEntity dragon, LabyrinthPlan plan, Cell cell) {
        dragon.guard(cell.pos(plan.bed), LabyrinthPlan.SIZE, plan.rounds.stream().map(cell::pos).toList());
        spare(dragon, plan, cell);
    }

    /** Where people come into the city, wake, leave it and find food it breaks nothing, nor does it bring down the spell's pillar of itself. */
    public static void spare(LabyrinthDragonEntity dragon, LabyrinthPlan plan, Cell cell) {
        List<AABB> out = new ArrayList<>();
        for (var s : plan.arrivals) out.add(new AABB(cell.pos(s)).inflate(4, 5, 4));
        for (var s : plan.respawns) out.add(new AABB(cell.pos(s)).inflate(4, 5, 4));
        for (var g : plan.gates) out.add(new AABB(cell.corner().offset(g.x(), g.y(), g.z())).inflate(6, 8, 6));
        for (var f : plan.food) out.add(new AABB(cell.pos(f.at())).inflate(2, 3, 2));
        BlockPos c = cell.corner();
        int[] m = LabyrinthSeal.middle(plan.face);
        double r = LabyrinthSeal.PILLAR + LabyrinthSeal.STAIR + 1;
        dragon.spare(out, new AABB(c.getX() + m[0] + 0.5 - r, -512, c.getZ() + m[2] + 0.5 - r, c.getX() + m[0] + 0.5 + r, 1024, c.getZ() + m[2] + 0.5 + r));
    }

    // ------------------------------------------------------------------------------------------------ the light, for the clients

    /** Set by the client so that common code touches no client class. */
    public static Consumer<Payloads.LabyrinthLight> clientSink;

    public static void toClient(Payloads.LabyrinthLight p) {
        if (clientSink != null) clientSink.accept(p);
    }

    /** Whoever comes into a labyrinth is told where the light falls in it. */
    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        if (p.level().dimension() != LabyrinthDragonEntity.LABYRINTH) {
            STAYS.remove(p);
            return;
        }
        Cell cell = Cell.at(p.getX(), p.getZ());
        Stay s = stay(p, p.serverLevel(), cell);
        if (s == null || s.told || !s.plan.isDone() || s.plan.isCompletedExceptionally()) return;
        s.told = true;
        BlockPos c = cell.corner();
        PacketDistributor.sendToPlayer(p, new Payloads.LabyrinthLight(s.plan.join().shafts.stream().map(f -> new float[]{
                c.getX() + f.x(), f.y(), c.getZ() + f.z(), c.getX() + f.topX(), f.topY(), c.getZ() + f.topZ(), f.radius(), f.topRadius(), f.strength()}).toList()));
        PacketDistributor.sendToPlayer(p, new LabyrinthPayloads.Gates(s.plan.join().gates.stream().map(g -> new int[]{c.getX() + g.x(), g.y(), c.getZ() + g.z(), g.side(), g.wide(), g.high()}).toList()));
    }
}
