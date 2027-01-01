package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

import java.util.function.Supplier;

/**
 * The elements a Horse sign gives the shape of a horse, and the numbers they differ in. What only one of them does is
 * in its own class. {@code light} is the light it sheds, 0 for none.
 */
public enum HorseKind {
    WATER(Sigil.WATER, () -> ModEntities.WATER_HORSE.get(), 20, 0.3, 0.8, 0,
            () -> SoundEvents.PLAYER_SPLASH, 1.1f, () -> SoundEvents.PLAYER_SPLASH, 0.8f, null, 0),
    FIRE(Sigil.FIRE, () -> ModEntities.FIRE_HORSE.get(), 20, 0.31, 0.75, 12,
            () -> SoundEvents.FIRECHARGE_USE, 0.7f, () -> SoundEvents.FIRE_EXTINGUISH, 0.7f, () -> SoundEvents.CAMPFIRE_CRACKLE, 0.35f),
    WIND(Sigil.WIND, () -> ModEntities.WIND_HORSE.get(), 14, 0.36, 0.95, 0,
            () -> SoundEvents.BREEZE_JUMP, 0.8f, () -> SoundEvents.BREEZE_IDLE_AIR, 0.8f, () -> SoundEvents.BREEZE_SLIDE, 0.08f),
    EARTH(Sigil.EARTH, () -> ModEntities.EARTH_HORSE.get(), 40, 0.21, 0.6, 0,
            () -> SoundEvents.ROOTED_DIRT_BREAK, 0.5f, () -> SoundEvents.GRAVEL_BREAK, 0.6f, () -> SoundEvents.PACKED_MUD_STEP, 0.5f),
    LIGHT(Sigil.LIGHT, () -> ModEntities.LIGHT_HORSE.get(), 16, 0.3, 0.8, 15,
            () -> SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, () -> SoundEvents.AMETHYST_BLOCK_RESONATE, 1.4f, () -> SoundEvents.AMETHYST_BLOCK_STEP, 0.25f);

    public final Sigil sigil;
    private final Supplier<? extends EntityType<? extends ElementHorse>> type;
    public final double health, speed, jump;
    public final int light;
    /** Asked for only when they sound: what reads glyphs meets this class before the sounds are there. */
    final Supplier<SoundEvent> comes, goes, step;
    final float comesPitch, goesPitch, stepVolume;

    HorseKind(Sigil sigil, Supplier<? extends EntityType<? extends ElementHorse>> type, double health, double speed, double jump, int light,
              Supplier<SoundEvent> comes, float comesPitch, Supplier<SoundEvent> goes, float goesPitch, Supplier<SoundEvent> step, float stepVolume) {
        this.sigil = sigil;
        this.type = type;
        this.health = health;
        this.speed = speed;
        this.jump = jump;
        this.light = light;
        this.comes = comes;
        this.comesPitch = comesPitch;
        this.goes = goes;
        this.goesPitch = goesPitch;
        this.step = step;
        this.stepVolume = stepVolume;
    }

    /** The horse a sigil makes with a Horse sign, or null. */
    public static HorseKind of(Sigil sigil) {
        for (HorseKind k : values()) if (k.sigil == sigil) return k;
        return null;
    }

    public EntityType<? extends ElementHorse> type() {
        return type.get();
    }

    public AttributeSupplier.Builder attributes() {
        double firm = this == EARTH ? 1 : 0;
        return AbstractHorse.createBaseHorseAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.JUMP_STRENGTH, jump).add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, firm).add(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, firm);
    }
}
