package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, WitchsAtelier.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> BIRD_CALL = sound("bird_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRIMHAT_CAST = sound("brimhat_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLYPH_HUM = sound("glyph_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNIGHT_BIND = sound("knight_bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> PAGE_TEAR = sound("page_tear");
    public static final DeferredHolder<SoundEvent, SoundEvent> PETRIFY = sound("petrify");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUILL_SCRATCH = sound("quill_scratch");
    public static final DeferredHolder<SoundEvent, SoundEvent> RING_IGNITE = sound("ring_ignite");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAL_RESTORE = sound("seal_restore");
    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_RUSH = sound("water_rush");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINDOWWAY = sound("windowway");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINDOWWAY_TUNE = sound("windowway_tune");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINDOWWAY_REFUSE = sound("windowway_refuse");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_FIRE = sound("element_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_WATER = sound("element_water");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_EARTH = sound("element_earth");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_WIND = sound("element_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_LIGHT = sound("element_light");
    public static final DeferredHolder<SoundEvent, SoundEvent> CLOTH_RUSTLE = sound("cloth_rustle");
    public static final DeferredHolder<SoundEvent, SoundEvent> CORK_POP = sound("cork_pop");

    // the Brushbuddy: vanilla sounds, softened in sounds.json
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_SQUEAK = sound("brushbuddy_squeak");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_SNIFF = sound("brushbuddy_sniff");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_PURR = sound("brushbuddy_purr");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_YAWN = sound("brushbuddy_yawn");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_SLEEP = sound("brushbuddy_sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_SHAKE = sound("brushbuddy_shake");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_STARTLE = sound("brushbuddy_startle");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_EAT = sound("brushbuddy_eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_DIP = sound("brushbuddy_dip");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRUSHBUDDY_PERCH = sound("brushbuddy_perch");

    // the labyrinth dragon: vanilla sounds, deepened in sounds.json
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_GROWL = sound("dragon_growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR = sound("dragon_roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_SNIFF = sound("dragon_sniff");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_BREATH = sound("dragon_breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_SNAP = sound("dragon_snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_SWING = sound("dragon_swing");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_WINGS = sound("dragon_wings");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_STEP = sound("dragon_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_BREAKS = sound("dragon_breaks");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_COLLAPSE = sound("dragon_collapse");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_COLLAPSE_DEEP = sound("dragon_collapse_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_HURT = sound("dragon_hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_DEATH = sound("dragon_death");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR_DEEP = sound("dragon_roar_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR_THROAT = sound("dragon_roar_throat");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_ROAR_CHEST = sound("dragon_roar_chest");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_GROWL_DEEP = sound("dragon_growl_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_HURT_DEEP = sound("dragon_hurt_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_DEATH_CHEST = sound("dragon_death_chest");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_DEATH_BREATH = sound("dragon_death_breath");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_STEP_DEEP = sound("dragon_step_deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_FAR = sound("dragon_far");

    public static final DeferredHolder<SoundEvent, SoundEvent> BAD_APPLE = sound("bad_apple");
    public static final DeferredHolder<SoundEvent, SoundEvent> GOLDEN_FALL = sound("golden_fall");

    public static SoundEvent element(Sigil s) {
        if (s == null) return null;
        return switch (s) {
            case FIRE -> ELEMENT_FIRE.get();
            case WATER -> ELEMENT_WATER.get();
            case EARTH -> ELEMENT_EARTH.get();
            case WIND, WIND_UNDERFOOT, AERIFORMS -> ELEMENT_WIND.get();
            case LIGHT -> ELEMENT_LIGHT.get();
            default -> null;
        };
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name)));
    }

    private ModSounds() {}
}
