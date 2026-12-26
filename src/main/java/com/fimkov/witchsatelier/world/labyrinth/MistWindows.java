package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Windowways drawn in a labyrinth that would look out of it. The labyrinth has no outside: they are full of its mist, and whoever goes
 * in comes out of the mist in another street of the same city, still walking the way she went. Never near the dragon, and never
 * nearer to the spell than she was, so that it is no short cut. The street is chosen and loaded while she is still on her way to the
 * window; until it is, the window is as shut as any other that leads nowhere.
 */
public final class MistWindows {
    private MistWindows() {}

    /** How far off the street is at least, how far from the spell's tower in any case, and how far from the dragon wherever it is just then. */
    public static final double OFF = 70, TOWER = 90, DRAGON = 56;
    /** From how near a window its street is held ready, and for how long it stays the same one after somebody went there, for those behind her. */
    private static final double NEAR = 32;
    private static final int TOGETHER = 200;

    /** Where a window leads for now. */
    private static final class Way {
        final Cell cell;
        final CompletableFuture<LabyrinthPlan> plan;
        /** Null in it where the city has no such place. */
        final CompletableFuture<BlockPos> at;
        long wanted, gone = Long.MAX_VALUE;

        Way(Cell cell, CompletableFuture<LabyrinthPlan> plan, CompletableFuture<BlockPos> at) {
            this.cell = cell;
            this.plan = plan;
            this.at = at;
        }
    }

    private static final Map<Long, Way> WAYS = new HashMap<>();

    static void clear() {
        WAYS.clear();
    }

    /** While somebody is near that window, there is a street for it. */
    public static void tick(ServerLevel lab, PortalFrame f) {
        long now = lab.getGameTime();
        if (now % 10 != 0 || lab.players().stream().noneMatch(p -> !p.isSpectator() && p.position().closerThan(f.center(), NEAR))) return;
        WAYS.values().removeIf(w -> now - w.wanted > 1200);
        Way w = WAYS.get(f.id());
        if (w != null && (now - w.gone > TOGETHER || w.at.isCompletedExceptionally() || w.at.isDone() && w.at.join() != null && !calm(lab, w.at.join()))) w = null;
        if (w == null) {
            Cell cell = Cell.at(f.center().x, f.center().z);
            var plan = Labyrinths.planLater(lab, cell);
            if (plan == null) return;
            BlockPos c = cell.corner();
            List<Vec3> dragons = new ArrayList<>();
            for (var d : lab.getEntitiesOfClass(LabyrinthDragonEntity.class, new AABB(c.getX(), 0, c.getZ(), c.getX() + LabyrinthPlan.SIZE, 200, c.getZ() + LabyrinthPlan.SIZE))) dragons.add(d.position());
            long seed = lab.random.nextLong();
            WAYS.put(f.id(), w = new Way(cell, plan, plan.thenApplyAsync(p -> street(p, cell, f, dragons, new Random(seed)), Util.backgroundExecutor())));
        }
        w.wanted = now;
        if (w.at.isDone() && !w.at.isCompletedExceptionally() && w.at.join() != null) LabyrinthLives.hold(lab, w.at.join(), 4);
    }

    /** The way one goes in by it, or null through a floor or a ceiling, where that may be any. */
    private static Vec3 in(PortalFrame f) {
        Vec3 in = f.n().scale(-1).multiply(1, 0, 1);
        return in.length() > 0.5 ? in.normalize() : null;
    }

    /** One of the streets that will do, by chance; best where one can go straight on for a good while. */
    static BlockPos street(LabyrinthPlan plan, Cell cell, PortalFrame f, List<Vec3> dragons, Random random) {
        Vec3 from = f.center(), in = in(f);
        // through a floor or a ceiling one may be going any way
        List<Vec3> ways = in != null ? List.of(in) : List.of(new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1));
        double was = tower(plan, cell, from);
        record Found(BlockPos at, double tower) {}
        List<Found> found = new ArrayList<>();
        for (Spot s : LabyrinthLives.Ready.streets(plan)) {
            BlockPos at = cell.pos(s);
            Vec3 there = Vec3.atBottomCenterOf(at);
            double tower = tower(plan, cell, there);
            if (tower < TOWER || there.subtract(from).horizontalDistance() < OFF || dragons.stream().anyMatch(d -> d.closerThan(there, DRAGON + 16))) continue;
            found.add(new Found(at, tower));
        }
        for (double least : new double[]{was, was * 0.75, 0}) for (int free : new int[]{28, 16, 8}) {
            List<BlockPos> fit = found.stream().filter(p -> p.tower >= least && ways.stream().allMatch(w -> LabyrinthLives.Ready.free(plan, cell, p.at, w, free) >= (ways.size() > 1 ? 4 : free))).map(Found::at).toList();
            if (!fit.isEmpty()) return fit.get(random.nextInt(fit.size()));
        }
        return null;
    }

    /** How far that is from the spell's tower. */
    public static double tower(LabyrinthPlan plan, Cell cell, Vec3 at) {
        BlockPos c = cell.corner();
        return Math.hypot(c.getX() + (plan.tower[0] + plan.tower[2]) / 2.0 - at.x, c.getZ() + (plan.tower[1] + plan.tower[3]) / 2.0 - at.z);
    }

    private static boolean calm(ServerLevel lab, BlockPos at) {
        return lab.getEntitiesOfClass(LabyrinthDragonEntity.class, new AABB(at).inflate(DRAGON)).isEmpty();
    }

    /** Where that one comes out, so high {@code above} the ground, or null while it cannot go in. */
    public static Vec3 out(ServerLevel lab, PortalFrame f, Entity who, double above) {
        Way w = WAYS.get(f.id());
        if (w == null || !w.at.isDone() || w.at.isCompletedExceptionally() || !LabyrinthGates.carried(who)) return null;
        BlockPos at = w.at.join();
        if (at == null || !LabyrinthLives.loaded(lab, at, 2) || !calm(lab, at)) return null;
        return LabyrinthLives.Ready.beside(lab, w.plan.join(), w.cell, who, at, above, in(f));
    }

    /** Sets her down there, whichever way she looks and goes; her client hides it in the mist. */
    public static void lead(ServerPlayer who, PortalFrame f, Vec3 to, Vec3 speed) {
        Way w = WAYS.get(f.id());
        if (w != null && w.gone == Long.MAX_VALUE) w.gone = who.level().getGameTime();
        WitchsAtelier.LOGGER.debug("{} goes astray in the mist of a window at {} and comes out at {}", who.getGameProfile().getName(), f.center(), to);
        Vec3 on = speed.horizontalDistance() > 0.05 ? speed.multiply(1, 0, 1).normalize() : in(f);
        double free = w == null || on == null ? 0 : LabyrinthLives.Ready.free(w.plan.join(), w.cell, BlockPos.containing(to.add(0, 0.01, 0)), on, 48);
        Net.toPlayer(who, new LabyrinthPayloads.Astray(on == null ? Vec3.ZERO : on.scale(free)));
        who.connection.teleport(to.x, to.y, to.z, who.getYRot(), who.getXRot(), Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT));
        who.serverLevel().getChunkSource().move(who);
        who.resetFallDistance();
    }
}
