package com.fimkov.witchsatelier.fx;

import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.spell.ElementLook;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.particles.ParticleType;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Spell particles that follow each viewer's effect style: {@code Drawn.flame(ParticleTypes.FLAME)} is a vanilla
 * flame in the Classic style and flickering ink flame tongues in the Drawn style. The {@code only} forms show nothing in
 * the Classic style.
 */
public final class Drawn {
    private Drawn() {}

    /** Smoke: grey-violet. */
    public static final int SMOKE = 0xFFC9BDD9;
    /** Cloud, steam and dust kicked up by wind: near white. */
    public static final int CLOUD = 0xFFF4F8FF;
    /** Sparks with no element of their own (vanilla end rods): pale gold. */
    public static final int SPARK = 0xFFFFF2C0;

    /** Sand and dust (a Sandstorm): pale sand strokes in a brown pen. */
    public static final int SAND = 0xFFB8904E;
    public static ParticleOptions sandStreak(ParticleOptions classic, float scale) { return of(ModParticles.CEL_STREAK, classic, SAND, scale); }
    public static ParticleOptions sandCurl(ParticleOptions classic, float scale) { return of(ModParticles.CEL_PUFF, classic, SAND, scale); }
    public static ParticleOptions flame(ParticleOptions classic) { return of(ModParticles.CEL_FLAME, classic, -1, 1f); }
    public static ParticleOptions flame(ParticleOptions classic, float scale) { return of(ModParticles.CEL_FLAME, classic, -1, scale); }
    public static ParticleOptions burst(ParticleOptions classic, float scale) { return of(ModParticles.CEL_BURST, classic, -1, scale); }
    public static ParticleOptions smoke(ParticleOptions classic, float scale) { return of(ModParticles.CEL_PUFF, classic, SMOKE, scale); }
    public static ParticleOptions cloud(ParticleOptions classic, float scale) { return of(ModParticles.CEL_PUFF, classic, CLOUD, scale); }
    public static ParticleOptions splash(ParticleOptions classic) { return of(ModParticles.CEL_SPLASH, classic, -1, 1f); }
    public static ParticleOptions drop(ParticleOptions classic) { return of(ModParticles.CEL_DROP, classic, -1, 1f); }
    /** An ember of fire rain: a falling drop in a fire pen that lights a small flame where it lands. */
    public static final int EMBER = 0xFFFFB066;
    public static ParticleOptions ember(ParticleOptions classic, float scale) { return of(ModParticles.CEL_DROP, classic, EMBER, scale); }
    public static ParticleOptions sickle(ParticleOptions classic, float scale) { return of(ModParticles.CEL_SICKLE, classic, -1, scale); }
    public static ParticleOptions streak(ParticleOptions classic, float scale) { return of(ModParticles.CEL_STREAK, classic, -1, scale); }
    public static ParticleOptions star(ParticleOptions classic, int argb, float scale) { return of(ModParticles.CEL_STAR, classic, argb, scale); }
    public static ParticleOptions star(ParticleOptions classic) { return star(classic, SPARK, 1f); }

    /** A star in an element's colour (or pale gold for none). */
    public static ParticleOptions star(ParticleOptions classic, Sigil element, float scale) {
        return star(classic, element == null ? SPARK : ElementLook.color(element, null), scale);
    }

    /** Marks a fire bolt's fireball (its synced item), so a Drawn client draws it as an ink bolt. */
    public static final String BOLT_TAG = "witchsatelier_bolt";

    public static ItemStack boltItem() {
        ItemStack s = new ItemStack(Items.FIRE_CHARGE);
        CompoundTag t = new CompoundTag();
        t.putBoolean(BOLT_TAG, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    public static boolean isBolt(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.contains(BOLT_TAG);
    }

    /** Shown in the Classic style only: thins a dense Classic spray where the drawings would crowd. */
    public static ParticleOptions classicOnly(ParticleOptions classic) {
        return new StyledParticleOption(ModParticles.CEL_STREAK.get(), Optional.of(classic), -1, 0f);
    }

    public static ParticleOptions only(Supplier<ParticleType<StyledParticleOption>> type, int argb, float scale) {
        return new StyledParticleOption(type.get(), Optional.empty(), argb, scale);
    }

    private static ParticleOptions of(Supplier<ParticleType<StyledParticleOption>> type, ParticleOptions classic, int argb, float scale) {
        return new StyledParticleOption(type.get(), Optional.ofNullable(classic), argb, scale);
    }
}
