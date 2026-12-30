package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.EventPriority;
import com.fimkov.witchsatelier.platform.Events;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Consumer;

/** Listens on NeoForge's buses for the mod. */
public final class NeoEvents implements Events.Source {
    /** The mod's own bus, set by the entry before anything listens. */
    static IEventBus modBus;

    private final Bindings common = new CommonBindings();
    /** Null on a dedicated server, which has none of these classes. */
    private final Bindings client = FMLEnvironment.dist.isClient() ? new ClientBindings() : null;

    @Override
    public <E> void on(EventPriority priority, Class<E> type, Consumer<? super E> listener) {
        Bindings.Binding<E, ?> b = common.of(type);
        if (b == null && client != null) b = client.of(type);
        if (b == null) throw new IllegalArgumentException("Nothing tells of " + type.getName());
        listen(priority, b, listener);
    }

    private static <E, N extends Event> void listen(EventPriority priority, Bindings.Binding<E, N> b, Consumer<? super E> listener) {
        IEventBus bus = IModBusEvent.class.isAssignableFrom(b.theirs()) ? modBus : NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.valueOf(priority.name()), false, b.theirs(), n -> b.tell(n, listener));
    }
}
