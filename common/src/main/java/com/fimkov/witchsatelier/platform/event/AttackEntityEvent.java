package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class AttackEntityEvent extends CancellableEvent {
    private final Player entity;
    private final Entity target;

    public AttackEntityEvent(Player entity, Entity target) {
        this.entity = entity;
        this.target = target;
    }

    public Player getEntity() { return entity; }

    public Entity getTarget() { return target; }
}
