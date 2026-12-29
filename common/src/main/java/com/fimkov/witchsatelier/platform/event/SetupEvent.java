package com.fimkov.witchsatelier.platform.event;


/** Everything is registered; what is not safe beside the other mods goes through {@code enqueueWork}. */
public final class SetupEvent {
    private SetupEvent() {}

    @FunctionalInterface
    public interface Common { void enqueueWork(Runnable work); }

    @FunctionalInterface
    public interface Client { void enqueueWork(Runnable work); }
}
