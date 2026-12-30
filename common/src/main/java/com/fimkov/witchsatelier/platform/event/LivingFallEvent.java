package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.LivingEntity;

public final class LivingFallEvent extends CancellableEvent {
    private final LivingEntity entity;
    private float distance;

    public LivingFallEvent(LivingEntity entity, float distance) {
        this.entity = entity;
        this.distance = distance;
    }

    public LivingEntity getEntity() { return entity; }

    public float getDistance() { return distance; }

    public void setDistance(float distance) { this.distance = distance; }
}
