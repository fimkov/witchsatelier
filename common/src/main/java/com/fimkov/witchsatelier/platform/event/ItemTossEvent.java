package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

public final class ItemTossEvent extends CancellableEvent {
    private final ItemEntity entity;
    private final Player player;

    public ItemTossEvent(ItemEntity entity, Player player) {
        this.entity = entity;
        this.player = player;
    }

    public ItemEntity getEntity() { return entity; }

    public Player getPlayer() { return player; }
}
