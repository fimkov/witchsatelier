package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.worldgen.LibraryRuinFeature;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

public final class ModFeatures {
    public static final Registrar<Feature<?>> FEATURES = Registrar.of(Registries.FEATURE);

    public static final Reg<Feature<?>, LibraryRuinFeature> LIBRARY = FEATURES.register("library_ruin",
            () -> new LibraryRuinFeature(NoneFeatureConfiguration.CODEC));

    private ModFeatures() {}
}
