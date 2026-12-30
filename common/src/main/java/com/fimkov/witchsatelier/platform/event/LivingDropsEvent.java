package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.Collection;

public final class LivingDropsEvent extends CancellableEvent {
    private final LivingEntity entity;
    private final DamageSource source;
    private final Collection<ItemEntity> drops;

    public LivingDropsEvent(LivingEntity entity, DamageSource source, Collection<ItemEntity> drops) {
        this.entity = entity;
        this.source = source;
        this.drops = drops;
    }

    public LivingEntity getEntity() { return entity; }

    public DamageSource getSource() { return source; }

    public Collection<ItemEntity> getDrops() { return drops; }
}
