package com.fimkov.witchsatelier.fabric.hook;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.LivingDropsEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.ArrayList;
import java.util.List;

/** Holds back what a dying entity drops until the mod has had its say. */
public final class Drops {
    private static Object whose;
    private static List<ItemEntity> held;

    private Drops() {}

    public static boolean hold(Object from, Entity item) {
        if (held == null || from != whose || !(item instanceof ItemEntity i)) return false;
        held.add(i);
        return true;
    }

    public static void of(LivingEntity dead, DamageSource by, Runnable drop) {
        Object was = whose;
        List<ItemEntity> had = held, all = new ArrayList<>();
        whose = dead;
        held = all;
        try {
            drop.run();
        } finally {
            whose = was;
            held = had;
        }
        if (!FabricEvents.tell(new LivingDropsEvent(dead, by, all)).isCanceled()) all.forEach(i -> dead.level().addFreshEntity(i));
    }
}
