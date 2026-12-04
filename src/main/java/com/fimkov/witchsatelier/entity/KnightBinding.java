package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * The knights' binding light holds more than the legs: a player held in it cannot eat or drink (food, potions, milk,
 * anything used by eating or drinking). The hold is a game-time mark in the player's data, refreshed by the binding
 * spell while it lasts and sent to that player's client too, so both sides refuse the same bite; it lifts by itself a
 * moment after the binding ends.
 */
public final class KnightBinding {
    public static final String UNTIL = "witchsatelier_knight_bound_until";
    private static final String REFUSED_AT = "witchsatelier_knight_bound_refused";

    /** Ticks between refusal sounds, so holding the use key does not rattle every few ticks. */
    private static final int REFUSAL_SOUND_GAP = 10;

    private KnightBinding() {}

    /** Holds the player for {@code ticks} more ticks, on the server and on their client. */
    public static void hold(Player p, int ticks) {
        mark(p, ticks);
        if (p instanceof ServerPlayer sp) Net.toPlayer(sp, new Payloads.KnightBound(ticks));
    }

    /** Lets the player go at once, on the server and on their client. */
    public static void release(Player p) {
        hold(p, 0);
    }

    /** Sets the mark on this side only (the client sets it when the server tells it). 0 ticks clears it. */
    public static void mark(Player p, int ticks) {
        if (ticks <= 0) p.getPersistentData().remove(UNTIL);
        else p.getPersistentData().putLong(UNTIL, p.level().getGameTime() + ticks);
    }

    public static boolean isBound(Player p) {
        long until = p.getPersistentData().getLong(UNTIL);
        if (until == 0) return false;
        if (p.level().getGameTime() < until) return true;
        p.getPersistentData().remove(UNTIL);
        return false;
    }

    /** Whether using this item means eating or drinking it. */
    public static boolean isFoodOrDrink(ItemStack stack) {
        UseAnim anim = stack.getUseAnimation();
        return anim == UseAnim.EAT || anim == UseAnim.DRINK || stack.has(DataComponents.FOOD);
    }

    public static void onUseStart(LivingEntityUseItemEvent.Start e) {
        if (!(e.getEntity() instanceof Player p) || !isFoodOrDrink(e.getItem()) || !isBound(p)) return;
        e.setCanceled(true);
        if (p.level().isClientSide) return;
        long now = p.level().getGameTime();
        if (now - p.getPersistentData().getLong(REFUSED_AT) < REFUSAL_SOUND_GAP) return;
        p.getPersistentData().putLong(REFUSED_AT, now);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.7f, 0.8f);
    }
}
