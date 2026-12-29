package com.fimkov.witchsatelier.platform;

import java.util.function.Consumer;

/** Listens for what happens in the game, whichever loader tells of it. The events are in {@code platform.event}. */
public final class Events {
    private Events() {}

    /** Where the events come from: each loader has its own. */
    public interface Source {
        <E> void on(EventPriority priority, Class<E> type, Consumer<? super E> listener);
    }

    private static final Source SOURCE = Platform.load(Source.class);

    public static <E> void on(Class<E> type, Consumer<? super E> listener) {
        SOURCE.on(EventPriority.NORMAL, type, listener);
    }

    public static <E> void on(EventPriority priority, Class<E> type, Consumer<? super E> listener) {
        SOURCE.on(priority, type, listener);
    }
}
