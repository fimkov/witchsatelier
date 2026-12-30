package com.fimkov.witchsatelier.platform;

import net.minecraft.world.entity.Entity;

/** A box of a bigger entity that can be struck by itself. Each loader has its own of this name; here the mixins find it. */
public abstract class PartOf<T extends Entity> extends Entity {
    private final T whole;

    protected PartOf(T whole) {
        super(whole.getType(), whole.level());
        this.whole = whole;
    }

    public T getParent() { return whole; }
}
