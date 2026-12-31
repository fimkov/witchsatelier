package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.loot.SpellLoot;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Map;

/** What NeoForge is told in data files: the creatures and trees of the biomes, the spells in old chests, what burns. */
public final class WorldAdditions {
    private static final SpellLoot RUINS = new SpellLoot(0.06f, 0.024f, 0.22f, 0.08f), LIBRARY = new SpellLoot(0.35f, 0.14f, 0.5f, 0.04f), KALHN = new SpellLoot(0.3f, 0.048f, 0.35f, 0);
    private static final Map<ResourceLocation, SpellLoot> CHESTS = Map.ofEntries(
            Map.entry(vanilla("chests/stronghold_library"), LIBRARY),
            Map.entry(ours("chests/library"), LIBRARY),
            Map.entry(vanilla("chests/simple_dungeon"), RUINS),
            Map.entry(vanilla("chests/abandoned_mineshaft"), RUINS),
            Map.entry(vanilla("chests/desert_pyramid"), RUINS),
            Map.entry(vanilla("chests/jungle_temple"), RUINS),
            Map.entry(vanilla("chests/woodland_mansion"), RUINS),
            Map.entry(vanilla("chests/ancient_city"), RUINS),
            Map.entry(vanilla("chests/ruined_portal"), RUINS),
            Map.entry(vanilla("chests/trial_chambers/reward"), RUINS),
            Map.entry(ours("chests/kalhn_study"), KALHN));
    private static volatile Map<LootTable, SpellLoot> tables = Map.of();

    private WorldAdditions() {}

    private static ResourceLocation vanilla(String path) { return ResourceLocation.withDefaultNamespace(path); }

    private static ResourceLocation ours(String path) { return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, path); }

    static void register() {
        BiomeModifications.addFeature(BiomeSelectors.tag(BiomeTags.IS_FOREST), GenerationStep.Decoration.VEGETAL_DECORATION, ResourceKey.create(Registries.PLACED_FEATURE, ours("silverwood")));
        BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_FOREST), category(ModEntities.BRIMHAT.get()), ModEntities.BRIMHAT.get(), 3, 1, 1);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.DARK_FOREST), category(ModEntities.BRIMHAT.get()), ModEntities.BRIMHAT.get(), 6, 1, 2);
        brushbuddies("spawns_brushbuddies", 4);
        brushbuddies("spawns_brushbuddies_sparsely", 1);
        LootTableEvents.ALL_LOADED.register((resources, all) -> {
            Map<LootTable, SpellLoot> now = new IdentityHashMap<>();
            CHESTS.forEach((id, loot) -> { if (all.get(id) instanceof LootTable t) now.put(t, loot); });
            tables = now;
        });
        for (var r : ModItems.ITEMS.entries()) {
            Item i = r.get();
            int burns = i.getBurnTime(i.getDefaultInstance(), null);
            if (burns > 0) FuelRegistry.INSTANCE.add(i, burns);
        }
    }

    private static MobCategory category(net.minecraft.world.entity.EntityType<?> type) { return type.getCategory(); }

    private static void brushbuddies(String tag, int weight) {
        BiomeModifications.addSpawn(BiomeSelectors.tag(TagKey.create(Registries.BIOME, ours(tag))), category(ModEntities.BRUSHBUDDY.get()), ModEntities.BRUSHBUDDY.get(), weight, 1, 2);
    }

    /** The spells that may lie among what a loot table gives; null for one that has none. */
    public static @Nullable SpellLoot in(LootTable table) { return tables.get(table); }
}
