package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

public final class LivingDamageEvent {
    private LivingDamageEvent() {}

    public static final class Pre {
        private final LivingEntity entity;
        private final DamageSource source;
        private float newDamage;

        public Pre(LivingEntity entity, DamageSource source, float newDamage) {
            this.entity = entity;
            this.source = source;
            this.newDamage = newDamage;
        }

        public LivingEntity getEntity() { return entity; }

        public DamageSource getSource() { return source; }

        public float getNewDamage() { return newDamage; }

        public void setNewDamage(float newDamage) { this.newDamage = newDamage; }
    }

    public static final class Post {
        private final LivingEntity entity;
        private final DamageSource source;
        private final float newDamage;

        public Post(LivingEntity entity, DamageSource source, float newDamage) {
            this.entity = entity;
            this.source = source;
            this.newDamage = newDamage;
        }

        public LivingEntity getEntity() { return entity; }

        public DamageSource getSource() { return source; }

        public float getNewDamage() { return newDamage; }
    }
}
