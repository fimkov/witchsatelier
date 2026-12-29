package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.Entity;

public final class EntityTickEvent {
    private EntityTickEvent() {}

    public static final class Pre extends CancellableEvent {
        private final Entity entity;

        public Pre(Entity entity) {
            this.entity = entity;
        }

        public Entity getEntity() { return entity; }
    }

    public static final class Post {
        private final Entity entity;

        public Post(Entity entity) {
            this.entity = entity;
        }

        public Entity getEntity() { return entity; }
    }
}
