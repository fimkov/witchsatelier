package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PlayLevelSoundEvent {
    private PlayLevelSoundEvent() {}

    public static final class AtEntity extends CancellableEvent {
        private final Level level;
        private final Entity entity;
        private final Holder<SoundEvent> sound;
        private final SoundSource source;
        private final float newVolume;
        private final float newPitch;

        public AtEntity(Level level, Entity entity, Holder<SoundEvent> sound, SoundSource source, float newVolume, float newPitch) {
            this.level = level;
            this.entity = entity;
            this.sound = sound;
            this.source = source;
            this.newVolume = newVolume;
            this.newPitch = newPitch;
        }

        public Level getLevel() { return level; }

        public Entity getEntity() { return entity; }

        public Holder<SoundEvent> getSound() { return sound; }

        public SoundSource getSource() { return source; }

        public float getNewVolume() { return newVolume; }

        public float getNewPitch() { return newPitch; }
    }

    public static final class AtPosition extends CancellableEvent {
        private final Level level;
        private final Vec3 position;
        private final Holder<SoundEvent> sound;
        private final SoundSource source;
        private final float newVolume;
        private final float newPitch;

        public AtPosition(Level level, Vec3 position, Holder<SoundEvent> sound, SoundSource source, float newVolume, float newPitch) {
            this.level = level;
            this.position = position;
            this.sound = sound;
            this.source = source;
            this.newVolume = newVolume;
            this.newPitch = newPitch;
        }

        public Level getLevel() { return level; }

        public Vec3 getPosition() { return position; }

        public Holder<SoundEvent> getSound() { return sound; }

        public SoundSource getSource() { return source; }

        public float getNewVolume() { return newVolume; }

        public float getNewPitch() { return newPitch; }
    }
}
