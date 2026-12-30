package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.LivingEntity;

public final class LivingChangeTargetEvent extends CancellableEvent {
    private final LivingEntity entity;
    private final LivingEntity newAboutToBeSetTarget;

    public LivingChangeTargetEvent(LivingEntity entity, LivingEntity newAboutToBeSetTarget) {
        this.entity = entity;
        this.newAboutToBeSetTarget = newAboutToBeSetTarget;
    }

    public LivingEntity getEntity() { return entity; }

    public LivingEntity getNewAboutToBeSetTarget() { return newAboutToBeSetTarget; }
}
