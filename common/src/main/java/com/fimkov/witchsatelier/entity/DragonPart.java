package com.fimkov.witchsatelier.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** One box of the labyrinth dragon that can be struck. A wing is there only while it is spread. */
public final class DragonPart extends PartEntity<LabyrinthDragonEntity> {
    public final DragonBody.Part kind;
    private final EntityDimensions size;

    DragonPart(LabyrinthDragonEntity dragon, DragonBody.Part kind) {
        super(dragon);
        this.kind = kind;
        this.size = EntityDimensions.fixed(kind.width, kind.height);
        refreshDimensions();
    }

    /** Moved so that its middle is there; {@code now} without a trace of where it was. */
    void put(Vec3 middle, boolean now) {
        xo = xOld = getX();
        yo = yOld = getY();
        zo = zOld = getZ();
        setPos(middle.x, middle.y - kind.height / 2, middle.z);
        if (now) {
            xo = xOld = getX();
            yo = yOld = getY();
            zo = zOld = getZ();
        }
    }

    public Vec3 middle() {
        return position().add(0, kind.height / 2, 0);
    }

    private boolean folded() {
        return (kind == DragonBody.Part.WING_LEFT || kind == DragonBody.Part.WING_RIGHT) && getParent().spread() < 0.3f;
    }

    @Override
    public boolean isPickable() {
        return !folded();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !folded() && !isInvulnerableTo(source) && getParent().hurt(this, source, amount);
    }

    @Override
    public boolean is(Entity e) {
        return this == e || getParent() == e;
    }

    @Override
    public ItemStack getPickResult() {
        return getParent().getPickResult();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
