package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class PlayerEvent {
    private PlayerEvent() {}

    public static final class Clone {
        private final Player entity;
        private final Player original;
        private final boolean wasDeath;

        public Clone(Player entity, Player original, boolean wasDeath) {
            this.entity = entity;
            this.original = original;
            this.wasDeath = wasDeath;
        }

        public Player getEntity() { return entity; }

        public Player getOriginal() { return original; }

        public boolean isWasDeath() { return wasDeath; }
    }

    public static final class PlayerChangedDimensionEvent {
        private final Player entity;

        public PlayerChangedDimensionEvent(Player entity) {
            this.entity = entity;
        }

        public Player getEntity() { return entity; }
    }

    public static final class PlayerLoggedInEvent {
        private final Player entity;

        public PlayerLoggedInEvent(Player entity) {
            this.entity = entity;
        }

        public Player getEntity() { return entity; }
    }

    public static final class PlayerLoggedOutEvent {
        private final Player entity;

        public PlayerLoggedOutEvent(Player entity) {
            this.entity = entity;
        }

        public Player getEntity() { return entity; }
    }

    public static final class PlayerRespawnEvent {
        private final Player entity;

        public PlayerRespawnEvent(Player entity) {
            this.entity = entity;
        }

        public Player getEntity() { return entity; }
    }

    public static final class StartTracking {
        private final Player entity;
        private final Entity target;

        public StartTracking(Player entity, Entity target) {
            this.entity = entity;
            this.target = target;
        }

        public Player getEntity() { return entity; }

        public Entity getTarget() { return target; }
    }
}
