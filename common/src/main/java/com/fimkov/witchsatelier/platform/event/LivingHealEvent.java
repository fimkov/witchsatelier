package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.LivingEntity;

public final class LivingHealEvent extends CancellableEvent {
    private final LivingEntity entity;
    private final float amount;

    public LivingHealEvent(LivingEntity entity, float amount) {
        this.entity = entity;
        this.amount = amount;
    }

    public LivingEntity getEntity() { return entity; }

    public float getAmount() { return amount; }
}
