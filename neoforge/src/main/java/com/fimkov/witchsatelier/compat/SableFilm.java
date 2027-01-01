package com.fimkov.witchsatelier.compat;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

public final class SableFilm {
    private SableFilm() {}

    public static void clearShips(ServerLevel level) {
        var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
        if (container == null) return;
        for (var sub : new ArrayList<>(container.getAllSubLevels()))
            container.removeSubLevel(sub, dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.REMOVED);
    }

    public static UnaryOperator<Vec3> assemble(ServerLevel level, BlockPos min, BlockPos max) {
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(min, max)) if (!level.getBlockState(p).isAir()) blocks.add(p.immutable());
        if (blocks.isEmpty()) return null;
        var ship = SubLevelAssemblyHelper.assembleBlocks(level, min, blocks, new BoundingBox3i(min, max));
        if (ship == null) return null;
        var pose = new dev.ryanhcode.sable.companion.math.Pose3d(ship.logicalPose());
        return pose::transformPositionInverse;
    }

    /** Holds every ship at a steady {@code speed} (blocks a second), without turning. Call it each tick. */
    public static void drift(ServerLevel level, Vec3 speed) { drift(level, speed, 0); }

    /** As {@link #drift(ServerLevel, Vec3)}, turning {@code turn} (radians a second) round the upright. */
    public static void drift(ServerLevel level, Vec3 speed, double turn) {
        var ships = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
        if (ships == null) return;
        for (var ship : ships.getAllSubLevels()) {
            if (!(ship instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel own)) continue;
            var body = ships.physicsSystem().getPhysicsHandle(own);
            body.addLinearAndAngularVelocity(new org.joml.Vector3d(speed.x, speed.y, speed.z).sub(body.getLinearVelocity(new org.joml.Vector3d())),
                    body.getAngularVelocity(new org.joml.Vector3d()).negate().add(0, turn, 0));
        }
    }

    /** {@code p} goes along with the ship there is. */
    public static void boardFirst(net.minecraft.server.level.ServerPlayer p) {
        var ships = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(p.serverLevel());
        for (var ship : ships.getAllSubLevels()) new SableShips().ride(p, ship.getPlot().getCenterBlock());
    }

    /** Takes the only ship apart, {@code turned} by quarter turns, its {@code from} (in the coordinates of its blocks) going to {@code to}. */
    public static void land(ServerLevel level, BlockPos from, BlockPos to, net.minecraft.world.level.block.Rotation turned) {
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(from.offset(-12, -12, -12), from.offset(12, 12, 12))) if (!level.getBlockState(p).isAir()) blocks.add(p.immutable());
        SubLevelAssemblyHelper.moveBlocks(level, new SubLevelAssemblyHelper.AssemblyTransform(from, to,
                turned == net.minecraft.world.level.block.Rotation.NONE ? 0 : 4 - turned.ordinal(), turned, level), blocks);
    }
}
