package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class LivingEntityUseItemEvent {
    private LivingEntityUseItemEvent() {}

    public static final class Start extends CancellableEvent {
        private final LivingEntity entity;
        private final ItemStack item;

        public Start(LivingEntity entity, ItemStack item) {
            this.entity = entity;
            this.item = item;
        }

        public LivingEntity getEntity() { return entity; }

        public ItemStack getItem() { return item; }
    }

    public static final class Finish {
        private final LivingEntity entity;
        private final ItemStack item;

        public Finish(LivingEntity entity, ItemStack item) {
            this.entity = entity;
            this.item = item;
        }

        public LivingEntity getEntity() { return entity; }

        public ItemStack getItem() { return item; }
    }
}
