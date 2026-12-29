package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.platform.Registrar;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.ArrayList;
import java.util.List;

/** Where Fabric starts the mod. */
public final class WitchsAtelierFabric implements ModInitializer {
    /** Nothing here says when the game asks for what, so what others are made of is filled first. */
    private static final List<ResourceKey<? extends Registry<?>>> FIRST = List.of(Registries.DATA_COMPONENT_TYPE, Registries.SOUND_EVENT, Registries.ARMOR_MATERIAL,
            Registries.BLOCK, Registries.ENTITY_TYPE, Registries.ITEM, Registries.BLOCK_ENTITY_TYPE);

    @Override
    public void onInitialize() {
        SettingsFile.keep("witchsatelier-server", ServerConfig.SPEC);
        WitchsAtelier.init();
        List<Registrar<?>> all = new ArrayList<>(Registrar.all());
        for (var key : FIRST) for (Registrar<?> r : Registrar.all()) if (r.registry() == key) { fill(r); all.remove(r); }
        all.forEach(WitchsAtelierFabric::fill);
        FabricNetwork.register();
        CommonHooks.register();
        WorldAdditions.register();
    }

    @SuppressWarnings("unchecked")
    private static <R> void fill(Registrar<R> r) {
        r.fill((Registry<R>) BuiltInRegistries.REGISTRY.get(r.registry().location()));
    }
}
