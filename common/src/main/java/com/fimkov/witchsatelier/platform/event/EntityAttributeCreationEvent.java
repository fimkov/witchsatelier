package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** Gives the mod's living entities their attributes. */
@FunctionalInterface
public interface EntityAttributeCreationEvent {
    void put(EntityType<? extends LivingEntity> type, AttributeSupplier attributes);
}
