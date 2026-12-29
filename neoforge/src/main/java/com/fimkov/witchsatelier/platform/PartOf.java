package com.fimkov.witchsatelier.platform;

import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.entity.PartEntity;

/** A box of a bigger entity that can be struck by itself. Each loader has its own of this name. */
public abstract class PartOf<T extends Entity> extends PartEntity<T> {
    protected PartOf(T whole) {
        super(whole);
    }
}
