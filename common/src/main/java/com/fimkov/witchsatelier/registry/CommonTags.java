package com.fimkov.witchsatelier.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

/** The tags all loaders' mods share, those of them the mod asks. */
public final class CommonTags {
    private CommonTags() {}

    public static final TagKey<Block> ORES = blocks("ores"),
            ORES_IRON = blocks("ores/iron"),
            ORES_GOLD = blocks("ores/gold"),
            ORES_COPPER = blocks("ores/copper"),
            ORES_COAL = blocks("ores/coal"),
            ORES_DIAMOND = blocks("ores/diamond"),
            ORES_EMERALD = blocks("ores/emerald"),
            ORES_LAPIS = blocks("ores/lapis"),
            ORES_REDSTONE = blocks("ores/redstone"),
            ORES_QUARTZ = blocks("ores/quartz"),
            STORAGE_BLOCKS = blocks("storage_blocks");

    public static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE, id("bosses"));

    private static TagKey<Block> blocks(String name) {
        return TagKey.create(Registries.BLOCK, id(name));
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath("c", name);
    }
}
