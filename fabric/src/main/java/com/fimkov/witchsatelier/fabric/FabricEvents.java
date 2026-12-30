package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.CancellableEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Fabric has no bus with all of the mod's events on it: they are told here, by {@link CommonHooks}, {@link ClientHooks}
 * and the mixins, to whoever listens, in the order of their priorities.
 */
public final class FabricEvents implements Events.Source {
    private record Heard(EventPriority priority, Consumer<Object> listener) {}

    private static final Map<Class<?>, List<Heard>> LISTENERS = new ConcurrentHashMap<>();
    private static final Set<Class<?>> TOLD = new HashSet<>();

    @Override
    @SuppressWarnings("unchecked")
    public <E> void on(EventPriority priority, Class<E> type, Consumer<? super E> listener) {
        LISTENERS.compute(type, (t, was) -> {
            List<Heard> now = was == null ? new ArrayList<>() : new ArrayList<>(was);
            int at = 0;
            while (at < now.size() && now.get(at).priority.compareTo(priority) <= 0) at++;
            now.add(at, new Heard(priority, (Consumer<Object>) (Consumer<?>) listener));
            return List.copyOf(now);
        });
    }

    /** Whether anyone listens: asked where even making the event costs something. */
    public static boolean heard(Class<?> type) {
        return LISTENERS.containsKey(type);
    }

    /** Tells everyone of {@code event}; those after a listener that called it off do not hear of it. */
    public static <E> E tell(E event) {
        return tell(event.getClass(), event);
    }

    /** The same for an event that is an interface, or known by one. */
    public static <E> E tell(Class<?> type, E event) {
        for (Heard h : LISTENERS.getOrDefault(type, List.of())) {
            h.listener.accept(event);
            if (event instanceof CancellableEvent c && c.isCanceled()) break;
        }
        return event;
    }

    /** Says that these are told of somewhere. */
    static void told(Class<?>... types) {
        TOLD.addAll(List.of(types));
    }

    /** Names in the log what the mod listens for and nothing on Fabric tells yet. */
    static void nameUntold() {
        Set<String> untold = new TreeSet<>();
        for (Class<?> c : LISTENERS.keySet()) if (!TOLD.contains(c)) untold.add(c.getName().substring(c.getPackageName().length() + 1).replace('$', '.'));
        if (!untold.isEmpty()) WitchsAtelier.LOGGER.warn("Not told of on Fabric yet: {}", String.join(", ", untold));
    }
}
