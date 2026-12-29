package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.LivingEntity;

public final class LivingExperienceDropEvent extends CancellableEvent {
    private final LivingEntity entity;
    private int droppedExperience;

    public LivingExperienceDropEvent(LivingEntity entity, int droppedExperience) {
        this.entity = entity;
        this.droppedExperience = droppedExperience;
    }

    public LivingEntity getEntity() { return entity; }

    public int getDroppedExperience() { return droppedExperience; }

    public void setDroppedExperience(int droppedExperience) { this.droppedExperience = droppedExperience; }
}
