package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.block.StoolBlock;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** What a player on a {@link StoolBlock} sits on: nothing one sees, gone as soon as they get up. */
public class SeatEntity extends Entity {
    /** The top of the cushion. */
    private static final double HIGH = 9 / 16.0;

    public SeatEntity(EntityType<? extends SeatEntity> type, Level l) { super(type, l); noPhysics = true; }

    /** Sits them down, if the stool is free and they can. */
    public static boolean sit(Level l, BlockPos p, Player who) {
        if (who.isPassenger() || who.isShiftKeyDown() || taken(l, p) || !l.getEntitiesOfClass(SeatEntity.class, new AABB(p)).isEmpty()) return false;
        SeatEntity s = ModEntities.SEAT.get().create(l);
        if (s == null) return false;
        s.moveTo(p.getX() + 0.5, p.getY() + HIGH, p.getZ() + 0.5, who.getYRot(), 0);
        l.addFreshEntity(s);
        if (who.startRiding(s)) return true;
        s.discard();
        return false;
    }

    /** Somebody of the town sits here: it is their place. */
    private static boolean taken(Level l, BlockPos p) {
        return !l.getEntitiesOfClass(TownWitchEntity.class, new AABB(p), e -> e.posture() != TownWitchEntity.STAND && e.blockPosition().closerThan(p, 0.9)).isEmpty();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (!isVehicle() || !(level().getBlockState(blockPosition()).getBlock() instanceof StoolBlock) || taken(level(), blockPosition())) { ejectPassengers(); discard(); }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
