package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

public final class VanillaGameEvent extends CancellableEvent {
    private final Level level;
    private final Holder<GameEvent> vanillaEvent;
    private final Vec3 eventPosition;
    private final GameEvent.Context context;

    public VanillaGameEvent(Level level, Holder<GameEvent> vanillaEvent, Vec3 eventPosition, GameEvent.Context context) {
        this.level = level;
        this.vanillaEvent = vanillaEvent;
        this.eventPosition = eventPosition;
        this.context = context;
    }

    public Level getLevel() { return level; }

    public Holder<GameEvent> getVanillaEvent() { return vanillaEvent; }

    public Vec3 getEventPosition() { return eventPosition; }

    public GameEvent.Context getContext() { return context; }
}
