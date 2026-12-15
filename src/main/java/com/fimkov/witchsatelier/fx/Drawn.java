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

import java.util.function.Supplier;

/**
 * Spell particles drawn as ink strokes: {@code Drawn.flame()} is flickering ink flame tongues, and so on.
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
    public static ParticleOptions sandStreak(float scale) { return of(ModParticles.CEL_STREAK, SAND, scale); }
    public static ParticleOptions sandCurl(float scale) { return of(ModParticles.CEL_PUFF, SAND, scale); }
    public static ParticleOptions flame() { return of(ModParticles.CEL_FLAME, -1, 1f); }
    public static ParticleOptions flame(float scale) { return of(ModParticles.CEL_FLAME, -1, scale); }
    public static ParticleOptions burst(float scale) { return of(ModParticles.CEL_BURST, -1, scale); }
    public static ParticleOptions smoke(float scale) { return of(ModParticles.CEL_PUFF, SMOKE, scale); }
    public static ParticleOptions cloud(float scale) { return of(ModParticles.CEL_PUFF, CLOUD, scale); }
    public static ParticleOptions splash() { return of(ModParticles.CEL_SPLASH, -1, 1f); }
    public static ParticleOptions drop() { return of(ModParticles.CEL_DROP, -1, 1f); }
    /** An ember of fire rain: a falling drop in a fire pen that lights a small flame where it lands. */
    public static final int EMBER = 0xFFFFB066;
    public static ParticleOptions ember(float scale) { return of(ModParticles.CEL_DROP, EMBER, scale); }
    public static ParticleOptions sickle(float scale) { return of(ModParticles.CEL_SICKLE, -1, scale); }
    public static ParticleOptions streak(float scale) { return of(ModParticles.CEL_STREAK, -1, scale); }
    public static ParticleOptions star(int argb, float scale) { return of(ModParticles.CEL_STAR, argb, scale); }
    public static ParticleOptions star() { return star(SPARK, 1f); }

    /** A star in an element's colour (or pale gold for none). */
    public static ParticleOptions star(Sigil element, float scale) {
        return star(element == null ? SPARK : ElementLook.color(element, null), scale);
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

    public static ParticleOptions only(Supplier<ParticleType<StyledParticleOption>> type, int argb, float scale) {
        return new StyledParticleOption(type.get(), argb, scale);
    }

    private static ParticleOptions of(Supplier<ParticleType<StyledParticleOption>> type, int argb, float scale) {
        return new StyledParticleOption(type.get(), argb, scale);
    }
}
