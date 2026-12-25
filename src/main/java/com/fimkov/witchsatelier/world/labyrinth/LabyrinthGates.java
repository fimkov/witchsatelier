package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.entity.DragonPart;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The gates in the outer walls: each is a deep hollow that grows dark, and whoever walks on into the dark comes out of the gate
 * opposite, still walking. The two hollows are the same, so only her place changes, by one and the same step, and nothing of how
 * she moves or looks: that goes to her client as a step from wherever it has her, and is not seen.
 */
public final class LabyrinthGates {
    private LabyrinthGates() {}

    /** How deep in a gate one is taken to the other. */
    public static final double DEEP = 7;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    /** How deep in which gate each was last seen. */
    private static final Map<UUID, Seen> WAS = new HashMap<>();

    private record Seen(int gate, double deep) {}

    static void clear() {
        WAS.clear();
    }

    /** How far in a gate that place is, counted from the face of the wall; less than nothing in front of it. */
    public static double deep(LabyrinthPlan.Gate g, BlockPos corner, Vec3 at) {
        return (corner.getX() + g.x() + 0.5 + DX[g.side()] * 0.5 - at.x) * DX[g.side()] + (corner.getZ() + g.z() + 0.5 + DZ[g.side()] * 0.5 - at.z) * DZ[g.side()];
    }

    private static boolean within(LabyrinthPlan.Gate g, BlockPos corner, Vec3 at) {
        double aside = g.side() < 2 ? at.z - corner.getZ() - g.z() - 0.5 : at.x - corner.getX() - g.x() - 0.5;
        return Math.abs(aside) <= g.wide() / 2.0 + 0.5 && at.y >= g.y() - 1 && at.y <= g.y() + g.high() + 1;
    }

    /** The step from one gate's dark to that of the gate opposite. */
    private static Vec3 step(LabyrinthPlan plan, LabyrinthPlan.Gate g) {
        LabyrinthPlan.Gate o = plan.gates.get(g.pair());
        double along = 2 * DEEP - 1;
        // from the plane here to the same plane there, which lies the other way round
        return new Vec3(o.x() - g.x() + DX[g.side()] * along, o.y() - g.y(), o.z() - g.z() + DZ[g.side()] * along);
    }

    static void tick(ServerLevel lab) {
        if (lab.players().isEmpty()) {
            WAS.clear();
            return;
        }
        Set<Cell> cells = new HashSet<>();
        Map<Cell, LabyrinthPlan> plans = new HashMap<>();
        for (ServerPlayer p : List.copyOf(lab.players())) {
            Cell cell = Cell.at(p.getX(), p.getZ());
            var later = Labyrinths.planFor(p, lab, cell);
            if (later == null || !later.isDone() || later.isCompletedExceptionally()) continue;
            LabyrinthPlan plan = later.join();
            plans.put(cell, plan);
            if (p.isAlive()) near(lab, cell, plan, p);
        }
        for (var e : plans.entrySet()) if (cells.add(e.getKey())) {
            BlockPos corner = e.getKey().corner();
            for (int i = 0; i < e.getValue().gates.size(); i++) {
                LabyrinthPlan.Gate g = e.getValue().gates.get(i);
                Vec3 mid = new Vec3(corner.getX() + g.x() + 0.5 - DX[g.side()] * DEEP, g.y(), corner.getZ() + g.z() + 0.5 - DZ[g.side()] * DEEP);
                if (!lab.isPositionEntityTicking(BlockPos.containing(mid))) continue;
                for (Entity one : lab.getEntities((Entity) null, new AABB(mid, mid).inflate(6, 1, 6).expandTowards(0, g.high(), 0), LabyrinthGates::carried))
                    pass(lab, e.getValue(), corner, i, one);
            }
        }
    }

    /** The dragon does not go through: it is too large to turn round in there, and whoever is hunted has a way to shake it off. */
    private static boolean carried(Entity e) {
        return e.isAlive() && !e.isPassenger() && !(e instanceof LabyrinthDragonEntity) && !(e instanceof DragonPart);
    }

    /** Coming near a gate she has the other side made ready, so that it is there when she comes out. */
    private static void near(ServerLevel lab, Cell cell, LabyrinthPlan plan, ServerPlayer p) {
        if (p.tickCount % 20 != 0) return;
        for (LabyrinthPlan.Gate g : plan.gates) {
            BlockPos at = cell.corner().offset(g.x(), g.y(), g.z());
            if (at.distSqr(p.blockPosition()) > 40 * 40) continue;
            LabyrinthPlan.Gate o = plan.gates.get(g.pair());
            LabyrinthLives.hold(lab, cell.corner().offset(o.x(), o.y(), o.z()), 4);
        }
    }

    private static void pass(ServerLevel lab, LabyrinthPlan plan, BlockPos corner, int gate, Entity e) {
        LabyrinthPlan.Gate g = plan.gates.get(gate);
        double deep = deep(g, corner, e.position());
        Seen was = WAS.put(e.getUUID(), new Seen(gate, deep));
        if (!within(g, corner, e.position()) || deep < DEEP) return;
        // what flies fast is first seen when it is already in the dark
        double before = was != null && was.gate == gate ? was.deep : deep(g, corner, new Vec3(e.xo, e.yo, e.zo));
        if (before >= DEEP) return;
        Vec3 step = step(plan, g), to = e.position().add(step);
        if (!lab.noCollision(e, e.getBoundingBox().move(step).deflate(0.05))) return;
        WAS.put(e.getUUID(), new Seen(g.pair(), deep(plan.gates.get(g.pair()), corner, to)));
        if (e instanceof ServerPlayer p) {
            p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot(), RelativeMovement.ALL);
            lab.getChunkSource().move(p);
            return;
        }
        Vec3 speed = e.getDeltaMovement();
        e.teleportTo(to.x, to.y, to.z);
        e.setDeltaMovement(speed);
        e.hasImpulse = true;
        if (e.getControllingPassenger() instanceof ServerPlayer rider) rider.connection.send(new ClientboundMoveVehiclePacket(e));
    }
}
