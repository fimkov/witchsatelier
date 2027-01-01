package com.fimkov.witchsatelier.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.entity.entities_stick_sublevels.EntityStickExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LivingEntityMovementExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.function.UnaryOperator;

public final class SableShips implements Ships.Frames {

    private static Pose3dc pose(Level level, BlockPos pos, float partialTick) {
        SubLevelAccess sub = SableCompanion.INSTANCE.getContaining(level, pos);
        if (sub == null) return null;

        return level.isClientSide && sub instanceof ClientSubLevelAccess c ? c.renderPose(partialTick) : sub.logicalPose();
    }

    @Override
    public UnaryOperator<Vec3> toWorld(Level level, BlockPos pos, float partialTick) {
        Pose3dc p = pose(level, pos, partialTick);
        return p == null ? null : p::transformPosition;
    }

    @Override
    public UnaryOperator<Vec3> toWorldDirection(Level level, BlockPos pos, float partialTick) {
        Pose3dc p = pose(level, pos, partialTick);
        if (p == null) return null;
        return v -> {
            Vector3d d = p.transformNormal(new Vector3d(v.x, v.y, v.z), new Vector3d());
            return new Vec3(d.x, d.y, d.z);
        };
    }

    @Override
    public UnaryOperator<Vec3> toPlot(Level level, BlockPos pos, float partialTick, boolean direction) {
        Pose3dc p = pose(level, pos, partialTick);
        if (p == null) return null;
        if (!direction) return p::transformPositionInverse;
        return v -> {
            Vector3d d = p.transformNormalInverse(new Vector3d(v.x, v.y, v.z), new Vector3d());
            return new Vec3(d.x, d.y, d.z);
        };
    }

    private static UnaryOperator<Vec3> step(SubLevelAccess sub) {
        Pose3dc was = sub.lastPose(), is = sub.logicalPose();
        // a ship just built has no last place yet
        if (was.rotationPoint().lengthSquared() <= 0) return v -> v;
        return v -> is.transformPosition(was.transformPositionInverse(v));
    }

    @Override
    public UnaryOperator<Vec3> step(Level level, BlockPos pos) {
        SubLevelAccess sub = SableCompanion.INSTANCE.getContaining(level, pos);
        return sub == null ? null : step(sub);
    }

    @Override
    public Vec3 drift(Entity e) {
        SubLevel rides = Sable.HELPER.getTrackingSubLevel(e);
        if (rides != null && !rides.isRemoved()) {
            Vec3 mid = e.getBoundingBox().getCenter();
            return step(rides).apply(mid).subtract(mid);
        }
        return e instanceof LivingEntityMovementExtension l ? JOMLConversion.toMojang(l.sable$getInheritedVelocity()) : Vec3.ZERO;
    }

    @Override
    public void ride(Entity e, BlockPos pos) {
        ((EntityMovementExtension) e).sable$setTrackingSubLevel(pos == null ? null : Sable.HELPER.getContaining(e.level(), pos));
        if (e instanceof LivingEntityMovementExtension l) l.sable$getInheritedVelocity().zero();
        // a watching client keeps a creature's place on the ship it last saw it on
        if (e.level().isClientSide && e instanceof EntityStickExtension s) s.sable$setPlotPosition(null);
    }

    @Override
    public boolean sentTo(ServerPlayer p, BlockPos pos) {
        return Sable.HELPER.getContaining(p.level(), pos) instanceof ServerSubLevel s && s.getTrackingPlayers().contains(p.getUUID());
    }

    /** With Sable's own word to a client to wait for a ship and stand on it, as it gives one who logs in aboard. */
    @Override
    public void tellPlace(ServerPlayer p) {
        SubLevel rides = Sable.HELPER.getTrackingSubLevel(p);
        if (rides == null || rides.isRemoved() || p.connection == null || !p.connection.hasChannel(ClientboundFreezePlayerPacket.TYPE)) return;
        Vector3d at = rides.logicalPose().transformPositionInverse(new Vector3d(p.getX(), p.getY(), p.getZ()));
        p.connection.send(new ClientboundFreezePlayerPacket(rides.getUniqueId(), at));
    }
}
