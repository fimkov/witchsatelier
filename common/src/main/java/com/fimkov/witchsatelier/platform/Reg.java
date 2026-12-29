package com.fimkov.witchsatelier.platform;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/** One thing the mod registers: named at once, there once its registry has been filled. */
public final class Reg<R, T extends R> implements Supplier<T> {
    private final ResourceLocation id;
    private final Supplier<? extends T> maker;
    private T value;
    private Holder<R> holder;

    Reg(ResourceLocation id, Supplier<? extends T> maker) {
        this.id = id;
        this.maker = maker;
    }

    T make() {
        return value = maker.get();
    }

    void bind(Holder<R> holder) {
        this.holder = holder;
    }

    public ResourceLocation id() { return id; }

    @Override
    public T get() {
        if (value == null) throw new IllegalStateException(id + " is not registered yet");
        return value;
    }

    /** As the game's own registry holds it. */
    public Holder<R> holder() {
        if (holder == null) throw new IllegalStateException(id + " is not registered yet");
        return holder;
    }
}
