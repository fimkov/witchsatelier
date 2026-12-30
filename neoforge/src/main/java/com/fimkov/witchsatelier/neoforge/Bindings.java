package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.event.CancellableEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** Which event of NeoForge's tells of which of the mod's. */
abstract class Bindings {
    /** One pair: how ours is made of NeoForge's (null: it does not concern us) and what a listener changed goes back. */
    record Binding<O, N extends Event>(Class<N> theirs, Function<N, @Nullable O> make, BiConsumer<O, N> back) {
        void tell(N event, Consumer<? super O> listener) {
            O ours = make.apply(event);
            if (ours == null) return;
            listener.accept(ours);
            back.accept(ours, event);
            if (ours instanceof CancellableEvent c && c.isCanceled()) ((ICancellableEvent) event).setCanceled(true);
        }
    }

    private final Map<Class<?>, Binding<?, ?>> all = new HashMap<>();

    @SuppressWarnings("unchecked")
    <O> @Nullable Binding<O, ?> of(Class<O> ours) {
        return (Binding<O, ?>) all.get(ours);
    }

    protected <O, N extends Event> void bind(Class<O> ours, Class<N> theirs, Function<N, O> make) {
        bind(ours, theirs, make, (o, n) -> {});
    }

    protected <O, N extends Event> void bind(Class<O> ours, Class<N> theirs, Function<N, O> make, BiConsumer<O, N> back) {
        all.put(ours, new Binding<>(theirs, make, back));
    }
}
